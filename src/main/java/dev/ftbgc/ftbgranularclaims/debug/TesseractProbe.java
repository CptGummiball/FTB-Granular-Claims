package dev.ftbgc.ftbgranularclaims.debug;

import com.mojang.brigadier.context.CommandContext;
import dev.ftbgc.ftbgranularclaims.permission.PermissionService;
import net.fabricmc.fabric.api.lookup.v1.block.BlockApiLookup;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidStorage;
import net.fabricmc.fabric.api.transfer.v1.item.ItemStorage;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.arguments.coordinates.BlockPosArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;

import java.lang.reflect.Method;
import java.util.List;
import java.util.Set;

/** Read-only probe for the common Tesseract path used by items, fluids and energy. */
public final class TesseractProbe {
    private static final String TESSERACT_ENTITY = "com.supermartijn642.tesseract.TesseractBlockEntity";
    private static final String CHANNEL_TYPE = "com.supermartijn642.tesseract.EnumChannelType";

    private TesseractProbe() {
    }

    public static int run(CommandContext<CommandSourceStack> context) {
        ServerLevel level = context.getSource().getLevel();
        BlockPos pos = BlockPosArgument.getBlockPos(context, "pos");
        if (!level.hasChunkAt(pos)) {
            output(context, "Chunk at " + pos.toShortString() + " is not loaded");
            return 0;
        }

        BlockEntity entity = level.getBlockEntity(pos);
        boolean claimed = PermissionService.claimedChunkAt(level, pos) != null;
        output(context, "Position " + pos.toShortString() + ", claimed=" + claimed
                + ", block entity=" + (entity == null ? "none" : entity.getClass().getName()));
        if (entity == null || !TESSERACT_ENTITY.equals(entity.getClass().getName())) {
            output(context, "This position does not contain the expected Tesseract block entity");
            return 0;
        }

        try {
            Object reference = call(entity, "getReference");
            output(context, "Reference=" + (reference == null ? "missing" : "present")
                    + (reference == null ? "" : ", accessible=" + call(reference, "canBeAccessed")));
            Class<?> typeClass = Class.forName(CHANNEL_TYPE);
            for (Object type : typeClass.getEnumConstants()) {
                String name = ((Enum<?>) type).name();
                String capability = switch (name) {
                    case "ITEMS" -> "getSurroundingItemCapabilities";
                    case "FLUID" -> "getSurroundingFluidCapabilities";
                    case "ENERGY" -> "getSurroundingEnergyCapabilities";
                    default -> null;
                };
                if (capability == null) {
                    continue;
                }
                Object channel = reference == null ? null : call(reference, "getChannel", typeClass, type);
                int id = (int) call(entity, "getChannelId", typeClass, type);
                boolean send = (boolean) call(entity, "canSend", typeClass, type);
                boolean receive = (boolean) call(entity, "canReceive", typeClass, type);
                int localNeighbors = size(call(entity, capability));
                int exposed = switch (name) {
                    case "ITEMS" -> sides(ItemStorage.SIDED, level, pos);
                    case "FLUID" -> sides(FluidStorage.SIDED, level, pos);
                    default -> energySides(level, pos);
                };
                output(context, name + " channel=" + id + " send=" + send + " receive=" + receive
                        + " sided API=" + exposed + "/6 local neighbors=" + localNeighbors);
                if (channel != null) {
                    reportReferences(context, channel, "sendingTesseracts", capability);
                    reportReferences(context, channel, "receivingTesseracts", capability);
                }
            }
        } catch (ReflectiveOperationException | LinkageError | RuntimeException error) {
            output(context, "Probe failed: " + error.getClass().getSimpleName() + ": " + error.getMessage());
            return 0;
        }
        return 1;
    }

    private static void reportReferences(CommandContext<CommandSourceStack> context, Object channel,
                                         String fieldName, String capability) throws ReflectiveOperationException {
        Set<?> references = (Set<?>) channel.getClass().getField(fieldName).get(channel);
        int accessible = 0;
        int neighbors = 0;
        for (Object reference : references) {
            if ((boolean) call(reference, "canBeAccessed")) {
                accessible++;
                Object entity = call(reference, "getTesseract");
                if (entity != null) {
                    neighbors += size(call(entity, capability));
                }
            } else {
                output(context, "  inaccessible " + fieldName + ": " + call(reference, "getDimension")
                        + " " + call(reference, "getPos"));
            }
        }
        output(context, "  " + fieldName + "=" + references.size() + " accessible=" + accessible
                + " adjacent storages=" + neighbors);
    }

    private static Object call(Object target, String method) throws ReflectiveOperationException {
        return target.getClass().getMethod(method).invoke(target);
    }

    private static Object call(Object target, String method, Class<?> parameter, Object value)
            throws ReflectiveOperationException {
        Method found = target.getClass().getMethod(method, parameter);
        return found.invoke(target, value);
    }

    private static int size(Object value) {
        return value instanceof List<?> list ? list.size() : -1;
    }

    private static <T> int sides(BlockApiLookup<T, Direction> lookup, ServerLevel level, BlockPos pos) {
        int count = 0;
        for (Direction direction : Direction.values()) {
            if (lookup.find(level, pos, direction) != null) {
                count++;
            }
        }
        return count;
    }

    @SuppressWarnings("unchecked")
    private static int energySides(ServerLevel level, BlockPos pos) throws ReflectiveOperationException {
        Object lookup = Class.forName("team.reborn.energy.api.EnergyStorage").getField("SIDED").get(null);
        return sides((BlockApiLookup<Object, Direction>) lookup, level, pos);
    }

    private static void output(CommandContext<CommandSourceStack> context, String message) {
        context.getSource().sendSuccess(() -> Component.literal("[Tesseract] " + message), false);
    }
}
