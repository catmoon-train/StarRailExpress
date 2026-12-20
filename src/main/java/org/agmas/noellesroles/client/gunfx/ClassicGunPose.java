package org.agmas.noellesroles.client.gunfx;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import io.wifi.starrailexpress.client.gui.ScopeOverlayRenderer;
import io.wifi.starrailexpress.content.item.SniperRifleItem;
import io.wifi.starrailexpress.content.item.api.SREItemProperties.HeldLikeRevolver;
import io.wifi.starrailexpress.customitem.CustomItemData;
import io.wifi.starrailexpress.customitem.CustomItemLoader;
import io.wifi.starrailexpress.customitem.CustomItemRuntime;
import io.wifi.starrailexpress.index.tag.TMMItemTags;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.agmas.noellesroles.content.item.ShortShotgunItem;
import org.agmas.noellesroles.content.item.TrapperNetGunItem;
import org.agmas.noellesroles.game.modes.biohazard.content.BioGunItem;

import java.util.UUID;

/** 旧枪保留各自模型与持握锚点，只叠加本地手部的跑姿和蹲姿。 */
public final class ClassicGunPose {
    private static final ClassicGunPose MAIN = new ClassicGunPose();
    private static final ClassicGunPose OFF = new ClassicGunPose();
    private final GunPoseTransition pose = new GunPoseTransition();
    private UUID owner;
    private Item item;

    private ClassicGunPose() {}

    private static boolean supports(ItemStack stack) {
        return !stack.isEmpty() && !(stack.getItem() instanceof BioGunItem)
                && (stack.is(TMMItemTags.HELD_LIKE_GUNS_ITEMS) || stack.is(TMMItemTags.GUNS)
                || stack.getItem() instanceof HeldLikeRevolver || stack.getItem() instanceof ShortShotgunItem
                || stack.getItem() instanceof TrapperNetGunItem || CustomItemLoader.kind(stack) == CustomItemData.Kind.GUN);
    }

    private static GunPoseTransition track(Player player, InteractionHand hand, Item item) {
        var state = hand == InteractionHand.MAIN_HAND ? MAIN : OFF;
        if (item != state.item || !player.getUUID().equals(state.owner)) {
            state.owner = player.getUUID();
            state.item = item;
            state.pose.reset();
        }
        return state.pose;
    }

    public static void ready(Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (supports(stack)) track(player, hand, stack.getItem()).onShot(System.currentTimeMillis(), 8);
    }

    public static void apply(Player player, InteractionHand hand, ItemStack stack, int side, float partialTicks, PoseStack ps) {
        if (!supports(stack)) return;
        GunPoseTransition pose = track(player, hand, stack.getItem());
        boolean using = player.isUsingItem() && player.getUsedItemHand() == hand;
        boolean scoped = stack.getItem() instanceof SniperRifleItem && ScopeOverlayRenderer.isInScopeView();
        var data = CustomItemLoader.getData(stack);
        boolean burst = data != null && data.autoFire && CustomItemRuntime.isClientAutoFiring(player, data.id);
        pose.update(System.currentTimeMillis(), player.isSprinting(), player.isShiftKeyDown(), using || scoped || burst, 0);
        float run = pose.run(), brace = pose.brace();
        if (run == 0 && brace == 0) return;
        float t = (player.tickCount + partialTicks) * .45f;
        float x = .56f * side;
        ps.translate(x + side * ((-.06f + .018f * Mth.sin(t)) * run - .035f * brace),
                -.52f - (.04f + .016f * Math.abs(Mth.cos(t))) * run + .012f * brace, -.72f);
        ps.mulPose(Axis.YP.rotationDegrees(side * 18f * run));
        ps.mulPose(Axis.XP.rotationDegrees(-10f * run));
        ps.mulPose(Axis.ZP.rotationDegrees(side * 7f * brace));
        ps.translate(-x, .52f, .72f);
    }
}
