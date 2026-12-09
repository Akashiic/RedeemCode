package com.akashic.redeemcode.server;

import java.io.File;
import java.util.EnumMap;
import java.util.Map;

import com.akashic.redeemcode.common.RedeemStatus;

import net.minecraftforge.common.config.Configuration;

/** Configuração do lado servidor ({@code config/akashicredeemcode.cfg}). */
public final class RedeemConfig {

    public String databaseType = "sqlite";
    public String sqliteFile = "akashicredeemcode.db";
    public String mysqlHost = "localhost";
    public int mysqlPort = 3306;
    public String mysqlDatabase = "minecraft";
    public String mysqlUser = "root";
    public String mysqlPassword = "";
    public String mysqlParams = "useSSL=false&characterEncoding=utf8";
    public String tablePrefix = "arc_";

    public int maxFailures = 5;
    public int failureWindowSeconds = 60;
    public int cooldownSeconds = 120;
    public int requestIntervalMillis = 750;

    public String chatPrefix = "&6[Resgate] &r";
    public String messageReloaded = "&aConfiguração recarregada.";
    public String messageInventoryFull = "&eSeu inventário estava cheio. Alguns itens foram jogados no chão.";
    public String messagePendingDelivered = "&aVocê recebeu recompensas pendentes de códigos resgatados.";
    public final Map<RedeemStatus, String> statusMessages = new EnumMap<RedeemStatus, String>(RedeemStatus.class);

    private Configuration config;

    public void load(File file) {
        config = new Configuration(file);
        config.load();
        read();
        if (config.hasChanged()) {
            config.save();
        }
    }

    public void reload() {
        if (config != null) {
            config.load();
            read();
        }
    }

    private void read() {
        String db = "database";
        databaseType = config.getString("type", db, databaseType, "sqlite ou mysql. Use mysql para compartilhar códigos entre vários servidores.");
        sqliteFile = config.getString("sqliteFile", db, sqliteFile, "Arquivo SQLite, relativo à pasta config/.");
        mysqlHost = config.getString("mysqlHost", db, mysqlHost, "");
        mysqlPort = config.getInt("mysqlPort", db, mysqlPort, 1, 65535, "");
        mysqlDatabase = config.getString("mysqlDatabase", db, mysqlDatabase, "");
        mysqlUser = config.getString("mysqlUser", db, mysqlUser, "");
        mysqlPassword = config.getString("mysqlPassword", db, mysqlPassword, "");
        mysqlParams = config.getString("mysqlParams", db, mysqlParams, "Parâmetros extras da URL JDBC.");
        tablePrefix = config.getString("tablePrefix", db, tablePrefix, "Prefixo das tabelas.");

        String rl = "ratelimit";
        maxFailures = config.getInt("maxFailures", rl, maxFailures, 1, 1000, "Erros seguidos permitidos dentro da janela antes do bloqueio.");
        failureWindowSeconds = config.getInt("failureWindowSeconds", rl, failureWindowSeconds, 1, 86400, "Janela de contagem de erros (segundos).");
        cooldownSeconds = config.getInt("cooldownSeconds", rl, cooldownSeconds, 1, 86400, "Tempo de bloqueio após estourar o limite (segundos).");
        requestIntervalMillis = config.getInt("requestIntervalMillis", rl, requestIntervalMillis, 0, 60000, "Intervalo mínimo entre duas tentativas do mesmo jogador (ms).");

        String msg = "messages";
        config.setCategoryComment(msg, "Mensagens. Use & para cores. {code} = código, {seconds} = segundos restantes.");
        chatPrefix = config.getString("prefix", msg, chatPrefix, "Prefixo das mensagens no chat.");
        messageReloaded = config.getString("reloaded", msg, messageReloaded, "");
        messageInventoryFull = config.getString("inventoryFull", msg, messageInventoryFull, "");
        messagePendingDelivered = config.getString("pendingDelivered", msg, messagePendingDelivered, "");
        statusMessages.put(RedeemStatus.SUCCESS, config.getString("redeemed", msg, "&aCódigo resgatado com sucesso!", ""));
        statusMessages.put(RedeemStatus.INVALID_CODE, config.getString("invalidCode", msg, "&cCódigo inválido.", ""));
        statusMessages.put(RedeemStatus.DISABLED, config.getString("disabled", msg, "&cEsse código está desativado.", ""));
        statusMessages.put(RedeemStatus.EXPIRED, config.getString("expired", msg, "&cEsse código expirou.", ""));
        statusMessages.put(RedeemStatus.NO_USES_LEFT, config.getString("noUsesLeft", msg, "&cEsse código não tem mais usos disponíveis.", ""));
        statusMessages.put(RedeemStatus.ALREADY_USED, config.getString("alreadyUsed", msg, "&cVocê já resgatou esse código.", ""));
        statusMessages.put(RedeemStatus.RATE_LIMITED, config.getString("rateLimited", msg, "&cMuitas tentativas. Aguarde {seconds}s.", ""));
        statusMessages.put(RedeemStatus.BUSY, config.getString("busy", msg, "&eAguarde, seu resgate anterior ainda está sendo processado.", ""));
        statusMessages.put(RedeemStatus.ERROR, config.getString("error", msg, "&cErro interno ao resgatar. Avise a equipe.", ""));
        if (config.hasChanged()) {
            config.save();
        }
    }

    public String message(RedeemStatus status) {
        String m = statusMessages.get(status);
        return m == null ? status.name() : m;
    }

    /** Converte & em § (códigos de cor do Minecraft). */
    public static String color(String text) {
        if (text == null) {
            return "";
        }
        char[] chars = text.toCharArray();
        for (int i = 0; i < chars.length - 1; i++) {
            if (chars[i] == '&' && "0123456789abcdefklmnorABCDEFKLMNOR".indexOf(chars[i + 1]) >= 0) {
                chars[i] = '§';
            }
        }
        return new String(chars);
    }
}
