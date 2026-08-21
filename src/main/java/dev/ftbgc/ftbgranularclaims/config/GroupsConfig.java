package dev.ftbgc.ftbgranularclaims.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.ftbgc.ftbgranularclaims.FTBGranularClaims;
import dev.ftbgc.ftbgranularclaims.api.ClaimPermission;
import dev.ftbgc.ftbgranularclaims.permission.PermissionRegistry;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * User-configurable block and entity groups, loaded from
 * {@code config/ftb_granular_claims/groups.json}.
 *
 * <p>Groups map sets of block/entity ids and {@code #tags} to a permission; the first matching
 * group wins (file order). Unknown tags or ids resolve to nothing and are skipped harmlessly, so
 * groups for mods that are not installed (e.g. Waystones) are safe to keep in the file.</p>
 */
public final class GroupsConfig {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();

    private static List<BlockGroup> blockGroups = List.of();
    private static List<EntityGroup> entityGroups = List.of();

    private GroupsConfig() {
    }

    public record BlockGroup(String name, List<TagKey<Block>> tags, List<ResourceLocation> ids, String permissionId) {
        public boolean matches(BlockState state) {
            for (TagKey<Block> tag : tags) {
                if (state.is(tag)) {
                    return true;
                }
            }
            if (!ids.isEmpty()) {
                ResourceLocation id = BuiltInRegistries.BLOCK.getKey(state.getBlock());
                return ids.contains(id);
            }
            return false;
        }

        @Nullable
        public ClaimPermission permission() {
            return PermissionRegistry.byId(permissionId);
        }
    }

    public record EntityGroup(String name, List<TagKey<EntityType<?>>> tags, List<ResourceLocation> ids,
                              @Nullable String interactPermissionId, @Nullable String attackPermissionId) {
        public boolean matches(EntityType<?> type) {
            for (TagKey<EntityType<?>> tag : tags) {
                if (type.is(tag)) {
                    return true;
                }
            }
            if (!ids.isEmpty()) {
                return ids.contains(BuiltInRegistries.ENTITY_TYPE.getKey(type));
            }
            return false;
        }

        @Nullable
        public ClaimPermission interactPermission() {
            return PermissionRegistry.byId(interactPermissionId);
        }

        @Nullable
        public ClaimPermission attackPermission() {
            return PermissionRegistry.byId(attackPermissionId);
        }
    }

    public static List<BlockGroup> blockGroups() {
        return blockGroups;
    }

    public static List<EntityGroup> entityGroups() {
        return entityGroups;
    }

    public static Path configFile() {
        return FabricLoader.getInstance().getConfigDir().resolve("ftb_granular_claims").resolve("groups.json");
    }

    public static void load() {
        Path file = configFile();
        try {
            if (!Files.exists(file)) {
                Files.createDirectories(file.getParent());
                try (Writer w = Files.newBufferedWriter(file)) {
                    w.write(defaultConfig());
                }
            }
            try (Reader r = Files.newBufferedReader(file)) {
                parse(GSON.fromJson(r, JsonObject.class));
            }
            FTBGranularClaims.LOGGER.info("Loaded {} block group(s) and {} entity group(s)", blockGroups.size(), entityGroups.size());
        } catch (IOException | RuntimeException e) {
            FTBGranularClaims.LOGGER.error("Failed to load {}: {}", file, e.toString());
            if (blockGroups.isEmpty() && entityGroups.isEmpty()) {
                parse(GSON.fromJson(defaultConfig(), JsonObject.class));
            }
        }
    }

    private static void parse(JsonObject root) {
        List<BlockGroup> blocks = new ArrayList<>();
        List<EntityGroup> entities = new ArrayList<>();

        if (root.has("block_groups")) {
            for (var entry : root.getAsJsonObject("block_groups").entrySet()) {
                JsonObject group = entry.getValue().getAsJsonObject();
                List<TagKey<Block>> tags = new ArrayList<>();
                List<ResourceLocation> ids = new ArrayList<>();
                readTargets(group, "blocks", tags, ids, Registries.BLOCK);
                String permission = group.has("permission") ? group.get("permission").getAsString() : null;
                if (permission != null) {
                    blocks.add(new BlockGroup(entry.getKey(), tags, ids, permission));
                }
            }
        }
        if (root.has("entity_groups")) {
            for (var entry : root.getAsJsonObject("entity_groups").entrySet()) {
                JsonObject group = entry.getValue().getAsJsonObject();
                List<TagKey<EntityType<?>>> tags = new ArrayList<>();
                List<ResourceLocation> ids = new ArrayList<>();
                readTargets(group, "entities", tags, ids, Registries.ENTITY_TYPE);
                String interact = group.has("interact_permission") ? group.get("interact_permission").getAsString() : null;
                String attack = group.has("attack_permission") ? group.get("attack_permission").getAsString() : null;
                entities.add(new EntityGroup(entry.getKey(), tags, ids, interact, attack));
            }
        }

        blockGroups = List.copyOf(blocks);
        entityGroups = List.copyOf(entities);
    }

    private static <T> void readTargets(JsonObject group, String key, List<TagKey<T>> tags, List<ResourceLocation> ids,
                                        net.minecraft.resources.ResourceKey<? extends net.minecraft.core.Registry<T>> registry) {
        if (!group.has(key)) {
            return;
        }
        for (JsonElement el : group.getAsJsonArray(key)) {
            String s = el.getAsString();
            if (s.startsWith("#")) {
                ResourceLocation rl = ResourceLocation.tryParse(s.substring(1));
                if (rl != null) {
                    tags.add(TagKey.create(registry, rl));
                }
            } else {
                ResourceLocation rl = ResourceLocation.tryParse(s);
                if (rl != null) {
                    ids.add(rl);
                }
            }
        }
    }

    /**
     * Default groups. All tag/block ids below were verified against the actual mod sources
     * (Waystones 21.1.41: {@code #waystones:is_teleport_target} covers all 44 interactive blocks).
     */
    private static String defaultConfig() {
        return """
                {
                  "_comment": "FTB Granular Claims - block/entity groups. '#ns:name' = tag, 'ns:name' = id. First matching group wins. Unknown ids/tags are ignored, so groups for absent mods are harmless.",
                  "block_groups": {
                    "waystones": {
                      "blocks": ["#waystones:is_teleport_target", "#waystones:waystones", "waystones:warp_plate"],
                      "permission": "use_waystone"
                    },
                    "containers": {
                      "blocks": ["#c:chests", "#c:barrels", "#minecraft:shulker_boxes", "minecraft:chest", "minecraft:trapped_chest", "minecraft:barrel", "minecraft:ender_chest", "minecraft:hopper", "minecraft:dropper", "minecraft:dispenser"],
                      "permission": "open_container"
                    },
                    "doors": {
                      "blocks": ["#minecraft:doors"],
                      "permission": "use_door"
                    },
                    "trapdoors": {
                      "blocks": ["#minecraft:trapdoors"],
                      "permission": "use_trapdoor"
                    },
                    "fence_gates": {
                      "blocks": ["#minecraft:fence_gates"],
                      "permission": "use_fence_gate"
                    },
                    "buttons": {
                      "blocks": ["#minecraft:buttons"],
                      "permission": "use_button"
                    },
                    "levers": {
                      "blocks": ["minecraft:lever"],
                      "permission": "use_lever"
                    },
                    "pressure_plates": {
                      "blocks": ["#minecraft:pressure_plates"],
                      "permission": "use_pressure_plate"
                    },
                    "machines": {
                      "blocks": ["minecraft:crafting_table", "minecraft:furnace", "minecraft:blast_furnace", "minecraft:smoker", "minecraft:enchanting_table", "minecraft:brewing_stand", "minecraft:grindstone", "minecraft:stonecutter", "minecraft:loom", "minecraft:cartography_table", "minecraft:smithing_table", "minecraft:beacon", "#minecraft:anvil"],
                      "permission": "use_machine"
                    }
                  },
                  "entity_groups": {
                    "custom_npcs": {
                      "entities": ["#ftb_granular_claims:npcs"],
                      "interact_permission": "interact_npc",
                      "attack_permission": "attack_npc"
                    }
                  }
                }
                """;
    }
}
