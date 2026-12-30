package ru.paledesire.paleauth;

import java.sql.*;
import java.util.UUID;

public final class Database implements AutoCloseable {

    private final Connection connection;

    public Database(String filePath) throws SQLException {
        connection = DriverManager.getConnection("jdbc:sqlite:" + filePath);

        try (Statement statement = connection.createStatement()) {
            statement.executeUpdate("""
                    CREATE TABLE IF NOT EXISTS accounts (
                        uuid TEXT PRIMARY KEY,
                        username TEXT NOT NULL,
                        salt TEXT NOT NULL,
                        password_hash TEXT NOT NULL,
                        world TEXT,
                        x REAL,
                        y REAL,
                        z REAL,
                        yaw REAL,
                        pitch REAL
                    )
                    """);
        }
    }

    public synchronized Account getAccount(UUID uuid) throws SQLException {
        String sql = """
                SELECT username, salt, password_hash, world, x, y, z, yaw, pitch
                FROM accounts WHERE uuid = ?
                """;

        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, uuid.toString());

            try (ResultSet result = statement.executeQuery()) {
                if (!result.next()) return null;

                LocationData location = null;
                String world = result.getString("world");

                if (world != null) {
                    location = new LocationData(
                            world,
                            result.getDouble("x"),
                            result.getDouble("y"),
                            result.getDouble("z"),
                            result.getFloat("yaw"),
                            result.getFloat("pitch")
                    );
                }

                return new Account(
                        result.getString("username"),
                        result.getString("salt"),
                        result.getString("password_hash"),
                        location
                );
            }
        }
    }

    public synchronized void register(
            UUID uuid, String username, String salt, String passwordHash
    ) throws SQLException {
        String sql = """
                INSERT INTO accounts (uuid, username, salt, password_hash)
                VALUES (?, ?, ?, ?)
                """;

        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, uuid.toString());
            statement.setString(2, username);
            statement.setString(3, salt);
            statement.setString(4, passwordHash);
            statement.executeUpdate();
        }
    }

    public synchronized void saveLocation(UUID uuid, String username,
                                          org.bukkit.Location location) throws SQLException {
        String sql = """
                UPDATE accounts
                SET username = ?, world = ?, x = ?, y = ?, z = ?, yaw = ?, pitch = ?
                WHERE uuid = ?
                """;

        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, username);
            statement.setString(2, location.getWorld().getName());
            statement.setDouble(3, location.getX());
            statement.setDouble(4, location.getY());
            statement.setDouble(5, location.getZ());
            statement.setFloat(6, location.getYaw());
            statement.setFloat(7, location.getPitch());
            statement.setString(8, uuid.toString());
            statement.executeUpdate();
        }
    }

    @Override
    public synchronized void close() throws SQLException {
        if (!connection.isClosed()) connection.close();
    }

    public record Account(
            String username,
            String salt,
            String passwordHash,
            LocationData location
    ) {}

    public record LocationData(
            String world, double x, double y, double z, float yaw, float pitch
    ) {}
}
