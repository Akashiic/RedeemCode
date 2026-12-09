package com.akashic.redeemcode.server.storage;

import java.io.File;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import com.akashic.redeemcode.common.RedeemStatus;
import com.akashic.redeemcode.server.RedeemConfig;

/**
 * Persistência em SQLite ou MySQL via JDBC.
 * <p>
 * Não é thread-safe: todo acesso passa pelo executor de uma thread só do {@code RedeemService},
 * o que também serializa os resgates e elimina corrida entre "checar" e "gastar" um uso.
 * O Crucible já traz os drivers {@code org.sqlite.JDBC} e {@code com.mysql.jdbc.Driver}.
 */
public final class SqlRedeemRepository {

    private static final String REWARD_SEPARATOR = "\n";

    private final boolean mysql;
    private final String url;
    private final String user;
    private final String password;
    private final String codes;
    private final String redemptions;
    private final String pending;
    private Connection connection;

    public SqlRedeemRepository(RedeemConfig cfg, File configDir) {
        this.mysql = "mysql".equalsIgnoreCase(cfg.databaseType.trim());
        String prefix = cfg.tablePrefix.replaceAll("[^A-Za-z0-9_]", "");
        this.codes = prefix + "codes";
        this.redemptions = prefix + "redemptions";
        this.pending = prefix + "pending_rewards";
        if (mysql) {
            this.url = "jdbc:mysql://" + cfg.mysqlHost + ":" + cfg.mysqlPort + "/" + cfg.mysqlDatabase
                    + (cfg.mysqlParams.isEmpty() ? "" : "?" + cfg.mysqlParams);
            this.user = cfg.mysqlUser;
            this.password = cfg.mysqlPassword;
        } else {
            File file = new File(cfg.sqliteFile);
            if (!file.isAbsolute()) {
                file = new File(configDir, cfg.sqliteFile);
            }
            this.url = "jdbc:sqlite:" + file.getAbsolutePath();
            this.user = null;
            this.password = null;
        }
    }

    public String describe() {
        return mysql ? "MySQL" : "SQLite";
    }

    // ------------------------------------------------------------------ conexão

    public void open() throws SQLException {
        loadDriver();
        connection();
        createTables();
    }

    public void close() {
        if (connection != null) {
            try {
                connection.close();
            } catch (SQLException ignored) {
                // desligando
            }
            connection = null;
        }
    }

    private void loadDriver() throws SQLException {
        String driver = mysql ? "com.mysql.jdbc.Driver" : "org.sqlite.JDBC";
        try {
            Class.forName(driver);
        } catch (ClassNotFoundException e) {
            throw new SQLException("Driver JDBC não encontrado: " + driver
                    + ". Instale o driver na pasta lib/ do servidor ou troque o tipo de banco.", e);
        }
    }

    private Connection connection() throws SQLException {
        if (connection != null) {
            boolean valid;
            try {
                valid = !connection.isClosed() && (!mysql || connection.isValid(2));
            } catch (SQLException e) {
                valid = false;
            }
            if (valid) {
                return connection;
            }
            close();
        }
        connection = user == null ? DriverManager.getConnection(url) : DriverManager.getConnection(url, user, password);
        connection.setAutoCommit(true);
        if (!mysql) {
            Statement st = connection.createStatement();
            try {
                st.execute("PRAGMA journal_mode=WAL");
                st.execute("PRAGMA foreign_keys=ON");
            } finally {
                st.close();
            }
        }
        return connection;
    }

    private void createTables() throws SQLException {
        String autoId = mysql ? "INT NOT NULL AUTO_INCREMENT PRIMARY KEY" : "INTEGER PRIMARY KEY AUTOINCREMENT";
        String engine = mysql ? " ENGINE=InnoDB DEFAULT CHARSET=utf8mb4" : "";
        // TEXT do MySQL para em 64 KB: um baú cheio de itens com NBT de mod passa disso e seria cortado.
        String bigText = mysql ? "MEDIUMTEXT" : "TEXT";
        Statement st = connection().createStatement();
        try {
            st.executeUpdate("CREATE TABLE IF NOT EXISTS " + codes + " ("
                    + "code VARCHAR(32) NOT NULL PRIMARY KEY,"
                    + "enabled INT NOT NULL DEFAULT 1,"
                    + "max_uses INT NOT NULL DEFAULT -1,"
                    + "uses INT NOT NULL DEFAULT 0,"
                    + "created_at BIGINT NOT NULL,"
                    + "expires_at BIGINT NOT NULL DEFAULT 0,"
                    + "rewards " + bigText + " NOT NULL,"
                    + "worlds TEXT)" + engine);
            st.executeUpdate("CREATE TABLE IF NOT EXISTS " + redemptions + " ("
                    + "id " + autoId + ","
                    + "code VARCHAR(32) NOT NULL,"
                    + "player_uuid VARCHAR(36) NOT NULL,"
                    + "player_name VARCHAR(32) NOT NULL,"
                    + "ip VARCHAR(64) NOT NULL,"
                    + "redeemed_at BIGINT NOT NULL,"
                    + "UNIQUE (code, player_uuid))" + engine);
            st.executeUpdate("CREATE TABLE IF NOT EXISTS " + pending + " ("
                    + "id " + autoId + ","
                    + "player_uuid VARCHAR(36) NOT NULL,"
                    + "code VARCHAR(32) NOT NULL,"
                    + "reward " + bigText + " NOT NULL,"
                    + "created_at BIGINT NOT NULL)" + engine);
        } finally {
            st.close();
        }
        migrate();
    }

    /** Atualiza bancos criados por versões anteriores. */
    private void migrate() throws SQLException {
        // 1.1/1.2 não têm a coluna de mundos.
        Statement st = connection().createStatement();
        try {
            st.executeQuery("SELECT worlds FROM " + codes + " WHERE 1 = 0").close();
        } catch (SQLException missing) {
            st.executeUpdate("ALTER TABLE " + codes + " ADD COLUMN worlds TEXT");
        } finally {
            st.close();
        }
        // Até a 1.2 as recompensas eram TEXT (64 KB) no MySQL.
        if (mysql) {
            widenToMediumText(codes, "rewards");
            widenToMediumText(pending, "reward");
        }
        // Índice para a busca de pendências a cada entrada de jogador.
        String index = pending + "_player";
        Statement ix = connection().createStatement();
        try {
            if (mysql) {
                if (!hasIndex(pending, index)) {
                    ix.executeUpdate("CREATE INDEX " + index + " ON " + pending + " (player_uuid)");
                }
            } else {
                ix.executeUpdate("CREATE INDEX IF NOT EXISTS " + index + " ON " + pending + " (player_uuid)");
            }
        } finally {
            ix.close();
        }
    }

    private void widenToMediumText(String table, String column) throws SQLException {
        String type = null;
        ResultSet rs = connection().getMetaData().getColumns(connection().getCatalog(), null, table, column);
        try {
            if (rs.next()) {
                type = rs.getString("TYPE_NAME");
            }
        } finally {
            rs.close();
        }
        if (type != null && "TEXT".equalsIgnoreCase(type.trim())) {
            Statement st = connection().createStatement();
            try {
                st.executeUpdate("ALTER TABLE " + table + " MODIFY " + column + " MEDIUMTEXT NOT NULL");
            } finally {
                st.close();
            }
        }
    }

    private boolean hasIndex(String table, String index) throws SQLException {
        ResultSet rs = connection().getMetaData().getIndexInfo(connection().getCatalog(), null, table, false, false);
        try {
            while (rs.next()) {
                if (index.equalsIgnoreCase(rs.getString("INDEX_NAME"))) {
                    return true;
                }
            }
            return false;
        } finally {
            rs.close();
        }
    }

    // ------------------------------------------------------------------ resgate

    /**
     * Resgata em uma transação: valida, grava o resgate (UNIQUE impede duplicar) e gasta um uso
     * com {@code UPDATE ... WHERE uses < max_uses}, que nunca passa do limite.
     */
    public RedeemOutcome redeem(String code, String uuid, String name, String ip, long now) throws SQLException {
        return redeem(code, uuid, name, ip, now, null);
    }

    /** @param where mundo do jogador e seus grupos; {@code null} ignora a whitelist (testes). */
    public RedeemOutcome redeem(String code, String uuid, String name, String ip, long now, WorldContext where) throws SQLException {
        Connection c = connection();
        c.setAutoCommit(false);
        try {
            RedeemCodeData data = find(code);
            if (data == null) {
                c.rollback();
                return RedeemOutcome.of(RedeemStatus.INVALID_CODE);
            }
            if (!data.enabled) {
                c.rollback();
                return RedeemOutcome.of(RedeemStatus.DISABLED);
            }
            if (data.isExpired(now)) {
                c.rollback();
                return RedeemOutcome.of(RedeemStatus.EXPIRED);
            }
            if (where != null && !where.allows(data.worlds)) {
                c.rollback();
                return new RedeemOutcome(RedeemStatus.WRONG_WORLD, null, data.worlds);
            }
            if (hasRedeemed(code, uuid)) {
                c.rollback();
                return RedeemOutcome.of(RedeemStatus.ALREADY_USED);
            }
            PreparedStatement use = c.prepareStatement("UPDATE " + codes
                    + " SET uses = uses + 1 WHERE code = ? AND (max_uses < 0 OR uses < max_uses)");
            int updated;
            try {
                use.setString(1, code);
                updated = use.executeUpdate();
            } finally {
                use.close();
            }
            if (updated == 0) {
                c.rollback();
                return RedeemOutcome.of(RedeemStatus.NO_USES_LEFT);
            }
            PreparedStatement ins = c.prepareStatement("INSERT INTO " + redemptions
                    + " (code, player_uuid, player_name, ip, redeemed_at) VALUES (?, ?, ?, ?, ?)");
            try {
                ins.setString(1, code);
                ins.setString(2, uuid);
                ins.setString(3, name);
                ins.setString(4, ip);
                ins.setLong(5, now);
                ins.executeUpdate();
            } catch (SQLException duplicate) {
                c.rollback();
                return RedeemOutcome.of(RedeemStatus.ALREADY_USED);
            } finally {
                ins.close();
            }
            c.commit();
            return new RedeemOutcome(RedeemStatus.SUCCESS, data.rewards);
        } catch (SQLException e) {
            try {
                c.rollback();
            } catch (SQLException ignored) {
                // a exceção original é a que importa
            }
            throw e;
        } finally {
            try {
                c.setAutoCommit(true);
            } catch (SQLException ignored) {
                // conexão será recriada na próxima chamada
            }
        }
    }

    private boolean hasRedeemed(String code, String uuid) throws SQLException {
        PreparedStatement ps = connection().prepareStatement("SELECT 1 FROM " + redemptions + " WHERE code = ? AND player_uuid = ?");
        try {
            ps.setString(1, code);
            ps.setString(2, uuid);
            ResultSet rs = ps.executeQuery();
            try {
                return rs.next();
            } finally {
                rs.close();
            }
        } finally {
            ps.close();
        }
    }

    // ------------------------------------------------------------------ administração

    public RedeemCodeData find(String code) throws SQLException {
        PreparedStatement ps = connection().prepareStatement("SELECT code, enabled, max_uses, uses, created_at, expires_at, rewards, worlds FROM "
                + codes + " WHERE code = ?");
        try {
            ps.setString(1, code);
            ResultSet rs = ps.executeQuery();
            try {
                return rs.next() ? read(rs) : null;
            } finally {
                rs.close();
            }
        } finally {
            ps.close();
        }
    }

    public List<RedeemCodeData> list() throws SQLException {
        List<RedeemCodeData> out = new ArrayList<RedeemCodeData>();
        Statement st = connection().createStatement();
        try {
            ResultSet rs = st.executeQuery("SELECT code, enabled, max_uses, uses, created_at, expires_at, rewards, worlds FROM " + codes + " ORDER BY code");
            try {
                while (rs.next()) {
                    out.add(read(rs));
                }
            } finally {
                rs.close();
            }
        } finally {
            st.close();
        }
        return out;
    }

    /** @return false se o código já existe. */
    public boolean create(String code, int maxUses, long expiresAt, long now) throws SQLException {
        if (find(code) != null) {
            return false;
        }
        PreparedStatement ps = connection().prepareStatement("INSERT INTO " + codes
                + " (code, enabled, max_uses, uses, created_at, expires_at, rewards) VALUES (?, 1, ?, 0, ?, ?, '')");
        try {
            ps.setString(1, code);
            ps.setInt(2, maxUses);
            ps.setLong(3, now);
            ps.setLong(4, expiresAt);
            ps.executeUpdate();
            return true;
        } finally {
            ps.close();
        }
    }

    public boolean delete(String code) throws SQLException {
        PreparedStatement ps = connection().prepareStatement("DELETE FROM " + codes + " WHERE code = ?");
        try {
            ps.setString(1, code);
            return ps.executeUpdate() > 0;
        } finally {
            ps.close();
        }
    }

    public boolean setEnabled(String code, boolean enabled) throws SQLException {
        return updateColumn(code, "enabled", enabled ? 1 : 0);
    }

    public boolean setMaxUses(String code, int maxUses) throws SQLException {
        return updateColumn(code, "max_uses", maxUses);
    }

    public boolean setExpiresAt(String code, long expiresAt) throws SQLException {
        PreparedStatement ps = connection().prepareStatement("UPDATE " + codes + " SET expires_at = ? WHERE code = ?");
        try {
            ps.setLong(1, expiresAt);
            ps.setString(2, code);
            return ps.executeUpdate() > 0;
        } finally {
            ps.close();
        }
    }

    private boolean updateColumn(String code, String column, int value) throws SQLException {
        PreparedStatement ps = connection().prepareStatement("UPDATE " + codes + " SET " + column + " = ? WHERE code = ?");
        try {
            ps.setInt(1, value);
            ps.setString(2, code);
            return ps.executeUpdate() > 0;
        } finally {
            ps.close();
        }
    }

    /** Lista vazia libera o código em qualquer mundo. */
    public boolean setWorlds(String code, List<String> worlds) throws SQLException {
        StringBuilder sb = new StringBuilder();
        for (String w : worlds) {
            String t = w.trim();
            if (!t.isEmpty()) {
                if (sb.length() > 0) {
                    sb.append(' ');
                }
                sb.append(t);
            }
        }
        PreparedStatement ps = connection().prepareStatement("UPDATE " + codes + " SET worlds = ? WHERE code = ?");
        try {
            ps.setString(1, sb.toString());
            ps.setString(2, code);
            return ps.executeUpdate() > 0;
        } finally {
            ps.close();
        }
    }

    public boolean setRewards(String code, List<String> rewards) throws SQLException {
        StringBuilder sb = new StringBuilder();
        for (String r : rewards) {
            if (sb.length() > 0) {
                sb.append(REWARD_SEPARATOR);
            }
            sb.append(r.replace(REWARD_SEPARATOR, " "));
        }
        PreparedStatement ps = connection().prepareStatement("UPDATE " + codes + " SET rewards = ? WHERE code = ?");
        try {
            ps.setString(1, sb.toString());
            ps.setString(2, code);
            return ps.executeUpdate() > 0;
        } finally {
            ps.close();
        }
    }

    /** Remove o resgate de um jogador, permitindo resgatar de novo. Devolve o uso ao código. */
    public boolean resetPlayer(String code, String playerName) throws SQLException {
        Connection c = connection();
        c.setAutoCommit(false);
        try {
            PreparedStatement del = c.prepareStatement("DELETE FROM " + redemptions + " WHERE code = ? AND LOWER(player_name) = LOWER(?)");
            int removed;
            try {
                del.setString(1, code);
                del.setString(2, playerName);
                removed = del.executeUpdate();
            } finally {
                del.close();
            }
            if (removed > 0) {
                PreparedStatement dec = c.prepareStatement("UPDATE " + codes + " SET uses = CASE WHEN uses >= ? THEN uses - ? ELSE 0 END WHERE code = ?");
                try {
                    dec.setInt(1, removed);
                    dec.setInt(2, removed);
                    dec.setString(3, code);
                    dec.executeUpdate();
                } finally {
                    dec.close();
                }
            }
            c.commit();
            return removed > 0;
        } catch (SQLException e) {
            c.rollback();
            throw e;
        } finally {
            c.setAutoCommit(true);
        }
    }

    public List<RedemptionEntry> history(String code, int limit) throws SQLException {
        List<RedemptionEntry> out = new ArrayList<RedemptionEntry>();
        PreparedStatement ps = connection().prepareStatement("SELECT code, player_uuid, player_name, ip, redeemed_at FROM " + redemptions
                + " WHERE code = ? ORDER BY redeemed_at DESC LIMIT ?");
        try {
            ps.setString(1, code);
            ps.setInt(2, limit);
            ResultSet rs = ps.executeQuery();
            try {
                while (rs.next()) {
                    out.add(new RedemptionEntry(rs.getString(1), rs.getString(2), rs.getString(3), rs.getString(4), rs.getLong(5)));
                }
            } finally {
                rs.close();
            }
        } finally {
            ps.close();
        }
        return out;
    }

    // ------------------------------------------------------------------ recompensas pendentes

    public void addPending(String uuid, String code, List<String> rewards, long now) throws SQLException {
        PreparedStatement ps = connection().prepareStatement("INSERT INTO " + pending + " (player_uuid, code, reward, created_at) VALUES (?, ?, ?, ?)");
        try {
            for (String r : rewards) {
                ps.setString(1, uuid);
                ps.setString(2, code);
                ps.setString(3, r);
                ps.setLong(4, now);
                ps.addBatch();
            }
            ps.executeBatch();
        } finally {
            ps.close();
        }
    }

    /** Lê e apaga as pendências do jogador numa transação. */
    public List<String> takePending(String uuid) throws SQLException {
        Connection c = connection();
        c.setAutoCommit(false);
        try {
            List<String> out = new ArrayList<String>();
            PreparedStatement sel = c.prepareStatement("SELECT reward FROM " + pending + " WHERE player_uuid = ? ORDER BY id");
            try {
                sel.setString(1, uuid);
                ResultSet rs = sel.executeQuery();
                try {
                    while (rs.next()) {
                        out.add(rs.getString(1));
                    }
                } finally {
                    rs.close();
                }
            } finally {
                sel.close();
            }
            if (!out.isEmpty()) {
                PreparedStatement del = c.prepareStatement("DELETE FROM " + pending + " WHERE player_uuid = ?");
                try {
                    del.setString(1, uuid);
                    del.executeUpdate();
                } finally {
                    del.close();
                }
            }
            c.commit();
            return out;
        } catch (SQLException e) {
            c.rollback();
            throw e;
        } finally {
            c.setAutoCommit(true);
        }
    }

    // ------------------------------------------------------------------ util

    private static RedeemCodeData read(ResultSet rs) throws SQLException {
        String raw = rs.getString(7);
        List<String> rewards = raw == null || raw.isEmpty()
                ? Collections.<String>emptyList()
                : Arrays.asList(raw.split(REWARD_SEPARATOR));
        String w = rs.getString(8);
        List<String> worlds = w == null || w.trim().isEmpty()
                ? Collections.<String>emptyList()
                : Arrays.asList(w.trim().split("\\s+"));
        return new RedeemCodeData(rs.getString(1), rs.getInt(2) != 0, rs.getInt(3), rs.getInt(4), rs.getLong(5), rs.getLong(6), rewards, worlds);
    }
}
