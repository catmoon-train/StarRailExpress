package org.agmas.noellesroles.game.motion;

import io.wifi.starrailexpress.api.RoleTeam;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

/** 单向表现事件。只从技能结算成功处调用，不包含目标、角色或技能标识。 */
public record SkillMotion(int actor, int gesture) implements CustomPacketPayload {
    public static final Type<SkillMotion> ID = new Type<>(ResourceLocation.fromNamespaceAndPath("noellesroles", "skill_motion"));
    public static final StreamCodec<FriendlyByteBuf, SkillMotion> CODEC = StreamCodec.ofMember(
            SkillMotion::write, buf -> new SkillMotion(buf.readVarInt(), buf.readUnsignedByte()));

    private void write(FriendlyByteBuf buf) {
        buf.writeVarInt(actor);
        buf.writeByte(gesture);
    }

    @Override public Type<SkillMotion> type() { return ID; }
    public static void register() { PayloadTypeRegistry.playS2C().register(ID, CODEC); }

    /** 旧通知也包含被动死亡、误杀等事件。只接纳已核实在主动技能生效后通知的职业。 */
    public static void legacySuccess(ServerPlayer player) {
        var role = SREGameWorldComponent.KEY.get(player.level()).getRole(player);
        if (role == null) return;
        String id = role.identifier().getPath();
        switch (id) {
            case "clockmaker", "bomber", "the_fool", "musician_phantom", "telegrapher", "singer",
                    "adventurer", "raven", "manipulator", "monitor", "conspirator", "water_ghost" -> play(player, SkillGestures.legacy(id));
            case "swapper" -> playSelf(player, SkillGestures.legacy(id));
            case "candlebearer" -> play(player, Gesture.WARD);
            case "ayayaya" -> play(player, Gesture.OFFER);
        }
    }

    public static void playSelf(ServerPlayer caster, Gesture action) {
        if (action == null || !caster.isAlive() || caster.isSpectator() || caster.isRemoved()) return;
        send(caster, new SkillMotion(caster.getId(), action.ordinal()));
    }

    public static void play(ServerPlayer caster, Gesture action) {
        var role = SREGameWorldComponent.KEY.get(caster.level()).getAllegianceRole(caster);
        if (RoleTeam.NEUTRAL.matches(role) || RoleTeam.isKillerTeamReal(role)) {
            playSelf(caster, action);
        } else {
            playVisible(caster, action);
        }
    }

    public static void playPsychoStart(ServerPlayer caster) {
        playVisible(caster, Gesture.ROAR);
    }

    private static void playVisible(ServerPlayer caster, Gesture action) {
        if (action == null || !caster.isAlive() || caster.isSpectator() || caster.isRemoved()) return;
        var packet = new SkillMotion(caster.getId(), action.ordinal());
        send(caster, packet);
        for (ServerPlayer viewer : PlayerLookup.tracking(caster)) {
            if (viewer != caster && viewer.level() == caster.level() && !caster.isInvisibleTo(viewer)) {
                send(viewer, packet);
            }
        }
    }

    private static void send(ServerPlayer viewer, SkillMotion packet) {
        if (ServerPlayNetworking.canSend(viewer, ID)) ServerPlayNetworking.send(viewer, packet);
    }
}
