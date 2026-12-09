package com.akashic.redeemcode.client;

import com.akashic.redeemcode.client.ui.UiAssets;
import com.akashic.redeemcode.client.ui.UiDraw;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.inventory.GuiInventory;
import net.minecraftforge.client.event.GuiScreenEvent;

/** Adiciona um botão com a estrela dourada acima do inventário que abre a tela de resgate. */
public final class InventoryButtonHandler {

    private static final int BUTTON_ID = 0x41524331;

    @SubscribeEvent
    public void onInit(GuiScreenEvent.InitGuiEvent.Post event) {
        if (event.gui instanceof GuiInventory && ClientNetwork.isServerReady()) {
            int x = (event.gui.width + 176) / 2 - 20;
            int y = (event.gui.height - 166) / 2 - 22;
            event.buttonList.add(new StarButton(BUTTON_ID, x, y));
        }
    }

    @SubscribeEvent
    public void onAction(GuiScreenEvent.ActionPerformedEvent.Post event) {
        if (event.gui instanceof GuiInventory && event.button.id == BUTTON_ID) {
            ClientProxy.openScreen();
        }
    }

    private static final class StarButton extends GuiButton {

        StarButton(int id, int x, int y) {
            super(id, x, y, 20, 20, "");
        }

        @Override
        public void drawButton(Minecraft mc, int mouseX, int mouseY) {
            if (!visible) {
                return;
            }
            super.drawButton(mc, mouseX, mouseY);
            // Primeiro quadro do spinner é a estrela dourada.
            UiDraw.texture(UiAssets.SPINNER, xPosition + 2, yPosition + 2, 16, 16, 0f, 0f, 1f / 16f, 1f, 1f);
        }
    }
}
