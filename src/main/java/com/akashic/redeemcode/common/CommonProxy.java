package com.akashic.redeemcode.common;

import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.event.FMLPreInitializationEvent;

/**
 * Proxy do lado servidor do mod: não faz nada. As regras, o banco e as recompensas ficam no plugin
 * Bukkit {@code AkashicRedeemCode-Plugin}; o mod é só a interface do cliente.
 */
public class CommonProxy {

    public void preInit(FMLPreInitializationEvent event) {
    }

    public void init(FMLInitializationEvent event) {
    }

    /** Só faz algo no cliente. */
    public void handleOpenScreen() {
    }

    /** Só faz algo no cliente. */
    public void handleRedeemResult(RedeemStatus status, String message) {
    }
}
