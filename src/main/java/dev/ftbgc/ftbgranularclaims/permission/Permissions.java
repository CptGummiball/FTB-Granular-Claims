package dev.ftbgc.ftbgranularclaims.permission;

import dev.ftbgc.ftbgranularclaims.api.ClaimPermission;
import dev.ftbgc.ftbgranularclaims.api.PermissionCategory;

/**
 * All built-in permissions. The parent links define the documented specificity hierarchy, e.g.
 * {@code interact_easy_npc → interact_npc → interact_entity}: the most specific configured value
 * wins and terminates resolution.
 */
public final class Permissions {
    // Blocks
    public static final ClaimPermission BREAK_BLOCK = reg("break_block", PermissionCategory.BLOCKS, null);
    public static final ClaimPermission PLACE_BLOCK = reg("place_block", PermissionCategory.BLOCKS, null);
    public static final ClaimPermission INTERACT_BLOCK = reg("interact_block", PermissionCategory.BLOCKS, null);

    // Containers
    public static final ClaimPermission OPEN_CONTAINER = reg("open_container", PermissionCategory.CONTAINERS, INTERACT_BLOCK);

    // Controls
    public static final ClaimPermission USE_DOOR = reg("use_door", PermissionCategory.CONTROLS, INTERACT_BLOCK);
    public static final ClaimPermission USE_TRAPDOOR = reg("use_trapdoor", PermissionCategory.CONTROLS, INTERACT_BLOCK);
    public static final ClaimPermission USE_FENCE_GATE = reg("use_fence_gate", PermissionCategory.CONTROLS, INTERACT_BLOCK);
    public static final ClaimPermission USE_BUTTON = reg("use_button", PermissionCategory.CONTROLS, INTERACT_BLOCK);
    public static final ClaimPermission USE_LEVER = reg("use_lever", PermissionCategory.CONTROLS, INTERACT_BLOCK);
    public static final ClaimPermission USE_PRESSURE_PLATE = reg("use_pressure_plate", PermissionCategory.CONTROLS, INTERACT_BLOCK);

    // Machines
    public static final ClaimPermission USE_MACHINE = reg("use_machine", PermissionCategory.MACHINES, INTERACT_BLOCK);

    // Fluids
    public static final ClaimPermission PLACE_FLUID = reg("place_fluid", PermissionCategory.FLUIDS, PLACE_BLOCK);
    public static final ClaimPermission PICKUP_FLUID = reg("pickup_fluid", PermissionCategory.FLUIDS, BREAK_BLOCK);

    // Items
    public static final ClaimPermission USE_ITEM = reg("use_item", PermissionCategory.ITEMS, null);
    public static final ClaimPermission DROP_ITEM = reg("drop_item", PermissionCategory.ITEMS, null);
    public static final ClaimPermission PICKUP_ITEM = reg("pickup_item", PermissionCategory.ITEMS, null);

    // Entities (generic)
    public static final ClaimPermission INTERACT_ENTITY = reg("interact_entity", PermissionCategory.ENTITIES, null);
    public static final ClaimPermission ATTACK_ENTITY = reg("attack_entity", PermissionCategory.ENTITIES, null);

    // Hostile mobs
    public static final ClaimPermission INTERACT_MOB = reg("interact_mob", PermissionCategory.MOBS, INTERACT_ENTITY);
    public static final ClaimPermission ATTACK_MOB = reg("attack_mob", PermissionCategory.MOBS, ATTACK_ENTITY);

    // Animals
    public static final ClaimPermission INTERACT_ANIMAL = reg("interact_animal", PermissionCategory.ANIMALS, INTERACT_ENTITY);
    public static final ClaimPermission ATTACK_ANIMAL = reg("attack_animal", PermissionCategory.ANIMALS, ATTACK_ENTITY);

    // NPCs
    public static final ClaimPermission INTERACT_NPC = reg("interact_npc", PermissionCategory.NPCS, INTERACT_ENTITY);
    public static final ClaimPermission ATTACK_NPC = reg("attack_npc", PermissionCategory.NPCS, ATTACK_ENTITY);
    public static final ClaimPermission INTERACT_VILLAGER = reg("interact_villager", PermissionCategory.NPCS, INTERACT_NPC);
    public static final ClaimPermission TRADE_VILLAGER = reg("trade_villager", PermissionCategory.NPCS, INTERACT_VILLAGER);
    public static final ClaimPermission ATTACK_VILLAGER = reg("attack_villager", PermissionCategory.NPCS, ATTACK_NPC);
    public static final ClaimPermission INTERACT_EASY_NPC = reg("interact_easy_npc", PermissionCategory.NPCS, INTERACT_NPC);
    public static final ClaimPermission ATTACK_EASY_NPC = reg("attack_easy_npc", PermissionCategory.NPCS, ATTACK_NPC);

    // Integrations
    public static final ClaimPermission USE_WAYSTONE = reg("use_waystone", PermissionCategory.INTEGRATIONS, INTERACT_BLOCK);

    private Permissions() {
    }

    private static ClaimPermission reg(String id, PermissionCategory category, ClaimPermission parent) {
        return PermissionRegistry.register(id, category, parent);
    }

    public static void init() {
        // triggers static initialization; called from mod init before the registry freezes
    }
}
