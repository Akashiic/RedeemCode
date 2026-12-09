package com.akashic.redeemcode.server;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.logging.Level;

import org.bukkit.Bukkit;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

import com.akashic.redeemcode.common.RedeemProtocol;
import com.akashic.redeemcode.server.command.AdminCommand;
import com.akashic.redeemcode.server.command.RedeemCommand;
import com.akashic.redeemcode.server.command.RewardEditor;
import com.akashic.redeemcode.server.storage.SqlRedeemRepository;
import com.akashic.redeemcode.server.world.ConfigWorldGroups;
import com.akashic.redeemcode.server.world.WorldGroups;

/**
 * Plugin Bukkit do AkashicRedeemCode (Crucible 1.7.10).
 * <p>
 * Guarda os códigos, aplica as regras e entrega as recompensas. Conversa com o mod do cliente pelo canal
 * {@value RedeemProtocol#CHANNEL}; quem não tem o mod usa {@code /resgatar <código>} no chat.
 */
public final class AkashicRedeemPlugin extends JavaPlugin {

    private static AkashicRedeemPlugin instance;

    private final RedeemConfig settings = new RedeemConfig();
    private final ConfigWorldGroups configGroups = new ConfigWorldGroups();
    private final WorldGroups worldGroups = new WorldGroups();
    private RedeemService service;
    private ClientBridge bridge;
    private RewardEditor editor;

    public static AkashicRedeemPlugin get() {
        return instance;
    }

    @Override
    public void onEnable() {
        instance = this;
        saveDefaultConfig();
        reloadSettings();
        worldGroups.add(configGroups);
        hookWorldGroupPlugins();

        bridge = new ClientBridge(this);
        SqlRedeemRepository repository = new SqlRedeemRepository(settings, getDataFolder());
        service = new RedeemService(this, settings, repository, bridge);
        service.start();
        bridge.attach(service);

        getServer().getMessenger().registerOutgoingPluginChannel(this, RedeemProtocol.CHANNEL);
        getServer().getMessenger().registerIncomingPluginChannel(this, RedeemProtocol.CHANNEL, bridge);
        getServer().getPluginManager().registerEvents(bridge, this);

        RedeemCommand redeem = new RedeemCommand(this);
        getCommand("resgatar").setExecutor(redeem);
        editor = new RewardEditor(this);
        getServer().getPluginManager().registerEvents(editor, this);
        AdminCommand admin = new AdminCommand(this, editor);
        getCommand("aredeem").setExecutor(admin);
        getCommand("aredeem").setTabCompleter(admin);
    }

    @Override
    public void onDisable() {
        getServer().getMessenger().unregisterIncomingPluginChannel(this);
        getServer().getMessenger().unregisterOutgoingPluginChannel(this);
        if (editor != null) {
            editor.closeAll();
            editor = null;
        }
        if (service != null) {
            service.stop();
            service = null;
        }
        instance = null;
    }

    /** Relê o config.yml. */
    public void reloadSettings() {
        YamlConfiguration yml = new YamlConfiguration();
        try {
            // Sempre UTF-8: o leitor padrão do Bukkit 1.7.10 usa o charset do sistema e estraga acentos no Windows.
            File file = new File(getDataFolder(), "config.yml");
            yml.loadFromString(new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8));
            InputStream def = getResource("config.yml");
            if (def != null) {
                YamlConfiguration defaults = new YamlConfiguration();
                defaults.loadFromString(new String(readAll(def), StandardCharsets.UTF_8));
                yml.setDefaults(defaults);
            }
        } catch (Exception e) {
            warn("config.yml inválido; usando os valores padrão até corrigir", e);
        }
        settings.read(yml);
        configGroups.read(yml);
    }

    private static byte[] readAll(InputStream in) throws IOException {
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[4096];
            int n;
            while ((n = in.read(buf)) > 0) {
                out.write(buf, 0, n);
            }
            return out.toByteArray();
        } finally {
            in.close();
        }
    }

    /** Integrações opcionais com plugins de grupos de mundo. */
    private void hookWorldGroupPlugins() {
        // MirrorProgress: ver world/MirrorProgressHook (aguardando a API do plugin).
    }

    public WorldGroups worldGroups() {
        return worldGroups;
    }

    public RedeemConfig settings() {
        return settings;
    }

    public RedeemService service() {
        return service;
    }

    public ClientBridge bridge() {
        return bridge;
    }

    /** Roda na thread principal: agora, se já estiver nela, ou no próximo tick. */
    public void sync(Runnable task) {
        if (Bukkit.isPrimaryThread()) {
            task.run();
        } else if (isEnabled()) {
            getServer().getScheduler().runTask(this, task);
        }
    }

    public void warn(String message, Throwable t) {
        getLogger().log(Level.WARNING, message, t);
    }
}
