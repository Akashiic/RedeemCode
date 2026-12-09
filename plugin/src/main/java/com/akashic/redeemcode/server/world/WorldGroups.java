package com.akashic.redeemcode.server.world;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.bukkit.entity.Player;

import com.akashic.redeemcode.server.storage.WorldContext;

/** Junta os grupos de todas as fontes. Um mundo pode estar em grupos de mais de uma fonte. */
public final class WorldGroups {

    private final List<WorldGroupProvider> providers = new ArrayList<WorldGroupProvider>();

    public void add(WorldGroupProvider provider) {
        providers.add(provider);
    }

    public List<WorldGroupProvider> providers() {
        return Collections.unmodifiableList(providers);
    }

    public WorldContext contextOf(Player player) {
        String world = player.getWorld().getName();
        Set<String> groups = new HashSet<String>();
        for (WorldGroupProvider p : providers) {
            try {
                groups.addAll(p.groupsOf(world));
            } catch (RuntimeException e) {
                // Uma fonte com problema não pode travar o resgate nas outras.
            }
        }
        return new WorldContext(world, groups);
    }

    public Map<String, Set<String>> allGroups() {
        Map<String, Set<String>> out = new LinkedHashMap<String, Set<String>>();
        for (WorldGroupProvider p : providers) {
            try {
                for (Map.Entry<String, Set<String>> e : p.allGroups().entrySet()) {
                    Set<String> set = out.get(e.getKey());
                    if (set == null) {
                        set = new HashSet<String>();
                        out.put(e.getKey(), set);
                    }
                    set.addAll(e.getValue());
                }
            } catch (RuntimeException ignored) {
                // idem
            }
        }
        return out;
    }
}
