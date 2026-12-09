package com.akashic.redeemcode.server;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;

/** Limite de tentativas por jogador. Usado só na thread principal. */
public final class RateLimiter {

    private static final class State {
        long lastAttempt;
        long windowStart;
        int failures;
        long blockedUntil;
    }

    private final Map<UUID, State> states = new HashMap<UUID, State>();
    private int forgets;

    /** @return segundos restantes de bloqueio, ou 0 se pode tentar. Também respeita o intervalo mínimo. */
    public long check(UUID id, RedeemConfig cfg, long now) {
        State s = states.get(id);
        if (s == null) {
            return 0;
        }
        if (s.blockedUntil > now) {
            return Math.max(1, (s.blockedUntil - now + 999) / 1000);
        }
        if (now - s.lastAttempt < cfg.requestIntervalMillis) {
            return 1;
        }
        return 0;
    }

    public void recordAttempt(UUID id, long now) {
        state(id).lastAttempt = now;
    }

    public void recordFailure(UUID id, RedeemConfig cfg, long now) {
        State s = state(id);
        if (now - s.windowStart > cfg.failureWindowSeconds * 1000L) {
            s.windowStart = now;
            s.failures = 0;
        }
        s.failures++;
        if (s.failures >= cfg.maxFailures) {
            s.blockedUntil = now + cfg.cooldownSeconds * 1000L;
            s.failures = 0;
            s.windowStart = now;
        }
    }

    public void recordSuccess(UUID id) {
        State s = states.get(id);
        if (s != null) {
            s.failures = 0;
        }
    }

    /**
     * Jogador saiu. O estado só é descartado quando não guarda mais nada útil: sem bloqueio ativo e sem erros
     * dentro da janela. Antes, sair e entrar zerava a contagem e permitia chutar códigos sem limite.
     */
    public void forget(UUID id, RedeemConfig cfg, long now) {
        State s = states.get(id);
        if (s != null && isStale(s, cfg, now)) {
            states.remove(id);
        }
        // Limpeza ocasional de quem saiu com erros recentes e não voltou.
        if (++forgets % 64 == 0) {
            prune(cfg, now);
        }
    }

    /** Remove estados que já expiraram. */
    public void prune(RedeemConfig cfg, long now) {
        for (Iterator<State> it = states.values().iterator(); it.hasNext(); ) {
            if (isStale(it.next(), cfg, now)) {
                it.remove();
            }
        }
    }

    int size() {
        return states.size();
    }

    private static boolean isStale(State s, RedeemConfig cfg, long now) {
        boolean blocked = s.blockedUntil > now;
        boolean recentFailures = s.failures > 0 && now - s.windowStart <= cfg.failureWindowSeconds * 1000L;
        boolean recentAttempt = now - s.lastAttempt < cfg.requestIntervalMillis;
        return !blocked && !recentFailures && !recentAttempt;
    }

    private State state(UUID id) {
        State s = states.get(id);
        if (s == null) {
            s = new State();
            states.put(id, s);
        }
        return s;
    }
}
