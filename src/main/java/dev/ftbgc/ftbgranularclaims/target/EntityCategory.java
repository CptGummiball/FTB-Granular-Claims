package dev.ftbgc.ftbgranularclaims.target;

/**
 * Coarse entity categories used to pick the permission chain. Categories are determined from
 * (in order): configured entity groups, the Easy NPC compat provider, registry namespaces,
 * and only then vanilla class hierarchy - never from class names alone.
 */
public enum EntityCategory {
    PLAYER,
    EASY_NPC,
    VILLAGER,
    NPC,
    TAMEABLE_ANIMAL,
    PASSIVE_ANIMAL,
    WATER_ANIMAL,
    AMBIENT_MOB,
    HOSTILE_MOB,
    GOLEM,
    VEHICLE,
    DECORATION,
    GENERIC_ENTITY
}
