package com.akashic.redeemcode;

import com.akashic.redeemcode.common.CommonProxy;

import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.SidedProxy;
import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.event.FMLPreInitializationEvent;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * Ponto de entrada do AkashicRedeemCode.
 * <p>
 * O mod é a interface do cliente. O servidor roda o plugin Bukkit {@code AkashicRedeemCode-Plugin}, que
 * fala com o mod pelo canal {@code AkashicRedeem}. {@code acceptableRemoteVersions = "*"} deixa o cliente
 * entrar em servidores sem o mod (o Crucible não precisa dele) e deixa jogadores sem o mod entrarem.
 */
@Mod(modid = AkashicRedeemCode.MODID, name = AkashicRedeemCode.NAME, version = AkashicRedeemCode.VERSION,
        acceptableRemoteVersions = "*")
public final class AkashicRedeemCode {

    public static final String MODID = "akashicredeemcode";
    public static final String NAME = "AkashicRedeemCode";
    public static final String VERSION = "1.2.1";

    public static final Logger LOG = LogManager.getLogger(NAME);

    @Mod.Instance(MODID)
    public static AkashicRedeemCode instance;

    @SidedProxy(clientSide = "com.akashic.redeemcode.client.ClientProxy",
            serverSide = "com.akashic.redeemcode.common.CommonProxy")
    public static CommonProxy proxy;

    @Mod.EventHandler
    public void preInit(FMLPreInitializationEvent event) {
        proxy.preInit(event);
    }

    @Mod.EventHandler
    public void init(FMLInitializationEvent event) {
        proxy.init(event);
    }
}
