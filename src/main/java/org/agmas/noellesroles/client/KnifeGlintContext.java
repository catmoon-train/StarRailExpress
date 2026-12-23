package org.agmas.noellesroles.client;

import io.wifi.starrailexpress.api.RoleTeam;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.content.item.KnifeItem;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.agmas.noellesroles.content.item.FakeKnifeItem;

/** 仅渲染期间改变刀的光泽，不修改真实附魔、物品组件或玩法状态。 */
public final class KnifeGlintContext {
    private record Held(Player player, ItemStack stack) {}
    private static final ThreadLocal<Held> CURRENT = new ThreadLocal<>();
    /** 合成玩家（变形者假人等）渲染期间的强制屏蔽标记。 */
    private static final ThreadLocal<Boolean> SUPPRESSED = new ThreadLocal<>();
    private KnifeGlintContext() {}

    /**
     * 在「不显示阵营光泽」的作用域内执行渲染。
     *
     * <p>变形者假人一类的合成玩家借用真实玩家 UUID 取皮肤，直接查阵营就会继承其平民刀光泽，
     * 等于凭空泄露阵营信息，故此类渲染内部一律不给刀加阵营光泽。</p>
     */
    public static void renderWithoutFactionGlint(Runnable action) {
        Boolean previous = SUPPRESSED.get();
        SUPPRESSED.set(Boolean.TRUE);
        try {
            action.run();
        } finally {
            if (previous == null) SUPPRESSED.remove(); else SUPPRESSED.set(previous);
        }
    }

    private static boolean isSuppressed() {
        return Boolean.TRUE.equals(SUPPRESSED.get());
    }

    public static void render(LivingEntity entity, ItemStack stack, Runnable action) {
        Held previous = CURRENT.get();
        // 普通物品不需要刀光泽上下文。嵌套渲染仍须屏蔽上层持有者。
        if (entity instanceof Player player && !stack.isEmpty()
                && (stack.getItem() instanceof KnifeItem || stack.getItem() instanceof FakeKnifeItem)) {
            CURRENT.set(new Held(player, stack));
        } else if (previous == null) {
            action.run();
            return;
        } else {
            CURRENT.remove();
        }
        try { action.run(); }
        finally { if (previous == null) CURRENT.remove(); else CURRENT.set(previous); }
    }

    /** null 表示沿用原版；假刀在持握渲染中始终不增加光泽。鸟兽兽军刀继承 KnifeItem。 */
    public static Boolean foil(ItemStack stack) {
        Held held = CURRENT.get();
        if (held == null || held.stack != stack || stack.isEmpty()) return null;
        boolean fake = stack.getItem() instanceof FakeKnifeItem;
        boolean knife = stack.getItem() instanceof KnifeItem;
        if (!knife && !fake) return null;
        if (fake) return Boolean.FALSE;
        // 合成玩家（变形者假人等）借真实玩家 UUID 取皮肤，不参与阵营光泽判定。
        if (isSuppressed()) return Boolean.FALSE;
        // 低心情（错乱）时玩家手上的物品会被换成随机替身，替身并不是他真正握着的刀。
        // 替身一旦带上平民刀的阵营光效，观察者就能凭光效直接读出对方阵营，必须屏蔽。
        if (!isRealHeldItem(held.player, stack)) return Boolean.FALSE;
        SRERole role = SREGameWorldComponent.KEY.get(held.player.level()).getRole(held.player);
        RoleTeam team = RoleTeam.of(role);
        // 隐藏在杀手阵营的职业真实阵营虽是平民/中立，判定上仍按杀手处理，不显示光泽。
        boolean eligible = role != null && !role.isHidingAsKillerTeam()
                && (team == RoleTeam.CIVILIAN || team != null && switch (team) {
            case NEUTRAL, NEUTRAL_INNOCENT, NEUTRAL_KILLER, NEUTRAL_SPECIAL,
                    NEUTRAL_EVENT, NEUTRAL_INDEPENDENT_WIN -> true;
            default -> false;
        });
        return KnifeGlintRules.foil(knife, fake, eligible);
    }

    /**
     * 渲染中的物品是否就是该玩家真正握在手里的那件。
     *
     * <p>错乱替身、事件替换的手持物都与真实手持物不是同一个实例，据此把它们排除在阵营光效之外。</p>
     */
    private static boolean isRealHeldItem(Player player, ItemStack stack) {
        return stack == player.getMainHandItem() || stack == player.getOffhandItem();
    }
}
