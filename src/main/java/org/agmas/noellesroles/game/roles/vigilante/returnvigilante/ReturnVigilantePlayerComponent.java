package org.agmas.noellesroles.game.roles.vigilante.returnvigilante;

import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.api.RoleComponent;
import io.wifi.starrailexpress.api.RoleSkill;
import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.cca.SREAbilityPlayerComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.game.GameUtils;
import net.exmo.sre.meeting.MeetingApi;
import net.minecraft.ChatFormatting;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import org.agmas.noellesroles.component.DeathPenaltyComponent;
import org.agmas.noellesroles.component.DefibrillatorComponent;
import org.agmas.noellesroles.component.ModComponents;
import org.agmas.noellesroles.game.moment.MomentManager;
import org.agmas.noellesroles.game.roles.innocence.decree.Decree;
import org.agmas.noellesroles.game.roles.innocence.decree.DecreeService;
import org.agmas.noellesroles.game.roles.neutral.pelican.PelicanManager;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.role.ModRoles;
import org.jetbrains.annotations.NotNull;
import org.ladysnake.cca.api.v3.component.ComponentKey;
import org.ladysnake.cca.api.v3.component.tick.ServerTickingComponent;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * 返魂义警的跨职业状态。
 *
 * <p>复生期间玩家会临时变成义警，因此次数、冷却与限时不能放进会随转职清空的 RoleData；
 * 这里参照傀儡师使用独立组件，并由开局 / 局末事件统一清理，避免跨局残留。
 * 两种技能各自独立计算次数与冷却，附身视角也在这里统一维护与解除。
 */
public class ReturnVigilantePlayerComponent implements RoleComponent, ServerTickingComponent {
    /** 组件键。 */
    public static final ComponentKey<ReturnVigilantePlayerComponent> KEY = ModComponents.RETURN_VIGILANTE;

    /** 反生一局最多释放两次。 */
    public static final int MAX_USES = 2;
    /** 必须在开局这段时间内首次释放反生。 */
    public static final int TIME_LIMIT_SECONDS = 150;
    /** 反生每次释放后的冷却。 */
    public static final int COOLDOWN_SECONDS = 240;
    /** 附魂一局最多释放三次。 */
    public static final int MAX_POSSESS_USES = 3;
    /** 附魂每次释放后的冷却。 */
    public static final int POSSESS_COOLDOWN_SECONDS = 60;

    private final Player player;

    private int usesLeft = MAX_USES;
    private long skillReadyTick = 0L;
    private long deadlineTick = 0L;
    private int possessUsesLeft = MAX_POSSESS_USES;
    private long possessReadyTick = 0L;

    /** 等待复生（尚未变成义警）。 */
    private boolean awaitingRebirth = false;
    /** 已复生为义警。 */
    private boolean reborn = false;
    /** 因超时或退出重进而真正死亡。 */
    private boolean trulyDead = false;
    /** 正在转职，不能被角色分配逻辑当成新一局重置。 */
    private boolean rebornTransition = false;
    /** 本局是否已经完成旁观初始化，避免开局事件与真正开局事件重复初始化。 */
    private boolean roundInitialized = false;

    private boolean awaitingPick = false;
    private boolean awaitingPossessPick = false;
    /** 当前围观的玩家；为空表示看自己的视角。 */
    private UUID possessionTargetUuid = null;

    public ReturnVigilantePlayerComponent(Player player) {
        this.player = player;
    }

    @Override
    public Player getPlayer() {
        return player;
    }

    /** 开始新一局：重置全部状态并施加旁观限制。 */
    public void startRound(ServerPlayer sp) {
        clear();
        usesLeft = MAX_USES;
        skillReadyTick = 0L;
        deadlineTick = SRE.getTicksFromGameStart() + TIME_LIMIT_SECONDS * 20L;
        possessUsesLeft = MAX_POSSESS_USES;
        possessReadyTick = 0L;
        awaitingRebirth = true;
        roundInitialized = true;
        applyRestrictions(sp);
        syncSkillState(sp);
        sync();
        possessRandom(sp);
    }

    @Override
    public void init() {
        clear();
    }

    @Override
    public void clear() {
        if (player instanceof ServerPlayer sp && !sp.level().isClientSide()) {
            releasePossession(sp);
        }
        usesLeft = MAX_USES;
        skillReadyTick = 0L;
        deadlineTick = 0L;
        possessUsesLeft = MAX_POSSESS_USES;
        possessReadyTick = 0L;
        awaitingRebirth = false;
        reborn = false;
        trulyDead = false;
        rebornTransition = false;
        roundInitialized = false;
        awaitingPick = false;
        awaitingPossessPick = false;
        clearRestrictions();
    }

    /** 本局的旁观初始化是否已经执行过。 */
    public boolean isRoundInitialized() {
        return roundInitialized;
    }

    /** 局末或换人时清除药水与死亡惩罚，避免跨局残留。 */
    public void clearRestrictions() {
        player.removeEffect(ModEffects.PLAYER_VOICE_ISOLATION);
        player.removeEffect(ModEffects.CHAT_BAN);
        player.removeEffect(ModEffects.VOICE_SILENCE);
        DeathPenaltyComponent penalty = DeathPenaltyComponent.KEY.get(player);
        penalty.setChatHidden(false);
        penalty.setStickyPenalty(false);
    }

    /** 旁观等待复生期间，整局死亡惩罚只由本职业持有且不得被其它逻辑解除。 */
    public boolean shouldHoldStickyPenalty() {
        if (!(player instanceof ServerPlayer sp) || sp.level().isClientSide()) return false;
        // 等待普通复活（心脏起搏器 / 除颤器倒计时等）期间不受旁观限制，因此也不持有整局惩罚。
        return awaitingRebirth && !reborn && !trulyDead && usesLeft > 0 && sp.isSpectator()
                && !isPendingNormalRevive(sp);
    }

    /**
     * 反生技能是否可用：仅等待复生的旁观者、次数未用尽且未真正死亡。
     * 开局限时只约束首次释放；之后按四分钟冷却等待第二次。
     */
    public boolean canUseSkill(ServerPlayer sp) {
        if (sp.level().isClientSide()) return false;
        // 会议期间禁止复活：此时复活者不在参会名单里，会议结束后不会被送回原位，等于躲过会议。
        if (MeetingApi.isMeetingActive()) return false;
        // 等待普通复活（心脏起搏器 / 除颤器倒计时等）期间禁止使用技能。
        if (isPendingNormalRevive(sp)) return false;
        if (trulyDead || !awaitingRebirth || reborn || usesLeft <= 0 || awaitingPick) return false;
        if (!sp.isSpectator()) return false;
        long now = SRE.getTicksFromGameStart();
        if (now < skillReadyTick) return false;
        return usesLeft < MAX_USES || now < deadlineTick;
    }

    /** 附魂同样只能在等待复生的旁观状态下使用。 */
    public boolean canUsePossessSkill(ServerPlayer sp) {
        if (sp.level().isClientSide()) return false;
        // 等待普通复活期间与反生一样禁止使用附魂。
        if (isPendingNormalRevive(sp)) return false;
        if (trulyDead || !awaitingRebirth || reborn || usesLeft <= 0) return false;
        if (possessUsesLeft <= 0 || awaitingPossessPick || awaitingPick) return false;
        if (!sp.isSpectator()) return false;
        return SRE.getTicksFromGameStart() >= possessReadyTick;
    }

    /** 确认复生 / 确认附魂后才记录次数与冷却；统一技能系统同步扣减。 */
    public void consumeSkill(ServerPlayer sp, ResourceLocation skillId) {
        long now = SRE.getTicksFromGameStart();
        if (ReturnVigilanteRole.POSSESS_SKILL_ID.equals(skillId)) {
            possessUsesLeft = Math.max(0, possessUsesLeft - 1);
            possessReadyTick = now + POSSESS_COOLDOWN_SECONDS * 20L;
            awaitingPossessPick = false;
        } else {
            usesLeft = Math.max(0, usesLeft - 1);
            skillReadyTick = now + COOLDOWN_SECONDS * 20L;
            awaitingPick = false;
            if (usesLeft <= 0) {
                releasePossession(sp);
                clearRestrictions();
            }
        }
        RoleSkill.getDefinitions(ModRoles.RETURN_VIGILANTE).stream()
                .filter(definition -> definition.id().equals(skillId))
                .findFirst()
                .ifPresent(definition -> SREAbilityPlayerComponent.KEY.get(sp).markSkillUsed(definition));
        syncSkillState(sp);
        sync();
    }

    /** 打开 / 关闭反生选择页面标记；取消页面不会消耗技能次数与冷却。 */
    public void setAwaitingPick(boolean awaiting) {
        awaitingPick = awaiting;
        sync();
    }

    /** 打开 / 关闭附魂选择页面标记；取消页面不会消耗技能次数与冷却。 */
    public void setAwaitingPossessPick(boolean awaiting) {
        awaitingPossessPick = awaiting;
        sync();
    }

    public boolean isAwaitingPick() {
        return awaitingPick;
    }

    public boolean isAwaitingPossessPick() {
        return awaitingPossessPick;
    }

    public boolean isWaitingRebirth() {
        return awaitingRebirth && !reborn && !trulyDead;
    }

    public boolean isReborn() {
        return reborn;
    }

    public boolean isRebornTransition() {
        return rebornTransition;
    }

    public void setRebornTransition(boolean value) {
        rebornTransition = value;
    }

    public boolean isTrulyDead() {
        return trulyDead;
    }

    /** 复生成功：立刻离开观察者视角，清限制，改由义警身份继续游戏。 */
    public void markReborn(ServerPlayer sp) {
        releasePossession(sp);
        reborn = true;
        awaitingRebirth = false;
        awaitingPick = false;
        awaitingPossessPick = false;
        clearRestrictions();
        sync();
    }

    /** 义警死亡后回到返魂义警；若次数用尽则不再恢复限制，否则随机跟随一名玩家。 */
    public void onRebornDeath(ServerPlayer sp) {
        reborn = false;
        awaitingRebirth = !trulyDead;
        awaitingPick = false;
        awaitingPossessPick = false;
        // 正在等待普通复活（心脏起搏器 / 除颤器倒计时、蕾米莉亚血仆等）时，不施加旁观限制、不随机附魂，
        // 让玩家以普通待复活身份等倒计时结束；复活完成后由 serverTick 统一还原成义警。
        boolean pendingRevive = isPendingNormalRevive(sp);
        if (!trulyDead && usesLeft > 0 && sp.isSpectator() && !pendingRevive) {
            applyRestrictions(sp);
            syncSkillState(sp);
            sync();
            possessRandom(sp);
        } else {
            releasePossession(sp);
            clearRestrictions();
            syncSkillState(sp);
            sync();
        }
    }

    /** 真正死亡：次数清零、技能永久不可用，并禁止任何复活入口。 */
    public void trueDeath(ServerPlayer sp) {
        if (trulyDead) return;
        releasePossession(sp);
        trulyDead = true;
        awaitingRebirth = false;
        reborn = false;
        awaitingPick = false;
        awaitingPossessPick = false;
        usesLeft = 0;
        possessUsesLeft = 0;
        clearRestrictions();
        SREAbilityPlayerComponent.KEY.get(sp).setExited(true);
        syncSkillState(sp);
        sync();
    }

    /** 是否因超时 / 退出重进被判真正死亡。 */
    public static boolean isTrulyDead(Player player) {
        if (player == null || player.level().isClientSide()) return false;
        return KEY.maybeGet(player).map(c -> c.trulyDead).orElse(false);
    }

    /** 当前是否正附魂在其它玩家身上（以附身旁观视角跟随目标）。 */
    public boolean isPossessing() {
        return possessionTargetUuid != null;
    }

    /** 该玩家当前是否正附魂在其它玩家身上；非返魂义警或客户端侧返回 false。 */
    public static boolean isPossessing(Player player) {
        if (player == null || player.level().isClientSide()) return false;
        return KEY.maybeGet(player).map(ReturnVigilantePlayerComponent::isPossessing).orElse(false);
    }

    /**
     * 是否正在等待「普通复活」救回：心脏起搏器 / 除颤器的待复活倒计时、蕾米莉亚血仆等
     * 走 {@link DefibrillatorComponent} 的复活入口。
     *
     * <p>律令「禁止复活」生效期间 {@link DefibrillatorComponent} 不会结算复活，
     * 此时不算待复活，避免玩家卡在「既不能复活、又不受旁观限制」的状态。</p>
     */
    public static boolean isPendingNormalRevive(Player player) {
        if (player == null || player.level().isClientSide()) return false;
        DefibrillatorComponent defibrillator = DefibrillatorComponent.KEY.get(player);
        return defibrillator.isDead && defibrillator.isReviving()
                && !DecreeService.isRestricted(player, Decree.REVIVAL);
    }

    /** 开局或义警死亡后，随机以旁观视角跟随一名仍在场上的玩家。 */
    public boolean possessRandom(ServerPlayer sp) {
        if (sp.level().isClientSide() || !sp.isSpectator()) return false;
        if (trulyDead || reborn || !awaitingRebirth || usesLeft <= 0) return false;
        List<ServerPlayer> candidates = new ArrayList<>();
        for (ServerPlayer candidate : sp.serverLevel().players()) {
            if (candidate.getUUID().equals(sp.getUUID())) continue;
            if (GameUtils.isPlayerAliveAndSurvival(candidate)) {
                candidates.add(candidate);
            }
        }
        if (candidates.isEmpty()) return false;
        ServerPlayer target = candidates.get(sp.serverLevel().getRandom().nextInt(candidates.size()));
        return possess(sp, target.getUUID());
    }

    /** 将旁观视角切换到指定玩家。 */
    public boolean possess(ServerPlayer sp, UUID targetUuid) {
        if (sp.level().isClientSide() || targetUuid == null || targetUuid.equals(sp.getUUID())) return false;
        Entity target = sp.serverLevel().getPlayerByUUID(targetUuid);
        if (!(target instanceof ServerPlayer targetPlayer)
                || !GameUtils.isPlayerAliveAndSurvival(targetPlayer)) return false;
        possessionTargetUuid = targetUuid;
        sp.setCamera(targetPlayer);
        sp.displayClientMessage(Component.translatable(
                        "message.noellesroles.return_vigilante.possessed", targetPlayer.getDisplayName())
                .withStyle(ChatFormatting.LIGHT_PURPLE), false);
        sync();
        return true;
    }

    /** 立刻回到自己的视角；所有中断条件都走这里，避免附魂状态跨局残留。 */
    public void releasePossession(ServerPlayer sp) {
        if (possessionTargetUuid == null) return;
        possessionTargetUuid = null;
        if (sp.getCamera() != sp) {
            sp.setCamera(sp);
        }
        sync();
    }

    private void applyRestrictions(ServerPlayer sp) {
        // 等待普通复活期间不施加旁观限制（并清掉已经施加的），与 serverTick 的处理保持一致。
        if (isPendingNormalRevive(sp)) {
            clearRestrictions();
            return;
        }
        if (!sp.hasEffect(ModEffects.PLAYER_VOICE_ISOLATION)) {
            sp.addEffect(new MobEffectInstance(ModEffects.PLAYER_VOICE_ISOLATION, -1, 0, false, false, true));
        }
        // 聊天栏禁用：发出的聊天消息不可见。
        if (!sp.hasEffect(ModEffects.CHAT_BAN)) {
            sp.addEffect(new MobEffectInstance(ModEffects.CHAT_BAN, -1, 0, false, false, true));
        }
        // 禁言：语音也发不出去。
        if (!sp.hasEffect(ModEffects.VOICE_SILENCE)) {
            sp.addEffect(new MobEffectInstance(ModEffects.VOICE_SILENCE, -1, 0, false, false, true));
        }
        // sticky 惩罚不会被医生/阴谋家/复活/计时等常规条件解除，也不会再刷“视野恢复”提示。
        DeathPenaltyComponent penalty = DeathPenaltyComponent.KEY.get(sp);
        penalty.setStickyPenalty(true);
        // 复用现有聊天 HUD 规则隐藏聊天栏文字，不改镜头/位置限制。
        penalty.setChatHidden(true);
    }

    /** 统一技能系统的次数 / 冷却显示与本组件保持一致。 */
    public void syncSkillState(ServerPlayer sp) {
        SREAbilityPlayerComponent ability = SREAbilityPlayerComponent.KEY.get(sp);
        long now = SRE.getTicksFromGameStart();

        var rebirth = ability.getSkillState(ReturnVigilanteRole.SKILL_ID);
        rebirth.maxCharges = MAX_USES;
        rebirth.charges = usesLeft;
        rebirth.cooldown = (int) Math.max(0L, skillReadyTick - now);

        var possess = ability.getSkillState(ReturnVigilanteRole.POSSESS_SKILL_ID);
        possess.maxCharges = MAX_POSSESS_USES;
        possess.charges = possessUsesLeft;
        possess.cooldown = (int) Math.max(0L, possessReadyTick - now);

        ability.sync();
    }

    @Override
    public void serverTick() {
        if (!(player instanceof ServerPlayer sp) || sp.level().isClientSide()) return;
        SREGameWorldComponent game = SREGameWorldComponent.KEY.get(sp.level());
        if (!game.isRunning()) {
            releasePossession(sp);
            return;
        }
        // ⓪ 被其它效果改写了职业（例如蕾米莉亚把返魂义警变成血仆）：本职业数据不再适用，
        //    直接清空，避免残留旁观限制 / 标记继续影响玩家在新职业下的正常复活与游戏。
        if ((awaitingRebirth || reborn) && !game.isRole(sp, ModRoles.RETURN_VIGILANTE)
                && !game.isRole(sp, TMMRoles.VIGILANTE)) {
            clear();
            sync();
            return;
        }
        // ① 待复生期间被任何「普通复活」入口救回（心脏起搏器 / 除颤器倒计时、蕾米莉亚血仆等）：
        //    只要已经不再是旁观者，就按正常复活处理，把身份还原成义警，反生次数与冷却原样保留。
        if (!trulyDead && awaitingRebirth && !reborn && !sp.isSpectator() && sp.isAlive()) {
            ReturnVigilanteRole.completeNormalRevive(sp);
            return;
        }
        // ② 正在等待普通复活（除颤器倒计时等）期间：不施加旁观限制、不随机附魂，
        //    也不让开局限时把他判成真正死亡，安静等倒计时结束即可（技能在此期间同样禁用）。
        if (!trulyDead && awaitingRebirth && sp.isSpectator() && isPendingNormalRevive(sp)) {
            releasePossession(sp);
            clearRestrictions();
            return;
        }
        // 兜底：只要不再处于旁观者模式，就立刻结束附魂，避免复活后镜头仍粘在别人身上。
        if (possessionTargetUuid != null && !sp.isSpectator()) {
            releasePossession(sp);
            return;
        }
        if (possessionTargetUuid != null) {
            if (trulyDead || reborn || !awaitingRebirth || usesLeft <= 0) {
                releasePossession(sp);
                return;
            }
            Entity target = sp.serverLevel().getPlayerByUUID(possessionTargetUuid);
            if (!(target instanceof ServerPlayer targetPlayer)
                    || !GameUtils.isPlayerAliveAndSurvival(targetPlayer)) {
                // 附身对象死亡或失效：立刻随机跟随下一名仍在场上的玩家；没有可用目标时才回到自己视角。
                if (!possessRandom(sp)) {
                    releasePossession(sp);
                }
                return;
            }
            if (sp.getCamera() != targetPlayer) {
                sp.setCamera(targetPlayer);
            }
        }
        // 亡命徒时刻期间被击杀的义警不会立刻转职（回溯负责把义警身份还回来）。
        // 若时刻已结束、回溯也已收尾而玩家仍在旁观，说明回溯没能把他救回来：
        // 这里补做正常的死亡转职，避免永久卡在「活着却无法再复生的返魂义警」。
        // 被鹈鹕吞入肚内期间只是被强制切成旁观、并未死亡，同样跳过，保持义警身份与肚内状态。
        if (reborn && !trulyDead && sp.isSpectator()
                && !MomentManager.isDesperadoActive(sp.serverLevel())
                && !PelicanManager.isStashed(sp)
                && game.isRole(sp, TMMRoles.VIGILANTE)) {
            ReturnVigilanteRole.completeSuspendedDeath(sp);
            return;
        }
        if (trulyDead || !awaitingRebirth || reborn) return;
        if (!game.isRole(sp, ModRoles.RETURN_VIGILANTE)) return;
        if (usesLeft <= 0) {
            clearRestrictions();
            return;
        }
        if (!sp.isSpectator()) return;
        // 150 秒限时只管首次反生；用过一次后只剩四分钟冷却，不再受开局限时约束。
        if (usesLeft == MAX_USES && SRE.getTicksFromGameStart() >= deadlineTick) {
            trueDeath(sp);
            GameUtils.forceKillPlayer(sp, false, null, GameConstants.DeathReasons.FELL_OUT_OF_TRAIN);
            return;
        }
        if (SRE.getTicksFromGameStart() % 20L == 0L) {
            applyRestrictions(sp);
        }
    }

    @Override
    public void writeToSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider provider) {
        tag.putInt("usesLeft", usesLeft);
        tag.putLong("skillReadyTick", skillReadyTick);
        tag.putLong("deadlineTick", deadlineTick);
        tag.putInt("possessUsesLeft", possessUsesLeft);
        tag.putLong("possessReadyTick", possessReadyTick);
        tag.putBoolean("awaitingRebirth", awaitingRebirth);
        tag.putBoolean("reborn", reborn);
        tag.putBoolean("trulyDead", trulyDead);
        tag.putBoolean("awaitingPick", awaitingPick);
        tag.putBoolean("awaitingPossessPick", awaitingPossessPick);
        tag.putString("possessionTarget", possessionTargetUuid == null ? "" : possessionTargetUuid.toString());
    }

    @Override
    public void readFromSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider provider) {
        usesLeft = tag.getInt("usesLeft");
        skillReadyTick = tag.getLong("skillReadyTick");
        deadlineTick = tag.getLong("deadlineTick");
        possessUsesLeft = tag.getInt("possessUsesLeft");
        possessReadyTick = tag.getLong("possessReadyTick");
        awaitingRebirth = tag.getBoolean("awaitingRebirth");
        reborn = tag.getBoolean("reborn");
        trulyDead = tag.getBoolean("trulyDead");
        awaitingPick = tag.getBoolean("awaitingPick");
        awaitingPossessPick = tag.getBoolean("awaitingPossessPick");
        String target = tag.getString("possessionTarget");
        try {
            possessionTargetUuid = target.isEmpty() ? null : UUID.fromString(target);
        } catch (IllegalArgumentException ignored) {
            possessionTargetUuid = null;
        }
    }

    /** 由统一事件显式同步，避免每 tick 发包。 */
    public void sync() {
        KEY.sync(player);
    }
}
