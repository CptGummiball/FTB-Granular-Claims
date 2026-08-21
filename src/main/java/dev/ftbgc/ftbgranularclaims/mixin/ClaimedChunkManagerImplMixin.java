package dev.ftbgc.ftbgranularclaims.mixin;

import dev.architectury.hooks.level.entity.PlayerHooks;
import dev.ftb.mods.ftbchunks.FTBChunksWorldConfig;
import dev.ftb.mods.ftbchunks.api.ClaimedChunk;
import dev.ftb.mods.ftbchunks.api.ClaimedChunkManager;
import dev.ftb.mods.ftbchunks.api.Protection;
import dev.ftb.mods.ftbchunks.data.ClaimedChunkManagerImpl;
import dev.ftb.mods.ftblibrary.math.ChunkDimPos;
import dev.ftbgc.ftbgranularclaims.api.PermissionDecision;
import dev.ftbgc.ftbgranularclaims.permission.PermissionResolver;
import dev.ftbgc.ftbgranularclaims.permission.PermissionService;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * The single gameplay interception point. Every FTB Chunks protection decision - block break,
 * block place, block interact, item use, entity interact, non-living entity attack, bucket fill -
 * funnels through {@code ClaimedChunkManagerImpl.shouldPreventInteraction(...)}. Injecting here
 * means the granular engine can both grant actions FTB's combined check would deny (e.g. a PUBLIC
 * waystone in a private claim) and deny actions it would allow, while an engine PASS leaves FTB's
 * original behaviour completely untouched.
 *
 * <p>Returning {@code false} makes FTB's own event handlers treat the action as permitted, so the
 * interaction (waystone GUI, Easy NPC dialog, ...) proceeds normally; returning {@code true} runs
 * FTB's usual cancellation path in the calling handler, including its held-item resync.</p>
 */
@Mixin(value = ClaimedChunkManagerImpl.class, remap = false)
public abstract class ClaimedChunkManagerImplMixin {
    @Inject(method = "shouldPreventInteraction", at = @At("HEAD"), cancellable = true, require = 1)
    private void ftbgc$granularDecision(Entity actor, InteractionHand hand, BlockPos pos, Protection protection,
                                        Entity targetEntity, CallbackInfoReturnable<Boolean> cir) {
        if (!(actor instanceof ServerPlayer player) || player.level().isClientSide()) {
            return;
        }

        ClaimedChunkManager manager = (ClaimedChunkManager) (Object) this;
        ClaimedChunk chunk = manager.getChunk(new ChunkDimPos(player.level(), pos));

        // Inspect mode reports (and blocks) regardless of claim state or bypass flags
        if (PermissionService.tryInspectFtbProtection(player, hand, pos, protection, targetEntity, chunk)) {
            cir.setReturnValue(true);
            return;
        }

        // Mirror FTB's own early-outs: admin bypass, disabled protection and fake players stay
        // entirely in FTB's hands - the granular layer never overrides those.
        if (FTBChunksWorldConfig.DISABLE_PROTECTION.get()
                || manager.getBypassProtection(player.getUUID())
                || PlayerHooks.isFake(player)
                || chunk == null) {
            return;
        }

        PermissionResolver.Resolution resolution =
                PermissionService.resolveForFtbProtection(player, hand, pos, protection, targetEntity, chunk);
        if (resolution.decision() == PermissionDecision.ALLOW) {
            cir.setReturnValue(false);
        } else if (resolution.decision() == PermissionDecision.DENY) {
            PermissionService.notifyDenied(player, resolution.matched());
            cir.setReturnValue(true);
        }
        // PASS: fall through to FTB Chunks' original logic
    }
}
