package com.akashic.redeemcode.client;

import com.akashic.redeemcode.AkashicRedeemCode;
import com.akashic.redeemcode.common.RedeemProtocol;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import cpw.mods.fml.common.network.FMLEventChannel;
import cpw.mods.fml.common.network.FMLNetworkEvent;
import cpw.mods.fml.common.network.NetworkRegistry;
import cpw.mods.fml.common.network.internal.FMLProxyPacket;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import net.minecraft.client.Minecraft;

/**
 * Canal {@value RedeemProtocol#CHANNEL} do lado cliente.
 * <p>
 * O servidor é o plugin Bukkit, que fala bytes crus pelo sistema de plugin messaging. Por isso o canal é
 * "event driven" (bytes) e não o SimpleNetworkWrapper do Forge. Ao entrar no mundo o mod manda HELLO; o
 * plugin responde WELCOME e daí a tela fica disponível.
 */
public final class ClientNetwork {

    private static FMLEventChannel channel;
    private static volatile boolean serverReady;
    private static volatile boolean helloPending;
    /** Mundo em que o último HELLO foi mandado. */
    private static volatile Object helloWorld;

    private ClientNetwork() {
    }

    public static void init() {
        channel = NetworkRegistry.INSTANCE.newEventDrivenChannel(RedeemProtocol.CHANNEL);
        ClientNetwork handler = new ClientNetwork();
        channel.register(handler);
        FMLCommonHandler.instance().bus().register(handler);
    }

    /** O servidor tem o plugin e respondeu ao HELLO. */
    public static boolean isServerReady() {
        return serverReady;
    }

    /** Só para a prévia do inventário (sem servidor com plugin). */
    static void pretendServerReadyForPreview() {
        serverReady = true;
    }

    public static void sendRedeem(String code) {
        send(RedeemProtocol.redeem(code));
    }

    private static void send(byte[] data) {
        if (channel != null && Minecraft.getMinecraft().getNetHandler() != null) {
            channel.sendToServer(new FMLProxyPacket(Unpooled.wrappedBuffer(data), RedeemProtocol.CHANNEL));
        }
    }

    @SubscribeEvent
    public void onConnect(FMLNetworkEvent.ClientConnectedToServerEvent event) {
        serverReady = false;
        helloPending = true;
    }

    @SubscribeEvent
    public void onDisconnect(FMLNetworkEvent.ClientDisconnectionFromServerEvent event) {
        serverReady = false;
        helloPending = false;
        helloWorld = null;
    }

    /** O HELLO espera o jogador existir: o Crucible só repassa a mensagem ao plugin depois do login. */
    @SubscribeEvent
    public void onTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        // Atrás de um BungeeCord a troca de servidor não reconecta o cliente, só troca o mundo: o servidor novo
        // nunca receberia o HELLO e trataria o jogador como sem mod. Um mundo novo manda o HELLO de novo
        // (o plugin ignora repetidos).
        if (mc.theWorld != null && mc.theWorld != helloWorld && helloSentThisConnection()) {
            helloPending = true;
        }
        if (!helloPending) {
            return;
        }
        if (mc.thePlayer != null && mc.theWorld != null && mc.getNetHandler() != null) {
            helloPending = false;
            helloWorld = mc.theWorld;
            send(RedeemProtocol.hello());
        }
    }

    private static boolean helloSentThisConnection() {
        return helloWorld != null;
    }

    @SubscribeEvent
    public void onPacket(FMLNetworkEvent.ClientCustomPacketEvent event) {
        ByteBuf buf = event.packet.payload();
        if (buf.readableBytes() > RedeemProtocol.MAX_PAYLOAD) {
            return;
        }
        byte[] data = new byte[buf.readableBytes()];
        buf.getBytes(buf.readerIndex(), data);
        RedeemProtocol.Message msg = RedeemProtocol.read(data);
        if (msg == null) {
            return;
        }
        switch (msg.type) {
            case RedeemProtocol.WELCOME:
                serverReady = true;
                if (msg.version != RedeemProtocol.VERSION) {
                    AkashicRedeemCode.LOG.warn("Plugin do servidor usa o protocolo {} e o mod usa {}.", msg.version, RedeemProtocol.VERSION);
                }
                break;
            case RedeemProtocol.OPEN:
                serverReady = true;
                AkashicRedeemCode.proxy.handleOpenScreen();
                break;
            case RedeemProtocol.RESULT:
                AkashicRedeemCode.proxy.handleRedeemResult(msg.status, msg.text);
                break;
            default:
                break;
        }
    }
}
