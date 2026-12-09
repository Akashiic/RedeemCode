package com.akashic.redeemcode.client.fx;

import net.minecraftforge.common.config.Configuration;

/** Preferências de efeitos visuais e sonoros da tela (arquivo akashicredeemcode-client.cfg). */
public final class FxSettings {

    public enum Quality { ALTO, MEDIO, BAIXO, DESLIGADO }

    public static Quality quality = Quality.ALTO;
    /** Sem tremidas, flashes nem distorção (acessibilidade). */
    public static boolean reduceMotion;
    /** Volume geral dos sons da interface, de 0 a 1. */
    public static float volume = 1f;
    /** Crepitar de fogo bem baixinho enquanto a tela está aberta. */
    public static boolean ambience = true;

    private FxSettings() {
    }

    public static void load(Configuration cfg) {
        String q = cfg.getString("qualidade", "efeitos", "ALTO",
                "Qualidade dos efeitos visuais: ALTO, MEDIO, BAIXO ou DESLIGADO.",
                new String[] {"ALTO", "MEDIO", "BAIXO", "DESLIGADO"});
        try {
            quality = Quality.valueOf(q.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            quality = Quality.ALTO;
        }
        reduceMotion = cfg.getBoolean("reduzirMovimento", "efeitos", false,
                "Desliga tremidas, flashes e distorção da tela.");
        volume = cfg.getFloat("volume", "sons", 1f, 0f, 1f, "Volume dos sons da tela de resgate.");
        ambience = cfg.getBoolean("ambiente", "sons", true, "Som ambiente da lanterna enquanto a tela está aberta.");
    }

    public static boolean enabled() {
        return quality != Quality.DESLIGADO;
    }

    /** Fração de partículas em relação ao nível ALTO. */
    public static float particles() {
        switch (quality) {
            case ALTO: return 1f;
            case MEDIO: return 0.55f;
            case BAIXO: return 0.25f;
            default: return 0f;
        }
    }

    /** Shaders (distorção da onda de choque) só no ALTO. */
    public static boolean shaders() {
        return quality == Quality.ALTO && !reduceMotion;
    }

    /** Brilhos e glows (desligados só no BAIXO e DESLIGADO). */
    public static boolean glows() {
        return quality == Quality.ALTO || quality == Quality.MEDIO;
    }
}
