package org.agmas.noellesroles.game.roles.shinjuku;

import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.Noellesroles;

import java.util.UUID;

/** 客户端仅传动作意图，目标、坐标、读条和命中均在服务端计算。 */
public final class ShinjukuNet {
    private ShinjukuNet() {}
    public static final int PRESS = 0, RELEASE = 1, BLOCK = 2, UNBLOCK = 3, DASH = 4, CANCEL = 5;
    public static final int HEALTH = 270;
    public static final int BRAKE = 65;
    public static final int ARENA_RADIUS = 85;
    public static final int REBIRTH_TICKS = 35 * 20;
    public static final int AFTERSHOCK_FLAG = 16;
    public static final int INTRO_POSE = 23, EXECUTE = 24, FALL = 25;
    public static final int OPENING_TICKS = 76, EXECUTION_TICKS = 54, FINISH_HIT = 30;
    public static final double STAGE_X = 2.65;
    public static final int END = 0, INTRO = 30, REMATCH = 31, REBIRTH = 32, INHERIT = 33,
            CLASH = 34, BREAK = 35, IMPACT = 36, BURST = 37, MERGE = 38, ARROW = 39,
            GUIDE = 40, COLLAPSE = 41, STOP_GUIDE = 42, REBORN = 43, GATHER = 44,
            BLOCKED = 45, DEFLECT = 46, HEAVY_HIT = 47, CUT_HIT = 48, BLUE_END = 49,
            RED_END = 50, PURPLE_END = 51, FIRE_END = 52, TRAIN_CUT = 53, TRAIN_RED = 54,
            CHARGED_BLUE = 55, CHARGED_RED = 56, CHARGED_PURPLE = 57, PURPLE_NOVA = 58,
            WIN_RED = 59, WIN_BLUE = 60, STOP_WATCH = 62, SWING = 63, PURSUIT = 64;

    /** 冲刺借用输入包的槽位字节携带九宫格方向，不接受任意速度或世界坐标。 */
    public static int direction(boolean forward, boolean back, boolean left, boolean right) {
        return 12 + 3 * Boolean.compare(forward, back) + Boolean.compare(right, left);
    }

    public record Input(int round, int action, int slot) implements CustomPacketPayload {
        public static final Type<Input> ID = new Type<>(Noellesroles.id("shinjuku_input"));
        static final StreamCodec<RegistryFriendlyByteBuf, Input> CODEC = StreamCodec.ofMember(
                (p, b) -> b.writeVarInt(p.round).writeByte(p.action).writeByte(p.slot),
                b -> new Input(b.readVarInt(), b.readUnsignedByte(), b.readUnsignedByte()));
        @Override public Type<Input> type() { return ID; }
    }

    public record Actor(int id, boolean sukuna, boolean evolved, int adaptation, int pose, int age,
                        int hp, int energy, int held, int charge, int need, int counter, int dashes, int flags,
                        int[] cooldowns) {
        void write(RegistryFriendlyByteBuf b) {
            b.writeVarInt(id); b.writeBoolean(sukuna); b.writeBoolean(evolved);
            b.writeByte(adaptation); b.writeByte(pose); b.writeVarInt(age);
            b.writeVarInt(hp); b.writeVarInt(energy); b.writeByte(held); b.writeVarInt(charge);
            b.writeVarInt(need); b.writeByte(counter); b.writeByte(dashes); b.writeByte(flags);
            for (int i = 0; i < 6; i++) b.writeVarInt(cooldowns[i]);
        }
        static Actor read(RegistryFriendlyByteBuf b) {
            return new Actor(b.readVarInt(), b.readBoolean(), b.readBoolean(), b.readUnsignedByte(),
                    b.readByte(), b.readVarInt(), b.readVarInt(), b.readVarInt(), b.readByte(), b.readVarInt(),
                    b.readVarInt(), b.readUnsignedByte(), b.readByte(), b.readUnsignedByte(),
                    new int[]{b.readVarInt(), b.readVarInt(), b.readVarInt(), b.readVarInt(), b.readVarInt(), b.readVarInt()});
        }
    }

    public record State(int round, int time, int phase, int owner, int remaining, int pressure, double share,
                        Vec3 center, Vec3 axis, double radius, double safe, Actor red, Actor blue) implements CustomPacketPayload {
        public static final Type<State> ID = new Type<>(Noellesroles.id("shinjuku_state"));
        static final StreamCodec<RegistryFriendlyByteBuf, State> CODEC = StreamCodec.ofMember(State::write, State::read);
        public boolean opening() { return red.pose() == INTRO_POSE && time < 0; }
        public boolean finishing() { return red.pose() == EXECUTE || blue.pose() == EXECUTE; }
        public Actor winner() { return red.pose() == EXECUTE ? red : blue; }

        public Actor actor(int id) {
            return red.id() == id ? red : blue.id() == id ? blue : null;
        }

        void write(RegistryFriendlyByteBuf b) {
            b.writeVarInt(round); b.writeInt(time); b.writeByte(phase); b.writeByte(owner);
            b.writeVarInt(remaining); b.writeByte(pressure); b.writeDouble(share);
            b.writeVec3(center); b.writeVec3(axis); b.writeFloat((float)radius); b.writeFloat((float)safe);
            red.write(b); blue.write(b);
        }
        static State read(RegistryFriendlyByteBuf b) {
            return new State(b.readVarInt(), b.readInt(), b.readByte(), b.readByte(), b.readVarInt(),
                    b.readByte(), b.readDouble(), b.readVec3(), b.readVec3(), b.readFloat(), b.readFloat(),
                    Actor.read(b), Actor.read(b));
        }
        @Override public Type<State> type() { return ID; }
    }

    /** 一次动作只发一个描述包，客户端按起止位置和时长生成全部光效。 */
    public record Fx(int kind, int actor, Vec3 from, Vec3 to, int ticks) implements CustomPacketPayload {
        public static final Type<Fx> ID = new Type<>(Noellesroles.id("shinjuku_fx"));
        static final StreamCodec<RegistryFriendlyByteBuf, Fx> CODEC = StreamCodec.ofMember((p, b) -> {
            b.writeByte(p.kind); b.writeVarInt(p.actor); b.writeVec3(p.from); b.writeVec3(p.to); b.writeVarInt(p.ticks);
        }, b -> new Fx(b.readUnsignedByte(), b.readVarInt(), b.readVec3(), b.readVec3(), b.readVarInt()));
        @Override public Type<Fx> type() { return ID; }
    }

    /** 观战帧自带本人的机位和演员绑定，不依赖一次性的 WATCH 消息或客户端实体加载顺序。 */
    public record View(int angle, UUID redPlayer, UUID bluePlayer, State state) implements CustomPacketPayload {
        public static final Type<View> ID = new Type<>(Noellesroles.id("shinjuku_view"));
        static final StreamCodec<RegistryFriendlyByteBuf, View> CODEC = StreamCodec.ofMember((view, b) -> {
            b.writeByte(view.angle); b.writeUUID(view.redPlayer); b.writeUUID(view.bluePlayer);
            view.state.write(b);
        }, b -> new View(b.readUnsignedByte(), b.readUUID(), b.readUUID(), State.read(b)));

        public Actor actor(UUID player) {
            // 重连后实体编号可能改变，不能用旧编号覆盖另一名玩家的外观。
            if (redPlayer.equals(player)) return state.red();
            return bluePlayer.equals(player) ? state.blue() : null;
        }

        @Override public Type<View> type() { return ID; }
    }

    static void register() {
        PayloadTypeRegistry.playC2S().register(Input.ID, Input.CODEC);
        PayloadTypeRegistry.playS2C().register(State.ID, State.CODEC);
        PayloadTypeRegistry.playS2C().register(View.ID, View.CODEC);
        PayloadTypeRegistry.playS2C().register(Fx.ID, Fx.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(Input.ID, (msg, ctx) -> ShinjukuDuel.input(ctx.player(), msg));
    }
}
