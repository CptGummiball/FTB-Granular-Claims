package dev.ftbgc.ftbgranularclaims.storage;

import dev.ftbgc.ftbgranularclaims.api.AccessLevel;
import dev.ftbgc.ftbgranularclaims.api.ClaimPermission;
import dev.ftbgc.ftbgranularclaims.api.OverrideValue;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Permission data of a single claimed chunk: chunk-level overrides plus per-player overrides.
 * Only actual deviations are stored; DEFAULT values remove entries.
 */
public final class ChunkPermissionData {
    private final Map<String, AccessLevel> overrides = new HashMap<>();
    private final Map<UUID, Map<String, OverrideValue>> playerOverrides = new HashMap<>();

    public AccessLevel override(ClaimPermission permission) {
        return overrides.getOrDefault(permission.id(), AccessLevel.DEFAULT);
    }

    public void setOverride(ClaimPermission permission, AccessLevel level) {
        if (level == AccessLevel.DEFAULT) {
            overrides.remove(permission.id());
        } else {
            overrides.put(permission.id(), level);
        }
    }

    public void clearOverrides() {
        overrides.clear();
    }

    public OverrideValue playerOverride(UUID player, ClaimPermission permission) {
        Map<String, OverrideValue> map = playerOverrides.get(player);
        return map == null ? OverrideValue.DEFAULT : map.getOrDefault(permission.id(), OverrideValue.DEFAULT);
    }

    public void setPlayerOverride(UUID player, ClaimPermission permission, OverrideValue value) {
        if (value == OverrideValue.DEFAULT) {
            Map<String, OverrideValue> map = playerOverrides.get(player);
            if (map != null) {
                map.remove(permission.id());
                if (map.isEmpty()) {
                    playerOverrides.remove(player);
                }
            }
        } else {
            playerOverrides.computeIfAbsent(player, k -> new HashMap<>()).put(permission.id(), value);
        }
    }

    public void clearPlayerOverrides(UUID player) {
        playerOverrides.remove(player);
    }

    /**
     * Registers a player row without setting any value yet (used by the "add player" GUI flow so
     * the player shows up for editing). Rows without values are pruned on save.
     */
    public void touchPlayer(UUID player) {
        playerOverrides.computeIfAbsent(player, k -> new HashMap<>());
    }

    public Map<String, AccessLevel> overridesView() {
        return Map.copyOf(overrides);
    }

    public Map<UUID, Map<String, OverrideValue>> playerOverridesView() {
        Map<UUID, Map<String, OverrideValue>> copy = new HashMap<>();
        playerOverrides.forEach((uuid, map) -> copy.put(uuid, Map.copyOf(map)));
        return copy;
    }

    public boolean isEmpty() {
        return overrides.isEmpty() && playerOverrides.isEmpty();
    }

    public boolean isEmptyIgnoringBlankPlayers() {
        return overrides.isEmpty() && playerOverrides.values().stream().allMatch(Map::isEmpty);
    }
}
