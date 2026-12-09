package com.akashic.redeemcode.client;

import com.akashic.redeemcode.client.ui.UiAssets;
import com.akashic.redeemcode.client.ui.UiDraw;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.inventory.GuiInventory;
import net.minecraftforge.client.event.GuiScreenEvent;

/**
 * Coluna de botões acima do canto direito do inventário: a estrela dourada abre a tela de resgate,
 * e logo abaixo dela, centralizado, fica o livro de missões do BetterQuesting.
 */
public final class InventoryButtonHandler {

    private static final int REDEEM_ID = 0x41524331;
    private static final int QUEST_ID = 0x41524332;
    private static final int REDEEM_SIZE = 20;
    private static final int QUEST_SIZE = 16;
    private static final int GAP = 2;

    private final boolean redeem;
    private final boolean quests;

    InventoryButtonHandler(boolean redeem, boolean quests) {
        this.redeem = redeem;
        this.quests = quests;
    }

    @SubscribeEvent
    public void onInit(GuiScreenEvent.InitGuiEvent.Post event) {
        if (!(event.gui instanceof GuiInventory)) {
            return;
        }
        boolean showRedeem = redeem && ClientNetwork.isServerReady();
        int right = (event.gui.width + 176) / 2;
        int top = (event.gui.height - 166) / 2;
        int column = right - 4 - REDEEM_SIZE;
        // Monta de baixo para cima: o último botão fica a 2px do topo do inventário.
        int y = top - GAP;
        if (quests) {
            y -= QUEST_SIZE;
            event.buttonList.add(new QuestButton(QUEST_ID, column + (REDEEM_SIZE - QUEST_SIZE) / 2, y));
            y -= GAP;
        }
        if (showRedeem) {
            y -= REDEEM_SIZE;
            event.buttonList.add(new StarButton(REDEEM_ID, column, y));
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

    private static final class StarButton extends GuiButton {

        StarButton(int id, int x, int y) {
            super(id, x, y, REDEEM_SIZE, REDEEM_SIZE, "");
        }

        @Override
        public void drawButton(Minecraft mc, int mouseX, int mouseY) {
            if (!visible) {
                return;
            }
            super.drawButton(mc, mouseX, mouseY);
            // Primeiro quadro do spinner é a estrela dourada.
            UiDraw.texture(UiAssets.SPINNER, xPosition + 2, yPosition + 2, 16, 16, 0f, 0f, 1f / 16f, 1f, 1f);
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
