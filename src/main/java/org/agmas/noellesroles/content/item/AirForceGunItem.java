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

package org.agmas.noellesroles.content.item;

import io.wifi.starrailexpress.content.item.api.SREItemProperties.DropRevolverWhenDead;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.index.TMMSounds;
import io.wifi.starrailexpress.client.SREClient;
import io.wifi.starrailexpress.client.particle.HandParticle;
import io.wifi.starrailexpress.client.render.TMMRenderLayers;
import io.wifi.starrailexpress.compat.CrosshairaddonsCompat;
import io.wifi.StarRailExpressID;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.game.roles.killer.dream.DreamHealthComponent;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.packet.AirForceShootPayload;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/**
 * 空军的制式枪械（战术冲锋枪 / 反器材重狙）。
 *
 * <p>
 * 两把枪共用同一套射击管线：客户端只在瞄准后发一个 {@code AirForceShootPayload}，
 * 真正的弹道、贯穿与伤害全部由服务端结算（{@link #fire(ServerPlayer, AirForceGunItem, ItemStack)}）。
 * 伤害一律扣<b>虚拟血量</b>（{@link DreamHealthComponent}），死因使用现成的
 * {@code gun_shot}（子弹），因此天然享有小脑误杀惩罚。
 *
 * <p>
 * 弹匣写在物品堆的 {@code ammo} 标签里（未写过标签视为满弹匣）；
 * 打空后再使用一次即开始换弹：直接补满弹匣并进入换弹冷却。
 * 持有者死亡时实现 {@link DropRevolverWhenDead}，自动掉落为左轮手枪。
 */
public class AirForceGunItem extends Item implements DropRevolverWhenDead {

    /** 弹匣余弹的 NBT 键。 */
    public static final String TAG_AMMO = "ammo";

    /**
     * 枪械数值。
     *
     * @param magSize                弹匣容量
     * @param fireIntervalTicks      两发之间的间隔（刻）
     * @param reloadTicks            换弹耗时（刻）
     * @param bodyDamage             躯干伤害（虚拟血量）
     * @param headDamage             爆头伤害（虚拟血量）
     * @param penetration            贯穿人数
     * @param range                  射程（格）
     * @param headshotPiercesShields 爆头是否无视一切护盾并直接致死（反器材重狙）
     * @param fireVolume             开火音量
     * @param firePitch              开火音高
     */
    public record Spec(int magSize, int fireIntervalTicks, int reloadTicks, int bodyDamage, int headDamage,
                       int penetration, double range, boolean headshotPiercesShields, float fireVolume,
                       float firePitch) {
    }

    /** 爆头判定阈值：命中点高于脚部 72% 身高即视为爆头（与其余枪械一致）。 */
    private static final double HEADSHOT_RATIO = 0.72D;

    /**
     * 战术冲锋枪：伤害 5、爆头 7、贯穿 1、弹匣 15；换弹 130 刻、射速 2 刻（沿用生化模式 MP-X 的换弹与射速）。
     */
    public static final Spec SMG_SPEC = new Spec(15, 2, 130, 5, 7, 1, 26.0D, false, 0.9F, 1.2F);

    /**
     * 反器材重狙：伤害 20、爆头 40（爆头无视护盾并直接致死）、贯穿 2、弹匣 2；
     * 换弹 95 刻、射速在 AMR-50 原有 28 刻基础上延长 2.5 秒（共 78 刻）。
     */
    public static final Spec AMR_SPEC = new Spec(2, 78, 95, 20, 40, 2, 64.0D, true, 1.4F, 0.65F);
    private final Spec spec;

    public AirForceGunItem(Properties properties, Spec spec) {
        super(properties);
        this.spec = spec;
    }

    public Spec spec() {
        return spec;
    }

    /** 当前弹匣余弹；未写过标签时视为满弹匣。 */
    public int ammo(ItemStack stack) {
        CompoundTag tag = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        if (!tag.contains(TAG_AMMO)) {
            return spec.magSize();
        }
        return Math.max(0, Math.min(spec.magSize(), tag.getInt(TAG_AMMO)));
    }

    /** 写入弹匣余弹。 */
    public void setAmmo(ItemStack stack, int ammo) {
        CompoundTag tag = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        tag.putInt(TAG_AMMO, Math.max(0, Math.min(spec.magSize(), ammo)));
    }

    @Override
    public @NotNull InteractionResultHolder<ItemStack> use(@NotNull Level world, @NotNull Player user,
            @NotNull InteractionHand hand) {
        ItemStack stack = user.getItemInHand(hand);
        if (user.isSpectator() || user.hasEffect(ModEffects.USED_BANED)) {
            return InteractionResultHolder.fail(stack);
        }
        if (world.isClientSide) {
            if (user.getCooldowns().isOnCooldown(this)) {
                return InteractionResultHolder.fail(stack);
            }
            final var gameComponent = SREClient.gameComponent;
            if (gameComponent != null) {
                final var role = gameComponent.getRole(user);
                if (role != null && !role.onUseGun(user)) {
                    return InteractionResultHolder.fail(stack);
                }
            }
            HitResult collision = aim(world, user);
            Entity target = collision instanceof EntityHitResult entityHit ? entityHit.getEntity() : null;
            ClientPlayNetworking.send(new AirForceShootPayload(target == null ? -1 : target.getId()));
            CrosshairaddonsCompat.arrowHit();
            user.setXRot(user.getXRot() - 2.0F);
            spawnHandParticle();
            boolean empty = ammo(stack) <= 0;
            world.playSound(user, user.getX(), user.getEyeY(), user.getZ(),
                    empty ? TMMSounds.ITEM_REVOLVER_CLICK : TMMSounds.ITEM_REVOLVER_SHOOT, SoundSource.PLAYERS,
                    empty ? 0.5F : spec.fireVolume(), empty ? 1.0F : spec.firePitch());
            return InteractionResultHolder.consume(stack);
        }
        return InteractionResultHolder.consume(stack);
    }

    /** 客户端瞄准用：沿视线取最前面的可命中实体（含载具优先级修正）。 */
    public static HitResult aim(Level level, Player user) {
        HitResult hit = ProjectileUtil.getHitResultOnViewVector(user,
                entity -> entity instanceof Player player && GameUtils.isPlayerAliveAndSurvival(player),
                64.0D);
        return org.agmas.noellesroles.vehicle.VehicleGunfire.prefer(user, hit, 64.0D, true);
    }

    public static void spawnHandParticle() {
        HandParticle handParticle = (new HandParticle())
                .setTexture(StarRailExpressID.watheId("textures/particle/gunshot.png"))
                .setPos(0.1F, 0.275F, -0.2F).setMaxAge(3.0F).setSize(0.5F).setVelocity(0.0F, 0.0F, 0.0F)
                .setLight(15, 15).setAlpha(new float[] { 1.0F, 0.1F }).setRenderLayer(TMMRenderLayers::additive);
        SREClient.handParticleManager.spawn(handParticle);
    }

    /** 打空后换弹：补满弹匣并进入换弹冷却。 */
    public void reload(ServerPlayer player, ItemStack stack) {
        ItemStack updated = stack.copy();
        setAmmo(updated, spec.magSize());
        player.setItemInHand(InteractionHand.MAIN_HAND, updated);
        player.getCooldowns().addCooldown(this, spec.reloadTicks());
        player.level().playSound(null, player.getX(), player.getEyeY(), player.getZ(),
                TMMSounds.ITEM_REVOLVER_CLICK, SoundSource.PLAYERS, 0.6F, 0.85F);
        player.displayClientMessage(
                Component.translatable("message.noellesroles.airforce.reloaded", spec.magSize()), true);
    }

    /**
     * 服务端开火结算：扣一发弹、进入射速冷却，再沿视线做一次贯穿命中判定。
     *
     * @return 这一发是否真的打出去了（弹匣为空时会改为换弹并返回 false）
     */
    public boolean fire(ServerPlayer shooter, ServerPlayer target, ItemStack stack) {
        int ammo = ammo(stack);
        if (ammo <= 0) {
            reload(shooter, stack);
            return false;
        }
        ItemStack updated = stack.copy();
        setAmmo(updated, ammo - 1);
        shooter.setItemInHand(InteractionHand.MAIN_HAND, updated);
        shooter.getCooldowns().addCooldown(this, Math.max(1, spec.fireIntervalTicks()));
        traceDamage(shooter, spec);
        if (target != null) {
            org.agmas.noellesroles.content.item.SpecialWeaponHitFeedback.hit(shooter, target);
        }
        for (ServerPlayer tracking : net.fabricmc.fabric.api.networking.v1.PlayerLookup.tracking(shooter)) {
            io.wifi.starrailexpress.network.PacketTracker.sendToClient(tracking,
                    new io.wifi.starrailexpress.network.original.ShootMuzzleS2CPayload(shooter.getId()));
        }
        io.wifi.starrailexpress.network.PacketTracker.sendToClient(shooter,
                new io.wifi.starrailexpress.network.original.ShootMuzzleS2CPayload(shooter.getId()));
        yieldFireSound(shooter, spec);
        return true;
    }

    private static void yieldFireSound(ServerPlayer shooter, Spec spec) {
        shooter.level().playSound(null, shooter.getX(), shooter.getEyeY(), shooter.getZ(),
                TMMSounds.ITEM_REVOLVER_SHOOT, SoundSource.PLAYERS, spec.fireVolume(), spec.firePitch());
    }

    private record HitCandidate(ServerPlayer player, double distance, Vec3 pos) {
    }

    /** 沿视线结算：墙体截断 → 沿途玩家按距离排序 → 前 N 个（贯穿数）逐个扣虚拟血量。 */
    private static void traceDamage(ServerPlayer shooter, Spec spec) {
        ServerLevel level = shooter.serverLevel();
        Vec3 eye = shooter.getEyePosition();
        Vec3 dir = shooter.getViewVector(1.0F).normalize();
        Vec3 maxEnd = eye.add(dir.scale(spec.range()));
        BlockHitResult wall = level.clip(new ClipContext(eye, maxEnd, ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE, shooter));
        Vec3 end = wall.getType() == HitResult.Type.MISS ? maxEnd : wall.getLocation();

        List<HitCandidate> hits = new ArrayList<>();
        AABB sweep = new AABB(eye, end).inflate(0.5D);
        for (ServerPlayer candidate : level.getEntitiesOfClass(ServerPlayer.class, sweep)) {
            if (candidate == shooter || !GameUtils.isPlayerAliveAndSurvival(candidate)) {
                continue;
            }
            Optional<Vec3> clip = candidate.getBoundingBox().inflate(0.14D).clip(eye, end);
            if (clip.isEmpty()) {
                continue;
            }
            Vec3 pos = clip.get();
            hits.add(new HitCandidate(candidate, eye.distanceTo(pos), pos));
        }
        hits.sort(Comparator.comparingDouble(HitCandidate::distance));

        int maxHits = Math.min(Math.max(1, spec.penetration()), hits.size());
        for (int i = 0; i < maxHits; i++) {
            HitCandidate hit = hits.get(i);
            ServerPlayer victim = hit.player();
            boolean headshot = hit.pos().y >= victim.getY() + victim.getBbHeight() * HEADSHOT_RATIO;
            int damage = headshot ? spec.headDamage() : spec.bodyDamage();
            boolean pierce = headshot && spec.headshotPiercesShields();
            DreamHealthComponent health = DreamHealthComponent.KEY.get(victim);
            health.hurt(shooter, damage, GameConstants.DeathReasons.GUN_SHOT, pierce);
            // 爆头必杀：即使对方有额外虚拟血量上限，也直接判死。
            if (pierce && GameUtils.isPlayerAliveAndSurvival(victim)) {
                health.setHealth(0);
                health.sync();
                GameUtils.forceKillPlayer(victim, true, shooter, GameConstants.DeathReasons.GUN_SHOT);
            }
        }
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable(getDescriptionId() + ".tooltip").withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("item.noellesroles.airforce_gun.ammo",
                ammo(stack), spec.magSize()).withStyle(ChatFormatting.AQUA));
        super.appendHoverText(stack, context, tooltip, flag);
    }
}
