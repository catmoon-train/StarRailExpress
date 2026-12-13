package org.agmas.noellesroles.game.modes.biohazard.roguelike;

import org.agmas.noellesroles.game.modes.biohazard.BioFaction;

public enum BiohazardCardId {
    // 人类阵营 (14)
    H_ENGINEER_PROTOCOL("h_engineer_protocol", BioFaction.HUMAN, Rarity.COMMON, BiohazardSynergy.FORTRESS, 100, 0xFF4ECDC4),
    H_PLAGUE_ANTISERUM("h_plague_antiserum", BioFaction.HUMAN, Rarity.COMMON, BiohazardSynergy.FORTRESS, 100, 0xFF7AE582),
    H_ACCOUNTANT_DIVIDEND("h_accountant_dividend", BioFaction.HUMAN, Rarity.COMMON, BiohazardSynergy.EXECUTION, 100, 0xFFFFD166),
    H_SCAVENGER_BOUNTY("h_scavenger_bounty", BioFaction.HUMAN, Rarity.COMMON, BiohazardSynergy.FORTRESS, 95, 0xFF5CE1E6),

    H_SHERIFF_SILVER_CORE("h_sheriff_silver_core", BioFaction.HUMAN, Rarity.RARE, BiohazardSynergy.BALLISTIC, 65, 0xFF6EC6FF),
    H_TRAPPER_TRIPWIRE("h_trapper_tripwire", BioFaction.HUMAN, Rarity.RARE, BiohazardSynergy.FORTRESS, 65, 0xFF9E7BFF),
    H_BARTENDER_MIXOLOGY("h_bartender_mixology", BioFaction.HUMAN, Rarity.RARE, BiohazardSynergy.FORTRESS, 65, 0xFFFF9F43),
    H_GUNSMITH_OVERCLOCK("h_gunsmith_overclock", BioFaction.HUMAN, Rarity.RARE, BiohazardSynergy.BALLISTIC, 65, 0xFF48CAE4),
    H_CRYO_ROUNDS("h_cryo_rounds", BioFaction.HUMAN, Rarity.RARE, BiohazardSynergy.BALLISTIC, 65, 0xFF90E0EF),
    H_ADRENALINE_STIM("h_adrenaline_stim", BioFaction.HUMAN, Rarity.RARE, BiohazardSynergy.EXECUTION, 65, 0xFFFFB703),

    H_CLOCK_STASIS("h_clock_stasis", BioFaction.HUMAN, Rarity.LEGENDARY, BiohazardSynergy.EXECUTION, 35, 0xFFFFB703),
    H_EXECUTIONER_TRIGGER("h_executioner_trigger", BioFaction.HUMAN, Rarity.LEGENDARY, BiohazardSynergy.BALLISTIC, 35, 0xFFFF595E),
    H_BLADE_MASTER("h_blade_master", BioFaction.HUMAN, Rarity.LEGENDARY, BiohazardSynergy.EXECUTION, 35, 0xFF00F5D4),
    H_RAILGUN_CAPACITOR("h_railgun_capacitor", BioFaction.HUMAN, Rarity.LEGENDARY, BiohazardSynergy.BALLISTIC, 35, 0xFF00BBF9),

    // 感染者阵营 (14)
    Z_BREAKER_BEAST("z_breaker_beast", BioFaction.INFECTED, Rarity.COMMON, BiohazardSynergy.MUTATION, 100, 0xFFFF6B6B),
    Z_THICK_CARAPACE("z_thick_carapace", BioFaction.INFECTED, Rarity.COMMON, BiohazardSynergy.MUTATION, 100, 0xFF95D5B2),
    Z_BLOOD_HOUND("z_blood_hound", BioFaction.INFECTED, Rarity.COMMON, BiohazardSynergy.SWARM, 100, 0xFFF4A261),
    Z_PARASITIC_LEECH("z_parasitic_leech", BioFaction.INFECTED, Rarity.COMMON, BiohazardSynergy.MUTATION, 95, 0xFFFF4D6D),

    Z_NON_NEWTONIAN("z_non_newtonian", BioFaction.INFECTED, Rarity.RARE, BiohazardSynergy.SWARM, 65, 0xFF9B5DE5),
    Z_UNDEAD_SPORE("z_undead_spore", BioFaction.INFECTED, Rarity.RARE, BiohazardSynergy.SWARM, 65, 0xFF43AA8B),
    Z_PHANTOM_STALK("z_phantom_stalk", BioFaction.INFECTED, Rarity.RARE, BiohazardSynergy.STALKER, 65, 0xFF7209B7),
    Z_LEAPING_PREDATOR("z_leaping_predator", BioFaction.INFECTED, Rarity.RARE, BiohazardSynergy.STALKER, 65, 0xFFC77DFF),
    Z_EMP_SCREECH("z_emp_screech", BioFaction.INFECTED, Rarity.RARE, BiohazardSynergy.SWARM, 65, 0xFFFF85A1),

    Z_CORROSIVE_ACID("z_corrosive_acid", BioFaction.INFECTED, Rarity.LEGENDARY, BiohazardSynergy.STALKER, 35, 0xFF80ED99),
    Z_IMMORTAL_COCOON("z_immortal_cocoon", BioFaction.INFECTED, Rarity.LEGENDARY, BiohazardSynergy.MUTATION, 35, 0xFFE63946),
    Z_CRIMSON_AURA("z_crimson_aura", BioFaction.INFECTED, Rarity.LEGENDARY, BiohazardSynergy.SWARM, 35, 0xFFFF006E),
    Z_SPLIT_MITOSIS("z_split_mitosis", BioFaction.INFECTED, Rarity.LEGENDARY, BiohazardSynergy.SWARM, 35, 0xFFFF595E),
    Z_JUGGERNAUT_RAM("z_juggernaut_ram", BioFaction.INFECTED, Rarity.LEGENDARY, BiohazardSynergy.MUTATION, 35, 0xFFE07A5F),

    // 网络同步使用序号，新卡只追加。
    H_FIELD_RESEARCH("h_field_research", BioFaction.HUMAN, Rarity.COMMON, BiohazardSynergy.FORTRESS, 95, 0xFF5CE1E6),
    H_SMOKE_ESCAPE("h_smoke_escape", BioFaction.HUMAN, Rarity.RARE, BiohazardSynergy.EXECUTION, 65, 0xFFB7B9E8),
    Z_SPRING_TENDON("z_spring_tendon", BioFaction.INFECTED, Rarity.COMMON, BiohazardSynergy.STALKER, 95, 0xFFA8E36C),
    Z_BREACH_FEAST("z_breach_feast", BioFaction.INFECTED, Rarity.RARE, BiohazardSynergy.MUTATION, 65, 0xFFEA6262);

    public enum Rarity {
        COMMON(0xFFD8DEE9),
        RARE(0xFFB48EAD),
        LEGENDARY(0xFFEBCB8B);

        public final int accentColor;

        Rarity(int accentColor) {
            this.accentColor = accentColor;
        }
    }

    public final String id;
    public final BioFaction faction;
    public final Rarity rarity;
    public final BiohazardSynergy synergy;
    public final int weight;
    public final int badgeColor;

    BiohazardCardId(String id, BioFaction faction, Rarity rarity, BiohazardSynergy synergy, int weight, int badgeColor) {
        this.id = id;
        this.faction = faction;
        this.rarity = rarity;
        this.synergy = synergy;
        this.weight = weight;
        this.badgeColor = badgeColor;
    }

    public String nameKey() {
        return "biohazard.card." + id + ".name";
    }

    public String descKey() {
        return "biohazard.card." + id + ".desc";
    }

    public String linkKey() {
        return "biohazard.card." + id + ".link";
    }

    public static BiohazardCardId byOrdinal(int ordinal) {
        BiohazardCardId[] values = values();
        if (ordinal < 0 || ordinal >= values.length) {
            return H_ENGINEER_PROTOCOL;
        }
        return values[ordinal];
    }
}
