package org.agmas.noellesroles.game.modes.biohazard.role;

import java.util.Locale;

/** 生化局内身份，不改变实际职业。序号用于同步，新身份只在末尾追加。 */
public enum BioHumanSkill {
    NOISEMAKER(22),      // NoiseMakerRoleData.useAbility：扩音与正面冲击波
    JADE_GENERAL(18),    // JadeGeneralRoleData.performKick：飞踢、撞墙加时
    LEON(12),            // ModRolesInitialEventRegister.leon_kick：击退、缓慢
    TARTAGLIA(26),       // TartagliaRole：尽灭闪，沿途至多两人
    WRAITH_ASSASSIN(24), // WraithAssassinRoleData.assaultHit：突袭浮空、封印
    ATHLETE(18),         // AthleteRoleData.useAbility：疾跑
    STRIKER(22),         // StrikerRoleData：跑位加速、穿人
    VETERAN(10),         // ModRolesInitialEventRegister.veteran_dash：按移动趋势冲刺
    PHANTOM(24),         // ModRolesInitialEventRegister.phantom_invisibility
    HOAN_MEIRIN(20),     // AbilityHandler.HOAN_MEIRIN：漂浮 II
    FIGHTER(28),         // BoxerRoleData.useAbility：钢筋铁骨改为短时双盾
    NINJA(16),           // NinjaRoleData.useAbility：短时单层格挡
    WIZARD(25),          // WizardRoleData.grantShieldTo：盔甲护身
    SINGER(24),          // SingerRoleData.useAbility：附近队友速度 I
    BARBARIAN(20),       // BarbarianRoleData.useSmokeBreath：近身烟雾致盲
    NAVIGATOR(26),       // NavigatorRole.triggerLostSkill：方向颠倒、黑暗、失明
    DIO(32),             // DIORoleData.tryActivateTimeStop：仅局部停滞
    SPELLBREAKER(25),    // SpellbreakerRoleData.useAbility：范围禁技
    ECHO_LISTENER(18),   // EchoListenerRoleData.useSonicWave：单体禁技、缓慢
    WARLOCK(20),         // WarlockRoleData.tryCurse：隔离、缓慢，心情损失改为虚拟伤害
    ZHANG_ANGEL(20),     // ZhangAngelRoleData.useLightning：随机一种负面效果
    AGENT47(20);         // Agent47Role.useStunSkill：背后击晕

    final int cooldownSeconds;
    final String id;

    BioHumanSkill(int cooldownSeconds) {
        this.cooldownSeconds = cooldownSeconds;
        this.id = name().toLowerCase(Locale.ROOT);
    }

    public String nameKey() {
        return "skill.noellesroles.bio_identity." + id;
    }
}
