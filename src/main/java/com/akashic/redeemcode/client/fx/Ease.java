package com.akashic.redeemcode.client.fx;

/** Curvas de suavização. Todas recebem t em [0,1] (valores fora são limitados). */
public final class Ease {

    private Ease() {
    }

    public static float clamp(float t) {
        return t < 0f ? 0f : (t > 1f ? 1f : t);
    }

    /** Progresso de uma janela de tempo: 0 antes de {@code start}, 1 depois de {@code start + duration}. */
    public static float window(float elapsed, float start, float duration) {
        return clamp((elapsed - start) / duration);
    }

    public static float outCubic(float t) {
        float c = clamp(t) - 1f;
        return c * c * c + 1f;
    }

    public static float inCubic(float t) {
        float c = clamp(t);
        return c * c * c;
    }

    public static float outQuad(float t) {
        float c = clamp(t);
        return c * (2f - c);
    }

    public static float outExpo(float t) {
        float c = clamp(t);
        return c >= 1f ? 1f : 1f - (float) Math.pow(2, -10 * c);
    }

    /** Passa um pouco do alvo e volta (overshoot). */
    public static float outBack(float t) {
        float c = clamp(t) - 1f;
        float s = 1.70158f;
        return c * c * ((s + 1f) * c + s) + 1f;
    }

    public static float inOutSine(float t) {
        return (float) (0.5 - 0.5 * Math.cos(Math.PI * clamp(t)));
    }

    public static float smoothstep(float edge0, float edge1, float x) {
        float t = clamp((x - edge0) / (edge1 - edge0));
        return t * t * (3f - 2f * t);
    }

    /** Mola amortecida: começa em {@code 1 - amount} e assenta em 1 passando um pouco do ponto. */
    public static float spring(float seconds, float amount) {
        if (seconds < 0f) {
            return 1f - amount;
        }
        return 1f - amount * (float) (Math.exp(-seconds * 9.0) * Math.cos(seconds * 26.0));
    }

    public static float lerp(float a, float b, float t) {
        return a + (b - a) * t;
    }

    /** Aproxima {@code current} de {@code target} de forma independente do FPS. */
    public static float approach(float current, float target, float speed, float dt) {
        float k = 1f - (float) Math.exp(-speed * dt);
        return current + (target - current) * k;
    }
}
