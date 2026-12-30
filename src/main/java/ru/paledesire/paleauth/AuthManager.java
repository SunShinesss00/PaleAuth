package ru.paledesire.paleauth;

import org.bukkit.entity.Player;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public final class AuthManager {

    private final Database database;
    private final Set<UUID> lockedPlayers = new HashSet<>();
    private final Map<UUID, PlayerState> previousStates = new HashMap<>();

    public AuthManager(Database database) {
        this.database = database;
    }

    public void lock(Player player) {
        UUID uuid = player.getUniqueId();
        if (!lockedPlayers.add(uuid)) return;

        previousStates.put(uuid, new PlayerState(
                player.isInvulnerable(),
                player.getWalkSpeed(),
                player.getFlySpeed()
        ));

        player.setInvulnerable(true);
        player.setWalkSpeed(0.0f);
        player.setFlySpeed(0.0f);
        player.setVelocity(player.getVelocity().zero());
    }

    public void unlock(Player player) {
        UUID uuid = player.getUniqueId();
        lockedPlayers.remove(uuid);

        PlayerState state = previousStates.remove(uuid);
        if (state != null) {
            player.setInvulnerable(state.invulnerable());
            player.setWalkSpeed(state.walkSpeed());
            player.setFlySpeed(state.flySpeed());
        }
    }

    public boolean isLocked(Player player) {
        return lockedPlayers.contains(player.getUniqueId());
    }

    public void forget(Player player) {
        UUID uuid = player.getUniqueId();
        lockedPlayers.remove(uuid);
        previousStates.remove(uuid);
    }

    public Database getDatabase() {
        return database;
    }

    private record PlayerState(boolean invulnerable, float walkSpeed, float flySpeed) {}
}
