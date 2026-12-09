package com.akashic.redeemcode.common;

import java.util.Locale;
import java.util.regex.Pattern;

/** Regras de formato de código, iguais no cliente e no servidor. */
public final class CodeFormat {

    public static final int MAX_LENGTH = 32;
    private static final Pattern VALID = Pattern.compile("[A-Z0-9_-]{1," + MAX_LENGTH + "}");

    private CodeFormat() {
    }

    /** Normaliza: remove espaços nas pontas e passa para maiúsculas. */
    public static String normalize(String raw) {
        return raw == null ? "" : raw.trim().toUpperCase(Locale.ROOT);
    }

    public static boolean isValid(String normalized) {
        return normalized != null && VALID.matcher(normalized).matches();
    }

    public static boolean isAllowedChar(char c) {
        return (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z') || (c >= '0' && c <= '9') || c == '_' || c == '-';
    }
}
