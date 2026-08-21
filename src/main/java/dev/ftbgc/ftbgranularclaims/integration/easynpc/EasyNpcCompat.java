package dev.ftbgc.ftbgranularclaims.integration.easynpc;

import dev.ftbgc.ftbgranularclaims.FTBGranularClaims;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.Entity;

/**
 * Optional Easy NPC support. Easy NPC is never a required dependency and no Easy NPC class is
 * referenced at compile time.
 *
 * <p>Detection strategy (verified against Easy NPC 7.8.1 sources for 1.21.1):</p>
 * <ol>
 *   <li>Registry namespace check: every Easy NPC entity type (73+ of them, including the
 *       conditional Epic Fight / Cobblemon variants) is registered under the {@code easy_npc}
 *       namespace.</li>
 *   <li>If the mod is loaded, additionally a cached reflective check against the common interface
 *       {@code de.markusbordihn.easynpc.entity.easynpc.EasyNPC}, which every Easy NPC entity class
 *       implements. This also catches third-party NPCs that extend Easy NPC's public API base
 *       classes under a different namespace.</li>
 * </ol>
 */
public final class EasyNpcCompat {
    public static final String MOD_ID = "easy_npc";
    private static final String ENTITY_INTERFACE = "de.markusbordihn.easynpc.entity.easynpc.EasyNPC";

    private static boolean loaded;
    private static Class<?> easyNpcInterface;

    private EasyNpcCompat() {
    }

    public static void init() {
        loaded = FabricLoader.getInstance().isModLoaded(MOD_ID);
        if (loaded) {
            try {
                easyNpcInterface = Class.forName(ENTITY_INTERFACE, false, EasyNpcCompat.class.getClassLoader());
                FTBGranularClaims.LOGGER.info("Easy NPC detected - granular Easy NPC permissions active (interface check available)");
            } catch (ClassNotFoundException e) {
                easyNpcInterface = null;
                FTBGranularClaims.LOGGER.info("Easy NPC detected - granular Easy NPC permissions active (namespace check only)");
            }
        }
    }

    public static boolean isLoaded() {
        return loaded;
    }

    public static boolean isEasyNpc(Entity entity) {
        if (!loaded) {
            return false;
        }
        if (BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()).getNamespace().equals(MOD_ID)) {
            return true;
        }
        return easyNpcInterface != null && easyNpcInterface.isInstance(entity);
    }
}
