package com.akashic.redeemcode.server.command;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import org.junit.Test;

public class AuditFixesTest {

    @Test
    public void editKeepsRewardsThatWereNotTouched() {
        // 1 comando, 3 itens (um repetido), um item ilegível que nem foi para o baú.
        List<String> current = Arrays.asList("command:eco give %player% 10", "itemstack:A", "itemstack:B", "itemstack:A", "itemstack:QUEBRADO");
        List<String> out = RewardEditor.applyChanges(current, Collections.singletonList("itemstack:A"), Collections.singletonList("itemstack:C"));
        assertEquals(Arrays.asList("command:eco give %player% 10", "itemstack:B", "itemstack:A", "itemstack:QUEBRADO", "itemstack:C"), out);
    }

    @Test
    public void addOnlyAppends() {
        List<String> out = RewardEditor.applyChanges(Collections.singletonList("itemstack:A"), Collections.<String>emptyList(),
                Arrays.asList("itemstack:A", "itemstack:B"));
        assertEquals(Arrays.asList("itemstack:A", "itemstack:A", "itemstack:B"), out);
    }

    @Test
    public void hugeDurationsAreRejectedInsteadOfOverflowing() {
        long now = 1_000_000L;
        assertEquals(now + 999_999L * 604_800_000L, AdminCommand.parseExpire("999999w", now));
        assertTrue(AdminCommand.parseExpire("999999w", now) > now);
        try {
            AdminCommand.parseExpire("99999999999999999999w", now);
            fail("deveria recusar");
        } catch (AdminCommand.UsageException expected) {
            // ok
        }
        assertEquals(0L, AdminCommand.parseExpire("nunca", now));
    }

    @Test
    public void tellrawJsonEscapesLineBreaks() {
        assertEquals("a\\nb \\\"c\\\" \\\\ \\u0009", Chat.Line.esc("a\nb \"c\" \\ \t"));
    }
}
