package com.akashic.redeemcode.server.storage;

import java.util.Collections;
import java.util.List;

import com.akashic.redeemcode.common.RedeemStatus;

/** Resultado da transação de resgate no banco. */
public final class RedeemOutcome {

    public final RedeemStatus status;
    public final List<String> rewards;

    public RedeemOutcome(RedeemStatus status, List<String> rewards) {
        this.status = status;
        this.rewards = rewards == null ? Collections.<String>emptyList() : rewards;
    }

    public static RedeemOutcome of(RedeemStatus status) {
        return new RedeemOutcome(status, null);
    }
}
