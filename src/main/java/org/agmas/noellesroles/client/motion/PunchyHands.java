package org.agmas.noellesroles.client.motion;

import io.wifi.starrailexpress.SRE;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.world.item.ItemStack;
import org.agmas.noellesroles.game.roles.shinjuku.client.ShinjukuClient;
import org.agmas.noellesroles.init.ModItems;

import java.util.function.Predicate;

/** 不写 Punchy 配置，也不要求安装整合包兼容模组。旧版只有单手过滤时沿用原手部入口。 */
public final class PunchyHands {
    private static boolean present, registered;
    private PunchyHands() {}

    static void register() {
        present = FabricLoader.getInstance().isModLoaded("punchy");
        if (!present) return;
        try {
            bind(Class.forName("punchy.api.PunchyApi"), PunchyHands::delegated, stack -> delegateBoth());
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

    private static boolean delegateBoth() {
        return ShinjukuClient.state() != null || PlayerMotion.localArmsActive();
    }

    private static boolean delegated(Object item) {
        if (delegateBoth()) return true;
        return item instanceof ItemStack stack && !stack.isEmpty() && (stack.is(ModItems.HIM_SWORD)
                || stack.is(ModItems.HIM_FIREBALL) || stack.is(ModItems.HIM_DOMAIN)
                || stack.is(ModItems.SUKUNA_DISMANTLE) || stack.is(ModItems.GOJO_RED));
    }

    public static boolean owns(ItemStack item) { return present && !(registered && delegated(item)); }
}
