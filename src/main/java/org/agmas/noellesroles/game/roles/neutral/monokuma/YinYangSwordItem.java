/*
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */

package org.agmas.noellesroles.game.roles.neutral.monokuma;

import io.wifi.starrailexpress.api.data.RoleData;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.util.ParticleFx;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.role_data.neutral.MonokumaRoleData;
import org.joml.Vector3f;

import java.util.List;

/**
 * 阴阳剑 - 黑白狂暴前奏阶段武器
 *
 * - Q键（技能键）：黑白粒子突进（向前冲刺击杀）
 * - 右键点按一下：开始1秒蓄力，自动释放范围伤害
 */
public class YinYangSwordItem extends Item {

    /** 右键蓄力时间 tick (1秒) */
    public static final int CHARGE_TIME = 20;
    /** 右键范围伤害半径 */
    private static final double AOE_RANGE = 3.2;
    /** Q键突进距离 */
    @SuppressWarnings("unused")
    private static final double DASH_DISTANCE = 6.0;

    public YinYangSwordItem(Item.Properties settings) {
        super(settings);
    }

    // ==================== 右键：点按启动蓄力 ====================

    @Override
    public InteractionResultHolder<ItemStack> use(Level world, Player user, InteractionHand hand) {
        ItemStack stack = user.getItemInHand(hand);
        if (!(user instanceof ServerPlayer sp))
            return InteractionResultHolder.pass(stack);
        if (sp.isSpectator())
            return InteractionResultHolder.pass(stack);
        if (sp.getCooldowns().isOnCooldown(this))
            return InteractionResultHolder.pass(stack);

        // 启动蓄力计时器（在 MonokumaRoleData 中管理）
        var comp = RoleData.getNullable(MonokumaRoleData.class, sp);
        if (comp != null && comp.phase == 2 && comp.aoeChargeTimer <= 0) {
            // 起计时 + 挂定身是同一个动作，避免出现「已经在计时但还没定身」的空窗
            comp.beginCharge(sp);
            comp.sync();

            // 蓄力开始音效
            world.playSound(null, sp.getX(), sp.getY(), sp.getZ(),
                    SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 1.0f, 0.5f);
        }

        return InteractionResultHolder.consume(stack);
    }

    /** 蓄力定身的持续时间（tick）：= 蓄力时长 + 一点余量，让最后一帧也不会溜出去。 */
    private static final int FREEZE_DURATION = CHARGE_TIME + 6;

    /**
     * 蓄力期间定身（站着不动）。
     *
     * <p>只使用项目自己的 {@link ModEffects#MOVE_BANED}（移动封印）：
     * 客户端由 {@code MobEffectKeyMixin} 屏蔽跳跃 / 前后左右 / 潜行 / 下蹲键，玩家是真的站住不动；
     * 服务端不依赖原版缓慢，因为原版 {@code LivingEntity} 只在服务端应用效果的属性修饰符
     * （{@code onEffectAdded} / {@code onEffectUpdated} 里都有 {@code isClientSide()} 判断），
     * 拿「缓慢 255」当保险在客户端是无效的。
     *
     * <p><b>续期规则</b>：原版 {@code MobEffectInstance#update} 里「低等级不能覆盖高等级」——
     * 只有等级更高才会替换，等级相同才比时长。所以这里固定用同一个等级 + 同一个时长刷新，
     * 不会被别的同等级效果缩短，也不会有任何多余的状态抖动。
     */
    public static void applyChargeFreeze(ServerPlayer sp) {
        sp.addEffect(new MobEffectInstance(ModEffects.MOVE_BANED, FREEZE_DURATION, 0, true, true, false));
    }

    /**
     * 蓄力结束（或被打断）时解除定身。
     *
     * <p>这里只摘「移动封印」，不动任何其它效果。
     */
    public static void clearChargeFreeze(ServerPlayer sp) {
        sp.removeEffect(ModEffects.MOVE_BANED);
    }

    /**
     * 蓄力过程的持续黑白粒子与音效。
     */
    public static void spawnChargeParticles(ServerPlayer sp, int chargeTimer) {
        ServerLevel serverLevel = sp.serverLevel();
        float progress = 1.0f - ((float) chargeTimer / CHARGE_TIME);
        double radius = 0.65 + progress * 1.35;
        int particleCount = 4 + (int) (progress * 8.0f);
        double baseY = sp.getY() + 1.0 + progress * 0.35;

        // 黑白尘各一个包：原实现是逐颗粒子发包（最多 48 包/tick）
        ParticleFx.burst(serverLevel,
                new DustParticleOptions(new Vector3f(0.02f, 0.02f, 0.02f), 1.0f + progress * 1.2f),
                sp.getX(), baseY, sp.getZ(),
                particleCount, radius * 0.5, 0.7, radius * 0.5, 0.04 + progress * 0.04);

        ParticleFx.burst(serverLevel,
                new DustParticleOptions(new Vector3f(1.0f, 1.0f, 1.0f), 0.9f + progress),
                sp.getX(), baseY, sp.getZ(),
                particleCount, radius * 0.2, 0.7, radius * 0.2, 0.01 + progress * 0.03);

        // 中心聚能火花
        int flashCount = 1 + (int) (progress * 4.0f);
        serverLevel.sendParticles(ParticleTypes.END_ROD,
                sp.getX(), sp.getY() + 1.15, sp.getZ(),
                flashCount,
                0.18 + progress * 0.3,
                0.28 + progress * 0.2,
                0.18 + progress * 0.3,
                0.01);

        if (chargeTimer == CHARGE_TIME / 2 || chargeTimer == 4) {
            serverLevel.playSound(null, sp.getX(), sp.getY(), sp.getZ(),
                    SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS,
                    0.55f + progress * 0.25f, 0.7f + progress * 0.45f);
        }
    }

    // ==================== AOE 释放（由 component tick 调用） ====================

    @Override
    public void inventoryTick(ItemStack itemStack, Level level, Entity entity, int i, boolean bl) {
        if (level.isClientSide && entity instanceof Player player) {
            if (player.getMainHandItem().is(itemStack.getItem())) {
                if (!player.getCooldowns().isOnCooldown(itemStack.getItem())) {
                    player.displayClientMessage(Component
                            .translatable("message.noellesroles.yinyang_dash_tip",
                                    Component.keybind("key.drop").withStyle(ChatFormatting.GREEN),Component.keybind("key.use").withStyle(ChatFormatting.GREEN))
                            .withStyle(ChatFormatting.GOLD), true);
                }
            }
        }
    }

    /**
     * 蓄力完成后自动释放范围攻击并向前冲刺
     */
    public static void releaseAOE(ServerPlayer sp) {
        ServerLevel serverLevel = sp.serverLevel();
        AABB aoe = sp.getBoundingBox().inflate(AOE_RANGE);
        List<Player> targets = serverLevel.getEntitiesOfClass(Player.class, aoe,
                p -> p != sp && GameUtils.isPlayerAliveAndSurvivalIgnoreShitSplit(p));
        int count = 0;
        for (Player target : targets) {
            count++;
            if (count >= 5) // 最多杀5人，避免超模
                break;
            GameUtils.killPlayer(target, true, sp, Noellesroles.id("yinyang_sword_aoe"));
        }

        spawnReleaseBurst(serverLevel, sp);

        // 音效
        serverLevel.playSound(null, sp.getX(), sp.getY(), sp.getZ(),
                SoundEvents.GENERIC_EXPLODE, SoundSource.PLAYERS, 0.85f, 1.35f);
        serverLevel.playSound(null, sp.getX(), sp.getY(), sp.getZ(),
                SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 1.8f, 0.35f);

        // 执行向前冲刺
        performDashAfterCharge(serverLevel, sp);

        // 冷却 3秒
        sp.getCooldowns().addCooldown(sp.getMainHandItem().getItem(), 60);
    }

    /**
     * 蓄力完成后向前冲刺
     * 参考 StalkerKnifeItem 的冲刺逻辑
     */
    private static void performDashAfterCharge(ServerLevel serverLevel, ServerPlayer sp) {
        var comp = RoleData.getNullable(MonokumaRoleData.class, sp);
        if (comp != null) {
            comp.dashAnimTimer = 8;
            comp.sync();
        }

        // 计算冲刺方向（基于玩家朝向）
        Vec3 lookVec = sp.getViewVector(1.0f);

        // 基础冲刺速度
        double dashSpeed = 1.75;

        // 计算冲刺向量（只考虑水平方向）
        Vec3 horizontalLook = new Vec3(lookVec.x, 0, lookVec.z).normalize();
        Vec3 dashVector = horizontalLook.scale(dashSpeed);

        // 应用位移
        sp.setDeltaMovement(dashVector.x, sp.getDeltaMovement().y, dashVector.z);

        // 同步给客户端
        sp.hurtMarked = true;

        // 清除坠落距离，避免摔落伤害
        sp.fallDistance = 0;

        spawnDashTrail(serverLevel, sp, dashVector, true);

        // 播放冲刺音效
        serverLevel.playSound(null, sp.getX(), sp.getY(), sp.getZ(),
                SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 0.8f, 1.2f);
    }

    // ==================== Q键：粒子突进 ====================

    /**
     * 由技能键(Q键)触发的突进攻击（仅冲刺，不击杀）
     */
    public static void performDashAttack(Player user) {
        if (!(user instanceof ServerPlayer sp))
            return;
        if (sp.getCooldowns().isOnCooldown(user.getMainHandItem().getItem()))
            return;

        var comp = RoleData.getNullable(MonokumaRoleData.class, sp);
        if (comp != null) {
            comp.dashAnimTimer = 8;
            comp.sync();
        }

        // 计算冲刺方向（基于玩家朝向）
        Vec3 lookVec = sp.getViewVector(1.0f);

        // 基础冲刺速度
        double dashSpeed = 2.5;

        // 计算冲刺向量（只考虑水平方向）
        Vec3 horizontalLook = new Vec3(lookVec.x, 0, lookVec.z).normalize();
        Vec3 dashVector = horizontalLook.scale(dashSpeed);

        // 应用位移
        sp.setDeltaMovement(dashVector.x, sp.getDeltaMovement().y, dashVector.z);

        // 同步给客户端
        sp.connection.send(new ClientboundSetEntityMotionPacket(sp.getId(), dashVector.scale(0.75f)));

        // 清除坠落距离，避免摔落伤害
        sp.fallDistance = 0;

        ServerLevel serverLevel = sp.serverLevel();

        spawnDashTrail(serverLevel, sp, dashVector, false);

        // 播放冲刺音效
        serverLevel.playSound(null, sp.getX(), sp.getY(), sp.getZ(),
                SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 0.8f, 1.2f);

        // 突进冷却 2秒
        sp.getCooldowns().addCooldown(sp.getMainHandItem().getItem(), 40);
    }

    private static void spawnReleaseBurst(ServerLevel serverLevel, ServerPlayer sp) {
        double centerX = sp.getX();
        double centerY = sp.getY() + 1.0;
        double centerZ = sp.getZ();

        // 中心闪光爆发（增加数量）
        serverLevel.sendParticles(ParticleTypes.FLASH,
                centerX, centerY, centerZ,
                4, 0.0, 0.0, 0.0, 0.0);
        serverLevel.sendParticles(ParticleTypes.EXPLOSION,
                centerX, centerY, centerZ,
                8, 0.5, 0.35, 0.5, 0.0);

        // 扩展环数从4增加到6，扩大范围
        // 按项目的「一次一包、count=N」规范（见 AGENT.md 粒子发包）：整层环合并成两个包
        // （黑层 + 白层），取代原来每点一个包（6 环共 258 个包同 tick 喷出）。
        int ringPoints = 0;
        double maxRadius = 1.2D;
        for (int ring = 0; ring < 6; ring++) {
            ringPoints += 32 + ring * 14;
            maxRadius = 1.2D + ring * 1.05D;
        }
        if (ringPoints > 0) {
            serverLevel.sendParticles(
                    new DustParticleOptions(new Vector3f(0.02f, 0.02f, 0.02f), 1.05f),
                    centerX, centerY, centerZ,
                    ringPoints, maxRadius * 0.55D, 0.15D, maxRadius * 0.55D, 0.06D);
            serverLevel.sendParticles(
                    new DustParticleOptions(new Vector3f(1.0f, 1.0f, 1.0f), 0.95f),
                    centerX, centerY + 0.08D, centerZ,
                    ringPoints, maxRadius * 0.45D, 0.15D, maxRadius * 0.45D, 0.05D);
        }

        // 增加末地棒粒子数量和扩散范围
        serverLevel.sendParticles(ParticleTypes.END_ROD,
                centerX, centerY, centerZ,
                10, 0.75, 0.5, 0.75, 0.08);

        // 添加额外的爆炸冲击波效果（三波合并成一个包）
        serverLevel.sendParticles(
                new DustParticleOptions(new Vector3f(0.5f, 0.5f, 0.5f), 0.8f),
                centerX, centerY, centerZ,
                36, 3.0D, 0.25D, 3.0D, 0.05D);
    }

    private static void spawnDashTrail(ServerLevel serverLevel, ServerPlayer sp, Vec3 dashVector, boolean empowered) {
        int trailCount = empowered ? 28 : 18;
        double sideSpread = empowered ? 0.42 : 0.28;

        for (int i = 0; i < trailCount; i++) {
            double progress = (double) i / trailCount;
            double offsetX = (sp.getRandom().nextDouble() - 0.5) * sideSpread;
            double offsetY = (sp.getRandom().nextDouble() - 0.5) * sideSpread;
            double offsetZ = (sp.getRandom().nextDouble() - 0.5) * sideSpread;

            serverLevel.sendParticles(
                    new DustParticleOptions(new Vector3f(0.0f, 0.0f, 0.0f), empowered ? 1.3f : 1.0f),
                    sp.getX() - dashVector.x * progress + offsetX,
                    sp.getY() + sp.getBbHeight() * 0.5 - dashVector.y * progress + offsetY,
                    sp.getZ() - dashVector.z * progress + offsetZ,
                    1, 0, 0, 0, 0.05);

            serverLevel.sendParticles(
                    new DustParticleOptions(new Vector3f(1.0f, 1.0f, 1.0f), empowered ? 1.25f : 1.0f),
                    sp.getX() - dashVector.x * progress + offsetX * 0.6,
                    sp.getY() + sp.getBbHeight() * 0.5 - dashVector.y * progress + offsetY * 0.6,
                    sp.getZ() - dashVector.z * progress + offsetZ * 0.6,
                    1, 0, 0, 0, 0.05);
        }

        if (empowered) {
            serverLevel.sendParticles(ParticleTypes.END_ROD,
                    sp.getX(), sp.getY() + 1.1, sp.getZ(),
                    10, 0.35, 0.25, 0.35, 0.05);
        }
    }
}
