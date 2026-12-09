package com.akashic.redeemcode.client.fx;

import java.awt.RenderingHints;
import java.awt.geom.Path2D;
import java.awt.image.BufferedImage;

import com.akashic.redeemcode.client.ui.HdTexture;

import net.minecraft.client.renderer.texture.TextureUtil;
import org.lwjgl.opengl.GL11;

/**
 * Texturas dos efeitos, geradas por código na primeira vez que são usadas.
 * <p>
 * Todas são brancas com a intensidade no alfa: a cor vem do vértice e o blend aditivo faz a luz.
 * Um glow já "borrado" na textura dá o mesmo resultado de um bloom, sem custo de pós-processamento.
 */
public final class FxTextures {

    public static final int GLOW = 0;
    public static final int STAR = 1;
    public static final int STREAK = 2;
    public static final int SHARD = 3;
    public static final int RING = 4;
    private static final int COUNT = 5;

    private static int[] ids;

    private FxTextures() {
    }

    public static void bind(int which) {
        ensure();
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, ids[which]);
    }

    private static void ensure() {
        if (ids != null) {
            return;
        }
        ids = new int[COUNT];
        ids[GLOW] = upload(glow(64));
        ids[STAR] = upload(star(128));
        ids[STREAK] = upload(streak(64, 16));
        ids[SHARD] = upload(shard(32));
        ids[RING] = upload(ring(256));
    }

    private static int upload(BufferedImage image) {
        int id = TextureUtil.glGenTextures();
        HdTexture.upload(id, image);
        return id;
    }

    private static int white(float alpha) {
        int a = (int) (Math.max(0f, Math.min(1f, alpha)) * 255f + 0.5f);
        return (a << 24) | 0xFFFFFF;
    }

    /** Ponto de luz com queda gaussiana que chega a zero na borda. */
    private static BufferedImage glow(int size) {
        BufferedImage img = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
        double floor = Math.exp(-5.0);
        for (int y = 0; y < size; y++) {
            for (int x = 0; x < size; x++) {
                double u = (x + 0.5) / size * 2 - 1;
                double v = (y + 0.5) / size * 2 - 1;
                double r2 = u * u + v * v;
                double a = r2 >= 1 ? 0 : (Math.exp(-r2 * 5.0) - floor) / (1 - floor);
                img.setRGB(x, y, white((float) a));
            }
        }
        return img;
    }

    /** Estrela de 4 pontas com núcleo e halo (o brilho de "flare"). */
    private static BufferedImage star(int size) {
        BufferedImage img = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < size; y++) {
            for (int x = 0; x < size; x++) {
                double u = (x + 0.5) / size * 2 - 1;
                double v = (y + 0.5) / size * 2 - 1;
                double au = Math.abs(u);
                double av = Math.abs(v);
                double r2 = u * u + v * v;
                double rayH = Math.exp(-av * 30) * Math.pow(Math.max(0, 1 - au), 2.2);
                double rayV = Math.exp(-au * 30) * Math.pow(Math.max(0, 1 - av), 2.2);
                double core = Math.exp(-r2 * 40);
                double halo = Math.max(0, Math.exp(-r2 * 7) - Math.exp(-7)) * 0.35;
                img.setRGB(x, y, white((float) Math.min(1, rayH + rayV + core + halo)));
            }
        }
        return img;
    }

    /** Traço alongado (faísca em alta velocidade), mais forte no centro. */
    private static BufferedImage streak(int w, int h) {
        BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                double u = (x + 0.5) / w * 2 - 1;
                double v = (y + 0.5) / h * 2 - 1;
                double along = Math.pow(Math.max(0, 1 - u * u), 1.5);
                double across = Math.max(0, Math.exp(-v * v * 5) - Math.exp(-5));
                img.setRGB(x, y, white((float) (along * across)));
            }
        }
        return img;
    }

    /** Caco de vidro: triângulo irregular com borda suave. */
    private static BufferedImage shard(int size) {
        BufferedImage img = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
        java.awt.Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        Path2D.Float p = new Path2D.Float();
        p.moveTo(size * 0.50f, size * 0.06f);
        p.lineTo(size * 0.90f, size * 0.70f);
        p.lineTo(size * 0.62f, size * 0.94f);
        p.lineTo(size * 0.12f, size * 0.62f);
        p.closePath();
        g.setColor(new java.awt.Color(255, 255, 255, 150));
        g.fill(p);
        g.setColor(new java.awt.Color(255, 255, 255, 255));
        g.setStroke(new java.awt.BasicStroke(size * 0.06f));
        g.draw(p);
        g.dispose();
        return img;
    }

    /** Anel fino (onda de choque quando não há shader). */
    private static BufferedImage ring(int size) {
        BufferedImage img = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < size; y++) {
            for (int x = 0; x < size; x++) {
                double u = (x + 0.5) / size * 2 - 1;
                double v = (y + 0.5) / size * 2 - 1;
                double r = Math.sqrt(u * u + v * v);
                double d = (r - 0.86) / 0.07;
                double a = r > 0.99 ? 0 : Math.exp(-d * d);
                img.setRGB(x, y, white((float) a));
            }
        }
        return img;
    }
}
