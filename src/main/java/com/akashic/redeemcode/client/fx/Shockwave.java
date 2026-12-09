package com.akashic.redeemcode.client.fx;

import java.nio.ByteBuffer;

import com.akashic.redeemcode.AkashicRedeemCode;

import net.minecraft.client.renderer.Tessellator;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GLContext;

/**
 * Onda de choque de verdade: copia o que já foi desenhado na tela para uma textura e desenha de volta
 * com um shader GLSL que desloca os pixels num anel que se expande (efeito de "ar sendo empurrado").
 * <p>
 * Se a placa não tiver OpenGL 2.0 ou o shader não compilar, {@link #available()} fica falso e a tela usa
 * um anel de luz simples no lugar.
 */
public final class Shockwave {

    private static final String VERTEX =
            "#version 110\n"
            + "void main() {\n"
            + "  gl_TexCoord[0] = gl_MultiTexCoord0;\n"
            + "  gl_Position = ftransform();\n"
            + "}\n";

    /** Coordenadas em unidades da GUI: center, radius e width; res = tamanho da tela em unidades da GUI. */
    private static final String FRAGMENT =
            "#version 110\n"
            + "uniform sampler2D scene;\n"
            + "uniform vec2 res;\n"
            + "uniform vec2 center;\n"
            + "uniform float radius;\n"
            + "uniform float width;\n"
            + "uniform float strength;\n"
            + "uniform float glow;\n"
            + "void main() {\n"
            + "  vec2 uv = gl_TexCoord[0].st;\n"
            + "  vec2 p = vec2(uv.x * res.x, (1.0 - uv.y) * res.y);\n"
            + "  vec2 d = p - center;\n"
            + "  float dist = length(d);\n"
            + "  float x = (dist - radius) / width;\n"
            + "  float band = exp(-x * x * 2.0);\n"
            + "  vec2 dir = dist > 0.001 ? d / dist : vec2(0.0);\n"
            + "  vec2 off = dir * strength * x * band;\n"
            + "  vec2 suv = uv - vec2(off.x / res.x, -off.y / res.y);\n"
            + "  vec3 c = texture2D(scene, suv).rgb;\n"
            + "  float rim = exp(-x * x * 6.0);\n"
            + "  c += vec3(1.0, 0.82, 0.5) * rim * glow;\n"
            + "  gl_FragColor = vec4(c, 1.0);\n"
            + "}\n";

    private static int program = -1;
    private static int texture;
    private static int texW;
    private static int texH;
    private static int uRes, uCenter, uRadius, uWidth, uStrength, uGlow, uScene;

    private Shockwave() {
    }

    public static boolean available() {
        if (program == -1) {
            program = compile();
        }
        return program > 0;
    }

    private static int compile() {
        try {
            if (!GLContext.getCapabilities().OpenGL20) {
                return 0;
            }
            int vs = shader(GL20.GL_VERTEX_SHADER, VERTEX);
            int fs = shader(GL20.GL_FRAGMENT_SHADER, FRAGMENT);
            if (vs == 0 || fs == 0) {
                if (vs != 0) {
                    GL20.glDeleteShader(vs);
                }
                if (fs != 0) {
                    GL20.glDeleteShader(fs);
                }
                return 0;
            }
            int p = GL20.glCreateProgram();
            GL20.glAttachShader(p, vs);
            GL20.glAttachShader(p, fs);
            GL20.glLinkProgram(p);
            boolean linked = GL20.glGetProgrami(p, GL20.GL_LINK_STATUS) != GL11.GL_FALSE;
            // Os shaders já estão no programa (ou falharam): não precisam ficar ocupando memória da placa.
            GL20.glDetachShader(p, vs);
            GL20.glDetachShader(p, fs);
            GL20.glDeleteShader(vs);
            GL20.glDeleteShader(fs);
            if (!linked) {
                AkashicRedeemCode.LOG.warn("Shader da onda de choque não linkou: {}", GL20.glGetProgramInfoLog(p, 2048));
                GL20.glDeleteProgram(p);
                return 0;
            }
            uScene = GL20.glGetUniformLocation(p, "scene");
            uRes = GL20.glGetUniformLocation(p, "res");
            uCenter = GL20.glGetUniformLocation(p, "center");
            uRadius = GL20.glGetUniformLocation(p, "radius");
            uWidth = GL20.glGetUniformLocation(p, "width");
            uStrength = GL20.glGetUniformLocation(p, "strength");
            uGlow = GL20.glGetUniformLocation(p, "glow");
            texture = GL11.glGenTextures();
            return p;
        } catch (Throwable t) {
            AkashicRedeemCode.LOG.warn("Shaders indisponíveis, usando efeito simples: {}", t.toString());
            return 0;
        }
    }

    private static int shader(int kind, String source) {
        int s = GL20.glCreateShader(kind);
        GL20.glShaderSource(s, source);
        GL20.glCompileShader(s);
        if (GL20.glGetShaderi(s, GL20.GL_COMPILE_STATUS) == GL11.GL_FALSE) {
            AkashicRedeemCode.LOG.warn("Shader não compilou: {}", GL20.glGetShaderInfoLog(s, 2048));
            GL20.glDeleteShader(s);
            return 0;
        }
        return s;
    }

    /**
     * Distorce a tela atual. Deve ser chamado com a projeção da GUI ativa e sem transformações extras.
     *
     * @param guiW      largura da tela em unidades da GUI
     * @param guiH      altura da tela em unidades da GUI
     * @param displayW  largura real em pixels
     * @param displayH  altura real em pixels
     */
    public static void render(int guiW, int guiH, int displayW, int displayH,
                              float cx, float cy, float radius, float width, float strength, float glow) {
        if (!available()) {
            return;
        }
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, texture);
        if (texW != displayW || texH != displayH) {
            texW = displayW;
            texH = displayH;
            GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL11.GL_RGB8, texW, texH, 0, GL11.GL_RGB, GL11.GL_UNSIGNED_BYTE, (ByteBuffer) null);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL12.GL_CLAMP_TO_EDGE);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE);
        }
        GL11.glCopyTexSubImage2D(GL11.GL_TEXTURE_2D, 0, 0, 0, 0, 0, texW, texH);

        GL20.glUseProgram(program);
        GL20.glUniform1i(uScene, 0);
        GL20.glUniform2f(uRes, guiW, guiH);
        GL20.glUniform2f(uCenter, cx, cy);
        GL20.glUniform1f(uRadius, radius);
        GL20.glUniform1f(uWidth, width);
        GL20.glUniform1f(uStrength, strength);
        GL20.glUniform1f(uGlow, glow);

        GL11.glEnable(GL11.GL_TEXTURE_2D);
        GL11.glDisable(GL11.GL_BLEND);
        GL11.glDisable(GL11.GL_ALPHA_TEST);
        GL11.glColor4f(1f, 1f, 1f, 1f);
        Tessellator t = Tessellator.instance;
        t.startDrawingQuads();
        t.addVertexWithUV(0, guiH, 0, 0, 0);
        t.addVertexWithUV(guiW, guiH, 0, 1, 0);
        t.addVertexWithUV(guiW, 0, 0, 1, 1);
        t.addVertexWithUV(0, 0, 0, 0, 1);
        t.draw();
        GL20.glUseProgram(0);
        GL11.glEnable(GL11.GL_BLEND);
        GL11.glEnable(GL11.GL_ALPHA_TEST);
    }
}
