package org.agmas.noellesroles.game.roles.neutral.rival_blades;

import io.wifi.starrailexpress.game.GameUtils;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;
import org.jetbrains.annotations.Nullable;

/**
 * 「对立双刀」纯规则与数值计算工具（零服务端依赖，便于单元测试）。
 */
public final class RivalBladesRules {
    private RivalBladesRules() {
    }

    /** 开局两分钟保护期：不会因脱战而扣血（120s = 2400 ticks）。 */
    public static final long GRACE_TICKS = 2400L;
    /** 连续脱战 30s 开始惩罚。 */
    public static final int OUT_OF_COMBAT_TRIGGER_TICKS = 600;
    /** 脱战惩罚间隔：每 10s 结算一次。 */
    public static final int OUT_OF_COMBAT_INTERVAL_TICKS = 200;
    /** 脱战每次惩罚：40 点虚拟伤害。 */
    public static final int OUT_OF_COMBAT_DAMAGE = 40;
    /** 最近一次交锋后 15s 内视作「处于战斗中」，累计战斗时长解锁道具。 */
    public static final long COMBAT_ENGAGE_WINDOW_TICKS = 300L;

    /** 对战经过时间解锁各阶战斗技能（单位：ticks）。 */
    public static final long TIER_DODGE_TICKS = 800L;         // 0:40 闪避
    public static final long TIER_ATTACK_SPEED_TICKS = 1600L; // 1:20 疾刃（攻速提升）
    public static final long TIER_SHORT_STAGGER_TICKS = 2400L;// 2:00 铁心（更短僵直）
    public static final long TIER_HEAVY_STRIKE_TICKS = 3200L; // 2:40 破阵重击
    public static final long TIER_OVERDRIVE_TICKS = 4200L;    // 3:30 剑意巅峰

    /** 累计有效战斗时间发放战术道具（单位：ticks）。 */
    public static final int ITEM_SLIME_TICKS = 400;       // 20s 粘液弹
    public static final int ITEM_INCENDIARY_TICKS = 900;  // 45s 燃烧弹
    public static final int ITEM_GRENADE_TICKS = 1500;    // 75s 手雷
    public static final int ITEM_GUN_TICKS = 2100;        // 105s 枪
    /** 四样全部发齐后，每隔 45s 补给一件当前缺失的战术道具。 */
    public static final int ITEM_REPLENISH_INTERVAL_TICKS = 900;
    /** 切换左轮手枪到主手时强制施加的冷却（0.3s = 6 ticks），防止切枪瞬狙。 */
    public static final int SWAP_GUN_COOLDOWN_TICKS = 6;
    /**
     * 当左轮剩余冷却不超过此值时，切枪同样会把冷却重设为 {@link #SWAP_GUN_COOLDOWN_TICKS}，
     * 避免「卡着冷却尾巴切枪」白嫖一次开火。
     */
    public static final int SWAP_GUN_RESET_THRESHOLD_TICKS = 6;

    /** 拼刀 AB 角力参数。 */
    public static final int CLASH_DURATION_TICKS = 50;
    public static final int CLASH_COOLDOWN_TICKS = 160;
    public static final int CLASH_WIN_DAMAGE = 14;
    public static final int CLASH_STAGGER_TICKS = 24;

    /** 击败宿敌后「角争」技能参数。 */
    public static final int JIAO_ZHENG_GLOW_TICKS = 100;
    public static final int JIAO_ZHENG_COOLDOWN_SECONDS = 45;

    /** 选择杀手阵营的初始金币。 */
    public static final int KILLER_INITIAL_COINS = 150;

    /** 抉择杀手阵营后，每击杀一名玩家获得的击杀赏金。 */
    public static final int KILLER_KILL_REWARD_COINS = 100;

    /** 白板长刀每击杀一名玩家后进入的原版物品冷却（30 秒 = 600 ticks）。 */
    public static final int BLANK_LONGBLADE_KILL_COOLDOWN_TICKS = 30 * 20;

    /** 开局仅有 1 名对立双刀时，等待 5s 视为宿敌不存在。 */
    public static final int SOLO_GRACE_TICKS = 100;

    /** 双刀专属主题色。 */
    public static final int COLOR_CRIMSON = 0xFF3344;
    public static final int COLOR_AZURE = 0x3399FF;
    public static final int COLOR_GOLD = 0xFFD166;

    /**
     * 溢出护盾穿透伤害计算结果。
     *
     * @param newHp            结算后剩余虚拟血量（0 表示死亡）
     * @param shieldsBroken    本次总共击碎的护盾层数
     * @param remainingShields 结算后剩余护盾层数
     * @param died             是否因为护盾耗尽且虚拟血量归零而死亡
     */
    public record OverflowResult(int newHp, int shieldsBroken, int remainingShields, boolean died) {
    }

    /**
     * 对立双刀虚拟血量与护盾的溢出结算算法：
     * <ul>
     * <li>若伤害未清空当前虚拟血量：直接扣除虚拟血量；</li>
     * <li>若伤害清空虚拟血量：破除 1 层护盾并将虚拟血量回满（{@code maxHp}），
     * 若仍有溢出伤害则继续扣除回满后的血量，并可连续破除后续护盾；</li>
     * <li>无盾可破且虚拟血量归零时判定死亡。</li>
     * </ul>
     */
    public static OverflowResult resolveOverflowDamage(
            int currentHp, int maxHp, int currentShields, int damage) {
        int clampedMax = Math.max(1, maxHp);
        int hp = Math.max(0, Math.min(currentHp, clampedMax));
        int shields = Math.max(0, currentShields);
        if (damage <= 0) {
            return new OverflowResult(hp, 0, shields, false);
        }
        if (damage < hp) {
            return new OverflowResult(hp - damage, 0, shields, false);
        }
        int overflow = damage - hp;
        int broken = 0;
        while (true) {
            if (shields > 0) {
                shields--;
                broken++;
                if (overflow == 0) {
                    return new OverflowResult(clampedMax, broken, shields, false);
                }
                if (overflow < clampedMax) {
                    return new OverflowResult(clampedMax - overflow, broken, shields, false);
                }
                overflow -= clampedMax;
            } else {
                return new OverflowResult(0, broken, 0, true);
            }
        }
    }

    /**
     * 判断当前 tick 是否应当触发一次脱战惩罚伤害。
     * 开局前 2 分钟内（{@code duelElapsedTicks < GRACE_TICKS}）不会触发。
     */
    public static boolean shouldApplyDecay(long duelElapsedTicks, int outOfCombatTicks) {
        if (duelElapsedTicks < GRACE_TICKS) {
            return false;
        }
        if (outOfCombatTicks < OUT_OF_COMBAT_TRIGGER_TICKS) {
            return false;
        }
        return (outOfCombatTicks - OUT_OF_COMBAT_TRIGGER_TICKS) % OUT_OF_COMBAT_INTERVAL_TICKS == 0;
    }

    /** 该玩家当前是否正处于对立双刃对决中（角色与阶段判断，便于服务端复用）。 */
    public static boolean isDueling(@Nullable Player player) {
        return RivalBladesRole.isDueling(player);
    }

    /**
     * 对决期间不会因为击杀平民而被没收武器：此时枪械目标只可能是宿敌，
     * 枪械冷却完全由切枪规则接管。
     */
    public static boolean keepsGunAfterShooting(@Nullable Player player) {
        return isDueling(player);
    }

    /**
     * 交接棒式随机抽取：粘液弹与燃烧弹轮流占据奖励序列的前两个槽位。
     *
     * @param incumbent 本局此前已经出现过的那一种；{@code null} 表示两种都还没出现，此时由随机决定
     * @param random    世界随机源
     * @return {@code true} 表示粘液弹占据首槽，{@code false} 表示燃烧弹占据首槽
     */
    public static boolean rollSlimeFirst(@Nullable Boolean incumbent, RandomSource random) {
        if (incumbent == null) {
            return random.nextBoolean();
        }
        return !incumbent;
    }
    /** 累计战斗时长达到任意道具门槛后，即可开始循环补给（含粘液弹 / 燃烧弹）。 */
    public static boolean tacticalCycleUnlocked(int combatActiveTicks) {
        return combatActiveTicks >= Math.min(ITEM_SLIME_TICKS, ITEM_INCENDIARY_TICKS);
    }

    /**
     * 切换左轮手枪到主手时需要强制重设的冷却；返回 {@code 0} 表示无需干预。
     *
     * @param remainingCooldownTicks 当前左轮剩余冷却（0 表示不在冷却中）
     */
    public static int swapGunCooldownToApply(int remainingCooldownTicks) {
        if (remainingCooldownTicks > SWAP_GUN_RESET_THRESHOLD_TICKS) {
            return 0;
        }
        return SWAP_GUN_COOLDOWN_TICKS;
    }


    /**
     * 对立双刃初始护盾数量曲线：
     * 少人局给予更高倍率（约 2.4x），多人局平滑回落至约 1.6x+，始终高于 1.5x 倍率。
     */
    public static int initialShields(int startingPlayerCount) {
        int n = Math.max(1, startingPlayerCount);
        double multiplier = 1.60D + 0.80D * Math.exp(-Math.max(0, n - 4) / 10.0D);
        int shields = (int) Math.round(n * multiplier);
        return Math.max(shields, (int) Math.floor(n * 1.5D) + 1);
    }

    /** 每层护盾折算的虚拟血量。护盾只增加上限，不再作为独立吸收层。 */
    public static final int VIRTUAL_HP_PER_SHIELD = 10;

    /** 额外虚拟血量能够兑现的最大护盾层数：超过这一层数不再叠加，血上限的增长到此为止。 */
    public static final int MAX_VIRTUAL_HP_SHIELDS = 10;

    /** 把护盾层数折算成「额外虚拟血量上限」，并做上限保护。 */
    public static int bonusVirtualHealthForShields(int shields) {
        int layers = Math.max(0, Math.min(shields, MAX_VIRTUAL_HP_SHIELDS));
        return layers * VIRTUAL_HP_PER_SHIELD;
    }

    /** 额外虚拟血量上限的封顶值。 */
    public static int maxBonusVirtualHealth() {
        return MAX_VIRTUAL_HP_SHIELDS * VIRTUAL_HP_PER_SHIELD;
    }

    /**
     * 根据当前虚拟血量反推仍保留的护盾层数。
     * 基础虚拟血量不计入护盾，避免满血或残血时凭空增加护盾层数。
     */
    public static int shieldLayersForVirtualHealth(int currentHealth, int baseHealth) {
        int extra = Math.max(0, currentHealth - Math.max(0, baseHealth));
        return Math.min(MAX_VIRTUAL_HP_SHIELDS, Math.ceilDiv(extra, VIRTUAL_HP_PER_SHIELD));
    }

    public static final int COMBO_WINDOW_TICKS = 60;

    /** 重击准备窗口（按下技能后必须在此时间内命中宿敌）。 */
    public static final int HEAVY_READY_WINDOW_TICKS = 60;

    public static int unlockTierForTicks(long duelElapsedTicks) {
        int tier = 0;
        if (duelElapsedTicks >= TIER_DODGE_TICKS) tier = 1;
        if (duelElapsedTicks >= TIER_ATTACK_SPEED_TICKS) tier = 2;
        if (duelElapsedTicks >= TIER_SHORT_STAGGER_TICKS) tier = 3;
        if (duelElapsedTicks >= TIER_HEAVY_STRIKE_TICKS) tier = 4;
        if (duelElapsedTicks >= TIER_OVERDRIVE_TICKS) tier = 5;
        return tier;
    }

    /** 根据解锁阶位缩短自身受到的僵直时间。 */
    public static int scaledStaggerTicks(int baseTicks, int tier) {
        if (baseTicks <= 0) {
            return 0;
        }
        if (tier >= 5) {
            return Math.max(1, Math.round(baseTicks * 0.35F));
        }
        if (tier >= 3) {
            return Math.max(1, Math.round(baseTicks * 0.50F));
        }
        return baseTicks;
    }

    /** 根据解锁阶位返回额外的攻击速度加成倍率。 */
    public static double attackSpeedBonusForTier(int tier) {
        if (tier >= 5) {
            return 0.50D;
        }
        if (tier >= 2) {
            return 0.35D;
        }
        return 0.0D;
    }

    /** 判断本局最终结算是否为「独立中立获胜」（选择中立阵营的胜者随之共同获胜）。 */
    public static boolean isIndependentNeutralVictory(
            @Nullable GameUtils.WinStatus status, @Nullable String customWinnerId) {
        if (status == null) {
            return false;
        }
        return switch (status) {
            case NIAN_SHOU, GAMBLER, RECORDER, LOOSE_END, LOVERS -> true;
            case CUSTOM, CUSTOM_COMPONENT -> customWinnerId != null && !customWinnerId.isBlank();
            case KILLERS -> "infected".equals(customWinnerId);
            default -> false;
        };
    }
}
