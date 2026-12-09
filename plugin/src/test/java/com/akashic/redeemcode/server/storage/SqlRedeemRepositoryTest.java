package com.akashic.redeemcode.server.storage;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.io.File;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.List;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import com.akashic.redeemcode.common.RedeemStatus;
import com.akashic.redeemcode.server.RedeemConfig;

public class SqlRedeemRepositoryTest {

    private File dir;
    private SqlRedeemRepository repo;
    private final long now = 1_000_000L;

    @Before
    public void setUp() throws Exception {
        dir = Files.createTempDirectory("arc").toFile();
        RedeemConfig cfg = new RedeemConfig();
        cfg.sqliteFile = "test.db";
        repo = new SqlRedeemRepository(cfg, dir);
        repo.open();
    }

    @After
    public void tearDown() {
        repo.close();
    }

    @Test
    public void redeemsOncePerPlayer() throws Exception {
        assertTrue(repo.create("BEMVINDO", -1, 0, now));
        repo.setRewards("BEMVINDO", Arrays.asList("command:eco give {player} 100", "item:minecraft:diamond:0:5"));
        RedeemOutcome first = repo.redeem("BEMVINDO", "u1", "Ana", "1.1.1.1", now);
        assertEquals(RedeemStatus.SUCCESS, first.status);
        assertEquals(2, first.rewards.size());
        assertEquals(RedeemStatus.ALREADY_USED, repo.redeem("BEMVINDO", "u1", "Ana", "1.1.1.1", now).status);
        assertEquals(RedeemStatus.SUCCESS, repo.redeem("BEMVINDO", "u2", "Bia", "1.1.1.2", now).status);
        assertEquals(2, repo.find("BEMVINDO").uses);
    }

    @Test
    public void neverExceedsMaxUses() throws Exception {
        repo.create("LIMITE", 2, 0, now);
        assertEquals(RedeemStatus.SUCCESS, repo.redeem("LIMITE", "a", "a", "", now).status);
        assertEquals(RedeemStatus.SUCCESS, repo.redeem("LIMITE", "b", "b", "", now).status);
        assertEquals(RedeemStatus.NO_USES_LEFT, repo.redeem("LIMITE", "c", "c", "", now).status);
        assertEquals(2, repo.find("LIMITE").uses);
        assertEquals(2, repo.history("LIMITE", 10).size());
    }

    @Test
    public void rejectsInvalidDisabledAndExpired() throws Exception {
        assertEquals(RedeemStatus.INVALID_CODE, repo.redeem("NAOEXISTE", "a", "a", "", now).status);
        repo.create("OFF", -1, 0, now);
        repo.setEnabled("OFF", false);
        assertEquals(RedeemStatus.DISABLED, repo.redeem("OFF", "a", "a", "", now).status);
        repo.create("VELHO", -1, now - 1, now - 1000);
        assertEquals(RedeemStatus.EXPIRED, repo.redeem("VELHO", "a", "a", "", now).status);
        assertEquals(0, repo.find("VELHO").uses);
    }

    @Test
    public void resetGivesUseBack() throws Exception {
        repo.create("RESET", 1, 0, now);
        repo.redeem("RESET", "a", "Ana", "", now);
        assertTrue(repo.resetPlayer("RESET", "ana"));
        assertEquals(0, repo.find("RESET").uses);
        assertEquals(RedeemStatus.SUCCESS, repo.redeem("RESET", "a", "Ana", "", now).status);
        assertFalse(repo.resetPlayer("RESET", "ninguem"));
    }

    @Test
    public void pendingRewardsAreTakenOnce() throws Exception {
        List<String> rewards = Arrays.asList("message:oi", "item:minecraft:stone:0:64");
        repo.addPending("u1", "X", rewards, now);
        assertEquals(rewards, repo.takePending("u1"));
        assertTrue(repo.takePending("u1").isEmpty());
    }

    @Test
    public void duplicateCreateFails() throws Exception {
        assertTrue(repo.create("DUP", -1, 0, now));
        assertFalse(repo.create("DUP", 5, 0, now));
    }

    @Test
    public void worldWhitelistBlocksOtherWorldsWithoutSpendingUse() throws Exception {
        repo.create("ILHA", 5, 0L, now);
        repo.setWorlds("ILHA", Arrays.asList("grupo:skyblock"));
        WorldContext spawn = new WorldContext("spawn", new java.util.HashSet<String>());
        WorldContext ilhas = new WorldContext("hoshieky_ilhas", new java.util.HashSet<String>(Arrays.asList("skyblock")));
        RedeemOutcome blocked = repo.redeem("ILHA", "u1", "Ana", "1.1.1.1", now, spawn);
        assertEquals(RedeemStatus.WRONG_WORLD, blocked.status);
        assertEquals(Arrays.asList("grupo:skyblock"), blocked.worlds);
        assertEquals(0, repo.find("ILHA").uses);
        assertEquals(RedeemStatus.SUCCESS, repo.redeem("ILHA", "u1", "Ana", "1.1.1.1", now, ilhas).status);
        repo.setWorlds("ILHA", java.util.Collections.<String>emptyList());
        assertEquals(RedeemStatus.SUCCESS, repo.redeem("ILHA", "u2", "Bia", "1.1.1.2", now, spawn).status);
    }

    @Test
    public void reopeningMigratesAgainWithoutErrors() throws Exception {
        repo.create("REABRIR", -1, 0, now);
        repo.close();
        RedeemConfig cfg = new RedeemConfig();
        cfg.sqliteFile = "test.db";
        repo = new SqlRedeemRepository(cfg, dir);
        repo.open();
        assertTrue(repo.find("REABRIR") != null);
    }

    @Test
    public void bigRewardListsSurvive() throws Exception {
        repo.create("GRANDE", -1, 0, now);
        StringBuilder big = new StringBuilder("itemstack:");
        for (int i = 0; i < 2000; i++) {
            big.append("QUJDREVGR0hJSktMTU5PUFFSU1RVVldYWVo");
        }
        java.util.List<String> list = new java.util.ArrayList<String>();
        for (int i = 0; i < 54; i++) {
            list.add(big.toString());
        }
        repo.setRewards("GRANDE", list);
        assertEquals(54, repo.find("GRANDE").rewards.size());
        assertEquals(big.length(), repo.find("GRANDE").rewards.get(53).length());
    }
}
