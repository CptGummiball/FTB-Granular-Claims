package dev.ftbgc.ftbgranularclaims.client.gui;

import dev.ftb.mods.ftblibrary.config.ConfigGroup;
import dev.ftb.mods.ftblibrary.config.NameMap;
import dev.ftb.mods.ftblibrary.config.ui.EditConfigScreen;
import dev.ftbgc.ftbgranularclaims.FTBGranularClaims;
import dev.ftbgc.ftbgranularclaims.api.ClaimPermission;
import dev.ftbgc.ftbgranularclaims.api.OverrideValue;
import dev.ftbgc.ftbgranularclaims.api.PermissionCategory;
import dev.ftbgc.ftbgranularclaims.network.GranularPayloads;
import dev.ftbgc.ftbgranularclaims.permission.PermissionRegistry;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.network.chat.Component;

import java.util.HashMap;
import java.util.Map;

/**
 * Per-player override editor: DEFAULT / ALLOW / DENY for every permission, grouped by category.
 * DEFAULT removes the override so the normal chunk/team resolution applies again.
 */
public final class PlayerOverrideEditScreen {
    private PlayerOverrideEditScreen() {
    }

    public static void open(GranularPayloads.ChunkPermissionsData data, GranularPayloads.PlayerOverrideEntry entry) {
        Map<String, OverrideValue> original = new HashMap<>();
        Map<String, OverrideValue> edited = new HashMap<>();

        ConfigGroup group = new ConfigGroup(FTBGranularClaims.MOD_ID + "_player", accepted -> {
            if (accepted) {
                Map<String, String> changed = new HashMap<>();
                edited.forEach((id, value) -> {
                    if (value != original.getOrDefault(id, OverrideValue.DEFAULT)) {
                        changed.put(id, value.getSerializedName());
                    }
                });
                if (!changed.isEmpty()) {
                    ClientPlayNetworking.send(new GranularPayloads.UpdatePlayerOverrides(
                            data.dimension(), data.chunkX(), data.chunkZ(), entry.uuid(), changed));
                }
            }
        });
        group.setNameKey("ftbgranularclaims.gui.player_override_title");

        NameMap<OverrideValue> nameMap = NameMap.of(OverrideValue.DEFAULT, OverrideValue.values())
                .id(OverrideValue::getSerializedName)
                .name(value -> Component.translatable("ftbgranularclaims.override." + value.getSerializedName()))
                .create();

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
                OverrideValue current = valueOf(entry.values().get(permission.id()));
                original.put(permission.id(), current);
                edited.put(permission.id(), current);
                sub.addEnum(permission.id(), current, v -> edited.put(permission.id(), v), nameMap)
                        .setNameKey("ftbteamsconfig.ftb_granular_claims." + permission.id());
            }
        }

        // autoclose: see ChunkPermissionsEditScreen - closing returns to the player list screen
        new EditConfigScreen(group).setAutoclose(true).openGui();
    }

    private static OverrideValue valueOf(String serialized) {
        OverrideValue value = OverrideValue.byName(serialized);
        return value == null ? OverrideValue.DEFAULT : value;
    }
}
