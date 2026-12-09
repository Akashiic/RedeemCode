package com.akashic.redeemcode.server.command;

import java.util.ArrayList;
import java.util.List;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;

import com.akashic.redeemcode.server.AkashicRedeemPlugin;
import com.akashic.redeemcode.server.RedeemService;
import com.akashic.redeemcode.server.chat.ChatStyle;
import com.akashic.redeemcode.server.reward.NmsItems;
import com.akashic.redeemcode.server.reward.RewardExecutor;
import com.akashic.redeemcode.server.storage.RedeemCodeData;
import com.akashic.redeemcode.server.storage.SqlRedeemRepository;

/**
 * Baú de recompensas: o admin arrasta os itens do próprio inventário e, ao fechar, eles viram recompensas
 * do código com o NBT completo.
 * <p>
 * {@code ADD} soma aos itens que já existem e devolve os itens ao admin; {@code EDIT} abre com os itens
 * atuais e substitui todos (o que for colocado ali fica no código).
 * Comandos e mensagens do código não são mexidos.
 */
public final class RewardEditor implements Listener {

    enum Mode { ADD, EDIT }

    private static final int SIZE = 54;
    private static final String NOTE = "&6&l" + ChatStyle.BULLET + " &r";

    private final AkashicRedeemPlugin plugin;

    public RewardEditor(AkashicRedeemPlugin plugin) {
        this.plugin = plugin;
    }

    /** Abre o baú. No modo EDIT os itens atuais são carregados do banco primeiro. */
    void open(final Player admin, final String code, final Mode mode) {
        if (NmsItems.failure() != null) {
            Chat.send(admin, NOTE + "&cEste servidor não permite salvar itens com NBT: " + NmsItems.failure());
            return;
        }
        final RedeemService service = plugin.service();
        if (service == null) {
            return;
        }
        service.async(new RedeemService.DbTask() {
            @Override
            public void run(SqlRedeemRepository repo) throws Exception {
                final RedeemCodeData data = repo.find(code);
                plugin.sync(new Runnable() {
                    @Override
                    public void run() {
                        if (data == null) {
                            Chat.send(admin, NOTE + "&cCódigo " + code + " não encontrado.");
                            return;
                        }
                        if (!admin.isOnline()) {
                            return;
                        }
                        Session session = new Session(code, mode);
                        String title = (mode == Mode.ADD ? "Adicionar: " : "Editar: ") + code;
                        Inventory inv = Bukkit.createInventory(session, SIZE, title.length() > 32 ? title.substring(0, 32) : title);
                        session.inventory = inv;
                        if (mode == Mode.EDIT) {
                            int slot = 0;
                            for (String r : data.rewards) {
                                if (slot >= SIZE) {
                                    break;
                                }
                                if (r.startsWith(RewardExecutor.ITEMSTACK + ":")) {
                                    ItemStack stack = NmsItems.decode(r.substring(RewardExecutor.ITEMSTACK.length() + 1));
                                    if (stack != null) {
                                        inv.setItem(slot++, stack);
                                    }
                                }
                            }
                        }
                        admin.openInventory(inv);
                        Chat.send(admin, NOTE + (mode == Mode.ADD
                                ? "&7Coloque os itens no baú e feche para salvar em &e" + code + "&7."
                                : "&7Tire ou coloque itens e feche para salvar. Baú vazio remove todos os itens de &e" + code + "&7."));
                    }
                });
            }

            @Override
            public void failed(Exception e) {
                Chat.send(admin, NOTE + "&cErro de banco: " + e.getMessage());
            }
        });
    }

    @EventHandler
    public void onClose(InventoryCloseEvent event) {
        InventoryHolder holder = event.getInventory().getHolder();
        if (!(holder instanceof Session) || !(event.getPlayer() instanceof Player)) {
            return;
        }
        final Session session = (Session) holder;
        if (session.saved) {
            return;
        }
        session.saved = true;
        final Player admin = (Player) event.getPlayer();
        final List<String> items = new ArrayList<String>();
        int unreadable = 0;
        for (ItemStack stack : event.getInventory().getContents()) {
            if (stack == null || stack.getAmount() <= 0) {
                continue;
            }
            String encoded = NmsItems.encode(stack);
            if (encoded == null) {
                unreadable++;
                continue;
            }
            items.add(RewardExecutor.ITEMSTACK + ":" + encoded);
        }
        // No modo ADD os itens voltam para o admin: o baú é só um molde. No EDIT o baú começa com cópias das
        // recompensas, então devolver criaria itens do nada.
        for (ItemStack stack : event.getInventory().getContents()) {
            if (stack != null && session.mode == Mode.ADD) {
                for (ItemStack left : admin.getInventory().addItem(stack).values()) {
                    admin.getWorld().dropItemNaturally(admin.getLocation(), left);
                }
            }
        }
        event.getInventory().clear();
        if (unreadable > 0) {
            Chat.send(admin, NOTE + "&c" + unreadable + " item(ns) não puderam ser salvos.");
        }
        if (session.mode == Mode.ADD && items.isEmpty()) {
            Chat.send(admin, NOTE + "&7Nada adicionado.");
            return;
        }
        save(admin, session, items);
    }

    private void save(final Player admin, final Session session, final List<String> items) {
        RedeemService service = plugin.service();
        if (service == null) {
            return;
        }
        service.async(new RedeemService.DbTask() {
            @Override
            public void run(SqlRedeemRepository repo) throws Exception {
                RedeemCodeData data = repo.find(session.code);
                if (data == null) {
                    reply(admin, NOTE + "&cO código " + session.code + " foi apagado enquanto o baú estava aberto.");
                    return;
                }
                List<String> rewards = new ArrayList<String>();
                for (String r : data.rewards) {
                    boolean isItem = r.startsWith(RewardExecutor.ITEMSTACK + ":");
                    if (session.mode == Mode.ADD || !isItem) {
                        rewards.add(r);
                    }
                }
                rewards.addAll(items);
                repo.setRewards(session.code, rewards);
                reply(admin, NOTE + (session.mode == Mode.ADD
                        ? "&a" + items.size() + " item(ns) adicionado(s) a &e" + session.code + "&a."
                        : "&aItens de &e" + session.code + "&a salvos (" + items.size() + ")."));
            }

            @Override
            public void failed(Exception e) {
                Chat.send(admin, NOTE + "&cErro de banco ao salvar itens: " + e.getMessage());
            }
        });
    }

    private void reply(final Player admin, final String msg) {
        plugin.sync(new Runnable() {
            @Override
            public void run() {
                if (admin.isOnline()) {
                    Chat.send(admin, msg);
                }
            }
        });
    }

    /** Dono do inventário: identifica o baú e guarda o código e o modo. */
    static final class Session implements InventoryHolder {
        final String code;
        final Mode mode;
        Inventory inventory;
        boolean saved;

        Session(String code, Mode mode) {
            this.code = code;
            this.mode = mode;
        }

        @Override
        public Inventory getInventory() {
            return inventory;
        }
    }
}
