package com.akashic.redeemcode.common;

import com.akashic.redeemcode.server.RedeemServer;

import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.event.FMLPreInitializationEvent;
import cpw.mods.fml.common.event.FMLServerStartingEvent;
import cpw.mods.fml.common.event.FMLServerStoppingEvent;

/** Proxy comum. No servidor dedicado é o único usado; o cliente estende para adicionar a interface. */
public class CommonProxy {

    public void preInit(FMLPreInitializationEvent event) {
        RedeemServer.get().loadConfig(event.getSuggestedConfigurationFile());
    }

    public void init(FMLInitializationEvent event) {
    }

    public void serverStarting(FMLServerStartingEvent event) {
        RedeemServer.get().start(event);
    }

    public void serverStopping(FMLServerStoppingEvent event) {
        RedeemServer.get().stop();
    }

    /** Só faz algo no cliente. */
    public void handleOpenScreen() {
    }

    /** Só faz algo no cliente. */
    public void handleRedeemResult(com.akashic.redeemcode.common.RedeemStatus status, String message) {
    }
}
