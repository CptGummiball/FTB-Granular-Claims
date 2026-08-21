package dev.ftbgc.ftbgranularclaims.mixin;

import dev.ftbgc.ftbgranularclaims.permission.InteractionPhase;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.context.BlockPlaceContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Marks an actual block placement attempt (nested inside the USE_BLOCK phase). Only inside this
 * phase does the granular engine treat FTB's combined block protection as PLACE_BLOCK - simply
 * holding a BlockItem while right-clicking a waystone or door no longer triggers placement rules.
 */
@Mixin(BlockItem.class)
public abstract class BlockItemMixin {
    @Inject(method = "place(Lnet/minecraft/world/item/context/BlockPlaceContext;)Lnet/minecraft/world/InteractionResult;", at = @At("HEAD"))
    private void ftbgc$pushPlace(BlockPlaceContext context, CallbackInfoReturnable<InteractionResult> cir) {
        InteractionPhase.push(InteractionPhase.Phase.PLACE);
    }

    @Inject(method = "place(Lnet/minecraft/world/item/context/BlockPlaceContext;)Lnet/minecraft/world/InteractionResult;", at = @At("RETURN"))
    private void ftbgc$popPlace(BlockPlaceContext context, CallbackInfoReturnable<InteractionResult> cir) {
        InteractionPhase.pop();
    }
}
