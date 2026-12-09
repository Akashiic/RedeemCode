package com.akashic.redeemcode.server.command;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.bukkit.util.StringUtil;

import com.akashic.redeemcode.common.CodeFormat;
import com.akashic.redeemcode.server.AkashicRedeemPlugin;
import com.akashic.redeemcode.server.RedeemService;
import com.akashic.redeemcode.server.chat.ChatStyle;
import com.akashic.redeemcode.server.reward.RewardExecutor;
import com.akashic.redeemcode.server.storage.RedeemCodeData;
import com.akashic.redeemcode.server.storage.RedemptionEntry;
import com.akashic.redeemcode.server.storage.SqlRedeemRepository;
import com.akashic.redeemcode.server.storage.WorldContext;

/**
 * {@code /aredeem} (ou {@code /akashicredeem}): administração dos códigos sem abrir arquivo nenhum.
 *
 * <pre>
 * /aredeem criar &lt;CÓDIGO&gt; [tempo] [mundo] [usos]     argumentos opcionais em qualquer ordem
 * /aredeem codigos                                   lista clicável
 * /aredeem codigo &lt;CÓDIGO&gt;                           painel do código
 * /aredeem codigo &lt;CÓDIGO&gt; add itens|comando ...     baú de itens ou comando com %player%
 * /aredeem codigo &lt;CÓDIGO&gt; edit itens                baú com os itens atuais
 * /aredeem codigo &lt;CÓDIGO&gt; tempo|mundo|usos|remover|ativar|desativar|historico|resetar|apagar
 * /aredeem grupos | abrir &lt;jogador&gt; | recarregar
 * </pre>
 * Permissão {@code akashicredeemcode.admin}. Os nomes em inglês (create, codes, code, add items...) também valem.
 */
public final class AdminCommand implements CommandExecutor, TabCompleter {

    private static final Pattern DURATION = Pattern.compile("\\d+[smhdw]");
    private static final Pattern NUMBER = Pattern.compile("\\d+");
    private static final int PAGE = 8;
    private static final String EDIT_BTN = "&8[&emudar&8]";
    private static final String NOTE = "&6&l" + ChatStyle.BULLET + " &r";
    private static final char BULLET = ChatStyle.BULLET;
    private static final char LAQUO = '\u00ab';
    private static final char DOT = ChatStyle.DOT;
    private static final char BAR = ChatStyle.BAR;
    private static final char SQUARE = ChatStyle.SQUARE;

    /** Palavra digitada → ação. Português primeiro (é o que aparece no Tab), inglês como apelido. */
    private static final Map<String, String> ROOT = new HashMap<String, String>();
    private static final Map<String, String> CODE = new HashMap<String, String>();
    private static final List<String> ROOT_TAB = Arrays.asList("criar", "codigos", "codigo", "grupos", "abrir", "recarregar", "ajuda");
    private static final List<String> CODE_TAB = Arrays.asList("add", "edit", "recompensas", "remover", "tempo", "mundo", "usos",
            "ativar", "desativar", "historico", "resetar", "apagar");

    static {
        alias(ROOT, "create", "criar", "create", "novo", "new");
        alias(ROOT, "list", "codigos", "códigos", "codes", "listar", "list");
        alias(ROOT, "code", "codigo", "código", "code", "c");
        alias(ROOT, "groups", "grupos", "groups");
        alias(ROOT, "open", "abrir", "open");
        alias(ROOT, "reload", "recarregar", "reload");
        alias(ROOT, "help", "ajuda", "help", "?");

        alias(CODE, "add", "add", "adicionar");
        alias(CODE, "edit", "edit", "editar");
        alias(CODE, "rewards", "recompensas", "rewards", "itens");
        alias(CODE, "remove", "remover", "remove", "del");
        alias(CODE, "time", "tempo", "validade", "time", "expire");
        alias(CODE, "world", "mundo", "mundos", "world", "worlds");
        alias(CODE, "uses", "usos", "uses");
        alias(CODE, "enable", "ativar", "enable");
        alias(CODE, "disable", "desativar", "disable");
        alias(CODE, "history", "historico", "histórico", "history");
        alias(CODE, "reset", "resetar", "reset");
        alias(CODE, "delete", "apagar", "delete");
    }

    private static void alias(Map<String, String> map, String action, String... words) {
        for (String w : words) {
            map.put(w, action);
        }
    }

    private final AkashicRedeemPlugin plugin;
    private final RewardEditor editor;

    public AdminCommand(AkashicRedeemPlugin plugin, RewardEditor editor) {
        this.plugin = plugin;
        this.editor = editor;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        try {
            execute(sender, args);
        } catch (UsageException e) {
            Chat.send(sender, NOTE + "&c" + e.getMessage());
        }
        return true;
    }

    private void execute(CommandSender sender, String[] args) {
        String action = args.length == 0 ? "help" : ROOT.get(lower(args[0]));
        if (action == null) {
            Chat.send(sender, NOTE + "&cSubcomando desconhecido: &f" + args[0]);
            help(sender);
            return;
        }
        if ("help".equals(action)) {
            help(sender);
        } else if ("create".equals(action)) {
            create(sender, args);
        } else if ("list".equals(action)) {
            list(sender, args.length > 1 ? parsePositive(args[1], "página") : 1);
        } else if ("code".equals(action)) {
            need(args, 2, "/aredeem codigo <CÓDIGO> [ação]");
            code(sender, code(args[1]), Arrays.copyOfRange(args, 2, args.length));
        } else if ("groups".equals(action)) {
            groups(sender);
        } else if ("open".equals(action)) {
            need(args, 2, "/aredeem abrir <jogador>");
            open(sender, args[1]);
        } else if ("reload".equals(action)) {
            plugin.reloadSettings();
            Chat.send(sender, NOTE + plugin.settings().messageReloaded);
        }
    }

    // ------------------------------------------------------------------ criar

    private void create(final CommandSender sender, String[] args) {
        need(args, 2, "/aredeem criar <CÓDIGO> [tempo: 30s|10m|12h|3d|2w|nunca] [mundo: aqui|grupo|todos|nome] [usos]");
        final String code = code(args[1]);
        long expires = 0L;
        int uses = -1;
        List<String> worlds = new ArrayList<String>();
        String timeText = "nunca";
        for (int i = 2; i < args.length; i++) {
            String a = lower(args[i]);
            if (DURATION.matcher(a).matches() || "nunca".equals(a) || "never".equals(a)) {
                expires = parseExpire(a);
                timeText = expires == 0 ? "nunca" : humanDuration(a);
            } else if (NUMBER.matcher(a).matches() || "ilimitado".equals(a) || "infinito".equals(a)) {
                uses = parseUses(a);
            } else {
                worlds.addAll(resolveWorlds(sender, args[i]));
            }
        }
        final long expiresAt = expires;
        final int maxUses = uses;
        final List<String> whitelist = worlds;
        final String timeLabel = timeText;
        db(sender, new Job() {
            @Override
            public void run(SqlRedeemRepository repo, List<Line> out) throws Exception {
                if (!repo.create(code, maxUses, expiresAt, System.currentTimeMillis())) {
                    out.add(note("&cO código &f" + code + "&c já existe. ").and(click("&e[abrir painel]", "/aredeem codigo " + code, "Ver o código")));
                    return;
                }
                if (!whitelist.isEmpty()) {
                    repo.setWorlds(code, whitelist);
                }
                renderCreated(code, timeLabel, whitelist, maxUses, out);
            }
        });
    }

    static void renderCreated(String code, String timeLabel, List<String> whitelist, int maxUses, List<Line> out) {
        {
            {
                String base = "/aredeem codigo " + code + " ";
                out.add(rule("&a&lCÓDIGO CRIADO"));
                out.add(text("&f&l" + code).centered());
                out.add(text("&7validade &f" + timeLabel + " &8" + DOT + " &7mundos &f" + worldsShort(whitelist)
                        + " &8" + DOT + " &7usos &f" + (maxUses < 0 ? "ilimitado" : String.valueOf(maxUses))).centered());
                out.add(thin());
                out.add(text("&7Agora adicione as recompensas").centered());
                out.add(click("&b&l[+ itens]", base + "add itens", "Abre um baú: coloque os itens e feche")
                        .and(text("   "))
                        .and(suggest("&d&l[+ comando]", base + "add comando ", "Ex.: eco give %player% 50000"))
                        .and(text("   "))
                        .and(click("&e&l[painel]", "/aredeem codigo " + code, "Ver o código")).centered());
                out.add(rule(null));
            }
        }
    }

    // ------------------------------------------------------------------ listar

    private void list(final CommandSender sender, final int page) {
        db(sender, new Job() {
            @Override
            public void run(SqlRedeemRepository repo, List<Line> out) throws Exception {
                renderList(repo.list(), page, System.currentTimeMillis(), out);
            }
        });
    }

    static void renderList(List<RedeemCodeData> all, int page, long now, List<Line> out) {
        {
            {
                int pages = Math.max(1, (all.size() + PAGE - 1) / PAGE);
                int p = Math.min(page, pages);
                out.add(rule("&6&lCÓDIGOS &8(&f" + all.size() + "&8)"));
                for (int i = (p - 1) * PAGE; i < Math.min(all.size(), p * PAGE); i++) {
                    RedeemCodeData d = all.get(i);
                    String hover = "&6&l" + d.code + "\n&7" + state(d, now) + "\n&7Usos: &f" + usesLabel(d)
                            + "\n&7Expira: &f" + date(d.expiresAt) + "\n&7Mundos: &f" + worldsShort(d.worlds)
                            + "\n&7Recompensas: &f" + d.rewards.size() + "\n\n&eClique para abrir";
                    out.add(text("  " + stateColor(d, now) + SQUARE + " ")
                            .and(click(column("&f" + d.code, 118), "/aredeem codigo " + d.code, hover))
                            .and(text(column("&7" + usesLabel(d) + " usos", 58)
                                    + "&7" + d.rewards.size() + " recomp." + (d.worlds.isEmpty() ? "" : " &8" + DOT + " &7" + worldsShort(d.worlds)))));
                }
                if (all.isEmpty()) {
                    out.add(text("&7Nenhum código ainda.").centered());
                }
                Line nav = new Line();
                if (p > 1) {
                    nav.and(click("&e" + LAQUO + " anterior", "/aredeem codigos " + (p - 1), "Página " + (p - 1))).and(text("   "));
                }
                nav.and(text("&7página &f" + p + "&8/&f" + pages));
                if (p < pages) {
                    nav.and(text("   ")).and(click("&epróxima " + BULLET, "/aredeem codigos " + (p + 1), "Página " + (p + 1)));
                }
                nav.and(text("   ")).and(suggest("&a&l[+ criar]", "/aredeem criar ", "/aredeem criar <CÓDIGO> [tempo] [mundo] [usos]"));
                out.add(nav.centered());
                out.add(rule(null));
            }
        }
    }

    // ------------------------------------------------------------------ código

    private void code(final CommandSender sender, final String code, String[] rest) {
        if (rest.length == 0) {
            panel(sender, code);
            return;
        }
        String action = CODE.get(lower(rest[0]));
        if (action == null) {
            throw new UsageException("Ação desconhecida: " + rest[0] + ". Use: " + join(CODE_TAB, ", "));
        }
        if ("add".equals(action)) {
            need(rest, 2, "/aredeem codigo " + code + " add <itens|comando|mensagem|anuncio> ...");
            String kind = lower(rest[1]);
            if (kind.startsWith("ite")) {
                editor.open(player(sender), code, RewardEditor.Mode.ADD);
            } else if (kind.startsWith("com") || kind.startsWith("cmd")) {
                need(rest, 3, "/aredeem codigo " + code + " add comando <comando com %player%>");
                addReward(sender, code, "command:" + stripSlash(joinFrom(rest, 2)));
            } else if (kind.startsWith("men") || kind.startsWith("msg") || kind.startsWith("mes")) {
                need(rest, 3, "/aredeem codigo " + code + " add mensagem <texto>");
                addReward(sender, code, "message:" + joinFrom(rest, 2));
            } else if (kind.startsWith("anu") || kind.startsWith("bro")) {
                need(rest, 3, "/aredeem codigo " + code + " add anuncio <texto>");
                addReward(sender, code, "broadcast:" + joinFrom(rest, 2));
            } else {
                throw new UsageException("Use add itens, add comando, add mensagem ou add anuncio.");
            }
        } else if ("edit".equals(action)) {
            if (rest.length > 1 && !lower(rest[1]).startsWith("ite")) {
                throw new UsageException("Por enquanto só dá para editar os itens: /aredeem codigo " + code + " edit itens");
            }
            editor.open(player(sender), code, RewardEditor.Mode.EDIT);
        } else if ("rewards".equals(action)) {
            rewards(sender, code);
        } else if ("remove".equals(action)) {
            need(rest, 2, "/aredeem codigo " + code + " remover <nº>");
            removeReward(sender, code, parsePositive(rest[1], "número") - 1);
        } else if ("time".equals(action)) {
            need(rest, 2, "/aredeem codigo " + code + " tempo <30s|10m|12h|3d|2w|nunca>");
            final long expires = parseExpire(lower(rest[1]));
            simple(sender, code, new Change() {
                @Override
                public boolean apply(SqlRedeemRepository repo) throws Exception {
                    return repo.setExpiresAt(code, expires);
                }
            }, "&aValidade de " + code + ": &f" + date(expires));
        } else if ("world".equals(action)) {
            need(rest, 2, "/aredeem codigo " + code + " mundo <aqui|grupo|todos|grupo:nome|mundo:nome ...>");
            final List<String> worlds = new ArrayList<String>();
            for (int i = 1; i < rest.length; i++) {
                worlds.addAll(resolveWorlds(sender, rest[i]));
            }
            simple(sender, code, new Change() {
                @Override
                public boolean apply(SqlRedeemRepository repo) throws Exception {
                    return repo.setWorlds(code, worlds);
                }
            }, "&aMundos de " + code + ": &f" + worldsLabel(worlds));
        } else if ("uses".equals(action)) {
            need(rest, 2, "/aredeem codigo " + code + " usos <n|ilimitado>");
            final int uses = parseUses(lower(rest[1]));
            simple(sender, code, new Change() {
                @Override
                public boolean apply(SqlRedeemRepository repo) throws Exception {
                    return repo.setMaxUses(code, uses);
                }
            }, "&aLimite de " + code + ": &f" + (uses < 0 ? "ilimitado" : uses + " usos"));
        } else if ("enable".equals(action) || "disable".equals(action)) {
            final boolean on = "enable".equals(action);
            simple(sender, code, new Change() {
                @Override
                public boolean apply(SqlRedeemRepository repo) throws Exception {
                    return repo.setEnabled(code, on);
                }
            }, on ? "&aCódigo " + code + " ativado." : "&eCódigo " + code + " desativado.");
        } else if ("history".equals(action)) {
            history(sender, code);
        } else if ("reset".equals(action)) {
            need(rest, 2, "/aredeem codigo " + code + " resetar <jogador>");
            final String name = rest[1];
            db(sender, new Job() {
                @Override
                public void run(SqlRedeemRepository repo, List<Line> out) throws Exception {
                    out.add(text(repo.resetPlayer(code, name) ? "&a" + name + " pode resgatar " + code + " de novo."
                            : "&c" + name + " não resgatou " + code + "."));
                }
            });
        } else if ("delete".equals(action)) {
            if (rest.length < 2 || !"confirmar".equals(lower(rest[1])) && !"confirm".equals(lower(rest[1]))) {
                send(sender, note("&eApagar &f" + code + "&e remove o código e as recompensas. ")
                        .and(click("&c&l[confirmar]", "/aredeem codigo " + code + " apagar confirmar", "Apagar de vez")));
                return;
            }
            simple(sender, code, new Change() {
                @Override
                public boolean apply(SqlRedeemRepository repo) throws Exception {
                    return repo.delete(code);
                }
            }, "&aCódigo " + code + " apagado.");
        }
    }

    private void panel(final CommandSender sender, final String code) {
        db(sender, new Job() {
            @Override
            public void run(SqlRedeemRepository repo, List<Line> out) throws Exception {
                RedeemCodeData d = repo.find(code);
                if (d == null) {
                    out.add(note("&cCódigo &f" + code + "&c não encontrado. ")
                            .and(suggest("&a[criar]", "/aredeem criar " + code + " ", "Criar " + code)));
                    return;
                }
                renderPanel(d, System.currentTimeMillis(), out);
            }
        });
    }

    static void renderPanel(RedeemCodeData d, long now, List<Line> out) {
        String code = d.code;
        String base = "/aredeem codigo " + code + " ";
        {
            {
                out.add(rule("&6&l" + d.code));
                out.add(text(stateColor(d, now) + SQUARE + " " + stateColor(d, now) + "&l" + state(d, now).toUpperCase(Locale.ROOT)).centered());
                out.add(field("Usos", "&f" + usesLabel(d)).and(suggest(EDIT_BTN, base + "usos ", "Número ou ilimitado")));
                out.add(field("Expira", "&f" + date(d.expiresAt)).and(suggest(EDIT_BTN, base + "tempo ", "30s, 10m, 12h, 3d, 2w ou nunca")));
                out.add(field("Mundos", "&f" + worldsShort(d.worlds)).and(suggest(EDIT_BTN, base + "mundo ", "aqui, grupo, todos, grupo:nome ou mundo:nome")));
                out.add(field("Resgates", "&f" + d.uses).and(click("&8[&ehistórico&8]", base + "historico", "Últimos resgates")));
                out.add(thin());
                out.add(text("&7Recompensas &8(&f" + d.rewards.size() + "&8)").centered());
                addRewardLines(out, code, d.rewards);
                out.add(thin());
                out.add(click("&b&l[+ itens]", base + "add itens", "Abre um baú: coloque os itens e feche")
                        .and(text("  "))
                        .and(click("&b&l[editar itens]", base + "edit itens", "Abre um baú com os itens atuais"))
                        .and(text("  "))
                        .and(suggest("&d&l[+ comando]", base + "add comando ", "Use %player% para o nome do jogador")).centered());
                out.add((d.enabled ? click("&e[desativar]", base + "desativar", "Ninguém consegue resgatar enquanto estiver desativado")
                                : click("&a[ativar]", base + "ativar", "Liberar o resgate"))
                        .and(text("   "))
                        .and(click("&7[todos os códigos]", "/aredeem codigos", "Voltar para a lista"))
                        .and(text("   "))
                        .and(click("&c[apagar]", base + "apagar", "Pede confirmação")).centered());
                out.add(rule(null));
            }
        }
    }

    private void rewards(final CommandSender sender, final String code) {
        db(sender, new Job() {
            @Override
            public void run(SqlRedeemRepository repo, List<Line> out) throws Exception {
                RedeemCodeData d = repo.find(code);
                if (d == null) {
                    out.add(note("&cCódigo &f" + code + "&c não encontrado."));
                    return;
                }
                out.add(rule("&6&lRECOMPENSAS &8" + DOT + " &e" + code));
                addRewardLines(out, code, d.rewards);
                out.add(rule(null));
            }
        });
    }

    static void addRewardLines(List<Line> out, String code, List<String> rewards) {
        if (rewards.isEmpty()) {
            out.add(text("&8nenhuma ainda").centered());
        }
        for (int i = 0; i < rewards.size(); i++) {
            out.add(text("  " + column("&e" + (i + 1), 14) + "&8" + BAR + " " + RewardExecutor.describe(rewards.get(i)) + " ")
                    .and(click("&c[x]", "/aredeem codigo " + code + " remover " + (i + 1), "Remover esta recompensa")));
        }
    }

    private void addReward(CommandSender sender, final String code, final String reward) {
        db(sender, new Job() {
            @Override
            public void run(SqlRedeemRepository repo, List<Line> out) throws Exception {
                RedeemCodeData d = repo.find(code);
                if (d == null) {
                    out.add(note("&cCódigo &f" + code + "&c não encontrado."));
                    return;
                }
                List<String> list = new ArrayList<String>(d.rewards);
                list.add(reward);
                repo.setRewards(code, list);
                out.add(note("&aAdicionado a &f" + code + "&8: " + RewardExecutor.describe(reward) + " ")
                        .and(click("&e[painel]", "/aredeem codigo " + code, "Ver o código")));
            }
        });
    }

    private void removeReward(CommandSender sender, final String code, final int index) {
        db(sender, new Job() {
            @Override
            public void run(SqlRedeemRepository repo, List<Line> out) throws Exception {
                RedeemCodeData d = repo.find(code);
                if (d == null) {
                    out.add(note("&cCódigo &f" + code + "&c não encontrado."));
                    return;
                }
                if (index >= d.rewards.size()) {
                    out.add(note("&cNão existe recompensa #" + (index + 1) + "."));
                    return;
                }
                List<String> list = new ArrayList<String>(d.rewards);
                String removed = list.remove(index);
                repo.setRewards(code, list);
                out.add(note("&aRemovido&8: " + RewardExecutor.describe(removed)));
            }
        });
    }

    private void history(CommandSender sender, final String code) {
        db(sender, new Job() {
            @Override
            public void run(SqlRedeemRepository repo, List<Line> out) throws Exception {
                List<RedemptionEntry> list = repo.history(code, 12);
                out.add(rule("&6&lHISTÓRICO &8" + DOT + " &e" + code));
                for (RedemptionEntry e : list) {
                    out.add(text("  " + column("&f" + e.playerName, 104) + column("&7" + date(e.redeemedAt), 96) + "&8" + e.ip + " ")
                            .and(click("&8[&eresetar&8]", "/aredeem codigo " + code + " resetar " + e.playerName, "Deixar resgatar de novo")));
                }
                if (list.isEmpty()) {
                    out.add(text("&8ninguém resgatou ainda").centered());
                }
                out.add(rule(null));
            }
        });
    }

    // ------------------------------------------------------------------ outros

    private void groups(CommandSender sender) {
        Map<String, Set<String>> all = plugin.worldGroups().allGroups();
        send(sender, rule("&6&lGRUPOS DE MUNDO"));
        for (Map.Entry<String, Set<String>> e : all.entrySet()) {
            send(sender, text("  &6" + SQUARE + " " + column("&f" + e.getKey(), 80) + "&7" + joinSorted(e.getValue())));
        }
        if (all.isEmpty()) {
            send(sender, text("&8nenhum; declare em gruposDeMundo no config.yml").centered());
        }
        if (sender instanceof Player) {
            WorldContext here = plugin.worldGroups().contextOf((Player) sender);
            send(sender, thin());
            send(sender, text("&7Você está em &f" + here.world() + " &8" + DOT + " &7grupos &f"
                    + (here.groups().isEmpty() ? "nenhum" : joinSorted(here.groups()))).centered());
        }
        send(sender, rule(null));
    }

    private void open(CommandSender sender, String name) {
        Player target = Bukkit.getPlayerExact(name);
        if (target == null) {
            throw new UsageException("Jogador " + name + " não está online.");
        }
        if (!plugin.bridge().hasMod(target)) {
            Chat.send(sender, NOTE + "&e" + target.getName() + " não está com o mod AkashicRedeemCode. Ele pode usar /resgatar <código>.");
            return;
        }
        plugin.bridge().openScreen(target);
        Chat.send(sender, NOTE + "&aTela aberta para " + target.getName() + ".");
    }

    private void help(CommandSender s) {
        for (Line l : helpLines()) {
            send(s, l);
        }
    }

    static List<Line> helpLines() {
        List<Line> out = new ArrayList<Line>();
        out.add(rule("&6&lAKASHIC &e&lREDEEM"));
        out.add(text("&7Administração de códigos").centered());
        out.add(text(" &6" + BULLET + " ").and(suggest("&e/aredeem criar &f<CÓDIGO>", "/aredeem criar ", "Ex.: /aredeem criar SKYBLOCK2027 3d grupo 100"))
                .and(text(" &7[tempo] [mundo] [usos]")));
        out.add(text("     &6tempo &f30s 10m 12h 3d 2w nunca"));
        out.add(text("     &6mundo &faqui &8" + DOT + " &fgrupo &8" + DOT + " &ftodos &8" + DOT + " &fgrupo:nome"));
        out.add(text(" &6" + BULLET + " ").and(click("&e/aredeem codigos", "/aredeem codigos", "Lista clicável")).and(text(" &7lista todos")));
        out.add(text(" &6" + BULLET + " ").and(suggest("&e/aredeem codigo &f<CÓDIGO>", "/aredeem codigo ", "Painel do código")).and(text(" &7painel com atalhos")));
        out.add(text("     &6add &fitens &8" + DOT + " &fcomando &8" + DOT + " &fmensagem   &6edit &fitens"));
        out.add(text("     &ftempo &8" + DOT + " &fmundo &8" + DOT + " &fusos &8" + DOT + " &fremover &8" + DOT + " &fapagar"));
        out.add(text(" &6" + BULLET + " ").and(click("&e/aredeem grupos", "/aredeem grupos", "Grupos de mundo"))
                .and(text(" &8" + DOT + " ")).and(suggest("&e/aredeem abrir", "/aredeem abrir ", "Abre a tela para um jogador"))
                .and(text(" &8" + DOT + " ")).and(click("&e/aredeem recarregar", "/aredeem recarregar", "Relê o config.yml")));
        out.add(rule(null));
        return out;
    }


    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        List<String> out = new ArrayList<String>();
        if (args.length == 1) {
            StringUtil.copyPartialMatches(args[0], ROOT_TAB, out);
            return out;
        }
        String root = ROOT.get(lower(args[0]));
        if ("open".equals(root) && args.length == 2) {
            List<String> names = new ArrayList<String>();
            for (Player p : Bukkit.getOnlinePlayers()) {
                names.add(p.getName());
            }
            StringUtil.copyPartialMatches(args[1], names, out);
        } else if ("create".equals(root) && args.length >= 3) {
            List<String> opts = new ArrayList<String>(Arrays.asList("1d", "3d", "7d", "12h", "nunca", "aqui", "grupo", "todos", "ilimitado"));
            addWorldOptions(opts);
            StringUtil.copyPartialMatches(args[args.length - 1], opts, out);
        } else if ("code".equals(root)) {
            if (args.length == 3) {
                StringUtil.copyPartialMatches(args[2], CODE_TAB, out);
            } else if (args.length == 4) {
                String a = CODE.get(lower(args[2]));
                if ("add".equals(a)) {
                    StringUtil.copyPartialMatches(args[3], Arrays.asList("itens", "comando", "mensagem", "anuncio"), out);
                } else if ("edit".equals(a)) {
                    StringUtil.copyPartialMatches(args[3], Collections.singletonList("itens"), out);
                } else if ("time".equals(a)) {
                    StringUtil.copyPartialMatches(args[3], Arrays.asList("1h", "12h", "1d", "3d", "7d", "30d", "nunca"), out);
                } else if ("uses".equals(a)) {
                    StringUtil.copyPartialMatches(args[3], Arrays.asList("1", "10", "100", "ilimitado"), out);
                }
            }
            if (args.length >= 4 && "world".equals(CODE.get(lower(args[2])))) {
                List<String> opts = new ArrayList<String>(Arrays.asList("aqui", "grupo", "todos"));
                addWorldOptions(opts);
                StringUtil.copyPartialMatches(args[args.length - 1], opts, out);
            }
        }
        return out;
    }

    private void addWorldOptions(List<String> opts) {
        for (String g : plugin.worldGroups().allGroups().keySet()) {
            opts.add("grupo:" + g);
        }
        for (World w : Bukkit.getWorlds()) {
            opts.add("mundo:" + w.getName().toLowerCase(Locale.ROOT));
        }
    }

    // ------------------------------------------------------------------ mundos

    /**
     * Traduz um argumento de mundo: {@code aqui} = mundo atual, {@code grupo} = grupos do mundo atual,
     * {@code todos} = sem restrição, {@code grupo:x}/{@code mundo:x} literais, nome solto = grupo se existir,
     * senão mundo. Aceita vários separados por vírgula.
     */
    private List<String> resolveWorlds(CommandSender sender, String arg) {
        List<String> out = new ArrayList<String>();
        for (String raw : arg.split(",")) {
            String a = lower(raw);
            if (a.isEmpty() || "todos".equals(a) || "qualquer".equals(a) || "global".equals(a) || "all".equals(a)) {
                continue;
            }
            if ("aqui".equals(a) || "este".equals(a) || "here".equals(a)) {
                out.add(WorldContext.WORLD_PREFIX + player(sender).getWorld().getName().toLowerCase(Locale.ROOT));
            } else if ("grupo".equals(a) || "group".equals(a)) {
                Set<String> groups = plugin.worldGroups().contextOf(player(sender)).groups();
                if (groups.isEmpty()) {
                    throw new UsageException("Seu mundo não está em nenhum grupo. Veja /aredeem grupos ou use 'aqui'.");
                }
                for (String g : groups) {
                    out.add(WorldContext.GROUP_PREFIX + g);
                }
            } else if (a.startsWith(WorldContext.WORLD_PREFIX) || a.startsWith(WorldContext.GROUP_PREFIX)) {
                out.add(a);
            } else if (plugin.worldGroups().allGroups().containsKey(a)) {
                out.add(WorldContext.GROUP_PREFIX + a);
            } else if (Bukkit.getWorld(raw.trim()) != null) {
                out.add(WorldContext.WORLD_PREFIX + a);
            } else {
                // Pode ser um grupo de outro servidor (MySQL compartilhado): vale para mundo ou grupo.
                out.add(a);
            }
        }
        return out;
    }

    private static String worldsLabel(List<String> worlds) {
        return worlds.isEmpty() ? "todos" : join(worlds, " ");
    }

    // ------------------------------------------------------------------ banco

    /** Trabalho de banco que produz linhas de resposta. */
    private interface Job {
        void run(SqlRedeemRepository repo, List<Line> out) throws Exception;
    }

    /** Alteração simples: true se o código existia. */
    private interface Change {
        boolean apply(SqlRedeemRepository repo) throws Exception;
    }

    private void simple(CommandSender sender, final String code, final Change change, final String ok) {
        db(sender, new Job() {
            @Override
            public void run(SqlRedeemRepository repo, List<Line> out) throws Exception {
                out.add(change.apply(repo)
                        ? note(ok + " ").and(click("&8[&epainel&8]", "/aredeem codigo " + code, "Ver o código"))
                        : note("&cCódigo &f" + code + "&c não encontrado."));
            }
        });
    }

    private void db(final CommandSender sender, final Job job) {
        RedeemService service = plugin.service();
        if (service == null) {
            Chat.send(sender, NOTE + "&cServiço de resgate indisponível.");
            return;
        }
        service.async(new RedeemService.DbTask() {
            @Override
            public void run(SqlRedeemRepository repo) throws Exception {
                final List<Line> out = new ArrayList<Line>();
                job.run(repo, out);
                plugin.sync(new Runnable() {
                    @Override
                    public void run() {
                        for (Line l : out) {
                            send(sender, l);
                        }
                    }
                });
            }

            @Override
            public void failed(Exception e) {
                Chat.send(sender, NOTE + "&cErro de banco: " + e.getMessage());
            }
        });
    }

    // ------------------------------------------------------------------ linhas

    /** Linha montada fora da thread principal e enviada nela. Pode ser centralizada. */
    static final class Line {
        final List<String[]> parts = new ArrayList<String[]>();
        boolean centered;

        Line and(Line other) {
            parts.addAll(other.parts);
            return this;
        }

        Line centered() {
            centered = true;
            return this;
        }
    }

    private static Line text(String t) {
        Line l = new Line();
        l.parts.add(new String[] {"text", t, null, null});
        return l;
    }

    private static Line click(String t, String command, String hover) {
        Line l = new Line();
        l.parts.add(new String[] {"run", t, command, hover});
        return l;
    }

    private static Line suggest(String t, String command, String hover) {
        Line l = new Line();
        l.parts.add(new String[] {"suggest", t, command, hover});
        return l;
    }

    /** Resposta curta de uma linha, com o selo do plugin. */
    private static Line note(String t) {
        return text(NOTE + t);
    }

    /** Régua com título centralizado (ou cheia, sem título). */
    private static Line rule(String title) {
        return text(ChatStyle.rule(title == null ? null : ChatStyle.color(title)));
    }

    private static Line thin() {
        return text(ChatStyle.thinRule());
    }

    /** "  Rótulo      valor " com os valores alinhados numa coluna. */
    private static Line field(String label, String value) {
        return text("  " + column("&7" + label, 62) + value + " ");
    }

    /** Texto seguido de espaços até ocupar {@code px} (alinha colunas na fonte proporcional). */
    private static String column(String text, int px) {
        String colored = ChatStyle.color(text);
        int w = ChatStyle.width(colored);
        return colored + (w < px ? ChatStyle.pad(px - w) : "§r ");
    }

    /** Texto final (com recuo) de cada linha, para prévias e testes. */
    static List<String> plain(List<Line> lines) {
        List<String> out = new ArrayList<String>();
        for (Line line : lines) {
            StringBuilder sb = new StringBuilder();
            for (String[] p : line.parts) {
                sb.append(ChatStyle.color(p[1]));
            }
            String text = sb.toString();
            out.add(line.centered ? ChatStyle.centerPad(ChatStyle.width(text)) + text : text);
        }
        return out;
    }

    private static void send(CommandSender to, Line line) {
        Chat.Line out = Chat.line();
        if (line.centered) {
            StringBuilder plain = new StringBuilder();
            for (String[] p : line.parts) {
                plain.append(ChatStyle.color(p[1]));
            }
            out.text(ChatStyle.centerPad(ChatStyle.width(plain.toString())));
        }
        for (String[] p : line.parts) {
            if ("run".equals(p[0])) {
                out.run(p[1], p[2], p[3]);
            } else if ("suggest".equals(p[0])) {
                out.suggest(p[1], p[2], p[3]);
            } else {
                out.text(p[1]);
            }
        }
        out.send(to);
    }

    private static String usesLabel(RedeemCodeData d) {
        return d.uses + "/" + (d.maxUses < 0 ? "∞" : String.valueOf(d.maxUses));
    }

    private static String worldsShort(List<String> worlds) {
        return worlds.isEmpty() ? "todos" : WorldContext.describe(worlds);
    }

    private static String humanDuration(String d) {
        String n = d.substring(0, d.length() - 1);
        switch (d.charAt(d.length() - 1)) {
            case 's': return n + " segundos";
            case 'm': return n + " minutos";
            case 'h': return n + " horas";
            case 'd': return n + " dias";
            default: return n + " semanas";
        }
    }

    // ------------------------------------------------------------------ util

    private static Player player(CommandSender sender) {
        if (!(sender instanceof Player)) {
            throw new UsageException("Só jogadores podem usar isso (precisa de um mundo ou de um inventário).");
        }
        return (Player) sender;
    }

    private static String code(String raw) {
        String code = CodeFormat.normalize(raw);
        if (!CodeFormat.isValid(code)) {
            throw new UsageException("Código inválido. Use A-Z, 0-9, _ e -, até " + CodeFormat.MAX_LENGTH + " caracteres.");
        }
        return code;
    }

    private static void need(String[] args, int n, String usage) {
        if (args.length < n) {
            throw new UsageException("Uso: " + usage);
        }
    }

    private static int parsePositive(String s, String what) {
        try {
            int v = Integer.parseInt(s);
            if (v < 1 || v > 100000) {
                throw new UsageException("Valor fora do intervalo para " + what + ": " + s);
            }
            return v;
        } catch (NumberFormatException e) {
            throw new UsageException("Número inválido para " + what + ": " + s);
        }
    }

    private static int parseUses(String s) {
        if ("ilimitado".equals(s) || "infinito".equals(s) || "-1".equals(s)) {
            return -1;
        }
        int v;
        try {
            v = Integer.parseInt(s);
        } catch (NumberFormatException e) {
            throw new UsageException("Número de usos inválido: " + s);
        }
        if (v <= 0) {
            // Antes 0 virava "ilimitado" sem aviso: o oposto do que quem digita 0 espera.
            throw new UsageException("Usos precisa ser 1 ou mais. Para sem limite, use: ilimitado");
        }
        return v;
    }

    /** "nunca" ou duração: 30s, 10m, 12h, 3d, 2w. Devolve o instante de expiração (0 = nunca). */
    static long parseExpire(String v) {
        return parseExpire(v, System.currentTimeMillis());
    }

    static long parseExpire(String v, long now) {
        if ("never".equals(v) || "nunca".equals(v) || "0".equals(v)) {
            return 0L;
        }
        if (!DURATION.matcher(v).matches()) {
            throw new UsageException("Tempo inválido: " + v + " (use 30s, 10m, 12h, 3d, 2w ou nunca)");
        }
        String digits = v.substring(0, v.length() - 1);
        if (digits.length() > 6) {
            throw new UsageException("Tempo grande demais: " + v + " (máximo 999999 de cada unidade)");
        }
        long n = Long.parseLong(digits);
        long unit;
        switch (v.charAt(v.length() - 1)) {
            case 's': unit = 1_000L; break;
            case 'm': unit = 60_000L; break;
            case 'h': unit = 3_600_000L; break;
            case 'd': unit = 86_400_000L; break;
            default: unit = 604_800_000L; break;
        }
        // Até 999999 semanas: cabe com folga num long, sem estourar para negativo (que viraria "nunca").
        return now + n * unit;
    }

    private static String state(RedeemCodeData d, long now) {
        if (!d.enabled) {
            return "desativado";
        }
        if (d.isExpired(now)) {
            return "expirado";
        }
        if (!d.hasUsesLeft()) {
            return "esgotado";
        }
        return "ativo";
    }

    private static String stateColor(RedeemCodeData d, long now) {
        return "ativo".equals(state(d, now)) ? "&a" : "&c";
    }

    private static String date(long t) {
        return t <= 0 ? "nunca" : new SimpleDateFormat("dd/MM/yyyy HH:mm").format(new Date(t));
    }

    private static String stripSlash(String cmd) {
        String c = cmd.trim();
        return c.startsWith("/") ? c.substring(1) : c;
    }

    private static String lower(String s) {
        return s == null ? "" : s.trim().toLowerCase(Locale.ROOT);
    }

    private static String joinFrom(String[] a, int from) {
        StringBuilder sb = new StringBuilder();
        for (int i = from; i < a.length; i++) {
            if (sb.length() > 0) {
                sb.append(' ');
            }
            sb.append(a[i]);
        }
        return sb.toString();
    }

    private static String joinSorted(Set<String> set) {
        List<String> l = new ArrayList<String>(set);
        Collections.sort(l);
        return join(l, ", ");
    }

    private static String join(List<String> l, String sep) {
        StringBuilder sb = new StringBuilder();
        for (String s : l) {
            if (sb.length() > 0) {
                sb.append(sep);
            }
            sb.append(s);
        }
        return sb.toString();
    }

    /** Erro de uso: a mensagem vai para quem digitou o comando. */
    static final class UsageException extends RuntimeException {
        UsageException(String message) {
            super(message);
        }
    }
}
