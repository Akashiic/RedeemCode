package com.akashic.redeemcode.server.storage;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Um código cadastrado. Imutável: alterações passam pelo repositório. */
public final class RedeemCodeData {

    public final String code;
    public final boolean enabled;
    /** -1 = ilimitado. */
    public final int maxUses;
    public final int uses;
    public final long createdAt;
    /** 0 = nunca expira. */
    public final long expiresAt;
    public final List<String> rewards;
    /** Whitelist de mundos: {@code mundo:nome}, {@code grupo:nome} ou só o nome. Vazia = qualquer mundo. */
    public final List<String> worlds;

    public RedeemCodeData(String code, boolean enabled, int maxUses, int uses, long createdAt, long expiresAt, List<String> rewards, List<String> worlds) {
        this.code = code;
        this.enabled = enabled;
        this.maxUses = maxUses;
        this.uses = uses;
        this.createdAt = createdAt;
        this.expiresAt = expiresAt;
        this.rewards = Collections.unmodifiableList(new ArrayList<String>(rewards));
        this.worlds = Collections.unmodifiableList(new ArrayList<String>(worlds));
    }

    public boolean isExpired(long now) {
        return expiresAt > 0 && now >= expiresAt;
    }

    public boolean hasUsesLeft() {
        return maxUses < 0 || uses < maxUses;
    }
}
