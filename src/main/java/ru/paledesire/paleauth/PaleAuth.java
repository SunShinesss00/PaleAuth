package ru.paledesire.paleauth;

import org.bukkit.plugin.java.JavaPlugin;

import java.sql.SQLException;

public final class PaleAuth extends JavaPlugin {

    private Database database;
    private AuthManager authManager;

    @Override
    public void onEnable() {
        try {
            if (!getDataFolder().exists() && !getDataFolder().mkdirs()) {
                throw new IllegalStateException("Не удалось создать папку плагина.");
            }

            database = new Database(getDataFolder().toPath().resolve("accounts.db").toString());
            authManager = new AuthManager(database);

            getServer().getPluginManager().registerEvents(
                    new AuthListener(this, database, authManager), this
            );

            getLogger().info("PaleAuth включён. База: " +
                    getDataFolder().toPath().resolve("accounts.db"));
        } catch (Exception exception) {
            getLogger().severe("Не удалось запустить PaleAuth: " + exception.getMessage());
            getServer().getPluginManager().disablePlugin(this);
        }
    }

    @Override
    public void onDisable() {
        if (database != null) {
            try {
                database.close();
            } catch (SQLException exception) {
                getLogger().severe("Ошибка закрытия базы данных: " + exception.getMessage());
            }
        }
    }
}
