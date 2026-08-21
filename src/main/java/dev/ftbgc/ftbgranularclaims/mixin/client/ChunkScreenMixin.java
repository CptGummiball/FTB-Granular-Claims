package dev.ftbgc.ftbgranularclaims.mixin.client;

import dev.ftb.mods.ftbchunks.client.gui.ChunkScreen;
import dev.ftb.mods.ftblibrary.icon.Icons;
import dev.ftb.mods.ftblibrary.ui.Panel;
import dev.ftb.mods.ftblibrary.ui.SimpleButton;
import dev.ftbgc.ftbgranularclaims.client.gui.GranularClientMenus;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Adds a "Granular Permissions" button to FTB Chunks' claim screen (below the existing map /
 * settings buttons on the left edge). It opens the permission menu for the chunk the player is
 * currently standing in.
 */
@Mixin(value = ChunkScreen.class, remap = false)
public abstract class ChunkScreenMixin {
    @Unique
    private SimpleButton ftbgc$permissionsButton;

    @Inject(method = "addWidgets", at = @At("TAIL"))
    private void ftbgc$addPermissionsButton(CallbackInfo ci) {
        ChunkScreen self = (ChunkScreen) (Object) this;
        ftbgc$permissionsButton = new SimpleButton(self,
                Component.translatable("ftbgranularclaims.gui.granular_permissions"),
                Icons.SHIELD,
                (btn, mouseButton) -> GranularClientMenus.openMenuForCurrentChunk(btn.getGui()));
        ((Panel) self).add(ftbgc$permissionsButton);
    }

    @Inject(method = "alignWidgets", at = @At("TAIL"))
    private void ftbgc$alignPermissionsButton(CallbackInfo ci) {
        ChunkScreen self = (ChunkScreen) (Object) this;
        if (ftbgc$permissionsButton != null) {
            ftbgc$permissionsButton.setPosAndSize(-self.getX() + 2, -self.getY() + 56, 16, 16);
        }
    }
}
