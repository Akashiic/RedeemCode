package com.akashic.redeemcode.server.chat;

/**
 * Larguras em pixels da fonte padrão do Minecraft 1.7.10, já com o 1px de espaçamento.
 * <p>
 * Geradas a partir do {@code ascii.png} e do {@code glyph_sizes.bin} do jogo com o mesmo algoritmo do
 * {@code FontRenderer}. Espaço = 4px; negrito soma 1px por caractere; {@code §} e o código seguinte não ocupam.
 */
final class FontWidths {

    private static final int LO = 0x0020;
    /** Um dígito por caractere a partir de {@link #LO}. */
    private static final String TABLE = ""
            + "42566663555626266666666666225656766666666466666666666666666464663666665662653666"
            + "66664666666525799999999999999999999999999999999992464414356669747763234622666646"
            + "66646666666634334646666464646446666666666666336446666667666664364444444444444444"
            + "44444444444444464444445444334433444344444434343434344444444444444467444444444466"
            + "44434343444444444444664444444463444444444444444444644433443444444444444444334344"
            + "44444444444444341231444445444443344444444444444444444444444444444444444444444444"
            + "44444446444444444444444444434444444344444444444444443443444444444444444444444444";
    private static final int[] EXTRA_KEYS = {0x0393, 0x0398, 0x03A3, 0x03A6, 0x03A9, 0x03B1, 0x03B2, 0x03B4, 0x03BC, 0x03C0, 0x03C3, 0x03C4, 0x2205, 0x2208, 0x2219, 0x221A, 0x221E, 0x2229, 0x2248, 0x2261, 0x2264, 0x2265, 0x2320, 0x2321, 0x2500, 0x2502, 0x250C, 0x2510, 0x2514, 0x2518, 0x251C, 0x2524, 0x252C, 0x2534, 0x253C, 0x2550, 0x2551, 0x2552, 0x2553, 0x2554, 0x2555, 0x2556, 0x2557, 0x2558, 0x2559, 0x255A, 0x255B, 0x255C, 0x255D, 0x255E, 0x255F, 0x2560, 0x2561, 0x2562, 0x2563, 0x2564, 0x2565, 0x2566, 0x2567, 0x2568, 0x2569, 0x256A, 0x256B, 0x256C, 0x2580, 0x2584, 0x2588, 0x258C, 0x2590, 0x2591, 0x2592, 0x2593, 0x25A0};
    private static final int[] EXTRA_VALUES = {7, 8, 7, 7, 8, 8, 7, 7, 8, 8, 8, 8, 9, 6, 6, 9, 9, 7, 8, 7, 7, 7, 9, 6, 9, 6, 9, 6, 9, 6, 9, 6, 9, 9, 9, 9, 8, 9, 9, 9, 6, 8, 8, 9, 9, 9, 6, 8, 8, 9, 9, 9, 6, 8, 8, 9, 9, 9, 9, 9, 9, 9, 9, 9, 9, 9, 9, 5, 9, 8, 9, 9, 7};

    private FontWidths() {
    }

    static int of(char c) {
        if (c == ' ') {
            return 4;
        }
        int i = c - LO;
        if (i >= 0 && i < TABLE.length()) {
            return TABLE.charAt(i) - '0';
        }
        for (int k = 0; k < EXTRA_KEYS.length; k++) {
            if (EXTRA_KEYS[k] == c) {
                return EXTRA_VALUES[k];
            }
        }
        return 6;
    }
}
