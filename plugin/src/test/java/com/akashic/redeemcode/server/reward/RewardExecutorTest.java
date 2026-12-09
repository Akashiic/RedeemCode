package com.akashic.redeemcode.server.reward;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class RewardExecutorTest {

    @Test
    public void onlyPlainNamesReachTheConsole() {
        assertTrue(RewardExecutor.isSafeName("Gabriel_09"));
        assertTrue(RewardExecutor.isSafeName("abc"));
        assertFalse(RewardExecutor.isSafeName("@a"));
        assertFalse(RewardExecutor.isSafeName("x @a"));
        assertFalse(RewardExecutor.isSafeName("nome;op"));
        assertFalse(RewardExecutor.isSafeName("NomeComMaisDe16Letras"));
        assertFalse(RewardExecutor.isSafeName(""));
        assertFalse(RewardExecutor.isSafeName(null));
    }
}
