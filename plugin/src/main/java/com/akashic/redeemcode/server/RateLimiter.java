package com.akashic.redeemcode.server;

import java.util.HashMap;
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

    public void forget(UUID id) {
        State s = states.get(id);
        // Mantém o bloqueio ativo mesmo se o jogador sair e voltar.
        if (s != null && s.blockedUntil <= System.currentTimeMillis()) {
            states.remove(id);
        }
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
