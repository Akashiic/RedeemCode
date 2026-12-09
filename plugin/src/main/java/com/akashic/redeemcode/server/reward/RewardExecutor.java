package com.akashic.redeemcode.server.reward;

import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import com.akashic.redeemcode.server.AkashicRedeemPlugin;
import com.akashic.redeemcode.server.RedeemConfig;

/**
 * Entrega recompensas. Formatos aceitos (um por linha):
 * <pre>
 * command:eco give {player} 5000        comando pelo console ({player} = nome do jogador)
 * player_command:spawn                   comando executado como o jogador
 * item:minecraft:diamond:0:5             item  modid:nome[:meta[:quantidade]] [NBT opcional após espaço]
 * message:&aObrigado por jogar!          mensagem para o jogador
 * broadcast:&e{player} resgatou um código! mensagem para todos
 * CONSOLE_COMMAND:...                    formato antigo do mRedeem, tratado como command:
 * </pre>
 * Itens usam o nome interno do registro (o mesmo do /give), então itens de mods funcionam no Crucible.
 * Itens com NBT são entregues pelo {@code minecraft:give} para não perder tags de mods.
 */
public final class RewardExecutor {

    private final AkashicRedeemPlugin plugin;

    public RewardExecutor(AkashicRedeemPlugin plugin) {
        this.plugin = plugin;
    }

    /** @return true se algum item não coube e foi jogado no chão. */
    public boolean give(Player player, String code, List<String> rewards) {
        boolean overflow = false;
        for (String reward : rewards) {
            try {
                overflow |= giveOne(player, reward.trim());
            } catch (Exception e) {
                plugin.warn("Recompensa inválida no código " + code + ": '" + reward + "'", e);
            }
        }
        player.updateInventory();
        return overflow;
    }

    private boolean giveOne(Player player, String reward) {
        if (reward.isEmpty()) {
            return false;
        }
        int sep = reward.indexOf(':');
        if (sep <= 0) {
            plugin.getLogger().warning("Recompensa sem tipo: '" + reward + "'");
            return false;
        }
        String type = reward.substring(0, sep).toLowerCase(Locale.ROOT);
        String value = reward.substring(sep + 1).replace("{player}", player.getName());
        if ("command".equals(type) || "console_command".equals(type)) {
            Bukkit.dispatchCommand(Bukkit.getConsoleSender(), stripSlash(value));
        } else if ("player_command".equals(type)) {
            player.performCommand(stripSlash(value));
        } else if ("message".equals(type)) {
            player.sendMessage(RedeemConfig.color(value));
        } else if ("broadcast".equals(type)) {
            Bukkit.broadcastMessage(RedeemConfig.color(value));
        } else if ("item".equals(type)) {
            return giveItem(player, value);
        } else {
            plugin.getLogger().warning("Tipo de recompensa desconhecido: '" + type + "'");
        }
        return false;
    }

    @SuppressWarnings("deprecation")
    private boolean giveItem(Player player, String value) {
        String nbt = null;
        int space = value.indexOf(' ');
        if (space > 0) {
            nbt = value.substring(space + 1).trim();
            value = value.substring(0, space);
        }
        String[] p = value.split(":");
        if (p.length < 2) {
            throw new IllegalArgumentException("Use item:modid:nome[:meta[:quantidade]]");
        }
        String name = p[0] + ":" + p[1];
        short meta = p.length > 2 ? Short.parseShort(p[2]) : 0;
        int amount = Math.max(1, p.length > 3 ? Integer.parseInt(p[3]) : 1);
        Material material = Bukkit.getUnsafe().getMaterialFromInternalName(name);
        if (material == null || material == Material.AIR) {
            throw new IllegalArgumentException("Item não existe: " + name);
        }
        if (nbt != null && !nbt.isEmpty()) {
            // Com NBT vai pelo /give vanilla: o ItemMeta do Bukkit descarta tags de mods.
            int left = amount;
            while (left > 0) {
                int size = Math.min(left, 64);
                left -= size;
                Bukkit.dispatchCommand(Bukkit.getConsoleSender(),
                        "minecraft:give " + player.getName() + " " + name + " " + size + " " + meta + " " + nbt);
            }
            return false;
        }
        ItemStack template = new ItemStack(material, 1, meta);
        int maxStack = Math.max(1, template.getMaxStackSize());
        boolean overflow = false;
        int remaining = amount;
        while (remaining > 0) {
            ItemStack stack = template.clone();
            int size = Math.min(remaining, maxStack);
            stack.setAmount(size);
            remaining -= size;
            Map<Integer, ItemStack> left = player.getInventory().addItem(stack);
            for (ItemStack drop : left.values()) {
                player.getWorld().dropItemNaturally(player.getLocation(), drop);
                overflow = true;
            }
        }
        return overflow;
    }

    private static String stripSlash(String cmd) {
        String c = cmd.trim();
        return c.startsWith("/") ? c.substring(1) : c;
    }
}
