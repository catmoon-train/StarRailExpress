package org.agmas.noellesroles.game.modes.biohazard.role;

import io.wifi.starrailexpress.api.InstinctType;
import io.wifi.starrailexpress.api.RoleSkill;
import org.agmas.noellesroles.game.modes.biohazard.BioStrain;
import org.agmas.noellesroles.game.modes.biohazard.session.BioStrainSkills;
import org.agmas.noellesroles.game.modes.biohazard.session.BioClientStateBridge;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.api.TMMRoles;
import net.minecraft.resources.ResourceLocation;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.game.modes.biohazard.roguelike.BiohazardCardId;
import org.agmas.noellesroles.game.modes.biohazard.session.BiohazardSessions;

public final class BiohazardRoles {
    public static final ResourceLocation BIO_HUMAN_ID = Noellesroles.id("bio_human");
    public static final ResourceLocation BIO_GHOST_HUNTER_ID = Noellesroles.id("bio_ghost_hunter");
    public static final ResourceLocation BIO_INFECTED_ID = Noellesroles.id("bio_infected");
    public static final ResourceLocation BIO_TERMINATOR_ID = Noellesroles.id("bio_terminator");

    public static final SRERole BIO_HUMAN = configure(
            TMMRoles.registerRole(new BioHumanRole(BIO_HUMAN_ID)));
    public static final SRERole BIO_GHOST_HUNTER = configure(
            TMMRoles.registerRole(new BioGhostHunterRole(BIO_GHOST_HUNTER_ID)));
    public static final SRERole BIO_INFECTED = configure(
            TMMRoles.registerRole(new BioInfectedRole(BIO_INFECTED_ID)));
    public static final SRERole BIO_TERMINATOR = configure(
            TMMRoles.registerRole(new BioTerminatorRole(BIO_TERMINATOR_ID)));

    private static boolean skillsRegistered = false;

    private BiohazardRoles() {}

    private static void registerInfected(SRERole role, boolean mother, RoleSkill.Definition... shared) {
        var skills = new java.util.ArrayList<RoleSkill.Definition>();
        for (BioStrain strain : BioStrain.pool(mother)) {
            String id = strain.name().toLowerCase(java.util.Locale.ROOT);
            skills.add(RoleSkill.skill(Noellesroles.id("bio_strain_" + id), "skill.noellesroles.bio_strain." + id,
                            ctx -> BioStrainSkills.cast(ctx.player(), strain))
                    .cooldownSeconds(strain.cooldownSeconds)
                    .showOnHud(true)
                    .visibleWhen(p -> {
                        if (p == null) return false;
                        if (p.level().isClientSide) return BioClientStateBridge.client().strain() == strain;
                        if (!(p instanceof net.minecraft.server.level.ServerPlayer sp)) return false;
                        var session = BiohazardSessions.active(sp.serverLevel());
                        var state = session == null ? null : session.state(sp.getUUID());
                        return state != null && state.strain == strain;
                    }).build());
        }
        java.util.Collections.addAll(skills, shared);
        RoleSkill.register(role, skills.toArray(RoleSkill.Definition[]::new));
    }

    private static SRERole configure(SRERole role) {
        return role
                .setOtherModeRole(true)
                .setDefaultMax(0)
                .setCanBeRandomedByOtherRoles(false)
                .setCanSeeCoin(true)
                .setCanSeeTime(true)
                .setCanUseInstinctAndNightVision(true)
                .setToggledOnInstinctType(InstinctType.OBSERVER_ROLE_COLOR);
    }

    public static void register() {
        if (skillsRegistered) return;
        skillsRegistered = true;

        RoleSkill.register(BIO_HUMAN,
                RoleSkill.skill(Noellesroles.id("bio_awaken_hunter"),
                                "skill.noellesroles.bio_human.awaken",
                                ctx -> {
                                    var session = BiohazardSessions.active(ctx.player().serverLevel());
                                    return session != null && session.tryAwakenGhostHunter(ctx.player());
                                })
                        .cooldownSeconds(2)
                        .showOnHud(true)
                        .visibleWhen(p -> BiohazardSessions.canClientAwakenHunter(p))
                        .build(),
                RoleSkill.skill(Noellesroles.id("bio_stasis_field"),
                                "skill.noellesroles.bio_human.stasis",
                                ctx -> {
                                    var session = BiohazardSessions.active(ctx.player().serverLevel());
                                    return session != null && session.castHumanStasisSkill(ctx.player());
                                })
                        .cooldownSeconds(24)
                        .shifted(true)
                        .showOnHud(true)
                        .visibleWhen(p -> BiohazardSessions.clientHasCard(p, BiohazardCardId.H_CLOCK_STASIS))
                        .build());

        RoleSkill.register(BIO_GHOST_HUNTER,
                RoleSkill.skill(Noellesroles.id("bio_hunter_stasis"),
                                "skill.noellesroles.bio_human.stasis",
                                ctx -> {
                                    var session = BiohazardSessions.active(ctx.player().serverLevel());
                                    return session != null && session.castHumanStasisSkill(ctx.player());
                                })
                        .cooldownSeconds(20)
                        .shifted(true)
                        .showOnHud(true)
                        .visibleWhen(p -> BiohazardSessions.clientHasCard(p, BiohazardCardId.H_CLOCK_STASIS))
                        .build());

        registerInfected(BIO_INFECTED, false,
                RoleSkill.skill(Noellesroles.id("bio_tyrant_surge"),
                                "skill.noellesroles.bio_infected.surge",
                                ctx -> {
                                    var session = BiohazardSessions.active(ctx.player().serverLevel());
                                    return session != null && session.castTyrantSurge(ctx.player());
                                })
                        .cooldownSeconds(16)
                        .showOnHud(true)
                        .visibleWhen(p -> BiohazardSessions.clientIsEvolved(p))
                        .build(),
                RoleSkill.skill(Noellesroles.id("bio_acid_cast"),
                                "skill.noellesroles.bio_infected.acid",
                                ctx -> {
                                    var session = BiohazardSessions.active(ctx.player().serverLevel());
                                    return session != null && session.castAcidSkill(ctx.player());
                                })
                        .cooldownSeconds(18)
                        .showOnHud(true)
                        .visibleWhen(p -> BiohazardSessions.clientHasCard(p, BiohazardCardId.Z_CORROSIVE_ACID))
                        .build(),
                RoleSkill.skill(Noellesroles.id("bio_predator_leap"),
                                "skill.noellesroles.bio_infected.leap",
                                ctx -> {
                                    var session = BiohazardSessions.active(ctx.player().serverLevel());
                                    return session != null && session.castPredatorLeap(ctx.player());
                                })
                        .cooldownSeconds(5)
                        .shifted(true)
                        .showOnHud(true)
                        .build());

        registerInfected(BIO_TERMINATOR, true,
                RoleSkill.skill(Noellesroles.id("bio_shield_overload"),
                                "skill.noellesroles.bio_terminator.overload",
                                ctx -> {
                                    var session = BiohazardSessions.active(ctx.player().serverLevel());
                                    return session != null && session.castTerminatorOverload(ctx.player());
                                })
                        .cooldownSeconds(25)
                        .showOnHud(true)
                        .build(),
                RoleSkill.skill(Noellesroles.id("bio_terminator_acid"),
                                "skill.noellesroles.bio_infected.acid",
                                ctx -> {
                                    var session = BiohazardSessions.active(ctx.player().serverLevel());
                                    return session != null && session.castAcidSkill(ctx.player());
                                })
                        .cooldownSeconds(18)
                        .showOnHud(true)
                        .visibleWhen(p -> BiohazardSessions.clientHasCard(p, BiohazardCardId.Z_CORROSIVE_ACID))
                        .build(),
                RoleSkill.skill(Noellesroles.id("bio_terminator_leap"),
                                "skill.noellesroles.bio_infected.leap",
                                ctx -> {
                                    var session = BiohazardSessions.active(ctx.player().serverLevel());
                                    return session != null && session.castPredatorLeap(ctx.player());
                                })
                        .cooldownSeconds(5)
                        .shifted(true)
                        .showOnHud(true)
                        .build());
    }
}
