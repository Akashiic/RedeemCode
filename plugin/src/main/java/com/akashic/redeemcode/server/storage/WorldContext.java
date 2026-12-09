package com.akashic.redeemcode.server.storage;

import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Onde o jogador está: o mundo e os grupos de mundo que contêm esse mundo.
 * <p>
 * Uma entrada da whitelist de um código pode ser {@code mundo:nome}, {@code grupo:nome} ou só {@code nome}
 * (vale para mundo ou grupo). Comparação sem diferenciar maiúsculas.
 */
public final class WorldContext {

    public static final String WORLD_PREFIX = "mundo:";
    public static final String GROUP_PREFIX = "grupo:";

    private final String world;
    private final Set<String> groups;

    public WorldContext(String world, Set<String> groups) {
        this.world = lower(world);
        Set<String> g = new HashSet<String>();
        if (groups != null) {
            for (String s : groups) {
                g.add(lower(s));
            }
        }
        this.groups = Collections.unmodifiableSet(g);
    }

    public String world() {
        return world;
    }

    public Set<String> groups() {
        return groups;
    }

    /** Whitelist vazia libera tudo. */
    public boolean allows(List<String> whitelist) {
        if (whitelist == null || whitelist.isEmpty()) {
            return true;
        }
        for (String raw : whitelist) {
            String e = lower(raw);
            if (e.startsWith(WORLD_PREFIX)) {
                if (e.substring(WORLD_PREFIX.length()).equals(world)) {
                    return true;
                }
            } else if (e.startsWith(GROUP_PREFIX)) {
                if (groups.contains(e.substring(GROUP_PREFIX.length()))) {
                    return true;
                }
            } else if (e.equals(world) || groups.contains(e)) {
                return true;
            }
        }
        return false;
    }

    /** Texto amigável da whitelist, para mensagens: "grupo:skyblock mundo:spawn" vira "skyblock, spawn". */
    public static String describe(List<String> whitelist) {
        StringBuilder sb = new StringBuilder();
        for (String raw : whitelist) {
            String e = raw.trim();
            String l = e.toLowerCase(Locale.ROOT);
            if (l.startsWith(WORLD_PREFIX)) {
                e = e.substring(WORLD_PREFIX.length());
            } else if (l.startsWith(GROUP_PREFIX)) {
                e = e.substring(GROUP_PREFIX.length());
            }
            if (sb.length() > 0) {
                sb.append(", ");
            }
            sb.append(e);
        }
        return sb.toString();
    }

    private static String lower(String s) {
        return s == null ? "" : s.trim().toLowerCase(Locale.ROOT);
    }
}
