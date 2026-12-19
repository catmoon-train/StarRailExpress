package org.agmas.noellesroles.game.modes.breach;

import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import org.agmas.noellesroles.Noellesroles;

import java.util.List;
import static org.agmas.noellesroles.game.modes.breach.SkillStock.Skill.*;

public final class BreachNet {
    /** 仅追加到原有角色缩放后的头部，身体与原版碰撞宽高不再二次缩放。 */
    public static final float HEAD_SCALE = .70f;
    public static final int MAX_HP = 100;
    public static final int PLANT_TICKS = 80, DEFUSE_TICKS = 112, DEFUSE_CHECKPOINT = DEFUSE_TICKS / 2;
    public enum Action { FIRE, RELOAD, AIM, INTERACT, BUY, SELECT, SKILL, DROP, LOCK, BUY_SKILL, SELL_ARMOR, SWING, DROP_GEAR, CHANNEL, SWAP, SELL_GUN, SELL_SKILL, PING, DEPLOY, HOLSTER }
    public enum Phase {
        BUY, LIVE, ARMED, END, DRAFT, WAVE;

        public boolean allowsFollow() { return this == LIVE || this == ARMED || this == WAVE; }
    }
    public static final int WAVE_TICKS = 60, CORE_RADIUS = 40;
    public static double waveRadius(int remaining) {
        return CORE_RADIUS * Math.clamp(1.0 - (double)remaining/WAVE_TICKS, 0, 1);
    }
    public enum Role {
        ENTRY, FOLLOW, INTEL, SENTINEL, SMOKE;
        public final String key = "breach.role." + name().toLowerCase(java.util.Locale.ROOT);
    }
    public enum Agent {
        JETSTREAM(0xff5eeded, Role.ENTRY, DASH, UPDRAFT, TAILWIND),
        ECHO(0xff79adff, Role.INTEL, SCAN, SONAR, JAM),
        FROST(0xffb0eaff, Role.FOLLOW, FREEZE, SHELL, CHILL),
        BLOOM(0xff73edac, Role.FOLLOW, HEAL, SEED, CLEANSE),
        VOLT(0xffffd14f, Role.ENTRY, SPRINT, SLIDE, ARC),
        MIRAGE(0xffbd8bff, Role.SMOKE, DOME, FADE, ECLIPSE),
        ANCHOR(0xffff9869, Role.SENTINEL, PLATE, FORTIFY, REPEL),
        PULSE(0xff90a3ff, Role.INTEL, SILENCE, PING, RESET),
        LATTICE(0xffff85b6, Role.SENTINEL, TRAP, SNARE, THREAD),
        VORTEX(0xffda98ff, Role.SMOKE, CURTAIN, PULL, ORBIT);

        public final int color;
        public final Role role;
        public final List<SkillStock.Skill> skills;
        Agent(int color, Role role, SkillStock.Skill main, SkillStock.Skill first, SkillStock.Skill second) {
            this.role = role;
            this.color = color;
            this.skills = List.of(main, first, second);
        }

        /** 每列同一定位，保持网络枚举序号不变。 */
        public static final List<Agent> DRAFT = List.of(JETSTREAM, FROST, ECHO, ANCHOR, MIRAGE,
                VOLT, BLOOM, PULSE, LATTICE, VORTEX);
    }
    public record Input(Action action, int value) implements CustomPacketPayload {
        // FIRE 的低五位是枪号，高位是这次预测的流水号；不改变其他操作的编码。
        public static Input fire(Arsenal gun, int serial) { return new Input(Action.FIRE, serial << 5 | gun.ordinal()); }
        int weapon() { return value & 31; }
        int serial() { return value >>> 5; }

        public static final Type<Input> ID = new Type<>(Noellesroles.id("breach_input"));
        static final StreamCodec<FriendlyByteBuf, Input> CODEC = StreamCodec.of(
                (b, p) -> { b.writeEnum(p.action); b.writeInt(p.value); },
                b -> new Input(b.readEnum(Action.class), b.readInt()));
        @Override public Type<Input> type() { return ID; }
    }

    public record Update(String event, CompoundTag data) implements CustomPacketPayload {
        public static final Type<Update> ID = new Type<>(Noellesroles.id("breach_update"));
        static final StreamCodec<FriendlyByteBuf, Update> CODEC = StreamCodec.of(
                (b, p) -> { b.writeUtf(p.event); b.writeNbt(p.data); },
                b -> new Update(b.readUtf(), b.readNbt()));
        @Override public Type<Update> type() { return ID; }
    }

    static void send(ServerPlayer player, String event, CompoundTag data) {
        ServerPlayNetworking.send(player, new Update(event, data));
    }
    public record SmokeTarget(int token, double x, double y, double z, float yaw, boolean cancel) implements CustomPacketPayload {
        static final Type<SmokeTarget> ID = new Type<>(Noellesroles.id("breach_smoke_target"));
        static final StreamCodec<FriendlyByteBuf, SmokeTarget> CODEC = StreamCodec.of(
                (b, p) -> b.writeInt(p.token).writeDouble(p.x).writeDouble(p.y).writeDouble(p.z).writeFloat(p.yaw).writeBoolean(p.cancel),
                b -> new SmokeTarget(b.readInt(), b.readDouble(), b.readDouble(), b.readDouble(), b.readFloat(), b.readBoolean()));
        @Override public Type<SmokeTarget> type() { return ID; }
    }

    static void register() {
        PayloadTypeRegistry.playC2S().register(Input.ID, Input.CODEC);
        PayloadTypeRegistry.playC2S().register(SmokeTarget.ID, SmokeTarget.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(SmokeTarget.ID, (target, ctx) -> {
            var match = BreachMode.active(ctx.player().serverLevel());
            if (match != null) match.targetSmoke(ctx.player(), target);
        });
        PayloadTypeRegistry.playS2C().register(Update.ID, Update.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(Input.ID, (input, ctx) -> {
            var match = BreachMode.active(ctx.player().serverLevel());
            if (match != null) match.handle(ctx.player(), input);
        });
    }
}
