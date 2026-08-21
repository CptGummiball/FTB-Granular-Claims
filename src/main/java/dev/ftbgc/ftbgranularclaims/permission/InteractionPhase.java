package dev.ftbgc.ftbgranularclaims.permission;

import java.util.ArrayDeque;

/**
 * Server-side, thread-local tracking of the vanilla call path currently being executed.
 *
 * <p>On Fabric, FTB Chunks uses one combined {@code Protection.EDIT_AND_INTERACT_BLOCK} for block
 * breaking, block interaction <em>and</em> block placement, so the {@code Protection} instance
 * alone cannot tell those actions apart. The phase stack disambiguates them:</p>
 *
 * <ul>
 *   <li>{@code ServerPlayerGameMode.useItemOn} → {@link #USE_BLOCK} (a real right-click interaction)</li>
 *   <li>{@code ServerPlayerGameMode.handleBlockBreakAction} → {@link #BREAK} (left-click / digging)</li>
 *   <li>{@code BlockItem.place} → {@link #PLACE} (an actual placement attempt; nested inside USE_BLOCK)</li>
 * </ul>
 *
 * <p>If the current phase is {@link #NONE} (e.g. a third-party mod calling FTB's protection API
 * from an unknown context), the engine stays neutral and leaves the decision to FTB Chunks.</p>
 */
public final class InteractionPhase {
    public enum Phase {
        NONE,
        USE_BLOCK,
        BREAK,
        PLACE
    }

    private static final ThreadLocal<ArrayDeque<Phase>> STACK = ThreadLocal.withInitial(ArrayDeque::new);

    private InteractionPhase() {
    }

    public static void push(Phase phase) {
        STACK.get().push(phase);
    }

    public static void pop() {
        ArrayDeque<Phase> stack = STACK.get();
        if (!stack.isEmpty()) {
            stack.pop();
        }
    }

    /**
     * Called at the head of top-level packet handlers; clears any stale state left behind by an
     * exceptional unwind so a crash in one interaction can never misclassify the next one.
     */
    public static void resetForTopLevel() {
        ArrayDeque<Phase> stack = STACK.get();
        if (!stack.isEmpty()) {
            stack.clear();
        }
    }

    public static Phase current() {
        Phase p = STACK.get().peek();
        return p == null ? Phase.NONE : p;
    }
}
