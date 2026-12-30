package ru.paledesire.paleauth;

import io.papermc.paper.event.player.AsyncChatEvent;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.inventory.InventoryOpenEvent;
import org.bukkit.event.player.*;
import org.bukkit.inventory.AnvilInventory;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryType;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.view.AnvilView;
import org.bukkit.plugin.java.JavaPlugin;

import java.sql.SQLException;

public final class AuthListener implements Listener {

    private static final int MIN_PASSWORD_LENGTH = 6;
    private static final int MAX_PASSWORD_LENGTH = 64;

    private final JavaPlugin plugin;
    private final Database database;
    private final AuthManager auth;

    public AuthListener(JavaPlugin plugin, Database database, AuthManager auth) {
        this.plugin = plugin;
        this.database = database;
        this.auth = auth;
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();

        try {
            Database.Account account = database.getAccount(player.getUniqueId());

            if (account != null && account.location() != null) {
                Database.LocationData saved = account.location();
                org.bukkit.World world = Bukkit.getWorld(saved.world());

                if (world != null) {
                    Location location = new Location(
                            world, saved.x(), saved.y(), saved.z(),
                            saved.yaw(), saved.pitch()
                    );
                    player.teleport(location);
                }
            }

            auth.lock(player);

            player.sendMessage(Component.text("PaleAuth ", NamedTextColor.GOLD)
                    .append(Component.text(
                            account == null
                                    ? "Создай пароль для регистрации."
                                    : "Введи пароль для входа.",
                            NamedTextColor.YELLOW
                    )));

            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (player.isOnline() && auth.isLocked(player)) {
                    openPasswordAnvil(player, account == null);
                }
            }, 2L);

        } catch (SQLException exception) {
            plugin.getLogger().severe("Ошибка чтения аккаунта " +
                    player.getName() + ": " + exception.getMessage());
            player.kick(Component.text("Ошибка базы данных. Попробуй позже."));
        }
    }

    private void openPasswordAnvil(Player player, boolean registration) {
        String title = registration ? "PaleAuth | Регистрация" : "PaleAuth | Вход";
        Inventory inventory = Bukkit.createInventory(
                null, InventoryType.ANVIL, Component.text(title)
        );

        ItemStack paper = new ItemStack(Material.PAPER);
        ItemMeta meta = paper.getItemMeta();
        meta.displayName(Component.text("Введите пароль", NamedTextColor.YELLOW));
        paper.setItemMeta(meta);

        AnvilInventory anvil = (AnvilInventory) inventory;
        anvil.setFirstItem(paper);

        player.openInventory(inventory);

        if (player.getOpenInventory() instanceof AnvilView view) {
            view.setRepairCost(0);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onAnvilClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)) return;
        if (!auth.isLocked(player)) return;

        if (event.getView().getTopInventory().getType() != InventoryType.ANVIL) {
            event.setCancelled(true);
            return;
        }

        event.setCancelled(true);

        if (event.getRawSlot() != 2) return;
        if (!(event.getView() instanceof AnvilView anvilView)) return;

        String password = anvilView.getRenameText();
        if (password == null || password.isBlank()) {
            player.sendMessage(Component.text("Сначала введи пароль.", NamedTextColor.RED));
            return;
        }

        handlePassword(player, password);
    }

    private void handlePassword(Player player, String password) {
        try {
            Database.Account account = database.getAccount(player.getUniqueId());

            if (account == null) {
                if (password.length() < MIN_PASSWORD_LENGTH ||
                        password.length() > MAX_PASSWORD_LENGTH) {
                    player.sendMessage(Component.text(
                            "Пароль должен содержать от 6 до 64 символов.",
                            NamedTextColor.RED
                    ));
                    return;
                }

                String salt = PasswordUtil.newSalt();
                String hash = PasswordUtil.hash(password, salt);

                database.register(player.getUniqueId(), player.getName(), salt, hash);
                auth.unlock(player);

                player.closeInventory();
                player.sendMessage(Component.text(
                        "Регистрация завершена! Добро пожаловать.",
                        NamedTextColor.GREEN
                ));
                return;
            }

            if (PasswordUtil.verify(password, account.salt(), account.passwordHash())) {
                auth.unlock(player);
                player.closeInventory();
                player.sendMessage(Component.text(
                        "Авторизация успешна. Приятной игры!",
                        NamedTextColor.GREEN
                ));
            } else {
                player.sendMessage(Component.text(
                        "Неверный пароль. Попробуй ещё раз.",
                        NamedTextColor.RED
                ));
            }

        } catch (SQLException exception) {
            plugin.getLogger().severe("Ошибка авторизации " +
                    player.getName() + ": " + exception.getMessage());
            player.kick(Component.text("Ошибка базы данных. Попробуй позже."));
        }
    }

    @EventHandler
    public void onInventoryClose(InventoryCloseEvent event) {
        if (!(event.getPlayer() instanceof Player player)) return;
        if (!auth.isLocked(player)) return;

        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (player.isOnline() && auth.isLocked(player)) {
                try {
                    Database.Account account = database.getAccount(player.getUniqueId());
                    openPasswordAnvil(player, account == null);
                } catch (SQLException exception) {
                    player.kick(Component.text("Ошибка базы данных."));
                }
            }
        }, 2L);
    }

    @EventHandler
    public void onMove(PlayerMoveEvent event) {
        if (!auth.isLocked(event.getPlayer())) return;

        Location from = event.getFrom();
        Location to = event.getTo();

        if (to != null && (from.getX() != to.getX()
                || from.getY() != to.getY()
                || from.getZ() != to.getZ())) {
            event.setTo(from);
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onDamage(EntityDamageEvent event) {
        if (event.getEntity() instanceof Player player && auth.isLocked(player)) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onAttack(EntityDamageByEntityEvent event) {
        if (event.getDamager() instanceof Player player && auth.isLocked(player)) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onCommand(PlayerCommandPreprocessEvent event) {
        if (auth.isLocked(event.getPlayer())) event.setCancelled(true);
    }

    @EventHandler
    public void onChat(AsyncChatEvent event) {
        if (auth.isLocked(event.getPlayer())) event.setCancelled(true);
    }

    @EventHandler
    public void onInteract(PlayerInteractEvent event) {
        if (auth.isLocked(event.getPlayer())) event.setCancelled(true);
    }

    @EventHandler
    public void onInteractEntity(PlayerInteractEntityEvent event) {
        if (auth.isLocked(event.getPlayer())) event.setCancelled(true);
    }

    @EventHandler
    public void onBreak(BlockBreakEvent event) {
        if (auth.isLocked(event.getPlayer())) event.setCancelled(true);
    }

    @EventHandler
    public void onPlace(BlockPlaceEvent event) {
        if (auth.isLocked(event.getPlayer())) event.setCancelled(true);
    }

    @EventHandler
    public void onDrop(PlayerDropItemEvent event) {
        if (auth.isLocked(event.getPlayer())) event.setCancelled(true);
    }

    @EventHandler
    public void onPickup(EntityPickupItemEvent event) {
        if (event.getEntity() instanceof Player player && auth.isLocked(player)) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onSwap(PlayerSwapHandItemsEvent event) {
        if (auth.isLocked(event.getPlayer())) event.setCancelled(true);
    }

    @EventHandler
    public void onHeld(PlayerItemHeldEvent event) {
        if (auth.isLocked(event.getPlayer())) event.setCancelled(true);
    }

    @EventHandler
    public void onInventoryDrag(InventoryDragEvent event) {
        if (event.getWhoClicked() instanceof Player player && auth.isLocked(player)) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onInventoryOpen(InventoryOpenEvent event) {
        if (!(event.getPlayer() instanceof Player player)) return;
        if (!auth.isLocked(player)) return;

        if (event.getInventory().getType() != InventoryType.ANVIL) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        Player player = event.getPlayer();

        try {
            if (database.getAccount(player.getUniqueId()) != null) {
                database.saveLocation(
                        player.getUniqueId(), player.getName(), player.getLocation()
                );
            }
        } catch (SQLException exception) {
            plugin.getLogger().severe("Не удалось сохранить позицию " +
                    player.getName() + ": " + exception.getMessage());
        }

        auth.forget(player);
    }
}
