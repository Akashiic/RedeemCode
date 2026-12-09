package com.akashic.redeemcode.server.command;

import java.util.Arrays;
import java.util.List;

import com.akashic.redeemcode.common.network.PacketOpenScreen;
import com.akashic.redeemcode.common.network.RedeemNetwork;
import com.akashic.redeemcode.server.RedeemServer;

import net.minecraft.command.CommandBase;
import net.minecraft.command.ICommandSender;
import net.minecraft.command.WrongUsageException;
import net.minecraft.entity.player.EntityPlayerMP;

/** {@code /resgatar} abre a tela; {@code /resgatar <código>} resgata direto (funciona sem o mod no cliente). */
public final class CommandRedeem extends CommandBase {

    @Override
    public String getCommandName() {
        return "resgatar";
    }

    @Override
    public List getCommandAliases() {
        return Arrays.asList("redeem", "codigo");
    }

    @Override
    public String getCommandUsage(ICommandSender sender) {
        return "/resgatar [código]";
    }

    @Override
    public int getRequiredPermissionLevel() {
        return 0;
    }

    @Override
    public boolean canCommandSenderUseCommand(ICommandSender sender) {
        return sender instanceof EntityPlayerMP;
    }

    @Override
    public void processCommand(ICommandSender sender, String[] args) {
        if (!(sender instanceof EntityPlayerMP)) {
            throw new WrongUsageException("Só jogadores podem resgatar códigos.");
        }
        EntityPlayerMP player = (EntityPlayerMP) sender;
        if (args.length == 0) {
            RedeemNetwork.sendTo(player, new PacketOpenScreen());
            return;
        }
        RedeemServer.get().getService().redeem(player, args[0]);
    }
}
