package org.agmas.noellesroles.game.modes.breach;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** 每场比赛独立持有；展示实体不参与原版拾取，也不随区块保存。 */
final class GearDrops {
    private static final double REACH = 1.25;
    private final ServerLevel level;
    private final List<Drop> drops = new ArrayList<>();

    private record Drop(Display.ItemDisplay display, Arsenal gun, int loaded, int spare,
                        UUID owner, long ownerReady) {}

    private static final class GearDisplay extends Display.ItemDisplay {
        GearDisplay(ServerLevel level, Arsenal gun, Vec3 pos) {
            super(EntityType.ITEM_DISPLAY, level);
            setPos(pos);
            setItemStack(Operator.gearStack(gun));
            setItemTransform(ItemDisplayContext.GROUND);
            setBillboardConstraints(Display.BillboardConstraints.VERTICAL);
        }
        @Override public boolean shouldBeSaved() { return false; }
    }

    GearDrops(ServerLevel level) {
        this.level = level;
    }

    void drop(ServerPlayer p, Operator o, boolean death) {
        if (p.serverLevel() != level) return;
        if (death) {
            // 死亡时背包可能已被清空，直接读取逻辑槽。
            for (Arsenal gun : o.guns) release(p, o, gun, true);
        } else if (o.hp > 0 && !p.isSpectator()) {
            release(p, o, o.selected(p), false);
        }
    }

    private void release(ServerPlayer p, Operator o, Arsenal gun, boolean death) {
        if (gun == null || gun == Arsenal.SPARK) return;
        int i = gun.slot();
        var display = new GearDisplay(level, gun, landing(p, death, i));
        if (!level.addFreshEntity(display)) return;
        drops.add(new Drop(display, gun, o.ammo[i], o.reserve[i], p.getUUID(), level.getGameTime() + 20));
        o.removeGear(p, i, death);
    }

    private Vec3 landing(ServerPlayer p, boolean death, int slot) {
        Vec3 start = p.position().add(0, .55, 0);
        Vec3 offset = death ? new Vec3(slot == 0 ? -.3 : .3, 0, 0)
                : Vec3.directionFromRotation(0, p.getYRot()).scale(1.5);
        Vec3 end = start.add(offset);
        if (clip(p, start, end).getType() != HitResult.Type.MISS) end = start;
        var floor = clip(p, end, end.add(0, -5, 0));
        return floor.getType() == HitResult.Type.MISS ? end : floor.getLocation().add(0, .28, 0);
    }

    private HitResult clip(ServerPlayer p, Vec3 from, Vec3 to) {
        return level.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p));
    }

    void tick(ServerPlayer p, Operator o) {
        if (p.serverLevel() != level || o.hp <= 0 || p.isSpectator() || !p.isAlive()) return;
        o.enforceGear(p);
        for (var it = drops.iterator(); it.hasNext();) {
            Drop drop = it.next();
            var display = drop.display();
            if (display.isRemoved()) {
                it.remove();
                continue;
            }
            if (p.distanceToSqr(display) > REACH * REACH) continue;
            if (drop.owner().equals(p.getUUID()) && level.getGameTime() < drop.ownerReady()) continue;
            if (!p.hasLineOfSight(display)) continue;
            if (!o.pickup(p, drop.gun(), drop.loaded(), drop.spare())) continue;
            it.remove();
            display.discard();
        }
    }

    private Drop target(ServerPlayer p) {
        if (drops.isEmpty() || p.isSpectator() || !p.isAlive()) return null;
        Vec3 eye = p.getEyePosition(), look = p.getLookAngle();
        Drop best = null;
        double nearest = 3.5;
        for (var drop : drops) {
            var item = drop.display();
            if (item.isRemoved() || (p.getUUID().equals(drop.owner()) && level.getGameTime() < drop.ownerReady())) continue;
            Vec3 delta = item.position().subtract(eye);
            double along = look.dot(delta);
            if (along <= 0 || along > nearest || delta.lengthSqr() - along*along > .35*.35) continue;
            if (clip(p,eye,item.position()).getType() != HitResult.Type.MISS) continue;
            nearest = along;
            best = drop;
        }
        return best;
    }

    void hint(ServerPlayer p, net.minecraft.nbt.CompoundTag tag) {
        Drop drop = target(p);
        if (drop == null) return;
        tag.putInt("swapId", drop.display().getId());
        tag.putInt("swapGun", drop.gun().ordinal());
    }

    boolean swap(ServerPlayer p, Operator o, int displayId) {
        Drop drop = target(p);
        if (drop == null || drop.display().getId() != displayId) return false;
        int slot = drop.gun().slot();
        Arsenal old = o.guns[slot];
        // 先生成旧装备，生成失败时双方都不变。新实体 ID 也让过期请求失效。
        if (old != null && old != Arsenal.SPARK) {
            var replacement = new GearDisplay(level, old, drop.display().position());
            if (!level.addFreshEntity(replacement)) return false;
            drops.add(new Drop(replacement, old, o.ammo[slot], o.reserve[slot], p.getUUID(), level.getGameTime()+20));
        }
        drops.remove(drop);
        drop.display().discard();
        o.replaceGear(p,drop.gun(),drop.loaded(),drop.spare());
        return true;
    }

    void clear() {
        for (Drop drop : drops) drop.display().discard();
        drops.clear();
    }
}
