package com.akashic.redeemcode.client;

import com.akashic.redeemcode.client.ui.UiAssets;
import com.akashic.redeemcode.client.ui.UiDraw;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.relauncher.ReflectionHelper;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.client.gui.inventory.GuiInventory;
import net.minecraftforge.client.event.GuiScreenEvent;

/**
 * Coluna de botões na lateral esquerda do inventário, no mesmo lugar do modpack antigo:
 * em cima a estrela dourada (resgate), embaixo e centralizado o livro de missões do BetterQuesting.
 */
public final class InventoryButtonHandler {

    /*
     * Mesmos ids dos botões do modpack antigo, de propósito: o port do FTB Library procura 52334
     * (missões) e 987654 (resgate) para começar a coluna dos botões do FTB Chunks logo abaixo deles.
     * Com outros ids, os botões do FTB caem em guiLeft-20 e ficam por cima dos nossos.
     */
    private static final int REDEEM_ID = 987654;
    private static final int QUEST_ID = 52334;
    private static final int REDEEM_SIZE = 18;
    private static final int QUEST_SIZE = 16;
    /** Espaço entre o botão de resgate e o livro de missões, igual ao modpack antigo. */
    private static final int GAP = 5;

    private final boolean redeem;
    private final boolean quests;
    private final int offsetX;
    private final int offsetY;

    InventoryButtonHandler(boolean redeem, boolean quests, int offsetX, int offsetY) {
        this.redeem = redeem;
        this.quests = quests;
        this.offsetX = offsetX;
        this.offsetY = offsetY;
    }

    @SubscribeEvent
    public void onInit(GuiScreenEvent.InitGuiEvent.Post event) {
        if (!(event.gui instanceof GuiInventory)) {
            return;
        }
        GuiContainer gui = (GuiContainer) event.gui;
        // guiLeft já considera o deslocamento quando há efeitos de poção na tela.
        int x = guiLeft(gui) + offsetX;
        int y = guiTop(gui) + offsetY;
        if (redeem && ClientNetwork.isServerReady()) {
            event.buttonList.add(new RedeemButton(REDEEM_ID, x, y));
            y += REDEEM_SIZE + GAP;
        }
        if (quests) {
            event.buttonList.add(new QuestButton(QUEST_ID, x + (REDEEM_SIZE - QUEST_SIZE) / 2, y));
        }
    }

    @SubscribeEvent
    public void onAction(GuiScreenEvent.ActionPerformedEvent.Post event) {
        if (!(event.gui instanceof GuiInventory)) {
            return;
        }
        if (event.button.id == REDEEM_ID) {
            ClientProxy.openScreen();
        } else if (event.button.id == QUEST_ID) {
            QuestBook.open();
        }
    }

    private static int guiLeft(GuiContainer gui) {
        try {
            return ReflectionHelper.<Integer, GuiContainer>getPrivateValue(GuiContainer.class, gui, "guiLeft", "field_147003_i");
        } catch (Throwable t) {
            return (gui.width - 176) / 2;
        }
    }

    private static int guiTop(GuiContainer gui) {
        try {
            return ReflectionHelper.<Integer, GuiContainer>getPrivateValue(GuiContainer.class, gui, "guiTop", "field_147009_r");
        } catch (Throwable t) {
            return (gui.height - 166) / 2;
        }
    }

    /** Nome do botão à esquerda dele, só enquanto o mouse está em cima. */
    private static void drawLabel(Minecraft mc, GuiButton b, String text) {
        FontRenderer font = mc.fontRenderer;
        int x = b.xPosition - 4 - font.getStringWidth(text);
        int y = b.yPosition + (b.height - 8) / 2;
        font.drawStringWithShadow(text, x, y, 0xFFE9C46A);
    }

    private static boolean over(GuiButton b, int mouseX, int mouseY) {
        return mouseX >= b.xPosition && mouseY >= b.yPosition
                && mouseX < b.xPosition + b.width && mouseY < b.yPosition + b.height;
    }

    /** Ladrilho escuro com moldura dourada e a estrela do resgate (textura HD, filtro suave). */
    private static final class RedeemButton extends GuiButton {

        RedeemButton(int id, int x, int y) {
            super(id, x, y, REDEEM_SIZE, REDEEM_SIZE, "");
        }

        @Override
        public void drawButton(Minecraft mc, int mouseX, int mouseY) {
            if (!visible) {
                return;
            }
            field_146123_n = over(this, mouseX, mouseY);
            UiDraw.texture(field_146123_n ? UiAssets.INV_REDEEM_HOVER : UiAssets.INV_REDEEM,
                    xPosition, yPosition, REDEEM_SIZE, REDEEM_SIZE, 1f);
            if (field_146123_n) {
                drawLabel(mc, this, "Resgatar código");
            }
        }
    }

    private static final class QuestButton extends GuiButton {

        QuestButton(int id, int x, int y) {
            super(id, x, y, QUEST_SIZE, QUEST_SIZE, "");
        }

        @Override
        public void drawButton(Minecraft mc, int mouseX, int mouseY) {
            if (!visible) {
                return;
            }
            field_146123_n = over(this, mouseX, mouseY);
            float a = field_146123_n ? 1f : 0.88f;
            // Ao passar o mouse o livro "sobe" 1px, como se fosse puxado da estante.
            int lift = field_146123_n ? -1 : 0;
            // Pixel art: carrega pelo gerenciador do vanilla (filtro nearest), sem o filtro suave das texturas HD.
            mc.getTextureManager().bindTexture(UiAssets.QUEST_BUTTON);
            UiDraw.quad(xPosition, yPosition + lift, QUEST_SIZE, QUEST_SIZE, 0f, 0f, 1f, 1f, 1f, 1f, 1f, a);
            if (field_146123_n) {
                drawLabel(mc, this, "Missões");
            }
        }
    }
}
