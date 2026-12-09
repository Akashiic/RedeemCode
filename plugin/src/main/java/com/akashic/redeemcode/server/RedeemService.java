package com.akashic.redeemcode.server;

import java.net.InetSocketAddress;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import com.akashic.redeemcode.common.CodeFormat;
import com.akashic.redeemcode.common.RedeemStatus;
import com.akashic.redeemcode.server.chat.ChatStyle;
import com.akashic.redeemcode.server.reward.RewardExecutor;
import com.akashic.redeemcode.server.storage.RedeemOutcome;
import com.akashic.redeemcode.server.storage.SqlRedeemRepository;
import com.akashic.redeemcode.server.storage.WorldContext;

/**
 * Regras do resgate.
 * <p>
 * Fluxo: thread principal valida formato, limite de tentativas e trava do jogador → banco numa thread
 * dedicada (transação atômica) → de volta à thread principal para entregar recompensas e responder.
 */
public final class RedeemService {

    private final AkashicRedeemPlugin plugin;
    private final RedeemConfig config;
    private final SqlRedeemRepository repository;
    private final ClientBridge bridge;
    private final RateLimiter rateLimiter = new RateLimiter();
    private final RewardExecutor rewards;
    /** Jogadores com resgate em andamento (só acessado na thread principal). */
    private final Set<UUID> inFlight = new HashSet<UUID>();
    private ExecutorService db;
    private volatile boolean available;
    /**
     * Recompensas já gravadas no banco (resgate confirmado ou pendência retirada) que ainda não foram entregues
     * na thread principal. Se o servidor desligar nesse meio-tempo, a tarefa agendada nunca roda; no
     * {@link #stop()} tudo o que sobrou aqui volta para a fila de pendentes, em vez de sumir.
     */
    private final Map<Long, Undelivered> undelivered = new ConcurrentHashMap<Long, Undelivered>();
    private final AtomicLong undeliveredIds = new AtomicLong();

    public RedeemService(AkashicRedeemPlugin plugin, RedeemConfig config, SqlRedeemRepository repository, ClientBridge bridge) {
        this.plugin = plugin;
        this.config = config;
        this.repository = repository;
        this.bridge = bridge;
        this.rewards = new RewardExecutor(plugin);
    }

    public void start() {
        db = Executors.newSingleThreadExecutor(new ThreadFactory() {
            @Override
            public Thread newThread(Runnable r) {
                Thread t = new Thread(r, "AkashicRedeemCode-DB");
                t.setDaemon(true);
                return t;
            }
        });
        db.execute(new Runnable() {
            @Override
            public void run() {
                try {
                    repository.open();
                    available = true;
                    plugin.getLogger().info("Banco " + repository.describe() + " conectado.");
                } catch (Exception e) {
                    plugin.warn("Não foi possível abrir o banco. Resgates ficam desativados até corrigir o config.yml.", e);
                }
            }
        });
    }

    public void stop() {
        if (db == null) {
            return;
        }
        db.shutdown();
        boolean finished = false;
        try {
            finished = db.awaitTermination(10, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        if (finished) {
            // A thread do banco terminou: dá para usar o repositório daqui com segurança.
            flushUndelivered();
        } else if (!undelivered.isEmpty()) {
            plugin.getLogger().severe("O banco não terminou a tempo; " + undelivered.size()
                    + " entrega(s) de recompensa podem não ter sido salvas. Veja o histórico dos códigos.");
        }
        repository.close();
        available = false;
    }

    private void flushUndelivered() {
        for (Undelivered u : undelivered.values()) {
            try {
                repository.addPending(u.uuid, u.code, u.rewards, System.currentTimeMillis());
                plugin.getLogger().info("Recompensas de " + u.code + " guardadas para a próxima entrada de " + u.uuid + ".");
            } catch (Exception e) {
                plugin.warn("Não foi possível guardar as recompensas de " + u.code + " para " + u.uuid, e);
            }
        }
        undelivered.clear();
    }

    /** Registra recompensas que já saíram do banco e precisam chegar ao jogador. */
    private long hold(String uuid, String code, List<String> rewards) {
        long key = undeliveredIds.incrementAndGet();
        undelivered.put(key, new Undelivered(uuid, code, rewards));
        return key;
    }

    /** @return true se esta chamada ficou com a entrega (ninguém mais vai entregar nem salvar). */
    private boolean claim(long key) {
        return undelivered.remove(key) != null;
    }

    /** Executa uma tarefa de banco na thread dedicada; erros voltam para a thread principal. */
    public void async(final DbTask task) {
        if (db == null || db.isShutdown()) {
            return;
        }
        db.execute(new Runnable() {
            @Override
            public void run() {
                try {
                    task.run(repository);
                } catch (final Exception e) {
                    plugin.warn("Erro de banco", e);
                    plugin.sync(new Runnable() {
                        @Override
                        public void run() {
                            task.failed(e);
                        }
                    });
                }
            }
        });
    }

    // ------------------------------------------------------------------ resgate

    /** Chamar na thread principal. */
    public void redeem(final Player player, String rawCode) {
        final UUID id = player.getUniqueId();
        final long now = System.currentTimeMillis();

        long wait = rateLimiter.check(id, config, now);
        if (wait > 0) {
            reply(player, RedeemStatus.RATE_LIMITED, "", wait);
            return;
        }
        if (inFlight.contains(id)) {
            reply(player, RedeemStatus.BUSY, "", 0);
            return;
        }
        rateLimiter.recordAttempt(id, now);

        final String code = CodeFormat.normalize(rawCode);
        if (!CodeFormat.isValid(code)) {
            rateLimiter.recordFailure(id, config, now);
            reply(player, RedeemStatus.INVALID_CODE, code, 0);
            return;
        }
        if (!available) {
            reply(player, RedeemStatus.ERROR, code, 0);
            return;
        }

        inFlight.add(id);
        final String uuid = id.toString();
        final String name = player.getName();
        final String ip = ipOf(player);
        // Grupos resolvidos aqui, na thread principal; o banco só compara.
        final WorldContext where = plugin.worldGroups().contextOf(player);
        async(new DbTask() {
            @Override
            public void run(SqlRedeemRepository repo) throws Exception {
                final RedeemOutcome outcome = repo.redeem(code, uuid, name, ip, now, where);
                final long key = outcome.status.isSuccess() ? hold(uuid, code, outcome.rewards) : 0L;
                plugin.sync(new Runnable() {
                    @Override
                    public void run() {
                        inFlight.remove(id);
                        if (key != 0L && !claim(key)) {
                            return; // já foi salvo como pendente no desligamento
                        }
                        finish(id, code, outcome);
                    }
                });
            }

            @Override
            public void failed(Exception e) {
                inFlight.remove(id);
                Player online = Bukkit.getPlayer(id);
                if (online != null) {
                    reply(online, RedeemStatus.ERROR, code, 0);
                }
            }
        });
    }

    private void finish(UUID id, final String code, final RedeemOutcome outcome) {
        final Player player = Bukkit.getPlayer(id);
        if (!outcome.status.isSuccess()) {
            // Mundo errado não é chute de código: não conta para o bloqueio.
            if (outcome.status != RedeemStatus.WRONG_WORLD) {
                rateLimiter.recordFailure(id, config, System.currentTimeMillis());
            }
            if (player != null) {
                reply(player, outcome.status, code, 0, WorldContext.describe(outcome.worlds));
            }
            return;
        }
        rateLimiter.recordSuccess(id);
        plugin.getLogger().info("Código " + code + " resgatado por " + (player != null ? player.getName() : id));
        if (player == null) {
            // Saiu entre o pedido e a resposta: guarda para o próximo login.
            final String uuid = id.toString();
            async(new DbTask() {
                @Override
                public void run(SqlRedeemRepository repo) throws Exception {
                    repo.addPending(uuid, code, outcome.rewards, System.currentTimeMillis());
                }

                @Override
                public void failed(Exception e) {
                }
            });
            return;
        }
        boolean overflow = rewards.give(player, code, outcome.rewards);
        if (config.successCard) {
            String text = RedeemConfig.color(config.message(RedeemStatus.SUCCESS).replace("{code}", code));
            bridge.sendResult(player, RedeemStatus.SUCCESS, text);
            successCard(player, code, outcome.rewards);
        } else {
            reply(player, RedeemStatus.SUCCESS, code, 0);
        }
        if (overflow) {
            chat(player, config.messageInventoryFull);
        }
    }

    public void deliverPending(Player player) {
        if (!available) {
            return;
        }
        final UUID id = player.getUniqueId();
        final String uuid = id.toString();
        async(new DbTask() {
            @Override
            public void run(SqlRedeemRepository repo) throws Exception {
                final List<String> list = repo.takePending(uuid);
                if (list.isEmpty()) {
                    return;
                }
                final long key = hold(uuid, "PENDING", list);
                plugin.sync(new Runnable() {
                    @Override
                    public void run() {
                        if (!claim(key)) {
                            return;
                        }
                        Player online = Bukkit.getPlayer(id);
                        if (online == null) {
                            // Saiu de novo: devolve para a fila.
                            async(new DbTask() {
                                @Override
                                public void run(SqlRedeemRepository r) throws Exception {
                                    r.addPending(uuid, "PENDING", list, System.currentTimeMillis());
                                }

                                @Override
                                public void failed(Exception e) {
                                }
                            });
                            return;
                        }
                        boolean overflow = rewards.give(online, "PENDING", list);
                        chat(online, config.messagePendingDelivered);
                        if (overflow) {
                            chat(online, config.messageInventoryFull);
                        }
                    }
                });
            }

            @Override
            public void failed(Exception e) {
            }
        });
    }

    public void forget(UUID id) {
        rateLimiter.forget(id, config, System.currentTimeMillis());
    }

    // ------------------------------------------------------------------ util

    private void reply(Player player, RedeemStatus status, String code, long seconds) {
        reply(player, status, code, seconds, "");
    }

    private void reply(Player player, RedeemStatus status, String code, long seconds, String worlds) {
        String text = RedeemConfig.color(config.message(status)
                .replace("{code}", code == null ? "" : code)
                .replace("{seconds}", String.valueOf(seconds))
                .replace("{worlds}", worlds));
        // Jogador com o mod recebe na tela; o chat garante o retorno para quem usou o comando.
        bridge.sendResult(player, status, text);
        player.sendMessage(RedeemConfig.color(config.chatPrefix) + text);
    }

    /** Cartão centralizado de sucesso no chat. */
    private void successCard(Player player, String code, List<String> list) {
        int items = 0;
        int extras = 0;
        for (String r : list) {
            String t = r.toLowerCase(java.util.Locale.ROOT);
            if (t.startsWith("itemstack:") || t.startsWith("item:")) {
                items++;
            } else if (t.startsWith("command:") || t.startsWith("console_command:") || t.startsWith("player_command:")) {
                extras++;
            }
        }
        StringBuilder summary = new StringBuilder();
        if (items > 0) {
            summary.append("\u00a7b").append(items).append(items == 1 ? " item" : " itens");
        }
        if (extras > 0) {
            if (summary.length() > 0) {
                summary.append(" \u00a78").append(ChatStyle.DOT).append(' ');
            }
            summary.append("\u00a7d").append(extras).append(extras == 1 ? " bônus" : " bônus");
        }
        player.sendMessage(ChatStyle.rule("\u00a7e\u00a7lCÓDIGO RESGATADO"));
        player.sendMessage(ChatStyle.center("\u00a77Você resgatou \u00a7f\u00a7l" + code));
        if (summary.length() > 0) {
            player.sendMessage(ChatStyle.center(summary.toString()));
        }
        player.sendMessage(ChatStyle.rule());
    }

    public void chat(Player player, String message) {
        player.sendMessage(RedeemConfig.color(config.chatPrefix + message));
    }

    private static String ipOf(Player player) {
        try {
            InetSocketAddress addr = player.getAddress();
            return addr == null || addr.getAddress() == null ? "?" : addr.getAddress().getHostAddress();
        } catch (Exception e) {
            return "?";
        }
    }

    private static final class Undelivered {
        final String uuid;
        final String code;
        final List<String> rewards;

        Undelivered(String uuid, String code, List<String> rewards) {
            this.uuid = uuid;
            this.code = code;
            this.rewards = rewards;
        }
    }

    /** Trabalho que roda na thread do banco. */
    public interface DbTask {
        void run(SqlRedeemRepository repo) throws Exception;

        /** Chamado na thread principal se {@link #run} lançar exceção. */
        void failed(Exception e);
    }
}
