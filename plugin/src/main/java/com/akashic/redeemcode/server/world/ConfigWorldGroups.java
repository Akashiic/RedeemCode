package com.akashic.redeemcode.server.world;

import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import org.bukkit.configuration.ConfigurationSection;

/** Grupos declarados em {@code gruposDeMundo} no config.yml. */
public final class ConfigWorldGroups implements WorldGroupProvider {

    private final Map<String, Set<String>> groups = new LinkedHashMap<String, Set<String>>();

    public void read(ConfigurationSection root) {
        groups.clear();
        ConfigurationSection sec = root.getConfigurationSection("gruposDeMundo");
        if (sec == null) {
            return;
        }
        for (String group : sec.getKeys(false)) {
            List<String> worlds = sec.getStringList(group);
            Set<String> set = new HashSet<String>();
            for (String w : worlds) {
                set.add(w.trim().toLowerCase(Locale.ROOT));
            }
            groups.put(group.toLowerCase(Locale.ROOT), set);
        }
    }

    @Override
    public String name() {
        return "config.yml";
    }

    @Override
    public Set<String> groupsOf(String world) {
        String w = world.toLowerCase(Locale.ROOT);
        Set<String> out = new HashSet<String>();
        for (Map.Entry<String, Set<String>> e : groups.entrySet()) {
            if (e.getValue().contains(w)) {
                out.add(e.getKey());
            }
        }
        return out;
    }

    @Override
    public Map<String, Set<String>> allGroups() {
        return Collections.unmodifiableMap(groups);
    }
}
