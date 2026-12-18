package org.agmas.noellesroles.game.roles.innocence.chalk_master;

import io.wifi.starrailexpress.event.OnGameEnd;
import io.wifi.starrailexpress.event.OnGameTrueStarted;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Holder;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.content.item.ChalkItem;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.packet.ChalkDrawC2SPacket;
import org.agmas.noellesroles.packet.ChalkMarkSyncS2CPacket;
import org.jetbrains.annotations.Nullable;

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
    /** 特殊粉笔效果的时长与等级：加速 = 速度 II 3 秒，黑暗 = 失明 + 黑暗 3 秒，夜视 = 10 秒。 */
    private static final int SPEED_EFFECT_TICKS = 60;
    private static final int SPEED_EFFECT_AMPLIFIER = 1;
    private static final int DARKNESS_EFFECT_TICKS = 60;
    private static final int NIGHT_VISION_EFFECT_TICKS = 200;
    /** 站在痕迹上时，剩余时长低于该值才重新补满，避免每 tick 都发效果更新包。 */
    private static final int EFFECT_REFRESH_SLACK_TICKS = 10;

    private static final List<ChalkMark> MARKS = new ArrayList<>();
    private static final Map<UUID, Vec3> LAST_POS = new HashMap<>();
    private static final Map<UUID, Long> LAST_DASH_TICK = new HashMap<>();
    private static final Map<UUID, Long> LAST_WARN_TICK = new HashMap<>();
    private static final Map<UUID, LastSample> LAST_SAMPLES = new HashMap<>();
    private static final Map<UUID, Double> STROKE_CREDIT = new HashMap<>();
    private static final Map<UUID, TickBudget> TICK_BUDGETS = new HashMap<>();
    /**
     * 粉笔效果租约：键为玩家 UUID，值为该玩家身上由粉笔提供的效果。
     *
     * <p>粉笔是「随时间持续刷新」的来源，必须记住自己挂的那一份并在到期时自己摘掉，
     * 才能保证「图标消失」与「夜视效果结束」发生在同一刻。</p>
     */
    private static final Map<UUID, Map<Holder<MobEffect>, ChalkEffectLease>> LEASES = new HashMap<>();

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
        revokeAllLeases(server);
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
        LEASES.clear();
        nextId = 1;
    }

    /** 对局开始 / 结束时收回粉笔还给玩家的效果，避免任意一份效果跨局残留。 */
    private static void revokeAllLeases(@Nullable MinecraftServer server) {
        if (server == null) {
            return;
        }
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            Map<Holder<MobEffect>, ChalkEffectLease> leases = LEASES.get(player.getUUID());
            if (leases == null) {
                continue;
            }
            long now = player.level().getGameTime();
            for (ChalkEffectLease lease : leases.values()) {
                lease.clear(player, now);
            }
        }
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
            // 痕迹已全部消失（过期 / 对局结束）：仍要推进租约，让粉笔挂上的效果按时被自己撤销。
            expireAllLeases(server);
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
            // 没有特殊痕迹时同样要推进租约：痕迹过期 / 对局结束后，粉笔挂上的效果必须按时撤销。
            expireAllLeases(server);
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
                expireLeases(level, now);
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
                    if (!ChalkPhysics.standsOnMark(bbMinY, mark.y())) {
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
            // 本 tick 没有被任何痕迹续期的租约到期后由粉笔自己撤销（图标与效果同一刻结束）。
            expireLeases(level, now);
        }
    }

    /** 推进所有维度里的粉笔效果租约：到期仍未续期的效果由粉笔自己撤销。 */
    private static void expireAllLeases(MinecraftServer server) {
        for (ServerLevel level : server.getAllLevels()) {
            expireLeases(level, level.getGameTime());
        }
    }

    private static void applySpecialChalkEffect(ServerPlayer player, ChalkType type, long now) {
        switch (type) {
            case SPEED -> lease(player, MobEffects.MOVEMENT_SPEED, now,
                    SPEED_EFFECT_AMPLIFIER, SPEED_EFFECT_TICKS);
            case DARKNESS -> {
                lease(player, MobEffects.DARKNESS, now, 0, DARKNESS_EFFECT_TICKS);
                lease(player, MobEffects.BLINDNESS, now, 0, DARKNESS_EFFECT_TICKS);
            }
            case NIGHT_VISION -> lease(player, MobEffects.NIGHT_VISION, now, 0, NIGHT_VISION_EFFECT_TICKS);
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

    /** 让粉笔接管（或续期）某个玩家身上的某个效果，并记录一份归属租约。 */
    private static void lease(ServerPlayer player, Holder<MobEffect> effect, long now,
            int amplifier, int duration) {
        LEASES.computeIfAbsent(player.getUUID(), id -> new HashMap<>())
                .computeIfAbsent(effect, ChalkEffectLease::new)
                .refresh(player, now, amplifier, duration);
    }

    /** 回收该维度里已经到期的租约：到期仍未续期的效果由粉笔自己撤销。 */
    private static void expireLeases(ServerLevel level, long now) {
        if (LEASES.isEmpty()) {
            return;
        }
        for (ServerPlayer player : level.players()) {
            Map<Holder<MobEffect>, ChalkEffectLease> leases = LEASES.get(player.getUUID());
            if (leases == null) {
                continue;
            }
            Iterator<Map.Entry<Holder<MobEffect>, ChalkEffectLease>> it = leases.entrySet().iterator();
            while (it.hasNext()) {
                if (it.next().getValue().revokeIfDue(player, now)) {
                    it.remove();
                }
            }
            if (leases.isEmpty()) {
                LEASES.remove(player.getUUID());
            }
        }
    }

    /**
     * 粉笔效果的归属租约。
     *
     * <p>粉笔是「随时间持续刷新」的来源：踩在痕迹上时把效果补满时长，离开后按剩余时长倒计时，
     * 到期必须由粉笔自己摘掉。只依赖原版计时会出问题 —— 一旦这份效果被别的来源（夜视仪、
     * 会议夜视等隐藏图标的效果）改写成了另一份实例，图标会被对方改回隐藏，
     * 变成「图标早就没了，夜视却还一直生效」。</p>
     *
     * <p>因此这里按「所有权」管理：只撤销等级、可见性与剩余时长都对得上的那一份；
     * 对方同级更强、或对方本来就不显示图标时一律不覆盖，也就不会去改对方的图标状态。
     * 撤销时把踩上痕迹前原有的效果（扣除已经过的时间）与期间落进原版隐藏效果链的同名效果
     * 都还回去，不会凭空抹掉别人的效果。</p>
     */
    private static final class ChalkEffectLease {
        /** 归属判定允许的剩余时长误差（tick）。 */
        private static final int DURATION_SLACK_TICKS = 4;
        /** 粉笔挂效果时统一使用的可见性：显示图标 + 显示粒子。 */
        private static final boolean LEASE_VISIBLE = true;
        private static final boolean LEASE_SHOW_ICON = true;

        private final Holder<MobEffect> effect;
        private int amplifier;
        private long appliedUntil;
        private boolean applied;
        private @Nullable CompoundTag previous;
        private long previousAt;

        private ChalkEffectLease(Holder<MobEffect> effect) {
            this.effect = effect;
        }

        private MobEffectInstance instance(int amplifier, int duration) {
            return new MobEffectInstance(effect, duration, amplifier, false, LEASE_VISIBLE, LEASE_SHOW_ICON);
        }

        /** 当前实例是否仍确认是粉笔挂上去的那一份：等级、粒子 / 图标标记与剩余时长都对得上才算。 */
        private boolean owns(@Nullable MobEffectInstance current, long now) {
            return applied && current != null && current.getAmplifier() == amplifier
                    && !current.isAmbient() && current.isVisible() == LEASE_VISIBLE
                    && current.showIcon() == LEASE_SHOW_ICON
                    && Math.abs((long) current.getDuration() - (appliedUntil - now)) <= DURATION_SLACK_TICKS;
        }

        /** 玩家正踩在痕迹上：把粉笔这一份续到满时长。 */
        private void refresh(ServerPlayer player, long now, int desiredAmplifier, int duration) {
            MobEffectInstance current = player.getEffect(effect);
            if (owns(current, now)) {
                if (current.getDuration() < duration - EFFECT_REFRESH_SLACK_TICKS) {
                    appliedUntil = now + duration;
                    // 只做延长：addEffect 内部走 MobEffectInstance#update，客户端收到的是更新包而不是移除包，图标不闪。
                    player.addEffect(instance(current.getAmplifier(), duration));
                } else {
                    // 让租约到期时刻始终等于这份效果真正结束的时刻。
                    appliedUntil = now + current.getDuration();
                }
                return;
            }
            // 已有同名效果且同级更强、或对方本来就不显示图标（夜视仪、会议夜视等隐藏来源）：一律不碰。
            if (current != null && (current.getAmplifier() > desiredAmplifier
                    || (current.getAmplifier() == desiredAmplifier
                            && (current.isInfiniteDuration() || current.getDuration() >= duration
                                    || !current.showIcon() || !current.isVisible())))) {
                clear(player, now);
                appliedUntil = now + duration;
                return;
            }
            // 先把可能还欠着的粉笔效果还回去，再记录进入前原有的同名效果作为撤销时要还原的快照。
            clear(player, now);
            current = player.getEffect(effect);
            previous = current == null ? null : (CompoundTag) current.save();
            previousAt = now;
            amplifier = desiredAmplifier;
            appliedUntil = now + duration;
            applied = true;
            player.addEffect(instance(desiredAmplifier, duration));
        }

        /** 到期即撤销；返回 true 表示这份租约已经结束，可以从表里移除。 */
        private boolean revokeIfDue(ServerPlayer player, long now) {
            if (now < appliedUntil) {
                return false;
            }
            clear(player, now);
            return true;
        }

        /** 撤销确认属于粉笔的那一份效果，并还原进入前原有的效果与隐藏效果链。 */
        private void clear(ServerPlayer player, long now) {
            MobEffectInstance current = player.getEffect(effect);
            if (owns(current, now)) {
                // 期间新加入的低级同名效果可能藏在原版的隐藏效果链里，也必须保留，不能只还进入前的快照。
                CompoundTag currentTag = (CompoundTag) current.save();
                MobEffectInstance hidden = null;
                if (currentTag.contains("hidden_effect")) {
                    CompoundTag hiddenTag = currentTag.getCompound("hidden_effect").copy();
                    hiddenTag.putString("id", currentTag.getString("id"));
                    hidden = MobEffectInstance.load(hiddenTag);
                }
                player.removeEffect(effect);
                if (previous != null) {
                    CompoundTag copy = previous.copy();
                    age(copy, (int) Math.min(Integer.MAX_VALUE, Math.max(0L, now - previousAt)));
                    MobEffectInstance old = MobEffectInstance.load(copy);
                    if (old != null && (old.isInfiniteDuration() || old.getDuration() > 0)) {
                        player.addEffect(old);
                    }
                }
                if (hidden != null && (hidden.isInfiniteDuration() || hidden.getDuration() > 0)) {
                    player.addEffect(hidden);
                }
            }
            applied = false;
            previous = null;
        }

        /** 按已经过去的时间扣减快照及其隐藏效果链的剩余时长。 */
        private static void age(CompoundTag tag, int elapsed) {
            if (tag.contains("duration") && tag.getInt("duration") >= 0) {
                tag.putInt("duration", Math.max(0, tag.getInt("duration") - elapsed));
            }
            if (tag.contains("hidden_effect")) {
                age(tag.getCompound("hidden_effect"), elapsed);
            }
        }
    }
}
