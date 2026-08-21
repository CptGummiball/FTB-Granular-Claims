package dev.ftbgc.ftbgranularclaims.target;

import dev.ftbgc.ftbgranularclaims.api.ClaimPermission;
import dev.ftbgc.ftbgranularclaims.api.PermissionContext;
import dev.ftbgc.ftbgranularclaims.permission.Permissions;
import net.minecraft.world.entity.Entity;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * Turns a {@link PermissionContext} into the permission chain to resolve (most specific first).
 * Event hooks and the FTB bridge contain no target-specific logic; it all lives here.
 */
public final class PermissionTargetResolver {
    private PermissionTargetResolver() {
    }

    /**
     * @return the permission chain for the context, or {@code null} if this action is not managed
     * by the granular engine (e.g. anything targeting players - PvP stays with FTB Chunks).
     */
    @Nullable
    public static List<ClaimPermission> chainFor(PermissionContext ctx) {
        return switch (ctx.action()) {
            case BREAK_BLOCK -> Permissions.BREAK_BLOCK.chain();
            case PLACE_BLOCK -> Permissions.PLACE_BLOCK.chain();
            case INTERACT_BLOCK -> BlockClassifier.classifyInteraction(ctx.level(), ctx.pos(), ctx.blockState()).chain();
            case USE_ITEM -> Permissions.USE_ITEM.chain();
            case DROP_ITEM -> Permissions.DROP_ITEM.chain();
            case PICKUP_ITEM -> Permissions.PICKUP_ITEM.chain();
            case PLACE_FLUID -> Permissions.PLACE_FLUID.chain();
            case PICKUP_FLUID -> Permissions.PICKUP_FLUID.chain();
            case USE_PRESSURE_PLATE -> Permissions.USE_PRESSURE_PLATE.chain();
            case INTERACT_ENTITY -> ctx.targetEntity() == null ? null : entityChain(ctx.targetEntity(), true);
            case ATTACK_ENTITY -> ctx.targetEntity() == null ? null : entityChain(ctx.targetEntity(), false);
        };
    }

    @Nullable
    public static List<ClaimPermission> entityChain(Entity target, boolean interact) {
        EntityClassifier.Classification classification = EntityClassifier.classify(target);

        ClaimPermission groupPermission = interact ? classification.groupInteract() : classification.groupAttack();
        if (groupPermission != null) {
            return groupPermission.chain();
        }

        return switch (classification.category()) {
            case PLAYER -> null; // PvP and player interactions remain FTB Chunks' domain
            case EASY_NPC -> (interact ? Permissions.INTERACT_EASY_NPC : Permissions.ATTACK_EASY_NPC).chain();
            // A villager right-click IS trading in vanilla (there is no separate "talk" path), so
            // the interact chain starts at trade_villager; if unset it falls through to
            // interact_villager -> interact_npc -> interact_entity.
            case VILLAGER -> (interact ? Permissions.TRADE_VILLAGER : Permissions.ATTACK_VILLAGER).chain();
            case NPC -> (interact ? Permissions.INTERACT_NPC : Permissions.ATTACK_NPC).chain();
            case HOSTILE_MOB -> (interact ? Permissions.INTERACT_MOB : Permissions.ATTACK_MOB).chain();
            case TAMEABLE_ANIMAL, PASSIVE_ANIMAL, WATER_ANIMAL ->
                    (interact ? Permissions.INTERACT_ANIMAL : Permissions.ATTACK_ANIMAL).chain();
            case AMBIENT_MOB, GOLEM, VEHICLE, DECORATION, GENERIC_ENTITY ->
                    (interact ? Permissions.INTERACT_ENTITY : Permissions.ATTACK_ENTITY).chain();
        };
    }
}
