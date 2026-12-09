package com.akashic.redeemcode.server;

import java.net.InetSocketAddress;
import java.net.SocketAddress;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.TimeUnit;

import com.akashic.redeemcode.AkashicRedeemCode;
import com.akashic.redeemcode.common.CodeFormat;
import com.akashic.redeemcode.common.RedeemStatus;
import com.akashic.redeemcode.common.network.PacketRedeemResult;
import com.akashic.redeemcode.common.network.RedeemNetwork;
import com.akashic.redeemcode.server.reward.RewardExecutor;
import com.akashic.redeemcode.server.storage.RedeemOutcome;
import com.akashic.redeemcode.server.storage.SqlRedeemRepository;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.ChatComponentText;

/**
 * Regras do resgate.
 * <p>
 * Fluxo: thread principal valida formato, limite de tentativas e trava do jogador → banco numa thread
 * dedicada (transação atômica) → de volta à thread principal para entregar recompensas e responder.
 */
public final class RedeemService {

    private final RedeemConfig config;
    private final SqlRedeemRepository repository;
    private final RateLimiter rateLimiter = new RateLimiter();
    private final RewardExecutor rewards = new RewardExecutor();
    /** Jogadores com resgate em andamento (só acessado na thread principal). */
    private final Set<UUID> inFlight = new HashSet<UUID>();
    private ExecutorService db;
    private volatile boolean available;

    public RedeemService(RedeemConfig config, SqlRedeemRepository repository) {
        this.config = config;
        this.repository = repository;
    }

    public SqlRedeemRepository repository() {
        return repository;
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
                    AkashicRedeemCode.LOG.info("Banco {} conectado.", repository.describe());
                } catch (Exception e) {
                    AkashicRedeemCode.LOG.error("Não foi possível abrir o banco do AkashicRedeemCode. Resgates ficam desativados.", e);
                }
            }
        });
    }

    public void stop() {
        if (db == null) {
            return;
        }
        db.shutdown();
        try {
            db.awaitTermination(10, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        repository.close();
        available = false;
    }

    /** Executa uma tarefa de banco na thread dedicada; o retorno volta para a thread principal. */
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
                    AkashicRedeemCode.LOG.error("Erro de banco no AkashicRedeemCode", e);
                    RedeemServer.get().runOnMainThread(new Runnable() {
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

    public void redeem(final EntityPlayerMP player, String rawCode) {
        final UUID id = player.getUniqueID();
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
        final String name = player.getCommandSenderName();
        final String ip = ipOf(player);
        async(new DbTask() {
            @Override
            public void run(SqlRedeemRepository repo) throws Exception {
                final RedeemOutcome outcome = repo.redeem(code, uuid, name, ip, now);
                RedeemServer.get().runOnMainThread(new Runnable() {
                    @Override
                    public void run() {
                        inFlight.remove(id);
                        finish(id, code, outcome);
                    }
                });
            }

            @Override
            public void failed(Exception e) {
                inFlight.remove(id);
                EntityPlayerMP online = findOnline(id);
                if (online != null) {
                    reply(online, RedeemStatus.ERROR, code, 0);
                }
            }
        });
    }

    private void finish(UUID id, final String code, final RedeemOutcome outcome) {
        final EntityPlayerMP player = findOnline(id);
        if (!outcome.status.isSuccess()) {
            rateLimiter.recordFailure(id, config, System.currentTimeMillis());
            if (player != null) {
                reply(player, outcome.status, code, 0);
            }
            return;
        }
        rateLimiter.recordSuccess(id);
        AkashicRedeemCode.LOG.info("Código {} resgatado por {}", code, player != null ? player.getCommandSenderName() : id);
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
        reply(player, RedeemStatus.SUCCESS, code, 0);
        if (overflow) {
            chat(player, config.messageInventoryFull);
        }
    }

    public void deliverPending(final EntityPlayerMP player) {
        if (!available) {
            return;
        }
        final UUID id = player.getUniqueID();
        final String uuid = id.toString();
        async(new DbTask() {
            @Override
            public void run(SqlRedeemRepository repo) throws Exception {
                final List<String> list = repo.takePending(uuid);
                if (list.isEmpty()) {
                    return;
                }
                RedeemServer.get().runOnMainThread(new Runnable() {
                    @Override
                    public void run() {
                        EntityPlayerMP online = findOnline(id);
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
        rateLimiter.forget(id);
    }

    // ------------------------------------------------------------------ util

    private void reply(EntityPlayerMP player, RedeemStatus status, String code, long seconds) {
        String text = RedeemConfig.color(config.message(status)
                .replace("{code}", code == null ? "" : code)
                .replace("{seconds}", String.valueOf(seconds)));
        // Jogador com o mod recebe na tela; o chat garante o retorno para quem usou o comando.
        RedeemNetwork.sendTo(player, new PacketRedeemResult(status, text));
        player.addChatMessage(new ChatComponentText(RedeemConfig.color(config.chatPrefix) + text));
    }

    public void chat(EntityPlayerMP player, String message) {
        player.addChatMessage(new ChatComponentText(RedeemConfig.color(config.chatPrefix + message)));
    }

    public static EntityPlayerMP findOnline(UUID id) {
        MinecraftServer server = MinecraftServer.getServer();
        if (server == null) {
            return null;
        }
        for (Object o : server.getConfigurationManager().playerEntityList) {
            EntityPlayerMP p = (EntityPlayerMP) o;
            if (p.getUniqueID().equals(id)) {
                return p;
            }
        }
        return null;
    }

    private static String ipOf(EntityPlayerMP player) {
        try {
            SocketAddress addr = player.playerNetServerHandler.netManager.getSocketAddress();
            if (addr instanceof InetSocketAddress) {
                return ((InetSocketAddress) addr).getAddress().getHostAddress();
            }
            return String.valueOf(addr);
        } catch (Exception e) {
            return "?";
        }
    }

    /** Trabalho que roda na thread do banco. */
    public interface DbTask {
        void run(SqlRedeemRepository repo) throws Exception;

        /** Chamado na thread principal se {@link #run} lançar exceção. */
        void failed(Exception e);
    }

}
