package com.akashic.redeemcode.client.ui;

import com.akashic.redeemcode.AkashicRedeemCode;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.ITextureObject;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.util.ResourceLocation;

/** Texturas e fontes da interface. Carregadas sob demanda e mantidas pelo TextureManager. */
public final class UiAssets {

    public static final ResourceLocation PANEL = gui("panel_bg");
    public static final ResourceLocation CREST = gui("panel_crest_top");
    public static final ResourceLocation TAB = gui("panel_tab_bottom");
    public static final ResourceLocation CHARACTER = gui("character");
    public static final ResourceLocation TITLE = gui("title");
    public static final ResourceLocation DIVIDER_TITLE = gui("divider_title");
    public static final ResourceLocation DIVIDER_SMALL = gui("divider_small");
    public static final ResourceLocation CLOSE_NORMAL = gui("btn_close_normal");
    public static final ResourceLocation CLOSE_HOVER = gui("btn_close_hover");
    public static final ResourceLocation CLOSE_PRESSED = gui("btn_close_pressed");
    public static final ResourceLocation REDEEM_NORMAL = gui("btn_redeem_normal");
    public static final ResourceLocation REDEEM_HOVER = gui("btn_redeem_hover");
    public static final ResourceLocation REDEEM_PRESSED = gui("btn_redeem_pressed");
    public static final ResourceLocation REDEEM_DISABLED = gui("btn_redeem_disabled");
    public static final ResourceLocation FIELD_NORMAL = gui("field_normal");
    public static final ResourceLocation FIELD_FOCUS = gui("field_focus");
    public static final ResourceLocation FIELD_ERROR = gui("field_error");
    public static final ResourceLocation FIELD_SUCCESS = gui("field_success");
    public static final ResourceLocation ICON_ERROR = gui("icon_error");
    public static final ResourceLocation ICON_SUCCESS = gui("icon_success");
    public static final ResourceLocation SPINNER = gui("spinner");
    public static final ResourceLocation QUEST_BUTTON = gui("btn_quest");
    public static final ResourceLocation INV_REDEEM = gui("btn_inv_redeem");
    public static final ResourceLocation INV_REDEEM_HOVER = gui("btn_inv_redeem_hover");

    public static final ResourceLocation FONT_SANS = font("NotoSans-Regular");
    public static final ResourceLocation FONT_SERIF_BOLD = font("NotoSerifDisplay-Bold");
    public static final ResourceLocation FONT_SERIF = font("NotoSerifDisplay-Regular");

    private UiAssets() {
    }

    private static ResourceLocation gui(String name) {
        return new ResourceLocation(AkashicRedeemCode.MODID, "textures/gui/" + name + ".png");
    }

    private static ResourceLocation font(String name) {
        return new ResourceLocation(AkashicRedeemCode.MODID, "fonts/" + name + ".ttf");
    }

    /** Liga a textura, registrando-a como {@link HdTexture} na primeira vez. */
    public static void bind(ResourceLocation location) {
        TextureManager tm = Minecraft.getMinecraft().getTextureManager();
        ITextureObject tex = tm.getTexture(location);
        if (tex == null) {
            tex = new HdTexture(location);
            tm.loadTexture(location, tex);
        }
        tm.bindTexture(location);
    }
}
