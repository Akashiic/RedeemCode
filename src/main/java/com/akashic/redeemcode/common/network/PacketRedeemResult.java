package com.akashic.redeemcode.common.network;

import com.akashic.redeemcode.AkashicRedeemCode;
import com.akashic.redeemcode.common.RedeemStatus;

import cpw.mods.fml.common.network.ByteBufUtils;
import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import io.netty.buffer.ByteBuf;

/** Servidor → cliente: resultado do resgate e a mensagem já formatada. */
public final class PacketRedeemResult implements IMessage {

    private RedeemStatus status = RedeemStatus.ERROR;
    private String message = "";

    public PacketRedeemResult() {
    }

    public PacketRedeemResult(RedeemStatus status, String message) {
        this.status = status;
        this.message = message == null ? "" : message;
    }

    public RedeemStatus getStatus() {
        return status;
    }

    public String getMessage() {
        return message;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        status = RedeemStatus.byId(buf.readByte());
        message = ByteBufUtils.readUTF8String(buf);
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeByte(status.ordinal());
        ByteBufUtils.writeUTF8String(buf, message);
    }

    public static final class ClientHandler implements IMessageHandler<PacketRedeemResult, IMessage> {
        @Override
        public IMessage onMessage(PacketRedeemResult message, MessageContext ctx) {
            AkashicRedeemCode.proxy.handleRedeemResult(message.getStatus(), message.getMessage());
            return null;
        }
    }
}
