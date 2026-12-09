package com.akashic.redeemcode.server;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.plugin.messaging.PluginMessageListener;

import com.akashic.redeemcode.common.RedeemProtocol;
import com.akashic.redeemcode.common.RedeemStatus;

/**
 * Ponte entre o plugin e o mod do cliente.
 * <p>
 * O mod manda {@code HELLO} ao entrar; a partir daí o jogador conta como "com mod" e recebe a tela.
 * Mensagens chegam pela thread de rede no Crucible, então tudo é repassado para a thread principal.
 */
public final class ClientBridge implements PluginMessageListener, Listener {

    private final AkashicRedeemPlugin plugin;
    /** Jogadores que confirmaram ter o mod. Só acessado na thread principal. */
    private final Set<UUID> modded = new HashSet<UUID>();
    private RedeemService service;

    ClientBridge(AkashicRedeemPlugin plugin) {
        this.plugin = plugin;
    }

    void attach(RedeemService service) {
        this.service = service;
    }

    public boolean hasMod(Player player) {
        return modded.contains(player.getUniqueId());
    }

    public void openScreen(Player player) {
        send(player, RedeemProtocol.open());
    }

    public void sendResult(Player player, RedeemStatus status, String message) {
        if (hasMod(player)) {
            send(player, RedeemProtocol.result(status, message));
        }
    }

    private void send(Player player, byte[] data) {
        if (player.isOnline()) {
            player.sendPluginMessage(plugin, RedeemProtocol.CHANNEL, data);
        }
    }

    @Override
    public void onPluginMessageReceived(String channel, final Player player, byte[] data) {
        if (!RedeemProtocol.CHANNEL.equals(channel)) {
            return;
        }
        final RedeemProtocol.Message msg = RedeemProtocol.read(data);
        if (msg == null) {
            return;
        }
        plugin.sync(new Runnable() {
            @Override
            public void run() {
                handle(player, msg);
            }
        });
    }

    private void handle(Player player, RedeemProtocol.Message msg) {
        if (!player.isOnline()) {
            return;
        }
        switch (msg.type) {
            case RedeemProtocol.HELLO:
                if (modded.add(player.getUniqueId())) {
                    send(player, RedeemProtocol.welcome());
                }
                break;
            case RedeemProtocol.REDEEM:
                // Um REDEEM também prova que o mod está lá (caso o HELLO tenha se perdido).
                modded.add(player.getUniqueId());
                if (!player.hasPermission("akashicredeemcode.use")) {
                    sendResult(player, RedeemStatus.ERROR, RedeemConfig.color(plugin.settings().messageNoPermission));
                    return;
                }
                if (service != null) {
                    service.redeem(player, msg.text);
                }
                break;
            default:
                // Tipos que só o servidor manda são ignorados.
                break;
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onJoin(PlayerJoinEvent event) {
        if (service != null) {
            service.deliverPending(event.getPlayer());
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onQuit(PlayerQuitEvent event) {
        UUID id = event.getPlayer().getUniqueId();
        modded.remove(id);
        if (service != null) {
            service.forget(id);
        }
    }
}
