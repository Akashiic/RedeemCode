package com.akashic.redeemcode.server.storage;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;

import org.junit.Test;

public class WorldContextTest {

    private final WorldContext ilhas = new WorldContext("Hoshieky_Ilhas", new HashSet<String>(Arrays.asList("SkyBlock")));

    @Test
    public void emptyWhitelistAllowsAnywhere() {
        assertTrue(ilhas.allows(Collections.<String>emptyList()));
    }

    @Test
    public void matchesGroupsAndWorlds() {
        assertTrue(ilhas.allows(Arrays.asList("grupo:skyblock")));
        assertTrue(ilhas.allows(Arrays.asList("mundo:hoshieky_ilhas")));
        assertTrue(ilhas.allows(Arrays.asList("skyblock")));
        assertTrue(ilhas.allows(Arrays.asList("mundo:spawn", "grupo:SKYBLOCK")));
        assertFalse(ilhas.allows(Arrays.asList("grupo:survival", "mundo:spawn")));
        // prefixo errado não confunde mundo com grupo
        assertFalse(ilhas.allows(Arrays.asList("mundo:skyblock")));
        assertFalse(ilhas.allows(Arrays.asList("grupo:hoshieky_ilhas")));
    }

    @Test
    public void describesForMessages() {
        assertEquals("skyblock, spawn", WorldContext.describe(Arrays.asList("grupo:skyblock", "mundo:spawn")));
    }
}
