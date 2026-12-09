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
    private static final int PAGE = 10;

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
            Chat.send(sender, "&c" + e.getMessage());
        }
        return true;
    }

    private void execute(CommandSender sender, String[] args) {
        String action = args.length == 0 ? "help" : ROOT.get(lower(args[0]));
        if (action == null) {
            Chat.send(sender, "&cSubcomando desconhecido: " + args[0]);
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
            Chat.send(sender, plugin.settings().messageReloaded);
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
                timeText = expires == 0 ? "nunca" : a;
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
                    out.add(text("&cO código " + code + " já existe. ").and(click("&e[abrir painel]", "/aredeem codigo " + code, "Ver o código")));
                    return;
                }
                if (!whitelist.isEmpty()) {
                    repo.setWorlds(code, whitelist);
                }
                out.add(text("&aCódigo &e" + code + "&a criado."));
                out.add(text(" &7Validade: &f" + timeLabel + " &7· Mundos: &f" + worldsLabel(whitelist)
                        + " &7· Usos: &f" + (maxUses < 0 ? "ilimitado" : String.valueOf(maxUses))));
                out.add(text(" &7Agora adicione recompensas: ")
                        .and(click("&b[+ itens]", "/aredeem codigo " + code + " add itens", "Abre um baú: coloque os itens e feche"))
                        .and(text(" "))
                        .and(suggest("&d[+ comando]", "/aredeem codigo " + code + " add comando ", "Ex.: eco give %player% 50000")));
            }
        });
    }

    // ------------------------------------------------------------------ listar

    private void list(final CommandSender sender, final int page) {
        db(sender, new Job() {
            @Override
            public void run(SqlRedeemRepository repo, List<Line> out) throws Exception {
                List<RedeemCodeData> all = repo.list();
                int pages = Math.max(1, (all.size() + PAGE - 1) / PAGE);
                int p = Math.min(page, pages);
                out.add(text("&6&lCódigos &7(" + all.size() + ") página " + p + "/" + pages + "  ")
                        .and(suggest("&a[+ criar]", "/aredeem criar ", "/aredeem criar <CÓDIGO> [tempo] [mundo] [usos]")));
                long now = System.currentTimeMillis();
                for (int i = (p - 1) * PAGE; i < Math.min(all.size(), p * PAGE); i++) {
                    RedeemCodeData d = all.get(i);
                    out.add(text(" ")
                            .and(click(stateColor(d, now) + d.code, "/aredeem codigo " + d.code, "Abrir painel de " + d.code))
                            .and(text(" &7" + state(d, now) + " · " + d.uses + "/" + (d.maxUses < 0 ? "∞" : d.maxUses)
                                    + " · " + d.rewards.size() + " recompensa(s)" + (d.worlds.isEmpty() ? "" : " · " + WorldContext.describe(d.worlds)))));
                }
                if (all.isEmpty()) {
                    out.add(text(" &7Nenhum código ainda."));
                }
                if (pages > 1) {
                    Line nav = text(" ");
                    if (p > 1) {
                        nav.and(click("&e« anterior", "/aredeem codigos " + (p - 1), "Página " + (p - 1))).and(text("  "));
                    }
                    if (p < pages) {
                        nav.and(click("&epróxima »", "/aredeem codigos " + (p + 1), "Página " + (p + 1)));
                    }
                    out.add(nav);
                }
            }
        });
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
                send(sender, text("&eApagar " + code + " remove o código e as recompensas dele. ")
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
                    out.add(text("&cCódigo " + code + " não encontrado. ")
                            .and(suggest("&a[criar]", "/aredeem criar " + code + " ", "Criar " + code)));
                    return;
                }
                long now = System.currentTimeMillis();
                String base = "/aredeem codigo " + code + " ";
                out.add(text("&6&l" + d.code + " " + stateColor(d, now) + "(" + state(d, now) + ")"));
                out.add(text(" &7Usos: &f" + d.uses + "/" + (d.maxUses < 0 ? "∞" : d.maxUses) + " ")
                        .and(suggest("&8[mudar]", base + "usos ", "Número ou ilimitado")));
                out.add(text(" &7Expira: &f" + date(d.expiresAt) + " ")
                        .and(suggest("&8[mudar]", base + "tempo ", "30s, 10m, 12h, 3d, 2w ou nunca")));
                out.add(text(" &7Mundos: &f" + worldsLabel(d.worlds) + " ")
                        .and(suggest("&8[mudar]", base + "mundo ", "aqui, grupo, todos, grupo:nome ou mundo:nome")));
                out.add(text(" &7Recompensas (" + d.rewards.size() + "):"));
                addRewardLines(out, code, d.rewards);
                out.add(text(" ")
                        .and(click("&b[+ itens]", base + "add itens", "Abre um baú: coloque os itens e feche"))
                        .and(text(" "))
                        .and(click("&b[editar itens]", base + "edit itens", "Abre um baú com os itens atuais"))
                        .and(text(" "))
                        .and(suggest("&d[+ comando]", base + "add comando ", "Use %player% para o nome do jogador")));
                out.add(text(" ")
                        .and(d.enabled ? click("&e[desativar]", base + "desativar", "Ninguém consegue resgatar enquanto estiver desativado")
                                : click("&a[ativar]", base + "ativar", "Liberar o resgate"))
                        .and(text(" "))
                        .and(click("&7[histórico]", base + "historico", "Últimos resgates"))
                        .and(text(" "))
                        .and(click("&c[apagar]", base + "apagar", "Pede confirmação")));
            }
        });
    }

    private void rewards(final CommandSender sender, final String code) {
        db(sender, new Job() {
            @Override
            public void run(SqlRedeemRepository repo, List<Line> out) throws Exception {
                RedeemCodeData d = repo.find(code);
                if (d == null) {
                    out.add(text("&cCódigo " + code + " não encontrado."));
                    return;
                }
                out.add(text("&6Recompensas de &e" + code + "&6:"));
                addRewardLines(out, code, d.rewards);
            }
        });
    }

    private void addRewardLines(List<Line> out, String code, List<String> rewards) {
        if (rewards.isEmpty()) {
            out.add(text("  &c(nenhuma)"));
        }
        for (int i = 0; i < rewards.size(); i++) {
            out.add(text("  &e#" + (i + 1) + " " + RewardExecutor.describe(rewards.get(i)) + " ")
                    .and(click("&c[x]", "/aredeem codigo " + code + " remover " + (i + 1), "Remover esta recompensa")));
        }
    }

    private void addReward(CommandSender sender, final String code, final String reward) {
        db(sender, new Job() {
            @Override
            public void run(SqlRedeemRepository repo, List<Line> out) throws Exception {
                RedeemCodeData d = repo.find(code);
                if (d == null) {
                    out.add(text("&cCódigo " + code + " não encontrado."));
                    return;
                }
                List<String> list = new ArrayList<String>(d.rewards);
                list.add(reward);
                repo.setRewards(code, list);
                out.add(text("&aAdicionado a " + code + ": " + RewardExecutor.describe(reward) + " ")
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
                    out.add(text("&cCódigo " + code + " não encontrado."));
                    return;
                }
                if (index >= d.rewards.size()) {
                    out.add(text("&cNão existe recompensa #" + (index + 1) + "."));
                    return;
                }
                List<String> list = new ArrayList<String>(d.rewards);
                String removed = list.remove(index);
                repo.setRewards(code, list);
                out.add(text("&aRemovido: " + RewardExecutor.describe(removed)));
            }
        });
    }

    private void history(CommandSender sender, final String code) {
        db(sender, new Job() {
            @Override
            public void run(SqlRedeemRepository repo, List<Line> out) throws Exception {
                List<RedemptionEntry> list = repo.history(code, 15);
                out.add(text("&6Últimos resgates de &e" + code + "&6:"));
                for (RedemptionEntry e : list) {
                    out.add(text(" &f" + e.playerName + " &7" + date(e.redeemedAt) + " &8" + e.ip + " ")
                            .and(click("&8[resetar]", "/aredeem codigo " + code + " resetar " + e.playerName, "Deixar resgatar de novo")));
                }
                if (list.isEmpty()) {
                    out.add(text(" &7(nenhum)"));
                }
            }
        });
    }

    // ------------------------------------------------------------------ outros

    private void groups(CommandSender sender) {
        Map<String, Set<String>> all = plugin.worldGroups().allGroups();
        Chat.send(sender, "&6Grupos de mundo (" + all.size() + "):");
        for (Map.Entry<String, Set<String>> e : all.entrySet()) {
            Chat.send(sender, " &egrupo:" + e.getKey() + " &7" + joinSorted(e.getValue()));
        }
        if (all.isEmpty()) {
            Chat.send(sender, " &7(nenhum; declare em gruposDeMundo no config.yml)");
        }
        if (sender instanceof Player) {
            WorldContext here = plugin.worldGroups().contextOf((Player) sender);
            Chat.send(sender, "&7Você está em &fmundo:" + here.world() + "&7, grupos: &f"
                    + (here.groups().isEmpty() ? "nenhum" : joinSorted(here.groups())));
        }
    }

    private void open(CommandSender sender, String name) {
        Player target = Bukkit.getPlayerExact(name);
        if (target == null) {
            throw new UsageException("Jogador " + name + " não está online.");
        }
        if (!plugin.bridge().hasMod(target)) {
            Chat.send(sender, "&e" + target.getName() + " não está com o mod AkashicRedeemCode. Ele pode usar /resgatar <código>.");
            return;
        }
        plugin.bridge().openScreen(target);
        Chat.send(sender, "&aTela aberta para " + target.getName() + ".");
    }

    private void help(CommandSender s) {
        Chat.send(s, "&6&lAkashicRedeemCode &7- administração");
        send(s, text(" ").and(suggest("&e/aredeem criar <CÓDIGO> [tempo] [mundo] [usos]", "/aredeem criar ",
                "Ex.: /aredeem criar SKYBLOCK2027 3d grupo 100")));
        Chat.send(s, "   &7tempo: 30s 10m 12h 3d 2w nunca · mundo: aqui, grupo, todos, grupo:nome, mundo:nome");
        send(s, text(" ").and(click("&e/aredeem codigos", "/aredeem codigos", "Lista clicável")).and(text(" &7lista todos")));
        send(s, text(" ").and(suggest("&e/aredeem codigo <CÓDIGO>", "/aredeem codigo ", "Painel do código")).and(text(" &7painel com atalhos")));
        Chat.send(s, "   &7add itens &8(baú)&7 · add comando /eco give %player% 50000 · edit itens");
        Chat.send(s, "   &7tempo · mundo · usos · remover <nº> · ativar · desativar · historico · resetar <jogador> · apagar");
        Chat.send(s, " &e/aredeem grupos &7· &e/aredeem abrir <jogador> &7· &e/aredeem recarregar");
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
                        ? text(ok + " ").and(click("&e[painel]", "/aredeem codigo " + code, "Ver o código"))
                        : text("&cCódigo " + code + " não encontrado."));
            }
        });
    }

    private void db(final CommandSender sender, final Job job) {
        RedeemService service = plugin.service();
        if (service == null) {
            Chat.send(sender, "&cServiço de resgate indisponível.");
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
                Chat.send(sender, "&cErro de banco: " + e.getMessage());
            }
        });
    }

    // ------------------------------------------------------------------ linhas

    /** Linha montada fora da thread principal e enviada nela. */
    private static final class Line {
        final List<String[]> parts = new ArrayList<String[]>();

        Line and(Line other) {
            parts.addAll(other.parts);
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

    private static void send(CommandSender to, Line line) {
        Chat.Line out = Chat.line();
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
        try {
            int v = Integer.parseInt(s);
            return v <= 0 ? -1 : v;
        } catch (NumberFormatException e) {
            throw new UsageException("Número de usos inválido: " + s);
        }
    }

    /** "nunca" ou duração: 30s, 10m, 12h, 3d, 2w. Devolve o instante de expiração (0 = nunca). */
    static long parseExpire(String v) {
        if ("never".equals(v) || "nunca".equals(v) || "0".equals(v)) {
            return 0L;
        }
        if (!DURATION.matcher(v).matches()) {
            throw new UsageException("Tempo inválido: " + v + " (use 30s, 10m, 12h, 3d, 2w ou nunca)");
        }
        long n = Long.parseLong(v.substring(0, v.length() - 1));
        long unit;
        switch (v.charAt(v.length() - 1)) {
            case 's': unit = 1_000L; break;
            case 'm': unit = 60_000L; break;
            case 'h': unit = 3_600_000L; break;
            case 'd': unit = 86_400_000L; break;
            default: unit = 604_800_000L; break;
        }
        return System.currentTimeMillis() + n * unit;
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
