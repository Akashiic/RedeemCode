package com.akashic.redeemcode.client.audio;

import java.util.HashMap;
import java.util.Map;
import java.util.Random;

import com.akashic.redeemcode.AkashicRedeemCode;
import com.akashic.redeemcode.client.fx.FxSettings;

import net.minecraft.client.Minecraft;
import net.minecraft.client.audio.ISound;
import net.minecraft.client.audio.MovingSound;
import net.minecraft.client.audio.PositionedSound;
import net.minecraft.util.ResourceLocation;

/**
 * Sons da interface (assets/akashicredeemcode/sounds.json).
 * <p>
 * Cada som repetível tem várias gravações: a escolhida nunca é igual à anterior e o pitch varia um pouco a
 * cada toque, para não soar robótico. Os loops (carregando, ambiente) entram e saem com fade.
 */
public final class UiSounds {

    private static final Random RANDOM = new Random();
    private static final Map<String, Integer> LAST = new HashMap<String, Integer>();
    /** Na prévia de desenvolvimento, cada som tocado é registrado no log (para montar o áudio do vídeo). */
    private static final boolean LOG_EVENTS = System.getProperty("akashicredeemcode.preview") != null;

    static void logEvent(String kind, String event, float volume, float pitch) {
        if (LOG_EVENTS) {
            System.out.println("ARC-SFX " + System.currentTimeMillis() + " " + kind + " " + event + " " + volume + " " + pitch);
        }
    }

    private UiSounds() {
    }

    /** Toca um som único com pitch variando ±{@code jitter}. */
    public static void play(String event, float volume, float pitch, float jitter) {
        float v = volume * FxSettings.volume;
        if (v <= 0f) {
            return;
        }
        float p = pitch * (1f + (RANDOM.nextFloat() * 2f - 1f) * jitter);
        logEvent("PLAY", event, v, p);
        try {
            Minecraft.getMinecraft().getSoundHandler().playSound(new OneShot(location(event), v, p));
        } catch (RuntimeException e) {
            AkashicRedeemCode.LOG.debug("Falha ao tocar {}: {}", event, e.toString());
        }
    }

    public static void play(String event, float volume) {
        play(event, volume, 1f, 0f);
    }

    /** Sorteia uma das {@code variations} gravações ({@code base1..baseN}) sem repetir a última. */
    public static void playVariation(String base, int variations, float volume, float jitter) {
        Integer last = LAST.get(base);
        int pick = 1 + RANDOM.nextInt(variations);
        if (variations > 1 && last != null && pick == last) {
            pick = pick % variations + 1;
        }
        LAST.put(base, pick);
        play(base + pick, volume, 1f, jitter);
    }

    /** Começa um loop que entra com fade. Guarde o retorno para mudar volume/pitch ou parar. */
    public static Loop loop(String event, float volume, float fadeInSeconds) {
        Loop loop = new Loop(location(event), volume * FxSettings.volume, fadeInSeconds);
        if (loop.target <= 0f) {
            return null;
        }
        loop.event = event;
        logEvent("LOOP", event, loop.target, 1f);
        try {
            Minecraft.getMinecraft().getSoundHandler().playSound(loop);
        } catch (RuntimeException e) {
            return null;
        }
        return loop;
    }

    private static ResourceLocation location(String event) {
        return new ResourceLocation(AkashicRedeemCode.MODID, event);
    }

    private static final class OneShot extends PositionedSound {
        OneShot(ResourceLocation location, float volume, float pitch) {
            super(location);
            this.volume = volume;
            this.field_147663_c = pitch;
            this.field_147666_i = ISound.AttenuationType.NONE;
            this.repeat = false;
            this.field_147665_h = 0;
        }
    }

    /** Som em loop controlado por código (atualizado a cada tick pelo SoundManager). */
    public static final class Loop extends MovingSound {
        private float target;
        private float step;
        private boolean stopping;
        private String event = "";

        Loop(ResourceLocation location, float target, float fadeInSeconds) {
            super(location);
            this.target = target;
            this.repeat = true;
            this.field_147665_h = 0;
            this.field_147666_i = ISound.AttenuationType.NONE;
            this.field_147663_c = 1f;
            this.volume = fadeInSeconds <= 0f ? target : 0.0001f;
            this.step = fadeInSeconds <= 0f ? 1f : target / (fadeInSeconds * 20f);
        }

        public void setPitch(float pitch) {
            float p = Math.max(0.5f, Math.min(2f, pitch));
            if (Math.abs(p - field_147663_c) > 0.01f) {
                logEvent("PITCH", event, target, p);
            }
            this.field_147663_c = p;
        }

        public void setTarget(float value, float seconds) {
            target = value * FxSettings.volume;
            step = Math.max(0.0001f, Math.abs(target - volume) / Math.max(1f, seconds * 20f));
        }

        /** Some com fade e para sozinho. */
        public void fadeOut(float seconds) {
            if (!stopping) {
                logEvent("STOP", event, seconds, 1f);
            }
            stopping = true;
            target = 0f;
            step = Math.max(0.0001f, volume / Math.max(1f, seconds * 20f));
        }

        @Override
        public void update() {
            if (volume < target) {
                volume = Math.min(target, volume + step);
            } else if (volume > target) {
                volume = Math.max(target, volume - step);
            }
            if (stopping && volume <= 0.0005f) {
                donePlaying = true;
            }
        }
    }
}
