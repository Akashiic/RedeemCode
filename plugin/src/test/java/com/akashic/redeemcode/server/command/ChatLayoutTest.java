package com.akashic.redeemcode.server.command;

import static org.junit.Assert.assertTrue;

import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import org.junit.Test;

import com.akashic.redeemcode.server.chat.ChatStyle;
import com.akashic.redeemcode.server.storage.RedeemCodeData;

/**
 * Garante que nenhuma linha do painel passa dos 320px do chat e, com {@code -Dchat.preview=arquivo},
 * grava as linhas para gerar a prévia em imagem.
 */
public class ChatLayoutTest {

    private static final long NOW = 1_796_000_000_000L;

    @Test
    public void everyLineFitsTheChat() throws Exception {
        List<List<String>> screens = new ArrayList<List<String>>();
        screens.add(AdminCommand.plain(AdminCommand.helpLines()));

        List<AdminCommand.Line> created = new ArrayList<AdminCommand.Line>();
        AdminCommand.renderCreated("SKYBLOCK2027", "3 dias", Arrays.asList("grupo:skyblock"), 100, created);
        screens.add(AdminCommand.plain(created));

        RedeemCodeData sky = new RedeemCodeData("SKYBLOCK2027", true, 100, 37, NOW - 86_400_000L, NOW + 3 * 86_400_000L,
                Arrays.asList("item:minecraft:diamond:0:3", "command:eco give %player% 50000", "message:&aBoa sorte nas ilhas!"),
                Arrays.asList("grupo:skyblock"));
        RedeemCodeData natal = new RedeemCodeData("NATAL2026", true, -1, 412, NOW, 0L,
                Arrays.asList("command:crate give %player% natal 1"), Collections.<String>emptyList());
        RedeemCodeData old = new RedeemCodeData("BETA", false, 50, 50, NOW, NOW - 1000L,
                Collections.<String>emptyList(), Arrays.asList("mundo:spawn"));

        List<AdminCommand.Line> list = new ArrayList<AdminCommand.Line>();
        AdminCommand.renderList(Arrays.asList(old, natal, sky), 1, NOW, list);
        screens.add(AdminCommand.plain(list));

        List<AdminCommand.Line> panel = new ArrayList<AdminCommand.Line>();
        AdminCommand.renderPanel(sky, NOW, panel);
        screens.add(AdminCommand.plain(panel));

        List<String> player = new ArrayList<String>();
        player.add(ChatStyle.rule("§e§lCÓDIGO RESGATADO"));
        player.add(ChatStyle.center("§7Você resgatou §f§lSKYBLOCK2027"));
        player.add(ChatStyle.center("§b1 item §8" + ChatStyle.DOT + " §d1 bônus"));
        player.add(ChatStyle.rule());
        player.add(ChatStyle.color("&6&lRESGATE &8│ &7&cEsse código só pode ser resgatado em: &fskyblock&c."));
        player.add(ChatStyle.color("&6&lRESGATE &8│ &7&cMuitas tentativas. Aguarde 42s."));
        player.add(ChatStyle.rule("§6§lRESGATAR CÓDIGO"));
        player.add(ChatStyle.center(ChatStyle.color("&7Use &f/resgatar &e<código>")));
        player.add(ChatStyle.center(ChatStyle.color("&8Com o mod AkashicRedeemCode, &7/resgatar &8abre a tela.")));
        player.add(ChatStyle.rule());
        screens.add(player);

        for (List<String> screen : screens) {
            for (String line : screen) {
                int w = ChatStyle.width(line);
                assertTrue("Linha com " + w + "px: " + line, w <= ChatStyle.CHAT_WIDTH);
            }
        }

        String out = System.getProperty("chat.preview");
        if (out != null) {
            Writer w = new OutputStreamWriter(new FileOutputStream(new File(out)), StandardCharsets.UTF_8);
            try {
                for (List<String> screen : screens) {
                    for (String line : screen) {
                        w.write(line);
                        w.write('\n');
                    }
                    w.write("\u0000\n");
                }
            } finally {
                w.close();
            }
        }
    }

    @Test
    public void centersExactly() {
        String text = "§7Você resgatou §f§lSKYBLOCK2027";
        int w = ChatStyle.width(text);
        int pad = ChatStyle.width(ChatStyle.centerPad(w));
        assertTrue(Math.abs((ChatStyle.CHAT_WIDTH - w) / 2 - pad) <= 0);
    }
}
