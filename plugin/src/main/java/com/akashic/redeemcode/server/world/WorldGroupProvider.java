package com.akashic.redeemcode.server.world;

import java.util.Map;
import java.util.Set;

/** Fonte de grupos de mundo (config.yml, MirrorProgress, ...). Chamado só na thread principal. */
public interface WorldGroupProvider {

    /** Nome curto para logs e para o /aredeem grupos. */
    String name();

    /** Grupos que contêm o mundo. Nunca {@code null}. */
    Set<String> groupsOf(String world);

    /** Todos os grupos conhecidos e seus mundos, para Tab e listagem. */
    Map<String, Set<String>> allGroups();
}
