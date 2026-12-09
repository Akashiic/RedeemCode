package com.akashic.redeemcode.server;

import java.io.File;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;

import com.akashic.redeemcode.AkashicRedeemCode;
import com.akashic.redeemcode.server.command.CommandRedeem;
import com.akashic.redeemcode.server.command.CommandRedeemAdmin;
import com.akashic.redeemcode.server.storage.SqlRedeemRepository;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.event.FMLServerStartingEvent;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.PlayerEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import net.minecraft.entity.player.EntityPlayerMP;

/** Ciclo de vida do lado servidor: configuração, banco, comandos e fila da thread principal. */
public final class RedeemServer {

    private static final RedeemServer INSTANCE = new RedeemServer();

    private final RedeemConfig config = new RedeemConfig();
    private final Queue<Runnable> mainThread = new ConcurrentLinkedQueue<Runnable>();
    private File configDir;
    private RedeemService service;
    private boolean eventsRegistered;

    private RedeemServer() {
    }

    public static RedeemServer get() {
        return INSTANCE;
    }

    public RedeemConfig getConfig() {
        return config;
    }

    public RedeemService getService() {
        return service;
    }

    public void loadConfig(File file) {
        configDir = file.getParentFile();
        config.load(file);
    }

    public void start(FMLServerStartingEvent event) {
        if (!eventsRegistered) {
            FMLCommonHandler.instance().bus().register(this);
            eventsRegistered = true;
        }
        SqlRedeemRepository repository = new SqlRedeemRepository(config, configDir);
        service = new RedeemService(config, repository);
        service.start();
        event.registerServerCommand(new CommandRedeem());
        event.registerServerCommand(new CommandRedeemAdmin());
    }

    public void stop() {
        if (service != null) {
            service.stop();
            service = null;
        }
        drain();
    }

    /** Agenda trabalho para a thread principal do servidor (próximo tick). */
    public void runOnMainThread(Runnable task) {
        mainThread.add(task);
    }

    @SubscribeEvent
    public void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase == TickEvent.Phase.END) {
            drain();
        }
    }

    @SubscribeEvent
    public void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (service != null && event.player instanceof EntityPlayerMP) {
            service.deliverPending((EntityPlayerMP) event.player);
        }
    }

    @SubscribeEvent
    public void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (service != null) {
            service.forget(event.player.getUniqueID());
        }
    }

    private void drain() {
        Runnable task;
        int budget = 512;
        while (budget-- > 0 && (task = mainThread.poll()) != null) {
            try {
                task.run();
            } catch (Throwable t) {
                AkashicRedeemCode.LOG.error("Erro em tarefa agendada do AkashicRedeemCode", t);
            }
        }
    }
}
