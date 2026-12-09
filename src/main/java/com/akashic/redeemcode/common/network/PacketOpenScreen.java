package com.akashic.redeemcode.common.network;

import com.akashic.redeemcode.AkashicRedeemCode;

import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import io.netty.buffer.ByteBuf;

/** Servidor → cliente: abre a tela de resgate. */
public final class PacketOpenScreen implements IMessage {

    public PacketOpenScreen() {
    }

    @Override
    public void fromBytes(ByteBuf buf) {
    }

    @Override
    public void toBytes(ByteBuf buf) {
    }

    public static final class ClientHandler implements IMessageHandler<PacketOpenScreen, IMessage> {
        @Override
        public IMessage onMessage(PacketOpenScreen message, MessageContext ctx) {
            AkashicRedeemCode.proxy.handleOpenScreen();
            return null;
        }
    }
}
