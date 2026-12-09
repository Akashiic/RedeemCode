package com.akashic.redeemcode.client.screen;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Random;

import com.akashic.redeemcode.client.ClientNetwork;
import com.akashic.redeemcode.client.audio.UiSounds;
import com.akashic.redeemcode.client.fx.Ease;
import com.akashic.redeemcode.client.fx.FxSettings;
import com.akashic.redeemcode.client.fx.FxTextures;
import com.akashic.redeemcode.client.fx.Particles;
import com.akashic.redeemcode.client.fx.Shockwave;
import com.akashic.redeemcode.client.ui.TtfFont;
import com.akashic.redeemcode.client.ui.UiAssets;
import com.akashic.redeemcode.client.ui.UiDraw;
import com.akashic.redeemcode.common.CodeFormat;
import com.akashic.redeemcode.common.RedeemStatus;

import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.ResourceLocation;
import org.lwjgl.input.Keyboard;
import org.lwjgl.opengl.GL11;

/**
 * Tela "Resgatar código".
 * <p>
 * Tudo é desenhado num canvas de referência de 1270×650 (o tamanho da arte) e escalado para caber na tela.
 * As posições vêm do {@code layout.json} entregue com os assets. O servidor decide o resultado; a tela só
 * mostra carregando, sucesso ou erro.
 * <p>
 * Efeitos (roteiro completo em {@code plano-vfx-sfx.md}): entrada em cascata, lanterna viva com brasas,
 * poeira dourada, reflexos, hover com brilho, digitação animada, antecipação enquanto o servidor responde,
 * clímax de sucesso (onda de choque, faíscas, chuva dourada) e erro com cacos. Cada efeito tem som
 * sincronizado no mesmo quadro.
 */
public final class GuiRedeemCode extends GuiScreen {

    // ---- canvas de referência (layout.json) ----
    private static final float CANVAS_W = 1270f;
    private static final float CANVAS_H = 650f;
    /** Margem acima do painel para o chapéu da personagem. */
    private static final float TOP_MARGIN = 74f;
    private static final float FIT = 0.92f;
    private static final float MIN_PANEL_PX = 760f;
    private static final float CENTER_X = 635f;
    private static final float CENTER_Y = 325f;

    private static final Rect CLOSE_HIT = new Rect(1170, 15, 72, 68);
    private static final Rect FIELD_HIT = new Rect(552, 264, 653, 96);
    private static final Rect REDEEM_HIT = new Rect(555, 389, 648, 108);

    // ---- pontos da arte usados pelos efeitos (canvas) ----
    private static final float LANTERN_X = 383f;
    private static final float LANTERN_Y = 537f;
    private static final float CREST_X = 694.5f;
    private static final float CREST_Y = 26f;
    private static final float BUTTON_X = 879f;
    private static final float BUTTON_Y = 447f;
    private static final float STAR_LEFT_X = 659.5f;
    private static final float STAR_RIGHT_X = 1101f;
    private static final float STAR_Y = 442f;
    private static final float FRAME_X0 = 10f, FRAME_Y0 = 6f, FRAME_X1 = 1260f, FRAME_Y1 = 640f;

    private static final int COLOR_LABEL = 0xF9E3BE;
    private static final int COLOR_INPUT = 0xF2EEE7;
    private static final int COLOR_PLACEHOLDER = 0xA5A4AA;
    private static final int COLOR_BUTTON = 0xF9E3BE;
    private static final int COLOR_ESC = 0xB7ABA3;
    private static final int COLOR_ERROR = 0xEEA18F;
    private static final int COLOR_SUCCESS = 0xA9D39B;
    private static final int GOLD = 0xFFD27A;
    private static final int GOLD_LIGHT = 0xFFEBC0;
    private static final int GOLD_DEEP = 0xFF9A2E;

    private static final long CLOSE_MS = 250;
    private static final long TIMEOUT_MS = 8000;
    private static final long MESSAGE_MS = 3500;
    private static final long MIN_ANTICIPATION_MS = 350;
    private static final int SPINNER_FRAMES = 16;
    private static final long SPINNER_FRAME_MS = 60;
    private static final long NEVER = Long.MIN_VALUE / 4;

    private enum State { IDLE, LOADING, SUCCESS, ERROR }

    private final TtfFont fontLabel = TtfFont.get(UiAssets.FONT_SANS, 33);
    private final TtfFont fontInput = TtfFont.get(UiAssets.FONT_SANS, 34);
    private final TtfFont fontButton = TtfFont.get(UiAssets.FONT_SERIF_BOLD, 59);
    private final TtfFont fontEsc = TtfFont.get(UiAssets.FONT_SERIF, 29);
    private final TtfFont fontMessage = TtfFont.get(UiAssets.FONT_SANS, 27);

    private final Random random = new Random();
    private final Particles ambient = new Particles(90);
    private final Particles burst = new Particles(480);
    private final List<Cue> cues = new ArrayList<Cue>();

    private long openedAt = System.currentTimeMillis();
    private long lastNanos;
    private float dt;

    private String code = "";
    private final long[] charAt = new long[CodeFormat.MAX_LENGTH];
    private char ghostChar;
    private float ghostX;
    private long ghostAt = NEVER;

    private State state = State.IDLE;
    private RedeemStatus lastStatus;
    private long stateAt = NEVER;
    private long requestAt = NEVER;
    private long submitAt = NEVER;
    private long releaseAt = NEVER;
    private long limitAt = NEVER;
    private long closingAt = 0;
    private String message = "";
    private RedeemStatus pendingStatus;
    private String pendingMessage;

    private boolean fieldFocused = true;
    private boolean pressingRedeem;
    private boolean pressingClose;
    private float hoverRedeem;
    private float hoverClose;
    private float focusAmt = 1f;
    private boolean wasHoverRedeem;
    private boolean wasHoverClose;

    private float lanternCharge;
    private float emberAcc;
    private float dustAcc;
    private float chargeAcc;
    private float rainAcc;
    private long titleShineAt = NEVER;
    private long nextTitleShine;
    private boolean crestSparksDone;
    private boolean successCrestDone;
    private UiSounds.Loop ambienceLoop;
    private UiSounds.Loop chargeLoop;

    // ---- prévia de desenvolvimento ----
    private boolean frozen;
    private boolean demo;
    private int demoStep;
    private int forcedHover; // 0 nada, 1 resgatar, 2 fechar

    // transformação canvas → tela, recalculada a cada frame
    private float scale;
    private float originX;
    private float originY;

    @Override
    public void initGui() {
        Keyboard.enableRepeatEvents(true);
        if (nextTitleShine == 0) {
            openedAt = System.currentTimeMillis();
            nextTitleShine = openedAt + 1500;
            cue(0, "ui.open", 0.6f, 0.02f);
            cue(180, "ui.lantern_ignite", 0.45f, 0.03f);
            cue(260, "ui.star_chime", 0.35f, 0.02f);
            prewarmDust();
        }
    }

    @Override
    public void onGuiClosed() {
        Keyboard.enableRepeatEvents(false);
        if (ambienceLoop != null) {
            ambienceLoop.fadeOut(0.4f);
            ambienceLoop = null;
        }
        stopCharge(0.15f);
    }

    @Override
    public boolean doesGuiPauseGame() {
        return false;
    }

    @Override
    public void updateScreen() {
        long now = System.currentTimeMillis();
        if (frozen) {
            return;
        }
        if (state == State.LOADING && pendingStatus == null && now - requestAt > TIMEOUT_MS) {
            stopCharge(0.1f);
            showResult(null, State.ERROR, "O servidor não respondeu. Tente de novo.");
        }
        if ((state == State.SUCCESS || state == State.ERROR) && now - stateAt > MESSAGE_MS) {
            state = State.IDLE;
        }
        if (ambienceLoop == null && FxSettings.ambience && closingAt == 0 && now - openedAt > 600) {
            ambienceLoop = UiSounds.loop("ui.ambience_loop", 0.22f, 1.5f);
            if (ambienceLoop == null) {
                FxSettings.ambience = false;
            }
        }
        if (chargeLoop != null) {
            chargeLoop.setPitch(1f + 0.18f * Math.min(1f, (now - requestAt) / 2500f));
        }
    }

    // ================================================================== desenho

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        long now = System.currentTimeMillis();
        long nano = System.nanoTime();
        dt = lastNanos == 0 ? 1f / 60f : Math.min(0.05f, (nano - lastNanos) / 1e9f);
        lastNanos = nano;

        if (demo) {
            driveDemo(now);
        }
        runCues(now);
        applyPendingResult(now);

        float closeT = closingAt > 0 ? Ease.clamp((now - closingAt) / (float) CLOSE_MS) : 0f;
        if (closingAt > 0 && closeT >= 1f) {
            mc.displayGuiScreen(null);
            return;
        }
        float master = 1f - Ease.outQuad(closeT);
        float el = now - openedAt;

        layout();
        float dim = Ease.outCubic(el / 250f) * master;
        UiDraw.rect(0, 0, width, height, ((int) (0x99 * dim) << 24));

        float mx = toCanvasX(mouseX);
        float my = toCanvasY(mouseY);
        updateHover(mx, my, now);
        updateParticles(now, el);

        float pop = closingAt > 0
                ? Ease.lerp(1f, 0.96f, Ease.outCubic(closeT))
                : 0.92f + 0.08f * Ease.outBack(Ease.window(el, 60, 320));

        // ---- camada 1: a arte da interface ----
        pushCanvas(pop);
        drawBase(now, el, master);
        GL11.glPopMatrix();

        // ---- camada 2: onda de choque (shader, em espaço de tela) ----
        drawShockwave(now, pop);

        // ---- camada 3: luz e partículas por cima ----
        if (FxSettings.enabled()) {
            pushCanvas(pop);
            drawLights(now, el, master);
            ambient.render(master);
            burst.render(master);
            GL11.glPopMatrix();
        }
        GL11.glColor4f(1f, 1f, 1f, 1f);
    }

    private void pushCanvas(float pop) {
        GL11.glPushMatrix();
        GL11.glTranslatef(originX, originY, 0);
        GL11.glScalef(scale, scale, 1);
        GL11.glTranslatef(CENTER_X, CENTER_Y, 0);
        GL11.glScalef(pop, pop, 1);
        GL11.glTranslatef(-CENTER_X, -CENTER_Y, 0);
    }

    /** Progresso da entrada em cascata de um elemento. */
    private float enter(float el, float delay) {
        return Ease.outCubic(Ease.window(el, delay, 260));
    }

    private void drawBase(long now, float el, float master) {
        float panel = Ease.window(el, 60, 220) * master;
        UiDraw.texture(UiAssets.PANEL, 0, 0, 1270, 650, panel);
        UiDraw.texture(UiAssets.CREST, 532, -6, 318, 77, panel);
        UiDraw.texture(UiAssets.TAB, 532, 614, 211, 32, panel);

        // A aviadora entra deslizando da esquerda.
        float ch = Ease.outExpo(Ease.window(el, 180, 350));
        UiDraw.texture(UiAssets.CHARACTER, 9 - 40f * (1f - ch), -69, 549, 697, ch * master);

        drawCloseButton(now, enter(el, 300) * master);

        float t = enter(el, 300);
        UiDraw.texture(UiAssets.TITLE, 556, 82 + 12f * (1f - t), 631, 92, t * master);
        t = enter(el, 340);
        UiDraw.texture(UiAssets.DIVIDER_TITLE, 569, 168 + 12f * (1f - t), 600, 41, t * master);
        t = enter(el, 380);
        fontLabel.drawCenteredY("Código", 556, 239 + 12f * (1f - t), COLOR_LABEL, t * master);

        t = enter(el, 420);
        GL11.glPushMatrix();
        GL11.glTranslatef(0, 12f * (1f - t), 0);
        drawField(now, t * master);
        GL11.glPopMatrix();

        t = enter(el, 460);
        GL11.glPushMatrix();
        GL11.glTranslatef(0, 12f * (1f - t), 0);
        drawRedeemButton(now, t * master);
        GL11.glPopMatrix();

        t = enter(el, 500);
        drawFooter(now, t * master);
    }

    // ------------------------------------------------------------------ botão fechar

    private void drawCloseButton(long now, float a) {
        ResourceLocation tex = pressingClose && hoverClose > 0.5f ? UiAssets.CLOSE_PRESSED : UiAssets.CLOSE_NORMAL;
        float s = 1f + 0.06f * Ease.outBack(hoverClose) - (pressingClose ? 0.04f : 0f);
        GL11.glPushMatrix();
        GL11.glTranslatef(1205.5f, 50f, 0);
        GL11.glScalef(s, s, 1);
        GL11.glTranslatef(-1205.5f, -50f, 0);
        UiDraw.texture(tex, 1166, 13, 79, 74, a);
        if (hoverClose > 0.01f && tex != UiAssets.CLOSE_PRESSED) {
            UiDraw.texture(UiAssets.CLOSE_HOVER, 1166, 13, 79, 74, a * hoverClose);
        }
        GL11.glPopMatrix();
    }

    // ------------------------------------------------------------------ campo de texto

    private void drawField(long now, float a) {
        float shake = 0;
        if (!FxSettings.reduceMotion) {
            if (state == State.ERROR && now >= stateAt && now - stateAt < 300) {
                float t = (now - stateAt) / 300f;
                shake = (float) Math.sin(t * Math.PI * 6) * 10f * (1f - t);
            }
            if (now - limitAt < 140) {
                float t = (now - limitAt) / 140f;
                shake += (float) Math.sin(t * Math.PI * 8) * 2.5f * (1f - t);
            }
        }
        UiDraw.texture(UiAssets.FIELD_NORMAL, 544 + shake, 259, 668, 111, a);
        if (focusAmt > 0.01f) {
            UiDraw.texture(UiAssets.FIELD_FOCUS, 544 + shake, 259, 668, 111, a * focusAmt);
        }
        if (state == State.ERROR || state == State.SUCCESS) {
            float in = Ease.outCubic(Ease.window(now - stateAt, 0, 150));
            UiDraw.texture(state == State.ERROR ? UiAssets.FIELD_ERROR : UiAssets.FIELD_SUCCESS, 544 + shake, 259, 668, 111, a * in);
        }

        // Área de texto: do x=587 até antes do ícone de status.
        float textX = 587 + shake;
        float maxW = 1212 - 587 - 90;
        if (code.isEmpty()) {
            float ph = fieldFocused ? 0.6f : 1f;
            fontInput.drawCenteredY("Digite seu código", textX, 310, COLOR_PLACEHOLDER, a * ph);
        }
        int first = 0;
        while (first < code.length() - 1 && fontInput.width(code.substring(first)) > maxW) {
            first++;
        }
        String visible = code.substring(first);
        float lineTop = 310 - fontInput.getLineHeight() / 2f;
        for (int i = 0; i < visible.length(); i++) {
            int index = first + i;
            String ch = String.valueOf(visible.charAt(i));
            float x = textX + fontInput.width(visible.substring(0, i));
            float w = fontInput.width(ch);
            float p = (now - charAt[index]) / 120f;
            if (p < 0f) {
                continue; // colar: letra ainda não "chegou"
            }
            float pop = 1f + 0.3f * (1f - Ease.outCubic(p));
            float glint = 0f;
            if (submitAt != NEVER) {
                float g = Ease.window(now - submitAt, 100 + index * 25, 220);
                glint = g > 0f && g < 1f ? (float) Math.sin(Math.PI * g) : 0f;
            }
            GL11.glPushMatrix();
            GL11.glTranslatef(x + w / 2f, 310, 0);
            GL11.glScalef(pop, pop, 1);
            GL11.glTranslatef(-(x + w / 2f), -310, 0);
            fontInput.draw(ch, x, lineTop, COLOR_INPUT, a * Math.min(1f, p * 3f));
            float flash = Math.max(0f, 1f - p) * 0.85f + glint * 0.8f;
            if (flash > 0.01f && FxSettings.enabled()) {
                UiDraw.setAdditive(true);
                fontInput.draw(ch, x, lineTop, GOLD, a * Math.min(1f, flash));
                UiDraw.setAdditive(false);
            }
            GL11.glPopMatrix();
        }
        // Letra apagada encolhendo.
        float gp = (now - ghostAt) / 120f;
        if (gp >= 0f && gp < 1f) {
            String ch = String.valueOf(ghostChar);
            float w = fontInput.width(ch);
            float s = 1f - 0.6f * gp;
            GL11.glPushMatrix();
            GL11.glTranslatef(ghostX + w / 2f, 310, 0);
            GL11.glScalef(s, s, 1);
            GL11.glTranslatef(-(ghostX + w / 2f), -310, 0);
            fontInput.draw(ch, ghostX, lineTop, COLOR_INPUT, a * (1f - gp));
            GL11.glPopMatrix();
        }
        if (fieldFocused && state != State.LOADING) {
            float v = 0.5f + 0.5f * (float) Math.cos(now * Math.PI * 2 / 1060.0);
            float caretA = Ease.smoothstep(0.25f, 0.75f, v);
            float caretX = visible.isEmpty() ? textX - 8 : textX + fontInput.width(visible) + 2;
            UiDraw.rect(caretX, 310 - 19, 3, 38, ((int) (0xFF * a * caretA) << 24) | COLOR_INPUT);
        }
        if (state == State.ERROR) {
            float in = Ease.window(now - stateAt, 40, 220);
            float s = 1.4f - 0.4f * Ease.outBack(in);
            float cx = 1212 - 67 + shake;
            GL11.glPushMatrix();
            GL11.glTranslatef(cx, 310, 0);
            GL11.glScalef(s, s, 1);
            GL11.glTranslatef(-cx, -310, 0);
            UiDraw.texture(UiAssets.ICON_ERROR, cx - 25, 310 - 25, 50, 50, a * Math.min(1f, in * 3f));
            GL11.glPopMatrix();
        } else if (state == State.SUCCESS) {
            // O check "se desenha" da esquerda para a direita.
            float reveal = Ease.outCubic(Ease.window(now - stateAt, 40, 200));
            if (reveal > 0f) {
                UiDraw.texture(UiAssets.ICON_SUCCESS, 1212 - 92, 310 - 25, 50 * reveal, 50, 0f, 0f, reveal, 1f, a);
            }
        }
    }

    // ------------------------------------------------------------------ botão resgatar

    private void drawRedeemButton(long now, float a) {
        boolean loading = state == State.LOADING;
        boolean pressed = pressingRedeem && hoverRedeem > 0.5f;
        float s = pressed ? 0.97f : Ease.spring((now - releaseAt) / 1000f, 0.03f);
        float lift = -2f * hoverRedeem;
        GL11.glPushMatrix();
        GL11.glTranslatef(BUTTON_X, BUTTON_Y + lift + (pressed ? 2f : 0f), 0);
        GL11.glScalef(s, s, 1);
        GL11.glTranslatef(-BUTTON_X, -BUTTON_Y, 0);
        if (loading) {
            UiDraw.texture(UiAssets.REDEEM_DISABLED, 545, 383, 668, 128, a);
        } else if (pressed) {
            UiDraw.texture(UiAssets.REDEEM_PRESSED, 545, 383, 668, 128, a);
        } else {
            UiDraw.texture(UiAssets.REDEEM_NORMAL, 545, 383, 668, 128, a);
            if (hoverRedeem > 0.01f) {
                UiDraw.texture(UiAssets.REDEEM_HOVER, 545, 383, 668, 128, a * hoverRedeem);
                if (FxSettings.glows()) {
                    UiDraw.setAdditive(true);
                    float breathe = 0.85f + 0.15f * (float) Math.sin(now / 260.0);
                    UiDraw.texture(UiAssets.REDEEM_HOVER, 545, 383, 668, 128, a * hoverRedeem * 0.16f * breathe);
                    UiDraw.setAdditive(false);
                }
            }
        }
        // Onda de luz que atravessa o botão quando ele é solto.
        if (FxSettings.enabled() && releaseAt != NEVER) {
            float w = Ease.window(now - releaseAt, 0, 420);
            if (w > 0f && w < 1f) {
                sweep(UiAssets.REDEEM_NORMAL, 545, 383, 668, 128, -0.15f + 1.3f * Ease.outCubic(w), 0.05f, 0.06f,
                        0.55f * (1f - w * 0.6f) * a, GOLD_LIGHT);
            }
        }
        if (loading) {
            int frame = (int) ((now / SPINNER_FRAME_MS) % SPINNER_FRAMES);
            float u0 = frame / (float) SPINNER_FRAMES;
            float u1 = (frame + 1) / (float) SPINNER_FRAMES;
            // Só o spinner, centralizado: o texto disputaria espaço com os ornamentos do botão.
            UiDraw.texture(UiAssets.SPINNER, 879 - 32, 438 - 32, 64, 64, u0, 0f, u1, 1f, a);
        } else {
            fontButton.drawCentered("Resgatar", 879, 438, COLOR_BUTTON, a);
        }
        GL11.glPopMatrix();
    }

    // ------------------------------------------------------------------ rodapé

    private void drawFooter(long now, float a) {
        boolean showMessage = (state == State.SUCCESS || state == State.ERROR) && !message.isEmpty();
        if (showMessage) {
            int color = state == State.SUCCESS ? COLOR_SUCCESS : COLOR_ERROR;
            long left = MESSAGE_MS - (now - stateAt);
            float fade = frozen ? 1f : Math.min(1f, left / 500f);
            String text = message;
            while (fontMessage.width(text) > 640 && text.length() > 4) {
                text = text.substring(0, text.length() - 4) + "...";
            }
            if (state == State.SUCCESS) {
                // Entra letra por letra, sempre centralizada pela largura final.
                int shown = (int) Math.max(0, (now - stateAt - 200) / 20);
                float x = 879 - fontMessage.width(text) / 2f;
                fontMessage.draw(text.substring(0, Math.min(shown, text.length())), x,
                        543 - fontMessage.getLineHeight() / 2f, color, a * fade);
            } else {
                float in = Ease.outCubic(Ease.window(now - stateAt, 100, 200));
                fontMessage.drawCentered(text, 879, 543, color, a * fade * in);
            }
        } else {
            UiDraw.texture(UiAssets.DIVIDER_SMALL, 644, 548, 470, 6, a);
            fontEsc.drawCentered("Esc para fechar", 879, 543, COLOR_ESC, a);
        }
    }

    // ================================================================== luz e efeitos

    private void drawLights(long now, float el, float master) {
        boolean glows = FxSettings.glows();

        // ---- lanterna: halo que respira e reage ao que acontece ----
        float ignite = Ease.outBack(Ease.window(el, 180, 320));
        float flicker = 0.07f * (float) Math.sin(now * 0.011) + 0.05f * (float) Math.sin(now * 0.023 + 1.0)
                + 0.04f * (float) Math.sin(now * 0.047 + 2.0);
        float peak = state == State.SUCCESS ? 0.6f * peakCurve(now - stateAt - 80, 600) : 0f;
        float dip = 0f;
        if (state == State.ERROR) {
            float w = Ease.window(now - stateAt, 80, 420);
            dip = w > 0f && w < 1f ? -0.3f * (float) Math.sin(Math.PI * w) : 0f;
        }
        lanternCharge = Ease.approach(lanternCharge, state == State.LOADING ? 0.2f : 0f, 6f, dt);
        float lantern = Math.max(0f, ignite * (1f + flicker + peak + dip + lanternCharge)) * master;
        if (glows) {
            Particles.sprite(FxTextures.GLOW, LANTERN_X, LANTERN_Y, 560 * (0.9f + 0.1f * lantern), 560 * (0.9f + 0.1f * lantern), 0, 0xFF8A30, 0.10f * lantern);
            Particles.sprite(FxTextures.GLOW, LANTERN_X, LANTERN_Y, 240, 240, 0, 0xFFA040, 0.32f * lantern);
        }
        Particles.sprite(FxTextures.GLOW, LANTERN_X, LANTERN_Y - 4, 86, 96, 0, 0xFFE2A8, 0.40f * lantern);

        // ---- estrela do brasão: respira a cada 4 s, flare na abertura, gira no sucesso ----
        float breath = 0.5f + 0.5f * (float) Math.sin(now * Math.PI * 2 / 4000.0);
        float crestA = Ease.window(el, 220, 200) * master;
        float spin = state == State.SUCCESS ? (float) (Math.PI * 2) * Ease.outCubic(Ease.window(now - stateAt, 600, 700)) : 0f;
        Particles.sprite(FxTextures.STAR, CREST_X, CREST_Y, 64 + 18 * breath, 64 + 18 * breath, spin, 0xFFE7B8, (0.22f + 0.28f * breath) * crestA);
        float flare = peakCurve(el - 260, 520);
        if (state == State.SUCCESS) {
            flare = Math.max(flare, peakCurve(now - stateAt - 600, 700));
        }
        if (flare > 0f) {
            Particles.sprite(FxTextures.STAR, CREST_X, CREST_Y, 200, 200, spin * 0.5f, 0xFFF1D0, 0.95f * flare * master);
            if (glows) {
                Particles.sprite(FxTextures.GLOW, CREST_X, CREST_Y, 220, 220, 0, 0xFFC060, 0.35f * flare * master);
            }
        }

        // ---- reflexo no título (faixa de luz diagonal) ----
        if (now >= nextTitleShine && closingAt == 0) {
            titleShineAt = now;
            nextTitleShine = now + 7000 + random.nextInt(2000);
        }
        float ts = Ease.window(now - titleShineAt, 0, 700);
        if (ts > 0f && ts < 1f) {
            sweep(UiAssets.TITLE, 556, 82, 631, 92, -0.2f + 1.4f * Ease.inOutSine(ts), 0.035f, 0.05f, 0.85f * master, 0xFFF4DC);
        }

        // ---- brilho percorrendo a moldura (abertura) e moldura acesa (sucesso) ----
        if (glows) {
            float lap = Ease.window(el, 120, 420);
            if (lap > 0f && lap < 1f) {
                float head = Ease.outCubic(lap);
                float fade = 1f - Ease.smoothstep(0.75f, 1f, lap);
                for (int k = 0; k < 16; k++) {
                    float s = head - k * 0.012f;
                    if (s < 0f) {
                        break;
                    }
                    float[] p = perimeter(s);
                    Particles.sprite(FxTextures.GLOW, p[0], p[1], 46 - k * 1.8f, 46 - k * 1.8f, 0, 0xFFD088, 0.55f * fade * (1f - k / 16f) * master);
                }
            }
            if (state == State.SUCCESS) {
                float f = peakCurve(now - stateAt - 150, 380);
                if (f > 0f) {
                    for (int k = 0; k < 72; k++) {
                        float[] p = perimeter(k / 72f);
                        Particles.sprite(FxTextures.GLOW, p[0], p[1], 52, 52, 0, 0xFFC870, 0.32f * f * master);
                    }
                }
            }
        }

        // ---- estrelinhas laterais do botão ----
        boolean loading = state == State.LOADING;
        float sideA = (0.10f + 0.55f * hoverRedeem + (loading ? 0.25f + 0.2f * (float) Math.sin(now / 120.0) : 0f)) * enter(el, 460) * master;
        float sideRot = (float) Math.toRadians(15) * Ease.outBack(hoverRedeem) + (loading ? now / 400f : 0f);
        float sideSize = 30 + 16 * hoverRedeem;
        Particles.sprite(FxTextures.STAR, STAR_LEFT_X, STAR_Y - 2 * hoverRedeem, sideSize, sideSize, sideRot, 0xFFE2A8, sideA);
        Particles.sprite(FxTextures.STAR, STAR_RIGHT_X, STAR_Y - 2 * hoverRedeem, sideSize, sideSize, -sideRot, 0xFFE2A8, sideA);

        // ---- sucesso: flash contido no botão e anel de luz ----
        if (state == State.SUCCESS) {
            float since = now - stateAt;
            if (!FxSettings.reduceMotion && since < 200) {
                float f = 1f - since / 200f;
                Particles.sprite(FxTextures.GLOW, BUTTON_X, BUTTON_Y, 900, 330, 0, 0xFFF0D0, 0.35f * f * f * master);
            }
            if (!FxSettings.reduceMotion) {
                float w = Ease.window(since, 0, 520);
                if (w > 0f && w < 1f) {
                    float r = 60 + 760 * Ease.outCubic(w);
                    float ringA = (Shockwave.available() && FxSettings.shaders() ? 0.18f : 0.45f) * (1f - w);
                    Particles.sprite(FxTextures.RING, BUTTON_X, BUTTON_Y, r * 2, r * 2 * 0.62f, 0, 0xFFD890, ringA * master);
                }
            }
        }
    }

    /** Pico rápido e queda suave, usado em flares e acendimentos. 0 fora da janela. */
    private static float peakCurve(float elapsedMs, float durationMs) {
        if (elapsedMs < 0f || elapsedMs > durationMs) {
            return 0f;
        }
        float t = elapsedMs / durationMs;
        float rise = Math.min(1f, t * 8f);
        return rise * (1f - t) * (1f - t);
    }

    /** Ponto no contorno da moldura, s de 0 a 1 começando no canto superior esquerdo (horário). */
    private static float[] perimeter(float s) {
        float w = FRAME_X1 - FRAME_X0;
        float h = FRAME_Y1 - FRAME_Y0;
        float d = (s - (float) Math.floor(s)) * 2f * (w + h);
        if (d < w) {
            return new float[] {FRAME_X0 + d, FRAME_Y0};
        }
        d -= w;
        if (d < h) {
            return new float[] {FRAME_X1, FRAME_Y0 + d};
        }
        d -= h;
        if (d < w) {
            return new float[] {FRAME_X1 - d, FRAME_Y1};
        }
        d -= w;
        return new float[] {FRAME_X0, FRAME_Y1 - d};
    }

    /**
     * Faixa de luz diagonal atravessando uma textura: redesenha fatias da própria textura em modo aditivo,
     * então o brilho só aparece onde a arte existe (usa o alfa dela como máscara).
     */
    private static void sweep(ResourceLocation tex, float x, float y, float w, float h,
                              float center, float halfWidth, float skew, float intensity, int rgb) {
        if (intensity <= 0.003f || !FxSettings.enabled()) {
            return;
        }
        UiAssets.bind(tex);
        GL11.glEnable(GL11.GL_TEXTURE_2D);
        GL11.glEnable(GL11.GL_BLEND);
        GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE);
        GL11.glDisable(GL11.GL_ALPHA_TEST);
        float r = ((rgb >> 16) & 0xFF) / 255f;
        float g = ((rgb >> 8) & 0xFF) / 255f;
        float b = (rgb & 0xFF) / 255f;
        int slices = 14;
        float step = halfWidth * 2f / slices;
        Tessellator t = Tessellator.instance;
        t.startDrawingQuads();
        for (int k = 0; k < slices; k++) {
            float ua = center - halfWidth + k * step;
            float ub = ua + step;
            float mid = (k + 0.5f) / slices * 2f - 1f;
            float a = intensity * (float) Math.exp(-mid * mid * 3.0);
            t.setColorRGBA_F(r, g, b, Math.min(1f, a));
            // topo deslocado para a direita, base para a esquerda: faixa inclinada
            float uaTop = ua + skew, ubTop = ub + skew, uaBot = ua - skew, ubBot = ub - skew;
            t.addVertexWithUV(x + uaBot * w, y + h, 0, uaBot, 1);
            t.addVertexWithUV(x + ubBot * w, y + h, 0, ubBot, 1);
            t.addVertexWithUV(x + ubTop * w, y, 0, ubTop, 0);
            t.addVertexWithUV(x + uaTop * w, y, 0, uaTop, 0);
        }
        t.draw();
        GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
        GL11.glEnable(GL11.GL_ALPHA_TEST);
        GL11.glColor4f(1f, 1f, 1f, 1f);
    }

    private void drawShockwave(long now, float pop) {
        if (state != State.SUCCESS || !FxSettings.shaders()) {
            return;
        }
        float w = Ease.window(now - stateAt, 0, 520);
        if (w <= 0f || w >= 1f || !Shockwave.available()) {
            return;
        }
        float cx = originX + (CENTER_X + (BUTTON_X - CENTER_X) * pop) * scale;
        float cy = originY + (CENTER_Y + (BUTTON_Y - CENTER_Y) * pop) * scale;
        float radius = (60 + 760 * Ease.outCubic(w)) * scale;
        float band = (34 + 30 * w) * scale;
        float strength = 16f * scale * (1f - w);
        Shockwave.render(width, height, mc.displayWidth, mc.displayHeight, cx, cy, radius, band, strength, 0.10f * (1f - w));
    }

    // ================================================================== partículas

    private void updateParticles(long now, float el) {
        float amount = FxSettings.particles();
        if (amount <= 0f) {
            ambient.clear();
            burst.clear();
            return;
        }
        boolean alive = closingAt == 0;

        // Brasas subindo da lanterna.
        if (alive && el > 300) {
            emberAcc += dt * 1.7f * Math.max(0.5f, amount) * (state == State.LOADING ? 2f : 1f);
            while (emberAcc >= 1f) {
                emberAcc -= 1f;
                ambient.spawn(Particles.GLOW, LANTERN_X + rnd(-9, 9), LANTERN_Y - 12 + rnd(-4, 4), rnd(-14, 14), rnd(-70, -40), rnd(1.8f, 3.0f))
                        .size(rnd(6f, 9f), 1.6f).color(0xFFE38A, 0x7A1606).gravity(-12f).drag(0.35f)
                        .wobble(rnd(45, 75), rnd(1.8f, 3.4f)).twinkle(0.3f).fade(0.06f, 0.45f);
            }
        }
        // Poeira dourada flutuando pelo painel.
        if (alive) {
            dustAcc += dt * 14f * amount / 8f;
            while (dustAcc >= 1f) {
                dustAcc -= 1f;
                spawnDust(0f);
            }
        }
        // Energia sendo sugada em espiral para o botão enquanto o servidor responde.
        if (state == State.LOADING && alive) {
            chargeAcc += dt * 55f * amount;
            while (chargeAcc >= 1f) {
                chargeAcc -= 1f;
                double ang = random.nextDouble() * Math.PI * 2;
                float r = rnd(150, 230);
                float px = BUTTON_X + (float) Math.cos(ang) * r * 1.7f;
                float py = BUTTON_Y + (float) Math.sin(ang) * r * 0.55f;
                float tx = -(float) Math.sin(ang) * 1.7f, ty = (float) Math.cos(ang) * 0.55f;
                burst.spawn(Particles.GLOW, px, py, tx * 230f, ty * 230f, rnd(0.6f, 0.85f))
                        .size(rnd(5, 8), 1.5f).color(0xFFEFC0, GOLD_DEEP).pull(BUTTON_X, BUTTON_Y, 22f).drag(2.4f)
                        .fade(0.25f, 0.3f);
            }
        }
        // Chuva dourada depois do sucesso.
        if (state == State.SUCCESS) {
            float since = now - stateAt;
            if (since > 400 && since < 1800) {
                rainAcc += dt * 70f * amount;
                while (rainAcc >= 1f) {
                    rainAcc -= 1f;
                    int kind = random.nextFloat() < 0.35f ? Particles.STAR : Particles.GLOW;
                    burst.spawn(kind, rnd(560, 1200), rnd(70, 230), rnd(-20, 20), rnd(-30, 10), rnd(1.6f, 2.6f))
                            .size(kind == Particles.STAR ? rnd(14, 22) : rnd(6, 10), 3f).color(GOLD_LIGHT, 0xD07020)
                            .gravity(55f).drag(0.9f).spin(rnd(0, 6), rnd(-3, 3)).wobble(30, 2.2f).twinkle(0.35f).fade(0.1f, 0.4f);
                }
            }
            if (since >= 600 && !successCrestDone) {
                successCrestDone = true;
                sparks(CREST_X, CREST_Y, (int) (10 * Math.max(0.5f, amount)), 160f, 0.7f);
            }
        }
        if (!crestSparksDone && el >= 260) {
            crestSparksDone = true;
            sparks(CREST_X, CREST_Y, (int) (8 * Math.max(0.5f, amount)), 140f, 0.6f);
        }
        ambient.update(dt);
        burst.update(dt);
    }

    private void prewarmDust() {
        int n = (int) (14 * FxSettings.particles());
        for (int i = 0; i < n; i++) {
            spawnDust(rnd(0.1f, 2.5f));
        }
    }

    private void spawnDust(float delay) {
        ambient.spawn(Particles.GLOW, rnd(30, 1240), rnd(30, 620), rnd(-7, 7), rnd(-6, 3), rnd(6f, 10f))
                .size(rnd(2.5f, 5f), rnd(2f, 4f)).color(0xFFE6B4, 0xFFD38A).alpha(rnd(0.35f, 0.75f))
                .wobble(8f, 0.6f).twinkle(0.7f).fade(0.25f, 0.35f).delay(delay);
    }

    private void sparks(float x, float y, int n, float speed, float life) {
        for (int i = 0; i < n; i++) {
            double ang = random.nextDouble() * Math.PI * 2;
            float sp = rnd(0.4f, 1f) * speed;
            burst.spawn(Particles.STREAK, x, y, (float) Math.cos(ang) * sp, (float) Math.sin(ang) * sp, rnd(0.4f, 1f) * life)
                    .size(rnd(5, 8), 2f).color(GOLD_LIGHT, GOLD_DEEP).gravity(120f).drag(2f).stretch(0.04f).fade(0.02f, 0.5f);
        }
    }

    /** A explosão do sucesso: faíscas em leque com gravidade, estrelas girando e traços com rastro. */
    private void successBurst() {
        float amount = FxSettings.particles();
        int n = (int) (170 * amount);
        for (int i = 0; i < n; i++) {
            double ang = random.nextDouble() * Math.PI * 2;
            float sp = (float) Math.pow(random.nextFloat(), 0.6) * 620f + 120f;
            float vx = (float) Math.cos(ang) * sp * 1.3f;
            float vy = (float) Math.sin(ang) * sp * 0.75f - 90f;
            float px = BUTTON_X + rnd(-60, 60);
            float py = BUTTON_Y + rnd(-14, 14);
            float roll = random.nextFloat();
            int[] palette = {0xFFF4D6, 0xFFD27A, 0xFFB648, 0xFFE9A8};
            int c0 = palette[random.nextInt(palette.length)];
            if (roll < 0.68f) {
                burst.spawn(Particles.STREAK, px, py, vx, vy, rnd(0.7f, 1.5f))
                        .size(rnd(6, 10), 2f).color(c0, 0xC05010).gravity(420f).drag(1.7f).stretch(0.045f).fade(0.02f, 0.45f);
            } else if (roll < 0.88f) {
                burst.spawn(Particles.STAR, px, py, vx * 0.8f, vy * 0.8f, rnd(0.9f, 1.7f))
                        .size(rnd(20, 32), 5f).color(c0, 0xE08030).gravity(300f).drag(1.9f).spin(rnd(0, 6), rnd(-6, 6))
                        .twinkle(0.3f).fade(0.02f, 0.5f);
            } else {
                burst.spawn(Particles.GLOW, px, py, vx * 0.6f, vy * 0.6f, rnd(0.5f, 1f))
                        .size(rnd(20, 34), 5f).color(0xFFF0D0, 0xFF9030).gravity(200f).drag(2.2f).fade(0.02f, 0.6f);
            }
        }
    }

    /** Cacos de vidro vermelho soltando da borda do campo. */
    private void errorShards() {
        int n = (int) (22 * Math.max(0.4f, FxSettings.particles()));
        for (int i = 0; i < n; i++) {
            boolean top = random.nextBoolean();
            float px = rnd(560, 1200);
            float py = top ? 262 : 366;
            burst.spawn(Particles.SHARD, px, py, rnd(-130, 130), top ? rnd(-220, -60) : rnd(-60, 40), rnd(0.6f, 1.0f))
                    .size(rnd(14, 22), rnd(6, 9)).color(0xFF9A88, 0xA02020).gravity(620f).drag(0.8f).spin(rnd(0, 6), rnd(-12, 12))
                    .alpha(0.9f).fade(0.02f, 0.4f);
        }
    }

    private float rnd(float min, float max) {
        return min + random.nextFloat() * (max - min);
    }

    // ================================================================== entrada

    private void updateHover(float mx, float my, long now) {
        boolean overRedeem = forcedHover == 1 || (forcedHover == 0 && REDEEM_HIT.contains(mx, my));
        boolean overClose = forcedHover == 2 || (forcedHover == 0 && CLOSE_HIT.contains(mx, my));
        boolean canHover = closingAt == 0 && now - openedAt > 450;
        boolean hr = canHover && overRedeem && state != State.LOADING;
        boolean hc = canHover && overClose;
        if (hr && !wasHoverRedeem) {
            UiSounds.playVariation("ui.hover", 3, 0.3f, 0.04f);
        }
        if (hc && !wasHoverClose) {
            UiSounds.play("ui.hover1", 0.28f, 0.8f, 0.03f);
        }
        wasHoverRedeem = hr;
        wasHoverClose = hc;
        hoverRedeem = Ease.approach(hoverRedeem, hr ? 1f : 0f, 16f, dt);
        hoverClose = Ease.approach(hoverClose, hc ? 1f : 0f, 16f, dt);
        focusAmt = Ease.approach(focusAmt, fieldFocused ? 1f : 0f, 12f, dt);
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int button) {
        if (button != 0 || closingAt != 0) {
            return;
        }
        layout();
        float mx = toCanvasX(mouseX);
        float my = toCanvasY(mouseY);
        fieldFocused = FIELD_HIT.contains(mx, my) || REDEEM_HIT.contains(mx, my) || fieldFocused && !CLOSE_HIT.contains(mx, my);
        if (CLOSE_HIT.contains(mx, my)) {
            pressingClose = true;
            UiSounds.playVariation("ui.press", 2, 0.45f, 0.04f);
        } else if (REDEEM_HIT.contains(mx, my) && state != State.LOADING) {
            pressingRedeem = true;
            UiSounds.playVariation("ui.press", 2, 0.55f, 0.04f);
        }
    }

    @Override
    protected void mouseMovedOrUp(int mouseX, int mouseY, int button) {
        if (button != 0) {
            return;
        }
        layout();
        float mx = toCanvasX(mouseX);
        float my = toCanvasY(mouseY);
        if (pressingClose && CLOSE_HIT.contains(mx, my)) {
            close();
        } else if (pressingRedeem && REDEEM_HIT.contains(mx, my)) {
            releaseAt = System.currentTimeMillis();
            submit();
        }
        pressingClose = false;
        pressingRedeem = false;
    }

    @Override
    protected void keyTyped(char typedChar, int keyCode) {
        if (closingAt != 0) {
            return;
        }
        if (keyCode == Keyboard.KEY_ESCAPE) {
            close();
            return;
        }
        if (keyCode == Keyboard.KEY_RETURN || keyCode == Keyboard.KEY_NUMPADENTER) {
            releaseAt = System.currentTimeMillis();
            submit();
            return;
        }
        if (state == State.LOADING) {
            return;
        }
        fieldFocused = true;
        if (GuiScreen.isCtrlKeyDown() && keyCode == Keyboard.KEY_V) {
            String clip = GuiScreen.getClipboardString();
            if (clip != null) {
                append(clip, 15);
            }
            return;
        }
        if (keyCode == Keyboard.KEY_BACK) {
            if (code.isEmpty()) {
                return;
            }
            if (GuiScreen.isCtrlKeyDown()) {
                code = "";
            } else {
                ghostChar = code.charAt(code.length() - 1);
                ghostX = 587 + fontInput.width(code.substring(0, code.length() - 1));
                ghostAt = System.currentTimeMillis();
                code = code.substring(0, code.length() - 1);
            }
            UiSounds.playVariation("ui.type_delete", 2, 0.45f, 0.05f);
            clearFeedback();
            return;
        }
        if (CodeFormat.isAllowedChar(typedChar)) {
            append(String.valueOf(typedChar), 0);
        }
    }

    /** Acrescenta letras; ao colar, elas entram em cascata ({@code staggerMs} entre cada uma). */
    private void append(String text, int staggerMs) {
        long now = System.currentTimeMillis();
        StringBuilder sb = new StringBuilder(code);
        int added = 0;
        boolean hitLimit = false;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (!CodeFormat.isAllowedChar(c)) {
                continue;
            }
            if (sb.length() >= CodeFormat.MAX_LENGTH) {
                hitLimit = true;
                break;
            }
            charAt[sb.length()] = now + (long) added * staggerMs;
            sb.append(Character.toUpperCase(c));
            added++;
        }
        if (added > 0) {
            code = sb.toString();
            clearFeedback();
            if (staggerMs == 0) {
                UiSounds.playVariation("ui.type_key", 5, 0.45f, 0.05f);
            } else {
                for (int i = 0; i < Math.min(added, 6); i++) {
                    cueVariation(now - openedAt + (long) i * Math.max(staggerMs, 28), "ui.type_key", 5, 0.38f);
                }
            }
        }
        if (hitLimit || (added == 0 && text.length() > 0 && code.length() >= CodeFormat.MAX_LENGTH)) {
            limitAt = now;
            UiSounds.play("ui.type_limit", 0.5f, 1f, 0.03f);
        }
    }

    private void clearFeedback() {
        if (state == State.ERROR || state == State.SUCCESS) {
            state = State.IDLE;
        }
    }

    private void close() {
        if (closingAt != 0) {
            return;
        }
        closingAt = System.currentTimeMillis();
        UiSounds.play("ui.close", 0.55f, 1f, 0.02f);
        if (ambienceLoop != null) {
            ambienceLoop.fadeOut(0.4f);
            ambienceLoop = null;
        }
        stopCharge(0.1f);
    }

    private void submit() {
        if (state == State.LOADING || closingAt != 0) {
            return;
        }
        String normalized = CodeFormat.normalize(code);
        if (normalized.isEmpty()) {
            showResult(null, State.ERROR, "Digite um código.");
            return;
        }
        if (!demo && !ClientNetwork.isServerReady()) {
            showResult(null, State.ERROR, "Este servidor não tem o sistema de resgate.");
            return;
        }
        long now = System.currentTimeMillis();
        state = State.LOADING;
        stateAt = requestAt = submitAt = now;
        pendingStatus = null;
        UiSounds.play("ui.redeem_submit", 0.65f, 1f, 0.02f);
        chargeLoop = UiSounds.loop("ui.charge_loop", 0.32f, 0.35f);
        if (!demo) {
            ClientNetwork.sendRedeem(normalized);
        }
    }

    private void stopCharge(float seconds) {
        if (chargeLoop != null) {
            chargeLoop.fadeOut(seconds);
            chargeLoop = null;
        }
    }

    /** Chamado pelo proxy quando o servidor responde. */
    public void onResult(RedeemStatus status, String serverMessage) {
        pendingStatus = status;
        pendingMessage = EnumChatFormatting.getTextWithoutFormattingCodes(serverMessage);
    }

    /** Segura a resposta até completar a antecipação mínima, para o sucesso não parecer "seco". */
    private void applyPendingResult(long now) {
        if (pendingStatus == null || now - requestAt < MIN_ANTICIPATION_MS) {
            return;
        }
        RedeemStatus status = pendingStatus;
        pendingStatus = null;
        stopCharge(0.08f);
        if (status.isSuccess()) {
            code = "";
            showResult(status, State.SUCCESS, pendingMessage);
        } else {
            showResult(status, State.ERROR, pendingMessage);
        }
    }

    private void showResult(RedeemStatus status, State newState, String text) {
        long now = System.currentTimeMillis();
        state = newState;
        lastStatus = status;
        stateAt = now;
        message = text == null ? "" : text;
        if (newState == State.SUCCESS) {
            successCrestDone = false;
            rainAcc = 0f;
            titleShineAt = now + 250;
            nextTitleShine = Math.max(nextTitleShine, now + 6000);
            UiSounds.playVariation("ui.success_hit", 2, 0.9f, 0.02f);
            cue(now - openedAt + 150, "ui.success_shimmer", 0.55f, 0.02f);
            cue(now - openedAt + 600, "ui.star_chime", 0.35f, 0.03f);
            if (FxSettings.enabled()) {
                successBurst();
            }
        } else {
            UiSounds.playVariation("ui.error_hit", 2, 0.75f, 0.03f);
            if (status == RedeemStatus.RATE_LIMITED) {
                cue(now - openedAt + 90, "ui.locked", 0.6f, 0.02f);
            }
            if (FxSettings.enabled()) {
                errorShards();
            }
        }
    }

    // ================================================================== sons agendados

    private static final class Cue {
        final long at;
        final String event;
        final float volume;
        final float jitter;
        final int variations;

        Cue(long at, String event, float volume, float jitter, int variations) {
            this.at = at;
            this.event = event;
            this.volume = volume;
            this.jitter = jitter;
            this.variations = variations;
        }
    }

    /** Agenda um som para {@code atMs} milissegundos depois da abertura da tela. */
    private void cue(long atMs, String event, float volume, float jitter) {
        cues.add(new Cue(atMs, event, volume, jitter, 0));
    }

    private void cueVariation(long atMs, String base, int variations, float volume) {
        cues.add(new Cue(atMs, base, volume, 0.05f, variations));
    }

    private void runCues(long now) {
        long el = now - openedAt;
        for (Iterator<Cue> it = cues.iterator(); it.hasNext(); ) {
            Cue c = it.next();
            if (el >= c.at) {
                it.remove();
                if (closingAt != 0 && !"ui.close".equals(c.event)) {
                    continue;
                }
                if (c.variations > 0) {
                    UiSounds.playVariation(c.event, c.variations, c.volume, c.jitter);
                } else {
                    UiSounds.play(c.event, c.volume, 1f, c.jitter);
                }
            }
        }
    }

    // ================================================================== prévia (desenvolvimento)

    /**
     * Só para desenvolvimento: força um estado visual sem servidor (usado pela prévia com
     * {@code -Dakashicredeemcode.preview=idle|typing|loading|success|error|demo}).
     * O modo {@code demo} roda um roteiro completo (abrir, hover, digitar, resgatar, sucesso, erro, fechar)
     * para gravar vídeo.
     */
    public void applyPreview(String mode) {
        if ("demo".equals(mode)) {
            demo = true;
            fieldFocused = false;
            return;
        }
        frozen = true;
        long settled = System.currentTimeMillis() - 1500;
        if ("typing".equals(mode) || "loading".equals(mode)) {
            setCodeInstant("BEMVINDO2026");
        }
        if ("loading".equals(mode)) {
            state = State.LOADING;
            stateAt = requestAt = Long.MAX_VALUE / 2;
        } else if ("success".equals(mode)) {
            state = State.SUCCESS;
            stateAt = settled;
            message = "Código resgatado com sucesso!";
        } else if ("error".equals(mode)) {
            setCodeInstant("EXEMPLO99");
            state = State.ERROR;
            stateAt = settled;
            message = "Esse código expirou.";
        } else if ("idle".equals(mode)) {
            fieldFocused = false;
        }
    }

    private void setCodeInstant(String value) {
        code = value;
        for (int i = 0; i < value.length(); i++) {
            charAt[i] = 0;
        }
    }

    /** Roteiro do vídeo de demonstração (tempos em ms desde a abertura). */
    private void driveDemo(long now) {
        long el = now - openedAt;
        long[] at = {2600, 3400, 3700, 5300, 5650, 5800, 6550, 9600, 10100, 11200, 11650, 13600};
        while (demoStep < at.length && el >= at[demoStep]) {
            switch (demoStep) {
                case 0: forcedHover = 1; break;
                case 1: forcedHover = 0; break;
                case 2: fieldFocused = true; demoType("AKASHIC-2026", 115); break;
                case 3: forcedHover = 1; break;
                case 4: pressingRedeem = true; UiSounds.playVariation("ui.press", 2, 0.55f, 0.04f); break;
                case 5: pressingRedeem = false; releaseAt = now; submit(); break;
                case 6: onResult(RedeemStatus.SUCCESS, "Código resgatado com sucesso!"); forcedHover = 0; break;
                case 7: demoType("EXPIRADO", 105); break;
                case 8: break;
                case 9: releaseAt = now; submit(); break;
                case 10: onResult(RedeemStatus.EXPIRED, "Esse código expirou."); break;
                case 11: close(); break;
                default: break;
            }
            demoStep++;
        }
        // Digitação agendada.
        for (Iterator<long[]> it = demoKeys.iterator(); it.hasNext(); ) {
            long[] k = it.next();
            if (el >= k[0]) {
                it.remove();
                keyTyped((char) k[1], 0);
            }
        }
    }

    private final List<long[]> demoKeys = new ArrayList<long[]>();

    private void demoType(String text, int interval) {
        long base = System.currentTimeMillis() - openedAt;
        for (int i = 0; i < text.length(); i++) {
            demoKeys.add(new long[] {base + (long) i * interval + random.nextInt(25), text.charAt(i)});
        }
    }

    // ================================================================== escala

    private void layout() {
        float totalH = CANVAS_H + TOP_MARGIN;
        // Popup: ocupa uma fração da janela, mas nunca fica com menos de MIN_PANEL_PX pixels reais de
        // largura (em janelas pequenas ele cresce até o limite FIT para o texto continuar legível).
        float fit = FxSettings.screenSize;
        if (mc != null && mc.displayWidth > 0) {
            fit = Math.max(fit, MIN_PANEL_PX / (float) mc.displayWidth);
        }
        fit = Math.min(FIT, fit);
        scale = Math.min(width * fit / CANVAS_W, height * fit / totalH);
        originX = (width - CANVAS_W * scale) / 2f;
        originY = (height - totalH * scale) / 2f + TOP_MARGIN * scale;
        if (mc != null && width > 0) {
            TtfFont.setDensity(scale * mc.displayWidth / (float) width);
        }
    }

    private float toCanvasX(int screenX) {
        return (screenX - originX) / scale;
    }

    private float toCanvasY(int screenY) {
        return (screenY - originY) / scale;
    }

    private static final class Rect {
        final float x, y, w, h;

        Rect(float x, float y, float w, float h) {
            this.x = x;
            this.y = y;
            this.w = w;
            this.h = h;
        }

        boolean contains(float px, float py) {
            return px >= x && px < x + w && py >= y && py < y + h;
        }
    }
}
