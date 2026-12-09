package com.akashic.redeemcode.client;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;

import com.akashic.redeemcode.AkashicRedeemCode;

import cpw.mods.fml.common.Loader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiScreen;

/**
 * Abre o livro de missões do BetterQuesting sem depender dele na compilação.
 * Se o jogador já tinha uma tela de missões aberta antes, volta exatamente para ela.
 */
final class QuestBook {

    private static final String HOME = "betterquesting.client.gui2.GuiHome";
    private static final String CANVAS = "betterquesting.api2.client.gui.GuiScreenCanvas";
    private static final String QUEST_LINES = "betterquesting.client.gui2.GuiQuestLines";

    private static boolean resolved;
    private static Field bookmark;
    private static Field parent;
    private static Class<?> canvasClass;
    private static Class<?> questLinesClass;
    private static Constructor<?> questLinesCtor;

    private QuestBook() {
    }

    static boolean available() {
        return Loader.isModLoaded("betterquesting") && resolve();
    }

    static void open() {
        if (!available()) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        try {
            GuiScreen target = resumable();
            if (target == null) {
                target = (GuiScreen) questLinesCtor.newInstance(mc.currentScreen);
            }
            mc.displayGuiScreen(target);
        } catch (Throwable t) {
            AkashicRedeemCode.LOG.warn("Não consegui abrir as missões do BetterQuesting", t);
        }
    }

    /** A última tela de missões, desde que ela pertença à árvore do livro de missões. */
    private static GuiScreen resumable() throws IllegalAccessException {
        Object last = bookmark.get(null);
        if (!canvasClass.isInstance(last)) {
            return null;
        }
        Object root = last;
        for (int guard = 0; guard < 32; guard++) {
            Object up = parent.get(root);
            if (!canvasClass.isInstance(up)) {
                break;
            }
            root = up;
        }
        return questLinesClass.isInstance(root) ? (GuiScreen) last : null;
    }

    private static synchronized boolean resolve() {
        if (resolved) {
            return questLinesCtor != null;
        }
        resolved = true;
        try {
            Class<?> home = Class.forName(HOME);
            canvasClass = Class.forName(CANVAS);
            questLinesClass = Class.forName(QUEST_LINES);
            bookmark = home.getField("bookmark");
            parent = canvasClass.getField("parent");
            questLinesCtor = questLinesClass.getConstructor(GuiScreen.class);
        } catch (Throwable t) {
            questLinesCtor = null;
            AkashicRedeemCode.LOG.warn("BetterQuesting encontrado, mas numa versão que não reconheço; botão de missões desligado", t);
        }
        return questLinesCtor != null;
    }
}
