package io.wifi.starrailexpress.game.modes.funny.nianshou;

import io.wifi.StarRailExpressID;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

import java.util.Objects;
import java.util.UUID;

import static io.wifi.starrailexpress.game.modes.funny.nianshou.NianGunState.*;
import static io.wifi.starrailexpress.game.modes.funny.nianshou.NianShouKit.text;

/** 每局每名讨伐者独享。只有服务端状态决定战斗属性，物品组件只用于同步展示。 */
public final class NianGun {
    public static final int MAX_AMMO = 12;
    private static final int AMMO_PER_PICKUP = 4;
    private static boolean registered;
    private final NianGunDamage damage;
    private NianGunState state = INITIAL;
    private int ammo;

    public NianGun() { this(NianGunDamage.DEFAULT); }

    public NianGun(NianGunDamage damage) {
        this.damage = Objects.requireNonNull(damage);
    }

    NianGunDamage damageLevels() { return damage; }
    public int damage() { return stat(CHAMBER, state.chamber(), damage); }
    public int cooldown() { return stat(FUSE, state.fuse()); }
    public int range() { return stat(BARREL, state.barrel()); }
    public int ammo() { return ammo; }
    public boolean canCollect() { return ammo < MAX_AMMO || state.canCollect(); }

    NianGunState state() { return state; }

    boolean collect() {
        if (!canCollect()) return false;
        ammo = Math.min(MAX_AMMO, ammo + AMMO_PER_PICKUP);
        state = state.collect();
        return true;
    }

    boolean fire() {
        if (ammo == 0) return false;
        ammo--;
        return true;
    }

    /** 由本局通过技能和冷却判定后调用。只扣主手这把枪的弹药，不从物品读取余量。 */
    public boolean fire(ServerPlayer player) {
        var stack = player.getMainHandItem();
        var round = SRENianShouGameMode.currentRound(player.serverLevel());
        if (round == null || !NianShouKit.ownsGun(stack, player.getUUID(), round.roundId) || !fire()) return false;
        NianShouKit.syncGun(player, stack, this);
        return true;
    }

    boolean upgrade(int module, int revision) {
        NianGunState next = state.upgrade(module, revision);
        if (next == state) return false;
        state = next;
        return true;
    }

    public boolean collect(ServerPlayer player) {
        if (!canCollect()) return false;
        var round = SRENianShouGameMode.currentRound(player.serverLevel());
        if (round == null) return false;
        var stack = NianShouKit.findGun(player, round.roundId);
        int before = ammo;
        boolean material = state.canCollect();
        if (stack.isEmpty() || !collect()) return false;
        NianShouKit.syncGun(player, stack, this);
        var notice = ammo == before ? text("gun.collect_material", state.materials())
                : material ? text("gun.collect", ammo - before, ammo, MAX_AMMO, state.materials())
                : text("gun.collect_ammo", ammo - before, ammo, MAX_AMMO);
        player.displayClientMessage(notice, true);
        return true;
    }

    public void open(ServerPlayer player, UUID roundId) {
        var stack = player.getMainHandItem();
        if (!NianShouKit.ownsGun(stack, player.getUUID(), roundId)) return;
        NianShouKit.syncGun(player, stack, this);
        ServerPlayNetworking.send(player, new Panel(roundId, Signal.OPEN));
    }

    public static void register() {
        if (registered) return;
        registered = true;
        PayloadTypeRegistry.playS2C().register(Panel.TYPE, Panel.CODEC);
        PayloadTypeRegistry.playC2S().register(Upgrade.TYPE, Upgrade.CODEC);
        PayloadTypeRegistry.playC2S().register(Bash.TYPE, Bash.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(Bash.TYPE, (request, context) -> {
            var sender = context.player();
            var round = SRENianShouGameMode.currentRound(sender.serverLevel());
            if (round != null) round.bash(sender, request.roundId());
        });
        ServerPlayNetworking.registerGlobalReceiver(Upgrade.TYPE, (request, context) -> {
            var sender = context.player();
            var round = SRENianShouGameMode.currentRound(sender.serverLevel());
            var gun = round == null ? null : round.openGun(sender, request.roundId());
            if (gun == null) {
                ServerPlayNetworking.send(sender, new Panel(request.roundId(), Signal.CLOSE));
                return;
            }
            boolean applied = gun.upgrade(request.module(), request.revision());
            // 先同步枪栈，再解锁面板。拒绝过期请求时也回送当前值，绝不重复扣款。
            NianShouKit.syncGun(sender, sender.getMainHandItem(), gun);
            ServerPlayNetworking.send(sender, new Panel(request.roundId(), applied ? Signal.APPLIED : Signal.REJECTED));
        });
    }

    public enum Signal { OPEN, APPLIED, REJECTED, CLOSE }

    /** 不重复传送等级和余额；改装界面和技能条都读取同步后的同一份组件。 */
    public record Panel(UUID roundId, Signal signal) implements CustomPacketPayload {
        public static final Type<Panel> TYPE = new Type<>(
                ResourceLocation.fromNamespaceAndPath(StarRailExpressID.MOD_ID, "nian_gun_panel"));
        static final StreamCodec<RegistryFriendlyByteBuf, Panel> CODEC = StreamCodec.of(
                (buf, packet) -> {
                    buf.writeUUID(packet.roundId);
                    buf.writeEnum(packet.signal);
                }, buf -> new Panel(buf.readUUID(), buf.readEnum(Signal.class)));

        @Override public Type<Panel> type() { return TYPE; }
    }

    /** 只传递枪托短击意图，目标、伤害和冷却均由服务端判定。 */
    public record Bash(UUID roundId) implements CustomPacketPayload {
        public static final Type<Bash> TYPE = new Type<>(
                ResourceLocation.fromNamespaceAndPath(StarRailExpressID.MOD_ID, "nian_gun_bash"));
        static final StreamCodec<RegistryFriendlyByteBuf, Bash> CODEC = StreamCodec.composite(
                UUIDUtil.STREAM_CODEC, Bash::roundId, Bash::new);

        @Override public Type<Bash> type() { return TYPE; }
    }

    public record Upgrade(UUID roundId, int module, int revision) implements CustomPacketPayload {
        public static final Type<Upgrade> TYPE = new Type<>(
                ResourceLocation.fromNamespaceAndPath(StarRailExpressID.MOD_ID, "nian_gun_upgrade"));
        static final StreamCodec<RegistryFriendlyByteBuf, Upgrade> CODEC = StreamCodec.composite(
                UUIDUtil.STREAM_CODEC, Upgrade::roundId, ByteBufCodecs.VAR_INT, Upgrade::module,
                ByteBufCodecs.VAR_INT, Upgrade::revision, Upgrade::new);

        @Override public Type<Upgrade> type() { return TYPE; }
    }
}
