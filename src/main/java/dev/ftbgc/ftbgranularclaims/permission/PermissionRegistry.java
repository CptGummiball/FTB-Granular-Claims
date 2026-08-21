package dev.ftbgc.ftbgranularclaims.permission;

import dev.ftbgc.ftbgranularclaims.api.ClaimPermission;
import dev.ftbgc.ftbgranularclaims.api.PermissionCategory;
import org.jetbrains.annotations.Nullable;

import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Central registry of all claim permissions. Other mods may register additional permissions via
 * {@link dev.ftbgc.ftbgranularclaims.api.GranularClaimsApi#registerPermission} during mod init.
 */
public final class PermissionRegistry {
    private static final Map<String, ClaimPermission> PERMISSIONS = new LinkedHashMap<>();
    private static boolean frozen = false;

    private PermissionRegistry() {
    }

    public static synchronized ClaimPermission register(String id, PermissionCategory category, @Nullable ClaimPermission parent) {
        if (frozen) {
            throw new IllegalStateException("Permission registry is frozen; register permissions during mod initialization");
        }
        if (PERMISSIONS.containsKey(id)) {
            throw new IllegalArgumentException("Duplicate claim permission id: " + id);
        }
        ClaimPermission permission = new ClaimPermission(id, category, parent);
        PERMISSIONS.put(id, permission);
        return permission;
    }

    /**
     * Called once the server/client is past mod init; team properties for all permissions are
     * registered with FTB Teams at this point and late registration would be inconsistent.
     */
    public static synchronized void freeze() {
        frozen = true;
    }

    @Nullable
    public static ClaimPermission byId(@Nullable String id) {
        return id == null ? null : PERMISSIONS.get(id.toLowerCase(java.util.Locale.ROOT));
    }

    public static Collection<ClaimPermission> all() {
        return Collections.unmodifiableCollection(PERMISSIONS.values());
    }
}
