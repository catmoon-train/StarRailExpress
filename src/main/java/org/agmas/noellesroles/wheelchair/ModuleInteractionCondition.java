package org.agmas.noellesroles.wheelchair;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import java.util.HashMap;
import java.util.Map;
import static org.agmas.noellesroles.wheelchair.ChairData.*;

public interface ModuleInteractionCondition {
    enum Result { WAIT, COMPLETE, CANCEL }
    record Context(ServerPlayer player, ModularWheelchairEntity chair, String slot, InteractionHand hand, Gate gate) {}
    default Result begin(Context context) { return Result.WAIT; }
    Result tick(Context context, int elapsed);
    default Result input(Context context, String input) { return Result.WAIT; }
    default void cancel(Context context) {}

    final class Registry {
        private static final Map<String, ModuleInteractionCondition> CONDITIONS = new HashMap<>();
        static { register("timed", (ctx, elapsed) -> elapsed >= ctx.gate().ticks() ? Result.COMPLETE : Result.WAIT); }
        public static void register(String id, ModuleInteractionCondition condition) {
            if (CONDITIONS.putIfAbsent(id, condition) != null) throw new IllegalArgumentException(id);
        }
        public static ModuleInteractionCondition find(String id) { return CONDITIONS.get(id); }
    }
}
