package org.agmas.noellesroles.client.dream;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;

/** 以实际地面位移计步，梦境演员未加入世界，声音仅交给本地混音器。 */
@Environment(EnvType.CLIENT)
final class DreamSteps {
    static final double STRIDE = 1.55D;
    private double travel;
    private boolean left;

    void reset() {
        travel = 0;
    }

    void advance(Entity actor, double distance, boolean quiet, float gain) {
        if (!TrueDreamClient.isImmersed() || distance < 0.003 || distance > 0.65) return;
        travel += distance;
        if (travel < STRIDE) return;
        travel -= STRIDE;
        left = !left;
        if (quiet) return;
        var level = actor.level();
        BlockPos floor = BlockPos.containing(actor.getX(), actor.getY() - 0.04D, actor.getZ());
        var state = level.getBlockState(floor);
        if (state.isAir() || state.getCollisionShape(level, floor).isEmpty()) return;
        var sound = state.getSoundType();
        float pitch = sound.getPitch() * (left ? 0.96F : 1.02F);
        TrueDreamClient.playDreamSound(sound.getStepSound(), SoundSource.PLAYERS, actor.position(),
                sound.getVolume() * gain, pitch);
    }
}
