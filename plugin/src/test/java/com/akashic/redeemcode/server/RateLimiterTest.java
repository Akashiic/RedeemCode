package com.akashic.redeemcode.server;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.util.UUID;

import org.junit.Test;

import com.akashic.redeemcode.common.CodeFormat;

public class RateLimiterTest {

    @Test
    public void blocksAfterTooManyFailures() {
        RedeemConfig cfg = new RedeemConfig();
        cfg.maxFailures = 3;
        cfg.cooldownSeconds = 60;
        cfg.requestIntervalMillis = 0;
        RateLimiter rl = new RateLimiter();
        UUID id = UUID.randomUUID();
        long t = 10_000;
        for (int i = 0; i < 3; i++) {
            assertEquals(0, rl.check(id, cfg, t));
            rl.recordAttempt(id, t);
            rl.recordFailure(id, cfg, t);
        }
        assertTrue(rl.check(id, cfg, t) >= 59);
        assertEquals(0, rl.check(id, cfg, t + 61_000));
    }

    @Test
    public void enforcesMinimumInterval() {
        RedeemConfig cfg = new RedeemConfig();
        cfg.requestIntervalMillis = 750;
        RateLimiter rl = new RateLimiter();
        UUID id = UUID.randomUUID();
        rl.recordAttempt(id, 1000);
        assertEquals(1, rl.check(id, cfg, 1500));
        assertEquals(0, rl.check(id, cfg, 1800));
    }

    @Test
    public void codeFormat() {
        assertEquals("ABC-12", CodeFormat.normalize("  abc-12 "));
        assertTrue(CodeFormat.isValid("EXEMPLO_20"));
        assertTrue(!CodeFormat.isValid("COM ESPACO"));
        assertTrue(!CodeFormat.isValid("'; DROP TABLE"));
    }

    @Test
    public void reconnectingDoesNotResetFailures() {
        RedeemConfig cfg = new RedeemConfig();
        cfg.maxFailures = 3;
        cfg.failureWindowSeconds = 60;
        cfg.cooldownSeconds = 120;
        cfg.requestIntervalMillis = 0;
        RateLimiter rl = new RateLimiter();
        UUID id = UUID.randomUUID();
        long t = 50_000;
        for (int round = 0; round < 3; round++) {
            assertEquals(0, rl.check(id, cfg, t));
            rl.recordAttempt(id, t);
            rl.recordFailure(id, cfg, t);
            rl.forget(id, cfg, t); // sai e entra entre cada chute
            t += 1000;
        }
        assertTrue("sair e entrar não pode zerar o limite", rl.check(id, cfg, t) > 0);
    }

    @Test
    public void staleStatesArePruned() {
        RedeemConfig cfg = new RedeemConfig();
        cfg.maxFailures = 5;
        cfg.failureWindowSeconds = 60;
        cfg.requestIntervalMillis = 0;
        RateLimiter rl = new RateLimiter();
        UUID id = UUID.randomUUID();
        rl.recordAttempt(id, 1000);
        rl.recordFailure(id, cfg, 1000);
        rl.forget(id, cfg, 2000);
        assertEquals(1, rl.size());
        rl.prune(cfg, 1000 + 61_000);
        assertEquals(0, rl.size());
    }
}
