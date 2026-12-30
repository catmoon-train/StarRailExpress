package io.wifi.starrailexpress.game.modes.funny.nianshou;

import io.wifi.starrailexpress.cca.AreasWorldComponent;
import io.wifi.starrailexpress.util.ParticleFx;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Predicate;

/** 地图烟花只作展示，不是可发射的掉落物。服务端校验距离和视线后直接记入本人枪械。 */
final class NianSupplies {
    private static final int LIFETIME = 45 * 20;
    private final ServerLevel level;
    private final AABB bounds;
    private final NianSpawnScan.World floor;
    private final List<Rocket> drops = new ArrayList<>();
    private final int limit, batch;
    private long nextWave;
    private int toPlace;

    NianSupplies(ServerLevel level, int hunters) {
        this.level = level;
        bounds = AreasWorldComponent.KEY.get(level).getPlayArea();
        floor = new NianSpawnScan.World(level, List.of());
        limit = Math.clamp(hunters * 2, 4, 48);
        batch = Math.ceilDiv(hunters, 2);
    }

    void tick(long now, Map<UUID, NianGun> guns, Predicate<ServerPlayer> alive) {
        if (now % 4 != 0) return;
        var hunters = new ArrayList<ServerPlayer>();
        for (ServerPlayer player : level.players()) {
            NianGun gun = guns.get(player.getUUID());
            // 弹药会反复消耗。即使全队暂时满弹，地图上的余量也应保留到过期。
            if (gun != null && alive.test(player)) hunters.add(player);
        }
        if (hunters.isEmpty()) {
            clear();
            return;
        }
        var it = drops.iterator();
        while (it.hasNext()) {
            Rocket rocket = it.next();
            if (now >= rocket.expires || rocket.isRemoved() || !level.hasChunkAt(rocket.blockPosition())) {
                rocket.discard();
                it.remove();
                continue;
            }
            for (ServerPlayer hunter : hunters) {
                if (hunter.distanceToSqr(rocket) > 1.65 * 1.65 || !hunter.hasLineOfSight(rocket)) continue;
                if (!guns.get(hunter.getUUID()).collect(hunter)) continue;
                it.remove();
                rocket.discard();
                ParticleFx.sphere(level, ParticleTypes.FIREWORK, rocket.position(), 6, .22, .025);
                level.playSound(null, rocket.blockPosition(), SoundEvents.ITEM_PICKUP, SoundSource.PLAYERS, .45f, 1.35f);
                break;
            }
        }
        if (now >= nextWave) {
            toPlace = Math.min(limit - drops.size(), nextWave == 0 ? limit : batch);
            nextWave = now + 8 * 20;
        }
        // 一波分散到多帧投放；极窄地图也不做全图扫描或强制加载。
        for (int tries = 0, placed = 0; toPlace > 0 && tries < 8 && placed < 3; tries++) {
            ServerPlayer anchor = hunters.get(level.random.nextInt(hunters.size()));
            int dx = level.random.nextInt(19) - 9, dz = level.random.nextInt(19) - 9;
            if (dx * dx + dz * dz < 9) continue;
            Vec3 feet = NianSpawnSpace.supplySite(floor, bounds, anchor.position(), dx, dz);
            if (feet == null || crowded(feet, hunters)) continue;
            var rocket = new Rocket(level, feet, now + LIFETIME);
            if (level.addFreshEntity(rocket)) {
                drops.add(rocket);
                toPlace--;
                placed++;
            }
        }
    }

    private boolean crowded(Vec3 feet, List<ServerPlayer> hunters) {
        for (Rocket rocket : drops) if (rocket.distanceToSqr(feet) < 6.25) return true;
        for (ServerPlayer hunter : hunters) if (hunter.distanceToSqr(feet) < 4) return true;
        return false;
    }

    void clear() {
        drops.forEach(Rocket::discard);
        drops.clear();
    }

    private static final class Rocket extends Display.ItemDisplay {
        final long expires;
        Rocket(ServerLevel level, Vec3 feet, long expires) {
            super(EntityType.ITEM_DISPLAY, level);
            this.expires = expires;
            setPos(feet.x, feet.y + .68, feet.z);
            setItemStack(NianSight.supply());
            setItemTransform(ItemDisplayContext.NONE);
            setBillboardConstraints(Display.BillboardConstraints.VERTICAL);
            // 发光由讨伐者自己的直觉通道决定，不让年兽通过补给消失追踪拾取者。
            setViewRange(2.0f);
        }
        @Override public boolean shouldBeSaved() { return false; }
    }
}
