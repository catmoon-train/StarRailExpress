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

package io.wifi.starrailexpress.content.anniversary;

import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.content.anniversary.AnniversaryCandySyncPayload.PlayerCandyState;
import io.wifi.starrailexpress.content.anniversary.AnniversaryCandySyncPayload.PoopPileState;
import io.wifi.starrailexpress.event.ItemGameplayEvents;
import io.wifi.starrailexpress.event.OnGameTrueStarted;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.util.ParticleFx;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.agmas.harpymodloader.events.ResetPlayerEvent;
import org.agmas.noellesroles.init.ModEffects;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 周年庆糖果服务端逻辑管理器：
 * <ul>
 *     <li>每局糖果限拿 2 次，第 3 次触发断手流血死亡</li>
 *     <li>11 种颜色糖果效果与定时同步到客户端</li>
 *     <li>棕色糖果地面大便滑倒判定</li>
 * </ul>
 */
public final class AnniversaryCandyManager {

    private static final ResourceLocation RED_SHRINK_MODIFIER_ID = SRE.id("anniversary_red_shrink");
    private static final ResourceLocation CANDY_GREED_DEATH = SRE.id("anniversary_candy_greed");

    private static final double MIN_SHRINK_DELTA = -0.20D; // 碰撞箱最多缩小 20%（最低 0.80）

    /** {@link #recordCandyTake} 的返回值：本次拿取已触发断手流血死亡。 */
    private static final int DEATH_TAKEN = -1;

    private static final DustParticleOptions BLOOD_DUST = new DustParticleOptions(new Vector3f(0.75F, 0.05F, 0.08F), 1.3F);
    private static final DustParticleOptions YELLOW_DUST = new DustParticleOptions(new Vector3f(1.0F, 0.85F, 0.12F), 1.0F);
    private static final DustParticleOptions PURPLE_DUST = new DustParticleOptions(new Vector3f(0.72F, 0.25F, 0.95F), 1.1F);
    private static final DustParticleOptions BROWN_DUST = new DustParticleOptions(new Vector3f(0.45F, 0.28F, 0.12F), 1.2F);
    private static final DustParticleOptions PINK_DUST = new DustParticleOptions(new Vector3f(1.0F, 0.42F, 0.72F), 1.6F);

    private static final Map<UUID, Integer> ROUND_TAKEN_COUNT = new HashMap<>();
    private static final Map<UUID, ActiveState> ACTIVE_STATES = new HashMap<>();
    private static final List<PoopPile> POOP_PILES = new ArrayList<>();

    private static int tickCounter = 0;
    private static boolean dirtySync = false;
    private static boolean hadActiveLastSync = false;

    private AnniversaryCandyManager() {
    }

    public static void register() {
        ServerTickEvents.END_SERVER_TICK.register(AnniversaryCandyManager::onServerTick);
        OnGameTrueStarted.EVENT.register(level -> resetAllForRound(level.getServer()));
        ResetPlayerEvent.EVENT.register(player -> {
            if (player instanceof ServerPlayer sp) {
                clearPlayerState(sp, true);
            }
        });
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) ->
                ServerPlayNetworking.send(handler.player, buildPayload()));
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            UUID id = handler.player.getUUID();
            ACTIVE_STATES.remove(id);
            ROUND_TAKEN_COUNT.remove(id);
            removeShrinkModifier(handler.player);
            dirtySync = true;
        });
        // 活动规则走统一地面拾取门禁，不把 instanceof 判断塞进通用 Mixin。
        ItemGameplayEvents.ALLOW_WORLD_PICKUP.register((player, stack) -> {
            if (!(player instanceof ServerPlayer serverPlayer)
                    || !(stack.getItem() instanceof AnniversaryCandyItem)) {
                return true;
            }
            return onAttemptPickupCandy(serverPlayer);
        });
    }

    public static void resetAllForRound(MinecraftServer server) {
        ROUND_TAKEN_COUNT.clear();
        ACTIVE_STATES.clear();
        POOP_PILES.clear();
        if (server != null) {
            for (ServerPlayer p : server.getPlayerList().getPlayers()) {
                removeShrinkModifier(p);
            }
            broadcastSync(server);
        }
    }

    public static void onTakeCandyFromBowl(ServerPlayer player, BlockPos pos) {
        int taken = recordCandyTake(player);
        if (taken == DEATH_TAKEN) {
            return;
        }
        AnniversaryCandyType rolled = AnniversaryCandyType.randomAny(player.getRandom());
        ItemStack stack = new ItemStack(AnniversaryCandyRegistry.getCandy(rolled), 1);
        if (!player.getInventory().add(stack)) {
            player.drop(stack, false);
        }
        ServerLevel level = player.serverLevel();
        level.playSound(null, pos, SoundEvents.ITEM_PICKUP, SoundSource.PLAYERS, 0.7F, 1.25F);
        level.sendParticles(ParticleTypes.HAPPY_VILLAGER,
                pos.getX() + 0.5, pos.getY() + 0.55, pos.getZ() + 0.5,
                8, 0.2, 0.15, 0.2, 0.02);
        // actionbar 同时只能显示一条消息：把"获得糖果"和次数/死亡警告合成一条，
        // 否则后发的获得提示会把第 2 次拿取时的死亡警告直接覆盖掉。
        player.displayClientMessage(buildTakeMessage(rolled, taken), true);
    }

    /**
     * 拼装拿糖后显示在 actionbar 上的文本。
     *
     * @param rolled 本次拿到的糖果颜色
     * @param taken  本局第几次拿取（1/2），0 表示创造/旁观模式未计数
     */
    private static Component buildTakeMessage(AnniversaryCandyType rolled, int taken) {
        Component candyName = Component.translatable(rolled.translationKey());
        if (taken == 2) {
            // 已经到达死亡目标线之前：必须在此时就提醒玩家"再拿一次就会死亡"
            return Component.translatable("message.starrailexpress.candy.take_2_got", candyName)
                    .withStyle(ChatFormatting.RED, ChatFormatting.BOLD);
        }
        if (taken == 1) {
            return Component.translatable("message.starrailexpress.candy.take_1_got", candyName)
                    .withStyle(ChatFormatting.GOLD);
        }
        return Component.translatable("message.starrailexpress.candy.got", candyName);
    }

    /**
     * 拾取掉落的周年庆糖果时检查每局次数限制，由统一地面拾取门禁调用。
     *
     * @return {@code true} 允许拾取，{@code false} 已触发第 3 次断手并取消拾取。
     */
    public static boolean onAttemptPickupCandy(ServerPlayer player) {
        int taken = recordCandyTake(player);
        if (taken == DEATH_TAKEN) {
            return false;
        }
        if (taken > 0) {
            player.displayClientMessage(takeStatusComponent(taken), true);
        }
        return true;
    }

    /**
     * 拾取他人丢弃或掉落的周年庆糖果：不计入每局拿糖次数，也不触发断手。
     */
    public static boolean onAttemptPickupCandy(ServerPlayer player, net.minecraft.world.entity.item.ItemEntity itemEntity) {
        return true;
    }

    /**
     * 记录一次拿糖。
     *
     * @return 本次拿取后的次数：1/2 表示这是本局第几颗，0 表示创造/旁观模式未计数，
     *         {@link #DEATH_TAKEN} 表示已触发断手流血死亡。
     */
    private static int recordCandyTake(ServerPlayer player) {
        if (player.isCreative() || player.isSpectator()) {
            return 0;
        }
        UUID id = player.getUUID();
        int next = ROUND_TAKEN_COUNT.getOrDefault(id, 0) + 1;
        ROUND_TAKEN_COUNT.put(id, next);

        if (next >= 3) {
            // 第 3 次拿取糖果：直接断手，流血死亡
            triggerHandSeverDeath(player);
            return DEATH_TAKEN;
        }
        return next;
    }

    /**
     * 拿糖次数提示（不包含糖果名称，用于地面拾取等没有糖果信息的场景）。
     */
    private static Component takeStatusComponent(int taken) {
        if (taken >= 2) {
            return Component.translatable("message.starrailexpress.candy.take_2")
                    .withStyle(ChatFormatting.RED, ChatFormatting.BOLD);
        }
        return Component.translatable("message.starrailexpress.candy.take_1")
                .withStyle(ChatFormatting.GOLD);
    }

    private static void triggerHandSeverDeath(ServerPlayer player) {
        ActiveState state = ACTIVE_STATES.computeIfAbsent(player.getUUID(), k -> new ActiveState());
        if (state.bleedTicks > 0) {
            return;
        }
        state.bleedTicks = 60;
        dirtySync = true;

        ServerLevel level = player.serverLevel();
        level.playSound(null, player.blockPosition(), SoundEvents.SHEEP_SHEAR, SoundSource.PLAYERS, 1.2F, 0.6F);
        level.playSound(null, player.blockPosition(), SoundEvents.PLAYER_HURT, SoundSource.PLAYERS, 1.2F, 0.75F);
        level.playSound(null, player.blockPosition(), SoundEvents.WITHER_HURT, SoundSource.PLAYERS, 0.85F, 0.8F);

        level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.REDSTONE_BLOCK.defaultBlockState()),
                player.getX(), player.getY() + 1.0, player.getZ(), 32, 0.35, 0.45, 0.35, 0.12);
        level.sendParticles(BLOOD_DUST,
                player.getX(), player.getY() + 1.05, player.getZ(), 28, 0.35, 0.4, 0.35, 0.04);

        player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 70, 3, false, false, false));
        player.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 70, 0, false, false, false));
        player.displayClientMessage(
                Component.translatable("message.starrailexpress.candy.take_3_sever")
                        .withStyle(ChatFormatting.DARK_RED, ChatFormatting.BOLD),
                true);
    }

    public static void onEatCandy(ServerPlayer eater, AnniversaryCandyType type) {
        if (type == AnniversaryCandyType.BLACK) {
            AnniversaryCandyType rolled = AnniversaryCandyType.randomNonBlack(eater.getRandom());
            eater.displayClientMessage(
                    Component.translatable("message.starrailexpress.candy.black_roll",
                            Component.translatable(rolled.translationKey()))
                            .withStyle(ChatFormatting.LIGHT_PURPLE),
                    true);
            applyCandyEffect(eater, rolled);
            return;
        }
        applyCandyEffect(eater, type);
    }

    private static void applyCandyEffect(ServerPlayer eater, AnniversaryCandyType type) {
        ServerLevel level = eater.serverLevel();
        ActiveState state = ACTIVE_STATES.computeIfAbsent(eater.getUUID(), k -> new ActiveState());

        switch (type) {
            case RED -> {
                state.redFireTicks = 160; // 8秒喷火
                level.playSound(null, eater.blockPosition(), SoundEvents.BLAZE_SHOOT, SoundSource.PLAYERS, 1.0F, 1.0F);
                eater.displayClientMessage(Component.translatable("message.starrailexpress.candy.eat_red")
                        .withStyle(ChatFormatting.RED), true);
            }
            case ORANGE -> {
                state.orangeGlowTicks = 400; // 20秒
                level.playSound(null, eater.blockPosition(), SoundEvents.BEACON_POWER_SELECT, SoundSource.PLAYERS, 0.9F, 1.4F);
                eater.displayClientMessage(Component.translatable("message.starrailexpress.candy.eat_orange")
                        .withStyle(ChatFormatting.GOLD), true);
            }
            case YELLOW -> {
                state.yellowSprintTicks = 400; // 20秒
                eater.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 400, 2, false, true, true));
                eater.setSprinting(true);
                level.playSound(null, eater.blockPosition(), SoundEvents.BREEZE_JUMP, SoundSource.PLAYERS, 0.9F, 1.2F);
                eater.displayClientMessage(Component.translatable("message.starrailexpress.candy.eat_yellow")
                        .withStyle(ChatFormatting.YELLOW), true);
            }
            case GREEN -> {
                eater.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION, 300, 0, false, true, true));
                eater.addEffect(new MobEffectInstance(ModEffects.INFINITE_STAMINA, 300, 0, false, true, true));
                eater.addEffect(new MobEffectInstance(MobEffects.CONFUSION, 300, 0, false, true, true));
                eater.addEffect(new MobEffectInstance(ModEffects.VIRTUAL_HEALTH_RESTORE, 300, 0, false, true, true));
                level.sendParticles(ParticleTypes.HAPPY_VILLAGER,
                        eater.getX(), eater.getY() + 1.0, eater.getZ(), 24, 0.45, 0.55, 0.45, 0.05);
                level.playSound(null, eater.blockPosition(), SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.PLAYERS, 1.0F, 1.1F);
                eater.displayClientMessage(Component.translatable("message.starrailexpress.candy.eat_green")
                        .withStyle(ChatFormatting.GREEN), true);
            }
            case CYAN -> {
                state.cyanRainbowTicks = 1200; // 60秒
                level.playSound(null, eater.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 1.1F, 1.2F);
                eater.displayClientMessage(Component.translatable("message.starrailexpress.candy.eat_cyan")
                        .withStyle(ChatFormatting.AQUA), true);
            }
            case BLUE -> {
                state.blueEspInvertTicks = 300; // 15秒
                level.playSound(null, eater.blockPosition(), SoundEvents.ENDER_EYE_DEATH, SoundSource.PLAYERS, 1.0F, 1.1F);
                eater.displayClientMessage(Component.translatable("message.starrailexpress.candy.eat_blue")
                        .withStyle(ChatFormatting.BLUE), true);
            }
            case PURPLE -> {
                state.purpleHeliTicks = 700; // 35秒
                level.playSound(null, eater.blockPosition(), SoundEvents.ELYTRA_FLYING, SoundSource.PLAYERS, 0.85F, 1.4F);
                eater.displayClientMessage(Component.translatable("message.starrailexpress.candy.eat_purple")
                        .withStyle(ChatFormatting.DARK_PURPLE), true);
            }
            case BROWN -> {
                POOP_PILES.add(new PoopPile(level, eater.getX(), eater.getY(), eater.getZ(), eater.getUUID()));
                level.playSound(null, eater.blockPosition(), SoundEvents.SLIME_SQUISH, SoundSource.PLAYERS, 1.0F, 0.65F);
                level.sendParticles(BROWN_DUST,
                        eater.getX(), eater.getY() + 0.15, eater.getZ(), 18, 0.3, 0.1, 0.3, 0.02);
                eater.displayClientMessage(Component.translatable("message.starrailexpress.candy.eat_brown")
                        .withStyle(ChatFormatting.GOLD), true);
            }
            case WHITE -> {
                state.whiteAscendTicks = 90; // 4.5秒渐白升天，之后长出小翅膀并缓降
                state.whiteWingsTicks = 0;
                eater.addEffect(new MobEffectInstance(MobEffects.LEVITATION, 90, 0, false, false, true));
                level.playSound(null, eater.blockPosition(), SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 1.1F, 1.25F);
                level.playSound(null, eater.blockPosition(), SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.PLAYERS, 0.85F, 1.2F);
                eater.displayClientMessage(Component.translatable("message.starrailexpress.candy.eat_white")
                        .withStyle(ChatFormatting.WHITE), true);
            }
            case PINK -> {
                triggerPinkExplosion(eater, level, state);
                eater.displayClientMessage(Component.translatable("message.starrailexpress.candy.eat_pink")
                        .withStyle(ChatFormatting.LIGHT_PURPLE, ChatFormatting.BOLD), true);
            }
            case BLACK -> {
                // BLACK 入口已随机分发，不会进入这里
            }
        }
        dirtySync = true;
    }

    private static void triggerPinkExplosion(ServerPlayer eater, ServerLevel level, ActiveState state) {
        Vec3 pos = eater.position();
        level.sendParticles(ParticleTypes.EXPLOSION_EMITTER, pos.x, pos.y + 1.0, pos.z, 3, 0.5, 0.5, 0.5, 0.1);
        level.sendParticles(ParticleTypes.FIREWORK, pos.x, pos.y + 1.0, pos.z, 55, 1.2, 1.2, 1.2, 0.25);
        level.sendParticles(PINK_DUST, pos.x, pos.y + 1.0, pos.z, 45, 1.8, 1.2, 1.8, 0.05);

        level.playSound(null, eater.blockPosition(), SoundEvents.GENERIC_EXPLODE.value(), SoundSource.PLAYERS, 1.6F, 1.0F);
        level.playSound(null, eater.blockPosition(), SoundEvents.FIREWORK_ROCKET_LARGE_BLAST, SoundSource.PLAYERS, 1.4F, 1.1F);

        // 自身直接炸上天（非致死，落地期间免除摔落伤害）
        Vec3 vel = eater.getDeltaMovement();
        eater.setDeltaMovement(vel.x * 0.4, 2.65, vel.z * 0.4);
        eater.hurtMarked = true;
        eater.resetFallDistance();
        state.pinkNoFallTicks = 140;
        state.pinkSpiralTicks = 60;

        // 对周围存活玩家只做非致死炸飞弹开，不造成死亡
        double radiusSq = 6.5D * 6.5D;
        for (ServerPlayer other : level.players()) {
            if (other == eater || !GameUtils.isPlayerAliveAndSurvival(other)) {
                continue;
            }
            if (other.distanceToSqr(eater) <= radiusSq) {
                Vec3 delta = other.position().subtract(pos);
                Vec3 horiz = new Vec3(delta.x, 0.0, delta.z);
                if (horiz.lengthSqr() < 0.01D) {
                    horiz = new Vec3(1.0, 0.0, 0.0);
                } else {
                    horiz = horiz.normalize();
                }
                other.setDeltaMovement(horiz.x * 0.95, 0.55, horiz.z * 0.95);
                other.hurtMarked = true;
                other.resetFallDistance();
            }
        }
    }

    // ═════════════════════════════════════════════════════════════════════
    // Tick 更新
    // ═════════════════════════════════════════════════════════════════════

    private static void onServerTick(MinecraftServer server) {
        tickCounter++;
        boolean anyActive = false;

        // 1. 更新玩家糖果状态
        // 快照后遍历：击杀 / 重置玩家的回调会在 tick 中途直接改动 ACTIVE_STATES，
        // 用实时 HashMap 迭代器删除会触发 ConcurrentModificationException。
        for (Map.Entry<UUID, ActiveState> entry : new ArrayList<>(ACTIVE_STATES.entrySet())) {
            UUID uuid = entry.getKey();
            ActiveState state = entry.getValue();
            if (ACTIVE_STATES.get(uuid) != state) {
                continue;
            }
            ServerPlayer player = server.getPlayerList().getPlayer(uuid);
            if (player == null) {
                ACTIVE_STATES.remove(uuid, state);
                dirtySync = true;
                continue;
            }
            if (!GameUtils.isPlayerAliveAndSurvival(player) && !player.isCreative()) {
                ACTIVE_STATES.remove(uuid, state);
                removeShrinkModifier(player);
                dirtySync = true;
                continue;
            }

            if (state.bleedTicks > 0) {
                state.bleedTicks--;
                if (tickCounter % 5 == 0) {
                    player.serverLevel().sendParticles(BLOOD_DUST,
                            player.getX(), player.getY() + 0.9, player.getZ(), 8, 0.25, 0.25, 0.25, 0.02);
                }
                if (state.bleedTicks == 0) {
                    ROUND_TAKEN_COUNT.remove(uuid);
                    GameUtils.killPlayer(player, true, null, CANDY_GREED_DEATH);
                    dirtySync = true;
                }
            }

            if (state.redFireTicks > 0) {
                state.redFireTicks--;
                tickRedFireBreath(player);
            }

            if (state.orangeGlowTicks > 0) {
                state.orangeGlowTicks--;
                tickOrangeFlashAura(player, state);
            }

            if (state.yellowSprintTicks > 0) {
                state.yellowSprintTicks--;
                player.setSprinting(true);
                if (tickCounter % 3 == 0) {
                    player.serverLevel().sendParticles(YELLOW_DUST,
                            player.getX(), player.getY() + 0.25, player.getZ(), 4, 0.25, 0.15, 0.25, 0.01);
                }
            }

            if (state.cyanRainbowTicks > 0) {
                state.cyanRainbowTicks--;
                if (tickCounter % 6 == 0) {
                    float hue = ((tickCounter * 4) % 360) / 360.0F;
                    int rgb = Mth.hsvToRgb(hue, 0.9F, 1.0F);
                    Vector3f col = new Vector3f(((rgb >> 16) & 0xFF) / 255.0F,
                            ((rgb >> 8) & 0xFF) / 255.0F, (rgb & 0xFF) / 255.0F);
                    player.serverLevel().sendParticles(new DustParticleOptions(col, 1.05F),
                            player.getX(), player.getY() + 1.0, player.getZ(), 3, 0.35, 0.5, 0.35, 0.01);
                }
            }

            if (state.blueEspInvertTicks > 0) {
                state.blueEspInvertTicks--;
            }

            if (state.purpleHeliTicks > 0) {
                state.purpleHeliTicks--;
                if (tickCounter % 3 == 0) {
                    double ang = (tickCounter * 0.7) % (Math.PI * 2.0);
                    player.serverLevel().sendParticles(PURPLE_DUST,
                            player.getX() + Math.cos(ang) * 0.7,
                            player.getY() + 1.75,
                            player.getZ() + Math.sin(ang) * 0.7,
                            2, 0.05, 0.05, 0.05, 0.01);
                }
            }

            if (state.whiteAscendTicks > 0) {
                state.whiteAscendTicks--;
                ServerLevel level = player.serverLevel();
                if (tickCounter % 3 == 0) {
                    level.sendParticles(ParticleTypes.END_ROD,
                            player.getX(), player.getY() + 0.8, player.getZ(), 4, 0.4, 0.6, 0.4, 0.02);
                }
                if (tickCounter % 18 == 0) {
                    level.playSound(null, player.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME,
                            SoundSource.PLAYERS, 0.9F, 1.35F);
                }
                if (state.whiteAscendTicks == 0) {
                    state.whiteWingsTicks = 400; // 20秒小翅膀 + 缓降
                    player.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 400, 0, false, true, true));
                    level.playSound(null, player.blockPosition(), SoundEvents.PLAYER_LEVELUP,
                            SoundSource.PLAYERS, 1.0F, 1.5F);
                    level.sendParticles(ParticleTypes.END_ROD,
                            player.getX(), player.getY() + 1.8, player.getZ(), 22, 0.45, 0.3, 0.45, 0.08);
                    dirtySync = true;
                }
            }

            if (state.whiteWingsTicks > 0) {
                state.whiteWingsTicks--;
            }

            if (state.pinkNoFallTicks > 0) {
                state.pinkNoFallTicks--;
                player.resetFallDistance();
            }

            if (state.pinkSpiralTicks > 0) {
                state.pinkSpiralTicks--;
                if (state.pinkSpiralTicks < 52 && player.onGround()) {
                    state.pinkSpiralTicks = 0;
                    dirtySync = true;
                }
            }

            if (state.redShrinkTicks > 0) {
                state.redShrinkTicks--;
                if (state.redShrinkTicks == 0) {
                    state.redShrinkProgress = 0.0F;
                    removeShrinkModifier(player);
                    dirtySync = true;
                }
            }

            if (state.isEmpty()) {
                ACTIVE_STATES.remove(uuid, state);
                dirtySync = true;
            } else {
                anyActive = true;
            }
        }

        // 2. 更新地面大便与踩踏滑倒检测（同样使用快照，避免遍历期间新增 / 清理大便）
        for (PoopPile pile : new ArrayList<>(POOP_PILES)) {
            pile.remainingTicks--;
            if (pile.ownerImmunityTicks > 0) {
                pile.ownerImmunityTicks--;
            }
            if (pile.remainingTicks <= 0) {
                POOP_PILES.remove(pile);
                dirtySync = true;
                continue;
            }
            anyActive = true;
            tickPoopPile(pile);
        }

        // 常规校时降到每 10 tick 一批（状态变化仍由 dirtySync 立即下发），避免高频全员广播。
        if (dirtySync || (anyActive && tickCounter % 10 == 0) || (!anyActive && hadActiveLastSync)) {
            broadcastSync(server);
            dirtySync = false;
            hadActiveLastSync = anyActive;
        }
    }

    private static void tickRedFireBreath(ServerPlayer eater) {
        ServerLevel level = eater.serverLevel();
        Vec3 eye = eater.getEyePosition();
        Vec3 look = eater.getLookAngle().normalize();

        if (tickCounter % 2 == 0) {
            // 沿视线的一段火焰：合并成一个包，散布参数覆盖整段，不再逐点发包。
            Vec3 end = eye.add(look.scale(5 * 0.78D));
            ParticleFx.segment(level, ParticleTypes.FLAME,
                    eye.add(0.0D, -0.15D, 0.0D), end.add(0.0D, -0.15D, 0.0D),
                    10, 0.05D, 0.03D);
        }
        if (tickCounter % 20 == 0) {
            level.playSound(null, eater.blockPosition(), SoundEvents.BLAZE_SHOOT, SoundSource.PLAYERS, 0.75F, 1.15F);
        }

        if (tickCounter % 4 == 0) {
            for (ServerPlayer target : level.players()) {
                if (target == eater || !GameUtils.isPlayerAliveAndSurvival(target)) {
                    continue;
                }
                Vec3 toTarget = target.getEyePosition().subtract(eye);
                double dist = toTarget.length();
                if (dist > 4.5D || dist < 0.05D) {
                    continue;
                }
                if (toTarget.normalize().dot(look) < 0.72D) {
                    continue;
                }
                if (!hasLineOfSight(level, eye, target.getEyePosition(), eater)) {
                    continue;
                }
                target.igniteForSeconds(2);
                shrinkPlayerScale(target);
            }
        }
    }

    private static void shrinkPlayerScale(ServerPlayer target) {
        AttributeInstance attr = target.getAttribute(Attributes.SCALE);
        if (attr == null) {
            return;
        }
        ActiveState targetState = ACTIVE_STATES.computeIfAbsent(target.getUUID(), k -> new ActiveState());
        if (tickCounter - targetState.lastRedShrinkTick < 4) {
            return;
        }
        targetState.lastRedShrinkTick = tickCounter;
        targetState.redShrinkTicks = 200; // 10秒时限

        float nextProgress = Math.min(1.0F, targetState.redShrinkProgress + 0.08F);
        if (nextProgress != targetState.redShrinkProgress) {
            targetState.redShrinkProgress = nextProgress;
            dirtySync = true;
        }

        double currentScale = attr.getValue();
        double minScale = 0.80D; // 碰撞箱仅变小 20%
        if (currentScale <= minScale + 1e-4D) {
            return;
        }
        AttributeModifier existing = attr.getModifier(RED_SHRINK_MODIFIER_ID);
        double cur = existing != null ? existing.amount() : 0.0D;
        double desiredDelta = Math.max(MIN_SHRINK_DELTA, -0.20D * targetState.redShrinkProgress);
        double step = Math.min(Math.max(0.0D, cur - desiredDelta), currentScale - minScale);
        double next = Math.max(MIN_SHRINK_DELTA, cur - step);
        if (next < cur - 1e-6D) {
            attr.removeModifier(RED_SHRINK_MODIFIER_ID);
            attr.addTransientModifier(new AttributeModifier(
                    RED_SHRINK_MODIFIER_ID, next, AttributeModifier.Operation.ADD_VALUE));
        }
    }

    private static void removeShrinkModifier(ServerPlayer player) {
        AttributeInstance attr = player.getAttribute(Attributes.SCALE);
        if (attr != null) {
            attr.removeModifier(RED_SHRINK_MODIFIER_ID);
        }
    }

    private static void tickOrangeFlashAura(ServerPlayer eater, ActiveState state) {
        ServerLevel level = eater.serverLevel();
        if (tickCounter % 4 == 0) {
            level.sendParticles(ParticleTypes.END_ROD,
                    eater.getX(), eater.getY() + 1.1, eater.getZ(), 2, 0.45, 0.55, 0.45, 0.01);
        }
        if (tickCounter % 4 != 0) {
            return;
        }
        Vec3 eaterTarget = eater.getEyePosition().subtract(0.0, 0.25, 0.0);
        for (ServerPlayer viewer : level.players()) {
            if (viewer == eater || !GameUtils.isPlayerAliveAndSurvival(viewer)) {
                continue;
            }
            if (viewer.distanceToSqr(eater) > 18.0D * 18.0D) {
                continue;
            }
            Vec3 viewerEye = viewer.getEyePosition();
            Vec3 toEater = eaterTarget.subtract(viewerEye).normalize();
            double dot = viewer.getLookAngle().normalize().dot(toEater);
            if (dot > 0.78D && hasLineOfSight(level, viewerEye, eaterTarget, viewer)) {
                boolean fresh = !viewer.hasEffect(MobEffects.BLINDNESS);
                viewer.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 40, 0, false, false, false));
                if (fresh && tickCounter - state.lastOrangeSoundTick >= 20) {
                    state.lastOrangeSoundTick = tickCounter;
                    viewer.playNotifySound(SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 0.85F, 1.7F);
                }
            }
        }
    }

    private static void tickPoopPile(PoopPile pile) {
        ServerLevel level = pile.level;
        for (ServerPlayer target : level.players()) {
            if (!GameUtils.isPlayerAliveAndSurvival(target)) {
                continue;
            }
            if (pile.ownerImmunityTicks > 0 && target.getUUID().equals(pile.ownerId)) {
                continue;
            }
            double dx = target.getX() - pile.x;
            double dz = target.getZ() - pile.z;
            double dy = Math.abs(target.getY() - pile.y);
            if (dx * dx + dz * dz > 0.75D * 0.75D || dy > 0.85D) {
                continue;
            }
            int nextAllowed = pile.slipCooldowns.getOrDefault(target.getUUID(), 0);
            if (tickCounter < nextAllowed) {
                continue;
            }
            pile.slipCooldowns.put(target.getUUID(), tickCounter + 30);

            // 有概率滑倒并获得缓慢效果
            if (target.getRandom().nextFloat() < 0.65F) {
                Vec3 dir = new Vec3(target.getDeltaMovement().x, 0.0, target.getDeltaMovement().z);
                if (dir.lengthSqr() < 0.005D) {
                    dir = target.getLookAngle().multiply(1.0, 0.0, 1.0);
                }
                dir = dir.normalize().scale(0.85);
                target.setDeltaMovement(dir.x, 0.24, dir.z);
                target.hurtMarked = true;
                target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 100, 2, false, true, true));
                level.playSound(null, target.blockPosition(), SoundEvents.SLIME_SQUISH, SoundSource.PLAYERS, 1.1F, 0.75F);
                level.sendParticles(BROWN_DUST, pile.x, pile.y + 0.2, pile.z, 12, 0.25, 0.1, 0.25, 0.03);
                target.displayClientMessage(Component.translatable("message.starrailexpress.candy.poop_slip")
                        .withStyle(ChatFormatting.GOLD), true);
            }
        }
    }

    private static boolean hasLineOfSight(ServerLevel level, Vec3 from, Vec3 to, ServerPlayer source) {
        HitResult hit = level.clip(new ClipContext(from, to, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, source));
        return hit.getType() == HitResult.Type.MISS;
    }

    private static void clearPlayerState(ServerPlayer player, boolean clearCount) {
        UUID id = player.getUUID();
        if (ACTIVE_STATES.remove(id) != null) {
            dirtySync = true;
        }
        if (clearCount) {
            ROUND_TAKEN_COUNT.remove(id);
        }
        removeShrinkModifier(player);
    }

    private static AnniversaryCandySyncPayload buildPayload() {
        List<PlayerCandyState> players = new ArrayList<>(ACTIVE_STATES.size());
        for (Map.Entry<UUID, ActiveState> e : ACTIVE_STATES.entrySet()) {
            ActiveState s = e.getValue();
            players.add(new PlayerCandyState(
                    e.getKey(),
                    s.redFireTicks,
                    s.orangeGlowTicks,
                    s.yellowSprintTicks,
                    s.cyanRainbowTicks,
                    s.blueEspInvertTicks,
                    s.purpleHeliTicks,
                    s.whiteAscendTicks,
                    s.whiteWingsTicks,
                    s.pinkSpiralTicks,
                    s.bleedTicks,
                    s.redShrinkProgress
            ));
        }
        List<PoopPileState> poops = new ArrayList<>(POOP_PILES.size());
        for (PoopPile p : POOP_PILES) {
            poops.add(new PoopPileState(p.x, p.y, p.z, p.remainingTicks));
        }
        return new AnniversaryCandySyncPayload(players, poops);
    }

    private static void broadcastSync(MinecraftServer server) {
        AnniversaryCandySyncPayload payload = buildPayload();
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            ServerPlayNetworking.send(player, payload);
        }
    }

    private static final class ActiveState {
        int redFireTicks;
        int orangeGlowTicks;
        int yellowSprintTicks;
        int cyanRainbowTicks;
        int blueEspInvertTicks;
        int purpleHeliTicks;
        int whiteAscendTicks;
        int whiteWingsTicks;
        int bleedTicks;
        int pinkNoFallTicks;
        int pinkSpiralTicks;
        int lastOrangeSoundTick;
        int lastRedShrinkTick = -100;
        int redShrinkTicks;
        float redShrinkProgress;

        boolean isEmpty() {
            return redFireTicks <= 0
                    && orangeGlowTicks <= 0
                    && yellowSprintTicks <= 0
                    && cyanRainbowTicks <= 0
                    && blueEspInvertTicks <= 0
                    && purpleHeliTicks <= 0
                    && whiteAscendTicks <= 0
                    && whiteWingsTicks <= 0
                    && bleedTicks <= 0
                    && pinkNoFallTicks <= 0
                    && pinkSpiralTicks <= 0
                    && redShrinkTicks <= 0
                    && redShrinkProgress <= 0.0F;
        }
    }

    private static final class PoopPile {
        final ServerLevel level;
        final double x, y, z;
        final UUID ownerId;
        int ownerImmunityTicks = 30;
        int remainingTicks = 900; // 45秒
        final Map<UUID, Integer> slipCooldowns = new HashMap<>();

        PoopPile(ServerLevel level, double x, double y, double z, UUID ownerId) {
            this.level = level;
            this.x = x;
            this.y = y;
            this.z = z;
            this.ownerId = ownerId;
        }
    }
}
