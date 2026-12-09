package com.akashic.redeemcode.server.command;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Arrays;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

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
import com.akashic.redeemcode.server.RedeemConfig;
import com.akashic.redeemcode.server.RedeemService;
import com.akashic.redeemcode.server.storage.RedeemCodeData;
import com.akashic.redeemcode.server.storage.RedemptionEntry;
import com.akashic.redeemcode.server.storage.SqlRedeemRepository;
import com.akashic.redeemcode.server.storage.WorldContext;

/** {@code /aredeem}: administração dos códigos. Permissão {@code akashicredeemcode.admin}. */
public final class AdminCommand implements CommandExecutor, TabCompleter {

    private static final List<String> SUBS = Arrays.asList("create", "delete", "list", "info", "enable", "disable",
            "setuses", "setexpire", "addreward", "delreward", "rewards", "history", "reset", "open", "reload", "worlds", "groups");

    /** Subcomandos em português (o que aparece na ajuda e no Tab) → nome interno. */
    private static final Map<String, String> PT = new LinkedHashMap<String, String>();

    static {
        PT.put("criar", "create");
        PT.put("addrecompensa", "addreward");
        PT.put("delrecompensa", "delreward");
        PT.put("recompensas", "rewards");
        PT.put("info", "info");
        PT.put("listar", "list");
        PT.put("ativar", "enable");
        PT.put("desativar", "disable");
        PT.put("usos", "setuses");
        PT.put("validade", "setexpire");
        PT.put("mundos", "worlds");
        PT.put("grupos", "groups");
        PT.put("historico", "history");
        PT.put("resetar", "reset");
        PT.put("apagar", "delete");
        PT.put("abrir", "open");
        PT.put("recarregar", "reload");
    }

    /** Aceita o nome em português (ou o antigo em inglês) e devolve o nome interno. */
    private static String canonical(String typed) {
        String t = typed.toLowerCase(Locale.ROOT);
        if ("histórico".equals(t)) {
            t = "historico";
        }
        String mapped = PT.get(t);
        return mapped != null ? mapped : t;
    }

    private final AkashicRedeemPlugin plugin;

    public AdminCommand(AkashicRedeemPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        try {
            execute(sender, args);
        } catch (UsageException e) {
            send(sender, "&c" + e.getMessage());
        }
        return true;
    }

    private void execute(final CommandSender sender, String[] args) {
        if (args.length == 0) {
            help(sender);
            return;
        }
        String sub = canonical(args[0]);
        RedeemService service = plugin.service();
        if ("reload".equals(sub)) {
            plugin.reloadSettings();
            send(sender, plugin.settings().messageReloaded);
            return;
        }
        if ("open".equals(sub)) {
            need(args, 2, "/aredeem abrir <jogador>");
            Player target = Bukkit.getPlayerExact(args[1]);
            if (target == null) {
                throw new UsageException("Jogador " + args[1] + " não está online.");
            }
            if (!plugin.bridge().hasMod(target)) {
                send(sender, "&e" + target.getName() + " não está com o mod AkashicRedeemCode. Ele pode usar /resgatar <código>.");
                return;
            }
            plugin.bridge().openScreen(target);
            send(sender, "&aTela aberta para " + target.getName() + ".");
            return;
        }
        if ("groups".equals(sub)) {
            Map<String, Set<String>> all = plugin.worldGroups().allGroups();
            send(sender, "&6Grupos de mundo (" + all.size() + "):");
            for (Map.Entry<String, Set<String>> e : all.entrySet()) {
                send(sender, " &egrupo:" + e.getKey() + " &7" + joinSorted(e.getValue()));
            }
            if (all.isEmpty()) {
                send(sender, " &7(nenhum; declare em gruposDeMundo no config.yml)");
            }
            if (sender instanceof Player) {
                WorldContext here = plugin.worldGroups().contextOf((Player) sender);
                send(sender, "&7Você está em &fmundo:" + here.world() + "&7, grupos: &f"
                        + (here.groups().isEmpty() ? "nenhum" : joinSorted(here.groups())));
            }
            return;
        }
        if ("list".equals(sub)) {
            run(service, sender, new Job() {
                @Override
                public List<String> run(SqlRedeemRepository repo) throws Exception {
                    List<String> out = new ArrayList<String>();
                    List<RedeemCodeData> all = repo.list();
                    out.add("&6Códigos (" + all.size() + "):");
                    long now = System.currentTimeMillis();
                    for (RedeemCodeData d : all) {
                        out.add(" &e" + d.code + " &7" + state(d, now) + " &7usos " + d.uses + "/" + (d.maxUses < 0 ? "∞" : d.maxUses));
                    }
                    return out;
                }
            });
            return;
        }
        if (SUBS.indexOf(sub) < 0) {
            help(sender);
            return;
        }
        need(args, 2, "/aredeem " + args[0].toLowerCase(Locale.ROOT) + " <código> ...");
        final String code = CodeFormat.normalize(args[1]);
        if (!CodeFormat.isValid(code)) {
            throw new UsageException("Código inválido. Use A-Z, 0-9, _ e -, até " + CodeFormat.MAX_LENGTH + " caracteres.");
        }

        if ("create".equals(sub)) {
            final int maxUses = args.length > 2 ? parseUses(args[2]) : -1;
            final long expires = args.length > 3 ? parseExpire(args[3]) : 0L;
            run(service, sender, new Job() {
                @Override
                public List<String> run(SqlRedeemRepository repo) throws Exception {
                    boolean ok = repo.create(code, maxUses, expires, System.currentTimeMillis());
                    return lines(ok ? "&aCódigo &e" + code + "&a criado. Adicione recompensas com /aredeem addrecompensa " + code + " <recompensa>"
                            : "&cO código " + code + " já existe.");
                }
            });
        } else if ("delete".equals(sub)) {
            run(service, sender, new Job() {
                @Override
                public List<String> run(SqlRedeemRepository repo) throws Exception {
                    return lines(repo.delete(code) ? "&aCódigo " + code + " apagado." : "&cCódigo não encontrado.");
                }
            });
        } else if ("enable".equals(sub) || "disable".equals(sub)) {
            final boolean enable = "enable".equals(sub);
            run(service, sender, new Job() {
                @Override
                public List<String> run(SqlRedeemRepository repo) throws Exception {
                    return lines(repo.setEnabled(code, enable) ? "&aCódigo " + code + (enable ? " ativado." : " desativado.") : "&cCódigo não encontrado.");
                }
            });
        } else if ("setuses".equals(sub)) {
            need(args, 3, "/aredeem usos <código> <máximo|-1>");
            final int maxUses = parseUses(args[2]);
            run(service, sender, new Job() {
                @Override
                public List<String> run(SqlRedeemRepository repo) throws Exception {
                    return lines(repo.setMaxUses(code, maxUses) ? "&aLimite atualizado." : "&cCódigo não encontrado.");
                }
            });
        } else if ("worlds".equals(sub)) {
            need(args, 3, "/aredeem mundos <código> <grupo:nome|mundo:nome ...|limpar>");
            final List<String> list = new ArrayList<String>();
            if (!"limpar".equalsIgnoreCase(args[2]) && !"clear".equalsIgnoreCase(args[2])) {
                for (int i = 2; i < args.length; i++) {
                    String e = args[i].trim();
                    if (!e.isEmpty()) {
                        list.add(e.toLowerCase(Locale.ROOT));
                    }
                }
            }
            run(service, sender, new Job() {
                @Override
                public List<String> run(SqlRedeemRepository repo) throws Exception {
                    if (!repo.setWorlds(code, list)) {
                        return lines("&cCódigo não encontrado.");
                    }
                    return lines(list.isEmpty() ? "&aCódigo " + code + " liberado em qualquer mundo."
                            : "&aCódigo " + code + " só vale em: &f" + join(list, " "));
                }
            });
        } else if ("setexpire".equals(sub)) {
            need(args, 3, "/aredeem validade <código> <7d|12h|30m|nunca>");
            final long expires = parseExpire(args[2]);
            run(service, sender, new Job() {
                @Override
                public List<String> run(SqlRedeemRepository repo) throws Exception {
                    return lines(repo.setExpiresAt(code, expires) ? "&aValidade atualizada: " + date(expires) : "&cCódigo não encontrado.");
                }
            });
        } else if ("addreward".equals(sub)) {
            need(args, 3, "/aredeem addrecompensa <código> <command:...|item:modid:nome:meta:qtd|message:...>");
            final String reward = joinFrom(args, 2);
            if (reward.indexOf(':') <= 0) {
                throw new UsageException("Recompensa precisa de tipo, ex.: command:eco give {player} 100");
            }
            run(service, sender, new Job() {
                @Override
                public List<String> run(SqlRedeemRepository repo) throws Exception {
                    RedeemCodeData d = repo.find(code);
                    if (d == null) {
                        return lines("&cCódigo não encontrado.");
                    }
                    List<String> list = new ArrayList<String>(d.rewards);
                    list.add(reward);
                    repo.setRewards(code, list);
                    return lines("&aRecompensa #" + list.size() + " adicionada.");
                }
            });
        } else if ("delreward".equals(sub)) {
            need(args, 3, "/aredeem delrecompensa <código> <número>");
            final int index = parseIndex(args[2]) - 1;
            run(service, sender, new Job() {
                @Override
                public List<String> run(SqlRedeemRepository repo) throws Exception {
                    RedeemCodeData d = repo.find(code);
                    if (d == null) {
                        return lines("&cCódigo não encontrado.");
                    }
                    if (index >= d.rewards.size()) {
                        return lines("&cNão existe recompensa #" + (index + 1) + ".");
                    }
                    List<String> list = new ArrayList<String>(d.rewards);
                    String removed = list.remove(index);
                    repo.setRewards(code, list);
                    return lines("&aRemovida: &7" + removed);
                }
            });
        } else if ("info".equals(sub) || "rewards".equals(sub)) {
            run(service, sender, new Job() {
                @Override
                public List<String> run(SqlRedeemRepository repo) throws Exception {
                    RedeemCodeData d = repo.find(code);
                    if (d == null) {
                        return lines("&cCódigo não encontrado.");
                    }
                    List<String> out = new ArrayList<String>();
                    out.add("&6Código &e" + d.code + " &7(" + state(d, System.currentTimeMillis()) + ")");
                    out.add(" &7Usos: &f" + d.uses + "/" + (d.maxUses < 0 ? "∞" : d.maxUses));
                    out.add(" &7Criado: &f" + date(d.createdAt) + " &7Expira: &f" + date(d.expiresAt));
                    out.add(" &7Mundos: &f" + (d.worlds.isEmpty() ? "qualquer" : join(d.worlds, " ")));
                    out.add(" &7Recompensas:");
                    for (int i = 0; i < d.rewards.size(); i++) {
                        out.add("  &e#" + (i + 1) + " &f" + d.rewards.get(i));
                    }
                    if (d.rewards.isEmpty()) {
                        out.add("  &c(nenhuma)");
                    }
                    return out;
                }
            });
        } else if ("history".equals(sub)) {
            run(service, sender, new Job() {
                @Override
                public List<String> run(SqlRedeemRepository repo) throws Exception {
                    List<RedemptionEntry> list = repo.history(code, 15);
                    List<String> out = new ArrayList<String>();
                    out.add("&6Últimos resgates de &e" + code + "&6:");
                    for (RedemptionEntry e : list) {
                        out.add(" &f" + e.playerName + " &7" + date(e.redeemedAt) + " &8" + e.ip);
                    }
                    if (list.isEmpty()) {
                        out.add(" &7(nenhum)");
                    }
                    return out;
                }
            });
        } else if ("reset".equals(sub)) {
            need(args, 3, "/aredeem resetar <código> <jogador>");
            final String name = args[2];
            run(service, sender, new Job() {
                @Override
                public List<String> run(SqlRedeemRepository repo) throws Exception {
                    return lines(repo.resetPlayer(code, name) ? "&a" + name + " pode resgatar " + code + " de novo." : "&cEsse jogador não resgatou esse código.");
                }
            });
        }
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        List<String> out = new ArrayList<String>();
        if (args.length == 1) {
            StringUtil.copyPartialMatches(args[0], PT.keySet(), out);
        } else if (args.length == 2 && "open".equals(canonical(args[0]))) {
            List<String> names = new ArrayList<String>();
            for (Player p : Bukkit.getOnlinePlayers()) {
                names.add(p.getName());
            }
            StringUtil.copyPartialMatches(args[1], names, out);
        } else if (args.length >= 3 && "worlds".equals(canonical(args[0]))) {
            List<String> options = new ArrayList<String>();
            options.add("limpar");
            for (String g : plugin.worldGroups().allGroups().keySet()) {
                options.add("grupo:" + g);
            }
            for (World w : Bukkit.getWorlds()) {
                options.add("mundo:" + w.getName().toLowerCase(Locale.ROOT));
            }
            StringUtil.copyPartialMatches(args[args.length - 1], options, out);
        } else if (args.length == 3 && "addreward".equals(canonical(args[0]))) {
            StringUtil.copyPartialMatches(args[2], Arrays.asList("command:", "player_command:", "item:", "message:", "broadcast:"), out);
        }
        return out;
    }

    // ------------------------------------------------------------------ util

    private interface Job {
        List<String> run(SqlRedeemRepository repo) throws Exception;
    }

    private void run(RedeemService service, final CommandSender sender, final Job job) {
        if (service == null) {
            send(sender, "&cServiço de resgate indisponível.");
            return;
        }
        service.async(new RedeemService.DbTask() {
            @Override
            public void run(SqlRedeemRepository repo) throws Exception {
                final List<String> out = job.run(repo);
                plugin.sync(new Runnable() {
                    @Override
                    public void run() {
                        for (String line : out) {
                            send(sender, line);
                        }
                    }
                });
            }

            @Override
            public void failed(Exception e) {
                send(sender, "&cErro de banco: " + e.getMessage());
            }
        });
    }

    private static void help(CommandSender s) {
        send(s, "&6AkashicRedeemCode &7- comandos:");
        send(s, " &e/aredeem criar <código> [usos|-1] [7d|12h|30m|nunca]");
        send(s, " &e/aredeem addrecompensa <código> <recompensa> &7| delrecompensa <código> <nº>");
        send(s, " &e/aredeem info|recompensas|historico|apagar|ativar|desativar <código>");
        send(s, " &e/aredeem usos <código> <n|-1> &7| validade <código> <tempo|nunca>");
        send(s, " &e/aredeem mundos <código> <grupo:nome|mundo:nome ...|limpar> &7| grupos");
        send(s, " &e/aredeem resetar <código> <jogador> &7| listar | abrir <jogador> | recarregar");
        send(s, " &7Recompensas: command:..., player_command:..., item:modid:nome:meta:qtd, message:..., broadcast:...");
    }

    private static void send(CommandSender sender, String msg) {
        sender.sendMessage(RedeemConfig.color(msg));
    }

    private static List<String> lines(String... l) {
        return Arrays.asList(l);
    }

    private static void need(String[] args, int n, String usage) {
        if (args.length < n) {
            throw new UsageException(usage);
        }
    }

    private static int parseIndex(String s) {
        try {
            int v = Integer.parseInt(s);
            if (v < 1 || v > 1000) {
                throw new UsageException("Número fora do intervalo: " + s);
            }
            return v;
        } catch (NumberFormatException e) {
            throw new UsageException("Número inválido: " + s);
        }
    }

    private static int parseUses(String s) {
        try {
            int v = Integer.parseInt(s);
            return v < 0 ? -1 : v;
        } catch (NumberFormatException e) {
            throw new UsageException("Número de usos inválido: " + s);
        }
    }

    /** "never", "0" ou duração tipo 30m, 12h, 7d, 2w. */
    static long parseExpire(String s) {
        String v = s.toLowerCase(Locale.ROOT);
        if ("never".equals(v) || "nunca".equals(v) || "0".equals(v)) {
            return 0L;
        }
        if (v.length() < 2) {
            throw new UsageException("Validade inválida: " + s + " (use 30m, 12h, 7d, nunca)");
        }
        long n;
        try {
            n = Long.parseLong(v.substring(0, v.length() - 1));
        } catch (NumberFormatException e) {
            throw new UsageException("Validade inválida: " + s);
        }
        long unit;
        switch (v.charAt(v.length() - 1)) {
            case 'm': unit = 60_000L; break;
            case 'h': unit = 3_600_000L; break;
            case 'd': unit = 86_400_000L; break;
            case 'w': unit = 604_800_000L; break;
            default: throw new UsageException("Validade inválida: " + s + " (use m, h, d ou w)");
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

    private static String date(long t) {
        return t <= 0 ? "nunca" : new SimpleDateFormat("dd/MM/yyyy HH:mm").format(new Date(t));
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
