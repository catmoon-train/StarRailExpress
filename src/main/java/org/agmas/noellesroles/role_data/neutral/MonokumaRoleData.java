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

import io.wifi.starrailexpress.api.data.RoleDataContext;
import io.wifi.starrailexpress.api.impl.SimpleRoleData;
import io.wifi.starrailexpress.cca.SREArmorPlayerComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerPsychoComponent;
import io.wifi.starrailexpress.cca.SREPlayerShopComponent;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.index.TMMItems;
import net.minecraft.ChatFormatting;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.agmas.noellesroles.game.roles.neutral.monokuma.YinYangSwordItem;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.game.roles.neutral.panda.PandaClientHandle;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.init.ModItems;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.utils.RoleUtils;

public class MonokumaRoleData extends SimpleRoleData {

    // ==================== 常量 ====================

    /** 狂暴前奏持续时间 35秒 = 1200 tick */
    public static final int FRENZY_DURATION = 35 * 20;

    /** 光环范围（格） */
    public static final double AURA_RANGE = 6.0;

    /** 光环金币：每5秒8金币 → 每100 tick */
    public static final int AURA_COIN_INTERVAL = 5 * 20;
    public static final int AURA_COIN_AMOUNT = 8;

    /** 吃竹子技能：持续时间 5 秒 = 100 tick */
    public static final int EAT_BAMBOO_DURATION = 5 * 20;

    /** 吃竹子技能：冷却 60 秒 */
    public static final int EAT_BAMBOO_COOLDOWN_SECONDS = 60;

    /** 吃竹子时体型扩大 100%（1.0 → 2.0） */
    public static final AttributeModifier EAT_BAMBOO_SCALE = new AttributeModifier(
            Noellesroles.id("monokuma_eat_bamboo_scale"), 1.0D, AttributeModifier.Operation.ADD_VALUE);

    /** 小黑白熊（被击杀转化来的）体型缩小 60%（1.0 → 0.4） */
    public static final AttributeModifier SMALL_BEAR_SCALE = new AttributeModifier(
            Noellesroles.id("monokuma_small_bear_scale"), -0.6D, AttributeModifier.Operation.ADD_VALUE);

    /** 吃竹子时给周围存活玩家缓慢的范围（格），与黑白熊光环一致 */
    public static final double EAT_BAMBOO_SLOW_RANGE = 6.0;


    /**
     * 试炼（狂暴前奏阶段）期间被黑白杀死的玩家及其死亡位置。
     * 仅在服务端记录，不会同步给客户端；黑白完成试炼变身时据此复活并转化这些玩家。
     */
    public final List<FrenzyVictim> frenzyVictims = new ArrayList<>();

    /**
     * 试炼期间被杀的玩家留档：uuid 用于定位在线玩家，pos 用于复活落点。
     */
    public record FrenzyVictim(UUID uuid, Vec3 pos) {}

    /**
     * 「试炼受害者登记窗口」是否开启（仅服务端，不参与同步）。
     *
     * <p>完成试炼变身（phase 变为 3）的那一击之后，同一次 AOE 里排在后面的目标还会陆续被击杀，
     * 而那时 phase 已经是 3。这个开关让这些受害者也能继续登记，等下一 tick 统一复活转化。
     */
    private boolean frenzyConversionPending = false;
    /** 仅服务端：杀人计数 */
    public int kill_count = 0;
    // ==================== 状态 ====================

    /**
     * 当前阶段
     * 2 = 狂暴前奏
     * 3 = 黑白熊
     */
    public int phase = 1;

    /** 狂暴前奏剩余时间（tick） */
    public int frenzyTimer = 0;

    /** 光环金币计时器 */
    public int auraCoinTimer = 0;

    /** 是否已标记为黑白角色 */
    public boolean isMonokumaMarked = true;

    /** 熊猫外观（客户端渲染用，需同步给所有玩家） */
    public boolean isPanda = false;

    /** 右键AOE蓄力计时器（>0 表示正在蓄力） */
    public int aoeChargeTimer = 0;

    /**
     * 蓄力定身是否由本职业挂上。
     *
     * <p>「移动封印」这个效果黑白自己也会用（吃竹子时定身），所以必须单独记一份账：
     * 只有本职业为蓄力挂上去的，才由蓄力负责回收，避免误伤其它来源的定身。
     */
    private boolean chargeFreezeApplied = false;

    /** 冲刺动画计时器（客户端模型使用） */
    public int dashAnimTimer = 0;

    /**
     * 是否「真」黑白熊（完成试炼的本体）。
     * false = 由试炼中被杀玩家转化来的小黑白熊：没有无敌、没有金币/体力光环、不能使用吃竹子技能。
     */
    public boolean isPrime = false;

    /** 吃竹子剩余时间（tick，>0 表示正在吃；同步给客户端播放熊猫吃竹子动画） */
    public int eatBambooTicks = 0;

    /**
     * 一次性「全场广播」开关（只存在于服务端，不参与同步）。
     *
     * <p>{@link #shouldSyncWith} 在 isPanda 为 false 时只放行本人，所以「脱掉熊猫皮」时
     * 必须先打开本开关再 {@link #sync()}：否则复位包发不到其他客户端，别人屏幕上会一直
     * 留着熊猫（与 {@code SRERoleDataPlayerComponent#onRemoveRole} 同一个坑）。
     */
    private boolean broadcastPandaReset = false;

    public MonokumaRoleData(RoleDataContext context) {
        super(context);
    }

    public void setPandaForm(boolean panda) {
        if (this.isPanda == panda) {
            return;
        }
        this.isPanda = panda;
        if (panda) {
            this.sync();
        } else {
            dropPandaForm();
        }
    }

    /**
     * 立刻脱掉熊猫皮，并把复位状态广播给全场客户端。
     *
     * <p>只是把 isPanda 清零再 sync() 是不够的：清零后 {@link #shouldSyncWith} 只放行本人，
     * 其他玩家客户端的 roleData 副本会永远停在 isPanda = true，继续把这名玩家画成熊猫。
     */
    public void dropPandaForm() {
        this.isPanda = false;
        broadcastPandaReset = true;
        try {
            this.sync();
            if (player instanceof ServerPlayer sp) {
                for (ServerPlayer p : sp.serverLevel().players()) {
                    syncTo(p);
                }
            }
        } finally {
            broadcastPandaReset = false;
        }
    }

    @Override
    public boolean shouldSyncWith(ServerPlayer player) {
        return broadcastPandaReset || isPanda || this.player == player;
    }

    // ==================== 生命周期 ====================

    @Override
    public void init() {
    }

    @Override
    public void clear() {
        // 若在狂暴前奏阶段(2)被清理（超时 / 游戏重置 / 掉线），需停止疯狂 BGM 并清除全服狂暴效果，
        // 与 onHitTriggered 的启动相平衡，否则音乐/水墨滤镜会一直残留。
        if (this.phase == 2) {
            stopFrenzy();
        }
        // 变身黑白熊(3)时给予了永久隐形与无敌，clear 必须收回，
        // 否则转职 / 死亡 / 游戏重置后玩家仍处于隐形+无敌状态。
        if (this.phase == 3 && player instanceof ServerPlayer sp) {
            sp.removeEffect(MobEffects.INVISIBILITY);
            sp.removeEffect(ModEffects.INVINCIBLE);
        }
        // 吃竹子/小黑白熊的体型缩放与定身效果必须收回，否则转职、复活或重置后体型残留。
        if (player instanceof ServerPlayer sp) {
            removeScaleModifier(sp, EAT_BAMBOO_SCALE);
            removeScaleModifier(sp, SMALL_BEAR_SCALE);
            sp.removeEffect(ModEffects.MOVE_BANED);
            // 蓄力定身也要收回（转职 / 死亡 / 局结束时可能正卡在蓄力中）
            clearChargeFreeze(sp);
        }
        this.phase = 0;
        this.frenzyTimer = 0;
        this.auraCoinTimer = 0;
        this.aoeChargeTimer = 0;
        this.dashAnimTimer = 0;
        this.eatBambooTicks = 0;
        this.isPrime = false;
        this.isMonokumaMarked = false;
        this.isPanda = false;
        this.kill_count = 0;
        this.frenzyVictims.clear();
        this.frenzyConversionPending = false;
        // 「脱掉熊猫皮」必须走全场广播：isPanda 清零后 shouldSyncWith 只放行本人，
        // 普通 sync() 发不到其他客户端，别人屏幕上会一直留着熊猫皮。
        dropPandaForm();
    }

    /**
     * 结束狂暴前奏：停止疯狂 BGM 并清除全服的狂暴前奏效果。
     * 与 {@link #onHitTriggered()} 的启动逻辑相平衡（参见 {@link #transformToMonokuma()}）。
     */
    private void stopFrenzy() {
        if (!(player instanceof ServerPlayer sp))
            return;
        try {
            SREPlayerPsychoComponent psychoComp = SREPlayerPsychoComponent.KEY.get(sp);
            psychoComp.stopPsychoAndRefreshPsychoCount(true);
            psychoComp.sync();
        } catch (Exception e) {
            Noellesroles.LOGGER.error("停止黑白疯狂 BGM 失败", e);
        }
        for (ServerPlayer p : sp.serverLevel().players()) {
            if (p.hasEffect(ModEffects.MONOKUMA_FRENZY)) {
                p.removeEffect(ModEffects.MONOKUMA_FRENZY);
            }
            if (p.hasEffect(ModEffects.MONOKUMA_INK_FILTER)) {
                p.removeEffect(ModEffects.MONOKUMA_INK_FILTER);
            }
        }
    }

    // ==================== 狂暴前奏触发 ====================

    /**
     * 当黑白被命中时调用（由事件系统触发）
     * 如果处于伪装义警阶段(1)，进入狂暴前奏
     */
    public void onHitTriggered() {
        if (phase != 1)
            return;
        if (!(player instanceof ServerPlayer sp))
            return;

        phase = 2;
        frenzyTimer = FRENZY_DURATION;
        this.kill_count = 0;

        // 给予护盾（需2枪才能死）
        SREArmorPlayerComponent armor = SREArmorPlayerComponent.KEY.get(player);
        armor.giveArmor();

        sp.addEffect(new MobEffectInstance(ModEffects.NO_COLLIDE, FRENZY_DURATION, 0, false, false, false));
        sp.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, FRENZY_DURATION, 0, false, false, false));

        // 给予阴阳剑
        RoleUtils.insertStackInFreeSlot(player, new net.minecraft.world.item.ItemStack(ModItems.YINYANG_SWORD));

        // 移除特制左轮
        org.agmas.noellesroles.utils.MCItemsUtils.clearItem(player, TMMItems.REVOLVER);

        // 启动疯狂模式（psycho）— 给予视觉效果和状态栏
        SREPlayerPsychoComponent psychoComp = SREPlayerPsychoComponent.KEY.get(sp);
        psychoComp.startPsycho();
        psychoComp.setPsychoTicks(FRENZY_DURATION);
        // 给全服施加狂暴前奏效果（移速减少、无法打开背包、领域内的黑白场景）
        ServerLevel serverLevel = sp.serverLevel();
        for (ServerPlayer p : serverLevel.players()) {
            if (GameUtils.isPlayerAliveAndSurvival(p)) {
                p.addEffect(new MobEffectInstance(
                        ModEffects.MONOKUMA_FRENZY,
                        FRENZY_DURATION + 20,
                        0,
                        true, false, false));
            }
        }
        // 黑白滤镜由独立效果提供，只给黑白本人；其它玩家不会拿到这个效果
        sp.addEffect(new MobEffectInstance(
                ModEffects.MONOKUMA_INK_FILTER,
                FRENZY_DURATION + 20,
                0,
                true, false, false));
        MutableComponent append = Component.translatable("message.noellesroles.monokuma.frenzy_start")
                .withStyle(ChatFormatting.GRAY)
                .append(Component.translatable("message.noellesroles.monokuma.frenzy_triggered")
                        .withStyle(ChatFormatting.RED));
        org.agmas.noellesroles.packet.BroadcastMessageS2CPacket packet = new org.agmas.noellesroles.packet.BroadcastMessageS2CPacket(
                append);
        // 全服播报
        for (ServerPlayer p : serverLevel.players()) {

            net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking.send(p, packet);
        }

        // 播放音效
        serverLevel.playSound(null, sp.getX(), sp.getY(), sp.getZ(),
                SoundEvents.WITHER_SPAWN, SoundSource.PLAYERS, 1.0f, 1.0f);

        this.sync();
    }

    // ==================== 变身黑白熊 ====================

    public void onKillPlayer() {
        if (phase == 2) {
            kill_count++;
            if (kill_count >= Math.max(GameUtils.getAlivePlayerCount(player.level()) / 6, 3)) {
                transformToMonokuma();
            }
        }
    }

    /**
     * 试炼（狂暴前奏阶段）期间被黑白杀死时登记受害者。
     *
     * <p>记录条件：狂暴前奏中（phase==2），或刚完成变身、尚在下一 tick 结算前的登记窗口内
     * （{@link #frenzyConversionPending}）——同一次 AOE 里排在后面的目标是在本体变身之后
     * 才被击杀的，也必须一并复活转化。同一玩家去重。
     */
    public void registerFrenzyVictim(ServerPlayer victim) {
        if (victim == null)
            return;
        if (phase != 2 && !frenzyConversionPending)
            return;
        if (victim.equals(player))
            return;
        for (FrenzyVictim v : frenzyVictims) {
            if (v.uuid().equals(victim.getUUID()))
                return;
        }
        frenzyVictims.add(new FrenzyVictim(victim.getUUID(), victim.position()));
    }

    // ==================== 吃竹子技能 ====================

    /**
     * 真黑白熊按下技能键：开始吃竹子。
     * 仅真黑白熊（本体）可用；小黑白熊与狂暴前奏阶段不可用。冷却由统一技能系统（RoleSkill）管理。
     *
     * @return 是否成功开始（true = 进入冷却）
     */
    public boolean startEatBamboo(ServerPlayer sp) {
        if (phase != 3 || !isPrime)
            return false; // 只有真黑白熊在黑白熊形态才能吃
        if (eatBambooTicks > 0)
            return false; // 正在吃
        if (sp.isSpectator() || !GameUtils.isPlayerAliveAndSurvival(sp))
            return false;
        eatBambooTicks = EAT_BAMBOO_DURATION;
        // 体型扩大 100%
        setScaleModifier(sp, EAT_BAMBOO_SCALE);
        // 吃竹子期间无法移动（键盘拦截；结束后主动移除）
        sp.addEffect(new MobEffectInstance(ModEffects.MOVE_BANED, EAT_BAMBOO_DURATION + 10, 0, true, false, true));
        this.sync();
        return true;
    }

    /** 吃竹子每 tick：给周围存活玩家缓慢 I；计时结束时收回体型与定身。 */
    private void tickEatBamboo(ServerPlayer sp) {
        eatBambooTicks--;
        // 每 20 tick（1 秒）刷新一次周围玩家的缓慢 I（持续 40 tick 覆盖两次刷新间隔）
        if (sp.tickCount % 20 == 0) {
            ServerLevel level = sp.serverLevel();
            for (ServerPlayer target : level.players()) {
                if (target == sp)
                    continue;
                if (!GameUtils.isPlayerAliveAndSurvival(target))
                    continue;
                if (sp.distanceTo(target) <= EAT_BAMBOO_SLOW_RANGE) {
                    target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 40, 0, false, true, true));
                }
            }
        }
        if (eatBambooTicks <= 0) {
            eatBambooTicks = 0;
            removeScaleModifier(sp, EAT_BAMBOO_SCALE);
            sp.removeEffect(ModEffects.MOVE_BANED);
            this.sync();
        }
    }

    /** 给玩家套用体型 modifier（同 id 先去重，避免重复叠加）。 */
    private static void setScaleModifier(ServerPlayer sp, AttributeModifier modifier) {
        AttributeInstance scale = sp.getAttribute(Attributes.SCALE);
        if (scale == null)
            return;
        scale.removeModifier(modifier.id());
        scale.addPermanentModifier(modifier);
    }

    /** 移除体型 modifier。 */
    private static void removeScaleModifier(ServerPlayer sp, AttributeModifier modifier) {
        AttributeInstance scale = sp.getAttribute(Attributes.SCALE);
        if (scale == null)
            return;
        scale.removeModifier(modifier.id());
    }
    /**
     * 狂暴前奏结束，变身黑白熊
     */
    private void transformToMonokuma() {
        if (!(player instanceof ServerPlayer sp))
            return;
        // 狂暴前奏结束：蓄力一定随之结束，立刻解除定身并清掉蓄力计时器，
        // 否则移动封印会残留到自然到期，且残留的 aoeChargeTimer 会让阴阳剑再也蓄不了力。
        aoeChargeTimer = 0;
        clearChargeFreeze(sp);
        kill_count = 0;
        var psychocca = SREPlayerPsychoComponent.KEY.get(player);
        psychocca.stopPsychoAndRefreshPsychoCount(true);
        psychocca.sync();
        phase = 3;
        frenzyTimer = 0;
        auraCoinTimer = 0;
        // 本体是真黑白熊：无敌（下方给）、金币/体力光环、吃竹子技能都只属于本体。
        isPrime = true;
        eatBambooTicks = 0;
        // 确保本体是标准体型（若曾是其它形态留下的缩放，一并清掉）
        removeScaleModifier(sp, SMALL_BEAR_SCALE);
        removeScaleModifier(sp, EAT_BAMBOO_SCALE);

        // 移除阴阳剑
        org.agmas.noellesroles.utils.MCItemsUtils.clearItem(player, ModItems.YINYANG_SWORD);

        setPandaForm(true);
        // 给予无敌效果（永久）
        player.addEffect(new MobEffectInstance(
                ModEffects.INVINCIBLE,
                -1,
                0,
                true, false, false));
        player.addEffect(new MobEffectInstance(
                MobEffects.INVISIBILITY,
                -1,
                0,
                true, false, false));

        // 清除背包中所有武器/道具
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            player.getInventory().setItem(i, net.minecraft.world.item.ItemStack.EMPTY);
        }

        // 全服播报
        ServerLevel serverLevel = sp.serverLevel();
        MutableComponent append = Component.translatable("message.noellesroles.monokuma.transform_title")
                .withStyle(ChatFormatting.GRAY)
                .append(Component.translatable("message.noellesroles.monokuma.transform_message")
                        .withStyle(ChatFormatting.BOLD, ChatFormatting.DARK_PURPLE));

        for (ServerPlayer p : serverLevel.players()) {
            org.agmas.noellesroles.packet.BroadcastMessageS2CPacket packet = new org.agmas.noellesroles.packet.BroadcastMessageS2CPacket(
                    append);
            net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking.send(p, packet);
            if (p.hasEffect(ModEffects.MONOKUMA_FRENZY))
                p.removeEffect(ModEffects.MONOKUMA_FRENZY);
            if (p.hasEffect(ModEffects.MONOKUMA_INK_FILTER))
                p.removeEffect(ModEffects.MONOKUMA_INK_FILTER);
        }

        // 播放音效
        serverLevel.playSound(null, sp.getX(), sp.getY(), sp.getZ(),
                SoundEvents.END_PORTAL_SPAWN, SoundSource.PLAYERS, 1.0f, 0.5f);

        // 试炼完成：把试炼（狂暴前奏）期间被黑白杀死的玩家复活并一并转化为黑白熊。
        //
        // 必须留到下一 tick 再结算，不能当场做：完成试炼的这一击此刻还在死亡流程里
        // （GameMode#killPlayer 先调 role.onKill，之后才把受害者切成观察者），当场转换会被
        // isSpectator 检查跳过；而服务端线程上的 server.execute 是内联执行的，同样躲不开这个顺序。
        // 同一次 AOE 里排在后面才被击杀的目标此刻也还没进入死亡进程，一并留到下一 tick 统一复活。
        frenzyConversionPending = true;
        scheduleFrenzyVictimConversion(sp);

        this.sync();
    }

    /**
     * 把试炼期间被黑白击杀的玩家留到下一 tick 统一复活并转化为黑白熊。
     *
     * <p>用 {@link net.minecraft.server.TickTask} 排到下一 tick：那时本次 AOE 的所有受害者的死亡
     * 流程都走完了、已切成观察者，{@link #doConvertVictimToBear} 的 isSpectator 检查才会通过。
     * 受害者名单在任务真正执行时才取出，所以变身之后才被击杀的目标也能覆盖到。
     */
    private void scheduleFrenzyVictimConversion(ServerPlayer sp) {
        var server = sp.getServer();
        if (server == null) {
            frenzyConversionPending = false;
            frenzyVictims.clear();
            return;
        }
        server.tell(new net.minecraft.server.TickTask(server.getTickCount() + 1, () -> {
            try {
                List<FrenzyVictim> victims = new ArrayList<>(frenzyVictims);
                frenzyVictims.clear();
                if (victims.isEmpty())
                    return;
                if (phase != 3)
                    return; // 黑白已退出黑白熊形态（转职 / 死亡 / 局结束）
                if (!SREGameWorldComponent.KEY.get(sp.serverLevel()).isRunning())
                    return;
                ServerLevel level = sp.serverLevel();
                for (FrenzyVictim v : victims) {
                    doConvertVictimToBear(level, v);
                }
            } catch (Exception e) {
                org.agmas.noellesroles.Noellesroles.LOGGER.error("黑白试炼转化玩家失败", e);
            } finally {
                // 登记窗口只开一个 tick：之后黑白再击杀的玩家不再复活转化。
                frenzyConversionPending = false;
            }
        }));
    }

    /**
     * 把试炼（狂暴前奏）期间被黑白杀死的玩家复活并转化为黑白熊（phase 3），作为白黑的同伴。
     * 仅复活当前在线且处于观察者（已死亡）状态的玩家；离线或仍在场的存活玩家会被跳过。
     */
    private void doConvertVictimToBear(ServerLevel serverLevel, FrenzyVictim victim) {
        if (victim == null)
            return;
        net.minecraft.world.entity.player.Player targetPlayer = serverLevel.getPlayerByUUID(victim.uuid());
        if (!(targetPlayer instanceof ServerPlayer target))
            return; // 已离线或非玩家
        if (!target.isSpectator())
            return; // 仍存活（例如已被其他人救起），跳过避免误伤
        try {
            GameUtils.revivePlayer(target, victim.pos().x, victim.pos().y, victim.pos().z);
            target.getInventory().clearContent();
            RoleUtils.changeRole(target, ModRoles.MONOKUMA);
            MonokumaRoleData data = io.wifi.starrailexpress.api.data.RoleData.getNullable(MonokumaRoleData.class, target);
            if (data == null)
                return;
            data.isMonokumaMarked = true;
            data.frenzyTimer = 0;
            // 被击杀转化来的玩家是小黑白熊：没有无敌、没有光环、不能吃竹子。
            data.isPrime = false;
            data.eatBambooTicks = 0;
            data.setPandaForm(true);
            // 必须先置 phase=3（服务端逻辑用），再做 panda/inc 同步。
            data.phase = 3;
            // 小黑白熊体型缩小 60%
            setScaleModifier(target, SMALL_BEAR_SCALE);
            target.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, -1, 0, true, false, false));
            target.removeEffect(ModEffects.MONOKUMA_FRENZY);
            target.removeEffect(ModEffects.MONOKUMA_INK_FILTER);
            data.sync();
            RoleUtils.sendWelcomeAnnouncement(target);
        } catch (Exception e) {
            org.agmas.noellesroles.Noellesroles.LOGGER.error("黑白试炼转化玩家失败", e);
        }
    }
    // ==================== 光环效果 ====================

    /**
     * 黑白熊光环效果 - 每tick执行
     */
    private void applyAuraEffects(ServerPlayer sp) {
        ServerLevel serverLevel = sp.serverLevel();

        // 金币光环计时
        auraCoinTimer++;
        if (auraCoinTimer >= AURA_COIN_INTERVAL) {
            auraCoinTimer = 0;
            // 给范围内所有存活玩家金币
            for (ServerPlayer target : serverLevel.players()) {
                if (target == sp)
                    continue;
                if (!GameUtils.isPlayerAliveAndSurvival(target))
                    continue;
                if (sp.distanceTo(target) <= AURA_RANGE) {
                    SREPlayerShopComponent.KEY.get(target).addToBalance(AURA_COIN_AMOUNT);
                    target.sendSystemMessage(
                            Component.translatable("message.noellesroles.monokuma.aura_coin", AURA_COIN_AMOUNT)
                                    .withStyle(ChatFormatting.GOLD),
                            true);
                }
            }
        }

        // 体力光环：给范围内玩家无限奔跑效果
        if (sp.level().getGameTime() % 100 == 0) {
            for (ServerPlayer target : serverLevel.players()) {
                if (target == sp)
                    continue;
                if (!GameUtils.isPlayerAliveAndSurvival(target))
                    continue;
                if (sp.distanceTo(target) <= AURA_RANGE) {
                    target.addEffect(new MobEffectInstance(
                            ModEffects.INFINITE_STAMINA,
                            110, // 2秒，持续刷新
                            0,
                            true, false, false));
                }
            }
        }
    }

    // ==================== 蓄力定身 ====================

    /**
     * 开始一次蓄力（右键阴阳剑时调用）。
     *
     * <p>「起计时」与「挂定身」放在同一个方法里，保证不会出现计时已经开始、定身却还没挂上的空窗。
     */
    public void beginCharge(ServerPlayer sp) {
        aoeChargeTimer = YinYangSwordItem.CHARGE_TIME;
        applyChargeFreeze(sp);
    }

    /**
     * 蓄力期间挂上定身（站着不动）。
     *
     * <p>用项目自己的「移动封印」而不是原版「缓慢」：原版 {@code LivingEntity} 只在服务端应用效果的
     * 属性修饰符，客户端拿不到，「缓慢 255」在客户端是无效的；而移动封印由
     * {@code MobEffectKeyMixin} 在客户端屏蔽移动按键，玩家是真的站住不动。
     */
    private void applyChargeFreeze(ServerPlayer sp) {
        YinYangSwordItem.applyChargeFreeze(sp);
        chargeFreezeApplied = true;
    }

    /**
     * 解除蓄力定身。
     *
     * <p>只有本职业为蓄力挂上去的才回收（见 {@link #chargeFreezeApplied}），
     * 不会误伤吃竹子等其它来源的「移动封印」。
     */
    private void clearChargeFreeze(ServerPlayer sp) {
        if (!chargeFreezeApplied) {
            return;
        }
        chargeFreezeApplied = false;
        YinYangSwordItem.clearChargeFreeze(sp);
    }

    // ==================== Tick ====================

    @Override
    public void serverTick() {
        if (phase == 0)
            return;
        if (!(player instanceof ServerPlayer sp))
            return;
        if (!GameUtils.isPlayerAliveAndSurvivalIgnoreShitSplit(player)) {
            clear();
            return;
        }

        var gameComponent = SREGameWorldComponent.KEY.get(player.level());
        // 职业已变更（不再是黑白熊）：立即退出黑白熊形态、脱掉熊猫皮。
        // 直接 addRole 的换职业（管理员指令 / 变身模式）不走转职链路，旧数据会继续 tick；
        // 放在「游戏是否进行中」之前，局外换职业同样要复位外观。
        if (!gameComponent.isRole(player, ModRoles.MONOKUMA)) {
            clear();
            return;
        }
        if (!gameComponent.isRunning())
            return;

        // 狂暴前奏阶段
        if (phase == 2) {
            frenzyTimer--;
            if (dashAnimTimer > 0) {
                dashAnimTimer--;
            }
            if (frenzyTimer <= 0) {

                GameUtils.forceKillPlayer(player, true, null, GameConstants.DeathReasons.BLACK_WHITE_TIMEOUT);
                clear();

                // 试炼失败
                return;
            }

            // AOE 蓄力计时 → 自动释放
            if (aoeChargeTimer > 0) {
                YinYangSwordItem.spawnChargeParticles(sp, aoeChargeTimer);
                // 每 tick 续期定身：保证「站着不动」覆盖整个前摇，
                // 也不会因为效果先到期而出现最后几帧还能动的情况。
                applyChargeFreeze(sp);
                aoeChargeTimer--;
                this.sync();
                if (aoeChargeTimer <= 0) {
                    YinYangSwordItem.releaseAOE(sp);
                    aoeChargeTimer = 0;
                    // 蓄力结束立刻解除定身（冲刺在 releaseAOE 内已经执行）
                    clearChargeFreeze(sp);
                    this.sync();
                }
            }

            // 同步每10秒
            if (frenzyTimer % 200 == 0) {
                this.sync();
            }
        }

        // 黑白熊阶段
        if (phase == 3) {
            // 金币/体力光环只属于真黑白熊本体，小黑白熊没有
            if (isPrime) {
                applyAuraEffects(sp);
            }

            // 吃竹子：体型×2、周围人缓慢 I、黑白熊无法移动（仅真黑白熊会进入这个状态）
            if (eatBambooTicks > 0) {
                tickEatBamboo(sp);
            }

            // 黑白熊无法使用任何道具 - 强制空手
            if (!player.getMainHandItem().isEmpty()) {
                player.getInventory().setItem(player.getInventory().selected,
                        net.minecraft.world.item.ItemStack.EMPTY);
            }

            if (!player.hasEffect(MobEffects.INVISIBILITY)) {
                player.addEffect(new MobEffectInstance(
                        MobEffects.INVISIBILITY,
                        -1,
                        0,
                        true, false, false));
            }
        }
    }

    @Override
    public void clientTick() {
        PandaClientHandle.tickVisual(player, isPanda);
    }

    // ==================== 序列化 ====================

    @Override
    public void writeToSyncNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
        tag.putInt("p", phase);
        tag.putInt("f", frenzyTimer);
        tag.putInt("a", aoeChargeTimer);
        tag.putInt("d", dashAnimTimer);
        tag.putBoolean("i", isMonokumaMarked);
        tag.putBoolean("panda", isPanda);
        tag.putBoolean("prime", isPrime);
        tag.putInt("eat", eatBambooTicks);
    }

    @Override
    public void readFromSyncNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
        this.phase = tag.contains("p") ? tag.getInt("p") : 0;
        this.frenzyTimer = tag.contains("f") ? tag.getInt("f") : 0;
        this.aoeChargeTimer = tag.contains("a") ? tag.getInt("a") : 0;
        this.dashAnimTimer = tag.contains("d") ? tag.getInt("d") : 0;
        this.isMonokumaMarked = tag.contains("i") && tag.getBoolean("i");
        this.isPanda = tag.contains("panda") && tag.getBoolean("panda");
        this.isPrime = tag.contains("prime") && tag.getBoolean("prime");
        this.eatBambooTicks = tag.contains("eat") ? tag.getInt("eat") : 0;
    }
}
