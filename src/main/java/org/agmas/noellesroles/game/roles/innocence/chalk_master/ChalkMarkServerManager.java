package org.agmas.noellesroles.game.roles.innocence.chalk_master;

import io.wifi.starrailexpress.event.OnGameEnd;
import io.wifi.starrailexpress.event.OnGameTrueStarted;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.content.item.ChalkItem;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.packet.ChalkDrawC2SPacket;
import org.agmas.noellesroles.packet.ChalkMarkSyncS2CPacket;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class ChalkMarkServerManager {

    private static final int MAX_NORMAL_MARKS = 8192;
    private static final int MAX_SPECIAL_MARKS = 2048;
    private static final int MAX_POINTS_PER_TICK = 16;
    private static final double STROKE_DURABILITY_STEP = 0.32D;
    private static final double MAX_DRAW_REACH_SQ = 6.5D * 6.5D;

    private static final List<ChalkMark> MARKS = new ArrayList<>();
    private static final Map<UUID, Vec3> LAST_POS = new HashMap<>();
    private static final Map<UUID, Long> LAST_DASH_TICK = new HashMap<>();
    private static final Map<UUID, Long> LAST_WARN_TICK = new HashMap<>();
    private static final Map<UUID, LastSample> LAST_SAMPLES = new HashMap<>();
    private static final Map<UUID, Double> STROKE_CREDIT = new HashMap<>();
    private static final Map<UUID, TickBudget> TICK_BUDGETS = new HashMap<>();

    private static int nextId = 1;
    private static boolean registered = false;

    private record LastSample(boolean entityAttached, int entityId, float x, float y, float z) {
    }

    private record TickBudget(long tick, int count) {
    }

    private ChalkMarkServerManager() {
    }

    public static void registerEvents() {
        if (registered) {
            return;
        }
        registered = true;
        OnGameTrueStarted.EVENT.register(level -> clearAll(level.getServer()));
        OnGameEnd.EVENT.register((level, gameComponent) -> clearAll(level.getServer()));
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> resetMemory());
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            ServerPlayer joined = handler.getPlayer();
            if (!MARKS.isEmpty()) {
                ServerPlayNetworking.send(joined, ChalkMarkSyncS2CPacket.snapshot(MARKS));
            }
        });
        ServerTickEvents.END_SERVER_TICK.register(ChalkMarkServerManager::onServerTick);
    }

    public static void clearAll(MinecraftServer server) {
        resetMemory();
        if (server == null) {
            return;
        }
        ChalkMarkSyncS2CPacket pkt = ChalkMarkSyncS2CPacket.clearAll();
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            ServerPlayNetworking.send(player, pkt);
        }
    }

    private static void resetMemory() {
        MARKS.clear();
        LAST_POS.clear();
        LAST_DASH_TICK.clear();
        LAST_WARN_TICK.clear();
        LAST_SAMPLES.clear();
        STROKE_CREDIT.clear();
        TICK_BUDGETS.clear();
        nextId = 1;
    }

    public static void handlePacket(ServerPlayer player, ChalkDrawC2SPacket pkt) {
        if (player == null) {
            return;
        }
        if (pkt.action() == ChalkDrawC2SPacket.ACTION_SWITCH_COLOR) {
            ChalkMasterRole.switchColorSkill(player);
            return;
        }
        if (pkt.action() != ChalkDrawC2SPacket.ACTION_DRAW) {
            return;
        }
        if (player.isSpectator() || !player.isAlive() || player.hasEffect(ModEffects.USED_BANED)) {
            return;
        }
        EquipmentSlot slot = pkt.offhand() ? EquipmentSlot.OFFHAND : EquipmentSlot.MAINHAND;
        ItemStack stack = player.getItemBySlot(slot);
        if (!(stack.getItem() instanceof ChalkItem chalkItem)) {
            return;
        }
        ChalkType type = chalkItem.getChalkType();
        if (type.ordinal() != pkt.chalkTypeOrdinal()) {
            return;
        }
        if (!ChalkMasterRole.canUseChalk(player, type)) {
            long now = player.level().getGameTime();
            long lastWarn = LAST_WARN_TICK.getOrDefault(player.getUUID(), Long.MIN_VALUE);
            if (now - lastWarn >= 20L) {
                LAST_WARN_TICK.put(player.getUUID(), now);
                ChalkColor required = type.requiredColor();
                if (required != null) {
                    player.displayClientMessage(
                            Component.translatable("message.noellesroles.chalk_master.need_color",
                                    required.displayName()).withStyle(ChatFormatting.RED),
                            true);
                }
            }
            return;
        }

        ServerLevel level = player.serverLevel();
        if (pkt.entityAttached()) {
            if (!type.canDrawOnEntity()) {
                return;
            }
            Entity target = level.getEntity(pkt.targetEntityId());
            if (target == null || target == player || target.isSpectator() || !target.isAlive()) {
                return;
            }
            if (player.getEyePosition().distanceToSqr(target.position().add(0, target.getBbHeight() * 0.5, 0)) > MAX_DRAW_REACH_SQ) {
                return;
            }
            double maxOffsetXZ = Math.max(1.2D, target.getBbWidth() * 1.1D);
            if (Math.abs(pkt.x()) > maxOffsetXZ || Math.abs(pkt.z()) > maxOffsetXZ
                    || pkt.y() < -0.25F || pkt.y() > target.getBbHeight() + 0.35F) {
                return;
            }
        } else {
            Vec3 eye = player.getEyePosition();
            if (eye.distanceToSqr(pkt.x(), pkt.y(), pkt.z()) > MAX_DRAW_REACH_SQ) {
                return;
            }
        }

        // 归一化法线向量
        float nx = pkt.nx();
        float ny = pkt.ny();
        float nz = pkt.nz();
        float nLen = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
        if (nLen < 1.0E-4F) {
            nx = 0.0F;
            ny = 1.0F;
            nz = 0.0F;
        } else {
            nx /= nLen;
            ny /= nLen;
            nz /= nLen;
        }

        if (type != ChalkType.NORMAL && (pkt.entityAttached() || !ChalkPhysics.isGroundNormal(nx, ny, nz))) {
            return;
        }

        UUID uuid = player.getUUID();
        long now = level.getGameTime();

        // 过滤同点原地重复包并限制单 tick 最大绘制速率
        LastSample prev = LAST_SAMPLES.get(uuid);
        if (!pkt.strokeStart() && prev != null && prev.entityAttached() == pkt.entityAttached()
                && prev.entityId() == pkt.targetEntityId()) {
            double dx = pkt.x() - prev.x();
            double dy = pkt.y() - prev.y();
            double dz = pkt.z() - prev.z();
            if (dx * dx + dy * dy + dz * dz < 0.04D * 0.04D) {
                return;
            }
        }

        TickBudget budget = TICK_BUDGETS.get(uuid);
        int tickCount = (budget != null && budget.tick() == now) ? budget.count() : 0;
        if (tickCount >= MAX_POINTS_PER_TICK) {
            return;
        }
        TICK_BUDGETS.put(uuid, new TickBudget(now, tickCount + 1));

        // 起笔消耗 1 点耐久并授予笔触里程额度，连续拖动每走完一段才扣 1 点耐久
        boolean shouldDamage = false;
        if (pkt.strokeStart() || prev == null || prev.entityAttached() != pkt.entityAttached()
                || prev.entityId() != pkt.targetEntityId()) {
            STROKE_CREDIT.put(uuid, STROKE_DURABILITY_STEP);
            shouldDamage = true;
        } else {
            double dx = pkt.x() - prev.x();
            double dy = pkt.y() - prev.y();
            double dz = pkt.z() - prev.z();
            double stepDist = Math.min(0.5D, Math.sqrt(dx * dx + dy * dy + dz * dz));
            double credit = STROKE_CREDIT.getOrDefault(uuid, 0.0D) - stepDist;
            if (credit <= 0.0D) {
                shouldDamage = true;
                credit += STROKE_DURABILITY_STEP;
            }
            STROKE_CREDIT.put(uuid, credit);
        }

        LAST_SAMPLES.put(uuid, new LastSample(pkt.entityAttached(), pkt.targetEntityId(), pkt.x(), pkt.y(), pkt.z()));

        if (shouldDamage && !player.isCreative()) {
            stack.hurtAndBreak(1, player, slot);
        }

        boolean connected = pkt.connected();
        float prevX = pkt.prevX();
        float prevY = pkt.prevY();
        float prevZ = pkt.prevZ();
        if (connected) {
            double ldx = pkt.x() - prevX;
            double ldy = pkt.y() - prevY;
            double ldz = pkt.z() - prevZ;
            if (ldx * ldx + ldy * ldy + ldz * ldz > 1.6D * 1.6D) {
                connected = false;
            }
        }

        int colorRgb = ChalkMasterRole.resolveDrawColorRgb(player, type);
        ResourceLocation dim = level.dimension().location();
        ChalkMark mark = new ChalkMark(
                nextId++,
                dim,
                type,
                colorRgb,
                pkt.entityAttached(),
                pkt.entityAttached() ? pkt.targetEntityId() : -1,
                pkt.x(),
                pkt.y(),
                pkt.z(),
                nx,
                ny,
                nz,
                connected,
                connected ? prevX : 0.0F,
                connected ? prevY : 0.0F,
                connected ? prevZ : 0.0F,
                now,
                now + type.durationTicks());

        trimCapacity(type);
        MARKS.add(mark);

        ChalkMarkSyncS2CPacket syncPkt = ChalkMarkSyncS2CPacket.add(mark);
        for (ServerPlayer receiver : level.players()) {
            ServerPlayNetworking.send(receiver, syncPkt);
        }
    }

    private static void trimCapacity(ChalkType incomingType) {
        int limit = incomingType.isSpecialGlowing() ? MAX_SPECIAL_MARKS : MAX_NORMAL_MARKS;
        int current = 0;
        for (ChalkMark mark : MARKS) {
            if (mark.type().isSpecialGlowing() == incomingType.isSpecialGlowing()) {
                current++;
            }
        }
        if (current < limit) {
            return;
        }
        Iterator<ChalkMark> it = MARKS.iterator();
        while (it.hasNext() && current >= limit) {
            if (it.next().type().isSpecialGlowing() == incomingType.isSpecialGlowing()) {
                it.remove();
                current--;
            }
        }
    }

    private static void onServerTick(MinecraftServer server) {
        if (MARKS.isEmpty()) {
            return;
        }
        boolean hasSpecial = false;
        Iterator<ChalkMark> it = MARKS.iterator();
        while (it.hasNext()) {
            ChalkMark mark = it.next();
            ServerLevel level = server.getLevel(net.minecraft.resources.ResourceKey.create(
                    net.minecraft.core.registries.Registries.DIMENSION, mark.dimension()));
            if (level == null || mark.isExpired(level.getGameTime())) {
                it.remove();
                continue;
            }
            if (mark.entityAttached()) {
                Entity target = level.getEntity(mark.entityId());
                if (target == null || target.isRemoved()) {
                    it.remove();
                    continue;
                }
            }
            if (mark.type().isSpecialGlowing()) {
                hasSpecial = true;
            }
        }
        if (!hasSpecial) {
            return;
        }

        for (ServerLevel level : server.getAllLevels()) {
            ResourceLocation dim = level.dimension().location();
            long now = level.getGameTime();
            List<ChalkMark> specialInDim = new ArrayList<>();
            for (ChalkMark mark : MARKS) {
                if (!mark.entityAttached() && mark.type().isSpecialGlowing() && mark.dimension().equals(dim)) {
                    specialInDim.add(mark);
                }
            }
            if (specialInDim.isEmpty()) {
                continue;
            }

            for (ServerPlayer player : level.players()) {
                UUID uuid = player.getUUID();
                Vec3 curPos = player.position();
                if (player.isSpectator() || !player.isAlive()) {
                    LAST_POS.put(uuid, curPos);
                    continue;
                }
                Vec3 prevPos = LAST_POS.getOrDefault(uuid, curPos);
                double bbMinY = curPos.y;
                double bbMaxY = curPos.y + player.getBbHeight();

                boolean blocked = false;
                for (ChalkMark mark : specialInDim) {
                    if (mark.type() != ChalkType.FORBID) {
                        continue;
                    }
                    if (!ChalkPhysics.verticalOverlapsMark(bbMinY, bbMaxY, mark.y())) {
                        continue;
                    }
                    ChalkPhysics.XZPos anchor = mark.connected()
                            ? ChalkPhysics.closestPointOnSegment2D(mark.prevX(), mark.prevZ(), mark.x(), mark.z(), curPos.x, curPos.z)
                            : new ChalkPhysics.XZPos(mark.x(), mark.z());
                    ChalkPhysics.XZPos safe = ChalkPhysics.resolveForbidSlide(
                            prevPos.x, prevPos.z, curPos.x, curPos.z,
                            anchor.x(), anchor.z(),
                            ChalkPhysics.FORBID_SERVER_BLOCK_RADIUS,
                            ChalkPhysics.FORBID_CLIENT_PUSH_RADIUS);
                    if (safe != null) {
                        player.teleportTo(prevPos.x, curPos.y, prevPos.z);
                        curPos = new Vec3(prevPos.x, curPos.y, prevPos.z);
                        blocked = true;
                        break;
                    }
                }
                LAST_POS.put(uuid, curPos);
                if (blocked) {
                    continue;
                }

                double trigSq = ChalkPhysics.EFFECT_TRIGGER_RADIUS * ChalkPhysics.EFFECT_TRIGGER_RADIUS;
                for (ChalkMark mark : specialInDim) {
                    if (mark.type() == ChalkType.FORBID) {
                        continue;
                    }
                    if (!ChalkPhysics.verticalOverlapsMark(bbMinY, bbMaxY, mark.y())) {
                        continue;
                    }
                    ChalkPhysics.XZPos anchor = mark.connected()
                            ? ChalkPhysics.closestPointOnSegment2D(mark.prevX(), mark.prevZ(), mark.x(), mark.z(), curPos.x, curPos.z)
                            : new ChalkPhysics.XZPos(mark.x(), mark.z());
                    double dx = curPos.x - anchor.x();
                    double dz = curPos.z - anchor.z();
                    if (dx * dx + dz * dz > trigSq) {
                        continue;
                    }
                    applySpecialChalkEffect(player, mark.type(), now);
                }
            }
        }
    }

    private static void applySpecialChalkEffect(ServerPlayer player, ChalkType type, long now) {
        switch (type) {
            case SPEED -> refreshEffect(player, MobEffects.MOVEMENT_SPEED, 60, 1);
            case DARKNESS -> {
                refreshEffect(player, MobEffects.DARKNESS, 60, 0);
                refreshEffect(player, MobEffects.BLINDNESS, 60, 0);
            }
            case NIGHT_VISION -> refreshEffect(player, MobEffects.NIGHT_VISION, 200, 0);
            case DASH -> {
                long lastDash = LAST_DASH_TICK.getOrDefault(player.getUUID(), Long.MIN_VALUE);
                if (now - lastDash >= 12L) {
                    LAST_DASH_TICK.put(player.getUUID(), now);
                    Vec3 forward = Vec3.directionFromRotation(0.0F, player.getYRot()).normalize();
                    Vec3 curVel = player.getDeltaMovement();
                    player.setDeltaMovement(forward.x * 1.55D, Math.max(curVel.y, 0.24D), forward.z * 1.55D);
                    player.hurtMarked = true;
                    player.fallDistance = 0.0F;
                    player.serverLevel().playSound(null, player.blockPosition(),
                            SoundEvents.WIND_CHARGE_BURST.value(), SoundSource.PLAYERS, 0.7F, 1.25F);
                }
            }
            default -> {
            }
        }
    }

    private static void refreshEffect(LivingEntity entity, net.minecraft.core.Holder<net.minecraft.world.effect.MobEffect> effect,
            int duration, int amplifier) {
        MobEffectInstance existing = entity.getEffect(effect);
        if (existing != null && existing.getAmplifier() >= amplifier && existing.getDuration() > duration - 10) {
            return;
        }
        entity.addEffect(new MobEffectInstance(effect, duration, amplifier, false, true, true));
    }
}
