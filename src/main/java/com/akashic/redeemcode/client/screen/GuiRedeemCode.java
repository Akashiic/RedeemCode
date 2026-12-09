package com.akashic.redeemcode.client.screen;

import com.akashic.redeemcode.client.ui.TtfFont;
import com.akashic.redeemcode.client.ui.UiAssets;
import com.akashic.redeemcode.client.ui.UiDraw;
import com.akashic.redeemcode.common.CodeFormat;
import com.akashic.redeemcode.common.RedeemStatus;
import com.akashic.redeemcode.common.network.PacketRedeemRequest;
import com.akashic.redeemcode.common.network.RedeemNetwork;

import net.minecraft.client.Minecraft;
import net.minecraft.client.audio.PositionedSoundRecord;
import net.minecraft.client.gui.GuiScreen;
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
 */
public final class GuiRedeemCode extends GuiScreen {

    // ---- canvas de referência (layout.json) ----
    private static final float CANVAS_W = 1270f;
    private static final float CANVAS_H = 650f;
    /** Margem acima do painel para o chapéu da personagem. */
    private static final float TOP_MARGIN = 74f;
    private static final float FIT = 0.92f;

    private static final Rect CLOSE_HIT = new Rect(1170, 15, 72, 68);
    private static final Rect FIELD_HIT = new Rect(552, 264, 653, 96);
    private static final Rect REDEEM_HIT = new Rect(555, 389, 648, 108);

    private static final int COLOR_LABEL = 0xF9E3BE;
    private static final int COLOR_INPUT = 0xF2EEE7;
    private static final int COLOR_PLACEHOLDER = 0xA5A4AA;
    private static final int COLOR_BUTTON = 0xF9E3BE;
    private static final int COLOR_ESC = 0xB7ABA3;
    private static final int COLOR_ERROR = 0xEEA18F;
    private static final int COLOR_SUCCESS = 0xA9D39B;

    private static final long OPEN_MS = 220;
    private static final long TIMEOUT_MS = 8000;
    private static final long MESSAGE_MS = 3500;
    private static final long SHAKE_MS = 300;
    private static final int SPINNER_FRAMES = 16;
    private static final long SPINNER_FRAME_MS = 60;

    private enum State { IDLE, LOADING, SUCCESS, ERROR }

    private final TtfFont fontLabel = TtfFont.get(UiAssets.FONT_SANS, 33);
    private final TtfFont fontInput = TtfFont.get(UiAssets.FONT_SANS, 34);
    private final TtfFont fontButton = TtfFont.get(UiAssets.FONT_SERIF_BOLD, 59);
    private final TtfFont fontEsc = TtfFont.get(UiAssets.FONT_SERIF, 29);
    private final TtfFont fontMessage = TtfFont.get(UiAssets.FONT_SANS, 27);

    private final long openedAt = System.currentTimeMillis();
    private String code = "";
    private State state = State.IDLE;
    private long stateAt;
    private long requestAt;
    private String message = "";
    private boolean fieldFocused = true;
    private boolean pressingRedeem;
    private boolean pressingClose;

    // transformação canvas → tela, recalculada a cada frame
    private float scale;
    private float originX;
    private float originY;

    @Override
    public void initGui() {
        Keyboard.enableRepeatEvents(true);
    }

    @Override
    public void onGuiClosed() {
        Keyboard.enableRepeatEvents(false);
    }

    @Override
    public boolean doesGuiPauseGame() {
        return false;
    }

    @Override
    public void updateScreen() {
        long now = System.currentTimeMillis();
        if (state == State.LOADING && now - requestAt > TIMEOUT_MS) {
            showResult(State.ERROR, "O servidor não respondeu. Tente de novo.");
        }
        if ((state == State.SUCCESS || state == State.ERROR) && now - stateAt > MESSAGE_MS) {
            state = State.IDLE;
        }
    }

    // ------------------------------------------------------------------ desenho

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        long now = System.currentTimeMillis();
        float open = UiDraw.easeOutCubic((now - openedAt) / (float) OPEN_MS);

        layout();
        UiDraw.rect(0, 0, width, height, ((int) (0x99 * open) << 24));

        float mx = toCanvasX(mouseX);
        float my = toCanvasY(mouseY);

        GL11.glPushMatrix();
        // Animação de abertura: cresce de 96% para 100% em torno do centro.
        float cx = width / 2f;
        float cy = height / 2f;
        float pop = 0.96f + 0.04f * open;
        GL11.glTranslatef(cx, cy, 0);
        GL11.glScalef(pop, pop, 1);
        GL11.glTranslatef(-cx, -cy, 0);
        GL11.glTranslatef(originX, originY, 0);
        GL11.glScalef(scale, scale, 1);

        float a = open;
        // Ordem do layout.json
        UiDraw.texture(UiAssets.PANEL, 0, 0, 1270, 650, a);
        UiDraw.texture(UiAssets.CREST, 532, -6, 318, 77, a);
        UiDraw.texture(UiAssets.TAB, 532, 614, 211, 32, a);
        UiDraw.texture(UiAssets.CHARACTER, 9, -69, 549, 697, a);
        UiDraw.texture(closeTexture(mx, my), 1166, 13, 79, 74, a);
        UiDraw.texture(UiAssets.TITLE, 556, 82, 631, 92, a);
        UiDraw.texture(UiAssets.DIVIDER_TITLE, 569, 168, 600, 41, a);

        fontLabel.drawCenteredY("Código", 556, 239, COLOR_LABEL, a);
        drawField(now, a);
        drawRedeemButton(mx, my, now, a);
        drawFooter(now, a);

        GL11.glPopMatrix();
        GL11.glColor4f(1f, 1f, 1f, 1f);
    }

    private void drawField(long now, float a) {
        float shake = 0;
        if (state == State.ERROR && now >= stateAt && now - stateAt < SHAKE_MS) {
            float t = (now - stateAt) / (float) SHAKE_MS;
            shake = (float) Math.sin(t * Math.PI * 6) * 10f * (1f - t);
        }
        ResourceLocation tex;
        switch (state) {
            case ERROR: tex = UiAssets.FIELD_ERROR; break;
            case SUCCESS: tex = UiAssets.FIELD_SUCCESS; break;
            default: tex = fieldFocused ? UiAssets.FIELD_FOCUS : UiAssets.FIELD_NORMAL; break;
        }
        UiDraw.texture(tex, 544 + shake, 259, 668, 111, a);

        // Área de texto: do x=587 até antes do ícone de status.
        float textX = 587 + shake;
        float maxW = 1212 - 587 - 90;
        if (code.isEmpty() && !fieldFocused) {
            fontInput.drawCenteredY("Digite seu código", textX, 310, COLOR_PLACEHOLDER, a);
        } else if (code.isEmpty()) {
            fontInput.drawCenteredY("Digite seu código", textX, 310, COLOR_PLACEHOLDER, a * 0.6f);
        }
        String visible = code;
        while (fontInput.width(visible) > maxW && visible.length() > 1) {
            visible = visible.substring(1);
        }
        if (!visible.isEmpty()) {
            fontInput.drawCenteredY(visible, textX, 310, COLOR_INPUT, a);
        }
        if (fieldFocused && state != State.LOADING && (now / 530) % 2 == 0) {
            float caretX = visible.isEmpty() ? textX - 8 : textX + fontInput.width(visible) + 2;
            UiDraw.rect(caretX, 310 - 19, 3, 38, ((int) (0xFF * a) << 24) | COLOR_INPUT);
        }
        if (state == State.ERROR) {
            UiDraw.texture(UiAssets.ICON_ERROR, 1212 - 92 + shake, 310 - 25, 50, 50, a);
        } else if (state == State.SUCCESS) {
            UiDraw.texture(UiAssets.ICON_SUCCESS, 1212 - 92, 310 - 25, 50, 50, a);
        }
    }

    private void drawRedeemButton(float mx, float my, long now, float a) {
        boolean loading = state == State.LOADING;
        boolean hover = !loading && REDEEM_HIT.contains(mx, my);
        ResourceLocation tex;
        if (loading) {
            tex = UiAssets.REDEEM_DISABLED;
        } else if (pressingRedeem && hover) {
            tex = UiAssets.REDEEM_PRESSED;
        } else if (hover) {
            tex = UiAssets.REDEEM_HOVER;
        } else {
            tex = UiAssets.REDEEM_NORMAL;
        }
        UiDraw.texture(tex, 545, 383, 668, 128, a);
        float press = pressingRedeem && hover ? 2f : 0f;
        if (loading) {
            int frame = (int) ((now / SPINNER_FRAME_MS) % SPINNER_FRAMES);
            float u0 = frame / (float) SPINNER_FRAMES;
            float u1 = (frame + 1) / (float) SPINNER_FRAMES;
            // Só o spinner, centralizado: o texto disputaria espaço com os ornamentos do botão.
            UiDraw.texture(UiAssets.SPINNER, 879 - 32, 438 - 32, 64, 64, u0, 0f, u1, 1f, a);
        } else {
            fontButton.drawCentered("Resgatar", 879, 438 + press, COLOR_BUTTON, a);
        }
    }

    private void drawFooter(long now, float a) {
        boolean showMessage = (state == State.SUCCESS || state == State.ERROR) && !message.isEmpty();
        if (showMessage) {
            int color = state == State.SUCCESS ? COLOR_SUCCESS : COLOR_ERROR;
            // Some suavemente no último meio segundo.
            long left = MESSAGE_MS - (now - stateAt);
            float fade = Math.min(1f, left / 500f);
            String text = message;
            while (fontMessage.width(text) > 640 && text.length() > 4) {
                text = text.substring(0, text.length() - 4) + "...";
            }
            fontMessage.drawCentered(text, 879, 543, color, a * fade);
        } else {
            UiDraw.texture(UiAssets.DIVIDER_SMALL, 644, 548, 470, 6, a);
            fontEsc.drawCentered("Esc para fechar", 879, 543, COLOR_ESC, a);
        }
    }

    private ResourceLocation closeTexture(float mx, float my) {
        boolean hover = CLOSE_HIT.contains(mx, my);
        if (pressingClose && hover) {
            return UiAssets.CLOSE_PRESSED;
        }
        return hover ? UiAssets.CLOSE_HOVER : UiAssets.CLOSE_NORMAL;
    }

    // ------------------------------------------------------------------ entrada

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int button) {
        if (button != 0) {
            return;
        }
        layout();
        float mx = toCanvasX(mouseX);
        float my = toCanvasY(mouseY);
        fieldFocused = FIELD_HIT.contains(mx, my) || REDEEM_HIT.contains(mx, my) || fieldFocused && !CLOSE_HIT.contains(mx, my);
        if (CLOSE_HIT.contains(mx, my)) {
            pressingClose = true;
        } else if (REDEEM_HIT.contains(mx, my) && state != State.LOADING) {
            pressingRedeem = true;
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
            click();
            mc.displayGuiScreen(null);
        } else if (pressingRedeem && REDEEM_HIT.contains(mx, my)) {
            click();
            submit();
        }
        pressingClose = false;
        pressingRedeem = false;
    }

    @Override
    protected void keyTyped(char typedChar, int keyCode) {
        if (keyCode == Keyboard.KEY_ESCAPE) {
            mc.displayGuiScreen(null);
            return;
        }
        if (keyCode == Keyboard.KEY_RETURN || keyCode == Keyboard.KEY_NUMPADENTER) {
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
                append(clip);
            }
            return;
        }
        if (keyCode == Keyboard.KEY_BACK) {
            if (GuiScreen.isCtrlKeyDown()) {
                code = "";
            } else if (!code.isEmpty()) {
                code = code.substring(0, code.length() - 1);
            }
            clearFeedback();
            return;
        }
        if (CodeFormat.isAllowedChar(typedChar)) {
            append(String.valueOf(typedChar));
        }
    }

    private void append(String text) {
        StringBuilder sb = new StringBuilder(code);
        for (int i = 0; i < text.length() && sb.length() < CodeFormat.MAX_LENGTH; i++) {
            char c = text.charAt(i);
            if (CodeFormat.isAllowedChar(c)) {
                sb.append(Character.toUpperCase(c));
            }
        }
        if (sb.length() != code.length()) {
            code = sb.toString();
            clearFeedback();
        }
    }

    private void clearFeedback() {
        if (state == State.ERROR || state == State.SUCCESS) {
            state = State.IDLE;
        }
    }

    private void submit() {
        if (state == State.LOADING) {
            return;
        }
        String normalized = CodeFormat.normalize(code);
        if (normalized.isEmpty()) {
            showResult(State.ERROR, "Digite um código.");
            return;
        }
        state = State.LOADING;
        stateAt = requestAt = System.currentTimeMillis();
        RedeemNetwork.channel.sendToServer(new PacketRedeemRequest(normalized));
    }

    /**
     * Só para desenvolvimento: força um estado visual sem servidor (usado pela prévia com
     * {@code -Dakashicredeemcode.preview=idle|typing|loading|success|error}).
     */
    public void applyPreview(String mode) {
        if ("typing".equals(mode) || "loading".equals(mode)) {
            code = "BEMVINDO2026";
        }
        if ("loading".equals(mode)) {
            state = State.LOADING;
            stateAt = requestAt = Long.MAX_VALUE / 2;
        } else if ("success".equals(mode)) {
            state = State.SUCCESS;
            stateAt = Long.MAX_VALUE / 2;
            message = "Código resgatado com sucesso!";
        } else if ("error".equals(mode)) {
            code = "EXEMPLO99";
            state = State.ERROR;
            stateAt = Long.MAX_VALUE / 2;
            message = "Esse código expirou.";
        } else if ("idle".equals(mode)) {
            fieldFocused = false;
        }
    }

    /** Chamado pelo proxy quando o servidor responde. */
    public void onResult(RedeemStatus status, String serverMessage) {
        String text = EnumChatFormatting.getTextWithoutFormattingCodes(serverMessage);
        if (status.isSuccess()) {
            code = "";
            showResult(State.SUCCESS, text);
        } else {
            showResult(State.ERROR, text);
        }
    }

    private void showResult(State newState, String text) {
        state = newState;
        stateAt = System.currentTimeMillis();
        message = text == null ? "" : text;
        String sound = newState == State.SUCCESS ? "random.levelup" : "note.bass";
        float pitch = newState == State.SUCCESS ? 1.2f : 0.6f;
        Minecraft.getMinecraft().getSoundHandler().playSound(PositionedSoundRecord.func_147674_a(new ResourceLocation(sound), pitch));
    }

    private static void click() {
        Minecraft.getMinecraft().getSoundHandler().playSound(PositionedSoundRecord.func_147674_a(new ResourceLocation("gui.button.press"), 1.0F));
    }

    // ------------------------------------------------------------------ escala

    private void layout() {
        float totalH = CANVAS_H + TOP_MARGIN;
        scale = Math.min(width * FIT / CANVAS_W, height * FIT / totalH);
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
