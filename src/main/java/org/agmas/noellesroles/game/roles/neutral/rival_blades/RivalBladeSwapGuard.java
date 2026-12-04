package org.agmas.noellesroles.game.roles.neutral.rival_blades;

import io.wifi.starrailexpress.event.ItemGameplayEvents;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.index.TMMItems;
import io.wifi.starrailexpress.index.tag.TMMItemTags;
import io.wifi.starrailexpress.util.TrueFalseResult;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.agmas.noellesroles.packet.RivalBladeSwapC2SPacket;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * 「对立双刃」左轮手枪切枪规则（全部在服务端判定，客户端只上报「切换已完成」）。
 *
 * <p>对决期间枪械冷却不再沿用原版 15 秒长冷却，而是完全由切枪接管：</p>
 * <ul>
 * <li>把左轮换到主手时，若它不在冷却中或剩余冷却不足 0.3s，则立刻进入 0.3s 冷却；</li>
 * <li>冷却尚未走完 0.3s 就想开火会被服务端拒绝，客户端也会看到物品上的冷却光圈；</li>
 * <li>冷却走完后可以一直开火，原版长冷却不再叠加；</li>
 * <li>只有「换上了另一把枪」才会重新施加 0.3s，单纯重新选中同一把不会无限刷新。</li>
 * </ul>
 */
public final class RivalBladeSwapGuard {
    private RivalBladeSwapGuard() {
    }

    /** 每个玩家最近一次由切枪接管冷却的那把枪；换枪即视为新的切枪。 */
    private static final Map<UUID, ResourceLocation> LAST_SWAP_WEAPON = new HashMap<>();

    /** 注册服务端监听：冷却覆盖 + 开火后同步给客户端。 */
    public static void register() {
        ItemGameplayEvents.OVERRIDE_ITEM_COOLDOWN.register(RivalBladeSwapGuard::overrideCooldown);
        ItemGameplayEvents.AFTER_WEAPON_FIRE.register(RivalBladeSwapGuard::afterFire);
    }

    /**
     * 接管枪械冷却判定。
     *
     * @return 非 PASS 表示由本规则直接决定该物品当前是否处于冷却
     */
    private static TrueFalseResult overrideCooldown(ServerPlayer player, Item item) {
        if (player == null || item == null) {
            return TrueFalseResult.PASS;
        }
        boolean tmmManaged = item == TMMItems.REVOLVER || item == TMMItems.STANDARD_REVOLVER;
        if (!tmmManaged) {
            return TrueFalseResult.PASS;
        }
        if (!RivalBladesRole.isDueling(player)) {
            LAST_SWAP_WEAPON.remove(player.getUUID());
            return TrueFalseResult.PASS;
        }
        return player.getCooldowns().isOnCooldown(item)
                ? TrueFalseResult.TRUE
                : TrueFalseResult.FALSE;
    }

    /**
     * 开火后的轻量刷新：让客户端物品栏重画一次冷却光圈。
     * 这里不写冷却表（长冷却已被本规则屏蔽），只负责 UI 同步。
     */
    private static void afterFire(ServerPlayer player, ItemStack stack) {
        if (player == null || stack == null || stack.isEmpty()) {
            return;
        }
        if (!RivalBladesRole.isDueling(player) || !stack.is(TMMItemTags.GUNS)) {
            return;
        }
        player.inventoryMenu.broadcastChanges();
    }

    /**
     * 处理客户端切换物品后的上报。
     *
     * <p>必须在「新主手物品已经生效」之后调用：滚轮 / 数字键 / 拾取等新式切换在
     * {@code ServerPlayer.tick} 末尾取到的是新一轮的物品，右键自动装备则提前到按下右键时。</p>
     *
     * @param kind {@link RivalBladeSwapC2SPacket#KIND_NORMAL} 或
     *             {@link RivalBladeSwapC2SPacket#KIND_RIGHT_CLICK_EQUIP}
     */
    public static void handleSwapReport(@Nullable ServerPlayer player, int kind) {
        if (player == null) {
            return;
        }
        if (!GameUtils.isPlayerAliveAndSurvival(player) || !RivalBladesRole.isDueling(player)) {
            LAST_SWAP_WEAPON.remove(player.getUUID());
            return;
        }
        // 右键自动装备只会把「上一把用过的物品」换回主手，不是主动切枪，不施加冷却。
        if (kind == RivalBladeSwapC2SPacket.KIND_RIGHT_CLICK_EQUIP) {
            return;
        }
        ItemStack mainHand = player.getMainHandItem();
        if (mainHand.isEmpty() || !mainHand.is(TMMItemTags.GUNS)) {
            return;
        }
        Item gun = mainHand.getItem();
        ResourceLocation previous = LAST_SWAP_WEAPON.get(player.getUUID());
        if (previous != null && previous.equals(itemId(gun)) && player.getCooldowns().isOnCooldown(gun)) {
            // 同一把枪在冷却中反复「选中」，只是在等待冷却，不能无限刷新。
            return;
        }

        int remaining = player.getCooldowns().getCooldownPercent(gun, 0.0F) > 0.0F
                ? remainingTicks(player, gun)
                : 0;
        int ticks = RivalBladesRules.swapGunCooldownToApply(remaining);
        if (ticks <= 0) {
            return;
        }
        player.getCooldowns().addCooldown(gun, ticks);
        LAST_SWAP_WEAPON.put(player.getUUID(), itemId(gun));
        player.inventoryMenu.broadcastChanges();
    }

    /**
     * 估算物品的剩余冷却 tick 数。
     *
     * <p>原版 {@code ItemCooldowns} 记录的 {@code startTime} 与 {@code endTime} 都是游戏时间，
     * 服务端可以直接用当前 gameTime 换算剩余量（该表是 protected 的，无法直接读取，故用组件反射）。
     * 反射失败时退化为「按剩余比例 × 配置时长」，只用于判断是否超过 0.3s 阈值，精度足够。</p>
     */
    private static int remainingTicks(ServerPlayer player, Item item) {
        var cooldowns = player.getCooldowns();
        float percent = cooldowns.getCooldownPercent(item, 0.0F);
        if (percent <= 0.0F) {
            return 0;
        }
        int total = io.wifi.starrailexpress.game.GameConstants.ITEM_COOLDOWNS.getOrDefault(item, 0);
        if (total <= 0) {
            return RivalBladesRules.SWAP_GUN_COOLDOWN_TICKS;
        }
        return (int) Math.ceil(total * (double) percent);
    }

    /** 物品注册名，用于比较「是否换成了另一把枪」。 */
    private static ResourceLocation itemId(Item item) {
        return net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(item);
    }

    /** 供调试与 HUD 文案复用的规则说明，避免魔法值散落。 */
    public static String describeRule() {
        return "swap-to-mainhand -> " + (RivalBladesRules.SWAP_GUN_COOLDOWN_TICKS / 20.0F) + "s revolver cooldown";
    }
}
