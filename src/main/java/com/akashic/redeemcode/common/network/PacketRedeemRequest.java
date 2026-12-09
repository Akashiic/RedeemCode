package com.akashic.redeemcode.common.network;

import com.akashic.redeemcode.common.CodeFormat;
import com.akashic.redeemcode.server.RedeemServer;

import cpw.mods.fml.common.network.ByteBufUtils;
import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import io.netty.buffer.ByteBuf;
import net.minecraft.entity.player.EntityPlayerMP;

/** Cliente → servidor: pede para resgatar um código. */
public final class PacketRedeemRequest implements IMessage {

    private String code = "";

    public PacketRedeemRequest() {
    }

    public PacketRedeemRequest(String code) {
        this.code = code;
    }

    public String getCode() {
        return code;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        // Lê no máximo o tamanho permitido; qualquer coisa maior é cortada e depois rejeitada.
        String raw = ByteBufUtils.readUTF8String(buf);
        code = raw.length() > CodeFormat.MAX_LENGTH * 2 ? raw.substring(0, CodeFormat.MAX_LENGTH * 2) : raw;
    }

    @Override
    public void toBytes(ByteBuf buf) {
        ByteBufUtils.writeUTF8String(buf, code);
    }

    public static final class ServerHandler implements IMessageHandler<PacketRedeemRequest, IMessage> {
        @Override
        public IMessage onMessage(final PacketRedeemRequest message, MessageContext ctx) {
            final EntityPlayerMP player = ctx.getServerHandler().playerEntity;
            // Handlers rodam na thread do Netty: a lógica vai para a thread principal.
            RedeemServer.get().runOnMainThread(new Runnable() {
                @Override
                public void run() {
                    RedeemServer.get().getService().redeem(player, message.getCode());
                }
            });
            return null;
        }
    }
}
