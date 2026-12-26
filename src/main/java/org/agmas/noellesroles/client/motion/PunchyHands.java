package org.agmas.noellesroles.client.motion;

import io.wifi.starrailexpress.SRE;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.world.item.ItemStack;
import org.agmas.noellesroles.game.roles.shinjuku.client.ShinjukuClient;
import org.agmas.noellesroles.init.ModItems;

import java.util.function.BooleanSupplier;
import java.util.function.Predicate;

/** 不写 Punchy 配置，也不要求安装整合包兼容模组。旧版只有单手过滤时沿用原手部入口。 */
public final class PunchyHands {
    private static boolean present, registered;
    private PunchyHands() {}

    static void register() {
        present = FabricLoader.getInstance().isModLoaded("punchy");
        if (!present) return;
        try {
            Class<?> api = Class.forName("punchy.api.PunchyApi");
            hideDuelArms(api);
            bind(api, PunchyHands::delegated, stack -> delegateBoth());
            registered = true;
        } catch (ReflectiveOperationException | LinkageError ex) {
            SRE.LOGGER.warn("Punchy 未提供兼容的手持过滤接口，保留其第一人称动作", ex);
        }
    }

    static void bind(Class<?> api, Predicate<Object> single, Predicate<Object> both) throws ReflectiveOperationException {
        api.getMethod("leaveItemsToMinecraft", String.class, Predicate.class).invoke(null, "noellesroles:motion", single);
        try {
            api.getMethod("leaveBothHandsToMinecraft", String.class, Predicate.class).invoke(null, "noellesroles:duel", both);
        } catch (NoSuchMethodException ignored) {
            // 旧版决斗中每只手分别让出。
        }
    }

    /** 决斗清空背包后双手为空，Punchy 的空手分支不查询物品过滤，只能显式隐藏其手臂。 */
    static void hideDuelArms(Class<?> api) {
        BooleanSupplier hidden = PunchyHands::duelHidden;
        try {
            api.getMethod("hideArms", String.class, BooleanSupplier.class).invoke(null, "noellesroles:duel", hidden);
            return;
        } catch (NoSuchMethodException ignored) {
            // 旧版没有独立隐臂接口，决斗期间整体停用 Punchy。
        } catch (ReflectiveOperationException | LinkageError ex) {
            SRE.LOGGER.warn("Punchy 决斗隐臂注册失败，保留其第一人称手臂", ex);
            return;
        }
        try {
            api.getMethod("disable", String.class, BooleanSupplier.class).invoke(null, "noellesroles:duel", hidden);
        } catch (ReflectiveOperationException | LinkageError ex) {
            SRE.LOGGER.warn("Punchy 未提供兼容的决斗隐臂接口，保留其第一人称手臂", ex);
        }
    }

    /** 参战者从开场到离场都使用新宿演员手模；state 释放后恢复 Punchy。 */
    private static boolean duelHidden() {
        return ShinjukuClient.state() != null;
    }

    private static boolean delegateBoth() {
        return duelHidden() || PlayerMotion.localArmsActive();
    }

    private static boolean delegated(Object item) {
        if (delegateBoth()) return true;
        return item instanceof ItemStack stack && !stack.isEmpty() && (stack.is(ModItems.HIM_SWORD)
                || stack.is(ModItems.HIM_FIREBALL) || stack.is(ModItems.HIM_DOMAIN)
                || stack.is(ModItems.SUKUNA_DISMANTLE) || stack.is(ModItems.GOJO_RED));
    }

    public static boolean owns(ItemStack item) { return present && !(registered && delegated(item)); }
}
