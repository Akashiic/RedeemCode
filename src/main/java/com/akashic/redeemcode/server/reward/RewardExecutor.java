package com.akashic.redeemcode.server.reward;

import java.util.List;
import java.util.Locale;

import com.akashic.redeemcode.AkashicRedeemCode;
import com.akashic.redeemcode.server.RedeemConfig;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.JsonToNBT;
import net.minecraft.nbt.NBTBase;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.ChatComponentText;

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
 * Itens são buscados no registro do Forge, então itens de mods funcionam.
 */
public final class RewardExecutor {

    /** @return true se algum item não coube e foi jogado no chão. */
    public boolean give(EntityPlayerMP player, String code, List<String> rewards) {
        boolean overflow = false;
        for (String reward : rewards) {
            try {
                overflow |= giveOne(player, reward.trim());
            } catch (Exception e) {
                AkashicRedeemCode.LOG.error("Recompensa inválida no código {}: '{}'", code, reward, e);
            }
        }
        player.inventoryContainer.detectAndSendChanges();
        return overflow;
    }

    private boolean giveOne(EntityPlayerMP player, String reward) {
        if (reward.isEmpty()) {
            return false;
        }
        int sep = reward.indexOf(':');
        if (sep <= 0) {
            AkashicRedeemCode.LOG.warn("Recompensa sem tipo: '{}'", reward);
            return false;
        }
        String type = reward.substring(0, sep).toLowerCase(Locale.ROOT);
        String value = reward.substring(sep + 1).replace("{player}", player.getCommandSenderName());
        MinecraftServer server = MinecraftServer.getServer();
        if ("command".equals(type) || "console_command".equals(type)) {
            server.getCommandManager().executeCommand(server, stripSlash(value));
        } else if ("player_command".equals(type)) {
            server.getCommandManager().executeCommand(player, stripSlash(value));
        } else if ("message".equals(type)) {
            player.addChatMessage(new ChatComponentText(RedeemConfig.color(value)));
        } else if ("broadcast".equals(type)) {
            server.getConfigurationManager().sendChatMsg(new ChatComponentText(RedeemConfig.color(value)));
        } else if ("item".equals(type)) {
            return giveItem(player, value);
        } else {
            AkashicRedeemCode.LOG.warn("Tipo de recompensa desconhecido: '{}'", type);
        }
        return false;
    }

    private boolean giveItem(EntityPlayerMP player, String value) {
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
        int meta = p.length > 2 ? Integer.parseInt(p[2]) : 0;
        int amount = p.length > 3 ? Integer.parseInt(p[3]) : 1;
        Object obj = Item.itemRegistry.getObject(name);
        if (!(obj instanceof Item)) {
            throw new IllegalArgumentException("Item não existe: " + name);
        }
        Item item = (Item) obj;
        NBTTagCompound tag = null;
        if (nbt != null && !nbt.isEmpty()) {
            try {
                NBTBase parsed = JsonToNBT.func_150315_a(nbt);
                if (parsed instanceof NBTTagCompound) {
                    tag = (NBTTagCompound) parsed;
                }
            } catch (Exception e) {
                throw new IllegalArgumentException("NBT inválido: " + nbt, e);
            }
        }
        boolean overflow = false;
        int remaining = Math.max(1, amount);
        while (remaining > 0) {
            ItemStack stack = new ItemStack(item, 1, meta);
            int size = Math.min(remaining, stack.getMaxStackSize());
            stack.stackSize = size;
            if (tag != null) {
                stack.setTagCompound((NBTTagCompound) tag.copy());
            }
            remaining -= size;
            player.inventory.addItemStackToInventory(stack);
            if (stack.stackSize > 0) {
                player.dropPlayerItemWithRandomChoice(stack, false);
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
