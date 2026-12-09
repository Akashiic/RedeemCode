package com.akashic.redeemcode.server.command;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryAction;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.InventoryView;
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
 * O baú é sempre um molde: os itens que o admin coloca voltam para ele ao fechar, e o código guarda cópias.
 * {@code ADD} soma novos itens aos que já existem. {@code EDIT} abre com os itens atuais: clicar num deles
 * remove a recompensa (o item não vai para o inventário do admin, senão ele ganharia uma cópia de graça) e
 * itens novos colocados nos espaços vazios são adicionados.
 * <p>
 * Ao salvar, só as recompensas que foram removidas saem do código e só as novas entram. Itens que não
 * couberam no baú, itens que não puderam ser lidos (mod removido) e mudanças feitas por outro admin ao mesmo
 * tempo continuam intactos. Comandos e mensagens do código não são mexidos.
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
                        int hidden = 0;
                        String title = (mode == Mode.ADD ? "Adicionar: " : "Editar: ") + code;
                        Inventory inv = Bukkit.createInventory(session, SIZE, title.length() > 32 ? title.substring(0, 32) : title);
                        session.inventory = inv;
                        if (mode == Mode.EDIT) {
                            int slot = 0;
                            for (String r : data.rewards) {
                                if (!r.startsWith(RewardExecutor.ITEMSTACK + ":")) {
                                    continue;
                                }
                                ItemStack stack = slot < SIZE ? NmsItems.decode(r.substring(RewardExecutor.ITEMSTACK.length() + 1)) : null;
                                if (stack == null) {
                                    hidden++;
                                    continue;
                                }
                                session.originals.put(slot, r);
                                inv.setItem(slot++, stack);
                            }
                        }
                        admin.openInventory(inv);
                        Chat.send(admin, NOTE + (mode == Mode.ADD
                                ? "&7Coloque os itens no baú e feche para salvar em &e" + code + "&7."
                                : "&7Clique num item para remover; coloque itens novos nos espaços vazios. Feche para salvar &e" + code + "&7."));
                        if (hidden > 0) {
                            Chat.send(admin, NOTE + "&e" + hidden + " item(ns) não couberam ou não puderam ser lidos; eles continuam no código.");
                        }
                    }
                });
            }

            @Override
            public void failed(Exception e) {
                Chat.send(admin, NOTE + "&cErro de banco: " + e.getMessage());
            }
        });
    }

    /** No modo EDIT os itens atuais não podem sair do baú: clicar remove a recompensa. */
    @EventHandler(ignoreCancelled = true)
    public void onClick(InventoryClickEvent event) {
        InventoryHolder holder = event.getInventory().getHolder();
        if (!(holder instanceof Session)) {
            return;
        }
        Session session = (Session) holder;
        if (session.mode != Mode.EDIT || session.originals.isEmpty()) {
            return;
        }
        InventoryAction action = event.getAction();
        int raw = event.getRawSlot();
        if (raw >= 0 && raw < SIZE && session.originals.containsKey(raw)) {
            event.setCancelled(true);
            ItemStack cursor = event.getCursor();
            if (cursor == null || cursor.getType() == Material.AIR) {
                String removed = session.originals.remove(raw);
                session.removed.add(removed);
                event.getInventory().setItem(raw, null);
            }
            return;
        }
        // Ações que poderiam juntar itens novos com os atuais ou puxar os atuais para o cursor.
        if (action == InventoryAction.COLLECT_TO_CURSOR
                || (action == InventoryAction.MOVE_TO_OTHER_INVENTORY && raw >= SIZE)) {
            event.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onDrag(InventoryDragEvent event) {
        InventoryHolder holder = event.getInventory().getHolder();
        if (!(holder instanceof Session)) {
            return;
        }
        Session session = (Session) holder;
        if (session.mode != Mode.EDIT) {
            return;
        }
        for (int raw : event.getRawSlots()) {
            if (session.originals.containsKey(raw)) {
                event.setCancelled(true);
                return;
            }
        }
    }

    @EventHandler
    public void onClose(InventoryCloseEvent event) {
        if (event.getPlayer() instanceof Player) {
            handleClose((Player) event.getPlayer(), event.getInventory());
        }
    }

    private void handleClose(Player admin, Inventory inventory) {
        InventoryHolder holder = inventory.getHolder();
        if (!(holder instanceof Session)) {
            return;
        }
        final Session session = (Session) holder;
        if (session.saved) {
            return;
        }
        session.saved = true;
        final List<String> added = new ArrayList<String>();
        int unreadable = 0;
        ItemStack[] contents = inventory.getContents();
        for (int slot = 0; slot < contents.length; slot++) {
            ItemStack stack = contents[slot];
            if (stack == null || stack.getType() == Material.AIR || stack.getAmount() <= 0 || session.originals.containsKey(slot)) {
                continue;
            }
            String encoded = NmsItems.encode(stack);
            if (encoded == null) {
                unreadable++;
            } else {
                added.add(RewardExecutor.ITEMSTACK + ":" + encoded);
            }
            // Item novo é do admin: volta para ele (o código fica com a cópia).
            for (ItemStack left : admin.getInventory().addItem(stack).values()) {
                admin.getWorld().dropItemNaturally(admin.getLocation(), left);
            }
        }
        inventory.clear();
        if (unreadable > 0) {
            Chat.send(admin, NOTE + "&c" + unreadable + " item(ns) não puderam ser salvos e voltaram para você.");
        }
        if (added.isEmpty() && session.removed.isEmpty()) {
            Chat.send(admin, NOTE + "&7Nada mudou em &e" + session.code + "&7.");
            return;
        }
        save(admin, session.code, new ArrayList<String>(session.removed), added);
    }

    /**
     * Fecha baús abertos no desligamento do plugin: devolve os itens e salva antes do banco fechar.
     * Chamado direto porque, com o plugin já desativado, o Bukkit não entrega mais o InventoryCloseEvent.
     */
    public void closeAll() {
        for (Player p : Bukkit.getOnlinePlayers()) {
            InventoryView view = p.getOpenInventory();
            Inventory top = view == null ? null : view.getTopInventory();
            if (top != null && top.getHolder() instanceof Session) {
                handleClose(p, top);
                p.closeInventory();
            }
        }
    }

    private void save(final Player admin, final String code, final List<String> removed, final List<String> added) {
        RedeemService service = plugin.service();
        if (service == null) {
            return;
        }
        service.async(new RedeemService.DbTask() {
            @Override
            public void run(SqlRedeemRepository repo) throws Exception {
                RedeemCodeData data = repo.find(code);
                if (data == null) {
                    reply(admin, NOTE + "&cO código " + code + " foi apagado enquanto o baú estava aberto.");
                    return;
                }
                List<String> rewards = applyChanges(data.rewards, removed, added);
                repo.setRewards(code, rewards);
                StringBuilder msg = new StringBuilder(NOTE + "&aItens de &e" + code + "&a salvos");
                if (!added.isEmpty()) {
                    msg.append(" &8").append(ChatStyle.DOT).append(" &a+").append(added.size());
                }
                if (!removed.isEmpty()) {
                    msg.append(" &8").append(ChatStyle.DOT).append(" &c-").append(removed.size());
                }
                reply(admin, msg.append("&a.").toString());
            }

            @Override
            public void failed(Exception e) {
                Chat.send(admin, NOTE + "&cErro de banco ao salvar itens: " + e.getMessage());
            }
        });
    }

    /** Tira cada recompensa removida uma vez (pela primeira ocorrência) e acrescenta as novas no fim. */
    static List<String> applyChanges(List<String> current, List<String> removed, List<String> added) {
        List<String> out = new ArrayList<String>(current);
        for (String r : removed) {
            out.remove(r);
        }
        out.addAll(added);
        return out;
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
        /** Espaço do baú → recompensa original ainda lá (modo EDIT). */
        final Map<Integer, String> originals = new HashMap<Integer, String>();
        /** Recompensas originais que o admin removeu. */
        final List<String> removed = new ArrayList<String>();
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
