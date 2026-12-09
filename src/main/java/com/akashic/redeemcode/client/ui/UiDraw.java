package com.akashic.redeemcode.client.ui;

import net.minecraft.client.renderer.Tessellator;
import net.minecraft.util.ResourceLocation;
import org.lwjgl.opengl.GL11;

/** Primitivas de desenho com coordenadas em float (sem arredondar para o pixel da GUI). */
public final class UiDraw {

    /** Quando ligado, os quads somam luz (blend aditivo) em vez de cobrir. */
    private static boolean additive;

    private UiDraw() {
    }

    public static void setAdditive(boolean value) {
        additive = value;
    }

    public static void texture(ResourceLocation tex, float x, float y, float w, float h, float alpha) {
        texture(tex, x, y, w, h, 0f, 0f, 1f, 1f, alpha);
    }

    public static void texture(ResourceLocation tex, float x, float y, float w, float h,
                               float u0, float v0, float u1, float v1, float alpha) {
        UiAssets.bind(tex);
        quad(x, y, w, h, u0, v0, u1, v1, 1f, 1f, 1f, alpha);
    }

    /** Quad texturizado com a textura já ligada. */
    public static void quad(float x, float y, float w, float h, float u0, float v0, float u1, float v1,
                            float r, float g, float b, float a) {
        GL11.glEnable(GL11.GL_TEXTURE_2D);
        GL11.glEnable(GL11.GL_BLEND);
        GL11.glBlendFunc(GL11.GL_SRC_ALPHA, additive ? GL11.GL_ONE : GL11.GL_ONE_MINUS_SRC_ALPHA);
        GL11.glDisable(GL11.GL_ALPHA_TEST);
        GL11.glColor4f(r, g, b, a);
        Tessellator t = Tessellator.instance;
        t.startDrawingQuads();
        t.addVertexWithUV(x, y + h, 0, u0, v1);
        t.addVertexWithUV(x + w, y + h, 0, u1, v1);
        t.addVertexWithUV(x + w, y, 0, u1, v0);
        t.addVertexWithUV(x, y, 0, u0, v0);
        t.draw();
        GL11.glColor4f(1f, 1f, 1f, 1f);
        GL11.glEnable(GL11.GL_ALPHA_TEST);
    }

    /** Retângulo sólido (ARGB). */
    public static void rect(float x, float y, float w, float h, int argb) {
        float a = (argb >>> 24) / 255f;
        float r = ((argb >> 16) & 0xFF) / 255f;
        float g = ((argb >> 8) & 0xFF) / 255f;
        float b = (argb & 0xFF) / 255f;
        GL11.glDisable(GL11.GL_TEXTURE_2D);
        GL11.glEnable(GL11.GL_BLEND);
        GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
        GL11.glColor4f(r, g, b, a);
        Tessellator t = Tessellator.instance;
        t.startDrawingQuads();
        t.addVertex(x, y + h, 0);
        t.addVertex(x + w, y + h, 0);
        t.addVertex(x + w, y, 0);
        t.addVertex(x, y, 0);
        t.draw();
        GL11.glColor4f(1f, 1f, 1f, 1f);
        GL11.glEnable(GL11.GL_TEXTURE_2D);
    }

    public static float easeOutCubic(float t) {
        float c = Math.max(0f, Math.min(1f, t)) - 1f;
        return c * c * c + 1f;
    }
}
