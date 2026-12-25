package org.agmas.noellesroles.game.modes.biohazard.network;

import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.game.modes.biohazard.combat.BiohazardCombatService;
import org.agmas.noellesroles.game.modes.biohazard.session.BiohazardSessions;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.List;

public final class BiohazardPayloads {
    private static boolean registered = false;

    private BiohazardPayloads() {}

    public static void register() {
        if (registered) return;
        registered = true;
        PayloadTypeRegistry.playC2S().register(ClawSwing.ID, ClawSwing.CODEC);
        PayloadTypeRegistry.playC2S().register(PickStrain.ID, PickStrain.CODEC);
        PayloadTypeRegistry.playC2S().register(BioGunActionC2SPayload.ID, BioGunActionC2SPayload.CODEC);
        PayloadTypeRegistry.playC2S().register(BioDraftPickC2SPayload.ID, BioDraftPickC2SPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(BioGunShotFxS2CPayload.ID, BioGunShotFxS2CPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(BioReloadStateS2CPayload.ID, BioReloadStateS2CPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(BioHitFeedbackS2CPayload.ID, BioHitFeedbackS2CPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(BioStateSyncS2CPayload.ID, BioStateSyncS2CPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(BioIntroCueS2CPayload.ID, BioIntroCueS2CPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(BioDraftOfferS2CPayload.ID, BioDraftOfferS2CPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(BioZoneMarkerS2CPayload.ID, BioZoneMarkerS2CPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(BioTacticalCueS2CPayload.ID, BioTacticalCueS2CPayload.CODEC);

        ServerPlayNetworking.registerGlobalReceiver(PickStrain.ID, (payload, ctx) -> ctx.server().execute(() -> {
            var session = BiohazardSessions.active(ctx.player().serverLevel());
            if (session != null) session.pickStrain(ctx.player(), payload.id());
        }));
        ServerPlayNetworking.registerGlobalReceiver(ClawSwing.ID, (payload, ctx) ->
                ctx.server().execute(() -> BiohazardCombatService.swingClaw(ctx.player())));
        ServerPlayNetworking.registerGlobalReceiver(BioGunActionC2SPayload.ID, (payload, ctx) ->
                ctx.server().execute(() -> BiohazardCombatService.handleGunAction(ctx.player(), payload)));
        ServerPlayNetworking.registerGlobalReceiver(BioDraftPickC2SPayload.ID, (payload, ctx) ->
                ctx.server().execute(() -> BiohazardSessions.pickDraft(ctx.player(), payload.slotIndex())));
    }

    public record PickStrain(byte id) implements CustomPacketPayload {
        public static final Type<PickStrain> ID = new Type<>(Noellesroles.id("bio_pick_strain"));
        public static final StreamCodec<FriendlyByteBuf, PickStrain> CODEC = StreamCodec.of(
                (buf, p) -> buf.writeByte(p.id()), buf -> new PickStrain(buf.readByte()));
        @Override public Type<PickStrain> type() { return ID; }
    }

    public record ClawSwing() implements CustomPacketPayload {
        public static final Type<ClawSwing> ID = new Type<>(Noellesroles.id("bio_claw_swing"));
        public static final StreamCodec<FriendlyByteBuf, ClawSwing> CODEC = StreamCodec.unit(new ClawSwing());
        @Override public Type<ClawSwing> type() { return ID; }
    }

    public record BioGunActionC2SPayload(byte action, float yaw, float pitch) implements CustomPacketPayload {
        public static final byte ACTION_FIRE = 0;
        public static final byte ACTION_RELOAD = 1;
        public static final byte ACTION_FIRE_ADS = 2;
        public static final Type<BioGunActionC2SPayload> ID = new Type<>(Noellesroles.id("bio_gun_action"));
        public static final StreamCodec<FriendlyByteBuf, BioGunActionC2SPayload> CODEC = StreamCodec.of(
                (buf, p) -> {
                    buf.writeByte(p.action());
                    buf.writeFloat(p.yaw());
                    buf.writeFloat(p.pitch());
                },
                buf -> new BioGunActionC2SPayload(buf.readByte(), buf.readFloat(), buf.readFloat())
        );

        @Override
        public @NotNull Type<? extends CustomPacketPayload> type() {
            return ID;
        }
    }

    public record BioDraftPickC2SPayload(byte slotIndex) implements CustomPacketPayload {
        public static final byte SLOT_REROLL = -1;
        public static final Type<BioDraftPickC2SPayload> ID = new Type<>(Noellesroles.id("bio_draft_pick"));
        public static final StreamCodec<FriendlyByteBuf, BioDraftPickC2SPayload> CODEC = StreamCodec.of(
                (buf, p) -> buf.writeByte(p.slotIndex()),
                buf -> new BioDraftPickC2SPayload(buf.readByte())
        );

        @Override
        public @NotNull Type<? extends CustomPacketPayload> type() {
            return ID;
        }
    }

    public record TraceSegment(float ex, float ey, float ez, byte hitKind) {}

    public record BioGunShotFxS2CPayload(
            int shooterId,
            byte gunOrdinal,
            float sx,
            float sy,
            float sz,
            List<TraceSegment> traces) implements CustomPacketPayload {
        public static final byte HIT_AIR = 0;
        public static final byte HIT_WALL = 1;
        public static final byte HIT_FLESH = 2;
        public static final byte HIT_SHIELD = 3;
        public static final byte HIT_HEADSHOT = 4;
        public static final byte HIT_PLASMA = 5;
        public static final byte HIT_RAIL = 6;

        public static final Type<BioGunShotFxS2CPayload> ID = new Type<>(Noellesroles.id("bio_gun_shot_fx"));
        public static final StreamCodec<FriendlyByteBuf, BioGunShotFxS2CPayload> CODEC = StreamCodec.of(
                (buf, p) -> {
                    buf.writeVarInt(p.shooterId());
                    buf.writeByte(p.gunOrdinal());
                    buf.writeFloat(p.sx());
                    buf.writeFloat(p.sy());
                    buf.writeFloat(p.sz());
                    buf.writeVarInt(p.traces().size());
                    for (TraceSegment t : p.traces()) {
                        buf.writeFloat(t.ex());
                        buf.writeFloat(t.ey());
                        buf.writeFloat(t.ez());
                        buf.writeByte(t.hitKind());
                    }
                },
                buf -> {
                    int shooterId = buf.readVarInt();
                    byte gunOrd = buf.readByte();
                    float sx = buf.readFloat();
                    float sy = buf.readFloat();
                    float sz = buf.readFloat();
                    int n = Math.min(16, Math.max(0, buf.readVarInt()));
                    List<TraceSegment> list = new ArrayList<>(n);
                    for (int i = 0; i < n; i++) {
                        list.add(new TraceSegment(buf.readFloat(), buf.readFloat(), buf.readFloat(), buf.readByte()));
                    }
                    return new BioGunShotFxS2CPayload(shooterId, gunOrd, sx, sy, sz, List.copyOf(list));
                }
        );

        @Override
        public @NotNull Type<? extends CustomPacketPayload> type() {
            return ID;
        }
    }

    public record BioReloadStateS2CPayload(int playerId, byte gunOrdinal, int reloadTicks) implements CustomPacketPayload {
        public static final Type<BioReloadStateS2CPayload> ID = new Type<>(Noellesroles.id("bio_reload_state"));
        public static final StreamCodec<FriendlyByteBuf, BioReloadStateS2CPayload> CODEC = StreamCodec.of(
                (buf, p) -> {
                    buf.writeVarInt(p.playerId());
                    buf.writeByte(p.gunOrdinal());
                    buf.writeVarInt(p.reloadTicks());
                },
                buf -> new BioReloadStateS2CPayload(buf.readVarInt(), buf.readByte(), buf.readVarInt())
        );

        @Override
        public @NotNull Type<? extends CustomPacketPayload> type() {
            return ID;
        }
    }

    public record BioHitFeedbackS2CPayload(
            int targetId,
            float x,
            float y,
            float z,
            int damage,
            int remainingHp,
            int maxHp,
            int remainingShields,
            byte flags) implements CustomPacketPayload {
        public static final byte FLAG_HEADSHOT = 1;
        public static final byte FLAG_SHIELD_BREAK = 2;
        public static final byte FLAG_KILL = 4;
        public static final byte FLAG_PERM_KILL = 8;
        public static final byte FLAG_MELEE = 16;
        public static final byte FLAG_CLAW = 32;

        public static final Type<BioHitFeedbackS2CPayload> ID = new Type<>(Noellesroles.id("bio_hit_feedback"));
        public static final StreamCodec<FriendlyByteBuf, BioHitFeedbackS2CPayload> CODEC = StreamCodec.of(
                (buf, p) -> {
                    buf.writeVarInt(p.targetId());
                    buf.writeFloat(p.x());
                    buf.writeFloat(p.y());
                    buf.writeFloat(p.z());
                    buf.writeVarInt(p.damage());
                    buf.writeVarInt(p.remainingHp());
                    buf.writeVarInt(p.maxHp());
                    buf.writeVarInt(p.remainingShields());
                    buf.writeByte(p.flags());
                },
                buf -> new BioHitFeedbackS2CPayload(
                        buf.readVarInt(),
                        buf.readFloat(), buf.readFloat(), buf.readFloat(),
                        buf.readVarInt(), buf.readVarInt(), buf.readVarInt(), buf.readVarInt(),
                        buf.readByte())
        );

        @Override
        public @NotNull Type<? extends CustomPacketPayload> type() {
            return ID;
        }
    }

    public record HumanContact(int entityId, net.minecraft.core.BlockPos pos, boolean awakened) {}

    public record BioStateSyncS2CPayload(
            boolean active,
            byte phase,
            int aliveHumans,
            int aliveHunters,
            int aliveInfected,
            int rage,
            int draftCharge,
            int pendingOffers,
            byte[] ownedCards,
            byte crisisType,
            int crisisSeconds,
            boolean canAwakenHunter,
            int personalTimerSeconds,
            boolean blackoutPulse,
            int moralePct,
            byte scaleTier, int draftSlots, byte strainId, boolean mother, int strainSeconds, int growthXp,
            int transformationTicks, byte humanSkillId, HumanContact nearestHuman) implements CustomPacketPayload {
        public static final Type<BioStateSyncS2CPayload> ID = new Type<>(Noellesroles.id("bio_state_sync"));
        public static final StreamCodec<FriendlyByteBuf, BioStateSyncS2CPayload> CODEC = StreamCodec.of(
                (buf, p) -> {
                    buf.writeBoolean(p.active());
                    buf.writeByte(p.phase());
                    buf.writeVarInt(p.aliveHumans());
                    buf.writeVarInt(p.aliveHunters());
                    buf.writeVarInt(p.aliveInfected());
                    buf.writeVarInt(p.rage());
                    buf.writeVarInt(p.draftCharge());
                    buf.writeVarInt(p.pendingOffers());
                    byte[] cards = p.ownedCards() == null ? new byte[0] : p.ownedCards();
                    buf.writeVarInt(cards.length);
                    for (byte b : cards) buf.writeByte(b);
                    buf.writeByte(p.crisisType());
                    buf.writeVarInt(p.crisisSeconds());
                    buf.writeBoolean(p.canAwakenHunter());
                    buf.writeVarInt(p.personalTimerSeconds());
                    buf.writeBoolean(p.blackoutPulse());
                    buf.writeVarInt(p.moralePct());
                    buf.writeByte(p.scaleTier());
                    buf.writeVarInt(p.draftSlots());
                    buf.writeByte(p.strainId());
                    buf.writeBoolean(p.mother());
                    buf.writeVarInt(p.strainSeconds());
                    buf.writeVarInt(p.growthXp());
                    buf.writeVarInt(p.transformationTicks());
                    buf.writeByte(p.humanSkillId());
                    HumanContact contact = p.nearestHuman();
                    buf.writeBoolean(contact != null);
                    if (contact != null) {
                        buf.writeVarInt(contact.entityId());
                        buf.writeBlockPos(contact.pos());
                        buf.writeBoolean(contact.awakened());
                    }
                },
                buf -> {
                    boolean active = buf.readBoolean();
                    byte phase = buf.readByte();
                    int humans = buf.readVarInt();
                    int hunters = buf.readVarInt();
                    int infected = buf.readVarInt();
                    int rage = buf.readVarInt();
                    int charge = buf.readVarInt();
                    int pending = buf.readVarInt();
                    int len = Math.min(16, Math.max(0, buf.readVarInt()));
                    byte[] cards = new byte[len];
                    for (int i = 0; i < len; i++) cards[i] = buf.readByte();
                    byte crisisType = buf.readByte();
                    int crisisSec = buf.readVarInt();
                    boolean awaken = buf.readBoolean();
                    int personalSec = buf.readVarInt();
                    boolean pulse = buf.readBoolean();
                    int moralePct = buf.readVarInt();
                    byte scaleTier = buf.readByte();
                    return new BioStateSyncS2CPayload(active, phase, humans, hunters, infected,
                            rage, charge, pending, cards, crisisType, crisisSec, awaken, personalSec, pulse, moralePct, scaleTier,
                            buf.readVarInt(), buf.readByte(), buf.readBoolean(), buf.readVarInt(), buf.readVarInt(),
                            buf.readVarInt(), buf.readByte(), buf.readBoolean()
                                    ? new HumanContact(buf.readVarInt(), buf.readBlockPos(), buf.readBoolean()) : null);
                }
        );

        @Override
        public @NotNull Type<? extends CustomPacketPayload> type() {
            return ID;
        }
    }

    public record BioIntroCueS2CPayload(byte cueKind, int durationTicks) implements CustomPacketPayload {
        public static final byte CUE_OPENING = 0;
        public static final byte CUE_OUTBREAK = 1;
        public static final byte CUE_HUNTER_AWAKEN = 2;
        public static final byte CUE_COMMANDO_AWAKEN = 3;
        public static final byte CUE_ARMOR_HERO_AWAKEN = 4;

        public static final Type<BioIntroCueS2CPayload> ID = new Type<>(Noellesroles.id("bio_intro_cue"));
        public static final StreamCodec<FriendlyByteBuf, BioIntroCueS2CPayload> CODEC = StreamCodec.of(
                (buf, p) -> {
                    buf.writeByte(p.cueKind());
                    buf.writeVarInt(p.durationTicks());
                },
                buf -> new BioIntroCueS2CPayload(buf.readByte(), buf.readVarInt())
        );

        @Override
        public @NotNull Type<? extends CustomPacketPayload> type() {
            return ID;
        }
    }

    public record BioDraftOfferS2CPayload(byte card0, byte card1, byte card2, boolean freeReroll) implements CustomPacketPayload {
        public static final Type<BioDraftOfferS2CPayload> ID = new Type<>(Noellesroles.id("bio_draft_offer"));
        public static final StreamCodec<FriendlyByteBuf, BioDraftOfferS2CPayload> CODEC = StreamCodec.of(
                (buf, p) -> {
                    buf.writeByte(p.card0());
                    buf.writeByte(p.card1());
                    buf.writeByte(p.card2());
                    buf.writeBoolean(p.freeReroll());
                },
                buf -> new BioDraftOfferS2CPayload(buf.readByte(), buf.readByte(), buf.readByte(), buf.readBoolean())
        );

        @Override
        public @NotNull Type<? extends CustomPacketPayload> type() {
            return ID;
        }
    }

    public record ZoneEntry(byte kind, float x, float y, float z, float radius) {
        public static final byte KIND_AIRDROP = 0;
        public static final byte KIND_SPORE = 1;
        public static final byte KIND_TOXIC_WARN = 2;
        public static final byte KIND_TOXIC_ACTIVE = 3;
        public static final byte KIND_DOOR_FATIGUE = 4;
        public static final byte KIND_SUPPLY_CACHE = 5;
    }

    public record BioZoneMarkerS2CPayload(List<ZoneEntry> zones) implements CustomPacketPayload {
        public static final Type<BioZoneMarkerS2CPayload> ID = new Type<>(Noellesroles.id("bio_zone_markers"));
        public static final StreamCodec<FriendlyByteBuf, BioZoneMarkerS2CPayload> CODEC = StreamCodec.of(
                (buf, p) -> {
                    buf.writeVarInt(p.zones().size());
                    for (ZoneEntry z : p.zones()) {
                        buf.writeByte(z.kind());
                        buf.writeFloat(z.x());
                        buf.writeFloat(z.y());
                        buf.writeFloat(z.z());
                        buf.writeFloat(z.radius());
                    }
                },
                buf -> {
                    int n = Math.min(32, Math.max(0, buf.readVarInt()));
                    List<ZoneEntry> list = new ArrayList<>(n);
                    for (int i = 0; i < n; i++) {
                        list.add(new ZoneEntry(buf.readByte(), buf.readFloat(), buf.readFloat(), buf.readFloat(), buf.readFloat()));
                    }
                    return new BioZoneMarkerS2CPayload(List.copyOf(list));
                }
        );

        @Override
        public @NotNull Type<? extends CustomPacketPayload> type() {
            return ID;
        }
    }

    public record BioTacticalCueS2CPayload(
            byte cueKind,
            float x,
            float z,
            int value,
            String actor,
            String target) implements CustomPacketPayload {
        public static final byte KIND_HURT_DIR = 0;
        public static final byte KIND_FEED_INFECT = 1;
        public static final byte KIND_FEED_GUN_KO = 2;
        public static final byte KIND_FEED_EXEC = 3;
        public static final byte KIND_FEED_AWAKEN = 4;
        public static final byte KIND_FEED_EVOLVE = 5;
        public static final byte KIND_FEED_OBJECTIVE = 6;

        public static final Type<BioTacticalCueS2CPayload> ID = new Type<>(Noellesroles.id("bio_tactical_cue"));
        public static final StreamCodec<FriendlyByteBuf, BioTacticalCueS2CPayload> CODEC = StreamCodec.of(
                (buf, p) -> {
                    buf.writeByte(p.cueKind());
                    buf.writeFloat(p.x());
                    buf.writeFloat(p.z());
                    buf.writeVarInt(p.value());
                    buf.writeUtf(p.actor() == null ? "" : p.actor(), 64);
                    buf.writeUtf(p.target() == null ? "" : p.target(), 64);
                },
                buf -> new BioTacticalCueS2CPayload(
                        buf.readByte(),
                        buf.readFloat(),
                        buf.readFloat(),
                        buf.readVarInt(),
                        buf.readUtf(64),
                        buf.readUtf(64))
        );

        @Override
        public @NotNull Type<? extends CustomPacketPayload> type() {
            return ID;
        }
    }
}
