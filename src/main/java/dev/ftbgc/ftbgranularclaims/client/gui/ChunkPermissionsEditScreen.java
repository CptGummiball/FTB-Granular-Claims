package dev.ftbgc.ftbgranularclaims.client.gui;

import dev.ftb.mods.ftblibrary.config.ConfigGroup;
import dev.ftb.mods.ftblibrary.config.NameMap;
import dev.ftb.mods.ftblibrary.config.ui.EditConfigScreen;
import dev.ftbgc.ftbgranularclaims.FTBGranularClaims;
import dev.ftbgc.ftbgranularclaims.api.AccessLevel;
import dev.ftbgc.ftbgranularclaims.api.ClaimPermission;
import dev.ftbgc.ftbgranularclaims.api.PermissionCategory;
import dev.ftbgc.ftbgranularclaims.network.GranularPayloads;
import dev.ftbgc.ftbgranularclaims.permission.PermissionRegistry;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.network.chat.Component;

import java.util.HashMap;
import java.util.Map;

/**
 * The chunk permission editor: an FTB Library {@link EditConfigScreen} (same look and feel as the
 * team settings GUI) with one subgroup per category. The DEFAULT entry of every enum displays the
 * inherited team value ("Default (Team: Public)"), satisfying the inherited-vs-override display
 * requirement; selecting DEFAULT acts as "reset to team default". Only changed values are sent;
 * the server validates and persists them.
 */
public final class ChunkPermissionsEditScreen {
    private ChunkPermissionsEditScreen() {
    }

    public static void open(GranularPayloads.ChunkPermissionsData data) {
        Map<String, AccessLevel> original = new HashMap<>();
        Map<String, AccessLevel> edited = new HashMap<>();

        ConfigGroup group = new ConfigGroup(FTBGranularClaims.MOD_ID, accepted -> {
            if (accepted) {
                Map<String, String> changed = new HashMap<>();
                edited.forEach((id, level) -> {
                    if (level != original.getOrDefault(id, AccessLevel.DEFAULT)) {
                        changed.put(id, level.getSerializedName());
                    }
                });
                if (!changed.isEmpty()) {
                    ClientPlayNetworking.send(new GranularPayloads.UpdateChunkPermissions(
                            data.dimension(), data.chunkX(), data.chunkZ(), changed));
                }
            }
        });
        group.setNameKey("ftbgranularclaims.gui.chunk_permissions");

        for (PermissionCategory category : PermissionCategory.values()) {
            ConfigGroup sub = null;
            for (ClaimPermission permission : PermissionRegistry.all()) {
                if (permission.category() != category) {
                    continue;
                }
                if (sub == null) {
                    sub = group.getOrCreateSubgroup(category.id());
                    sub.setNameKey("ftbgranularclaims.category." + category.id());
                }

                AccessLevel current = levelOf(data.chunkOverrides().get(permission.id()));
                AccessLevel teamDefault = levelOf(data.teamDefaults().get(permission.id()));
                original.put(permission.id(), current);
                edited.put(permission.id(), current);

                NameMap<AccessLevel> nameMap = NameMap.of(AccessLevel.DEFAULT, AccessLevel.values())
                        .id(AccessLevel::getSerializedName)
                        .name(level -> displayName(level, teamDefault))
                        .create();
                sub.addEnum(permission.id(), current, v -> edited.put(permission.id(), v), nameMap)
                        .setNameKey("ftbteamsconfig.ftb_granular_claims." + permission.id());
            }
        }

        // autoclose is false by default: without it the screen never closes itself (accept,
        // cancel and ESC would all leave the player stuck). With it, closing returns to the
        // previous screen (map / claim screen) - the same pattern FTB Library's own
        // ConfigManagerClient uses.
        new EditConfigScreen(group).setAutoclose(true).openGui();
    }

    private static AccessLevel levelOf(String serialized) {
        AccessLevel level = AccessLevel.byName(serialized);
        return level == null ? AccessLevel.DEFAULT : level;
    }

    /**
     * DEFAULT renders as "Default (Team: X)" so players always see whether a value is inherited
     * from the team defaults or overridden for this chunk.
     */
    private static Component displayName(AccessLevel level, AccessLevel teamDefault) {
        if (level == AccessLevel.DEFAULT) {
            Component inherited = teamDefault == AccessLevel.DEFAULT
                    ? Component.translatable("ftbgranularclaims.access.ftb_fallback")
                    : Component.translatable("ftbgranularclaims.access." + teamDefault.getSerializedName());
            return Component.translatable("ftbgranularclaims.access.default_inherited", inherited);
        }
        return Component.translatable("ftbgranularclaims.access." + level.getSerializedName());
    }
}
