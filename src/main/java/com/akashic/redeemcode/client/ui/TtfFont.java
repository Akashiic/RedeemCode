package com.akashic.redeemcode.client.ui;

import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;

import com.akashic.redeemcode.AkashicRedeemCode;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.TextureUtil;
import net.minecraft.util.ResourceLocation;
import org.lwjgl.opengl.GL11;

/**
 * Fonte TrueType pré-renderizada em atlas.
 * <p>
 * Os glifos (ASCII + Latin-1, o que cobre o português) são desenhados com antialiasing do Java2D
 * no tamanho real em pixels da tela ({@link #setDensity}). Quando a janela ou a escala da GUI muda,
 * o atlas é refeito. Assim o texto fica nítido e os traços finos da fonte serifada não somem, o que
 * aconteceria se um atlas grande fosse reduzido.
 */
public final class TtfFont {

    private static final int PADDING = 3;
    /** Pixels reais por pixel do canvas. Atualizado pela tela a cada frame. */
    private static float density = 1f;
    private static final Map<String, TtfFont> CACHE = new HashMap<String, TtfFont>();
    /**
     * Fonte original de cada arquivo, lida uma vez. {@code Font.createFont(InputStream)} grava um arquivo
     * temporário a cada chamada; refazer o atlas a cada mudança de janela enchia a pasta temp.
     */
    private static final Map<ResourceLocation, Font> BASE = new HashMap<ResourceLocation, Font>();

    private final ResourceLocation file;
    private final float size;
    private final Glyph[] glyphs = new Glyph[256];
    private int textureId = -1;
    private int atlasW;
    private int atlasH;
    private float ascent;
    private float lineHeight;
    private boolean failed;
    private float bakedDensity;

    private static final class Glyph {
        float u0, v0, u1, v1;
        float width, height, advance;
    }

    private TtfFont(ResourceLocation file, float size) {
        this.file = file;
        this.size = size;
    }

    /** Define quantos pixels reais cabem num pixel do canvas (escala da tela × escala da GUI). */
    public static void setDensity(float value) {
        density = Math.max(0.25f, Math.min(4f, value));
    }

    /** Fonte no tamanho dado, em pixels do canvas de referência. */
    public static TtfFont get(ResourceLocation file, float size) {
        String key = file + "@" + size;
        TtfFont f = CACHE.get(key);
        if (f == null) {
            f = new TtfFont(file, size);
            CACHE.put(key, f);
        }
        return f;
    }

    public float getLineHeight() {
        ensure();
        return lineHeight;
    }

    public float width(String text) {
        ensure();
        float w = 0;
        for (int i = 0; i < text.length(); i++) {
            Glyph g = glyph(text.charAt(i));
            if (g != null) {
                w += g.advance;
            }
        }
        return w;
    }

    /** Desenha com o topo da linha em {@code y}. */
    public void draw(String text, float x, float y, int rgb, float alpha) {
        ensure();
        if (failed) {
            Minecraft.getMinecraft().fontRenderer.drawString(text, (int) x, (int) y, rgb);
            return;
        }
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, textureId);
        float r = ((rgb >> 16) & 0xFF) / 255f;
        float g = ((rgb >> 8) & 0xFF) / 255f;
        float b = (rgb & 0xFF) / 255f;
        float pen = x;
        for (int i = 0; i < text.length(); i++) {
            Glyph gl = glyph(text.charAt(i));
            if (gl == null) {
                continue;
            }
            if (gl.width > 0) {
                UiDraw.quad(pen - (PADDING + 1) / bakedDensity, y - PADDING / bakedDensity, gl.width, gl.height,
                        gl.u0, gl.v0, gl.u1, gl.v1, r, g, b, alpha);
            }
            pen += gl.advance;
        }
    }

    /** Desenha centralizado verticalmente em {@code centerY}. */
    public void drawCenteredY(String text, float x, float centerY, int rgb, float alpha) {
        draw(text, x, centerY - getLineHeight() / 2f, rgb, alpha);
    }

    /** Desenha centralizado nos dois eixos. */
    public void drawCentered(String text, float centerX, float centerY, int rgb, float alpha) {
        draw(text, centerX - width(text) / 2f, centerY - getLineHeight() / 2f, rgb, alpha);
    }

    private Glyph glyph(char c) {
        if (c < glyphs.length && glyphs[c] != null) {
            return glyphs[c];
        }
        return glyphs['?'];
    }

    private void ensure() {
        if (failed) {
            return;
        }
        if (textureId != -1 && Math.abs(density - bakedDensity) / bakedDensity < 0.04f) {
            return;
        }
        if (textureId != -1) {
            TextureUtil.deleteTexture(textureId);
            textureId = -1;
        }
        try {
            bake();
        } catch (Exception e) {
            failed = true;
            AkashicRedeemCode.LOG.error("Falha ao carregar a fonte {}; usando a fonte do Minecraft.", file, e);
        }
    }

    private void bake() throws Exception {
        Font base = BASE.get(file);
        if (base == null) {
            InputStream in = Minecraft.getMinecraft().getResourceManager().getResource(file).getInputStream();
            try {
                base = Font.createFont(Font.TRUETYPE_FONT, in);
            } finally {
                in.close();
            }
            BASE.put(file, base);
        }
        Font font = base.deriveFont(Math.max(6f, size * density));
        BufferedImage probe = new BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB);
        Graphics2D pg = probe.createGraphics();
        pg.setFont(font);
        FontMetrics fm = pg.getFontMetrics();
        pg.dispose();

        int cellH = fm.getAscent() + fm.getDescent() + PADDING * 2;
        // Empacota em linhas de até 2048 px.
        int maxW = 2048;
        int x = 0;
        int y = 0;
        int[] px = new int[256];
        int[] py = new int[256];
        int[] cw = new int[256];
        for (int c = 32; c < 256; c++) {
            if (c >= 127 && c < 160) {
                continue;
            }
            int w = fm.charWidth((char) c) + PADDING * 2 + 4;
            if (x + w > maxW) {
                x = 0;
                y += cellH;
            }
            px[c] = x;
            py[c] = y;
            cw[c] = w;
            x += w;
        }
        atlasW = maxW;
        atlasH = Integer.highestOneBit(y + cellH - 1) << 1;

        BufferedImage atlas = new BufferedImage(atlasW, atlasH, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = atlas.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON);
        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        g.setFont(font);
        g.setColor(Color.WHITE);
        float inv = 1f / density;
        for (int c = 32; c < 256; c++) {
            if (cw[c] == 0) {
                continue;
            }
            g.drawString(String.valueOf((char) c), px[c] + PADDING + 1, py[c] + PADDING + fm.getAscent());
            Glyph gl = new Glyph();
            gl.u0 = px[c] / (float) atlasW;
            gl.v0 = py[c] / (float) atlasH;
            gl.u1 = (px[c] + cw[c]) / (float) atlasW;
            gl.v1 = (py[c] + cellH) / (float) atlasH;
            gl.width = c == ' ' ? 0 : cw[c] * inv;
            gl.height = cellH * inv;
            gl.advance = fm.charWidth((char) c) * inv;
            glyphs[c] = gl;
        }
        g.dispose();

        ascent = fm.getAscent() * inv;
        lineHeight = (fm.getAscent() + fm.getDescent()) * inv;
        bakedDensity = density;
        textureId = TextureUtil.glGenTextures();
        // Já está no tamanho real: só filtro linear, sem mipmaps (que apagariam os traços finos).
        TextureUtil.uploadTextureImageAllocate(textureId, atlas, true, true);
    }

    public float getAscent() {
        ensure();
        return ascent;
    }
}
