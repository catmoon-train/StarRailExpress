package org.agmas.noellesroles.game.modes.breach;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.init.ModEffects;

import java.util.Map;
import java.util.UUID;

/** 每人每轮独立计步。只有服务端确认的触地才有声音，旁听者不必追踪到发声实体。 */
public final class BreachAcoustics {
    public static final int STEP_RANGE = 64, LAND_RANGE = 72;
    private static final double STRIDE = 1.65;
    enum Contact { NONE, STEP, LAND }

    private double distance, lastY = Double.NaN, peak;
    private int air, idle;
    private boolean quiet;

    void reset() {
        distance = 0;
        lastY = Double.NaN;
        air = idle = 0;
        quiet = false;
    }

    Contact sample(double travel, double lastMove, double runSpeed, double y, boolean grounded, boolean crouching) {
        if (crouching || !(travel >= 0 && travel <= .9) || !Double.isFinite(y)
                || !Double.isFinite(lastY) || Math.abs(y - lastY) > 2.5) {
            reset();
            lastY = y;
            return Contact.NONE;
        }
        // 同一刻可能消化多份移动包，静步不能因为合包而变成跑步。留出急停第一帧的减速余量。
        double threshold = runSpeed * (BreachMovement.WALK + .04) + .002;
        boolean walking = travel > .001 && Math.min(travel, lastMove) <= threshold;
        if (!grounded) {
            if (air++ == 0) {
                peak = lastY;
                quiet |= walking;
            }
            peak = Math.max(peak, y);
            lastY = y;
            distance = 0;
            return Contact.NONE;
        }
        lastY = y;
        // 跨半砖、短暂离地不算跳落；真正的落地独占这一拍，原地起跳也能听到。
        boolean landed = air >= 3 && peak - y >= .65;
        boolean silentLanding = quiet;
        air = 0;
        quiet = walking;
        if (landed) return silentLanding ? Contact.NONE : Contact.LAND;
        if (travel <= .001) {
            if (++idle >= 3) distance = 0;
            return Contact.NONE;
        }
        idle = 0;
        if (walking) {
            distance = 0;
            return Contact.NONE;
        }
        distance += travel;
        if (distance < STRIDE) return Contact.NONE;
        distance -= STRIDE;
        return Contact.STEP;
    }

    void tick(ServerPlayer player, double travel, Map<UUID, Operator> roster) {
        if (!player.isAlive() || player.isSpectator() || player.isSilent() || player.isPassenger()
                || player.getAbilities().flying || player.isFallFlying() || player.isInWaterOrBubble()
                || player.isInLava() || player.onClimbable() || player.hasEffect(ModEffects.FOOTSTEP_VANISH)) {
            reset();
            return;
        }
        var contact = sample(travel, player.getKnownMovement().horizontalDistance(), BreachMode.runSpeed(player),
                player.getY(), player.onGround(), player.isShiftKeyDown() || player.isCrouching());
        if (contact == Contact.NONE) return;

        var level = player.serverLevel();
        var floor = player.getOnPos();
        var cover = level.getBlockState(floor.above());
        var state = cover.is(BlockTags.INSIDE_STEP_SOUND_BLOCKS) || cover.is(BlockTags.COMBINATION_STEP_SOUND_BLOCKS)
                ? cover : level.getBlockState(floor);
        if (state.isAir()) return;
        var material = state.getSoundType();
        boolean land = contact == Contact.LAND;
        int range = land ? LAND_RANGE : STEP_RANGE;
        var sound = land ? material.getFallSound() : material.getStepSound();
        // 声源取半格中心、略高于表面，避免声学射线起点埋进地板。不下发身份或连续轨迹。
        var origin = new Vec3(Math.floor(player.getX()*2)*.5 + .25, player.getY() + .15,
                Math.floor(player.getZ()*2)*.5 + .25);
        var data = new CompoundTag();
        data.putDouble("x", origin.x);
        data.putDouble("y", origin.y);
        data.putDouble("z", origin.z);
        data.putBoolean("land", land);
        data.putString("sound", sound.getLocation().toString());
        // 客户端按落脚材质选音，不依赖远处区块或玩家实体。PF 的基础映射以 step 而非 fall 为键。
        data.putString("block", BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString());
        if (land) data.putString("step", material.getStepSound().getLocation().toString());
        data.putFloat("pitch", material.getPitch() * ((land ? .80f : .96f) + player.getRandom().nextFloat()*.08f));
        data.putFloat("volume", Math.clamp(material.getVolume(), 0f, 1f));
        for (var listener : level.players()) {
            var member = roster.get(listener.getUUID());
            if (member == null ? !listener.isSpectator() : !member.online) continue;
            var camera = listener.getCamera();
            if (camera.getEyePosition().distanceToSqr(origin) >= range * range) continue;
            if (camera == player) {
                var own = data.copy();
                own.putBoolean("self", true);
                BreachNet.send(listener, "step", own);
            } else BreachNet.send(listener, "step", data);
        }
    }

    /** 原版大落差时另播玩家摔落声和脚下方块摔落声，只替换声音，不拦截伤害结算。 */
    public static boolean replacesLanding(Player player, SoundEvent event) {
        if (!BreachMode.controlsMovement(player)) return false;
        if (event == SoundEvents.PLAYER_SMALL_FALL || event == SoundEvents.PLAYER_BIG_FALL) return true;
        var pos = BlockPos.containing(player.getX(), player.getY() - .2f, player.getZ());
        return event == player.level().getBlockState(pos).getSoundType().getFallSound();
    }
}
