package org.agmas.noellesroles.game.modes.biohazard.cinematic;

import io.wifi.starrailexpress.cca.AreasWorldComponent;
import io.wifi.starrailexpress.network.PacketTracker;
import io.wifi.starrailexpress.util.ParticleFx;
import net.exmo.sre.camera.AdvancedCameraNode;
import net.exmo.sre.camera.AdvancedCameraPayload;
import net.exmo.sre.camera.AdvancedCameraSequence;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.game.modes.biohazard.BiohazardRules;
import org.agmas.noellesroles.game.modes.biohazard.network.BiohazardPayloads;

import java.util.ArrayList;
import java.util.List;

public final class BiohazardIntroService {
    public static final ResourceLocation FX_OUTBREAK_PILLAR = Noellesroles.id("bio_outbreak_pillar");
    public static final ResourceLocation FX_HUNTER_WAVE = Noellesroles.id("bio_hunter_wave");
    public static final ResourceLocation FX_STASIS_RING = Noellesroles.id("bio_stasis_ring");
    public static final ResourceLocation FX_COCOON_HELIX = Noellesroles.id("bio_cocoon_helix");
    public static final ResourceLocation FX_CLAW_ARC = Noellesroles.id("bio_claw_arc");
    public static final ResourceLocation FX_SHOCK_WAVE = Noellesroles.id("bio_shock_wave");
    public static final ResourceLocation FX_ACID_SPLASH = Noellesroles.id("bio_acid_splash");
    public static final ResourceLocation FX_PLASMA_ARC = Noellesroles.id("bio_plasma_arc");
    public static final ResourceLocation FX_FROST_BURST = Noellesroles.id("bio_frost_burst");
    public static final ResourceLocation FX_SONIC_SCREECH = Noellesroles.id("bio_sonic_screech");
    public static final ResourceLocation FX_EXECUTION_FINISHER = Noellesroles.id("bio_execution_finisher");

    private BiohazardIntroService() {}

    public static void sendOpeningIntro(ServerLevel level, List<ServerPlayer> players) {
        AreasWorldComponent areas = AreasWorldComponent.KEY.get(level);
        AABB box = areas.getPlayArea();
        Vec3 center = box != null
                ? new Vec3((box.minX + box.maxX) * 0.5D, Math.min(box.maxY, box.minY + 18.0D), (box.minZ + box.maxZ) * 0.5D)
                : Vec3.ZERO;
        Vec3 spawnFocus = areas.getRoomPositions().values().stream().findFirst()
                .map(v -> v.add(0.0D, 1.4D, 0.0D))
                .orElse(center);

        for (ServerPlayer player : players) {
            AdvancedCameraSequence seq = buildOpeningSequence(player, center, spawnFocus);
            PacketTracker.sendToClient(player, AdvancedCameraPayload.play(seq.toJson()));
            ServerPlayNetworking.send(player, new BiohazardPayloads.BioIntroCueS2CPayload(
                    BiohazardPayloads.BioIntroCueS2CPayload.CUE_OPENING, BiohazardRules.INTRO_TICKS));
        }
    }

    public static void sendTerminatorAwakening(ServerLevel level, ServerPlayer terminator, List<ServerPlayer> allPlayers) {
        Vec3 origin = terminator.position();
        ParticleFx.sendCustom(level, FX_OUTBREAK_PILLAR, origin, 50, 2.8F, 1.0F);
        // 仅向终结者本人推送 1 秒环绕觉醒镜头，不打断人类跑图逃生
        AdvancedCameraSequence selfSeq = buildTerminatorSelfSequence(terminator);
        PacketTracker.sendToClient(terminator, AdvancedCameraPayload.play(selfSeq.toJson()));
        for (ServerPlayer p : allPlayers) {
            ServerPlayNetworking.send(p, new BiohazardPayloads.BioIntroCueS2CPayload(
                    BiohazardPayloads.BioIntroCueS2CPayload.CUE_OUTBREAK, 70));
        }
    }

    public static void sendHunterAwakening(ServerLevel level, ServerPlayer hunter, List<ServerPlayer> allPlayers) {
        sendHunterAwakening(level, hunter, allPlayers, false);
    }

    public static void sendHunterAwakening(ServerLevel level, ServerPlayer hunter, List<ServerPlayer> allPlayers, boolean commando) {
        ParticleFx.sendCustom(level, FX_HUNTER_WAVE, hunter.position(), 40, 3.2F, 1.0F);
        byte cue = commando
                ? BiohazardPayloads.BioIntroCueS2CPayload.CUE_COMMANDO_AWAKEN
                : BiohazardPayloads.BioIntroCueS2CPayload.CUE_HUNTER_AWAKEN;
        for (ServerPlayer p : allPlayers) {
            ServerPlayNetworking.send(p, new BiohazardPayloads.BioIntroCueS2CPayload(cue, 60));
        }
    }

    public static void sendArmorHeroAwakening(ServerLevel level, ServerPlayer hero, List<ServerPlayer> allPlayers) {
        ParticleFx.sendCustom(level, FX_HUNTER_WAVE, hero.position(), 55, 4.0F, 1.0F);
        for (ServerPlayer p : allPlayers) {
            ServerPlayNetworking.send(p, new BiohazardPayloads.BioIntroCueS2CPayload(
                    BiohazardPayloads.BioIntroCueS2CPayload.CUE_ARMOR_HERO_AWAKEN, 75));
        }
    }

    private static AdvancedCameraSequence buildOpeningSequence(ServerPlayer player, Vec3 center, Vec3 spawnFocus) {
        List<AdvancedCameraNode> nodes = new ArrayList<>();
        Vec3 overview = center.add(28.0D, 22.0D, 28.0D);
        nodes.add(new AdvancedCameraNode(20, 15, overview, center, null, null, 74.0F));
        Vec3 corridorCam = spawnFocus.add(-8.5D, 4.5D, 8.5D);
        nodes.add(new AdvancedCameraNode(25, 10, corridorCam, spawnFocus, null, null, 62.0F));
        Vec3 eye = player.getEyePosition(1.0F);
        nodes.add(new AdvancedCameraNode(30, 0, eye, null, player.getYRot(), player.getXRot(), 0.0F));
        return new AdvancedCameraSequence(nodes, true, true, false);
    }

    private static AdvancedCameraSequence buildTerminatorSelfSequence(ServerPlayer player) {
        Vec3 pos = player.position().add(0.0D, 1.1D, 0.0D);
        double rad = Math.toRadians(player.getYRot());
        Vec3 front = new Vec3(-Math.sin(rad), 0.0D, Math.cos(rad));
        Vec3 side = new Vec3(front.z, 0.0D, -front.x);
        List<AdvancedCameraNode> nodes = new ArrayList<>();
        nodes.add(new AdvancedCameraNode(6, 6, pos.add(front.scale(2.8D)).add(side.scale(1.2D)).add(0.0D, 0.7D, 0.0D),
                pos, null, null, 58.0F));
        Vec3 eye = player.getEyePosition(1.0F);
        nodes.add(new AdvancedCameraNode(8, 0, eye, null, player.getYRot(), player.getXRot(), 0.0F));
        return new AdvancedCameraSequence(nodes, false, true, false);
    }
}
