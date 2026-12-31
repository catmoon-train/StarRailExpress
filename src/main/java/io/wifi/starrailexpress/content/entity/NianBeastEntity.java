package io.wifi.starrailexpress.content.entity;

import io.wifi.starrailexpress.disguise.EntityDisguise;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.index.TMMEntities;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;

import java.util.Objects;

/** 年兽伪装的外观载体。移动、生命和技能都属于玩家，不向世界添加生物。 */
public final class NianBeastEntity extends PathfinderMob {
    private static final String ACTION = "NianAction";
    private static final String START = "NianStart";
    private static final String FROM = "NianFrom";
    private static final String FROM_TICK = "NianFromTick";
    private static final String SKIN = "NianSkin";
    private Skin skin = Skin.CLASSIC;
    private String action = "idle";
    private String previous = "idle";
    private long startedAt;
    private int previousTick;
    private float hurtStrength = 1;

    /** 仅供客户端渲染替身，不写入伪装动作或存档。 */
    public float hurtStrength() { return hurtStrength; }
    public void setHurtStrength(float strength) { hurtStrength = strength; }

    public NianBeastEntity(EntityType<? extends NianBeastEntity> type, Level level) {
        super(type, level);
    }

    public enum Skin {
        CLASSIC("classic"), BACKVOICE("backvoice");

        public final String id;

        Skin(String id) { this.id = id; }

        /** 伪装投影会省略与裸实体相同的默认值，旧存档和未知皮肤也显示经典。 */
        public static Skin read(CompoundTag tag) {
            return tag != null && BACKVOICE.id.equals(tag.getString(SKIN)) ? BACKVOICE : CLASSIC;
        }

        /** 首次伪装直接带上预选外观，经典仍沿用裸实体，不继承旧动作或显形状态。 */
        CompoundTag initialTag() {
            return this == CLASSIC ? null : withSkin(null);
        }

        CompoundTag withSkin(CompoundTag old) {
            // 伪装状态里的 NBT 是共享实例，换肤不能改动旧状态或重置动作时钟。
            CompoundTag tag = old == null ? new CompoundTag() : old.copy();
            tag.putString(SKIN, id);
            return tag;
        }

        static CompoundTag withReveal(CompoundTag old, boolean revealed) {
            CompoundTag tag = old == null ? new CompoundTag() : old.copy();
            if (revealed) tag.putBoolean("Glowing", true);
            else tag.remove("Glowing");
            return tag;
        }

        static CompoundTag nextAction(CompoundTag old, String action, long now) {
            CompoundTag tag = read(old).withSkin(null);
            if (old != null && old.getBoolean("Glowing")) tag.putBoolean("Glowing", true);
            tag.putString(ACTION, action);
            tag.putLong(START, now);
            // 伪装切换时会重建渲染实体，只保留被打断的上一段动作，不复制整份历史。
            if (old != null && old.contains(START) && old.contains(ACTION) && !"idle".equals(old.getString(ACTION))) {
                long elapsed = now - old.getLong(START);
                if (elapsed >= 0 && elapsed <= 40) {
                    tag.putString(FROM, old.getString(ACTION));
                    tag.putInt(FROM_TICK, (int) elapsed);
                }
            }
            return tag;
        }
    }

    public static boolean disguise(ServerPlayer player) {
        return disguise(player, Skin.CLASSIC);
    }

    public static boolean disguise(ServerPlayer player, Skin skin) {
        CompoundTag initial = skin.initialTag();
        if (EntityDisguise.disguiseKeepEyeHeight(player, TMMEntities.NIAN_BEAST, initial, 0)) return true;
        var state = EntityDisguise.get(player);
        return state.type() == TMMEntities.NIAN_BEAST && Objects.equals(state.nbt(), initial);
    }

    public static boolean setSkin(ServerPlayer player, Skin skin) {
        var state = EntityDisguise.get(player);
        if (state.type() != TMMEntities.NIAN_BEAST) return false;
        return Skin.read(state.nbt()) == skin || EntityDisguise.disguiseKeepEyeHeight(
                player, TMMEntities.NIAN_BEAST, skin.withSkin(state.nbt()), 0);
    }

    /** 只让伪装替身发光，不把局内显形写进玩家存档，也不覆盖玩家原有发光。 */
    public static void setRevealed(ServerPlayer player, boolean revealed) {
        var state = EntityDisguise.get(player);
        if (state.type() != TMMEntities.NIAN_BEAST) return;
        EntityDisguise.disguiseKeepEyeHeight(player, TMMEntities.NIAN_BEAST, Skin.withReveal(state.nbt(), revealed), 0);
    }

    public static boolean isRevealed(Player player) {
        var state = EntityDisguise.get(player);
        return state.type() == TMMEntities.NIAN_BEAST && state.nbt() != null && state.nbt().getBoolean("Glowing");
    }

    /** 仅在动作切换时同步，后来加入的观察者也从本局时钟的正确位置播放。 */
    public static void animate(ServerPlayer player, String action) {
        var state = EntityDisguise.get(player);
        if (state.type() != TMMEntities.NIAN_BEAST) return;
        long now = GameUtils.getTicksFromGameStart(player.level());
        EntityDisguise.disguiseKeepEyeHeight(player, TMMEntities.NIAN_BEAST, Skin.nextAction(state.nbt(), action, now), 0);
    }

    public boolean isBackvoice() {
        return skin == Skin.BACKVOICE;
    }

    /** 渲染替身切换动作时不应让玩家的步态从零重新开始。 */
    public void followStride(Player player) {
        walkAnimation.position = player.walkAnimation.position();
        walkAnimation.speed = player.walkAnimation.speed();
        walkAnimation.speedOld = player.walkAnimation.speed(0);
        setSharedFlag(6, hasGlowingTag() || player.isCurrentlyGlowing());
    }

    public String previousAction() {
        return previous;
    }

    public int previousTick() {
        return previousTick;
    }

    public String action() {
        return action;
    }

    public long startedAt() {
        return startedAt;
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putString(SKIN, skin.id);
        tag.putString(ACTION, action);
        tag.putLong(START, startedAt);
        tag.putString(FROM, previous);
        tag.putInt(FROM_TICK, previousTick);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        skin = Skin.read(tag);
        action = tag.contains(ACTION) ? tag.getString(ACTION) : "idle";
        startedAt = tag.getLong(START);
        previous = tag.contains(FROM) ? tag.getString(FROM) : "idle";
        previousTick = tag.getInt(FROM_TICK);
    }
}
