package org.agmas.noellesroles.client.chalk;

import io.wifi.starrailexpress.api.data.RoleData;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.content.item.ChalkItem;
import org.agmas.noellesroles.game.roles.innocence.chalk_master.ChalkColor;
import org.agmas.noellesroles.game.roles.innocence.chalk_master.ChalkMark;
import org.agmas.noellesroles.game.roles.innocence.chalk_master.ChalkMasterRole;
import org.agmas.noellesroles.game.roles.innocence.chalk_master.ChalkPhysics;
import org.agmas.noellesroles.game.roles.innocence.chalk_master.ChalkType;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.packet.ChalkDrawC2SPacket;
import org.agmas.noellesroles.packet.ChalkMarkSyncS2CPacket;
import org.agmas.noellesroles.role_data.innocence.ChalkMasterRoleData;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

@Environment(EnvType.CLIENT)
public final class ChalkClientManager {

    private static final double DRAW_REACH = 4.5D;
    private static final double AIM_REACH = 6.0D;
    private static final int CLIENT_MAX_MARKS = 10240;
    private static final int MAX_PENDING_MARKS = 128;

    public record LandingPreview(Vec3 pos, Vec3 normal, float radius, int colorRgb, boolean valid) {
    }

    private static final List<ChalkMark> MARKS = new ArrayList<>();
    private static final List<ChalkMark> PENDING_LOCAL_MARKS = new ArrayList<>();

    private static ResourceLocation lastDimension;
    private static boolean wasUseDown = false;
    private static boolean lastSampleEntity = false;
    private static int lastSampleEntityId = -1;
    private static Vec3 lastSamplePos = null;
    private static Vec3 lastSampleNormal = null;
    private static long lastLockedWarnMs = 0L;
    private static long lastSwingMs = 0L;
    private static int nextPendingId = -1;

    private ChalkClientManager() {
    }

    public static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(ChalkClientManager::onClientTick);
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> clearAll());
    }

    public static void handleSync(ChalkMarkSyncS2CPacket pkt) {
        switch (pkt.mode()) {
            case ChalkMarkSyncS2CPacket.MODE_CLEAR_ALL -> {
                MARKS.clear();
                PENDING_LOCAL_MARKS.clear();
            }
            case ChalkMarkSyncS2CPacket.MODE_FULL_SNAPSHOT -> {
                MARKS.clear();
                PENDING_LOCAL_MARKS.clear();
                MARKS.addAll(pkt.marks());
            }
            case ChalkMarkSyncS2CPacket.MODE_ADD -> {
                for (ChalkMark incoming : pkt.marks()) {
                    MARKS.add(incoming);
                    PENDING_LOCAL_MARKS.removeIf(p ->
                            p.dimension().equals(incoming.dimension())
                            && p.entityAttached() == incoming.entityAttached()
                            && p.entityId() == incoming.entityId()
                            && distSq(p.x(), p.y(), p.z(), incoming.x(), incoming.y(), incoming.z()) < 0.06D * 0.06D);
                }
                while (MARKS.size() > CLIENT_MAX_MARKS) {
                    MARKS.remove(0);
                }
            }
            default -> {
            }
        }
    }

    public static void clearAll() {
        MARKS.clear();
        PENDING_LOCAL_MARKS.clear();
        lastDimension = null;
        wasUseDown = false;
        resetDrawSample();
    }

    public static List<ChalkMark> marks() {
        return MARKS;
    }

    public static List<ChalkMark> pendingMarks() {
        return PENDING_LOCAL_MARKS;
    }

    private static void resetDrawSample() {
        lastSampleEntity = false;
        lastSampleEntityId = -1;
        lastSamplePos = null;
        lastSampleNormal = null;
    }

    private static double distSq(float ax, float ay, float az, float bx, float by, float bz) {
        double dx = ax - bx;
        double dy = ay - by;
        double dz = az - bz;
        return dx * dx + dy * dy + dz * dz;
    }

    private static void onClientTick(Minecraft mc) {
        ClientLevel level = mc.level;
        LocalPlayer player = mc.player;
        if (level == null || player == null) {
            clearAll();
            return;
        }
        ResourceLocation dim = level.dimension().location();
        if (!dim.equals(lastDimension)) {
            MARKS.clear();
            PENDING_LOCAL_MARKS.clear();
            lastDimension = dim;
            resetDrawSample();
        }

        long now = level.getGameTime();
        pruneExpired(MARKS, level, dim, now);
        pruneExpired(PENDING_LOCAL_MARKS, level, dim, now);

        applyClientForbidBarrier(level, player);
        pollDrawInput(mc, 1.0F);
    }

    private static void pruneExpired(List<ChalkMark> list, ClientLevel level, ResourceLocation dim, long now) {
        Iterator<ChalkMark> it = list.iterator();
        while (it.hasNext()) {
            ChalkMark mark = it.next();
            if (!mark.dimension().equals(dim) || mark.isExpired(now)) {
                it.remove();
                continue;
            }
            if (mark.entityAttached()) {
                Entity entity = level.getEntity(mark.entityId());
                if (entity == null || entity.isRemoved()) {
                    it.remove();
                }
            }
        }
    }

    private static void applyClientForbidBarrier(ClientLevel level, LocalPlayer player) {
        if (player.isSpectator() || !player.isAlive() || MARKS.isEmpty()) {
            return;
        }
        double curX = player.getX();
        double curY = player.getY();
        double curZ = player.getZ();
        double prevX = player.xo;
        double prevZ = player.zo;
        double bbMinY = curY;
        double bbMaxY = curY + player.getBbHeight();

        for (ChalkMark mark : MARKS) {
            if (mark.entityAttached() || mark.type() != ChalkType.FORBID) {
                continue;
            }
            if (!ChalkPhysics.verticalOverlapsMark(bbMinY, bbMaxY, mark.y())) {
                continue;
            }
            ChalkPhysics.XZPos anchor = mark.connected()
                    ? ChalkPhysics.closestPointOnSegment2D(mark.prevX(), mark.prevZ(), mark.x(), mark.z(), curX, curZ)
                    : new ChalkPhysics.XZPos(mark.x(), mark.z());
            ChalkPhysics.XZPos safe = ChalkPhysics.resolveForbidSlide(
                    prevX, prevZ, curX, curZ,
                    anchor.x(), anchor.z(),
                    ChalkPhysics.FORBID_CLIENT_BLOCK_RADIUS,
                    ChalkPhysics.FORBID_CLIENT_PUSH_RADIUS);
            if (safe == null) {
                continue;
            }
            double dx = safe.x() - curX;
            double dz = safe.z() - curZ;
            if (level.noCollision(player, player.getBoundingBox().move(dx, 0.0D, dz))) {
                player.setPos(safe.x(), curY, safe.z());
                curX = safe.x();
                curZ = safe.z();
            } else {
                player.setPos(prevX, curY, prevZ);
                curX = prevX;
                curZ = prevZ;
            }
            double rx = curX - anchor.x();
            double rz = curZ - anchor.z();
            double rLen = Math.hypot(rx, rz);
            if (rLen > 1.0E-5D) {
                rx /= rLen;
                rz /= rLen;
                Vec3 vel = player.getDeltaMovement();
                double into = vel.x * rx + vel.z * rz;
                if (into < 0.0D) {
                    player.setDeltaMovement(vel.x - into * rx, vel.y, vel.z - into * rz);
                }
            }
        }
    }

    public static void pollDrawInput(Minecraft mc, float partialTick) {
        ClientLevel level = mc.level;
        LocalPlayer player = mc.player;
        if (level == null || player == null) {
            return;
        }
        boolean useDown = mc.options.keyUse.isDown()
                && mc.screen == null
                && !player.isSpectator()
                && player.isAlive()
                && !player.hasEffect(ModEffects.USED_BANED);
        if (!useDown) {
            wasUseDown = false;
            resetDrawSample();
            return;
        }

        InteractionHand hand = null;
        ChalkItem chalkItem = null;
        ItemStack main = player.getMainHandItem();
        if (main.getItem() instanceof ChalkItem ci) {
            hand = InteractionHand.MAIN_HAND;
            chalkItem = ci;
        } else {
            ItemStack off = player.getOffhandItem();
            if (off.getItem() instanceof ChalkItem ci) {
                hand = InteractionHand.OFF_HAND;
                chalkItem = ci;
            }
        }
        if (chalkItem == null) {
            wasUseDown = false;
            resetDrawSample();
            return;
        }

        boolean offhand = hand == InteractionHand.OFF_HAND;
        ChalkType type = chalkItem.getChalkType();
        boolean firstPress = !wasUseDown;
        wasUseDown = true;

        ChalkColor req = type.requiredColor();
        if (req != null) {
            ChalkMasterRoleData data = RoleData.getNullable(ChalkMasterRoleData.class, player);
            if (data == null || !data.hasColor(req)) {
                long nowMs = System.currentTimeMillis();
                if (firstPress || nowMs - lastLockedWarnMs >= 1000L) {
                    lastLockedWarnMs = nowMs;
                    player.displayClientMessage(
                            Component.translatable("message.noellesroles.chalk_master.need_color", req.displayName())
                                    .withStyle(ChatFormatting.RED),
                            true);
                }
                return;
            }
        }

        Vec3 eye = player.getEyePosition(partialTick);
        Vec3 look = player.getViewVector(partialTick);
        Vec3 end = eye.add(look.scale(DRAW_REACH));
        BlockHitResult blockHit = level.clip(new ClipContext(eye, end, ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, player));
        double blockDistSq = blockHit.getType() == HitResult.Type.BLOCK
                ? eye.distanceToSqr(blockHit.getLocation())
                : DRAW_REACH * DRAW_REACH;

        EntityHitResult entityHit = null;
        if (type.canDrawOnEntity()) {
            Vec3 clampedEnd = blockHit.getType() == HitResult.Type.BLOCK ? blockHit.getLocation() : end;
            AABB box = player.getBoundingBox().expandTowards(look.scale(DRAW_REACH)).inflate(0.5D);
            entityHit = ProjectileUtil.getEntityHitResult(
                    player, eye, clampedEnd, box,
                    e -> e != player && !e.isSpectator() && e.isAlive() && e.isPickable(),
                    blockDistSq);
        }

        if (entityHit != null) {
            Entity target = entityHit.getEntity();
            Vec3 hitLoc = entityHit.getLocation();
            float bodyYaw = target instanceof LivingEntity living ? living.yBodyRot : target.getYRot();
            ChalkPhysics.Vec3f localPos = ChalkPhysics.worldToEntityLocalOffset(
                    hitLoc.x, hitLoc.y, hitLoc.z,
                    target.getX(), target.getY(), target.getZ(), bodyYaw);

            Vec3 worldNormal = computeEntityFaceNormal(target, hitLoc);
            ChalkPhysics.Vec3f localNormal = ChalkPhysics.worldToEntityLocalOffset(
                    worldNormal.x, worldNormal.y, worldNormal.z, 0.0D, 0.0D, 0.0D, bodyYaw);

            Vec3 sampleVec = new Vec3(localPos.x(), localPos.y(), localPos.z());
            Vec3 normalVec = new Vec3(localNormal.x(), localNormal.y(), localNormal.z()).normalize();
            double minStep = 0.09D;

            if (firstPress || !lastSampleEntity || lastSampleEntityId != target.getId() || lastSamplePos == null) {
                emitStrokePoint(level, player, hand, offhand, type, true, true, target.getId(),
                        sampleVec, normalVec, false, Vec3.ZERO);
                lastSampleEntity = true;
                lastSampleEntityId = target.getId();
                lastSamplePos = sampleVec;
                lastSampleNormal = normalVec;
                triggerSwing(player, hand, firstPress);
                return;
            }

            double dist = lastSamplePos.distanceTo(sampleVec);
            if (dist < minStep) {
                return;
            }
            boolean canConnect = lastSampleNormal != null && lastSampleNormal.dot(normalVec) >= 0.65D && dist <= 0.60D;
            int segments = canConnect ? Math.max(1, Math.min(4, (int) Math.floor(dist / minStep))) : 1;
            Vec3 prevPt = lastSamplePos;
            for (int i = 1; i <= segments; i++) {
                double t = (double) i / segments;
                Vec3 pt = lastSamplePos.lerp(sampleVec, t);
                emitStrokePoint(level, player, hand, offhand, type, false, true, target.getId(),
                        pt, normalVec, canConnect, prevPt);
                prevPt = pt;
            }
            lastSamplePos = sampleVec;
            lastSampleNormal = normalVec;
            triggerSwing(player, hand, false);
            return;
        }

        if (blockHit.getType() == HitResult.Type.BLOCK) {
            Direction dir = blockHit.getDirection();
            if (type != ChalkType.NORMAL && dir != Direction.UP) {
                long nowMs = System.currentTimeMillis();
                if (firstPress || nowMs - lastLockedWarnMs >= 1000L) {
                    lastLockedWarnMs = nowMs;
                    player.displayClientMessage(
                            Component.translatable("message.noellesroles.chalk_master.special_ground_only")
                                    .withStyle(ChatFormatting.RED),
                            true);
                }
                return;
            }
            Vec3 hitLoc = blockHit.getLocation();
            Vec3 normalVec = new Vec3(dir.getStepX(), dir.getStepY(), dir.getStepZ());
            double minStep = type == ChalkType.NORMAL ? 0.11D : 0.18D;

            if (firstPress || lastSampleEntity || lastSamplePos == null) {
                emitStrokePoint(level, player, hand, offhand, type, true, false, -1,
                        hitLoc, normalVec, false, Vec3.ZERO);
                lastSampleEntity = false;
                lastSampleEntityId = -1;
                lastSamplePos = hitLoc;
                lastSampleNormal = normalVec;
                triggerSwing(player, hand, firstPress);
                return;
            }

            double dist = lastSamplePos.distanceTo(hitLoc);
            if (dist < minStep) {
                return;
            }
            boolean canConnect = lastSampleNormal != null && lastSampleNormal.dot(normalVec) >= 0.75D && dist <= 1.20D;
            int segments = canConnect ? Math.max(1, Math.min(4, (int) Math.floor(dist / minStep))) : 1;
            Vec3 prevPt = lastSamplePos;
            for (int i = 1; i <= segments; i++) {
                double t = (double) i / segments;
                Vec3 pt = lastSamplePos.lerp(hitLoc, t);
                emitStrokePoint(level, player, hand, offhand, type, false, false, -1,
                        pt, normalVec, canConnect, prevPt);
                prevPt = pt;
            }
            lastSamplePos = hitLoc;
            lastSampleNormal = normalVec;
            triggerSwing(player, hand, false);
            return;
        }

        if (firstPress && player.isShiftKeyDown() && type == ChalkType.NORMAL) {
            ClientPlayNetworking.send(ChalkDrawC2SPacket.switchColor(offhand));
            triggerSwing(player, hand, true);
        }
    }

    private static void emitStrokePoint(ClientLevel level, LocalPlayer player, InteractionHand hand, boolean offhand,
            ChalkType type, boolean strokeStart, boolean entityAttached, int targetEntityId,
            Vec3 pos, Vec3 normal, boolean connected, Vec3 prevPos) {
        ClientPlayNetworking.send(ChalkDrawC2SPacket.draw(
                offhand, type.ordinal(), strokeStart, entityAttached, targetEntityId,
                (float) pos.x, (float) pos.y, (float) pos.z,
                (float) normal.x, (float) normal.y, (float) normal.z,
                connected, (float) prevPos.x, (float) prevPos.y, (float) prevPos.z));

        long now = level.getGameTime();
        int colorRgb = ChalkMasterRole.resolveDrawColorRgb(player, type);
        PENDING_LOCAL_MARKS.add(new ChalkMark(
                nextPendingId--,
                level.dimension().location(),
                type,
                colorRgb,
                entityAttached,
                targetEntityId,
                (float) pos.x, (float) pos.y, (float) pos.z,
                (float) normal.x, (float) normal.y, (float) normal.z,
                connected,
                (float) prevPos.x, (float) prevPos.y, (float) prevPos.z,
                now,
                now + 15L));
        while (PENDING_LOCAL_MARKS.size() > MAX_PENDING_MARKS) {
            PENDING_LOCAL_MARKS.remove(0);
        }
    }

    private static void triggerSwing(LocalPlayer player, InteractionHand hand, boolean force) {
        long nowMs = System.currentTimeMillis();
        if (force || nowMs - lastSwingMs >= 130L) {
            lastSwingMs = nowMs;
            player.swing(hand, true);
        }
    }

    private static Vec3 computeEntityFaceNormal(Entity target, Vec3 hitLoc) {
        AABB box = target.getBoundingBox();
        Vec3 center = box.getCenter();
        double rx = (hitLoc.x - center.x) / Math.max(0.05D, box.getXsize() * 0.5D);
        double ry = (hitLoc.y - center.y) / Math.max(0.05D, box.getYsize() * 0.5D);
        double rz = (hitLoc.z - center.z) / Math.max(0.05D, box.getZsize() * 0.5D);
        if (Math.abs(rx) >= Math.abs(ry) && Math.abs(rx) >= Math.abs(rz)) {
            return new Vec3(Math.signum(rx), 0.0D, 0.0D);
        } else if (Math.abs(ry) >= Math.abs(rx) && Math.abs(ry) >= Math.abs(rz)) {
            return new Vec3(0.0D, Math.signum(ry), 0.0D);
        } else {
            return new Vec3(0.0D, 0.0D, Math.signum(rz));
        }
    }

    public static @Nullable LandingPreview computeLandingPreview(Minecraft mc, float partialTick) {
        ClientLevel level = mc.level;
        LocalPlayer player = mc.player;
        if (level == null || player == null || mc.screen != null
                || player.isSpectator() || !player.isAlive()) {
            return null;
        }
        ChalkItem chalkItem = null;
        ItemStack main = player.getMainHandItem();
        if (main.getItem() instanceof ChalkItem ci) {
            chalkItem = ci;
        } else {
            ItemStack off = player.getOffhandItem();
            if (off.getItem() instanceof ChalkItem ci) {
                chalkItem = ci;
            }
        }
        if (chalkItem == null) {
            return null;
        }

        ChalkType type = chalkItem.getChalkType();
        boolean unlocked = ChalkMasterRole.canUseChalk(player, type);
        Vec3 eye = player.getEyePosition(partialTick);
        Vec3 look = player.getViewVector(partialTick);
        Vec3 end = eye.add(look.scale(DRAW_REACH));
        BlockHitResult blockHit = level.clip(new ClipContext(eye, end, ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, player));
        double blockDistSq = blockHit.getType() == HitResult.Type.BLOCK
                ? eye.distanceToSqr(blockHit.getLocation())
                : DRAW_REACH * DRAW_REACH;

        EntityHitResult entityHit = null;
        if (type.canDrawOnEntity()) {
            Vec3 clampedEnd = blockHit.getType() == HitResult.Type.BLOCK ? blockHit.getLocation() : end;
            AABB box = player.getBoundingBox().expandTowards(look.scale(DRAW_REACH)).inflate(0.5D);
            entityHit = ProjectileUtil.getEntityHitResult(
                    player, eye, clampedEnd, box,
                    e -> e != player && !e.isSpectator() && e.isAlive() && e.isPickable(),
                    blockDistSq);
        }

        if (entityHit != null) {
            Vec3 hitLoc = entityHit.getLocation();
            Vec3 worldNormal = computeEntityFaceNormal(entityHit.getEntity(), hitLoc);
            int rgb = unlocked ? ChalkMasterRole.resolveDrawColorRgb(player, type) : 0xFF3333;
            return new LandingPreview(hitLoc, worldNormal, 0.095F, rgb, unlocked);
        }

        if (blockHit.getType() == HitResult.Type.BLOCK) {
            Direction dir = blockHit.getDirection();
            boolean valid = unlocked && (type == ChalkType.NORMAL || dir == Direction.UP);
            int rgb = valid
                    ? (type.isSpecialGlowing() ? type.glowColor() : ChalkMasterRole.resolveDrawColorRgb(player, type))
                    : 0xFF3333;
            float radius = type == ChalkType.NORMAL ? 0.125F : 0.185F;
            return new LandingPreview(blockHit.getLocation(),
                    new Vec3(dir.getStepX(), dir.getStepY(), dir.getStepZ()),
                    radius, rgb, valid);
        }
        return null;
    }

    public static @Nullable ChalkMark findAimedSpecialMark(Minecraft mc) {
        if (mc.player == null || mc.level == null || (MARKS.isEmpty() && PENDING_LOCAL_MARKS.isEmpty())) {
            return null;
        }
        LocalPlayer player = mc.player;
        Vec3 eye = player.getEyePosition(1.0F);
        Vec3 look = player.getViewVector(1.0F).normalize();
        Vec3 end = eye.add(look.scale(AIM_REACH));
        BlockHitResult blockHit = mc.level.clip(new ClipContext(eye, end, ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, player));
        double maxDist = blockHit.getType() == HitResult.Type.BLOCK
                ? Math.min(AIM_REACH, eye.distanceTo(blockHit.getLocation()) + 0.20D)
                : AIM_REACH;

        long now = mc.level.getGameTime();
        ChalkMark best = null;
        double bestDist = Double.POSITIVE_INFINITY;
        for (ChalkMark mark : MARKS) {
            if (mark.entityAttached() || !mark.type().isSpecialGlowing() || mark.isExpired(now)) {
                continue;
            }
            double dist = ChalkPhysics.rayDistanceToPoint(
                    eye.x, eye.y, eye.z,
                    look.x, look.y, look.z,
                    maxDist,
                    mark.x(), mark.y(), mark.z());
            if (dist <= ChalkPhysics.AIM_HIT_RADIUS && dist < bestDist) {
                bestDist = dist;
                best = mark;
            }
        }
        return best;
    }

    public static ChalkPhysics.Vec3f resolveEntityWorldPos(Entity entity, float lx, float ly, float lz, float partialTick) {
        float bodyYaw = entity instanceof LivingEntity living
                ? Mth.rotLerp(partialTick, living.yBodyRotO, living.yBodyRot)
                : Mth.rotLerp(partialTick, entity.yRotO, entity.getYRot());
        ChalkPhysics.Vec3f delta = ChalkPhysics.entityLocalToWorldDelta(lx, ly, lz, bodyYaw);
        Vec3 base = entity.getPosition(partialTick);
        return new ChalkPhysics.Vec3f((float) (base.x + delta.x()), (float) (base.y + delta.y()), (float) (base.z + delta.z()));
    }

    public static ChalkPhysics.Vec3f resolveEntityWorldNormal(Entity entity, ChalkMark mark, float partialTick) {
        float bodyYaw = entity instanceof LivingEntity living
                ? Mth.rotLerp(partialTick, living.yBodyRotO, living.yBodyRot)
                : Mth.rotLerp(partialTick, entity.yRotO, entity.getYRot());
        return ChalkPhysics.entityLocalToWorldDelta(mark.nx(), mark.ny(), mark.nz(), bodyYaw);
    }
}
