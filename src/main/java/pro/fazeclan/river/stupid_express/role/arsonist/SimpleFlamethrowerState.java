package pro.fazeclan.river.stupid_express.role.arsonist;

import io.wifi.starrailexpress.cca.SREGameTimeComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent.GameStatus;
import io.wifi.starrailexpress.game.GameUtils;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import org.agmas.noellesroles.init.ModEffects;
import org.jetbrains.annotations.Nullable;
import pro.fazeclan.river.stupid_express.constants.SEItems;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;
import java.util.function.Consumer;

/**
 * 喷火枪的通用状态（燃料、装填冷却、喷火中标记与燃烧值）。
 *
 * <p>纵火犯的 {@link ArsonistRoleData} 与其它职业的 {@link FlamethrowerGun} 共用这份状态，
 * 所以两种身份的燃料上限、射速、换装时长和燃烧值累加规则完全一致。
 *
 * <p>但只有非纵火犯会真正消耗它：纵火时刻自己给喷火枪叠加了护盾、无敌和胜利判定，
 * 若这里再扣一次就会出现双份消耗。
 *
 * <p>非纵火犯的数据存在 {@link #HOLDER_FIELDS} 里而不是挂在玩家职业数据组件上：
 * 喷火枪与职业无关，不能顶替职业组件里的 roleData，否则没有职业的玩家会让
 * 时间回溯、同步与换职业逻辑拿到一份"有数据却没职业"的非法状态。
 */
public abstract class SimpleFlamethrowerState {

    /** 服务端持有的全部非纵火犯状态，按玩家 UUID 索引。 */
    public static final Map<UUID, SimpleFlamethrowerState> HOLDER_FIELDS = new HashMap<>();
    /** 观察者 -> 需要额外接收读数的身体（操纵师远程操控时，操控者不在被驱动身体的数据里）。 */
    private static final Map<UUID, List<WeakReference<ServerPlayer>>> LISTENERS = new WeakHashMap<>();

    /** 纵火犯自己喷火时的状态由 RoleData 承载，这里为空表示非纵火犯的独立状态。 */
    protected final @Nullable SREGameWorldComponent game;

    /** 以下字段沿用纵火犯原有字段名，客户端 HUD 与其它职业代码照旧直接读取。 */
    public int fuelUnits = ArsonistRules.FULL_FUEL;
    public int reloadTicks;
    /** 本次装填第一次被观察到的总时长，仅供客户端进度条使用。 */
    public int reloadSpanTicks;
    public boolean spraying;
    protected long lastPulse = Long.MIN_VALUE;
    public final Map<UUID, Integer> burnValues = new HashMap<>();
    public final Map<UUID, Integer> sentHeat = new HashMap<>();
    /**
     * 被喷到、但自身没有喷火枪数据的目标（例如纵火犯）。
     * 这些燃烧值没有归属者负责清理，因此记在本实例上，由服务端定期按存活性清理。
     */
    public final Map<UUID, Integer> unknownOwners = new HashMap<>();

    protected SimpleFlamethrowerState() {
        this.game = null;
    }

    /** 纵火犯侧使用：状态挂在它的 RoleData 上，游戏状态由该 RoleData 自己管理。 */
    protected SimpleFlamethrowerState(SREGameWorldComponent game) {
        this.game = game;
    }

    /** 燃料 / 装填的同步通道：纵火犯走 RoleData 同步，其它职业走主动推送。 */
    protected abstract void syncFlamethrowerState();

    // ---------------------------------------------------------------- 非纵火犯状态的登记

    /** 取得（必要时创建）该玩家的独立喷火枪状态。只在服务端调用。 */
    public static FlamethrowerGun stateOf(ServerPlayer holder) {
        if (holder == null) return null;
        SimpleFlamethrowerState existing = HOLDER_FIELDS.get(holder.getUUID());
        if (existing instanceof FlamethrowerGun gun) {
            gun.rebind(holder);
            return gun;
        }
        FlamethrowerGun created = new FlamethrowerGun(holder);
        HOLDER_FIELDS.put(holder.getUUID(), created);
        return created;
    }

    /** 只读取已有状态，不创建。 */
    @Nullable public static SimpleFlamethrowerState existing(ServerPlayer holder) {
        return holder == null ? null : HOLDER_FIELDS.get(holder.getUUID());
    }

    /** 玩家断线或换局时丢弃状态，避免残留燃料与燃烧值。 */
    public static void forget(ServerPlayer holder) {
        if (holder == null) return;
        SimpleFlamethrowerState state = HOLDER_FIELDS.remove(holder.getUUID());
        if (state != null) {
            state.clearHeat(holder);
            state.spraying = false;
        }
        LISTENERS.remove(holder.getUUID());
    }

    /** 注册一个"借身体使用喷火枪"的观察者，例如操纵师的远程输入。 */
    public static void addListener(ServerPlayer body, ServerPlayer viewer) {
        if (body == null || viewer == null || body == viewer) return;
        List<WeakReference<ServerPlayer>> list = LISTENERS.computeIfAbsent(viewer.getUUID(), ignored -> new ArrayList<>());
        for (WeakReference<ServerPlayer> reference : list) if (reference.get() == body) return;
        list.add(new WeakReference<>(body));
    }

    /** 身体或观察者离线时撤销登记（键是观察者 UUID，和 {@link #addListener} 一致）。 */
    public static void removeListener(ServerPlayer viewer) {
        if (viewer == null) return;
        LISTENERS.remove(viewer.getUUID());
    }

    /** 当前需要接收这具身体读数的观察者（在线才算）。 */
    public static List<ServerPlayer> listenersFor(ServerPlayer holder) {
        List<ServerPlayer> result = new ArrayList<>();
        if (holder == null) return result;
        for (Iterator<Map.Entry<UUID, List<WeakReference<ServerPlayer>>>> it = LISTENERS.entrySet().iterator();
             it.hasNext(); ) {
            var entry = it.next();
            entry.getValue().removeIf(reference -> reference.get() == null);
            if (entry.getValue().isEmpty()) { it.remove(); continue; }
            for (WeakReference<ServerPlayer> reference : entry.getValue()) {
                ServerPlayer body = reference.get();
                if (body != holder) continue;
                ServerPlayer viewer = holder.getServer() == null ? null
                        : holder.getServer().getPlayerList().getPlayer(entry.getKey());
                if (viewer != null && viewer != holder) result.add(viewer);
                break;
            }
        }
        return result;
    }

    // ---------------------------------------------------------------- 通用查询

    /** 纵火犯的燃料由纵火时刻自己结算，本状态只负责非纵火犯。 */
    public abstract boolean settledByRole();

    protected SREGameWorldComponent game() {
        if (game != null) return game;
        return null;
    }

    public int getFuelUnits() { return fuelUnits; }

    public int getReloadTicks() { return reloadTicks; }

    public int getReloadSpanTicks() { return reloadSpanTicks; }

    public boolean isSpraying() { return spraying; }

    /** 比赛进行中、存活、且未被禁用技能。 */
    public static boolean canOperate(ServerPlayer holder, SREGameWorldComponent game) {
        return holder != null && game != null && game.getGameStatus() == GameStatus.ACTIVE
                && GameUtils.isPlayerAliveAndSurvival(holder)
                && !holder.hasEffect(ModEffects.SKILL_BANED) && !holder.hasEffect(ModEffects.USED_BANED);
    }

    protected static boolean frozen(ServerPlayer holder) {
        return holder == null || holder.level() == null
                || SREGameTimeComponent.KEY.get(holder.level()).isTimeFrozen();
    }

    /** 手持喷火枪、有燃料且不在装填中，即可开始喷火。 */
    public boolean canSprayNow(ServerPlayer holder, SREGameWorldComponent game) {
        return canOperate(holder, game) && reloadTicks <= 0 && fuelUnits > 0
                && holder.getMainHandItem().is(SEItems.FLAMETHROWER);
    }

    // ---------------------------------------------------------------- 装填

    /** 开始装填，装填过程中不能喷火；{@code messageKey} 非空时同时提示原因。 */
    public void startReload(ServerPlayer holder, @Nullable String messageKey) {
        if (holder == null || reloadTicks > 0 || fuelUnits >= ArsonistRules.FULL_FUEL) return;
        if (!holder.getMainHandItem().is(SEItems.FLAMETHROWER)) return;
        spraying = false;
        holder.stopUsingItem();
        reloadTicks = ArsonistRules.RELOAD_TICKS;
        reloadSpanTicks = reloadTicks;
        holder.getCooldowns().addCooldown(SEItems.FLAMETHROWER, ArsonistRules.RELOAD_TICKS);
        holder.serverLevel().playSound(null, holder.blockPosition(), SoundEvents.IRON_TRAPDOOR_OPEN,
                SoundSource.PLAYERS, 0.8F, 0.8F);
        if (messageKey != null) {
            holder.displayClientMessage(Component.translatable(messageKey,
                    ArsonistRules.RELOAD_TICKS / 20), true);
        }
        syncFlamethrowerState();
    }

    protected void finishReload(ServerPlayer holder) {
        fuelUnits = ArsonistRules.FULL_FUEL;
        reloadTicks = 0;
        reloadSpanTicks = 0;
        if (holder != null) holder.getCooldowns().removeCooldown(SEItems.FLAMETHROWER);
    }

    // ---------------------------------------------------------------- 燃烧值

    /** 被喷火枪照射的每个 tick 累加燃烧值，满100即烧死。 */
    public void setHeat(ServerPlayer target, int heat) {
        int clamped = Math.clamp(heat, 0, 100);
        burnValues.put(target.getUUID(), clamped);
        trackUnknownOwner(target.getUUID(), clamped);
        syncHeat(target, clamped);
    }

    /** 清掉某个目标的燃烧值与观察记录（灭火、死亡、复用时调用）。 */
    public void dropHeat(ServerPlayer target) {
        UUID id = target.getUUID();
        burnValues.remove(id);
        sentHeat.remove(id);
        unknownOwners.remove(id);
        ServerPlayNetworking.send(target, new ArsonistPackets.HeatS2C(0));
    }

    /**
     * 远程操控松开扳机：通知服务端停火并清掉燃烧值。
     * 只在被操控的身体自己不走喷火枪 Tick 时使用（那一帧仍需清理残留读数）。
     */
    public static void onRemoteRelease(ServerPlayer host) {
        if (host == null) return;
        if (existing(host) instanceof FlamethrowerGun gun) {
            gun.forceStop();
            gun.clearHeat(host);
        }
        if (host.isUsingItem() && host.getUseItem().is(SEItems.FLAMETHROWER)) host.stopUsingItem();
    }

    /** 目标死亡时清掉自己为他记录的燃烧值。 */
    public static void dropHeatOnDeath(ServerPlayer target) {
        if (target == null) return;
        SimpleFlamethrowerState state = existing(target);
        if (state != null) state.dropHeat(target);
        for (SimpleFlamethrowerState other : HOLDER_FIELDS.values()) {
            if (other != state) other.unknownOwners.remove(target.getUUID());
        }
    }

    /** 若目标本身没有喷火枪状态，就把它的燃烧值记在自己身上，避免永远停留在旧读数。 */
    private void trackUnknownOwner(UUID id, int heat) {
        SimpleFlamethrowerState owner = HOLDER_FIELDS.get(id);
        if (owner != null && owner != this) { owner.unknownOwners.remove(id); return; }
        unknownOwners.put(id, heat);
    }

    /** 只同步真正变化过的值，避免每 tick 发包。 */
    public void syncHeat(ServerPlayer target, int heat) {
        Integer sent = sentHeat.get(target.getUUID());
        if (sent != null && sent == heat) return;
        sentHeat.put(target.getUUID(), heat);
        ServerPlayNetworking.send(target, new ArsonistPackets.HeatS2C(heat));
    }

    /** 服务端定期调用：清掉离线或已死亡目标残留的燃烧值。 */
    public void maintainHeat(ServerPlayer holder) {
        if (holder == null || holder.getServer() == null) return;
        List<ServerPlayer> all = holder.getServer().getPlayerList().getPlayers();
        burnValues.keySet().removeIf(id -> findPlayer(all, id) == null);
        sentHeat.keySet().removeIf(id -> findPlayer(all, id) == null);
        unknownOwners.keySet().removeIf(id -> findPlayer(all, id) == null);
    }

    @Nullable
    private static ServerPlayer findPlayer(List<ServerPlayer> all, UUID id) {
        for (ServerPlayer candidate : all) if (candidate.getUUID().equals(id)) return candidate;
        return null;
    }

    /** 停止喷火；燃料和装填进度保留。 */
    public void forceStop() {
        spraying = false;
        lastPulse = Long.MIN_VALUE;
    }

    /** 退出喷火枪（死亡、换职业、局末、断线）时清空燃烧值。 */
    public void clearHeat(ServerPlayer holder) {
        if (holder == null || holder.getServer() == null) return;
        for (UUID id : new ArrayList<>(burnValues.keySet())) {
            ServerPlayer target = holder.getServer().getPlayerList().getPlayer(id);
            if (target != null) ServerPlayNetworking.send(target, new ArsonistPackets.HeatS2C(0));
        }
        burnValues.clear();
        sentHeat.clear();
        unknownOwners.clear();
    }

    // ---------------------------------------------------------------- NBT

    /** 燃料与装填写进同步 NBT，键名统一为 ft_*；纵火犯的 RoleData 会复用这几个键。 */
    public void writeToSyncNbt(CompoundTag tag, HolderLookup.Provider lookup) {
        tag.putInt("ft_fuel", fuelUnits);
        tag.putInt("ft_reload", reloadTicks);
        tag.putInt("ft_span", reloadSpanTicks);
    }

    public void readFromSyncNbt(CompoundTag tag, HolderLookup.Provider lookup) {
        fuelUnits = tag.contains("ft_fuel") ? tag.getInt("ft_fuel") : ArsonistRules.FULL_FUEL;
        reloadTicks = tag.getInt("ft_reload");
        reloadSpanTicks = tag.getInt("ft_span");
    }

    /** 客户端在职业数据之外收到的最小读数集合（远程操控的身体用）。 */
    public void applyRemoteState(int fuel, int reload, int span, boolean using) {
        fuelUnits = fuel;
        reloadTicks = reload;
        reloadSpanTicks = span;
        spraying = using;
    }

    /** 便于子类复用的同步回调。 */
    protected static void safeSync(Consumer<ServerPlayer> sync, ServerPlayer holder) {
        if (sync != null && holder != null) sync.accept(holder);
    }
}
