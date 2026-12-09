package com.akashic.redeemcode.common;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

public class RedeemProtocolTest {

    @Test
    public void roundTrips() {
        RedeemProtocol.Message hello = RedeemProtocol.read(RedeemProtocol.hello());
        assertEquals(RedeemProtocol.HELLO, hello.type);
        assertEquals(RedeemProtocol.VERSION, hello.version);

        assertEquals(RedeemProtocol.WELCOME, RedeemProtocol.read(RedeemProtocol.welcome()).type);
        assertEquals(RedeemProtocol.OPEN, RedeemProtocol.read(RedeemProtocol.open()).type);

        RedeemProtocol.Message redeem = RedeemProtocol.read(RedeemProtocol.redeem("AKASHIC-2026"));
        assertEquals(RedeemProtocol.REDEEM, redeem.type);
        assertEquals("AKASHIC-2026", redeem.text);

        RedeemProtocol.Message result = RedeemProtocol.read(RedeemProtocol.result(RedeemStatus.EXPIRED, "§cExpirou ção"));
        assertEquals(RedeemProtocol.RESULT, result.type);
        assertEquals(RedeemStatus.EXPIRED, result.status);
        assertEquals("§cExpirou ção", result.text);
    }

    @Test
    public void rejectsGarbage() {
        assertNull(RedeemProtocol.read(null));
        assertNull(RedeemProtocol.read(new byte[0]));
        assertNull(RedeemProtocol.read(new byte[] {99}));
        assertNull(RedeemProtocol.read(new byte[] {RedeemProtocol.REDEEM, 0}));
        assertNull(RedeemProtocol.read(new byte[RedeemProtocol.MAX_PAYLOAD + 1]));
    }

    @Test
    public void cutsOversizedCode() {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 500; i++) {
            sb.append('A');
        }
        RedeemProtocol.Message m = RedeemProtocol.read(RedeemProtocol.redeem(sb.toString()));
        assertEquals(CodeFormat.MAX_LENGTH * 2, m.text.length());
    }
}
