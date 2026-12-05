package org.agmas.noellesroles.game.roles.vigilante.returnvigilante;

import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.api.RoleComponent;
import io.wifi.starrailexpress.api.RoleSkill;
import io.wifi.starrailexpress.cca.SREAbilityPlayerComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.game.GameUtils;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.player.Player;
import org.agmas.noellesroles.component.DeathPenaltyComponent;
import org.agmas.noellesroles.component.ModComponents;
import org.agmas.noellesroles.init.ModEffects;
import org.jetbrains.annotations.NotNull;
import org.ladysnake.cca.api.v3.component.ComponentKey;
import org.ladysnake.cca.api.v3.component.tick.ServerTickingComponent;

/**
 * 返魂义警的跨职业状态。
 *
 * <p>复生期间玩家会临时变成义警，因此次数、冷却与限时不能放进会随转职清空的 RoleData；
 * 这里参照傀儡师使用独立组件，并由开局 / 局末事件统一清理，避免跨局残留。
 */
public class ReturnVigilantePlayerComponent implements RoleComponent, ServerTickingComponent {
    /** 组件键。 */
    public static final ComponentKey<ReturnVigilantePlayerComponent> KEY = ModComponents.RETURN_VIGILANTE;

    /** 一局最多释放两次。 */
    public static final int MAX_USES = 2;
    /** 必须在开局这段时间内首次使用技能。 */
    public static final int TIME_LIMIT_SECONDS = 150;
    /** 每次释放后的冷却。 */
    public static final int COOLDOWN_SECONDS = 240;

    private final Player player;

    private int usesLeft = MAX_USES;
    private long skillReadyTick = 0L;
    private long deadlineTick = 0L;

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
        awaitingRebirth = true;
        roundInitialized = true;
        applyRestrictions(sp);
        syncSkillState(sp);
        sync();
    }

    @Override
    public void init() {
        clear();
    }

    @Override
    public void clear() {
        usesLeft = MAX_USES;
        skillReadyTick = 0L;
        deadlineTick = 0L;
        awaitingRebirth = false;
        reborn = false;
        trulyDead = false;
        rebornTransition = false;
        roundInitialized = false;
        awaitingPick = false;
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
        return awaitingRebirth && !reborn && !trulyDead && usesLeft > 0 && sp.isSpectator();
    }

    /**
     * 技能是否可用：仅等待复生的旁观者、次数未用尽且未真正死亡。
     * 开局限时只约束首次释放；之后按四分钟冷却等待第二次。
     */
    public boolean canUseSkill(ServerPlayer sp) {
        if (sp.level().isClientSide()) return false;
        if (trulyDead || !awaitingRebirth || reborn || usesLeft <= 0 || awaitingPick) return false;
        if (!sp.isSpectator()) return false;
        long now = SRE.getTicksFromGameStart();
        if (now < skillReadyTick) return false;
        return usesLeft < MAX_USES || now < deadlineTick;
    }

    /** 确认复生后才记录次数与冷却；统一技能系统同步扣减。 */
    public void consumeSkill(ServerPlayer sp) {
        usesLeft = Math.max(0, usesLeft - 1);
        skillReadyTick = SRE.getTicksFromGameStart() + COOLDOWN_SECONDS * 20L;
        awaitingPick = false;
        if (usesLeft <= 0) {
            clearRestrictions();
        }
        RoleSkill.getDefinitions(org.agmas.noellesroles.role.ModRoles.RETURN_VIGILANTE).stream()
                .filter(definition -> definition.id().equals(ReturnVigilanteRole.SKILL_ID))
                .findFirst()
                .ifPresent(definition -> SREAbilityPlayerComponent.KEY.get(sp).markSkillUsed(definition));
        syncSkillState(sp);
        sync();
    }

    /** 打开 / 关闭选择页面标记；取消页面不会消耗技能次数与冷却。 */
    public void setAwaitingPick(boolean awaiting) {
        awaitingPick = awaiting;
        sync();
    }

    public boolean isAwaitingPick() {
        return awaitingPick;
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

    /** 复生成功：清限制，改由义警身份继续游戏。 */
    public void markReborn(ServerPlayer sp) {
        reborn = true;
        awaitingRebirth = false;
        awaitingPick = false;
        clearRestrictions();
        sync();
    }

    /** 义警死亡后回到返魂义警；若次数用尽则不再恢复限制。 */
    public void onRebornDeath(ServerPlayer sp) {
        reborn = false;
        awaitingRebirth = !trulyDead;
        awaitingPick = false;
        if (!trulyDead && usesLeft > 0 && sp.isSpectator()) {
            applyRestrictions(sp);
        } else {
            clearRestrictions();
        }
        syncSkillState(sp);
        sync();
    }

    /** 真正死亡：次数清零、技能永久不可用，并禁止任何复活入口。 */
    public void trueDeath(ServerPlayer sp) {
        if (trulyDead) return;
        trulyDead = true;
        awaitingRebirth = false;
        reborn = false;
        awaitingPick = false;
        usesLeft = 0;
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

    private void applyRestrictions(ServerPlayer sp) {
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
        var state = ability.getSkillState(ReturnVigilanteRole.SKILL_ID);
        state.maxCharges = MAX_USES;
        state.charges = usesLeft;
        state.cooldown = (int) Math.max(0L, skillReadyTick - SRE.getTicksFromGameStart());
        ability.sync();
    }

    @Override
    public void serverTick() {
        if (!(player instanceof ServerPlayer sp) || sp.level().isClientSide()) return;
        SREGameWorldComponent game = SREGameWorldComponent.KEY.get(sp.level());
        if (!game.isRunning()) return;
        if (trulyDead || !awaitingRebirth || reborn) return;
        if (!game.isRole(sp, org.agmas.noellesroles.role.ModRoles.RETURN_VIGILANTE)) return;
        if (usesLeft <= 0) {
            clearRestrictions();
            return;
        }
        if (!sp.isSpectator()) return;
        // 150 秒限时只管首次释放；用过一次后只剩四分钟冷却，不再受开局限时约束。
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
        tag.putBoolean("awaitingRebirth", awaitingRebirth);
        tag.putBoolean("reborn", reborn);
        tag.putBoolean("trulyDead", trulyDead);
        tag.putBoolean("awaitingPick", awaitingPick);
    }

    @Override
    public void readFromSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider provider) {
        usesLeft = tag.getInt("usesLeft");
        skillReadyTick = tag.getLong("skillReadyTick");
        deadlineTick = tag.getLong("deadlineTick");
        awaitingRebirth = tag.getBoolean("awaitingRebirth");
        reborn = tag.getBoolean("reborn");
        trulyDead = tag.getBoolean("trulyDead");
        awaitingPick = tag.getBoolean("awaitingPick");
    }

    /** 由统一事件显式同步，避免每 tick 发包。 */
    public void sync() {
        KEY.sync(player);
    }
}
