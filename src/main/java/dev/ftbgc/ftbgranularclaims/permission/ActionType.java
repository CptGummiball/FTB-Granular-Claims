package dev.ftbgc.ftbgranularclaims.permission;

/**
 * What kind of action is being attempted. Determined from the vanilla call path (interaction
 * phase tracking) plus the FTB {@code Protection} instance, never from held items alone.
 */
public enum ActionType {
    BREAK_BLOCK,
    PLACE_BLOCK,
    INTERACT_BLOCK,
    USE_ITEM,
    PICKUP_FLUID,
    PLACE_FLUID,
    INTERACT_ENTITY,
    ATTACK_ENTITY,
    DROP_ITEM,
    PICKUP_ITEM,
    USE_PRESSURE_PLATE
}
