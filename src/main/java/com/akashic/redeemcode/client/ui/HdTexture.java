package com.akashic.redeemcode.client.ui;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;

import javax.imageio.ImageIO;

import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.client.renderer.texture.TextureUtil;
import net.minecraft.client.resources.IResourceManager;
import net.minecraft.util.ResourceLocation;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL30;
import org.lwjgl.opengl.GLContext;

/**
 * Textura em alta resolução com filtro linear e mipmaps.
 * <p>
 * O carregador padrão do Minecraft usa filtro "nearest", que deixa arte pintada serrilhada quando é
 * reduzida. Aqui a imagem é enviada com {@code GL_LINEAR_MIPMAP_LINEAR} (quando a placa tem OpenGL 3.0)
 * para ficar lisa em qualquer escala de GUI.
 */
public class HdTexture extends AbstractTexture {

    protected final ResourceLocation location;
    private int width;
    private int height;

    public HdTexture(ResourceLocation location) {
        this.location = location;
    }

    public int getWidth() {
        return width;
    }

    public int getHeight() {
        return height;
    }

    @Override
    public void loadTexture(IResourceManager manager) throws IOException {
        deleteGlTexture();
        InputStream in = null;
        BufferedImage image;
        try {
            in = manager.getResource(location).getInputStream();
            image = ImageIO.read(in);
        } finally {
            if (in != null) {
                in.close();
            }
        }
        upload(getGlTextureId(), image);
        width = image.getWidth();
        height = image.getHeight();
    }

    /** Envia a imagem para a GPU com filtro suave e, se possível, mipmaps. */
    public static void upload(int glId, BufferedImage image) {
        TextureUtil.uploadTextureImageAllocate(glId, image, true, true);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, glId);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL12.GL_CLAMP_TO_EDGE);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
        if (GLContext.getCapabilities().OpenGL30) {
            GL30.glGenerateMipmap(GL11.GL_TEXTURE_2D);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR_MIPMAP_LINEAR);
        } else {
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
        }
    }
}
