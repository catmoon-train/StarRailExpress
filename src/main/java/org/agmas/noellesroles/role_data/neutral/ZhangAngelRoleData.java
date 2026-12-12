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

package org.agmas.noellesroles.role_data.neutral;

import io.wifi.starrailexpress.api.RoleSkill.RoleSkillContext;
import io.wifi.starrailexpress.api.data.RoleData;
import io.wifi.starrailexpress.api.data.RoleDataContext;
import io.wifi.starrailexpress.api.impl.SimpleRoleData;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREWorldBlackoutComponent;
import io.wifi.starrailexpress.content.block.TrainLightBlock;
import io.wifi.starrailexpress.content.block.api.LightBlockInterface;
import io.wifi.starrailexpress.event.AllowPlayerDeathWithKiller;
import io.wifi.starrailexpress.event.TargetingEvents;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.index.TMMProperties;
import io.wifi.starrailexpress.index.TMMSounds;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CopperBulbBlock;
import net.minecraft.world.level.block.EndRodBlock;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.RedstoneLampBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.packet.ZhangAngelLampActionC2SPacket;
import org.agmas.noellesroles.packet.ZhangAngelLampStateS2CPacket;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.utils.MoneyUtils;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * 张天使：平民中立。每 10 秒吞电使周围灯闪；黑暗中隐身并加速；
 * 积攒 10 次吞电后花费 100 金币召雷：随机施加缓慢 II、失明+盲视、耳聋或腿瘸；
 * 技能「融入电中」可附身进灯 15 秒并手动开关灯积攒吞电能量。
 */
public class ZhangAngelRoleData extends SimpleRoleData {

    public static final ResourceLocation SKILL_ID = Noellesroles.id("zhang_angel_lightning");
    public static final ResourceLocation MERGE_SKILL_ID = Noellesroles.id("zhang_angel_merge_electricity");

    public static final int SWALLOW_INTERVAL_TICKS = 10 * 20;
    public static final int SWALLOW_NEEDED = 10;
    public static final int LIGHTNING_COST = 100;
    public static final int FLICKER_RADIUS = 12;
    public static final int FLICKER_TICKS = 8;
    public static final int SENSE_LOSS_TICKS = 30 * 20;
    public static final int SLOWNESS_TICKS = 2 * 60 * 20;
    public static final int SLOWNESS_AMPLIFIER = 1;
    public static final int DARKNESS_BUFF_TICKS = 40;
    public static final int DARK_LIGHT_THRESHOLD = 5;

    public static final int MERGE_DURATION_TICKS = 15 * 20;
    public static final int MERGE_COOLDOWN_SECONDS = 30;
    public static final double MERGE_RANGE = 8.0;
    public static final int MANUAL_TOGGLE_INTERVAL_TICKS = 4;
    public static final int MANUAL_TOGGLES_PER_CHARGE = 10;

    public int swallowCount;
    public long nextSwallowTick;
    public boolean darknessStealthActive;
    @Nullable
    public BlockPos mergedLampPos;
    public long mergeEndGameTime;
    public int manualToggleCount;

    private long lastManualToggleTick;
    @Nullable
    private Vec3 returnPos;
    private boolean manualLitVisual = true;
    private static boolean eventsRegistered;

    private final List<LightFlicker> flickers = new ArrayList<>();

    public ZhangAngelRoleData(RoleDataContext context) {
        super(context);
    }

    public static void registerEvents() {
        if (eventsRegistered) {
            return;
        }
        eventsRegistered = true;
        AllowPlayerDeathWithKiller.EVENT.register((victim, killer, deathReason) ->
                !(victim instanceof ServerPlayer sp && isMergedPlayer(sp)));
        TargetingEvents.ALLOW_SKILL_TARGET.register((actor, target) ->
                !(target instanceof Player p && isMergedPlayer(p)));
        TargetingEvents.ALLOW_GUN_TARGET.register((actor, target) ->
                !(target instanceof Player p && isMergedPlayer(p)));
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            ServerPlayer joined = handler.player;
            ServerLevel level = joined.serverLevel();
            for (ServerPlayer other : level.players()) {
                ZhangAngelRoleData data = RoleData.getNullable(ZhangAngelRoleData.class, other);
                if (data != null && data.isMergedInLamp() && data.mergedLampPos != null) {
                    ServerPlayNetworking.send(joined, new ZhangAngelLampStateS2CPacket(
                            other.getUUID(), true, data.mergedLampPos, data.mergeEndGameTime, data.manualLitVisual));
                }
            }
        });
    }

    public static boolean isLampBlock(@Nullable BlockState state) {
        if (state == null || state.isAir()) {
            return false;
        }
        Block block = state.getBlock();
        if (block instanceof TrainLightBlock || block == Blocks.LIGHT) {
            return false;
        }
        if (block instanceof LightBlockInterface) {
            return true;
        }
        return block instanceof RedstoneLampBlock
                || block instanceof CopperBulbBlock
                || block instanceof LanternBlock
                || block instanceof EndRodBlock
                || block == Blocks.GLOWSTONE
                || block == Blocks.SEA_LANTERN
                || block == Blocks.SHROOMLIGHT
                || block == Blocks.OCHRE_FROGLIGHT
                || block == Blocks.VERDANT_FROGLIGHT
                || block == Blocks.PEARLESCENT_FROGLIGHT
                || block == Blocks.JACK_O_LANTERN;
    }

    public static boolean isMergedPlayer(@Nullable Player player) {
        if (player == null) {
            return false;
        }
        ZhangAngelRoleData data = RoleData.getNullable(ZhangAngelRoleData.class, player);
        return data != null && data.isMergedInLamp();
    }

    public static boolean canToggleNow(long nowTick, long lastToggleTick) {
        return lastToggleTick <= 0L || nowTick - lastToggleTick >= MANUAL_TOGGLE_INTERVAL_TICKS;
    }

    /** 计算一次手动开关灯后的 [新吞电数, 新开关余数]；已满上限时不继续叠加。 */
    public static int[] applyManualToggleCharge(int currentSwallows, int currentToggles,
            int neededSwallows, int togglesPerCharge) {
        if (currentSwallows >= neededSwallows) {
            return new int[] { currentSwallows, currentToggles };
        }
        int nextToggles = currentToggles + 1;
        int nextSwallows = currentSwallows;
        if (nextToggles >= togglesPerCharge) {
            nextToggles -= togglesPerCharge;
            nextSwallows = Math.min(neededSwallows, nextSwallows + 1);
        }
        return new int[] { nextSwallows, nextToggles };
    }

    public static void handleLampActionPacket(ServerPlayer sp, byte action) {
        if (sp == null || !GameUtils.isPlayerAliveAndSurvival(sp)) {
            return;
        }
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(sp.level());
        if (!gameWorld.isRunning() || !gameWorld.isRole(sp, ModRoles.ZHANG_ANGEL)) {
            return;
        }
        ZhangAngelRoleData data = RoleData.getNullable(ZhangAngelRoleData.class, sp);
        if (data == null || !data.isMergedInLamp()) {
            return;
        }
        if (action == ZhangAngelLampActionC2SPacket.ACTION_TOGGLE_LAMP) {
            data.handleManualLampToggle(sp);
        } else if (action == ZhangAngelLampActionC2SPacket.ACTION_EXIT) {
            data.exitLampMerge(sp, true);
        }
    }

    public boolean isMergedInLamp() {
        return mergedLampPos != null && player.level().getGameTime() < mergeEndGameTime;
    }

    @Nullable
    public BlockPos getMergedLampPos() {
        return mergedLampPos;
    }

    public long getMergeEndGameTime() {
        return mergeEndGameTime;
    }

    public int getManualToggleCount() {
        return manualToggleCount;
    }

    @Override
    public void clear() {
        restoreAllFlickers();
        exitLampMerge(player instanceof ServerPlayer sp ? sp : null, false);
        if (darknessStealthActive && player instanceof ServerPlayer sp) {
            clearDarknessBuffs(sp);
        }
        darknessStealthActive = false;
    }

    @Override
    public boolean shouldSyncWith(ServerPlayer p) {
        return p == this.player;
    }

    @Override
    public void serverTick() {
        if (!(player instanceof ServerPlayer sp)) {
            return;
        }
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(sp.level());
        if (!gameWorld.isRunning() || !gameWorld.isRole(sp, ModRoles.ZHANG_ANGEL)) {
            exitLampMerge(sp, false);
            return;
        }

        tickFlickers(sp.serverLevel());

        if (!GameUtils.isPlayerAliveAndSurvival(sp)) {
            restoreAllFlickers();
            exitLampMerge(sp, false);
            if (darknessStealthActive) {
                clearDarknessBuffs(sp);
                darknessStealthActive = false;
                sync();
            }
            return;
        }

        tickSwallow(sp);
        if (mergedLampPos != null) {
            if (!isMergedInLamp() || !isLampBlock(sp.serverLevel().getBlockState(mergedLampPos))) {
                exitLampMerge(sp, true);
                tickDarknessStealth(sp);
                return;
            }
            if (returnPos != null && sp.position().distanceToSqr(returnPos) > 0.05 * 0.05) {
                sp.teleportTo(returnPos.x, returnPos.y, returnPos.z);
            }
            sp.setDeltaMovement(Vec3.ZERO);
            sp.fallDistance = 0.0F;
            applyMergedBuffs(sp);
            return;
        }
        tickDarknessStealth(sp);
    }

    public boolean useMergeElectricity(RoleSkillContext context) {
        ServerPlayer sp = context.player();
        if (sp.isSpectator() || !GameUtils.isPlayerAliveAndSurvival(sp)) {
            return false;
        }
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(sp.level());
        if (!gameWorld.isRunning() || !gameWorld.isSkillAvailable || !gameWorld.isRole(sp, ModRoles.ZHANG_ANGEL)) {
            return false;
        }
        if (isMergedInLamp()) {
            exitLampMerge(sp, true);
            return true;
        }
        if (!context.skillReady()) {
            context.abilityCCA().showUnavailableMessage(MERGE_SKILL_ID);
            return false;
        }

        Vec3 eye = sp.getEyePosition();
        Vec3 end = eye.add(sp.getLookAngle().scale(MERGE_RANGE));
        BlockHitResult hit = sp.level().clip(new ClipContext(
                eye, end, ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, sp));
        if (hit.getType() != HitResult.Type.BLOCK) {
            sp.displayClientMessage(Component.translatable("message.noellesroles.zhang_angel.no_lamp_target")
                    .withStyle(ChatFormatting.RED), true);
            return false;
        }
        BlockPos hitPos = hit.getBlockPos();
        ServerLevel level = sp.serverLevel();
        BlockState state = level.getBlockState(hitPos);
        if (!isLampBlock(state)) {
            sp.displayClientMessage(Component.translatable("message.noellesroles.zhang_angel.no_lamp_target")
                    .withStyle(ChatFormatting.RED), true);
            return false;
        }
        for (ServerPlayer other : level.players()) {
            if (other == sp || !GameUtils.isPlayerAliveAndSurvival(other)) {
                continue;
            }
            ZhangAngelRoleData otherData = RoleData.getNullable(ZhangAngelRoleData.class, other);
            if (otherData != null && otherData.isMergedInLamp() && hitPos.equals(otherData.mergedLampPos)) {
                sp.displayClientMessage(Component.translatable("message.noellesroles.zhang_angel.lamp_occupied")
                        .withStyle(ChatFormatting.RED), true);
                return false;
            }
        }

        returnPos = sp.position();
        mergedLampPos = hitPos.immutable();
        mergeEndGameTime = level.getGameTime() + MERGE_DURATION_TICKS;
        lastManualToggleTick = 0L;
        manualLitVisual = state.hasProperty(BlockStateProperties.LIT) ? state.getValue(BlockStateProperties.LIT) : true;
        darknessStealthActive = false;

        sp.removeEffect(MobEffects.MOVEMENT_SPEED);
        applyMergedBuffs(sp);
        sp.setDeltaMovement(Vec3.ZERO);
        sp.fallDistance = 0.0F;

        sync();
        broadcastLampState(sp, true);
        level.playSound(null, mergedLampPos, TMMSounds.BLOCK_LIGHT_TOGGLE, SoundSource.BLOCKS, 0.8f, 1.35f);
        level.sendParticles(ParticleTypes.ELECTRIC_SPARK,
                mergedLampPos.getX() + 0.5, mergedLampPos.getY() + 0.5, mergedLampPos.getZ() + 0.5,
                20, 0.35, 0.35, 0.35, 0.06);
        sp.displayClientMessage(Component.translatable("message.noellesroles.zhang_angel.merge_start",
                MERGE_DURATION_TICKS / 20).withStyle(ChatFormatting.AQUA), true);
        return true;
    }

    public void handleManualLampToggle(ServerPlayer sp) {
        if (!isMergedInLamp() || mergedLampPos == null) {
            return;
        }
        ServerLevel level = sp.serverLevel();
        long now = level.getGameTime();
        if (!canToggleNow(now, lastManualToggleTick)) {
            return;
        }
        BlockState state = level.getBlockState(mergedLampPos);
        if (!isLampBlock(state)) {
            exitLampMerge(sp, true);
            return;
        }

        lastManualToggleTick = now;
        if (state.hasProperty(BlockStateProperties.LIT)) {
            boolean nextLit = !state.getValue(BlockStateProperties.LIT);
            level.setBlockAndUpdate(mergedLampPos, state.setValue(BlockStateProperties.LIT, nextLit));
            manualLitVisual = nextLit;
        } else {
            manualLitVisual = !manualLitVisual;
        }

        level.playSound(null, mergedLampPos, TMMSounds.BLOCK_LIGHT_TOGGLE, SoundSource.BLOCKS,
                0.6f, manualLitVisual ? 1.25f : 0.95f);
        level.sendParticles(ParticleTypes.ELECTRIC_SPARK,
                mergedLampPos.getX() + 0.5, mergedLampPos.getY() + 0.5, mergedLampPos.getZ() + 0.5,
                6, 0.25, 0.25, 0.25, 0.04);
        broadcastLampState(sp, true);

        int[] updated = applyManualToggleCharge(swallowCount, manualToggleCount, SWALLOW_NEEDED,
                MANUAL_TOGGLES_PER_CHARGE);
        boolean gainedSwallow = updated[0] > swallowCount;
        swallowCount = updated[0];
        manualToggleCount = updated[1];
        if (gainedSwallow) {
            level.sendParticles(ParticleTypes.ELECTRIC_SPARK,
                    mergedLampPos.getX() + 0.5, mergedLampPos.getY() + 0.5, mergedLampPos.getZ() + 0.5,
                    18, 0.4, 0.4, 0.4, 0.08);
            level.playSound(null, mergedLampPos, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 0.7f, 1.6f);
            sp.displayClientMessage(Component.translatable("message.noellesroles.zhang_angel.swallowed",
                    swallowCount, SWALLOW_NEEDED).withStyle(ChatFormatting.AQUA), true);
            if (swallowCount >= SWALLOW_NEEDED) {
                sp.displayClientMessage(Component.translatable("message.noellesroles.zhang_angel.ready")
                        .withStyle(ChatFormatting.GOLD), true);
            }
        }
        sync();
    }

    public void exitLampMerge(@Nullable ServerPlayer sp, boolean notify) {
        if (mergedLampPos == null && mergeEndGameTime == 0L && returnPos == null) {
            return;
        }
        BlockPos oldLamp = mergedLampPos;
        Vec3 savedPos = returnPos;
        mergedLampPos = null;
        mergeEndGameTime = 0L;
        lastManualToggleTick = 0L;
        returnPos = null;
        manualLitVisual = true;

        if (sp != null) {
            sp.removeEffect(ModEffects.NO_COLLIDE);
            sp.removeEffect(MobEffects.INVISIBILITY);
            if (savedPos != null) {
                sp.teleportTo(savedPos.x, savedPos.y, savedPos.z);
            }
            sp.setDeltaMovement(Vec3.ZERO);
            sp.fallDistance = 0.0F;
            broadcastLampState(sp, false);
            sync();
            if (oldLamp != null) {
                sp.serverLevel().playSound(null, oldLamp, TMMSounds.BLOCK_LIGHT_TOGGLE, SoundSource.BLOCKS, 0.6f, 0.9f);
            }
            if (notify && GameUtils.isPlayerAliveAndSurvival(sp)) {
                sp.displayClientMessage(Component.translatable("message.noellesroles.zhang_angel.merge_end")
                        .withStyle(ChatFormatting.YELLOW), true);
            }
        }
    }

    private void broadcastLampState(ServerPlayer sp, boolean active) {
        ZhangAngelLampStateS2CPacket packet = new ZhangAngelLampStateS2CPacket(
                sp.getUUID(),
                active,
                active && mergedLampPos != null ? mergedLampPos : BlockPos.ZERO,
                active ? mergeEndGameTime : 0L,
                manualLitVisual);
        for (ServerPlayer viewer : sp.serverLevel().players()) {
            ServerPlayNetworking.send(viewer, packet);
        }
    }

    private static void applyMergedBuffs(ServerPlayer sp) {
        sp.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, DARKNESS_BUFF_TICKS, 0, false, false, false));
        sp.addEffect(new MobEffectInstance(ModEffects.NO_COLLIDE, DARKNESS_BUFF_TICKS, 0, false, false, false));
    }

    public boolean useLightning(RoleSkillContext context) {
        ServerPlayer sp = context.player();
        if (sp.isSpectator() || !GameUtils.isPlayerAliveAndSurvival(sp)) {
            return false;
        }
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(sp.level());
        if (!gameWorld.isSkillAvailable || !gameWorld.isRole(sp, ModRoles.ZHANG_ANGEL)) {
            return false;
        }
        if (swallowCount < SWALLOW_NEEDED) {
            sp.displayClientMessage(Component.translatable("message.noellesroles.zhang_angel.not_enough_swallows",
                    SWALLOW_NEEDED, swallowCount).withStyle(ChatFormatting.RED), true);
            return false;
        }
        if (!MoneyUtils.hasBalance(sp, LIGHTNING_COST)) {
            MoneyUtils.sendNotEnoughtMoneyMessage(sp, LIGHTNING_COST);
            return false;
        }
        ServerPlayer target = context.getTargetAsPlayer();
        if (target == null || target == sp || !GameUtils.isPlayerAliveAndSurvival(target)) {
            context.displayNoTargetMessage();
            return false;
        }

        if (!MoneyUtils.cost(sp, LIGHTNING_COST)) {
            MoneyUtils.sendNotEnoughtMoneyMessage(sp, LIGHTNING_COST);
            return false;
        }

        swallowCount -= SWALLOW_NEEDED;
        sync();

        strikeLightning(sp, target);
        return true;
    }

    public int getSwallowCount() {
        return swallowCount;
    }

    public boolean isDarknessStealthActive() {
        return darknessStealthActive;
    }

    private void tickSwallow(ServerPlayer sp) {
        long now = GameUtils.getTicksFromGameStart(sp.level());
        if (nextSwallowTick <= 0) {
            nextSwallowTick = now + SWALLOW_INTERVAL_TICKS;
            return;
        }
        if (now < nextSwallowTick) {
            return;
        }
        nextSwallowTick = now + SWALLOW_INTERVAL_TICKS;
        swallowElectricity(sp);
    }

    private void swallowElectricity(ServerPlayer sp) {
        boolean wasReady = swallowCount >= SWALLOW_NEEDED;
        if (!wasReady) {
            swallowCount++;
        }
        flickerNearbyLights(sp);
        spawnSwallowFx(sp);
        if (!wasReady) {
            sync();
            sp.displayClientMessage(Component.translatable("message.noellesroles.zhang_angel.swallowed",
                    swallowCount, SWALLOW_NEEDED).withStyle(ChatFormatting.AQUA), true);
            if (swallowCount >= SWALLOW_NEEDED) {
                sp.displayClientMessage(Component.translatable("message.noellesroles.zhang_angel.ready")
                        .withStyle(ChatFormatting.GOLD), true);
            }
        }
    }

    private void flickerNearbyLights(ServerPlayer sp) {
        var blackout = SREWorldBlackoutComponent.KEY.maybeGet(sp.level()).orElse(null);
        if (blackout != null && blackout.isBlackoutActive()) {
            return;
        }
        ServerLevel level = sp.serverLevel();
        BlockPos origin = sp.blockPosition();
        int radiusSqr = FLICKER_RADIUS * FLICKER_RADIUS;
        for (BlockPos pos : GameUtils.resetPoints) {
            if (pos.distSqr(origin) > radiusSqr || pos.equals(mergedLampPos)) {
                continue;
            }
            BlockState state = level.getBlockState(pos);
            if (!state.hasProperty(BlockStateProperties.LIT) || !state.hasProperty(TMMProperties.ACTIVE)) {
                continue;
            }
            flickers.add(new LightFlicker(pos.immutable(), state.getValue(BlockStateProperties.LIT),
                    state.getValue(TMMProperties.ACTIVE), FLICKER_TICKS));
            setLight(level, pos, false, false);
        }
        if (!flickers.isEmpty()) {
            level.playSound(null, origin, TMMSounds.BLOCK_LIGHT_TOGGLE, SoundSource.BLOCKS, 0.6f, 1.15f);
        }
    }

    private void tickFlickers(ServerLevel level) {
        if (flickers.isEmpty()) {
            return;
        }
        var blackout = SREWorldBlackoutComponent.KEY.maybeGet(level).orElse(null);
        if (blackout != null && blackout.isBlackoutActive()) {
            flickers.clear();
            return;
        }
        for (LightFlicker flicker : new ArrayList<>(flickers)) {
            flicker.ticksLeft--;
            if (flicker.ticksLeft == 6 || flicker.ticksLeft == 2) {
                setLight(level, flicker.pos, true, true);
            } else if (flicker.ticksLeft == 4) {
                setLight(level, flicker.pos, false, false);
            } else if (flicker.ticksLeft <= 0) {
                setLight(level, flicker.pos, flicker.originalLit, flicker.originalActive);
                flickers.remove(flicker);
            }
        }
    }

    private void restoreAllFlickers() {
        if (!(player.level() instanceof ServerLevel level) || flickers.isEmpty()) {
            flickers.clear();
            return;
        }
        for (LightFlicker flicker : flickers) {
            setLight(level, flicker.pos, flicker.originalLit, flicker.originalActive);
        }
        flickers.clear();
    }

    private static void setLight(ServerLevel level, BlockPos pos, boolean lit, boolean active) {
        BlockState state = level.getBlockState(pos);
        if (!state.hasProperty(BlockStateProperties.LIT) || !state.hasProperty(TMMProperties.ACTIVE)) {
            return;
        }
        BlockState updated = state.setValue(BlockStateProperties.LIT, lit).setValue(TMMProperties.ACTIVE, active);
        if (updated != state) {
            level.setBlockAndUpdate(pos, updated);
        }
    }

    private void tickDarknessStealth(ServerPlayer sp) {
        boolean inDarkness = isInDarkness(sp);
        if (inDarkness) {
            applyDarknessBuffs(sp);
            if (!darknessStealthActive) {
                darknessStealthActive = true;
                sync();
            }
        } else if (darknessStealthActive) {
            clearDarknessBuffs(sp);
            darknessStealthActive = false;
            sync();
        }
    }

    private static boolean isInDarkness(ServerPlayer sp) {
        int lightLevel = sp.level().getRawBrightness(sp.blockPosition(), 0);
        var blackout = SREWorldBlackoutComponent.KEY.maybeGet(sp.level()).orElse(null);
        return lightLevel <= DARK_LIGHT_THRESHOLD || (blackout != null && blackout.isBlackoutActive());
    }

    private static void applyDarknessBuffs(ServerPlayer sp) {
        sp.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, DARKNESS_BUFF_TICKS, 0, false, false, false));
        sp.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, DARKNESS_BUFF_TICKS, 0, false, false, false));
    }

    private static void clearDarknessBuffs(ServerPlayer sp) {
        sp.removeEffect(MobEffects.INVISIBILITY);
        sp.removeEffect(MobEffects.MOVEMENT_SPEED);
    }

    private static void spawnSwallowFx(ServerPlayer sp) {
        ServerLevel level = sp.serverLevel();
        level.sendParticles(ParticleTypes.ELECTRIC_SPARK, sp.getX(), sp.getY() + 1.0, sp.getZ(),
                18, 0.4, 0.6, 0.4, 0.08);
        level.playSound(null, sp.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 0.7f, 1.6f);
    }

    private static void strikeLightning(ServerPlayer caster, ServerPlayer target) {
        ServerLevel level = target.serverLevel();
        LightningBolt lightning = EntityType.LIGHTNING_BOLT.create(level);
        if (lightning != null) {
            lightning.moveTo(target.getX(), target.getY(), target.getZ());
            lightning.setVisualOnly(true);
            level.addFreshEntity(lightning);
        }

        Disability disability = Disability.random(level);
        disability.apply(target);

        caster.displayClientMessage(Component.translatable("message.noellesroles.zhang_angel.lightning_cast",
                target.getName(),
                Component.translatable(disability.translationKey)).withStyle(ChatFormatting.GOLD), true);
        target.displayClientMessage(Component.translatable("message.noellesroles.zhang_angel.lightning_hit",
                Component.translatable(disability.translationKey)).withStyle(ChatFormatting.RED), true);
        level.playSound(null, target.blockPosition(), SoundEvents.LIGHTNING_BOLT_THUNDER, SoundSource.WEATHER,
                2.0f, 1.2f);
    }

    @Override
    public void writeToSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
        tag.putInt("swallowCount", swallowCount);
        tag.putLong("nextSwallowTick", nextSwallowTick);
        tag.putBoolean("darknessStealthActive", darknessStealthActive);
        tag.putInt("manualToggleCount", manualToggleCount);
        if (mergedLampPos != null) {
            tag.putBoolean("hasMergedLamp", true);
            tag.putInt("mergedLampX", mergedLampPos.getX());
            tag.putInt("mergedLampY", mergedLampPos.getY());
            tag.putInt("mergedLampZ", mergedLampPos.getZ());
            tag.putLong("mergeEndGameTime", mergeEndGameTime);
        } else {
            tag.putBoolean("hasMergedLamp", false);
        }
    }

    @Override
    public void readFromSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
        swallowCount = tag.getInt("swallowCount");
        nextSwallowTick = tag.getLong("nextSwallowTick");
        darknessStealthActive = tag.getBoolean("darknessStealthActive");
        manualToggleCount = tag.getInt("manualToggleCount");
        if (tag.getBoolean("hasMergedLamp")) {
            mergedLampPos = new BlockPos(tag.getInt("mergedLampX"), tag.getInt("mergedLampY"),
                    tag.getInt("mergedLampZ"));
            mergeEndGameTime = tag.getLong("mergeEndGameTime");
        } else {
            mergedLampPos = null;
            mergeEndGameTime = 0L;
        }
    }

    private enum Disability {
        SLOWNESS("message.noellesroles.zhang_angel.disability.slowness") {
            @Override
            void apply(ServerPlayer target) {
                target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, SLOWNESS_TICKS,
                        SLOWNESS_AMPLIFIER, false, false, true));
            }
        },
        BLINDNESS("message.noellesroles.zhang_angel.disability.blindness") {
            @Override
            void apply(ServerPlayer target) {
                target.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, SENSE_LOSS_TICKS, 0, false, false, true));
                target.addEffect(new MobEffectInstance(ModEffects.BLIND_VISION, SENSE_LOSS_TICKS, 0, false, false, true));
            }
        },
        DEAFNESS("message.noellesroles.zhang_angel.disability.deafness") {
            @Override
            void apply(ServerPlayer target) {
                target.addEffect(new MobEffectInstance(ModEffects.DEAFNESS, SENSE_LOSS_TICKS, 0, false, false, true));
            }
        },
        LIMP("message.noellesroles.zhang_angel.disability.limp") {
            @Override
            void apply(ServerPlayer target) {
                target.addEffect(new MobEffectInstance(ModEffects.LIMP, SENSE_LOSS_TICKS, 0, false, false, true));
            }
        };

        final String translationKey;

        Disability(String translationKey) {
            this.translationKey = translationKey;
        }

        abstract void apply(ServerPlayer target);

        static Disability random(ServerLevel level) {
            Disability[] values = values();
            return values[level.random.nextInt(values.length)];
        }
    }

    private static final class LightFlicker {
        final BlockPos pos;
        final boolean originalLit;
        final boolean originalActive;
        int ticksLeft;

        LightFlicker(BlockPos pos, boolean originalLit, boolean originalActive, int ticksLeft) {
            this.pos = pos;
            this.originalLit = originalLit;
            this.originalActive = originalActive;
            this.ticksLeft = ticksLeft;
        }
    }
}
