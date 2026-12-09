package com.akashic.redeemcode.server.reward;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutput;
import java.io.DataOutputStream;
import java.lang.reflect.Method;
import java.util.Base64;

import org.bukkit.Bukkit;
import org.bukkit.inventory.ItemStack;

/**
 * Serializa itens com o NBT completo, inclusive tags de mods que o ItemMeta do Bukkit descarta.
 * <p>
 * O Crucible roda o Minecraft com nomes SRG ({@code func_...}), então o acesso é por reflexão com esses
 * nomes. O resultado é o NBT binário do item em Base64, guardado como recompensa {@code itemstack:...}.
 */
public final class NmsItems {

    private static boolean ready;
    private static String failure;
    private static Method asNmsCopy;
    private static Method asCraftMirror;
    private static Method writeToNbt;
    private static Method loadFromNbt;
    private static Method writeCompound;
    private static Method readCompound;
    private static Class<?> nbtCompound;

    private NmsItems() {
    }

    private static synchronized void init() {
        if (ready || failure != null) {
            return;
        }
        try {
            String cb = Bukkit.getServer().getClass().getPackage().getName();
            Class<?> craftStack = Class.forName(cb + ".inventory.CraftItemStack");
            Class<?> nmsStack = Class.forName("net.minecraft.item.ItemStack");
            nbtCompound = Class.forName("net.minecraft.nbt.NBTTagCompound");
            Class<?> streams = Class.forName("net.minecraft.nbt.CompressedStreamTools");
            asNmsCopy = craftStack.getMethod("asNMSCopy", ItemStack.class);
            asCraftMirror = craftStack.getMethod("asCraftMirror", nmsStack);
            writeToNbt = nmsStack.getMethod("func_77955_b", nbtCompound);
            loadFromNbt = nmsStack.getMethod("func_77949_a", nbtCompound);
            writeCompound = streams.getMethod("func_74800_a", nbtCompound, DataOutput.class);
            readCompound = streams.getMethod("func_74794_a", DataInputStream.class);
            ready = true;
        } catch (Exception e) {
            failure = e.toString();
        }
    }

    /** {@code null} se o servidor não for compatível (motivo em {@link #failure()}). */
    public static String encode(ItemStack item) {
        init();
        if (!ready || item == null) {
            return null;
        }
        try {
            Object nms = asNmsCopy.invoke(null, item);
            if (nms == null) {
                return null;
            }
            Object tag = nbtCompound.newInstance();
            writeToNbt.invoke(nms, tag);
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            DataOutputStream out = new DataOutputStream(bytes);
            writeCompound.invoke(null, tag, out);
            out.flush();
            return Base64.getEncoder().encodeToString(bytes.toByteArray());
        } catch (Exception e) {
            failure = e.toString();
            return null;
        }
    }

    /** {@code null} se o texto for inválido ou o item não existir mais (mod removido). */
    public static ItemStack decode(String base64) {
        init();
        if (!ready) {
            return null;
        }
        try {
            byte[] data = Base64.getDecoder().decode(base64.trim());
            Object tag = readCompound.invoke(null, new DataInputStream(new ByteArrayInputStream(data)));
            Object nms = loadFromNbt.invoke(null, tag);
            return nms == null ? null : (ItemStack) asCraftMirror.invoke(null, nms);
        } catch (Exception e) {
            return null;
        }
    }

    public static String failure() {
        init();
        return failure;
    }
}
