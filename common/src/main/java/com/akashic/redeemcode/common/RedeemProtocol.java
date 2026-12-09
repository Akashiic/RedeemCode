package com.akashic.redeemcode.common;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;

/**
 * Protocolo do canal {@code AkashicRedeem} entre o mod (cliente) e o plugin (servidor).
 * <p>
 * Java puro, sem Forge nem Bukkit, para os dois lados usarem exatamente o mesmo formato. Cada mensagem
 * é um {@code byte[]}: um byte de tipo seguido dos campos em {@link DataOutputStream}.
 *
 * <pre>
 * HELLO    cliente → servidor  int versão          avisa que o jogador tem o mod
 * WELCOME  servidor → cliente  int versão          o servidor tem o plugin
 * OPEN     servidor → cliente  -                   abre a tela
 * REDEEM   cliente → servidor  UTF código          pede o resgate
 * RESULT   servidor → cliente  byte status, UTF    resultado e mensagem já formatada
 * </pre>
 */
public final class RedeemProtocol {

    public static final String CHANNEL = "AkashicRedeem";
    public static final int VERSION = 1;

    public static final byte HELLO = 0;
    public static final byte WELCOME = 1;
    public static final byte OPEN = 2;
    public static final byte REDEEM = 3;
    public static final byte RESULT = 4;

    /** Maior mensagem aceita. Nada legítimo passa de algumas centenas de bytes. */
    public static final int MAX_PAYLOAD = 4096;
    private static final int MAX_MESSAGE_CHARS = 512;

    private RedeemProtocol() {
    }

    public static byte[] hello() {
        return withInt(HELLO, VERSION);
    }

    public static byte[] welcome() {
        return withInt(WELCOME, VERSION);
    }

    public static byte[] open() {
        return new byte[] {OPEN};
    }

    public static byte[] redeem(String code) {
        try {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream(48);
            DataOutputStream out = new DataOutputStream(bytes);
            out.writeByte(REDEEM);
            out.writeUTF(cut(code, CodeFormat.MAX_LENGTH * 2));
            return bytes.toByteArray();
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    public static byte[] result(RedeemStatus status, String message) {
        try {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream(128);
            DataOutputStream out = new DataOutputStream(bytes);
            out.writeByte(RESULT);
            out.writeByte(status.ordinal());
            out.writeUTF(cut(message, MAX_MESSAGE_CHARS));
            return bytes.toByteArray();
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Mensagem lida. {@code null} se o pacote for vazio, grande demais ou malformado. */
    public static Message read(byte[] data) {
        if (data == null || data.length == 0 || data.length > MAX_PAYLOAD) {
            return null;
        }
        try {
            DataInputStream in = new DataInputStream(new ByteArrayInputStream(data));
            byte type = in.readByte();
            switch (type) {
                case HELLO:
                case WELCOME:
                    return new Message(type, in.readInt(), null, null);
                case OPEN:
                    return new Message(type, 0, null, null);
                case REDEEM:
                    return new Message(type, 0, cut(in.readUTF(), CodeFormat.MAX_LENGTH * 2), null);
                case RESULT:
                    RedeemStatus status = RedeemStatus.byId(in.readByte());
                    return new Message(type, 0, cut(in.readUTF(), MAX_MESSAGE_CHARS), status);
                default:
                    return null;
            }
        } catch (IOException e) {
            return null;
        }
    }

    private static byte[] withInt(byte type, int value) {
        return new byte[] {type, (byte) (value >>> 24), (byte) (value >>> 16), (byte) (value >>> 8), (byte) value};
    }

    private static String cut(String s, int max) {
        if (s == null) {
            return "";
        }
        return s.length() > max ? s.substring(0, max) : s;
    }

    /** Uma mensagem decodificada. Campos que o tipo não usa ficam zerados. */
    public static final class Message {
        public final byte type;
        public final int version;
        public final String text;
        public final RedeemStatus status;

        Message(byte type, int version, String text, RedeemStatus status) {
            this.type = type;
            this.version = version;
            this.text = text;
            this.status = status;
        }
    }
}
