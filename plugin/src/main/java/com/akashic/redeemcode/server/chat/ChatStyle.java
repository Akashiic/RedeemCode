package com.akashic.redeemcode.server.chat;

/**
 * Tipografia do chat: mede texto em pixels, centraliza e desenha réguas na largura do chat do Minecraft.
 * <p>
 * O chat padrão tem 320px. A centralização usa espaços normais (4px) e em negrito (5px), o que permite
 * acertar qualquer recuo a partir de 12px com erro zero. Réguas são espaços riscados ({@code §m}), que o jogo
 * desenha como uma linha contínua, sem as falhas que caracteres de traço deixam.
 */
public final class ChatStyle {

    /** Largura do chat padrão (Configurações → Chat → Largura 100%). */
    public static final int CHAT_WIDTH = 320;
    /** Folga para não quebrar linha por causa de arredondamento em escalas diferentes. */
    private static final int SAFE_WIDTH = CHAT_WIDTH - 8; // 4px de respiro em cada lado: a régua fica centrada de verdade

    public static final char RULE = '─';
    public static final char BULLET = '»';
    public static final char DOT = '\u2219';
    public static final char BAR = '│';
    public static final char SQUARE = '■';

    private ChatStyle() {
    }

    /** Largura em pixels de um texto com códigos {@code §}. */
    public static int width(String text) {
        int w = 0;
        boolean bold = false;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '§' && i + 1 < text.length()) {
                char code = Character.toLowerCase(text.charAt(++i));
                if (code == 'l') {
                    bold = true;
                } else if (code == 'r' || (code >= '0' && code <= '9') || (code >= 'a' && code <= 'f')) {
                    bold = false;
                }
                continue;
            }
            w += FontWidths.of(c) + (bold ? 1 : 0);
        }
        return w;
    }

    /** Espaços que somam exatamente {@code px} (ou o mais perto abaixo). Termina com §r. */
    public static String pad(int px) {
        if (px < 4) {
            return "";
        }
        // 4a + 5b = px, com b o menor possível (b <= 3 sempre resolve para px >= 12).
        int bold = 0;
        while (bold <= 3 && (px - 5 * bold) % 4 != 0) {
            bold++;
        }
        if (bold > 3 || px - 5 * bold < 0) {
            bold = 0;
        }
        int normal = (px - 5 * bold) / 4;
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < normal; i++) {
            sb.append(' ');
        }
        if (bold > 0) {
            sb.append("§l");
            for (int i = 0; i < bold; i++) {
                sb.append(' ');
            }
        }
        sb.append("§r");
        return sb.toString();
    }

    /** Recuo que centraliza um texto de {@code textWidth} px no chat. */
    public static String centerPad(int textWidth) {
        return pad(Math.max(0, (CHAT_WIDTH - textWidth) / 2));
    }

    public static String center(String text) {
        return centerPad(width(text)) + text;
    }

    /** Régua cheia em degradê: escura nas pontas, dourada no meio. */
    public static String rule() {
        return rule(null);
    }

    /**
     * Régua com título no meio, em degradê {@code §8 → §7 → §6} até o título e espelhada depois.
     * Sem título, as duas metades se encontram no centro.
     */
    public static String rule(String title) {
        int titleWidth = title == null ? 0 : width(" " + title + " ");
        int side = Math.max(24, (SAFE_WIDTH - titleWidth) / 2);
        String left = gradient(side, false);
        String right = gradient(side, true);
        String line = title == null ? left + right : left + "\u00a7r " + title + "\u00a7r " + right;
        return centerPad(width(line)) + line;
    }

    /** Régua fina e curta, para separar blocos dentro de um cartão. */
    public static String thinRule() {
        String line = strike('8', SAFE_WIDTH / 2);
        return centerPad(width(line)) + line;
    }

    /** Meia régua de {@code px} pixels: 50% escura, 30% cinza, 20% dourada (ou o espelho). */
    private static String gradient(int px, boolean mirror) {
        int dark = px / 2;
        int mid = px * 3 / 10;
        int hot = px - dark - mid;
        return mirror
                ? strike('6', hot) + strike('7', mid) + strike('8', dark)
                : strike('8', dark) + strike('7', mid) + strike('6', hot);
    }

    /** Espaços riscados na cor dada somando {@code px} (arredondado para o valor alcançável mais perto). */
    static String strike(char color, int px) {
        String spaces = pad(px);
        if (spaces.isEmpty()) {
            return "";
        }
        // pad() termina com §r e pode ter §l no meio; aqui a cor e o risco vêm antes de tudo.
        String body = spaces.substring(0, spaces.length() - 2);
        int boldAt = body.indexOf("\u00a7l");
        String normal = boldAt < 0 ? body : body.substring(0, boldAt);
        String bold = boldAt < 0 ? "" : body.substring(boldAt + 2);
        return "\u00a7" + color + "\u00a7m" + normal + (bold.isEmpty() ? "" : "\u00a7l" + bold);
    }

    /** Converte {@code &} em {@code §}. */
    public static String color(String text) {
        if (text == null) {
            return "";
        }
        char[] chars = text.toCharArray();
        for (int i = 0; i < chars.length - 1; i++) {
            if (chars[i] == '&' && "0123456789abcdefklmnorABCDEFKLMNOR".indexOf(chars[i + 1]) >= 0) {
                chars[i] = '§';
            }
        }
        return new String(chars);
    }

    static String repeat(char c, int n) {
        StringBuilder sb = new StringBuilder(n);
        for (int i = 0; i < n; i++) {
            sb.append(c);
        }
        return sb.toString();
    }
}
