package com.akashic.redeemcode.server.storage;

/** Uma linha do histórico de resgates. */
public final class RedemptionEntry {

    public final String code;
    public final String playerUuid;
    public final String playerName;
    public final String ip;
    public final long redeemedAt;

    public RedemptionEntry(String code, String playerUuid, String playerName, String ip, long redeemedAt) {
        this.code = code;
        this.playerUuid = playerUuid;
        this.playerName = playerName;
        this.ip = ip;
        this.redeemedAt = redeemedAt;
    }
}
