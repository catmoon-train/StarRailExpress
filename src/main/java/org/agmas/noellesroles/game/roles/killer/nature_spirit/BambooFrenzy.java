package org.agmas.noellesroles.game.roles.killer.nature_spirit;

import io.wifi.starrailexpress.api.RoleTeam;
import io.wifi.starrailexpress.api.data.RoleDataContext;
import io.wifi.starrailexpress.api.impl.SimpleRoleData;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerPsychoComponent;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.network.packet.CustomParticleS2CPayload.Entry;
import io.wifi.starrailexpress.traindummy.TrainDummyCombat;
import io.wifi.starrailexpress.traindummy.TrainDummyEntity;
import io.wifi.starrailexpress.util.ParticleFx;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.game.roles.killer.dream.DreamHealthComponent;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.agmas.noellesroles.game.roles.killer.nature_spirit.BambooStrike.RADIUS;

/** 只保存本波枪线，疯魔时长、护盾和中断交给通用疯魔组件。 */
public final class BambooFrenzy extends SimpleRoleData {
    public static final ResourceLocation FX = Noellesroles.id("nature_frenzy");
    private static final ResourceLocation REASON = Noellesroles.id("bamboo_spear");
    static final int DURATION = 15 * 20;
    private static final int INTERVAL = 3 * 20;
    private static final int COUNT = 56;
    private final List<BambooStrike> strikes = new ArrayList<>(COUNT);
    private final Set<UUID> hit = new HashSet<>();

    public BambooFrenzy(RoleDataContext context) {
        super(context);
    }

    @Override
    public void serverTick() {
        if (!(player instanceof ServerPlayer owner)) return;
        int remaining = SREPlayerPsychoComponent.KEY.get(owner).getPsychoTicks();
        if (remaining <= 0 || remaining > DURATION || !GameUtils.isPlayerAliveAndSurvival(owner)) {
            if (!strikes.isEmpty()) clear();
            return;
        }
        // 在组件首次扣时后起波，不依赖两个组件的 tick 先后顺序。
        int age = (DURATION - remaining - 1) % INTERVAL;
        if (age == 0) launch(owner);
        if (age > BambooStrike.WARNING && age <= BambooStrike.WARNING + BambooStrike.THRUST) {
            resolve(owner, age);
            if (age == BambooStrike.WARNING + BambooStrike.THRUST) clear();
        }
    }

    private void launch(ServerPlayer owner) {
        clear();
        Vec3 center = owner.getEyePosition().add(0, -0.55, 0);
        var random = owner.getRandom();
        List<Entry> effects = new ArrayList<>(COUNT);
        int[] faces = new int[6];
        // 只对地形采样，不读取目标。先在可见水平截面取点，再向两侧找本房间的表面。
        for (int i = 0; i < COUNT * 2 && strikes.size() < COUNT; i++) {
            double angle = random.nextDouble() * Math.PI * 2;
            Vec3 radial = new Vec3(Math.cos(angle), 0, Math.sin(angle));
            double limit = center.distanceTo(clip(owner, center, center.add(radial.scale(RADIUS))).getLocation());
            if (limit < 0.2) continue;
            Vec3 offset = radial.scale((limit - 0.1) * Math.sqrt(random.nextDouble()));
            Vec3 point = center.add(offset);
            double yaw = random.nextDouble() * Math.PI * 2;
            double slope = switch (i % 4) {
                case 0 -> -1.0 - random.nextDouble() * 3;
                case 1 -> 1.0 + random.nextDouble() * 3;
                default -> random.nextDouble() * 0.6 - 0.3;
            };
            Vec3 axis = new Vec3(Math.cos(yaw), slope, Math.sin(yaw)).normalize();
            BlockHitResult surface = clip(owner, point, point.add(axis.scale(BambooStrike.reach(offset, axis))));
            if (surface.getType() == HitResult.Type.MISS) continue;
            Vec3 start = surface.getLocation().subtract(axis.scale(0.025));
            Vec3 opposite = point.subtract(axis.scale(BambooStrike.reach(offset, axis.reverse())));
            Vec3 end = clip(owner, point, opposite).getLocation();
            if (start.distanceToSqr(end) < 0.64 || !visible(owner, center, start)) continue;
            if (!visible(owner, center, end.lerp(point, 0.01))) end = point;
            if (start.distanceToSqr(end) < 0.64) continue;
            strikes.add(new BambooStrike(start, end));
            // 每个朝向最多两个分身，所有竹枪合包。相对位移避免远坐标下浮点精度丢失。
            Direction face = surface.getDirection();
            int index = face.get3DDataValue();
            Vec3 delta = end.subtract(start);
            effects.add(Entry.at(FX, start.x, start.y, start.z, BambooStrike.LIFETIME,
                    (float) delta.x, (float) delta.y, (float) delta.z, owner.getId(),
                    faces[index]++ < 2 ? index : -1));
        }
        ParticleFx.sendCustomBatch(owner.serverLevel(), center, effects);
    }

    private void resolve(ServerPlayer owner, int age) {
        var level = owner.serverLevel();
        var game = SREGameWorldComponent.KEY.get(level);
        for (Entity target : level.getEntities(owner, owner.getBoundingBox().inflate(RADIUS),
                e -> e instanceof ServerPlayer || e instanceof TrainDummyEntity)) {
            if (hit.contains(target.getUUID()) || owner.distanceToSqr(target) > RADIUS * RADIUS) continue;
            if (target instanceof ServerPlayer sp && (!GameUtils.isPlayerAliveAndSurvival(sp)
                    || RoleTeam.isKillerTeamReal(game.getRole(sp)))) continue;
            if (target instanceof TrainDummyEntity dummy && !dummy.canReceiveHits()) continue;
            Vec3 middle = target.getBoundingBox().getCenter();
            if (!visible(owner, owner.getEyePosition(), middle)) continue;
            int damage = 0;
            for (BambooStrike strike : strikes) {
                int amount = strike.damage(target.getBoundingBox(), age);
                // 预警后关门也能躲过。只在枪尖扫到时复查，避免逐根逐帧射线检测。
                if (amount > damage && visible(owner, strike.start(), middle)) damage = amount;
                if (damage == 10) break;
            }
            if (damage == 0) continue;
            hit.add(target.getUUID()); // 格挡或护盾也只消耗一次，不让后续重叠的枪线补刀。
            boolean hurt = target instanceof ServerPlayer sp
                    ? DreamHealthComponent.KEY.get(sp).hurt(owner, damage, REASON)
                    : TrainDummyCombat.applyVirtualDamage((TrainDummyEntity) target, owner, damage, REASON, false, false);
            if (hurt) level.playSound(null, middle.x, middle.y, middle.z, SoundEvents.PLAYER_ATTACK_CRIT,
                    SoundSource.PLAYERS, 0.7f, 1.2f);
        }
    }

    private static BlockHitResult clip(ServerPlayer owner, Vec3 from, Vec3 to) {
        return owner.level().clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, owner));
    }

    private static boolean visible(ServerPlayer owner, Vec3 from, Vec3 to) {
        return clip(owner, from, to).getType() == HitResult.Type.MISS;
    }

    @Override public void clear() {
        strikes.clear();
        hit.clear();
    }

    // 瞬时枪线只按波发给附近玩家，职业数据不再广播一份。
    @Override public void writeToSyncNbt(CompoundTag tag, HolderLookup.Provider registries) {}
    @Override public void readFromSyncNbt(CompoundTag tag, HolderLookup.Provider registries) {}
}
