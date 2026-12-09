package com.akashic.redeemcode.server;

import java.util.EnumMap;
import java.util.Map;

import org.bukkit.configuration.ConfigurationSection;

import com.akashic.redeemcode.common.RedeemStatus;

/** Configuração do plugin ({@code plugins/AkashicRedeemCode/config.yml}). */
public final class RedeemConfig {

    public String databaseType = "sqlite";
    public String sqliteFile = "codigos.db";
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

    public String chatPrefix = "&6&lRESGATE &8\u2502 &7";
    public String messageReloaded = "&aConfiguração recarregada.";
    public String messageInventoryFull = "&eSeu inventário estava cheio. Alguns itens foram jogados no chão.";
    public String messagePendingDelivered = "&aVocê recebeu recompensas pendentes de códigos resgatados.";
    public String messageUsage = "&7Use &f/resgatar &e<código>";
    public String messageUsageHint = "&8Com o mod AkashicRedeemCode, &7/resgatar &8abre a tela.";
    public boolean successCard = true;
    public String messageNoPermission = "&cVocê não tem permissão para isso.";
    public final Map<RedeemStatus, String> statusMessages = new EnumMap<RedeemStatus, String>(RedeemStatus.class);

    public RedeemConfig() {
        statusMessages.put(RedeemStatus.SUCCESS, "&aCódigo resgatado com sucesso!");
        statusMessages.put(RedeemStatus.INVALID_CODE, "&cCódigo inválido.");
        statusMessages.put(RedeemStatus.DISABLED, "&cEsse código está desativado.");
        statusMessages.put(RedeemStatus.EXPIRED, "&cEsse código expirou.");
        statusMessages.put(RedeemStatus.NO_USES_LEFT, "&cEsse código não tem mais usos disponíveis.");
        statusMessages.put(RedeemStatus.ALREADY_USED, "&cVocê já resgatou esse código.");
        statusMessages.put(RedeemStatus.RATE_LIMITED, "&cMuitas tentativas. Aguarde {seconds}s.");
        statusMessages.put(RedeemStatus.BUSY, "&eAguarde, seu resgate anterior ainda está sendo processado.");
        statusMessages.put(RedeemStatus.ERROR, "&cErro interno ao resgatar. Avise a equipe.");
        statusMessages.put(RedeemStatus.WRONG_WORLD, "&cEsse código só pode ser resgatado em: &f{worlds}&c.");
    }

    /** Lê o config.yml. Chaves ausentes mantêm o padrão. */
    public void read(ConfigurationSection root) {
        ConfigurationSection db = section(root, "banco");
        databaseType = db.getString("tipo", databaseType);
        sqliteFile = db.getString("arquivoSqlite", sqliteFile);
        tablePrefix = db.getString("prefixoTabelas", tablePrefix);
        ConfigurationSection my = section(db, "mysql");
        mysqlHost = my.getString("host", mysqlHost);
        mysqlPort = clamp(my.getInt("porta", mysqlPort), 1, 65535);
        mysqlDatabase = my.getString("database", mysqlDatabase);
        mysqlUser = my.getString("usuario", mysqlUser);
        mysqlPassword = my.getString("senha", mysqlPassword);
        mysqlParams = my.getString("parametros", mysqlParams);

        ConfigurationSection rl = section(root, "limite");
        maxFailures = clamp(rl.getInt("errosMaximos", maxFailures), 1, 1000);
        failureWindowSeconds = clamp(rl.getInt("janelaErrosSegundos", failureWindowSeconds), 1, 86400);
        cooldownSeconds = clamp(rl.getInt("bloqueioSegundos", cooldownSeconds), 1, 86400);
        requestIntervalMillis = clamp(rl.getInt("intervaloMinimoMs", requestIntervalMillis), 0, 60000);

        ConfigurationSection msg = section(root, "mensagens");
        chatPrefix = msg.getString("prefixo", chatPrefix);
        messageReloaded = msg.getString("recarregado", messageReloaded);
        messageInventoryFull = msg.getString("inventarioCheio", messageInventoryFull);
        messagePendingDelivered = msg.getString("pendentesEntregues", messagePendingDelivered);
        messageUsage = msg.getString("uso", messageUsage);
        messageUsageHint = msg.getString("usoDica", messageUsageHint);
        successCard = msg.getBoolean("cartaoDeSucesso", successCard);
        messageNoPermission = msg.getString("semPermissao", messageNoPermission);
        status(msg, "sucesso", RedeemStatus.SUCCESS);
        status(msg, "codigoInvalido", RedeemStatus.INVALID_CODE);
        status(msg, "desativado", RedeemStatus.DISABLED);
        status(msg, "expirado", RedeemStatus.EXPIRED);
        status(msg, "semUsos", RedeemStatus.NO_USES_LEFT);
        status(msg, "jaResgatado", RedeemStatus.ALREADY_USED);
        status(msg, "muitasTentativas", RedeemStatus.RATE_LIMITED);
        status(msg, "ocupado", RedeemStatus.BUSY);
        status(msg, "erro", RedeemStatus.ERROR);
        status(msg, "mundoErrado", RedeemStatus.WRONG_WORLD);
    }

    private void status(ConfigurationSection msg, String key, RedeemStatus status) {
        statusMessages.put(status, msg.getString(key, statusMessages.get(status)));
    }

    private static ConfigurationSection section(ConfigurationSection parent, String name) {
        ConfigurationSection s = parent.getConfigurationSection(name);
        return s != null ? s : parent.createSection(name);
    }

    private static int clamp(int v, int min, int max) {
        return Math.max(min, Math.min(max, v));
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
