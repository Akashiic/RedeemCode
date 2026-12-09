package com.akashic.redeemcode;

import com.akashic.redeemcode.common.CommonProxy;
import com.akashic.redeemcode.common.network.RedeemNetwork;

import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.SidedProxy;
import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.event.FMLPreInitializationEvent;
import cpw.mods.fml.common.event.FMLServerStartingEvent;
import cpw.mods.fml.common.event.FMLServerStoppingEvent;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * Ponto de entrada do AkashicRedeemCode.
 * <p>
 * O mesmo jar roda no cliente (interface) e no servidor Crucible (regras, banco e recompensas).
 * {@code acceptableRemoteVersions = "*"} deixa jogadores sem o mod entrarem: eles usam o comando
 * {@code /resgatar <código>} no lugar da tela.
 */
@Mod(modid = AkashicRedeemCode.MODID, name = AkashicRedeemCode.NAME, version = AkashicRedeemCode.VERSION,
        acceptableRemoteVersions = "*")
public final class AkashicRedeemCode {

    public static final String MODID = "akashicredeemcode";
    public static final String NAME = "AkashicRedeemCode";
    public static final String VERSION = "1.0.0";

    public static final Logger LOG = LogManager.getLogger(NAME);

    @Mod.Instance(MODID)
    public static AkashicRedeemCode instance;

    @SidedProxy(clientSide = "com.akashic.redeemcode.client.ClientProxy",
            serverSide = "com.akashic.redeemcode.common.CommonProxy")
    public static CommonProxy proxy;

    @Mod.EventHandler
    public void preInit(FMLPreInitializationEvent event) {
        RedeemNetwork.init();
        proxy.preInit(event);
    }

    @Mod.EventHandler
    public void init(FMLInitializationEvent event) {
        proxy.init(event);
    }

    @Mod.EventHandler
    public void serverStarting(FMLServerStartingEvent event) {
        proxy.serverStarting(event);
    }

    @Mod.EventHandler
    public void serverStopping(FMLServerStoppingEvent event) {
        proxy.serverStopping(event);
    }
}
