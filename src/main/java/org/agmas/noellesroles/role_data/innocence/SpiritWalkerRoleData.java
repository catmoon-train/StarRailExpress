package org.agmas.noellesroles.role_data.innocence;

import io.wifi.starrailexpress.api.data.RoleData;
import io.wifi.starrailexpress.api.data.RoleDataContext;
import io.wifi.starrailexpress.api.impl.SimpleRoleData;
import io.wifi.starrailexpress.cca.SREAbilityPlayerComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.event.GameplayExtensionEvents;
import io.wifi.starrailexpress.event.MeetingParticipantEvent;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.game.GameUtils;
import net.exmo.sre.meeting.MeetingApi;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.content.entity.PuppeteerBodyEntity;
import org.agmas.noellesroles.game.c4.C4Detonation;
import org.agmas.noellesroles.game.roles.innocence.spirit_walker.SpiritWalkerRole;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.init.ModEntities;
import org.agmas.noellesroles.role.ModRoles;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;

/**
 * 灵界行者职业数据：灵魂离体状态与本体（玩家傀儡）锚点。
 *
 * <p>
 * 灵魂离体期间，玩家本人离开原地化作可以飞行、穿墙的灵魂，原位置留下一个
 * {@link PuppeteerBodyEntity} 玩家傀儡（与傀儡师 / 渡鸦共用同一个本体实体）；
 * 本体被摧毁时灵界行者直接死亡。灵魂态附加的药水效果、
 * 飞行与穿墙能力在回归本体时全部清理重置。
 * </p>
 *
 * <p>
 * 只同步 {@code soulOut} 给本人（客户端据此关闭实体碰撞，实现穿墙）；
 * 本体坐标、傀儡 UUID、到期时刻等只在服务端保存。
 * </p>
 */
public class SpiritWalkerRoleData extends SimpleRoleData {

    /** 灵魂态飞行速度相对正常飞行的比例（砍到 25%）。 */
    public static final float SOUL_FLIGHT_SPEED_FACTOR = 0.25F;
    /** 回到本体后开始计算的技能冷却时长（tick）。 */
    public static final int COOLDOWN_TICKS = SpiritWalkerRole.COOLDOWN_SECONDS * 20;

    /** 是否处于灵魂离体状态（同步给本人）。 */
    public boolean soulOut;

    /** 本体（玩家傀儡）所在位置与朝向。 */
    private double bodyX;
    private double bodyY;
    private double bodyZ;
    private float bodyYaw;
    private float bodyPitch;

    /** 玩家傀儡实体 UUID（服务端私有）。 */
    private UUID bodyEntityUuid;

    /** 灵魂离体结束时刻（{@link GameUtils#getTicksFromGameStart(ServerLevel)}）。 */
    private long soulEndTick;

    /** 进入灵魂态前的飞行能力，回归本体时原样还原。 */
    private boolean previousMayfly;
    private boolean previousFlying;
    /** 进入灵魂态前的飞行速度（{@code Abilities.flyingSpeed}），回归本体时原样还原。 */
    private float previousFlyingSpeed;

    /**
     * 回归本体后继续重发「恢复后的 abilities」的 tick 数。
     *
     * <p>
     * 客户端在灵魂态期间每 tick 都把 {@code mayfly} / {@code flying} 强行置 true（见
     * {@code SpiritWalkerPhysicsMixin}）。{@link #returnToBody} 已保证先同步
     * {@code soulOut=false} 再发 abilities 恢复包，这里再补一个很短的重复下发窗口，
     * 让任何包序异常、丢包或别的模组重新打开飞行的情况都能自愈。
     * </p>
     */
    private static final int POST_RETURN_RESYNC_TICKS = 5;

    /** 回归本体后剩余的重发次数（0 表示不在重发窗口内）。 */
    private int postReturnResyncTicks;
    /** 回归本体时恢复到的 abilities 快照；别的系统改动过就立刻停止重发，不抢它们的控制权。 */
    private boolean postReturnMayfly;
    private boolean postReturnFlying;
    private float postReturnFlyingSpeed;

    public SpiritWalkerRoleData(RoleDataContext context) {
        super(context);
    }

    @Override
    public boolean shouldSyncWith(ServerPlayer player) {
        return player == this.player;
    }

    /** 是否处于灵魂离体状态。 */
    public boolean isSoulOut() {
        return soulOut;
    }

    /** 灵魂离体时留在原地的玩家傀儡实体 UUID；不在灵魂离体状态时为 {@code null}。 */
    public @Nullable UUID bodyEntityUuid() {
        return bodyEntityUuid;
    }

    /** 本体所在的 x / y / z 坐标（供测试与外部查询）。 */
    public Vec3 bodyPosition() {
        return new Vec3(bodyX, bodyY, bodyZ);
    }

    /**
     * 灵魂离体：留下玩家傀儡，玩家本人获得灵魂态的全部药水效果与飞行、穿墙能力。
     *
     * @return 是否成功进入灵魂态
     */
    public boolean startSoulOut(ServerPlayer serverPlayer) {
        if (soulOut) {
            return false;
        }
        if (!GameUtils.isPlayerAliveAndSurvival(serverPlayer)) {
            return false;
        }
        ServerLevel level = serverPlayer.serverLevel();
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(level);
        if (!gameWorld.isRunning() || !gameWorld.isRole(serverPlayer, ModRoles.SPIRIT_WALKER)) {
            return false;
        }

        // 灵魂离体不允许带着骑乘关系：先下车再记录本体，否则记录到的本体坐标是「座位坐标」
        // （模块化轮椅的座位比车体低半格），留下的傀儡本体会直接卡进地面方块里；
        // 而且人还留在车上时灵魂态照样能被 WASD 带着把轮椅开走。
        if (serverPlayer.isPassenger()) {
            serverPlayer.stopRiding();
            serverPlayer.setDeltaMovement(Vec3.ZERO);
        }

        // 记录本体位置与朝向，玩家傀儡就留在原地。
        bodyX = serverPlayer.getX();
        bodyY = serverPlayer.getY();
        bodyZ = serverPlayer.getZ();
        bodyYaw = serverPlayer.getYRot();
        bodyPitch = serverPlayer.getXRot();
        createBodyEntity(serverPlayer);
        // 灵魂离体瞬间：背在身上的 C4 直接脱落，并自动依附到留在原地的玩家傀儡身上
        // （灵体状态既不能携带也不能黏附 C4；回归本体时再由 returnToBody 贴回玩家身上）。
        C4Detonation.moveCarrierChargeToPuppet(serverPlayer, bodyEntityUuid);

        soulOut = true;
        soulEndTick = GameUtils.getTicksFromGameStart(level) + SpiritWalkerRole.SOUL_DURATION_TICKS;
        // 新一次离体取消上一次回归后的重发窗口，避免重发把新灵魂态的飞行状态盖回去。
        postReturnResyncTicks = 0;

        // 灵魂态附加：隐身、无敌、里世界滤镜、里世界视野、耳聋、本能隐匿。
        applySoulEffects(serverPlayer, SpiritWalkerRole.SOUL_DURATION_TICKS);

        // 灵魂能飞（飞行速度砍到正常的 25%）、能穿墙。
        previousMayfly = serverPlayer.getAbilities().mayfly;
        previousFlying = serverPlayer.getAbilities().flying;
        previousFlyingSpeed = serverPlayer.getAbilities().getFlyingSpeed();
        serverPlayer.getAbilities().mayfly = true;
        serverPlayer.getAbilities().flying = true;
        serverPlayer.getAbilities().setFlyingSpeed(previousFlyingSpeed * SOUL_FLIGHT_SPEED_FACTOR);
        serverPlayer.onUpdateAbilities();
        serverPlayer.noPhysics = true;
        serverPlayer.fallDistance = 0.0F;
        serverPlayer.setDeltaMovement(Vec3.ZERO);

        serverPlayer.displayClientMessage(
                Component.translatable("message.noellesroles.spirit_walker.soul_out"), true);
        level.playSound(null, serverPlayer.blockPosition(), SoundEvents.AMETHYST_BLOCK_RESONATE,
                SoundSource.PLAYERS, 0.9F, 1.1F);
        level.sendParticles(net.minecraft.core.particles.ParticleTypes.SOUL,
                bodyX, bodyY + 1.0D, bodyZ, 24, 0.4D, 0.6D, 0.4D, 0.04D);

        sync();
        return true;
    }

    /**
     * 回归本体：清除灵魂态的全部附加内容（药水效果、飞行、穿墙、玩家傀儡），并传送回本体位置。
     *
     * @param natural 是否为持续时间结束自动回归
     * @return 是否确实处于灵魂态并被清理
     */
    public boolean returnToBody(ServerPlayer serverPlayer, boolean natural) {
        if (!soulOut) {
            return false;
        }
        // 回归本体：贴在玩家傀儡身上的已激活 C4 重新贴回玩家身上（倒计时与放置者原样保留）。
        // 必须在丢弃傀儡本体之前处理，否则傀儡消失时会把 C4 直接甩到地上。
        C4Detonation.movePuppetChargeToCarrier(serverPlayer, bodyEntityUuid);
        discardBodyEntity(serverPlayer);
        removeSoulEffects(serverPlayer);

        // 回到本体位置（本体被破坏 / 已死亡时不传送）。
        if (serverPlayer.isAlive() && !serverPlayer.isSpectator()) {
            serverPlayer.teleportTo(serverPlayer.serverLevel(), bodyX, bodyY, bodyZ, bodyYaw, bodyPitch);
            serverPlayer.setDeltaMovement(Vec3.ZERO);
            serverPlayer.fallDistance = 0.0F;
        }
        serverPlayer.noPhysics = false;

        soulOut = false;
        bodyEntityUuid = null;
        soulEndTick = 0L;

        // 发包顺序是关键：先把 soulOut=false 同步给客户端，让客户端 physics / 按键 mixin 立刻停止
        // 「每 tick 把 mayfly / flying 强行置 true」的强制飞行，再补发恢复后的 abilities 包。
        // 反过来（先 abilities 后同步）时，一旦两个包落在不同的客户端 tick，客户端会在收到
        // flying=false 之后仍按「还在灵魂态」把 flying 重新置 true，而此后没有任何东西会清掉它
        // ——表现就是回到本体后依然能飞（偶发）。
        sync();
        restoreAbilities(serverPlayer);

        // 技能冷却从「真正回到本体」这一刻才开始计算（手动返回与 15 秒自然回归都走这里）。
        SREAbilityPlayerComponent.KEY.get(serverPlayer).setSkillCooldown(SpiritWalkerRole.SKILL_ID, COOLDOWN_TICKS);

        serverPlayer.displayClientMessage(Component.translatable(natural
                ? "message.noellesroles.spirit_walker.soul_return_natural"
                : "message.noellesroles.spirit_walker.soul_return"), true);
        return true;
    }

    /**
     * 本体（玩家傀儡）被摧毁：灵界行者直接死亡。
     *
     * @param killer 摧毁本体的玩家，可为 {@code null}
     */
    public void onBodyDeath(@Nullable Player killer) {
        if (!(player instanceof ServerPlayer serverPlayer)) {
            return;
        }
        if (!soulOut) {
            return;
        }
        cleanup(serverPlayer, false);
        GameUtils.forceKillPlayer(serverPlayer, true, killer, GameConstants.DeathReasons.PUPPETEER_BODY_DEATH);
    }

    /** 玩家死亡 / 切换职业时的状态清理（不传送、不影响旁观者飞行能力）。 */
    public void cleanup(ServerPlayer serverPlayer) {
        cleanup(serverPlayer, true);
    }

    /** 状态清理；{@code syncNow} 为 false 时不主动同步（切换职业由组件负责丢弃旧数据）。 */
    public void cleanup(ServerPlayer serverPlayer, boolean syncNow) {
        if (!soulOut) {
            return;
        }
        discardBodyEntity(serverPlayer);
        removeSoulEffects(serverPlayer);
        serverPlayer.noPhysics = false;
        soulOut = false;
        bodyEntityUuid = null;
        soulEndTick = 0L;
        // 同 returnToBody：必须先让客户端退出灵魂态（physics / 按键 mixin 停止强制飞行），
        // 再把恢复后的 abilities 包发过去，保证 abilities 是最后落地的那一份。
        if (syncNow) {
            sync();
        }
        restoreAbilities(serverPlayer);
    }

    @Override
    public void clear() {
        if (player instanceof ServerPlayer serverPlayer) {
            cleanup(serverPlayer, false);
        }
    }

    // ------------------------------------------------------------------
    // 灵魂态免疫环境杀
    // ------------------------------------------------------------------

    /** 是否为环境（地图机关）造成的死因。 */
    private static boolean isEnvironmentalDeath(@Nullable ResourceLocation reason) {
        if (reason == null) {
            return false;
        }
        return reason.equals(GameConstants.DeathReasons.CANNOT_SWIM)
                || reason.equals(GameConstants.DeathReasons.LAVA)
                || reason.equals(GameConstants.DeathReasons.FELL_OUT_OF_TRAIN)
                || reason.equals(GameConstants.DeathReasons.DROWNED)
                || reason.equals(GameConstants.DeathReasons.FALL_DAMAGE)
                || reason.equals(GameConstants.DeathReasons.DEATH_IN_DARKNESS)
                || reason.equals(GameConstants.DeathReasons.FROZEN)
                || reason.equals(GameConstants.DeathReasons.STARVED)
                || reason.equals(GameConstants.DeathReasons.THIRST)
                || reason.equals(GameConstants.DeathReasons.TOUCH_INCORRECT)
                || reason.equals(GameConstants.DeathReasons.MANHOLE_SUFFOCATION)
                || reason.equals(GameConstants.DeathReasons.STALACTITE_IMPALE)
                || reason.equals(GameConstants.DeathReasons.CRUSH)
                || reason.equals(GameConstants.DeathReasons.INCINERATOR_PUSHED);
    }

    /**
     * 注册灵界行者的全局事件：灵魂离体期间免疫环境杀。
     *
     * <p>
     * 拦截点选在 {@code killPlayer} 的最入口（{@code ALLOW_KILL_ENTRY}，强制死亡同样受其否决），
     * 早于回放事件记录与「xxx 死了」等播报，因此灵魂泡在禁泳水域 / 岩浆里、
     * 或者在禁跃/掉出列车的地图上飘出车外时，既不会死亡也不会刷屏回放事件与播报。
     * </p>
     */
    public static void registerEvents() {
        if (eventsRegistered) {
            return;
        }
        eventsRegistered = true;
        GameplayExtensionEvents.ALLOW_KILL_ENTRY.register((victim, spawnBody, killer, deathReason, forced) -> {
            if (!(victim instanceof ServerPlayer serverVictim)) {
                return true;
            }
            // 只看「灵界行者的职业数据」，其它职业（没有这份 RoleData）一律放行，不拦截它们的回放与播报。
            SpiritWalkerRoleData data = RoleData.getNullable(SpiritWalkerRoleData.class, serverVictim);
            if (data == null || !data.isSoulOut()) {
                return true;
            }
            // 双重保险：转职切换的短暂窗口里 RoleData 可能还在，职业已经不是灵界行者时同样放行。
            SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(serverVictim.level());
            if (gameWorld == null || !gameWorld.isRole(serverVictim, ModRoles.SPIRIT_WALKER)) {
                return true;
            }
            return !isEnvironmentalDeath(deathReason);
        });
        // 开会时立即退出灵魂状态并返回本体。
        // 会议流程（MeetingManager#startMeeting）先过滤参会者、再记录每位参会者的返回坐标，
        // 因此必须在这个阶段就把灵界行者收回本体：会议结束时会把人送回本体位置，
        // 否则记录的返回坐标会是灵魂所在位置，本体被直接传送到灵魂那边。
        MeetingParticipantEvent.ALLOW_PARTICIPANT.register(player -> {
            SpiritWalkerRoleData data = RoleData.getNullable(SpiritWalkerRoleData.class, player);
            if (data != null && data.isSoulOut()) {
                data.returnToBody(player, false);
            }
            return true;
        });
    }

    /** 事件注册只做一次。 */
    private static boolean eventsRegistered;

    @Override
    public void serverTick() {
        if (!(player instanceof ServerPlayer serverPlayer)) {
            return;
        }
        if (!soulOut) {
            resyncRestoredAbilities(serverPlayer);
            return;
        }
        ServerLevel level = serverPlayer.serverLevel();
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(level);
        if (!gameWorld.isRunning() || !gameWorld.isRole(serverPlayer, ModRoles.SPIRIT_WALKER)
                || !GameUtils.isPlayerAliveAndSurvival(serverPlayer)) {
            cleanup(serverPlayer);
            return;
        }
        // 会议期间不能处于灵魂态：开会瞬间已由 ALLOW_PARTICIPANT 把灵界行者收回本体，
        // 这里兜底处理「离体与开会撞在同一 tick」的情况，避免灵魂被带进会议。
        if (MeetingApi.isMeetingActive()) {
            returnToBody(serverPlayer, false);
            return;
        }
        long now = GameUtils.getTicksFromGameStart(level);
        if (now >= soulEndTick) {
            returnToBody(serverPlayer, true);
            return;
        }
        int remaining = (int) Math.max(1L, soulEndTick - now);

        // 原版落地会解除飞行 / 重置飞行速度，这里持续维持灵魂的飞行能力与砍到 25% 的飞行速度。
        float soulFlyingSpeed = previousFlyingSpeed * SOUL_FLIGHT_SPEED_FACTOR;
        boolean flyingSpeedChanged = Math.abs(serverPlayer.getAbilities().getFlyingSpeed() - soulFlyingSpeed) > 1.0E-4F;
        if (!serverPlayer.getAbilities().flying || !serverPlayer.getAbilities().mayfly || flyingSpeedChanged) {
            serverPlayer.getAbilities().mayfly = true;
            serverPlayer.getAbilities().flying = true;
            serverPlayer.getAbilities().setFlyingSpeed(soulFlyingSpeed);
            serverPlayer.onUpdateAbilities();
        }
        // 穿墙持续生效（客户端由 SpiritWalkerClient 同步关闭碰撞）。
        if (!serverPlayer.noPhysics) {
            serverPlayer.noPhysics = true;
        }
        serverPlayer.fallDistance = 0.0F;

        // 药水效果被清除（如净雨、牛奶）时按剩余时间补回，保证灵魂态完整。
        if (!serverPlayer.hasEffect(MobEffects.INVISIBILITY) || !serverPlayer.hasEffect(ModEffects.INVINCIBLE)
                || !serverPlayer.hasEffect(ModEffects.NOSTALGIST_BACKWORLD)
                || !serverPlayer.hasEffect(ModEffects.BACKWORLD_OUTLINE)
                || !serverPlayer.hasEffect(ModEffects.DEAFNESS)
                || !serverPlayer.hasEffect(ModEffects.INSTINCT_CONCEAL)
                || !serverPlayer.hasEffect(ModEffects.USED_BANED)
                || !serverPlayer.hasEffect(ModEffects.INTERACT_BANED)
                || !serverPlayer.hasEffect(ModEffects.ATTACK_BANED)
                || !serverPlayer.hasEffect(ModEffects.CHAT_BAN)
                || !serverPlayer.hasEffect(ModEffects.VOICE_SILENCE)) {
            applySoulEffects(serverPlayer, remaining);
        }

        // 灵魂态不能乘坐在任何载具上（轮椅等）：兜底强制下车。
        // 灵魂态仍能用 WASD 驱动载具（左键/右键封印拦不到），留在车上就能把轮椅开走。
        if (serverPlayer.isPassenger()) {
            serverPlayer.stopRiding();
            serverPlayer.setDeltaMovement(Vec3.ZERO);
        }
        // 傀儡本体钉在离体位置，避免它被重力带进地面方块里卡住。
        pinBodyEntity(level);

        // 最远离开本体 30 格。
        double dx = serverPlayer.getX() - bodyX;
        double dy = serverPlayer.getY() - bodyY;
        double dz = serverPlayer.getZ() - bodyZ;
        double distSq = dx * dx + dy * dy + dz * dz;
        double max = SpiritWalkerRole.MAX_SOUL_DISTANCE;
        if (distSq > max * max) {
            double scale = max / Math.sqrt(distSq);
            serverPlayer.teleportTo(level, bodyX + dx * scale, bodyY + dy * scale, bodyZ + dz * scale,
                    serverPlayer.getYRot(), serverPlayer.getXRot());
            serverPlayer.setDeltaMovement(Vec3.ZERO);
            serverPlayer.displayClientMessage(
                    Component.translatable("message.noellesroles.spirit_walker.too_far"), true);
        }
    }

    // ------------------------------------------------------------------
    // 灵魂态附加内容
    // ------------------------------------------------------------------

    private void createBodyEntity(ServerPlayer serverPlayer) {
        ServerLevel level = serverPlayer.serverLevel();
        PuppeteerBodyEntity body = new PuppeteerBodyEntity(ModEntities.PUPPETEER_BODY, level);
        // 本体落点校正：贴地 / 刚从载具下来时记录的坐标可能正好落在方块碰撞箱里，
        // 那样傀儡本体一生成就被方块埋住（半截入土）。这里向上找第一个不与方块相交的站位。
        bodyY = safeBodyY(level, bodyX, bodyY, bodyZ);
        body.setPos(bodyX, bodyY, bodyZ);
        body.setYRot(bodyYaw);
        body.setXRot(bodyPitch);
        body.setOwner(serverPlayer);
        level.addFreshEntity(body);
        bodyEntityUuid = body.getUUID();
    }

    /** 本体（玩家傀儡）的最大抬升校正格数。 */
    private static final int MAX_BODY_LIFT = 3;

    /**
     * 计算傀儡本体的合法站立足点：从记录坐标开始向上找第一个不与方块碰撞的 Y。
     *
     * <p>
     * 只向上校正、不向下沉，保证本体不会生成在地面方块内部；全都撞方块时（极端挤压场景）
     * 退回到记录坐标，由后面的每 tick 定位兜底。
     * </p>
     */
    private static double safeBodyY(ServerLevel level, double x, double y, double z) {
        for (int i = 0; i <= MAX_BODY_LIFT; i++) {
            double candidate = y + i;
            // 0.6 x 1.8 —— 与 PuppeteerBodyEntity 的碰撞箱尺寸一致。
            AABB box = new AABB(x - 0.3D, candidate, z - 0.3D, x + 0.3D, candidate + 1.8D, z + 0.3D);
            if (level.noCollision(null, box)) {
                return candidate;
            }
        }
        return y;
    }

    /**
     * 把傀儡本体钉在离体位置。
     *
     * <p>
     * 本体是有重力的 {@code LivingEntity}，离体坐标一旦有一丝偏差（座位坐标、贴边站姿等）
     * 它就会被重力带进地面方块里卡住；灵魂态期间每 tick 把它的位置与速度拉回记录坐标，
     * 就能保证它稳定站在玩家离体的位置。
     * </p>
     */
    private void pinBodyEntity(ServerLevel level) {
        if (bodyEntityUuid == null) {
            return;
        }
        var entity = level.getEntity(bodyEntityUuid);
        if (entity == null) {
            return;
        }
        entity.setDeltaMovement(Vec3.ZERO);
        entity.fallDistance = 0.0F;
        if (entity.position().distanceToSqr(bodyX, bodyY, bodyZ) > 1.0E-6D) {
            entity.setPos(bodyX, bodyY, bodyZ);
        }
    }

    private void discardBodyEntity(ServerPlayer serverPlayer) {
        if (bodyEntityUuid == null) {
            return;
        }
        ServerLevel level = serverPlayer.serverLevel();
        var entity = level.getEntity(bodyEntityUuid);
        if (entity != null) {
            entity.discard();
        }
        bodyEntityUuid = null;
    }

    /**
     * 施加灵魂态药水效果：隐身、无敌、里世界滤镜、里世界视野、耳聋、本能隐匿、按键/交互/左键封印。
     * 全部以隐藏图标 / 不显示粒子的方式施加。
     */
    private static void applySoulEffects(ServerPlayer serverPlayer, int duration) {
        serverPlayer.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, duration, 0, true, false, false));
        serverPlayer.addEffect(new MobEffectInstance(ModEffects.INVINCIBLE, duration, 0, true, false, false));
        serverPlayer.addEffect(new MobEffectInstance(ModEffects.NOSTALGIST_BACKWORLD, duration, 0, true, false, false));
        serverPlayer.addEffect(new MobEffectInstance(ModEffects.BACKWORLD_OUTLINE, duration, 0, true, false, false));
        serverPlayer.addEffect(new MobEffectInstance(ModEffects.DEAFNESS, duration, 0, true, false, false));
        serverPlayer.addEffect(new MobEffectInstance(ModEffects.INSTINCT_CONCEAL, duration, 0, true, false, false));
        // 禁止使用物品 / 禁止指针指向方块时的右键交互（外层还有交互封印兜底封掉整个交互键）
        serverPlayer.addEffect(new MobEffectInstance(ModEffects.USED_BANED, duration, 0, true, false, false));
        // 交互封印：整体禁用交互键（右键使用 / 方块交互）
        serverPlayer.addEffect(new MobEffectInstance(ModEffects.INTERACT_BANED, duration, 0, true, false, false));
        // 左键封印：整体禁用攻击键（左键）
        serverPlayer.addEffect(new MobEffectInstance(ModEffects.ATTACK_BANED, duration, 0, true, false, false));
        // 禁止聊天
        serverPlayer.addEffect(new MobEffectInstance(ModEffects.CHAT_BAN, duration, 0, true, false, false));
        // 禁言（语音静默）
        serverPlayer.addEffect(new MobEffectInstance(ModEffects.VOICE_SILENCE, duration, 0, true, false, false));
    }

    private static void removeSoulEffects(ServerPlayer serverPlayer) {
        serverPlayer.removeEffect(MobEffects.INVISIBILITY);
        serverPlayer.removeEffect(ModEffects.INVINCIBLE);
        serverPlayer.removeEffect(ModEffects.NOSTALGIST_BACKWORLD);
        serverPlayer.removeEffect(ModEffects.BACKWORLD_OUTLINE);
        serverPlayer.removeEffect(ModEffects.DEAFNESS);
        serverPlayer.removeEffect(ModEffects.INSTINCT_CONCEAL);
        serverPlayer.removeEffect(ModEffects.USED_BANED);
        serverPlayer.removeEffect(ModEffects.INTERACT_BANED);
        serverPlayer.removeEffect(ModEffects.ATTACK_BANED);
        serverPlayer.removeEffect(ModEffects.CHAT_BAN);
        serverPlayer.removeEffect(ModEffects.VOICE_SILENCE);
    }

    /** 还原进入灵魂态之前的飞行能力与飞行速度；旁观 / 创造由游戏模式接管，不能覆盖。 */
    private void restoreAbilities(ServerPlayer serverPlayer) {
        if (serverPlayer.isSpectator() || serverPlayer.isCreative()) {
            // 旁观 / 创造由游戏模式接管这些字段，不记录快照也不重发
            postReturnResyncTicks = 0;
            serverPlayer.onUpdateAbilities();
            return;
        }
        serverPlayer.getAbilities().mayfly = previousMayfly;
        serverPlayer.getAbilities().flying = previousFlying;
        if (previousFlyingSpeed > 0.0F) {
            serverPlayer.getAbilities().setFlyingSpeed(previousFlyingSpeed);
        }
        serverPlayer.onUpdateAbilities();
        // 记下恢复后的值，接下来若干 tick 再重发几次（见 POST_RETURN_RESYNC_TICKS 的说明）。
        postReturnMayfly = serverPlayer.getAbilities().mayfly;
        postReturnFlying = serverPlayer.getAbilities().flying;
        postReturnFlyingSpeed = serverPlayer.getAbilities().getFlyingSpeed();
        postReturnResyncTicks = POST_RETURN_RESYNC_TICKS;
    }

    /**
     * 回归本体后的短窗口内重发「恢复后的 abilities」，自愈客户端残留的强制飞行。
     *
     * <p>
     * 若这段时间内有别的系统动过飞行能力（其它职业飞行技能 / 指令 / 旁观切换），
     * 立刻停止重发，不抢它们的控制权。
     * </p>
     *
     * @see #POST_RETURN_RESYNC_TICKS
     */
    private void resyncRestoredAbilities(ServerPlayer serverPlayer) {
        if (postReturnResyncTicks <= 0) {
            return;
        }
        if (serverPlayer.isSpectator() || serverPlayer.isCreative()) {
            postReturnResyncTicks = 0;
            return;
        }
        boolean unchanged = serverPlayer.getAbilities().mayfly == postReturnMayfly
                && serverPlayer.getAbilities().flying == postReturnFlying
                && Math.abs(serverPlayer.getAbilities().getFlyingSpeed() - postReturnFlyingSpeed) <= 1.0E-4F;
        if (!unchanged) {
            postReturnResyncTicks = 0;
            return;
        }
        serverPlayer.onUpdateAbilities();
        postReturnResyncTicks--;
    }

    // ------------------------------------------------------------------
    // 同步
    // ------------------------------------------------------------------

    @Override
    public void writeToSyncNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
        tag.putBoolean("soulOut", soulOut);
    }

    @Override
    public void readFromSyncNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
        soulOut = tag.getBoolean("soulOut");
    }

    /** 供外部（如本体实体派发）查询的 RoleData 读取入口。 */
    public static @Nullable SpiritWalkerRoleData of(Player player) {
        return RoleData.getNullable(SpiritWalkerRoleData.class, player);
    }
}
