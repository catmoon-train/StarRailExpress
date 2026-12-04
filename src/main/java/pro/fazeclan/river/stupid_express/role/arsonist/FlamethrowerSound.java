package pro.fazeclan.river.stupid_express.role.arsonist;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

/**
 * 喷火音效。
 *
 * <p>纵火犯与其它职业共用同一套：捏住的持续"喷气"声由 {@link #sprayTick} 每 5 tick 放一次，
 * 起手和收手各补一个点火 / 熄火声，让按键有明确的听觉反馈。
 *
 * <p>全部由服务端 {@code level.playSound(null, ...)} 播放：按位置广播，范围内的玩家都能听到，
 * 不额外发包，也不依赖客户端是否看得见特效。
 */
public final class FlamethrowerSound {
    private FlamethrowerSound() {}

    /** 每 5 tick 一次的持续喷火声；音量与音高随机微调，避免机械重复。 */
    public static void sprayTick(ServerLevel level, Player shooter) {
        if (!ArsonistRules.shouldPlaySpraySound(shooter.tickCount)) return;
        BlockPos at = BlockPos.containing(muzzle(shooter));
        float volume = 0.85F + level.random.nextFloat() * 0.15F;
        float pitch = 1.15F + level.random.nextFloat() * 0.12F;
        level.playSound(null, at, SoundEvents.FIRE_AMBIENT, SoundSource.PLAYERS, volume, pitch);
        // 叠一层低沉的噼啪声，让火束听起来更像持续喷射而不是环境火焰。
        level.playSound(null, at, SoundEvents.CAMPFIRE_CRACKLE, SoundSource.PLAYERS, volume * 0.5F, pitch * 0.85F);
    }

    /** 按下扳机：一记点火"呼"声。 */
    public static void sprayStart(ServerLevel level, Player shooter) {
        BlockPos at = BlockPos.containing(muzzle(shooter));
        level.playSound(null, at, SoundEvents.FIRE_AMBIENT, SoundSource.PLAYERS, 1.0F, 0.75F);
        level.playSound(null, at, SoundEvents.BLAZE_SHOOT, SoundSource.PLAYERS, 0.45F, 1.35F);
    }

    /** 松开扳机 / 打空 / 换装：一记熄火声收尾。 */
    public static void sprayStop(ServerLevel level, Player shooter) {
        level.playSound(null, BlockPos.containing(muzzle(shooter)),
                SoundEvents.FIRE_EXTINGUISH, SoundSource.PLAYERS, 0.75F, 1.35F);
    }

    /** 声音跟着枪口走，而不是脚下：激烈移动时听感才和火束位置一致。 */
    private static Vec3 muzzle(Player shooter) {
        Vec3 eye = shooter.getEyePosition();
        Vec3 look = shooter.getLookAngle().normalize();
        Vec3 right = look.cross(new Vec3(0, 1, 0));
        if (right.lengthSqr() < 1.0E-4D) right = new Vec3(1, 0, 0);
        right = right.normalize();
        double hand = shooter.getMainArm() == HumanoidArm.RIGHT ? 1 : -1;
        return eye.add(look.scale(0.75)).add(right.scale(0.3 * hand)).add(0, -0.32, 0);
    }
}
