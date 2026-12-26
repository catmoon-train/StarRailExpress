package org.agmas.noellesroles.client.hud;

import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.client.util.ShopItemTooltipIndex;
import io.wifi.starrailexpress.content.item.CrowbarItem;
import io.wifi.starrailexpress.content.item.KnifeItem;
import io.wifi.starrailexpress.content.item.LockpickItem;
import io.wifi.starrailexpress.content.item.NoteItem;
import io.wifi.starrailexpress.content.item.RevolverItem;
import io.wifi.starrailexpress.game.modes.doors.item.DoorExorcistRevolverItem;
import io.wifi.starrailexpress.index.TMMItems;
import io.wifi.utils.client.betterrender.FakeGuiGraphics;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.client.event.CommonHudRenderCallback;
import org.agmas.noellesroles.init.ModItems;
import org.joml.Matrix4f;
import org.joml.Vector4f;

import java.util.List;

/** 蹲下时检查准星下的手持物。只在本帧的世界实体渲染期间采样，排除界面预览。 */
public final class HeldItemInspectionHud {
    private static final float HAND_RADIUS = 0.22F;
    private static final int MAX_ROLES = 3;
    private static final Vector4f point = new Vector4f();
    private static WorldRenderContext frame;
    private static ItemStack selected;
    private static int targetId;
    private static float bestOffset;
    private static float bestDepth;

    private HeldItemInspectionHud() {}

    public static void register() {
        WorldRenderEvents.BEFORE_ENTITIES.register(context -> {
            Minecraft mc = Minecraft.getInstance();
            selected = null;
            frame = mc.player != null && mc.player.isShiftKeyDown() && mc.player.isAlive()
                    && !mc.player.isSpectator() && mc.getCameraEntity() == mc.player
                    && mc.screen == null && !mc.options.hideGui ? context : null;
        });
        WorldRenderEvents.AFTER_ENTITIES.register(context -> frame = null);
        CommonHudRenderCallback.EVENT.register((graphics, delta) -> render(graphics));
    }

    public static void inspect(Player player, ItemStack stack, Matrix4f hand) {
        if (frame == null || stack.isEmpty()) return;
        Player viewer = Minecraft.getInstance().player;
        if (player == viewer || player.isSpectator() || !player.isAlive() || player.isInvisibleTo(viewer)) return;

        // 手部矩阵的原点已经包含挥手、举枪、蹲姿及模型缩放。投影后将准星偏差换回格数。
        point.set(hand.m30(), hand.m31(), hand.m32(), 1F);
        frame.positionMatrix().transform(point);
        Matrix4f projection = frame.projectionMatrix();
        projection.transform(point);
        if (point.w <= 0 || Math.abs(point.z) > point.w) return;
        float x = point.x / projection.m00();
        float y = point.y / projection.m11();
        float radius = HAND_RADIUS * player.getScale();
        float offset = x * x + y * y;
        if (offset > radius * radius) return;
        // 同一人的双手选靠近准星的那只；多人重叠时优先前方玩家。
        if (selected != null && (targetId == player.getId() ? offset >= bestOffset : point.w >= bestDepth)) return;

        Vec3 eye = frame.camera().getPosition();
        Vec3 grip = eye.add(hand.m30(), hand.m31(), hand.m32());
        if (player.level().clip(new ClipContext(eye, grip, ClipContext.Block.VISUAL,
                ClipContext.Fluid.NONE, viewer)).getType() != HitResult.Type.MISS) return;
        selected = stack;
        targetId = player.getId();
        bestOffset = offset;
        bestDepth = point.w;
    }

    private static void render(FakeGuiGraphics graphics) {
        if (selected == null || selected.isEmpty()) return;
        Font font = Minecraft.getInstance().font;
        int x = graphics.guiWidth() / 2 + 16;
        int y = graphics.guiHeight() / 2 - 4;
        int limit = Math.min(220, graphics.guiWidth() - x - 8);
        Item item = selected.getItem();
        // 不使用衍生武器的堆叠名称、皮肤或图标，以免区分真假。
        Item base = item instanceof KnifeItem ? TMMItems.KNIFE : item instanceof RevolverItem ? TMMItems.REVOLVER : null;
        String title = fit(font, (base == null ? selected.getHoverName() : base.getDescription()).getString(), limit);
        String start = "";
        String shop = "";
        if (base == null && !hideSources(item)) {
            // 按物品栈查询：自定义列车物品共用同一个注册物品，来源必须按栈上的自定义 id 区分
            start = roles(font, "hud.noellesroles.held_item.start", ShopItemTooltipIndex.startingRolesFor(selected), limit);
            shop = roles(font, "hud.noellesroles.held_item.shop", ShopItemTooltipIndex.rolesFor(selected), limit);
        }
        int width = Math.max(font.width(title), Math.max(font.width(start), font.width(shop)));
        int step = font.lineHeight + 3;
        int rows = 1 + (start.isEmpty() ? 0 : 1) + (shop.isEmpty() ? 0 : 1);
        graphics.fill(x - 5, y - 4, x + width + 5, y + rows * step + 1, 0xCF10151D);
        graphics.fill(x - 5, y - 4, x - 4, y + rows * step + 1, 0xFF9ADAD5);
        graphics.drawString(font, title, x, y, 0xFFFFFFFF);
        if (!start.isEmpty()) graphics.drawString(font, start, x, y += step, 0xFF9ADAD5);
        if (!shop.isEmpty()) graphics.drawString(font, shop, x, y + step, 0xFFFFD899);
    }

    private static boolean hideSources(Item item) {
        // 这些独立实现的左轮不继承 RevolverItem，也不显示职业来源。
        return item == TMMItems.STANDARD_REVOLVER || item == ModItems.BANDIT_REVOLVER
                || item == ModItems.ONCE_REVOLVER || item == ModItems.PATROLLER_REVOLVER
                || item == ModItems.SHERIFF_REVOLVER || item instanceof DoorExorcistRevolverItem
                || item instanceof NoteItem || item instanceof LockpickItem || item instanceof CrowbarItem
                || item == ModItems.FAKE_LOCKPICK || item == ModItems.FAKE_CROWBAR || item == ModItems.WRITTEN_NOTE;
    }

    private static String roles(Font font, String key, List<SRERole> roles, int limit) {
        if (roles.isEmpty()) return "";
        String line = I18n.get(key);
        for (int i = 0; i < Math.min(MAX_ROLES, roles.size()); i++) {
            String next = line + (i == 0 ? "" : " · ") + roles.get(i).getName().getString();
            int remaining = roles.size() - i - 1;
            String suffix = remaining == 0 ? "" : " +" + remaining;
            if (font.width(next + suffix) > limit) {
                return i == 0 ? fit(font, next, limit - font.width(suffix)) + suffix : line + " +" + (remaining + 1);
            }
            if (remaining == 0 || i + 1 == MAX_ROLES) return next + suffix;
            line = next;
        }
        return line;
    }

    private static String fit(Font font, String text, int limit) {
        return font.width(text) <= limit ? text : font.plainSubstrByWidth(text, limit - font.width("…")) + "…";
    }
}
