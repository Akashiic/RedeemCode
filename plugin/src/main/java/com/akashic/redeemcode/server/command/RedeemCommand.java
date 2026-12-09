package com.akashic.redeemcode.server.command;

import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import com.akashic.redeemcode.server.AkashicRedeemPlugin;
import com.akashic.redeemcode.server.RedeemConfig;
import com.akashic.redeemcode.server.chat.ChatStyle;

/**
 * {@code /resgatar} abre a tela (com o mod); {@code /resgatar <código>} resgata direto e funciona sem o mod.
 */
public final class RedeemCommand implements CommandExecutor {

    private final AkashicRedeemPlugin plugin;

    public RedeemCommand(AkashicRedeemPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player)) {
            sender.sendMessage("Só jogadores podem resgatar códigos.");
            return true;
        }
        Player player = (Player) sender;
        RedeemConfig cfg = plugin.settings();
        if (args.length == 0) {
            if (plugin.bridge().hasMod(player)) {
                plugin.bridge().openScreen(player);
            } else {
                player.sendMessage(ChatStyle.rule("\u00a76\u00a7lRESGATAR CÓDIGO"));
                player.sendMessage(ChatStyle.center(RedeemConfig.color(cfg.messageUsage)));
                player.sendMessage(ChatStyle.center(RedeemConfig.color(cfg.messageUsageHint)));
                player.sendMessage(ChatStyle.rule());
            }
            return true;
        }
        if (plugin.service() == null) {
            return true;
        }
        plugin.service().redeem(player, args[0]);
        return true;
    }
}
