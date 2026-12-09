package com.akashic.redeemcode.client.fx;

import net.minecraft.client.renderer.Tessellator;
import org.lwjgl.opengl.GL11;

/**
 * Motor de partículas da interface.
 * <p>
 * Pool fixo em arrays (nenhum objeto criado por quadro, então nada de travadinha do garbage collector).
 * Cada partícula tem física própria: velocidade, gravidade, arrasto, vento (oscilação), atração para um
 * ponto, rotação, e tamanho/cor/alfa que mudam ao longo da vida. Tudo é desenhado com blend aditivo,
 * agrupado por textura (uma chamada de desenho por tipo).
 * <p>
 * Uso fluente: {@code fx.spawn(Particles.GLOW, x, y, vx, vy, vida).size(6, 1).color(0xFFE6A0, 0x802010)}.
 */
public final class Particles {

    public static final int GLOW = FxTextures.GLOW;
    public static final int STAR = FxTextures.STAR;
    public static final int STREAK = FxTextures.STREAK;
    public static final int SHARD = FxTextures.SHARD;
    private static final int TYPES = 4;

    private final int capacity;
    private int count;
    private int cur = -1;

    private final int[] type;
    private final float[] x, y, vx, vy, gravity, drag, age, life;
    private final float[] size0, size1, rot, vrot, alpha, twinkle, stretch;
    private final float[] r0, g0, b0, r1, g1, b1;
    private final float[] wobble, wobbleFreq, seed;
    private final float[] pullX, pullY, pull;
    private final float[] fadeIn, fadeOut;

    public Particles(int capacity) {
        this.capacity = capacity;
        type = new int[capacity];
        x = new float[capacity];
        y = new float[capacity];
        vx = new float[capacity];
        vy = new float[capacity];
        gravity = new float[capacity];
        drag = new float[capacity];
        age = new float[capacity];
        life = new float[capacity];
        size0 = new float[capacity];
        size1 = new float[capacity];
        rot = new float[capacity];
        vrot = new float[capacity];
        alpha = new float[capacity];
        twinkle = new float[capacity];
        stretch = new float[capacity];
        r0 = new float[capacity];
        g0 = new float[capacity];
        b0 = new float[capacity];
        r1 = new float[capacity];
        g1 = new float[capacity];
        b1 = new float[capacity];
        wobble = new float[capacity];
        wobbleFreq = new float[capacity];
        seed = new float[capacity];
        pullX = new float[capacity];
        pullY = new float[capacity];
        pull = new float[capacity];
        fadeIn = new float[capacity];
        fadeOut = new float[capacity];
    }

    public int count() {
        return count;
    }

    public void clear() {
        count = 0;
    }

    /** Cria uma partícula. Se o pool estiver cheio, as chamadas seguintes da cadeia não fazem nada. */
    public Particles spawn(int kind, float px, float py, float pvx, float pvy, float lifeSeconds) {
        if (count >= capacity) {
            cur = -1;
            return this;
        }
        int i = cur = count++;
        type[i] = kind;
        x[i] = px;
        y[i] = py;
        vx[i] = pvx;
        vy[i] = pvy;
        life[i] = Math.max(0.01f, lifeSeconds);
        age[i] = 0f;
        gravity[i] = 0f;
        drag[i] = 0f;
        size0[i] = size1[i] = 8f;
        rot[i] = 0f;
        vrot[i] = 0f;
        alpha[i] = 1f;
        twinkle[i] = 0f;
        stretch[i] = 0f;
        r0[i] = g0[i] = b0[i] = r1[i] = g1[i] = b1[i] = 1f;
        wobble[i] = 0f;
        wobbleFreq[i] = 0f;
        seed[i] = (float) (Math.random() * 100.0);
        pull[i] = 0f;
        fadeIn[i] = 0.08f;
        fadeOut[i] = 0.4f;
        return this;
    }

    public Particles size(float start, float end) {
        if (cur >= 0) {
            size0[cur] = start;
            size1[cur] = end;
        }
        return this;
    }

    /** Cor inicial e final (RGB), interpoladas ao longo da vida. */
    public Particles color(int start, int end) {
        if (cur >= 0) {
            r0[cur] = ((start >> 16) & 0xFF) / 255f;
            g0[cur] = ((start >> 8) & 0xFF) / 255f;
            b0[cur] = (start & 0xFF) / 255f;
            r1[cur] = ((end >> 16) & 0xFF) / 255f;
            g1[cur] = ((end >> 8) & 0xFF) / 255f;
            b1[cur] = (end & 0xFF) / 255f;
        }
        return this;
    }

    public Particles alpha(float value) {
        if (cur >= 0) {
            alpha[cur] = value;
        }
        return this;
    }

    public Particles gravity(float value) {
        if (cur >= 0) {
            gravity[cur] = value;
        }
        return this;
    }

    /** Arrasto em 1/s: a velocidade cai pela metade em ln(2)/drag segundos. */
    public Particles drag(float value) {
        if (cur >= 0) {
            drag[cur] = value;
        }
        return this;
    }

    public Particles spin(float angle, float speed) {
        if (cur >= 0) {
            rot[cur] = angle;
            vrot[cur] = speed;
        }
        return this;
    }

    /** Vento: aceleração lateral oscilante (px/s²) com frequência em rad/s. */
    public Particles wobble(float amount, float frequency) {
        if (cur >= 0) {
            wobble[cur] = amount;
            wobbleFreq[cur] = frequency;
        }
        return this;
    }

    /** Cintilação do alfa (0 = nenhuma, 1 = pisca até apagar). */
    public Particles twinkle(float amount) {
        if (cur >= 0) {
            twinkle[cur] = amount;
        }
        return this;
    }

    /** Para traços: comprimento extra em segundos de trajetória. */
    public Particles stretch(float seconds) {
        if (cur >= 0) {
            stretch[cur] = seconds;
        }
        return this;
    }

    /** Atração tipo mola para um ponto (1/s²). Com velocidade tangencial, faz espiral. */
    public Particles pull(float tx, float ty, float strength) {
        if (cur >= 0) {
            pullX[cur] = tx;
            pullY[cur] = ty;
            pull[cur] = strength;
        }
        return this;
    }

    /** Frações da vida usadas para aparecer e sumir. */
    public Particles fade(float in, float out) {
        if (cur >= 0) {
            fadeIn[cur] = in;
            fadeOut[cur] = out;
        }
        return this;
    }

    /** Atraso antes de aparecer. */
    public Particles delay(float seconds) {
        if (cur >= 0) {
            age[cur] = -seconds;
        }
        return this;
    }

    public void update(float dt) {
        for (int i = 0; i < count; i++) {
            age[i] += dt;
            if (age[i] >= life[i]) {
                remove(i);
                i--;
                continue;
            }
            if (age[i] < 0f) {
                continue;
            }
            float a = age[i];
            if (wobble[i] != 0f) {
                vx[i] += (float) Math.sin(a * wobbleFreq[i] + seed[i]) * wobble[i] * dt;
                vy[i] += (float) Math.cos(a * wobbleFreq[i] * 0.73f + seed[i] * 1.3f) * wobble[i] * 0.4f * dt;
            }
            if (pull[i] != 0f) {
                vx[i] += (pullX[i] - x[i]) * pull[i] * dt;
                vy[i] += (pullY[i] - y[i]) * pull[i] * dt;
            }
            vy[i] += gravity[i] * dt;
            if (drag[i] != 0f) {
                float k = (float) Math.exp(-drag[i] * dt);
                vx[i] *= k;
                vy[i] *= k;
            }
            x[i] += vx[i] * dt;
            y[i] += vy[i] * dt;
            rot[i] += vrot[i] * dt;
        }
    }

    private void remove(int i) {
        int last = --count;
        if (i == last) {
            return;
        }
        type[i] = type[last];
        x[i] = x[last];
        y[i] = y[last];
        vx[i] = vx[last];
        vy[i] = vy[last];
        gravity[i] = gravity[last];
        drag[i] = drag[last];
        age[i] = age[last];
        life[i] = life[last];
        size0[i] = size0[last];
        size1[i] = size1[last];
        rot[i] = rot[last];
        vrot[i] = vrot[last];
        alpha[i] = alpha[last];
        twinkle[i] = twinkle[last];
        stretch[i] = stretch[last];
        r0[i] = r0[last];
        g0[i] = g0[last];
        b0[i] = b0[last];
        r1[i] = r1[last];
        g1[i] = g1[last];
        b1[i] = b1[last];
        wobble[i] = wobble[last];
        wobbleFreq[i] = wobbleFreq[last];
        seed[i] = seed[last];
        pullX[i] = pullX[last];
        pullY[i] = pullY[last];
        pull[i] = pull[last];
        fadeIn[i] = fadeIn[last];
        fadeOut[i] = fadeOut[last];
    }

    /** Desenha todas as partículas vivas. {@code master} multiplica o alfa (fade da tela). */
    public void render(float master) {
        if (count == 0 || master <= 0f) {
            return;
        }
        GL11.glEnable(GL11.GL_TEXTURE_2D);
        GL11.glEnable(GL11.GL_BLEND);
        GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE);
        GL11.glDisable(GL11.GL_ALPHA_TEST);
        GL11.glShadeModel(GL11.GL_SMOOTH);
        Tessellator t = Tessellator.instance;
        for (int kind = 0; kind < TYPES; kind++) {
            boolean any = false;
            for (int i = 0; i < count; i++) {
                if (type[i] == kind && age[i] >= 0f) {
                    any = true;
                    break;
                }
            }
            if (!any) {
                continue;
            }
            FxTextures.bind(kind);
            t.startDrawingQuads();
            for (int i = 0; i < count; i++) {
                if (type[i] != kind || age[i] < 0f) {
                    continue;
                }
                float p = age[i] / life[i];
                float a = alpha[i] * master;
                if (p < fadeIn[i]) {
                    a *= p / fadeIn[i];
                }
                float outStart = 1f - fadeOut[i];
                if (p > outStart) {
                    a *= 1f - Ease.smoothstep(outStart, 1f, p);
                }
                if (twinkle[i] > 0f) {
                    float s = 0.5f + 0.5f * (float) Math.sin(age[i] * 7f + seed[i] * 3f);
                    a *= 1f - twinkle[i] * s * s;
                }
                if (a <= 0.003f) {
                    continue;
                }
                float r = r0[i] + (r1[i] - r0[i]) * p;
                float g = g0[i] + (g1[i] - g0[i]) * p;
                float b = b0[i] + (b1[i] - b0[i]) * p;
                float s = size0[i] + (size1[i] - size0[i]) * p;
                t.setColorRGBA_F(r, g, b, Math.min(1f, a));
                if (kind == STREAK) {
                    float speed = (float) Math.sqrt(vx[i] * vx[i] + vy[i] * vy[i]);
                    float ang = (float) Math.atan2(vy[i], vx[i]);
                    float halfLen = s * 0.6f + speed * stretch[i];
                    quad(t, x[i], y[i], halfLen, s * 0.5f, ang);
                } else {
                    quad(t, x[i], y[i], s * 0.5f, s * 0.5f, rot[i]);
                }
            }
            t.draw();
        }
        GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
        GL11.glEnable(GL11.GL_ALPHA_TEST);
        GL11.glColor4f(1f, 1f, 1f, 1f);
    }

    /** Quad girado: hx ao longo do ângulo, hy perpendicular. */
    static void quad(Tessellator t, float cx, float cy, float hx, float hy, float angle) {
        float c = (float) Math.cos(angle);
        float s = (float) Math.sin(angle);
        float ax = c * hx, ay = s * hx;
        float bx = -s * hy, by = c * hy;
        t.addVertexWithUV(cx - ax + bx, cy - ay + by, 0, 0, 1);
        t.addVertexWithUV(cx + ax + bx, cy + ay + by, 0, 1, 1);
        t.addVertexWithUV(cx + ax - bx, cy + ay - by, 0, 1, 0);
        t.addVertexWithUV(cx - ax - bx, cy - ay - by, 0, 0, 0);
    }

    /** Um sprite de luz avulso (glow, estrela, anel) já em modo aditivo. */
    public static void sprite(int texture, float cx, float cy, float w, float h, float angle, int rgb, float a) {
        if (a <= 0.003f) {
            return;
        }
        FxTextures.bind(texture);
        GL11.glEnable(GL11.GL_TEXTURE_2D);
        GL11.glEnable(GL11.GL_BLEND);
        GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE);
        GL11.glDisable(GL11.GL_ALPHA_TEST);
        Tessellator t = Tessellator.instance;
        t.startDrawingQuads();
        t.setColorRGBA_F(((rgb >> 16) & 0xFF) / 255f, ((rgb >> 8) & 0xFF) / 255f, (rgb & 0xFF) / 255f, Math.min(1f, a));
        quad(t, cx, cy, w * 0.5f, h * 0.5f, angle);
        t.draw();
        GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
        GL11.glEnable(GL11.GL_ALPHA_TEST);
        GL11.glColor4f(1f, 1f, 1f, 1f);
    }
}
