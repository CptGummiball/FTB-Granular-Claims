package dev.ftbgc.ftbgranularclaims.target;

import dev.ftbgc.ftbgranularclaims.api.ClaimPermission;
import dev.ftbgc.ftbgranularclaims.config.GroupsConfig;
import dev.ftbgc.ftbgranularclaims.integration.easynpc.EasyNpcCompat;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ambient.AmbientCreature;
import net.minecraft.world.entity.animal.AbstractGolem;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.animal.WaterAnimal;
import net.minecraft.world.entity.animal.horse.AbstractHorse;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.decoration.HangingEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.npc.AbstractVillager;
import net.minecraft.world.entity.npc.Npc;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.AbstractMinecart;
import net.minecraft.world.entity.vehicle.Boat;
import net.minecraft.world.entity.TamableAnimal;
import org.jetbrains.annotations.Nullable;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Classifies entities into {@link EntityCategory}s. Detection order (documented, most reliable
 * first): configured entity groups → Easy NPC compat (registry namespace + optional interface
 * check) → villager → vanilla {@code Npc} interface → hostile ({@code Enemy}) → animals →
 * golems/ambient → vehicles/decorations → generic. Results are cached per {@link EntityType}.
 */
public final class EntityClassifier {
    public record Classification(EntityCategory category,
                                 @Nullable ClaimPermission groupInteract,
                                 @Nullable ClaimPermission groupAttack) {
    }

    private static final Map<EntityType<?>, Classification> CACHE = new ConcurrentHashMap<>();

    private EntityClassifier() {
    }

    public static void invalidate() {
        CACHE.clear();
    }

    public static Map<EntityType<?>, Classification> cacheView() {
        return Map.copyOf(CACHE);
    }

    public static Classification classify(Entity entity) {
        return CACHE.computeIfAbsent(entity.getType(), type -> compute(entity));
    }

    private static Classification compute(Entity entity) {
        ClaimPermission groupInteract = null;
        ClaimPermission groupAttack = null;
        for (GroupsConfig.EntityGroup group : GroupsConfig.entityGroups()) {
            if (group.matches(entity.getType())) {
                groupInteract = group.interactPermission();
                groupAttack = group.attackPermission();
                break;
            }
        }
        return new Classification(computeCategory(entity), groupInteract, groupAttack);
    }

    private static EntityCategory computeCategory(Entity entity) {
        if (entity instanceof Player) {
            return EntityCategory.PLAYER;
        }
        if (EasyNpcCompat.isEasyNpc(entity)) {
            return EntityCategory.EASY_NPC;
        }
        if (entity instanceof AbstractVillager) {
            return EntityCategory.VILLAGER;
        }
        if (entity instanceof Npc) {
            return EntityCategory.NPC;
        }
        if (entity instanceof Enemy) {
            return EntityCategory.HOSTILE_MOB;
        }
        if (entity instanceof TamableAnimal || entity instanceof AbstractHorse) {
            return EntityCategory.TAMEABLE_ANIMAL;
        }
        if (entity instanceof Animal) {
            return EntityCategory.PASSIVE_ANIMAL;
        }
        if (entity instanceof WaterAnimal) {
            return EntityCategory.WATER_ANIMAL;
        }
        if (entity instanceof AmbientCreature) {
            return EntityCategory.AMBIENT_MOB;
        }
        if (entity instanceof AbstractGolem) {
            return EntityCategory.GOLEM;
        }
        if (entity instanceof AbstractMinecart || entity instanceof Boat) {
            return EntityCategory.VEHICLE;
        }
        if (entity instanceof HangingEntity || entity instanceof ArmorStand) {
            return EntityCategory.DECORATION;
        }
        return EntityCategory.GENERIC_ENTITY;
    }
}
