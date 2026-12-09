package com.akashic.redeemcode.server.command;

import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import com.akashic.redeemcode.server.RedeemConfig;

/**
 * Mensagens de chat do painel de administração, com partes clicáveis para jogadores.
 * <p>
 * O Bukkit 1.7.10 não tem API de chat em JSON, então as linhas clicáveis vão pelo {@code minecraft:tellraw}.
 * O console recebe o texto puro.
 */
final class Chat {

    private Chat() {
    }

    static void send(CommandSender to, String text) {
        to.sendMessage(RedeemConfig.color(text));
    }

    /** Começa uma linha com partes clicáveis. */
    static Line line() {
        return new Line();
    }

    static final class Line {
        private final StringBuilder json = new StringBuilder("{\"text\":\"\",\"extra\":[");
        private final StringBuilder plain = new StringBuilder();
        private boolean first = true;

        Line text(String text) {
            return part(text, null, null, null);
        }

        /** Clique coloca o comando na barra do chat (para completar e enviar). */
        Line suggest(String text, String command, String hover) {
            return part(text, "suggest_command", command, hover);
        }

        /** Clique executa o comando. */
        Line run(String text, String command, String hover) {
            return part(text, "run_command", command, hover);
        }

        private Line part(String text, String action, String command, String hover) {
            String colored = RedeemConfig.color(text);
            plain.append(colored);
            if (!first) {
                json.append(',');
            }
            first = false;
            json.append("{\"text\":\"").append(esc(colored)).append('"');
            if (action != null) {
                json.append(",\"clickEvent\":{\"action\":\"").append(action).append("\",\"value\":\"").append(esc(command)).append("\"}");
            }
            if (hover != null) {
                json.append(",\"hoverEvent\":{\"action\":\"show_text\",\"value\":\"").append(esc(RedeemConfig.color(hover))).append("\"}");
            }
            json.append('}');
            return this;
        }

        void send(CommandSender to) {
            if (to instanceof Player) {
                String payload = json.toString() + "]}";
                Bukkit.dispatchCommand(Bukkit.getConsoleSender(), "minecraft:tellraw " + to.getName() + " " + payload);
            } else {
                to.sendMessage(plain.toString());
            }
        }

        static String esc(String s) {
            StringBuilder sb = new StringBuilder(s.length() + 8);
            for (int i = 0; i < s.length(); i++) {
                char c = s.charAt(i);
                if (c == '"' || c == '\\') {
                    sb.append('\\').append(c);
                } else if (c == '\n') {
                    sb.append("\\n");
                } else if (c < 0x20) {
                    sb.append(String.format("\\u%04x", (int) c));
                } else {
                    sb.append(c);
                }
            }
            return sb.toString();
        }
    }
}
