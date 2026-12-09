package com.akashic.redeemcode.common.network;

import cpw.mods.fml.common.network.NetworkRegistry;
import cpw.mods.fml.common.network.simpleimpl.SimpleNetworkWrapper;
import cpw.mods.fml.relauncher.Side;
import net.minecraft.entity.player.EntityPlayerMP;

/** Canal {@code AkashicRedeem}. O servidor é sempre quem decide; o cliente só pede e mostra. */
public final class RedeemNetwork {

    public static final String CHANNEL = "AkashicRedeem";
    public static SimpleNetworkWrapper channel;

    private RedeemNetwork() {
    }

    public static void init() {
        channel = NetworkRegistry.INSTANCE.newSimpleChannel(CHANNEL);
        channel.registerMessage(PacketOpenScreen.ClientHandler.class, PacketOpenScreen.class, 0, Side.CLIENT);
        channel.registerMessage(PacketRedeemRequest.ServerHandler.class, PacketRedeemRequest.class, 1, Side.SERVER);
        channel.registerMessage(PacketRedeemResult.ClientHandler.class, PacketRedeemResult.class, 2, Side.CLIENT);
    }

    public static void sendTo(EntityPlayerMP player, cpw.mods.fml.common.network.simpleimpl.IMessage message) {
        channel.sendTo(message, player);
    }
}
