package com.akashic.redeemcode.server.storage;

import java.util.Collections;
import java.util.List;

import com.akashic.redeemcode.common.RedeemStatus;

/** Resultado da transação de resgate no banco. */
public final class RedeemOutcome {

    public final RedeemStatus status;
    public final List<String> rewards;
    /** Mundos permitidos, quando o status é WRONG_WORLD. */
    public final List<String> worlds;

    public RedeemOutcome(RedeemStatus status, List<String> rewards) {
        this(status, rewards, null);
    }

    public RedeemOutcome(RedeemStatus status, List<String> rewards, List<String> worlds) {
        this.status = status;
        this.rewards = rewards == null ? Collections.<String>emptyList() : rewards;
        this.worlds = worlds == null ? Collections.<String>emptyList() : worlds;
    }

    public static RedeemOutcome of(RedeemStatus status) {
        return new RedeemOutcome(status, null);
    }
}
