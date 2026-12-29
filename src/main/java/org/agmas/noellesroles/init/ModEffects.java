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

package org.agmas.noellesroles.init;

import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.api.data.RoleData;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerMoodComponent;
import io.wifi.starrailexpress.game.data.MapStatusBarType;
import io.wifi.starrailexpress.event.AllowPlayerDeathWithKiller;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.event.ItemGameplayEvents;
import io.wifi.starrailexpress.event.TargetingEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.flag.FeatureFlagSet;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.component.GhostStateComponent;
import org.agmas.noellesroles.content.effects.DomainMarkEffect;
import org.agmas.noellesroles.content.effects.GravityFlipEffect;
import org.agmas.noellesroles.content.effects.LimpEffect;
import org.agmas.noellesroles.content.effects.MapStatusBarEffect;
import org.agmas.noellesroles.content.effects.NegativeEffectResistanceEffect;
import org.agmas.noellesroles.content.effects.NoCollideEffect;
import org.agmas.noellesroles.content.effects.PuppetWanderEffect;
import org.agmas.noellesroles.content.effects.SimpleMobEffect;
import org.agmas.noellesroles.content.effects.VirtualHealthRestoreEffect;
import org.agmas.noellesroles.content.effects.DeathReactionHandler;
import org.agmas.noellesroles.content.effects.StatusAilmentHandler;
import org.agmas.noellesroles.content.effects.TimeStopEffect;
import org.agmas.noellesroles.content.effects.TomatoFormMobEffect;
import org.agmas.noellesroles.content.effects.WeaponPassEffect;
import org.agmas.noellesroles.game.backworld.BackworldOutlineEffectSync;
import org.agmas.noellesroles.game.roles.killer.nostalgist.NostalgistBackworldEffectSync;
import org.agmas.noellesroles.game.roles.killer.wraith_assassin.WraithDimensionEffectSync;
import org.agmas.noellesroles.content.item.GroselleJourneyManager;
import org.agmas.noellesroles.game.roles.killer.warlock.WarlockDomainManager;
import org.agmas.noellesroles.game.roles.killer.pooler.PoolerDomainManager;
import org.agmas.noellesroles.game.roles.shinjuku.GojoRole;
import org.agmas.noellesroles.game.roles.shinjuku.ShinjukuDuel;
import org.agmas.noellesroles.game.roles.neutral.leader.LeaderFollowerEffects;
import org.agmas.noellesroles.role_data.innocence.FoolRoleData;

public class ModEffects {
    /** 雾铃遮眼的来源标记，避免其他来源的失明或黑暗触发雾刃。 */
    public static final Holder<MobEffect> FOG_BLINDED = register("fog_blinded",
            new SimpleMobEffect(MobEffectCategory.HARMFUL, 0xA9BBC1));
    /** 律令领域标记，具体禁令由服务端领域状态决定。 */
    public static final Holder<MobEffect> DECREE_RANGE = register("decree_range",
            new SimpleMobEffect(MobEffectCategory.NEUTRAL, 0xEED796));
    /** 禁止商店购买 */
    public static final Holder<MobEffect> SHOP_BANNED = register("shop_banned",
            new SimpleMobEffect(MobEffectCategory.NEUTRAL, 0xFFFFFF));
    /** 仅禁止CCA/职业执行tick */
    public static final Holder<MobEffect> CCA_FREEZED = register("cca_freezed",
            new SimpleMobEffect(MobEffectCategory.NEUTRAL, 0xFFFFFF));
    /** 禁止CCA/职业执行tick与禁止技能使用 */
    public static final Holder<MobEffect> SKILL_FREEZED = register("skill_freezed",
            new SimpleMobEffect(MobEffectCategory.NEUTRAL, 0xFFFFFF));
    /** 禁止技能使用 */
    public static final Holder<MobEffect> SKILL_BANED = register("skill_baned",
            new SimpleMobEffect(MobEffectCategory.HARMFUL, 0xFFFFFF));
    /** 枪械射线跳过持有效果的实体，仍可命中其后方目标。 */
    public static final Holder<MobEffect> GUN_TARGET_IMMUNITY = register("gun_target_immunity",
            new SimpleMobEffect(MobEffectCategory.BENEFICIAL, 0x384B89));
    /** 不可作为职业技能的指定目标；不阻止已建立的小游戏内部结算。 */
    public static final Holder<MobEffect> SKILL_TARGET_IMMUNITY = register("skill_target_immunity",
            new SimpleMobEffect(MobEffectCategory.BENEFICIAL, 0x7664AC));
    /** 显示真容，不走皮肤替换逻辑 */
    public static final Holder<MobEffect> TRUE_SKIN = register("true_skin",
            new SimpleMobEffect(MobEffectCategory.HARMFUL, 0xFFFFFF));
    /** 火眼金睛。拥有此效果的玩家看其他玩家均显示真容，不走皮肤替换逻辑 */
    public static final Holder<MobEffect> TRUE_SKIN_OBSERVER = register("true_skin_observer",
            new SimpleMobEffect(MobEffectCategory.BENEFICIAL, 0xFFFFFF));
    public static final Holder<MobEffect> JUMP_DECREASE = register("jump_decrease",
            new SimpleMobEffect(MobEffectCategory.HARMFUL, 16646020).addAttributeModifier(
                    Attributes.JUMP_STRENGTH, Noellesroles.id("effect.jump_decrease"),
                    (double) -0.05F, Operation.ADD_VALUE));
    public static final Holder<MobEffect> INVENTORY_BANED = register("inventory_baned",
            new SimpleMobEffect(MobEffectCategory.HARMFUL, 0xFFFFFF));
    public static final Holder<MobEffect> EAT_MEAT_FOOD = register("eat_meat_food",
            new SimpleMobEffect(MobEffectCategory.HARMFUL, 0xFFFFFF));
    public static final Holder<MobEffect> NEXT_SKILL_BANED = register("next_skill_baned",
            new SimpleMobEffect(MobEffectCategory.HARMFUL, 0xFFFFFF));
    public static final Holder<MobEffect> TAROT_ASSEMBLY = register("tarot_assembly",
            new SimpleMobEffect(MobEffectCategory.NEUTRAL, 0xFFFFFF));
    public static final Holder<MobEffect> BLACK_MONITOR = register("black_monitor",
            new SimpleMobEffect(MobEffectCategory.HARMFUL, 0xFFFFFF));
    public static final Holder<MobEffect> INSTANT_BLACK_SCREEN = register("instant_black_screen",
            new SimpleMobEffect(MobEffectCategory.HARMFUL, 0x1A1A1A));
    public static final Holder<MobEffect> PURGATORY = register("purgatory",
            new SimpleMobEffect(MobEffectCategory.NEUTRAL, 0x8B0000));
    public static final Holder<MobEffect> GHOST_STATE = register("ghost_state",
            new SimpleMobEffect(MobEffectCategory.NEUTRAL, 0xFFFFFF) {
                @Override
                public boolean shouldApplyEffectTickThisTick(int i, int j) {
                    return true;
                }

                @Override
                public boolean applyEffectTick(LivingEntity livingEntity, int i) {

                    if (livingEntity instanceof ServerPlayer serverPlayer) {
                        GhostStateComponent ghostStateComponent = GhostStateComponent.KEY
                                .get(serverPlayer);
                        if (!ghostStateComponent.isGhostState()) {
                            ghostStateComponent.isGhost = true;
                            ghostStateComponent.sync();
                        }
                    }
                    return super.applyEffectTick(livingEntity, i);
                }
            });
    /**
     * 绊线减速：本游戏 {@code Player#getSpeed} 把原版缓慢按每级 -20% 计算，
     * 缓慢 VI 会被乘到 0（完全无法移动）。此效果配合
     * {@code TrapperTripwireSlowMixin} 将移速乘以 0.1（-90%）。
     */
    public static final Holder<MobEffect> TRIPWIRE_SLOW = register("tripwire_slow",
            new SimpleMobEffect(MobEffectCategory.HARMFUL, 0xB41E14));
    public static final Holder<MobEffect> MOVE_BANED = register("move_baned",
            new SimpleMobEffect(MobEffectCategory.HARMFUL, 0xFFFFFF) {
                @Override
                public boolean applyEffectTick(LivingEntity livingEntity, int amplifier) {
                    // 应该单独给而不是打包
                    // if (livingEntity.level().getGameTime() % 20 == 0)
                    // livingEntity.addEffect(new MobEffectInstance(
                    // ModEffects.SAFE_TIME,
                    // 40, // 持续时间 30s（tick）
                    // 5, // 等级（0 = 速度 I）
                    // true, // ambient（环境效果，如信标）
                    // false, // showParticles（显示粒子）
                    // false // showIcon（显示图标）
                    // ));
                    return super.applyEffectTick(livingEntity, amplifier);
                }
            });
    public static final Holder<MobEffect> TURN_BANED = register("turn_baned",
            new SimpleMobEffect(MobEffectCategory.HARMFUL, 0xFFFFFF));
    public static final Holder<MobEffect> USED_BANED = register("used_baned",
            new SimpleMobEffect(MobEffectCategory.HARMFUL, 0xFFFFFF));
    /**
     * 交互封印：交互键（右键使用 / 指向方块时的右键交互）整体静默。
     * <p>
     * 与 {@link #USED_BANED} 的区别：{@code USED_BANED} 在持有里世界标记（里世界滤镜 / 冤魂维度）
     * 且准星指向方块时放行方块交互，这里不设任何例外。判定在客户端按键侧 {@code MobEffectKeyMixin}。
     */
    public static final Holder<MobEffect> INTERACT_BANED = register("interact_baned",
            new SimpleMobEffect(MobEffectCategory.HARMFUL, 0xFFD27F));
    /** 左键封印：攻击键（左键）整体静默。判定在客户端按键侧 {@code MobEffectKeyMixin}。 */
    public static final Holder<MobEffect> ATTACK_BANED = register("attack_baned",
            new SimpleMobEffect(MobEffectCategory.HARMFUL, 0xFF8A8A));
    public static final Holder<MobEffect> ROLE_ITEM_BANED = register("role_item_baned",
            new SimpleMobEffect(MobEffectCategory.HARMFUL, 0x842EAA));
    public static final Holder<MobEffect> MOVEMENT_KEY_BLOCK = register("movement_key_block",
            new SimpleMobEffect(MobEffectCategory.HARMFUL, 0xFF8C00));
    /**
     * 禁止跳跃：效果持续期间无法起跳。
     * <p>
     * 客户端按键侧由 {@code MobEffectKeyMixin} 静默跳跃键，行为侧由
     * {@code NoJumpEffectMixin} 拦截 {@code LivingEntity#jumpFromGround}。
     */
    public static final Holder<MobEffect> NO_JUMP = register("no_jump",
            new SimpleMobEffect(MobEffectCategory.HARMFUL, 0xC62828));

    public static final Holder<MobEffect> MOUSE_UPSIDE_DOWN = register("mouse_upside_down",
            new SimpleMobEffect(MobEffectCategory.HARMFUL, 0xFFFFFF));
    public static final Holder<MobEffect> MOVE_UPSIDE_DOWN = register("move_upside_down",
            new SimpleMobEffect(MobEffectCategory.HARMFUL, 0xFFFFFF));
    // 看其他生物都是倒立的
    public static final Holder<MobEffect> UPSIDE_DOWN = register("upside_down",
            new SimpleMobEffect(MobEffectCategory.HARMFUL, 0xFFFFFF));
    /**
     * 重力颠倒：垂直方向的重力反向（向天空坠落、撞天花板才算落地、跳跃改为向下蹬）。
     */
    public static final Holder<MobEffect> GRAVITY_FLIP = register("gravity_flip", new GravityFlipEffect());
    /**
     * 傀儡游走（操控者·失控之躯）
     * - 有害效果
     * - 拥有者身体每 tick 自动朝随机方向缓慢走动、拥有者无法控制（配合 MOVE_BANED/TURN_BANED 等），
     * 带悬崖/危险探测避免走进虚空。行为见 {@link PuppetWanderEffect}。
     */
    public static final Holder<MobEffect> PUPPET_WANDER = register("puppet_wander",
            new PuppetWanderEffect());

    /** 持续期间清除并阻止所有有害药水效果。 */
    public static final Holder<MobEffect> NEGATIVE_EFFECT_RESISTANCE = register(
            "negative_effect_resistance", new NegativeEffectResistanceEffect());

    /**
     * 时间停止效果
     * - 中性效果
     * - 白色粒子
     */
    public static final Holder<MobEffect> TIME_STOP = register("time_stop", new TimeStopEffect());

    /**
     * 无碰撞效果
     * - 中性效果
     * - 绿色粒子
     */
    public static final Holder<MobEffect> NO_COLLIDE = register("no_collide", new NoCollideEffect());
    /** 幻灵灵视：仅作客户端透视标记，无粒子无图标 */
    public static final Holder<MobEffect> PHANTOM_SPIRIT_REVEAL = register("phantom_spirit_reveal",
            new SimpleMobEffect(MobEffectCategory.BENEFICIAL, 0x5AC4D0));

    /** 摔倒：强制游泳姿态（趴下） */
    public static final Holder<MobEffect> SWIM_POSE = register("swim_pose",
            new SimpleMobEffect(MobEffectCategory.HARMFUL, 0xC43C2C));
    /** 番茄酱糊屏 */
    public static final Holder<MobEffect> TOMATO_SAUCE = register("tomato_sauce",
            new SimpleMobEffect(MobEffectCategory.HARMFUL, 0xE0422A));
    /** 特码头变身：客户端用这个药水判断第三人称和掉落物模型 */
    public static final Holder<MobEffect> TOMATO_FORM = register("tomato_form",
            new TomatoFormMobEffect(MobEffectCategory.NEUTRAL, 0xC43C2C));

    /**
     * 安全时间效果
     * - 中性效果
     * - 绿色粒子
     */
    public static final Holder<MobEffect> SAFE_TIME = register("safe_time", new NoCollideEffect());

    /**
     * 鬼缚效果（布袋鬼攻击诅咒）
     * - 有害效果，深红色
     * - 被攻击者：隐身 + 无法移动 + 无法使用物品 + 红色粒子
     */

    public static final Holder<MobEffect> GHOST_CURSE = register("ghost_curse",
            new SimpleMobEffect(MobEffectCategory.HARMFUL, 0x8B0000) {
                @Override
                public boolean shouldApplyEffectTickThisTick(int i, int j) {
                    return true;
                }

                @Override
                public boolean isEnabled(FeatureFlagSet featureFlagSet) {
                    return true;
                }

                @Override
                public boolean applyEffectTick(LivingEntity livingEntity, int amplifier) {
                    if (livingEntity.level() instanceof ServerLevel serverLevel) {
                        BlockPos blockPos = livingEntity.blockPosition().above(1);
                        serverLevel.sendParticles(DustParticleOptions.REDSTONE,
                                (double) blockPos.getX(),
                                (double) blockPos.getY(), (double) blockPos.getZ(), 14,
                                (double) 0.6F, (double) 0.6F,
                                (double) 0.6F, 0.4d);
                    }
                    if (livingEntity.level().getGameTime() % 20 == 0)
                        livingEntity.addEffect(new MobEffectInstance(
                                ModEffects.SAFE_TIME,
                                40, // 持续时间 30s（tick）
                                5, // 等级（0 = 速度 I）
                                true, // ambient（环境效果，如信标）
                                false, // showParticles（显示粒子）
                                false // showIcon（显示图标）
                        ));
                    return super.applyEffectTick(livingEntity, amplifier);
                }
            });

    /** 里世界归零判死标记：只驱动警告，不锁移动、操作或施加无敌。 */
    public static final Holder<MobEffect> GHOST_CONDEMNED = register("ghost_condemned",
            new SimpleMobEffect(MobEffectCategory.NEUTRAL, 0xB42432));

    /** 净雨护心：只阻止布袋鬼削SAN，不影响其他伤害。 */
    public static final Holder<MobEffect> GHOST_WARD = register("ghost_ward",
            new SimpleMobEffect(MobEffectCategory.BENEFICIAL, 0x9AD8BC));

    /** 里世界全图氛围标记，用于客户端着色器与倒计时。 */
    public static final Holder<MobEffect> OTHERWORLD_AURA = register("otherworld_aura",
            new SimpleMobEffect(MobEffectCategory.HARMFUL, 0x4B0082));

    /**
     * 怀旧者·里世界状态标记
     * - 中性效果，灰白色
     * - 由 {@code org.agmas.noellesroles.role_data.killer.NostalgistRoleData}
     * 在里世界期间每 tick 维持，驱动客户端独立的灰白滤镜
     * shader（{@code TimeStopShader} 的 {@code nostalgist_gray} pass）并隐藏手持物品
     * （{@code InvisbleHandItem}）。禁止说话/使用物品则由 {@link #CHAT_BAN} /
     * {@link #VOICE_SILENCE}
     * / {@link #USED_BANED} 一并施加。
     */
    public static final Holder<MobEffect> NOSTALGIST_BACKWORLD = register("nostalgist_backworld",
            new SimpleMobEffect(MobEffectCategory.NEUTRAL, 0xBFBFBF));

    /**
     * 里世界·同界描边
     * - 中性效果，青白色
     * - 仅作为「客户端渲染标记」：当本地玩家自身也持有该效果时，才会给同样持有该效果的
     * 其他玩家绘制发光轮廓（类似原版发光，但只有里世界内的人能互相看见）。
     * - 由 {@code BackworldOutlineEffectSync} 同步给所有客户端（原版只会把效果同步给持有者本人）。
     * - 使用方：怀旧者里世界、归途旅人「旧日渡口 / 末班车」。
     */
    public static final Holder<MobEffect> BACKWORLD_OUTLINE = register("backworld_outline",
            new SimpleMobEffect(MobEffectCategory.NEUTRAL, 0x7FE7E0));

    /**
     * 虚拟血量恢复（护士体系）
     * - 有益效果，粉红色
     * - 拥有此效果的玩家每秒恢复 1 点虚拟血量（等级越高恢复越多），
     *   行为见 {@link VirtualHealthRestoreEffect} 与 {@code DreamHealthComponent#restore}。
     */
    public static final Holder<MobEffect> VIRTUAL_HEALTH_RESTORE = register("virtual_health_restore",
            new VirtualHealthRestoreEffect(MobEffectCategory.BENEFICIAL, 0xFF6B9D));

    /**
     * 武器通行证
     * - 有益效果，金色
     * - 1 级：可使用特殊原版武器（对他人虚拟血量造成伤害与击杀）
     * - 2 级：在 1 级基础上追加弓 / 弩
     * - 3 级：在 2 级基础上追加三叉戟
     * - 效果本身不做 tick 逻辑，判定入口见 {@link WeaponPassEffect} 的静态方法；
     * 与职业开关取「或」的关系：职业本来就有资格时不重复生效。
     */
    public static final Holder<MobEffect> WEAPON_PASS = register("weapon_pass", new WeaponPassEffect());

    /**
     * 攀爬
     * - 有益效果，木棕色
     * - 效果期间玩家可以空手对着紧贴的墙面右键开始攀爬，走的是侦察兵 / 冒险家同一套攀爬管线
     * （判定入口 {@code ScoutRole#roleAllowsClimb(Player)}，客户端预判与服务端校验都会放行）；
     * 仍然遵守空手抓墙、按空格或潜行松手、耗体力等既有规则
     */
    public static final Holder<MobEffect> CLIMB = register("climb",
            new SimpleMobEffect(MobEffectCategory.BENEFICIAL, 0x7A5B34));

    /**
     * 穿门
     * - 有益效果，木棕色
     * - 效果期间玩家可以直接穿过门（房门、列车门等所有门方块），不需要钥匙、撬锁或把门打开；
     * 走的是与牧师 / 对立双刃完全相同的一套判定：{@code CoreGameplayRoleEvents}
     * 在 {@code GameplayExtensionEvents.DOOR_COLLISION} 里对该玩家返回空碰撞箱。
     * - 效果本身不做 tick 逻辑；判定只看持有者自己的 {@code hasEffect}，
     * 原版会把自身效果同步给本机玩家，因此不需要额外广播。
     */
    public static final Holder<MobEffect> DOOR_PASS = register("door_pass",
            new SimpleMobEffect(MobEffectCategory.BENEFICIAL, 0xA9713F));

    /**
     * 同级透视
     * - 正面（BENEFICIAL）效果，白色
     * - 仅作为「客户端渲染标记」：持有该效果的玩家之间，<b>药水等级相同</b>时互相透视
     * （原版发光后处理，描边为纯白框）；等级不同则互相看不见对方的描边。
     * - 客户端实现见 {@code RoleInstinctRegister#peerXrayHighlight}，
     *   等级由 {@code PeerXrayEffectSync} 广播给所有客户端。
     */
    public static final Holder<MobEffect> PEER_XRAY = register("peer_xray",
            new SimpleMobEffect(MobEffectCategory.BENEFICIAL, 0xFFFFFF));

    /**
     * 本能隐匿：效果持续期间，<b>任何</b>人都无法通过本能看到你（没有本能框）。
     *
     * - 正面（BENEFICIAL）效果。
     * - 实现方式与 {@link #BACKWORLD_OUTLINE} 的「杀手无法透视」一致：在直觉高亮的<b>被看侧</b>
     *   直接返回 {@code disallow()}，因此对所有职业（杀手、秉烛人、领袖……）一律生效。
     *   参考 {@code RoleInstinctRegister} 中「小透明」「秉烛人」「怀旧者」的写法。
     * - 该效果需要让<b>所有</b>客户端读到「目标是否处于隐匿状态」，因此由
     *   {@code EffectBroadcastSync} 广播出去（隐藏图标与粒子）。
     */
    public static final Holder<MobEffect> INSTINCT_CONCEAL = register("instinct_conceal",
            new SimpleMobEffect(MobEffectCategory.BENEFICIAL, 0x6E5AC8));

    // ───────────────────────── 地图状态条（饥饿 / 口渴 / 保暖 / 污染）─────────────────────────
    // 每级 1 点：1 级每秒 1 点，2 级每秒 2 点，以此类推（见 MapStatusBarEffect）。

    /** 饥肠辘辘：饥饿状态条每秒 -1（等级越高掉得越快）。 */
    public static final Holder<MobEffect> STARVING = register("starving",
            new MapStatusBarEffect(MobEffectCategory.HARMFUL, 0xC9762B, MapStatusBarType.HUNGER, -1));

    /** 口渴：口渴值每秒 -1（等级越高掉得越快）。 */
    public static final Holder<MobEffect> DEHYDRATION = register("dehydration",
            new MapStatusBarEffect(MobEffectCategory.HARMFUL, 0x3E7BE0, MapStatusBarType.THIRST, -1));

    /** 冰冷：保暖值每秒 -1（等级越高掉得越快）。 */
    public static final Holder<MobEffect> CHILLED = register("chilled",
            new MapStatusBarEffect(MobEffectCategory.HARMFUL, 0x8FD8FF, MapStatusBarType.WARMTH, -1));

    /** 肮脏：污染值每秒 +1（等级越高涨得越快）。 */
    public static final Holder<MobEffect> FILTHY = register("filthy",
            new MapStatusBarEffect(MobEffectCategory.HARMFUL, 0x6E7B3A, MapStatusBarType.POLLUTION, 1));

    /** 饱腹：饥饿状态条每秒 +1（等级越高回得越快）。 */
    public static final Holder<MobEffect> SATIATED = register("satiated",
            new MapStatusBarEffect(MobEffectCategory.BENEFICIAL, 0xFFC65C, MapStatusBarType.HUNGER, 1));

    /** 保湿：口渴值每秒 +1（等级越高回得越快）。 */
    public static final Holder<MobEffect> HYDRATED = register("hydrated",
            new MapStatusBarEffect(MobEffectCategory.BENEFICIAL, 0x5FD8E8, MapStatusBarType.THIRST, 1));

    /** 温暖：保暖值每秒 +1（等级越高回得越快）。 */
    public static final Holder<MobEffect> WARM = register("warm",
            new MapStatusBarEffect(MobEffectCategory.BENEFICIAL, 0xFF8A3C, MapStatusBarType.WARMTH, 1));

    /** 洁净：污染值每秒 -1（等级越高降得越快）。 */
    public static final Holder<MobEffect> CLEANSED = register("cleansed",
            new MapStatusBarEffect(MobEffectCategory.BENEFICIAL, 0xCDEEF7, MapStatusBarType.POLLUTION, -1));

    public static final Holder<MobEffect> WRAITH_DIMENSION = register("wraith_dimension",
            new SimpleMobEffect(MobEffectCategory.NEUTRAL, 0x315B7C));

    public static final Holder<MobEffect> WRAITH_MANIFEST = register("wraith_manifest",
            new SimpleMobEffect(MobEffectCategory.NEUTRAL, 0x8FD6FF));

    /**
     * 脚步消失
     * - 中性效果，灰色
     * - 拥有者的脚步声不会被任何人听到、疾跑粒子不显示（行为见
     * {@code org.agmas.noellesroles.mixin.FootstepVanishMixin} 对
     * {@code playStepSound} /
     * {@code canSpawnSprintParticle} 的拦截）。由 {@code FootstepVanishEffectSync}
     * 广播给所有客户端，
     * 使其它玩家侧运行的拦截也能查到该效果，从而真正做到“别人听不到脚步”。
     */
    public static final Holder<MobEffect> FOOTSTEP_VANISH = register("footstep_vanish",
            new SimpleMobEffect(MobEffectCategory.NEUTRAL, 0x9E9E9E));

    /**
     * san值消耗减缓
     * - 有益效果
     * - 降低 mood 的自然消耗速度
     */
    public static final Holder<MobEffect> MOOD_DRAIN_REDUCTION = register("mood_drain_reduction",
            new SimpleMobEffect(MobEffectCategory.BENEFICIAL, 0x63D5A5));

    /**
     * 无视心情消耗
     * - 有益效果
     * - mood 不再因任务自然下降
     */
    public static final Holder<MobEffect> MOOD_DRAIN_IMMUNITY = register("mood_drain_immunity",
            new SimpleMobEffect(MobEffectCategory.BENEFICIAL, 0x2CC36B));

    /**
     * san值恢复
     * - 有益效果
     * - 持续缓慢恢复 mood
     */
    public static final Holder<MobEffect> MOOD_REGENERATION = register("mood_regeneration",
            new SimpleMobEffect(MobEffectCategory.BENEFICIAL, 0x7AF2D2));

    /**
     * 每级「san值上限提升」效果提供的心情值上限加成。
     */
    public static final float MOOD_MAX_BONUS_PER_LEVEL = 0.5f;

    /**
     * san值上限提升
     * - 有益效果
     * - 每级提升 0.5 点心情值上限
     * - 效果结束恢复原本上限（只改上限，不直接改变当前心情值）
     */
    public static final Holder<MobEffect> MOOD_MAX_BOOST = register("mood_max_boost",
            new SimpleMobEffect(MobEffectCategory.BENEFICIAL, 0x4FC3F7) {
                @Override
                public void onEffectEnded(ServerPlayer player) {
                    var mood = SREPlayerMoodComponent.KEY.get(player);
                    // 效果结束后按恢复后的上限重新夹取当前心情值（只降不升）
                    mood.setMood(mood.getMood());
                }
            });

    /**
     * 无敌
     */
    public static final Holder<MobEffect> INVINCIBLE = register("invincible",
            new SimpleMobEffect(MobEffectCategory.BENEFICIAL, 0x7AF2D2));

    /**
     * 无限体力
     * - 有益效果
     * - 冲刺不消耗体力
     */
    public static final Holder<MobEffect> INFINITE_STAMINA = register("infinite_stamina",
            new SimpleMobEffect(MobEffectCategory.BENEFICIAL, 0xF6C95A));

    /**
     * 体力提升
     * - 有益效果
     * - 提升体力上限
     */
    public static final Holder<MobEffect> STAMINA_BOOST = register("stamina_boost",
            new SimpleMobEffect(MobEffectCategory.BENEFICIAL, 0xE7A945));

    /**
     * 体力恢复效率提升
     * - 有益效果
     * - 增加非冲刺状态下体力回复速度
     */
    public static final Holder<MobEffect> STAMINA_RECOVERY = register("stamina_recovery",
            new SimpleMobEffect(MobEffectCategory.BENEFICIAL, 0xFFD97D));

    /**
     * 低san视觉抗性
     * - 有益效果
     * - 降低低san下后处理视觉干扰（等级越高越强）
     */
    public static final Holder<MobEffect> LOW_SAN_SHADER_RESISTANCE = register("low_san_shader_resistance",
            new SimpleMobEffect(MobEffectCategory.BENEFICIAL, 0xA9D6FF));

    /**
     * 黑白狂暴前奏效果
     * - 有害效果
     * - 全服减速20%+无法打开背包+水墨风shader
     * - 持续60秒
     */

    /**
     * 沉浸式滤镜效果：仙境
     */
    public static final Holder<MobEffect> FAIRYLAND_FILTER = register("fairyland_filter",
            new SimpleMobEffect(MobEffectCategory.BENEFICIAL, 0xB7F7FF));

    /**
     * 沉浸式滤镜效果：后世
     */
    public static final Holder<MobEffect> AFTERLIFE_FILTER = register("afterlife_filter",
            new SimpleMobEffect(MobEffectCategory.NEUTRAL, 0xD7D7D7));

    /**
     * 沉浸式滤镜效果：梦核
     */
    public static final Holder<MobEffect> DREAMCORE_FILTER = register("dreamcore_filter",
            new SimpleMobEffect(MobEffectCategory.NEUTRAL, 0xFFC0F5));

    /**
     * 入梦（更夫的「梆」给予）：拥有者在睡觉时恢复理智并获得迅捷，触发一次后清除。
     * 等级越高，恢复的理智与给予的迅捷等级越高。
     * 触发逻辑见 {@link org.agmas.noellesroles.content.effects.DreamEffectHandler}。
     */
    public static final Holder<MobEffect> ENTER_DREAM = register("enter_dream",
            new SimpleMobEffect(MobEffectCategory.BENEFICIAL, 0x8E7CFF));

    /**
     * 时间透视（更夫敲钟给予）：仅作客户端标记，让拥有者短暂看到游戏时间。
     */
    public static final Holder<MobEffect> TIME_REVEAL = register("time_reveal",
            new SimpleMobEffect(MobEffectCategory.BENEFICIAL, 0xB8C6FF));

    /**
     * 沉浸式滤镜效果：后室
     * 纯视觉：VHS 录像带式后室渲染滤镜（搬运自 MinecraftFoundFootage 的 VHS 后处理），无任何玩法副作用。
     */
    public static final Holder<MobEffect> BACKROOMS_FILTER = register("backrooms_filter",
            new SimpleMobEffect(MobEffectCategory.NEUTRAL, 0xD9C86B));

    /**
     * 风格化滤镜效果：卡通世界（灵动彩色手绘描边 + 柔萌色阶 + 星光点缀，覆盖世界与物品）
     */
    public static final Holder<MobEffect> CARTOON_FILTER = register("cartoon_filter",
            new SimpleMobEffect(MobEffectCategory.NEUTRAL, 0xFF9DE6));

    /**
     * 风格化滤镜效果：古风山水画（青绿矿彩 + 宣纸肌理 + 松烟墨线与流岚）
     */
    public static final Holder<MobEffect> GUOFENG_FILTER = register("guofeng_filter",
            new SimpleMobEffect(MobEffectCategory.NEUTRAL, 0x5EB8A2));

    /**
     * 风格化滤镜效果：黑白水墨画（墨分五色 + 宣纸飞白与湿墨晕染）
     */
    public static final Holder<MobEffect> INK_WASH_FILTER = register("ink_wash_filter",
            new SimpleMobEffect(MobEffectCategory.NEUTRAL, 0xD4D1C8));

    /** 孤灯夜行：纯视觉效果，不改变实际亮度和生物感知。 */
    public static final Holder<MobEffect> LANTERN_NOIR_FILTER = register("lantern_noir_filter",
            new SimpleMobEffect(MobEffectCategory.NEUTRAL, 0xE59A46));

    public static final Holder<MobEffect> QINGXI_RED_SUN = register("qingxi_red_sun",
            new SimpleMobEffect(MobEffectCategory.NEUTRAL, 0xC74332));

    /**
     * 玩家隔离：看不见/听不见其他玩家
     */
    public static final Holder<MobEffect> PLAYER_ISOLATION = register("player_isolation",
            new SimpleMobEffect(MobEffectCategory.HARMFUL, 0x6A5ACD));

    /**
     * 玩家语音隔离：拥有者听不到其他玩家的语音，但游戏音效、音乐与环境声不受影响。
     *
     * <p>只拦截接收端语音，不阻止拥有者说话，也不隐藏玩家模型或名字。
     * 拦截见 {@code org.agmas.noellesroles.voice.NoellesrolesVoiceChatPlugin#shouldBanVoice}。
     */
    public static final Holder<MobEffect> PLAYER_VOICE_ISOLATION = register("player_voice_isolation",
            new SimpleMobEffect(MobEffectCategory.HARMFUL, 0x4FA8D8));

    /**
     * 重金属语音：让 simple voice chat 的说话音色变低沉
     */
    public static final Holder<MobEffect> HEAVY_METAL_VOICE = register("heavy_metal_voice",
            new SimpleMobEffect(MobEffectCategory.NEUTRAL, 0x505050));
    /**
     * 扩音语音：扩大语音传播范围
     */
    public static final Holder<MobEffect> VOICE_RANGE_BOOST = register("voice_range_boost",
            new SimpleMobEffect(MobEffectCategory.BENEFICIAL, 0x8FD3FF));
    /**
     * 大嗓门：扩大语音传播范围（原版幸运的替代效果）
     */
    public static final Holder<MobEffect> LOUD_VOICE = register("loud_voice",
            new SimpleMobEffect(MobEffectCategory.BENEFICIAL, 0xFFD700));
    /**
     * 回响语音：让语音出现回音
     */
    public static final Holder<MobEffect> VOICE_ECHO = register("voice_echo",
            new SimpleMobEffect(MobEffectCategory.NEUTRAL, 0xCBB6FF));
    /**
     * 沉默语音：让其他人听不到说话者的声音
     */
    public static final Holder<MobEffect> VOICE_SILENCE = register("voice_silence",
            new SimpleMobEffect(MobEffectCategory.HARMFUL, 0x808080));
    /**
     * 蜂鸣音效：把说话者的声音替换成跟随语调起伏的纯正弦音（pitch-tracking sine vocoder）。
     * 听不出具体内容，但能感知语调与情绪起伏。客户端处理见
     * {@code org.agmas.noellesroles.voice.client.BeepRobotVoiceClientReceiver}。
     */
    public static final Holder<MobEffect> VOICE_BEEP = register("voice_beep",
            new SimpleMobEffect(MobEffectCategory.NEUTRAL, 0xFFD700));
    /**
     * 机器人音效：环形调制（ring modulation）+ 轻度低通，模拟机器人电子音，但保留可懂度。
     * 客户端处理见
     * {@code org.agmas.noellesroles.voice.client.BeepRobotVoiceClientReceiver}。
     */
    public static final Holder<MobEffect> VOICE_ROBOT = register("voice_robot",
            new SimpleMobEffect(MobEffectCategory.NEUTRAL, 0x00CED1));
    /**
     * 头盔/远处语音：OpenAL 直接低通滤波，让声音变闷、像隔着头盔或很远。
     * 客户端处理见 {@code org.agmas.noellesroles.voice.VoiceExtraEffectsPlugin}。
     */
    public static final Holder<MobEffect> VOICE_HELMET = register("voice_helmet",
            new SimpleMobEffect(MobEffectCategory.NEUTRAL, 0x9E9E9E));
    /**
     * 水下语音：低通 + 降低增益，模拟在水下说话。
     * 客户端处理见 {@code org.agmas.noellesroles.voice.VoiceExtraEffectsPlugin}。
     */
    public static final Holder<MobEffect> VOICE_UNDERWATER = register("voice_underwater",
            new SimpleMobEffect(MobEffectCategory.NEUTRAL, 0x1E90FF));
    /**
     * 混响语音：OpenAL EFX REVERB 效果，让语音带空间回响。
     * 客户端处理见 {@code org.agmas.noellesroles.voice.VoiceExtraEffectsPlugin}。
     */
    public static final Holder<MobEffect> VOICE_REVERB = register("voice_reverb",
            new SimpleMobEffect(MobEffectCategory.NEUTRAL, 0xB0E0E6));
    /**
     * 合成人声 / 自动调音：基频量化到最近半音后用 WSOLA 变调，像电子歌姬/机器人唱歌。
     * 客户端处理见 {@code org.agmas.noellesroles.voice.VoiceExtraEffectsPlugin}。
     */
    public static final Holder<MobEffect> VOICE_SYNTH = register("voice_synth",
            new SimpleMobEffect(MobEffectCategory.NEUTRAL, 0xFF69B4));
    /**
     * 失真语音：tanh 软削波，像电吉他失真/坏掉的收音机。
     * 客户端处理见 {@code org.agmas.noellesroles.voice.VoiceExtraEffectsPlugin}。
     */
    public static final Holder<MobEffect> VOICE_DISTORTION = register("voice_distortion",
            new SimpleMobEffect(MobEffectCategory.NEUTRAL, 0xFF4500));
    /**
     * 合唱语音：延迟线 + LFO 调制，像多个自己同时说话。
     * 客户端处理见 {@code org.agmas.noellesroles.voice.VoiceExtraEffectsPlugin}。
     */
    public static final Holder<MobEffect> VOICE_CHORUS = register("voice_chorus",
            new SimpleMobEffect(MobEffectCategory.NEUTRAL, 0x7FFF00));
    /**
     * 颤音语音：幅度 LFO 调制，声音一抖一抖的。
     * 客户端处理见 {@code org.agmas.noellesroles.voice.VoiceExtraEffectsPlugin}。
     */
    public static final Holder<MobEffect> VOICE_TREMOLO = register("voice_tremolo",
            new SimpleMobEffect(MobEffectCategory.NEUTRAL, 0xFFFF00));
    /**
     * 口吃语音：重复小段音频，像机器人卡碟/结巴。
     * 客户端处理见 {@code org.agmas.noellesroles.voice.VoiceExtraEffectsPlugin}。
     */
    public static final Holder<MobEffect> VOICE_STUTTER = register("voice_stutter",
            new SimpleMobEffect(MobEffectCategory.NEUTRAL, 0xFF00FF));
    /**
     * 倒放语音：分块缓冲后反向播放，像倒放磁带。
     * 客户端处理见 {@code org.agmas.noellesroles.voice.VoiceExtraEffectsPlugin}。
     */
    public static final Holder<MobEffect> VOICE_REVERSE = register("voice_reverse",
            new SimpleMobEffect(MobEffectCategory.NEUTRAL, 0x8A2BE2));
    /**
     * 氦气变声：用 WSOLA 实时升调（pitch shift），像吸了氦气一样尖细。
     * 变调倍率随等级提升（等级越高升得越尖）。
     * 客户端处理见 {@code org.agmas.noellesroles.voice.VoiceExtraEffectsPlugin}。
     */
    public static final Holder<MobEffect> SKIN_MASK = register("skin_masked",
            new SimpleMobEffect(MobEffectCategory.NEUTRAL, 0x5FFF7F));

    public static final Holder<MobEffect> VOICE_HELIUM = register("voice_helium",
            new SimpleMobEffect(MobEffectCategory.NEUTRAL, 0x9FE0FF));
    /**
     * 聊天禁止：拥有此效果的玩家发送的聊天消息不会被任何人看到
     */
    public static final Holder<MobEffect> CHAT_BAN = register("chat_ban",
            new SimpleMobEffect(MobEffectCategory.HARMFUL, 0x666666));
    /**
     * 黑白领域（狂暴前奏）：<b>全场</b>生效的机制效果。
     * <p>
     * 包含移速 -20%、无法打开背包，以及领域内的黑白场景（视野附近的方块替换为黑白混凝土）。
     */
    public static final Holder<MobEffect> MONOKUMA_FRENZY = register("monokuma_frenzy",
            new org.agmas.noellesroles.game.roles.neutral.monokuma.MonokumaFrenzyEffect());

    /**
     * 黑白滤镜（纯视觉）：驱动客户端全屏黑白（水墨）滤镜。
     * <p>
     * 这是<b>通用</b>效果：任何持有它的玩家都会看到黑白画面，客户端只按效果判定，不判断职业。
     * 服务端目前只在黑白触发狂暴前奏时给黑白本人施加，其它玩家不会拿到这个效果。
     */
    public static final Holder<MobEffect> MONOKUMA_INK_FILTER = register("monokuma_ink_filter",
            new SimpleMobEffect(MobEffectCategory.HARMFUL, 0x808080));

    /**
     * 伪装效果
     * - 中性效果
     * - 持续期间客户端会把玩家皮肤替换为预留的伪装皮肤
     * （见 OnGettingPlayerSkin 监听器，皮肤资源位于
     * assets/starrailexpress/textures/entity/disguise/disguise_skin.png）
     */
    public static final Holder<MobEffect> DISGUISE = register("disguise",
            new SimpleMobEffect(MobEffectCategory.NEUTRAL, 0x7B68EE));

    /**
     * 破镜重圆：客户端世界坍缩回溯特效。
     * <ul>
     * <li>生效即视野震颤</li>
     * <li>默认 4 秒后周围方块由外向内向下坍缩，10 秒时完全坍缩；药水更短时会按剩余时间加速崩解</li>
     * <li>效果结束后面块由内向外升起还原</li>
     * </ul>
     * 方块坍缩/还原仅在客户端进行，见 {@code MirrorReunionSceneManager}。
     */
    public static final Holder<MobEffect> MIRROR_REUNION = register("mirror_reunion",
            new SimpleMobEffect(MobEffectCategory.HARMFUL, 0xB8C8D8));

    /**
     * 时间回溯标记：回溯时触发
     */
    public static final Holder<MobEffect> TIME_REWIND_MARK = register("time_rewind_mark",
            new SimpleMobEffect(MobEffectCategory.HARMFUL, 0x8A6BFF));
    /**
     * 时间回溯恍惚：滞时鬼回溯时所有人短暂获得，触发客户端时空滤镜 shader。
     */
    public static final Holder<MobEffect> TIME_REWIND_DAZE = register("time_rewind_daze",
            new SimpleMobEffect(MobEffectCategory.HARMFUL, 0x8A6BFF));

    /**
     * 时停滤镜（纯视觉）：驱动与 {@link #TIME_STOP} 完全相同的客户端灰白滤镜 shader，
     * 但不附带任何时停玩法副作用（不冻结世界/不封控/不静音）。
     * 滞时鬼回溯期间施加给回溯者本人，让其屏幕呈现时停同款滤镜。
     */
    public static final Holder<MobEffect> TIME_STOP_FILTER = register("time_stop_filter",
            new SimpleMobEffect(MobEffectCategory.NEUTRAL, 0xFFFFFF));

    /** 诡域受困者（不含杨间本人）：客户端关闭直觉，服务端禁止远端直觉同步。 */
    public static final Holder<MobEffect> EERIE_DOMAIN = register("eerie_domain",
            new SimpleMobEffect(MobEffectCategory.HARMFUL, 0xA60814));

    public static final Holder<MobEffect> NO_INSTINCT = register("no_instinct",
            new SimpleMobEffect(MobEffectCategory.HARMFUL, 0x6A5ACD));

    public static final Holder<MobEffect> NO_STAMINA = register("no_stamina",
            new SimpleMobEffect(MobEffectCategory.HARMFUL, 0x6A5ACD));
    /**
     * 领域标记（本模组各领域共享同一个效果，以等级区分领域）：
     * - 中性效果，幽紫色
     * - amplifier 0 = 愚者开会（1 级），1 = 咒术师角斗场（2 级），2 = 冒险家游记（3 级），
     *   3 = 祈月者吞月（4 级），4 = 祈月者水中镜（5 级），5 = 轮盘恶魔轮盘决斗（6 级），
     *   6 = 对立双刃竞技场，7 = 鬼眼·杨间的诡域，8 = 新宿决战（9 级）
     * - 规范：一个领域对应一个等级的领域标记药水效果，同等级领域标记药水效果不应当指代多个领域。
     *   0~8 已全部分配，新增领域只能使用 9 及以上未占用等级，禁止复用已有等级。
     * - 拥有此效果的玩家正处于某个领域中，无法被拉入另一个领域；
     * 由各领域在进入时授予对应等级，离场时移除。
     */
    public static final Holder<MobEffect> DOMAIN_MARK = register("domain_mark",
            new DomainMarkEffect());

    /** 愚者开会领域的标记等级（amplifier 0 / 1 级），也是唯一豁免「领域庇护」的等级。 */
    public static final int FOOL_MEETING_MARK_LEVEL = 0;

    /**
     * 领域庇护（摘星者「星之光环」/「庇护强化」授予）：
     * - 有益效果，淡金色
     * - 摘星者授予时默认隐藏药水图标与粒子，避免暴露光环范围
     * - 拥有此效果的玩家无法被拉入除愚者会议（{@link #DOMAIN_MARK} amplifier 0）以外的任何领域。
     * 各领域在拉人前检查 {@link #hasDomainSanctuary(LivingEntity)}；
     * 摘星者死亡后由 {@code StarGathererRoleData} 统一清除。
     */
    public static final Holder<MobEffect> DOMAIN_SANCTUARY = register("domain_sanctuary",
            new SimpleMobEffect(MobEffectCategory.BENEFICIAL, 0xFFE9A8));

    /**
     * 视野迷雾
     * - 有害效果，灰蓝色
     * - 拥有者视野被浓雾笼罩；等级越高雾的距离越远（看得越远）。
     * 1 级（amplifier 0）时雾仅 2 格。雾的渲染见
     * {@code org.agmas.noellesroles.mixin.client.VisionFogMixin}（注入
     * FogRenderer.setupFog）。
     */
    public static final Holder<MobEffect> VISION_FOG = register("vision_fog",
            new SimpleMobEffect(MobEffectCategory.HARMFUL, 0x55667A));

    /**
     * 2D 视角
     * - 中性效果
     * - 客户端固定侧视镜头。amplifier: 0=西边，1=东边，2=北边，3=南边，4=上方（0~3 为 2.5D 俯视侧视）；
     * 5=西平面，6=东平面，7=北平面，8=南平面（与视点同高的纯平面视线，无俯角）。
     * 行为见 {@code TwoDimensionalCameraClientHandle}，最终通过 AdvancedCameraDirector
     * 接管相机。
     * - 拥有该效果时，客户端会渲染指向当前 SAN 任务点的指引箭头（手持钥匙时额外指向自己房门），
     * 见 {@code TwoDimensionalTaskArrowRenderer}。
     */
    public static final Holder<MobEffect> TWO_DIMENSIONAL_CAMERA = register("two_dimensional_camera",
            new SimpleMobEffect(MobEffectCategory.NEUTRAL, 0x87CEFA));

    /**
     * 2D camera distance. Amplifier 0 keeps the legacy distance, each extra level
     * moves farther away.
     */
    public static final Holder<MobEffect> TWO_DIMENSIONAL_CAMERA_DISTANCE = register(
            "two_dimensional_camera_distance",
            new SimpleMobEffect(MobEffectCategory.NEUTRAL, 0xB3E5FC));

    /**
     * 指针视角
     * - 中性效果
     * - 客户端显示鼠标指针，并让玩家朝向指针射线命中的方块/实体。
     */
    public static final Holder<MobEffect> POINTER = register("pointer",
            new SimpleMobEffect(MobEffectCategory.NEUTRAL, 0xFFE082));

    /**
     * 箱庭视野（{@link #TWO_DIMENSIONAL_CAMERA} 的扩展核心）
     * - 中性效果
     * - 客户端以玩家所在位置做泛洪扫描自动构筑「当前房间」的箱庭，并按当前视角
     * 自动切割遮挡面：俯视（2D 效果 amplifier 4，或普通视角低头超过约 45°）时
     * 屋顶整层被隐藏，可直接俯瞰自己的身体；2.5D / 平面侧视（amplifier 0~3 / 5~8）时
     * 面向镜头一侧的墙体被切开。屋顶上的方块与实体一并被剔除 —— 只有玩家自己
     * 走上屋顶（头顶见天，视为 outside）时才恢复完整渲染。
     * 行为见 {@code HakoniwaVisionClientHandle}；区块网格级的方块剔除见
     * {@code mixin/client/hakoniwa} 与 sodium 兼容层 {@code mixin/compat/sodium}。
     */
    public static final Holder<MobEffect> HAKONIWA_VISION = register("hakoniwa_vision",
            new SimpleMobEffect(MobEffectCategory.NEUTRAL, 0x9CCFB8));

    /**
     * 颤抖
     * - 有害效果，暗红色
     * - 拥有者因恐惧而双手发抖：客户端准星/视角会缓慢随机漂移。
     * 漂移逻辑见
     * {@code org.agmas.noellesroles.game.roles.killer.dream.client.DreamClientHandler}
     * （客户端 tick，纯本地视角偏移，不发包）。
     * Dream（Dream）狂暴时被"看到"的玩家会获得此效果。
     */
    public static final Holder<MobEffect> TREMBLE = register("tremble",
            new SimpleMobEffect(MobEffectCategory.HARMFUL, 0x8B1A1A));

    public static final Holder<MobEffect> SUIKA_SMALL = register("suika_small",
            new SimpleMobEffect(MobEffectCategory.BENEFICIAL, 0x8B1A1A));

    /**
     * 文盲
     * - 有害效果，墨褐色
     * - 拥有者客户端绘制的文字约有 20% 会变成乱码（字形替换，布局仍按原文计算）。
     * 行为见 {@code org.agmas.noellesroles.client.IlliterateTextClientHandle}。
     */
    public static final Holder<MobEffect> ILLITERATE = register("illiterate",
            new SimpleMobEffect(MobEffectCategory.HARMFUL, 0x5C4033));

    /**
     * 盲视。客户端视觉行为移植自 Blindness 1.5-streamer 的声音范围 shader，
     * 见 {@code org.agmas.noellesroles.client.BlindnessVisionClientHandle}。
     */
    public static final Holder<MobEffect> BLIND_VISION = register("blind_vision",
            new SimpleMobEffect(MobEffectCategory.HARMFUL, 0x111111));

    /**
     * 耳聋
     * - 有害效果，深灰色
     * - 拥有者客户端听不到任何游戏音效（含 UI/音乐/环境），也无法接收语音。
     * 游戏音效拦截见 {@code org.agmas.noellesroles.client.DeafnessClientHandle} 与
     * {@code mixin/client/general/DeafnessSoundMixin}；语音拦截见
     * {@code NoellesrolesVoiceChatPlugin#shouldBanVoice}。
     */
    public static final Holder<MobEffect> DEAFNESS = register("deafness",
            new SimpleMobEffect(MobEffectCategory.HARMFUL, 0x3A3A3A));

    /**
     * 听觉模糊（轻度耳聋）
     * - 有害效果，灰蓝色
     * - 客户端保留少量音量，并对游戏音效和语音施加低通滤波，模拟听见但难以听清。
     */
    public static final Holder<MobEffect> MUFFLED_HEARING = register("muffled_hearing",
            new SimpleMobEffect(MobEffectCategory.HARMFUL, 0x59636B));

    /**
     * 耳聪：周围声音变得极小，仍能隐约听见，但远弱于正常音量。
     */
    public static final Holder<MobEffect> KEEN_HEARING = register("keen_hearing",
            new SimpleMobEffect(MobEffectCategory.HARMFUL, 0xC8B56A));

    /**
     * 腿瘸。拥有此效果时走路一瘸一拐，幅度随药水等级增加。
     * 移动见 {@code LimpTravelMixin}，第三人称迈腿见 {@code LimpPlayerModelMixin}，
     * 第一人称视角见 {@code LimpCameraMixin}。
     */
    public static final Holder<MobEffect> LIMP = register("limp", new LimpEffect());

    /**
     * 近视：远处模糊，近处相对清晰。shader 见 {@code MyopiaShader}。
     */
    public static final Holder<MobEffect> MYOPIA = register("myopia",
            new SimpleMobEffect(MobEffectCategory.HARMFUL, 0x7A8BA6));

    /**
     * 手疾：持刀/枪时准星轻微抖动，刚抽出时最强，等级提高幅度。
     */
    public static final Holder<MobEffect> HAND_TREMOR = register("hand_tremor",
            new SimpleMobEffect(MobEffectCategory.HARMFUL, 0xC47A4A));

    /**
     * 心灵失聪：mood 永远视为满值，不再自然下降。
     */
    public static final Holder<MobEffect> MENTAL_DEAFNESS = register("mental_deafness",
            new SimpleMobEffect(MobEffectCategory.HARMFUL, 0xB8A4C8));

    /**
     * 人类认知偏差：其他人的皮肤随机替换，名字像低 mood 一样模糊。
     */
    public static final Holder<MobEffect> COGNITIVE_BIAS = register("cognitive_bias",
            new SimpleMobEffect(MobEffectCategory.HARMFUL, 0x9A6BB5));

    /** 惧意：所有人看见自己被注视，皮肤和名牌一起乱，并持续掉理智。 */
    public static final Holder<MobEffect> DREADLORD_DREAD = register("dreadlord_dread",
            new SimpleMobEffect(MobEffectCategory.HARMFUL, 0x2A0830) {
                @Override
                public boolean applyEffectTick(LivingEntity entity, int amplifier) {
                    if (entity instanceof ServerPlayer player && player.tickCount % 20 == 0) {
                        SREPlayerMoodComponent.KEY.get(player).addMood(-0.03F);
                    }
                    return true;
                }

                @Override
                public boolean shouldApplyEffectTickThisTick(int duration, int amplifier) {
                    return true;
                }
            });

    /**
     * 食欲不振：无法食用食物和饮品。
     */
    public static final Holder<MobEffect> LOSS_OF_APPETITE = register("loss_of_appetite",
            new SimpleMobEffect(MobEffectCategory.HARMFUL, 0x6B7A4A));

    /**
     * 肺部缺失：一段时间后窒息而死。默认一级 115 秒（120-5），每级再减 5 秒。
     */
    public static final Holder<MobEffect> MISSING_LUNGS = register("missing_lungs",
            new SimpleMobEffect(MobEffectCategory.HARMFUL, 0x4A6B7A) {
                @Override
                public void onEffectEnded(ServerPlayer livingEntity) {
                    StatusAilmentHandler.onMissingLungsEnded(livingEntity);
                }
            });

    /**
     * 失心症：间歇失去自我，由 Fake Steve 漫走接管，无凝视/伪人特征。
     * 默认间隔 30-45 秒，持续 10-15 秒。
     */
    public static final Holder<MobEffect> APHRENIA = register("aphrenia",
            new SimpleMobEffect(MobEffectCategory.HARMFUL, 0x5C3A6E) {
                @Override
                public void onEffectEnded(ServerPlayer livingEntity) {
                    StatusAilmentHandler.onAphreniaEnded(livingEntity);
                }
            });

    /**
     * 智力下降：间歇无法使用物品。
     */
    public static final Holder<MobEffect> INTELLECT_DROP = register("intellect_drop",
            new SimpleMobEffect(MobEffectCategory.HARMFUL, 0x6E5C3A) {
                @Override
                public void onEffectEnded(ServerPlayer livingEntity) {
                    StatusAilmentHandler.onIntellectEnded(livingEntity);
                }
            });

    /**
     * 运动障碍：移动时有概率摔倒（游泳姿态）。
     */
    public static final Holder<MobEffect> MOTOR_DYSFUNCTION = register("motor_dysfunction",
            new SimpleMobEffect(MobEffectCategory.HARMFUL, 0x7A5A4A));

    /**
     * 胆小鬼：面前有人死亡时施加害怕。
     */
    public static final Holder<MobEffect> COWARD = register("coward",
            new SimpleMobEffect(MobEffectCategory.HARMFUL, 0x6B8E6B));

    /**
     * 害怕：整段效果期间坐下，同时屏幕与玩家模型轻微发抖。
     */
    public static final Holder<MobEffect> FEAR = register("fear",
            new SimpleMobEffect(MobEffectCategory.HARMFUL, 0x4A3C6E));

    /**
     * 暴怒：旁边有人死亡时进入短时爆发（红屏、加速、锁定最近玩家）。
     */
    public static final Holder<MobEffect> RAGE = register("rage",
            new SimpleMobEffect(MobEffectCategory.HARMFUL, 0xC41E1E));

    /**
     * 暴怒爆发：客户端红屏与锁视角标记，持续 2.5 秒。
     */
    public static final Holder<MobEffect> RAGE_SURGE = register("rage_surge",
            new SimpleMobEffect(MobEffectCategory.HARMFUL, 0xFF2020));

    /**
     * 怯懦：旁边有人死亡后一次性失控跑走。
     */
    public static final Holder<MobEffect> COWARDICE = register("cowardice",
            new SimpleMobEffect(MobEffectCategory.HARMFUL, 0x8A7A4A));

    /**
     * 第三人称：视角固定为第三人称背面。
     */
    public static final Holder<MobEffect> THIRD_PERSON = register("third_person",
            new SimpleMobEffect(MobEffectCategory.NEUTRAL, 0x5A8FBF));

    /**
     * 故障：周围方块渲染随机变色。
     */
    public static final Holder<MobEffect> GLITCH = register("glitch",
            new SimpleMobEffect(MobEffectCategory.HARMFUL, 0xE23CFF));

    /**
     * 真实梦境：间歇迷糊后沉浸在客户端幻境，外界躯体躺卧在床或地上。
     */
    public static final Holder<MobEffect> TRUE_DREAM = register("true_dream",
            new SimpleMobEffect(MobEffectCategory.HARMFUL, 0x7B5CFF) {
                @Override
                public void onEffectEnded(ServerPlayer player) {
                    org.agmas.noellesroles.content.effects.TrueDreamManager.onEffectEnded(player);
                }
            });

    /** 视野迷雾：根据效果等级计算雾的可见距离（格）。1 级=2 格，每升 1 级多看 3 格。 */
    public static float getVisionFogDistance(int amplifier) {
        return 2.0f + Math.max(0, amplifier) * 3.0f;
    }

    /**
     * 2D camera distance by potion amplifier. Level I = 28 blocks, +6 blocks per
     * level.
     */
    public static float getTwoDimensionalCameraDistance(int amplifier) {
        return Mth.clamp(2.0f + Math.max(0, amplifier) * 3.0f, 8.0f, 64.0f);
    }

    /**
     * 注册药水效果到注册表
     */

    private static Holder<MobEffect> register(String id, MobEffect statusEffect) {
        return Registry.registerForHolder(BuiltInRegistries.MOB_EFFECT, Noellesroles.id(id), statusEffect);
    }

    private static int getAmplifier(LivingEntity entity, Holder<MobEffect> effect) {
        MobEffectInstance instance = entity.getEffect(effect);
        return instance != null ? instance.getAmplifier() : -1;
    }

    public static boolean hasFullMoodLock(LivingEntity entity) {
        if (entity == null) return false;
        if (entity.hasEffect(MENTAL_DEAFNESS)) return true;
        // 新宿决斗中的五条悟（含继承者）免疫自然流失和主动扣减，返车即解除。
        return entity instanceof Player player && player.hasEffect(DOMAIN_MARK) && ShinjukuDuel.locked(player)
                && SREGameWorldComponent.KEY.get(player.level()).getRole(player) instanceof GojoRole;
    }

    /** 欲望凝视的视线标记；显现期间只做弱化提示，理智扣减由职业按秒结算。 */
    public static final Holder<MobEffect> ROULETTE_DEVIL_DREAD = register("roulette_devil_dread",
            new MobEffect(MobEffectCategory.HARMFUL, 0x15101F) {});

    public static final Holder<MobEffect> DRAGON_BURN = register("dragon_burn",
            new SimpleMobEffect(MobEffectCategory.HARMFUL, 0xFF6A1B, net.minecraft.core.particles.ParticleTypes.FLAME));
    public static final Holder<MobEffect> DRAGON_BLEED = register("dragon_bleed",
            new MobEffect(MobEffectCategory.HARMFUL, 0xAD132C) {});

    /**
     * 无法下车：骑乘任何载具（含警车与原版坐骑）期间无法用潜行键下车。
     * 实际拦截见 {@code org.agmas.noellesroles.mixin.effects.NoDismountPlayerMixin}。
     */
    public static final Holder<MobEffect> NO_DISMOUNT = register("no_dismount",
            new MobEffect(MobEffectCategory.HARMFUL, 0x2F4E9E) {
            });

    public static float getMoodDrainMultiplier(LivingEntity entity) {
        if (hasFullMoodLock(entity) || entity.hasEffect(MOOD_DRAIN_IMMUNITY)) {
            return 0f;
        }
        int amp = getAmplifier(entity, MOOD_DRAIN_REDUCTION);
        return amp < 0 ? 1f : Mth.clamp(1f - 0.3f * (amp + 1), 0f, 1f);
    }

    public static float getMoodRegenPerTick(LivingEntity entity) {
        int amp = getAmplifier(entity, MOOD_REGENERATION);
        if (amp < 0) {
            return 0f;
        }
        return 0.005f * (amp + 1);
    }

    /** 获取「san值上限提升」效果的等级（amplifier，未拥有时为 -1）。 */
    public static int getMoodMaxBonusAmplifier(LivingEntity entity) {
        return getAmplifier(entity, MOOD_MAX_BOOST);
    }

    public static boolean hasInfiniteStamina(LivingEntity entity) {
        if (entity instanceof net.minecraft.world.entity.player.Player player
                && org.agmas.noellesroles.game.modes.breach.BreachMode.controlsMovement(player)) return true;
        if (entity.hasEffect(NO_STAMINA))
            return false;
        return entity.hasEffect(INFINITE_STAMINA);
    }

    public static float getStaminaCapacityMultiplier(LivingEntity entity) {
        int amp = getAmplifier(entity, STAMINA_BOOST);
        if (amp < 0) {
            return 1f;
        }
        return 1f + 0.35f * (amp + 1);
    }

    public static float getStaminaRecoveryMultiplier(LivingEntity entity) {
        int amp = getAmplifier(entity, STAMINA_RECOVERY);
        if (amp < 0) {
            return 1f;
        }
        return 1f + 0.75f * (amp + 1);
    }

    public static float getLowSanShaderResistance(LivingEntity entity) {
        int amp = getAmplifier(entity, LOW_SAN_SHADER_RESISTANCE);
        if (amp < 0) {
            return 0f;
        }
        return Mth.clamp(0.25f * (amp + 1), 0f, 1f);
    }

    public static float getHeavyMetalPitchRatio(LivingEntity entity) {
        int amp = getAmplifier(entity, HEAVY_METAL_VOICE);
        if (amp < 0) {
            return 1f;
        }
        return Mth.clamp(1f - 0.15f * (amp + 1), 0.4f, 1f);
    }

    public static float getVoiceRangeMultiplier(LivingEntity entity) {
        int amp = getAmplifier(entity, VOICE_RANGE_BOOST);
        if (amp < 0) {
            return 1f;
        }
        return 1f + (amp + 1);
    }

    public static int getVoiceEchoCount(LivingEntity entity) {
        int amp = getAmplifier(entity, VOICE_ECHO);
        if (amp < 0) {
            return 0;
        }
        return Mth.clamp(amp + 1, 1, 5);
    }

    /** 头盔/远处语音等级（0 = 无效果，1~5 = amplifier+1）。 */
    public static int getVoiceHelmetLevel(LivingEntity entity) {
        int amp = getAmplifier(entity, VOICE_HELMET);
        return amp < 0 ? 0 : Mth.clamp(amp + 1, 1, 5);
    }

    /** 听觉模糊等级（0 = 无效果，1~5 = amplifier+1）。 */
    public static int getMuffledHearingLevel(LivingEntity entity) {
        int amp = getAmplifier(entity, MUFFLED_HEARING);
        // Potion level I uses the previous level-V strength. Higher potion
        // levels are represented by larger values and continue to stack.
        return amp < 0 ? 0 : amp + 1;
    }

    /** 耳聪等级（0 = 无效果，1+ = amplifier+1）。 */
    public static int getKeenHearingLevel(LivingEntity entity) {
        int amp = getAmplifier(entity, KEEN_HEARING);
        return amp < 0 ? 0 : amp + 1;
    }

    /** 耳聪对周围声音的音量倍率。等级越高越轻，最低约 2%。 */
    public static float getKeenHearingVolumeScale(LivingEntity entity) {
        int level = getKeenHearingLevel(entity);
        if (level <= 0) {
            return 1.0f;
        }
        return Math.max(0.02f, 0.08f / level);
    }

    /** 水下语音等级（0 = 无效果，1~5 = amplifier+1）。 */
    public static int getVoiceUnderwaterLevel(LivingEntity entity) {
        int amp = getAmplifier(entity, VOICE_UNDERWATER);
        return amp < 0 ? 0 : Mth.clamp(amp + 1, 1, 5);
    }

    /** 混响语音等级（0 = 无效果，1~5 = amplifier+1）。 */
    public static int getVoiceReverbLevel(LivingEntity entity) {
        int amp = getAmplifier(entity, VOICE_REVERB);
        return amp < 0 ? 0 : Mth.clamp(amp + 1, 1, 5);
    }

    /** 合成人声等级（0 = 无效果，1~5 = amplifier+1）。 */
    public static int getVoiceSynthLevel(LivingEntity entity) {
        int amp = getAmplifier(entity, VOICE_SYNTH);
        return amp < 0 ? 0 : Mth.clamp(amp + 1, 1, 5);
    }

    /** 失真语音等级（0 = 无效果，1~5 = amplifier+1）。 */
    public static int getVoiceDistortionLevel(LivingEntity entity) {
        int amp = getAmplifier(entity, VOICE_DISTORTION);
        return amp < 0 ? 0 : Mth.clamp(amp + 1, 1, 5);
    }

    /** 合唱语音等级（0 = 无效果，1~5 = amplifier+1）。 */
    public static int getVoiceChorusLevel(LivingEntity entity) {
        int amp = getAmplifier(entity, VOICE_CHORUS);
        return amp < 0 ? 0 : Mth.clamp(amp + 1, 1, 5);
    }

    /** 颤音语音等级（0 = 无效果，1~5 = amplifier+1）。 */
    public static int getVoiceTremoloLevel(LivingEntity entity) {
        int amp = getAmplifier(entity, VOICE_TREMOLO);
        return amp < 0 ? 0 : Mth.clamp(amp + 1, 1, 5);
    }

    /** 口吃语音等级（0 = 无效果，1~5 = amplifier+1）。 */
    public static int getVoiceStutterLevel(LivingEntity entity) {
        int amp = getAmplifier(entity, VOICE_STUTTER);
        return amp < 0 ? 0 : Mth.clamp(amp + 1, 1, 5);
    }

    /** 倒放语音等级（0 = 无效果，1~5 = amplifier+1）。 */
    public static int getVoiceReverseLevel(LivingEntity entity) {
        int amp = getAmplifier(entity, VOICE_REVERSE);
        return amp < 0 ? 0 : Mth.clamp(amp + 1, 1, 5);
    }

    /** 氦气变声等级（0 = 无效果，1~5 = amplifier+1）。 */
    public static int getVoiceHeliumLevel(LivingEntity entity) {
        int amp = getAmplifier(entity, VOICE_HELIUM);
        return amp < 0 ? 0 : Mth.clamp(amp + 1, 1, 5);
    }

    /**
     * 领域标记：返回玩家所处领域的 amplifier 等级（0=愚者开会，1=咒术师角斗场，2=冒险家游记，
     * 3=祈月者吞月，4=祈月者水中镜，5=轮盘恶魔轮盘决斗，6=对立双刃竞技场，7=诡域，8=新宿决战）；不在任何领域返回 -1。
     * 规范：一个领域对应一个等级的领域标记药水效果，同等级领域标记药水效果不应当指代多个领域，
     * 因此本返回值可直接作为领域身份判定，不会有一个等级指向两个领域的情况。
     */
    public static int getDomainMarkLevel(LivingEntity entity) {
        return getAmplifier(entity, DOMAIN_MARK);
    }
    /**
     * 该玩家是否带有「领域庇护」（摘星者光环）。
     * <p>
     * 带有庇护的玩家无法被拉入除愚者会议（领域标记 amplifier 0）以外的任何领域；
     * 各领域在挑人时都调用本方法做前置过滤。
     */
    public static boolean hasDomainSanctuary(LivingEntity entity) {
        return entity != null && entity.hasEffect(DOMAIN_SANCTUARY);
    }

    /**
     * 玩家是否处于领域中。客户端读取同步标记，服务端同时检查实际成员，
     * 覆盖传送后尚未附加标记及死亡后效果被清除的阶段；不能按全局开会状态豁免旁人。
     */
    public static boolean isInAnyDomain(LivingEntity entity) {
        if (entity.hasEffect(DOMAIN_MARK)) return true;
        if (!(entity instanceof ServerPlayer player)) return false;
        var uuid = player.getUUID();
        if (org.agmas.noellesroles.role_data.vigilante.GhostEyeDomain.contains(player)
                || org.agmas.noellesroles.game.roles.shinjuku.ShinjukuDuel.locked(player)
                || WarlockDomainManager.isInDomain(uuid) || PoolerDomainManager.isInDomain(uuid)
                || GroselleJourneyManager.isBanished(uuid)
                || org.agmas.noellesroles.game.roles.neutral.roulette_devil.RouletteDevilSessions.inDuel(uuid)
                || org.agmas.noellesroles.game.roles.neutral.rival_blades.RivalBladesArena.inDomain(uuid)) return true;
        for (ServerPlayer candidate : player.serverLevel().players()) {
            FoolRoleData fool = RoleData.getNullable(FoolRoleData.class, candidate);
            if (fool != null && fool.inMeeting && fool.meetingOriginalPositions.containsKey(uuid)) return true;
        }
        return false;
    }

    /**
     * 项目内统一判断玩家是否处于「里世界」（含未现形冤魂的维度）中。
     *
     * <p>
     * 命中任意一种里世界实现：
     * <ul>
     * <li>怀旧者里世界 / 归途旅人「旧日渡口·末班车」拉入的玩家：{@link #NOSTALGIST_BACKWORLD}</li>
     * <li>布袋鬼里世界（本人与被标记的好人玩家）：{@link #BACKWORLD_OUTLINE} / {@link #OTHERWORLD_AURA}</li>
     * <li>未现形的冤魂：持有冤魂维度标记 {@link #WRAITH_DIMENSION} 且没有现形标记
     * {@link #WRAITH_MANIFEST}（显形后即回到现界，不再命中）</li>
     * </ul>
     * 里世界内的玩家与现界互相隔绝，涉及「能否与现界玩家交互」的判定（如炸弹的递交 / 接收）
     * 应统一走此方法。
     */
    public static boolean isInBackworldOrWraithDimension(LivingEntity entity) {
        return entity.hasEffect(BACKWORLD_OUTLINE)
                || entity.hasEffect(NOSTALGIST_BACKWORLD)
                || entity.hasEffect(OTHERWORLD_AURA)
                || (entity.hasEffect(WRAITH_DIMENSION)
                        && !entity.hasEffect(WRAITH_MANIFEST));
    }

    /**
     * 初始化所有药水效果
     */
    public static boolean pierceDeath = false;

    public static void init() {
        TargetingEvents.ALLOW_GUN_TARGET.register((actor, target) ->
                !(target instanceof LivingEntity living) || !living.hasEffect(GUN_TARGET_IMMUNITY));
        // 技能目标免疫仍拦住一切敌对/影响类技能；唯一例外是领袖的招募（非敌对，且目标职业必须在可招募名单内），
        // 否则轮盘恶魔这类自带技能目标免疫的可招募职业在双端选人阶段就会被过滤掉，领袖永远选不中它。
        TargetingEvents.ALLOW_SKILL_TARGET.register((actor, target) ->
                !(target instanceof LivingEntity living) || !living.hasEffect(SKILL_TARGET_IMMUNITY)
                        || LeaderFollowerEffects.pierceSkillTargetImmunity(actor, target));
        // 客户端传入实体编号的旧枪械协议也不能伪造命中免疫目标。
        ItemGameplayEvents.ALLOW_GUN_FIRE.register((player, targetId) -> {
            var target = player.serverLevel().getEntity(targetId);
            return target == null || TargetingEvents.ALLOW_GUN_TARGET.invoker().allow(player, target);
        });
        StatusAilmentHandler.register();
        DeathReactionHandler.register();
        org.agmas.noellesroles.content.effects.TrueDreamManager.register();
        // 把说话者侧的语音效果（重金属/回响）同步给所有客户端，
        // 否则听者客户端查不到说话者的效果，OpenAL 语音处理无法生效。
        org.agmas.noellesroles.voice.VoiceEffectSync.init();
        // 把伪装效果同步给所有客户端，否则观察者客户端查不到其他玩家的伪装，
        // 导致“伪装只有自己能看到”。
        io.wifi.starrailexpress.content.item.DisguiseEffectSync.init();
        io.wifi.starrailexpress.content.item.TrueSkinEffectSync.init();

        // 把“脚步消失”效果同步给所有客户端，否则其它玩家侧的脚步声/疾跑粒子拦截查不到该效果。
        org.agmas.noellesroles.init.FootstepVanishEffectSync.init();
        // 把怀旧者“里世界标记”效果同步给所有客户端，否则其它客户端查不到怀旧者的里世界状态，
        // 导致手持物品仍显示 / 仍能被杀手透视。
        NostalgistBackworldEffectSync.init();
        BackworldOutlineEffectSync.init();
        // 同级透视 / 本能隐匿同理：这两个效果都要在「别人身上」被客户端读到，
        // 而原版只把玩家自己的 MobEffect 下发给自己，所以必须广播出去（隐藏图标与粒子）。
        EffectBroadcastSync.register(PEER_XRAY);
        EffectBroadcastSync.register(INSTINCT_CONCEAL);
        // 重力颠倒要让玩家在「别人眼中」也倒立渲染，所以同样需要广播（隐藏图标与粒子）。
        EffectBroadcastSync.register(GRAVITY_FLIP);
        EffectBroadcastSync.register(GUN_TARGET_IMMUNITY);
        EffectBroadcastSync.register(SKILL_TARGET_IMMUNITY);
        EffectBroadcastSync.register(NO_COLLIDE);
        EffectBroadcastSync.init();
        WraithDimensionEffectSync.init();
        AllowPlayerDeathWithKiller.EVENT.register((player, killer, deathReason) -> {
            if (pierceDeath) {
                pierceDeath = false;
                return true;
            }
            if (deathReason.equals(GameConstants.DeathReasons.FELL_OUT_OF_TRAIN)) {
                return true;
            }
            if (player.hasEffect(ModEffects.INVINCIBLE)) {
                var gameComponent = SREGameWorldComponent.KEY.get(player.level());
                if (gameComponent.isRole(killer, TMMRoles.LOOSE_END)) {
                    return true;
                }
                return false;
            }
            if (deathReason.equals(Noellesroles.id("bomb_death")))
                return true;
            if (deathReason.equals(GameConstants.DeathReasons.MISSING_LUNGS))
                return true;
            if (player.hasEffect(ModEffects.TAROT_ASSEMBLY)) {
                if (player.position().z >= 19000)
                    return false;
            }
            return true;
        });
    }

    /**
     * 获取一个药水效果的实例
     * 
     * @param holder        药水效果。(ModEffects.xxx/MobEffects.xxx)
     * @param time          持续时间(ticks)。-1永久
     * @param amplifier     等级。0为1级
     * @param ambient       是否为环境效果，比如信标
     * @param showParticles 是否显示粒子
     * @param showIcon      是否显示图标
     * @return
     */
    public static MobEffectInstance of(Holder<MobEffect> holder, int time, int amplifier, boolean ambient,
            boolean showParticles, boolean showIcon) {
        return new MobEffectInstance(new MobEffectInstance(
                holder,
                time, // 持续时间（tick）
                amplifier, // 等级（0 = 速度 I）
                ambient, // ambient（环境效果，如信标）
                showParticles, // showParticles（显示粒子）
                showIcon // showIcon（显示图标）
        ));
    }
}
