package com.akashic.redeemcode.client;

import java.io.File;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;

import com.akashic.redeemcode.AkashicRedeemCode;
import com.akashic.redeemcode.client.fx.FxSettings;
import com.akashic.redeemcode.client.screen.GuiRedeemCode;
import com.akashic.redeemcode.common.CommonProxy;
import com.akashic.redeemcode.common.RedeemStatus;

import cpw.mods.fml.client.registry.ClientRegistry;
import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.event.FMLPreInitializationEvent;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.InputEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.settings.KeyBinding;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.config.Configuration;
import org.lwjgl.input.Keyboard;

/** Lado cliente: tecla de atalho, botão no inventário e ponte entre rede e tela. */
public final class ClientProxy extends CommonProxy {

    private final Queue<Runnable> clientThread = new ConcurrentLinkedQueue<Runnable>();
    private KeyBinding openKey;
    private boolean inventoryButton = true;
    private boolean questButton = true;
    private int buttonX = -20;
    private int buttonY = 2;

    @Override
    public void preInit(FMLPreInitializationEvent event) {
        File file = new File(event.getModConfigurationDirectory(), "akashicredeemcode-client.cfg");
        Configuration cfg = new Configuration(file);
        cfg.load();
        inventoryButton = cfg.getBoolean("inventoryButton", "client", true, "Mostra o botão de resgate no inventário.");
        questButton = cfg.getBoolean("questButton", "client", true,
                "Mostra o botão de missões (BetterQuesting) embaixo do botão de resgate.");
        buttonX = cfg.getInt("buttonX", "client", -20, -10000, 10000,
                "Posição X da coluna de botões, relativa à borda esquerda do inventário.");
        buttonY = cfg.getInt("buttonY", "client", 2, -10000, 10000,
                "Posição Y da coluna de botões, relativa ao topo do inventário.");
        FxSettings.load(cfg);
        if (cfg.hasChanged()) {
            cfg.save();
        }
    }

    @Override
    public void init(FMLInitializationEvent event) {
        ClientNetwork.init();
        openKey = new KeyBinding("key.akashicredeemcode.open", Keyboard.KEY_K, "key.categories.akashicredeemcode");
        ClientRegistry.registerKeyBinding(openKey);
        FMLCommonHandler.instance().bus().register(this);
        boolean quests = questButton && QuestBook.available();
        if (inventoryButton || quests) {
            MinecraftForge.EVENT_BUS.register(new InventoryButtonHandler(inventoryButton, quests, buttonX, buttonY));
        }
        final String preview = System.getProperty("akashicredeemcode.preview");
        if (preview != null) {
            PreviewHandler previewHandler = new PreviewHandler(preview);
            MinecraftForge.EVENT_BUS.register(previewHandler);
            FMLCommonHandler.instance().bus().register(previewHandler);
        }
    }

    @SubscribeEvent
    public void onKey(InputEvent.KeyInputEvent event) {
        Minecraft mc = Minecraft.getMinecraft();
        if (openKey != null && openKey.isPressed() && mc.currentScreen == null && mc.thePlayer != null) {
            if (ClientNetwork.isServerReady()) {
                openScreen();
            } else {
                mc.thePlayer.addChatMessage(new net.minecraft.util.ChatComponentText(
                        "\u00a7cEste servidor não tem o sistema de resgate (plugin AkashicRedeemCode)."));
            }
        }
    }

    @SubscribeEvent
    public void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.START) {
            return;
        }
        Runnable task;
        while ((task = clientThread.poll()) != null) {
            task.run();
        }
    }

    public static void openScreen() {
        Minecraft mc = Minecraft.getMinecraft();
        // Reabrir por cima zeraria o que o jogador digitou e cortaria um resgate em andamento.
        if (mc.thePlayer != null && !(mc.currentScreen instanceof GuiRedeemCode)) {
            mc.displayGuiScreen(new GuiRedeemCode());
        }
    }

    @Override
    public void handleOpenScreen() {
        clientThread.add(new Runnable() {
            @Override
            public void run() {
                openScreen();
            }
        });
    }

    @Override
    public void handleRedeemResult(final RedeemStatus status, final String message) {
        clientThread.add(new Runnable() {
            @Override
            public void run() {
                GuiScreen screen = Minecraft.getMinecraft().currentScreen;
                if (screen instanceof GuiRedeemCode) {
                    ((GuiRedeemCode) screen).onResult(status, message);
                }
            }
        });
    }

    /** Só desenvolvimento: troca o menu principal pela tela num estado fixo, para tirar screenshots. */
    public static final class PreviewHandler {
        private final String mode;

        PreviewHandler(String mode) {
            this.mode = mode;
        }

        private int ticks = -1;
        private int shots;
        private boolean launched;

        @SubscribeEvent
        public void onOpen(net.minecraftforge.client.event.GuiOpenEvent event) {
            if (mode.startsWith("inventory")) {
                if (event.gui instanceof net.minecraft.client.gui.GuiMainMenu && ticks < 0) {
                    ticks = 0; // o mundo é criado no próximo tick, com o jogo já inicializado
                }
                return;
            }
            if (event.gui instanceof net.minecraft.client.gui.GuiMainMenu) {
                GuiRedeemCode screen = new GuiRedeemCode();
                screen.applyPreview(mode);
                event.gui = screen;
            }
        }

        /** inventory: abre o inventário, tira foto, clica no livro de missões, tira outra foto e fecha o jogo. */
        @SubscribeEvent
        public void onTick(TickEvent.ClientTickEvent event) {
            Minecraft mc = Minecraft.getMinecraft();
            if (event.phase != TickEvent.Phase.END || ticks < 0) {
                return;
            }
            if (!launched && mc.currentScreen instanceof net.minecraft.client.gui.GuiMainMenu) {
                launched = true;
                // Mundo plano em sobrevivência só para abrir o inventário de verdade.
                net.minecraft.world.WorldSettings ws = new net.minecraft.world.WorldSettings(0L,
                        net.minecraft.world.WorldSettings.GameType.SURVIVAL, false, false,
                        net.minecraft.world.WorldType.FLAT);
                mc.launchIntegratedServer("akashic-preview", "akashic-preview", ws);
                return;
            }
            if (mc.thePlayer == null) {
                return;
            }
            ticks++;
            if (ticks == 60) {
                ClientNetwork.pretendServerReadyForPreview();
                mc.displayGuiScreen(new net.minecraft.client.gui.inventory.GuiInventory(mc.thePlayer));
            } else if (ticks == 100 || ticks == 220) {
                shot(mc);
            } else if (ticks == 120 && mode.equals("inventory-quest")) {
                QuestBook.open();
            } else if (ticks == 240) {
                mc.shutdown();
            }
        }

        private void shot(Minecraft mc) {
            net.minecraft.util.IChatComponent msg = net.minecraft.util.ScreenShotHelper.saveScreenshot(
                    mc.mcDataDir, "preview-" + mode + "-" + (shots++) + ".png",
                    mc.displayWidth, mc.displayHeight, mc.getFramebuffer());
            AkashicRedeemCode.LOG.info("Preview screenshot: " + (msg == null ? "?" : msg.getUnformattedText()));
        }
    }
}
