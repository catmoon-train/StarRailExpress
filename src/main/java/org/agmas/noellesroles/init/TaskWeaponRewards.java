package org.agmas.noellesroles.init;

import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.game.GameUtils;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.agmas.noellesroles.game.roles.killer.clone_doctor.CloneDoctorSessionManager;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

/** 通用职业武器配发：首次任务一半概率，第二次任务或两分钟保底，只发一次。 */
public final class TaskWeaponRewards {
    private static final int TIMEOUT_TICKS = 120 * 20;
    private static final Map<SRERole, Supplier<List<ItemStack>>> KITS = new HashMap<>();
    private static final Map<UUID, Map<SRERole, Progress>> PROGRESS = new HashMap<>();

    private TaskWeaponRewards() {}

    /** 登记一件任务武器，不改变该职业的其他初始物品。 */
    public static void register(SRERole role, Item weapon) {
        register(role, () -> List.of(weapon.getDefaultInstance()));
    }

    /** 登记成套武器、弹药或带自定义属性的物品，领取时才构造。 */
    public static void register(SRERole role, Supplier<List<ItemStack>> kit) {
        KITS.put(role, kit);
    }

    /** 仅用于初始装备全部需要延迟发放的职业，在初始物品表填好后调用。 */
    public static void deferInitialKit(SRERole role) {
        var original = RoleInitialItems.INITIAL_ITEMS_MAP.put(role, List.of());
        if (original == null) register(role, role::getDefaultItems);
        else register(role, () -> original.stream().map(Supplier::get).toList());
    }

    public static void reset() {
        PROGRESS.clear();
    }

    static void onAssigned(ServerPlayer player, SRERole role) {
        // 克隆期间切换身份不重置同一职业的领取记录。
        if (!CloneDoctorSessionManager.isTransitioning(player)) PROGRESS.remove(player.getUUID());
        if (KITS.containsKey(role)) {
            PROGRESS.computeIfAbsent(player.getUUID(), ignored -> new HashMap<>())
                    .computeIfAbsent(role, ignored -> new Progress());
        }
    }

    private static Progress progress(ServerPlayer player, SRERole role) {
        var roles = PROGRESS.get(player.getUUID());
        return roles == null ? null : roles.get(role);
    }

    public static boolean received(ServerPlayer player, SRERole role) {
        Progress state = progress(player, role);
        return state != null && state.received;
    }

    static final class Progress {
        private int ticks;
        private boolean missed;
        private boolean received;

        boolean complete(BooleanSupplier coinFlip) {
            if (received) return false;
            if (!missed && !coinFlip.getAsBoolean()) {
                missed = true;
                return false;
            }
            received = true;
            return true;
        }

        boolean tick() {
            if (received || ++ticks < TIMEOUT_TICKS) return false;
            received = true;
            return true;
        }
    }

    public static void complete(ServerPlayer player) {
        var game = SREGameWorldComponent.KEY.get(player.level());
        if (game.getGameStatus() != SREGameWorldComponent.GameStatus.ACTIVE) return;
        tryGrant(player, game.getRole(player), true);
    }

    /** 只在对局运行且未冻结时由 OnGameServerTick 调用。 */
    public static void tick(ServerPlayer player, SREGameWorldComponent game) {
        if (game.getGameStatus() != SREGameWorldComponent.GameStatus.ACTIVE || !PROGRESS.containsKey(player.getUUID())) return;
        tryGrant(player, game.getRole(player), false);
    }

    private static void tryGrant(ServerPlayer player, SRERole role, boolean taskCompleted) {
        Progress state = progress(player, role);
        if (state == null || state.received || player.isSpectator() || !GameUtils.isPlayerAliveAndSurvival(player)) return;
        boolean grant = taskCompleted ? state.complete(player.getRandom()::nextBoolean) : state.tick();
        if (!grant) return;

        List<ItemStack> kit = KITS.get(role).get();
        if (kit.isEmpty()) return;
        for (ItemStack stack : kit) {
            ItemStack reward = stack.copy();
            if (CloneDoctorSessionManager.queueTemporaryReward(player, reward)) continue;
            if (!player.addItem(reward) && !reward.isEmpty()) player.drop(reward, false);
        }
        player.displayClientMessage(Component.translatable("message.noellesroles.weapon_received", kit.getFirst().getHoverName())
                .withStyle(ChatFormatting.GOLD), true);
    }
}
