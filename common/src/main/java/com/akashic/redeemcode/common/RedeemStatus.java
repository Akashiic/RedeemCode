package com.akashic.redeemcode.common;

/** Resultado de uma tentativa de resgate, enviado do servidor para o cliente. */
public enum RedeemStatus {
    SUCCESS,
    INVALID_CODE,
    DISABLED,
    EXPIRED,
    NO_USES_LEFT,
    ALREADY_USED,
    RATE_LIMITED,
    BUSY,
    ERROR,
    /** O código só vale em outros mundos. Sempre no fim: a ordem é o id no protocolo. */
    WRONG_WORLD;

    public boolean isSuccess() {
        return this == SUCCESS;
    }

    public static RedeemStatus byId(int id) {
        RedeemStatus[] values = values();
        return id >= 0 && id < values.length ? values[id] : ERROR;
    }
}
