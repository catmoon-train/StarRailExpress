package pro.fazeclan.river.stupid_express.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import io.wifi.starrailexpress.client.InputHandler;
import io.wifi.starrailexpress.client.SREClient;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.cca.SREArmorPlayerComponent;
import io.wifi.starrailexpress.event.client.ClientGameplayEvents;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import pro.fazeclan.river.stupid_express.constants.SEItems;
import pro.fazeclan.river.stupid_express.role.arsonist.ArsonistRules;
import pro.fazeclan.river.stupid_express.role.arsonist.FlamethrowerGun;
import pro.fazeclan.river.stupid_express.role.arsonist.SimpleFlamethrowerState;
import pro.fazeclan.river.stupid_express.role.arsonist.ArsonistPackets;
import pro.fazeclan.river.stupid_express.role.arsonist.ArsonistRoleData;

import java.util.Locale;

/** 纵火犯的输入、外观和私有 HUD；不启动疯魔，也不在客户端决定伤害或消耗。 */
@Environment(EnvType.CLIENT)
public final class ArsonistClient {
    private static final String KEY = "hud.stupid_express.arsonist.";
    private static final int MOMENT_TICKS = 80 * 20;
    private static final int PANEL_WIDTH = 196;
    private static final int ORANGE = 0xFFFF982E;
    private static final int LIGHT = 0xFFFFD4A1;
    private static final int MUTED = 0xFFC5A88D;
    private static boolean registered;
    // 受击者独立收包，不依赖纵火犯实体是否在客户端的追踪距离内。
    private static int localHeat;
    private static int reloadSpanTicks;
    /** 上一帧是否按住右键，用于在松手那一帧立刻通知服务端停止喷火。 */
    private static boolean wasTriggerDown;
    /** 上一帧手里是否拿着喷火枪，用于捕捉"喷着火时切枪"。 */
    private static boolean wasHoldingFlame;
    /** 服务端下发的大油罐实体 id；相机不绑定到油罐，靠它维持遥控输入与跟随镜头。 */
    private static int activeOilCanId = -1;
    private static int oilCanMissingTicks;
    private static java.util.UUID spectatorOwner;
    private static net.minecraft.client.multiplayer.ClientLevel spectatorLevel;
    /** 操纵师远程操控身体时，身体喷火枪的读数由服务端单独补发；不依赖本地职业数据。 */
    private static java.util.UUID remoteGunHolder;
    private static SimpleFlamethrowerState remoteGunState;
    /** 本机自己的喷火枪读数（服务端推送），没有时用满燃料占位避免 HUD 闪空。 */
    private static SimpleFlamethrowerState localGunState;

    private ArsonistClient() {
    }

    /** 供客户端相机 mixin 读取当前受控油罐；-1 表示没有遥控中的油罐。 */
    public static int getActiveOilCanId() {
        return activeOilCanId;
    }

    /** 只对服务端明确指定的时刻死者复用难民匿名外观；不影响原有旁观者。 */
    public static boolean hasMomentDeathPenalty() {
        Minecraft client = Minecraft.getInstance();
        return spectatorOwner != null && spectatorLevel == client.level && client.player != null
                && client.player.isSpectator() && inMatch(client);
    }

    public static void register() {
        if (registered) return;
        registered = true;
        ClientGameplayEvents.ANONYMOUS_APPEARANCE.register(viewer -> hasMomentDeathPenalty());
        ClientPlayNetworking.registerGlobalReceiver(ArsonistPackets.HeatS2C.ID,
                (payload, context) -> context.client().execute(() ->
                        localHeat = Mth.clamp(payload.heat(), 0, 100)));
        ClientPlayNetworking.registerGlobalReceiver(ArsonistPackets.SpectatorS2C.ID,
                (payload, context) -> context.client().execute(() -> {
                    if (payload.active()) {
                        spectatorOwner = payload.owner();
                        spectatorLevel = context.client().level;
                    } else if (payload.owner().equals(spectatorOwner)) {
                        spectatorOwner = null;
                        spectatorLevel = null;
                    }
                }));
        ClientPlayNetworking.registerGlobalReceiver(ArsonistPackets.FlamethrowerStateS2C.ID,
                (payload, context) -> context.client().execute(() -> {
                    Minecraft client = context.client();
                    if (client.player != null && payload.holder().equals(client.player.getUUID())) {
                        if (localGunState == null) localGunState = FlamethrowerGun.placeholder();
                        localGunState.applyRemoteState(payload.fuel(), payload.reloadTicks(),
                                payload.reloadSpan(), payload.spraying());
                        return;
                    }
                    // 远程身体不经过本地职业数据，直接用包里推送的读数显示。
                    remoteGunHolder = payload.holder();
                    if (!payload.spraying() && payload.fuel() >= ArsonistRules.FULL_FUEL
                            && payload.reloadTicks() == 0) {
                        // 服务端已经把这具身体的喷火枪状态清空（释放操控 / 局末），不再显示读数。
                        remoteGunState = null;
                        return;
                    }
                    if (remoteGunState == null) remoteGunState = FlamethrowerGun.placeholder();
                    remoteGunState.applyRemoteState(payload.fuel(), payload.reloadTicks(),
                            payload.reloadSpan(), payload.spraying());
                }));
        ClientPlayNetworking.registerGlobalReceiver(ArsonistPackets.OilCanControlS2C.ID,
                (payload, context) -> context.client().execute(() -> {
                    activeOilCanId = payload.active() ? payload.entityId() : -1;
                    oilCanMissingTicks = 0;
                }));
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
            clear();
            activeOilCanId = -1;
            oilCanMissingTicks = 0;
            spectatorOwner = null;
            spectatorLevel = null;
            remoteGunHolder = null;
            remoteGunState = null;
            localGunState = null;
        });
        ClientTickEvents.END_CLIENT_TICK.register(ArsonistClient::tick);
        HudRenderCallback.EVENT.register((graphics, delta) ->
                renderHud(graphics));
        WorldRenderEvents.AFTER_ENTITIES.register(ArsonistClient::renderBurnValues);
    }

    private static void clear() {
        localHeat = 0;
        reloadSpanTicks = 0;
        wasTriggerDown = false;
        wasHoldingFlame = false;
    }

    private static boolean isLiving(Player player) {
        return player != null && player.isAlive() && !player.isSpectator()
                && GameUtils.isPlayerAliveAndSurvival(player);
    }

    private static boolean inMatch(Minecraft client) {
        return client.level != null && SREClient.gameComponent != null && SREClient.gameComponent.isRunning();
    }

    private static void tick(Minecraft client) {
        if (!inMatch(client) || isLiving(client.player) || spectatorLevel != client.level) {
            spectatorOwner = null;
            spectatorLevel = null;
        }
        if (!inMatch(client) || !isLiving(client.player)) {
            clear();
            return;
        }
        ArsonistRoleData data = ArsonistRoleData.of(client.player);
        // 非纵火犯同样能拿喷火枪：只在手里拿着它时记录装填进度与松手切换拖查。
        if (data == null && !client.player.getMainHandItem().is(SEItems.FLAMETHROWER)) {
            if (!usesRemoteGun()) reloadSpanTicks = 0;
            return;
        }
        // 只记录本次装填首次看到的剩余时长，不额外要求服务端暴露装填总时长字段。
        if (data != null) {
            reloadSpanTicks = data.reloadTicks > 0 ? Math.max(reloadSpanTicks, data.reloadTicks) : 0;
        }
        boolean holdingFlame = client.player.getMainHandItem().is(SEItems.FLAMETHROWER);
        if (holdingFlame) {
            boolean requested = false;
            while (InputHandler.sniperReloadKeybind.consumeClick()) requested = true;
            // 打开界面期间仅清掉本武器的积压点击，绝不发送装填请求或抢走狙击枪按键。
            if (requested && client.screen == null) {
                ClientPlayNetworking.send(new ArsonistPackets.ReloadC2S());
            }
        }
        // 松手（包括中途切枪）时通知服务端立即停火装填：喷火枪不消耗扳机边沿，只有这里能捕捉到停止。
        boolean trigger = client.options.keyUse.isDown() && client.screen == null;
        if (wasTriggerDown && !trigger && (holdingFlame || wasHoldingFlame)) {
            ClientPlayNetworking.send(new ArsonistPackets.ReloadC2S());
        }
        wasTriggerDown = holdingFlame && trigger;
        wasHoldingFlame = holdingFlame;
    }

    private static boolean usesRemoteGun() {
        Minecraft client = Minecraft.getInstance();
        return remoteGunState != null && remoteGunHolder != null
                && (client.player == null || !remoteGunHolder.equals(client.player.getUUID()));
    }

    private static void renderHud(GuiGraphics graphics) {
        Minecraft client = Minecraft.getInstance();
        if (client.options.hideGui || !inMatch(client) || !isLiving(client.player) || ArsonistIntroClient.isActive()) return;
        ArsonistRoleData data = ArsonistRoleData.of(client.player);
        if (data != null) {
            renderRolePanel(graphics, client, data);
        } else {
            // 其他职业拿到喷火枪时额外给出火力 / 装填读数，纵火犯仍用原来的职业面板。
            renderFlamethrowerPanel(graphics, client);
        }
        if (localHeat > 0) {
            int width = Math.min(160, graphics.guiWidth() / 2 - 24);
            if (width < 24) return;
            int x = 8;
            int y = Math.max(8, graphics.guiHeight() - 82);
            panel(graphics, x, y, width, 34);
            label(graphics, client.font, text("heat", localHeat), x + 9, y + 7, width - 18, LIGHT);
            progress(graphics, x + 9, y + 22, width - 18, localHeat / 100.0F);
        }
    }

    private static void renderRolePanel(GuiGraphics graphics, Minecraft client,
                                       ArsonistRoleData data) {
        int height = data.arsonMoment ? 128
                : client.player.getMainHandItem().is(SEItems.FLAMETHROWER) ? 88 : 50;
        // 始终留在准星右侧，并避开底部快捷栏；小窗口整体缩放，而非遮住屏幕中央。
        float scale = Math.min(1.0F, Math.min((graphics.guiWidth() / 2.0F - 24) / PANEL_WIDTH,
                (graphics.guiHeight() - 64.0F) / height));
        if (scale <= 0) return;
        graphics.pose().pushPose();
        graphics.pose().translate(graphics.guiWidth() - 8 - PANEL_WIDTH * scale,
                graphics.guiHeight() - 48 - height * scale, 0);
        graphics.pose().scale(scale, scale, 1.0F);
        if (data.arsonMoment) panel(graphics, 0, 0, PANEL_WIDTH, height);
        Font font = client.font;
        int width = PANEL_WIDTH - 20;
        label(graphics, font, text(data.arsonMoment ? "moment" : "preparation"), 10, 8, width, ORANGE);
        if (data.arsonMoment) {
            int ticks = Mth.clamp(data.momentTicks, 0, MOMENT_TICKS);
            label(graphics, font, text("moment_time", (ticks + 19) / 20), 10, 25, width, LIGHT);
            progress(graphics, 10, 37, width, ticks / (float) MOMENT_TICKS);
            int fuel = Mth.clamp(data.fuelUnits, 0, 1000);
            label(graphics, font, text("fuel", decimal(fuel / 10.0F)), 10, 47, width, LIGHT);
            progress(graphics, 10, 59, width, fuel / 1000.0F);
            int reload = Math.max(0, data.reloadTicks);
            Component reloadText = reload > 0 ? text("reload_time", decimal(reload / 20.0F)) : text("reload_ready");
            label(graphics, font, reloadText, 10, 69, width, reload > 0 ? ORANGE : MUTED);
            float reloadProgress = reload > 0 ? 1.0F - reload / (float) Math.max(reload, reloadSpanTicks) : 1.0F;
            progress(graphics, 10, 81, width, reloadProgress);
            label(graphics, font, text("reload_hint", InputHandler.sniperReloadKeybind.getTranslatedKeyMessage()),
                    10, 96, width, MUTED);
            int shields = Math.max(0, SREArmorPlayerComponent.KEY.get(client.player).getArmor());
            label(graphics, font, text("shields", shields), 10, 111, width,
                    shields > 0 ? ORANGE : MUTED);
        } else {
            int required = Math.max(1, data.ignitionRequired);
            int doused = Math.max(0, data.dousedCount);
            label(graphics, font, text("doused", doused, required, 80), 10, 25, width, LIGHT);
            progress(graphics, 10, 37, width, doused / (float) required);
            // 喷火枪不再限制职业：纵火时刻之外拿着它时，也给出和别的职业一样的火力 / 换装读数。
            if (client.player.getMainHandItem().is(SEItems.FLAMETHROWER)) {
                int fuel = Mth.clamp(data.getFuelUnits(), 0, ArsonistRules.FULL_FUEL);
                label(graphics, font, text("flamethrower_fuel", decimal(fuel / 10.0F)), 10, 52, width, LIGHT);
                progress(graphics, 10, 64, width, fuel / (float) ArsonistRules.FULL_FUEL);
                int reload = Math.max(0, data.getReloadTicks());
                Component reloadText = reload > 0
                        ? text("reload_time", decimal(reload / 20.0F)) : text("reload_ready");
                label(graphics, font, reloadText, 10, 74, width, reload > 0 ? ORANGE : MUTED);
            }
        }
        graphics.pose().popPose();
    }

    /**
     * 其他职业（含被远程操控的身体）拿着喷火枪时显示的火力 / 装填读数。
     * 纵火犯仍走 {@link #renderRolePanel}，两套面板不会同时出现。
     */
    private static void renderFlamethrowerPanel(GuiGraphics graphics, Minecraft client) {
        var state = gunState(client);
        if (state == null) return;
        int height = 62;
        float scale = Math.min(1.0F, Math.min((graphics.guiWidth() / 2.0F - 24) / PANEL_WIDTH,
                (graphics.guiHeight() - 64.0F) / height));
        if (scale <= 0) return;
        graphics.pose().pushPose();
        graphics.pose().translate(graphics.guiWidth() - 8 - PANEL_WIDTH * scale,
                graphics.guiHeight() - 48 - height * scale, 0);
        graphics.pose().scale(scale, scale, 1.0F);
        panel(graphics, 0, 0, PANEL_WIDTH, height);
        Font font = client.font;
        int width = PANEL_WIDTH - 20;
        label(graphics, font, text("flamethrower"), 10, 8, width, ORANGE);
        int fuel = Mth.clamp(state.getFuelUnits(), 0, ArsonistRules.FULL_FUEL);
        label(graphics, font, text("fuel", decimal(fuel / 10.0F)), 10, 23, width, LIGHT);
        progress(graphics, 10, 35, width, fuel / (float) ArsonistRules.FULL_FUEL);
        int reload = Math.max(0, state.getReloadTicks());
        Component reloadText = reload > 0 ? text("reload_time", decimal(reload / 20.0F)) : text("reload_ready");
        label(graphics, font, reloadText, 10, 45, width, reload > 0 ? ORANGE : MUTED);
        graphics.pose().popPose();
    }

    /**
     * 本地主手拿喷火枪时读自己的数据；被服务端单独补发读数的远程身体优先显示。
     */
    private static SimpleFlamethrowerState gunState(Minecraft client) {
        if (usesRemoteGun()) return remoteGunState;
        if (client.player == null || !client.player.getMainHandItem().is(SEItems.FLAMETHROWER)) return null;
        // 非纵火犯的燃料与装填由服务端 pushState 推送，这里只读最近一帧。
        if (localGunState == null) localGunState = FlamethrowerGun.placeholder();
        return localGunState;
    }

    private static Component text(String suffix, Object... args) {
        return Component.translatable(KEY + suffix, args);
    }

    private static String decimal(float value) {
        return String.format(Locale.ROOT, "%.1f", value);
    }

    private static void panel(GuiGraphics graphics, int x, int y, int width, int height) {
        graphics.fill(x + 2, y + 2, x + width + 2, y + height + 2, 0x60000000);
        graphics.fill(x, y, x + width, y + height, 0xFF58351B);
        graphics.fill(x + 1, y + 1, x + width - 1, y + height - 1, 0xE6100D0B);
        graphics.fill(x, y, x + width, y + 1, ORANGE);
        graphics.fill(x, y + 1, x + 2, y + height, 0xFFB55E1E);
    }

    private static void label(GuiGraphics graphics, Font font, Component text,
                              int x, int y, int maxWidth, int color) {
        float scale = Math.min(1.0F, maxWidth / (float) Math.max(1, font.width(text)));
        graphics.pose().pushPose();
        graphics.pose().translate(x, y, 0);
        graphics.pose().scale(scale, scale, 1.0F);
        graphics.drawString(font, text, 0, 0, color, false);
        graphics.pose().popPose();
    }

    private static void progress(GuiGraphics graphics, int x, int y, int width, float value) {
        graphics.fill(x, y, x + width, y + 5, 0xFF57341B);
        graphics.fill(x + 1, y + 1, x + width - 1, y + 4, 0xFF21170F);
        int filled = Math.round((width - 2) * Mth.clamp(value, 0.0F, 1.0F));
        if (filled > 0) {
            graphics.fill(x + 1, y + 1, x + 1 + filled, y + 4, ORANGE);
            graphics.fill(x + 1, y + 1, x + 1 + filled, y + 2, LIGHT);
        }
    }

    private static void renderBurnValues(WorldRenderContext context) {
        Minecraft client = Minecraft.getInstance();
        if (client.options.hideGui || !inMatch(client) || !isLiving(client.player) || ArsonistIntroClient.isActive()) return;
        ArsonistRoleData ownComp = ArsonistRoleData.of(client.player);
        PoseStack poses = context.matrixStack();
        // 纵火犯只在纵火时刻显示；其他职业手持喷火枪时同样要看到自己喷出的燃烧值。
        boolean momentView = ownComp != null && ownComp.arsonMoment;
        var gunView = momentView ? null : gunState(client);
        var heats = momentView ? ownComp.burnValues : (gunView instanceof FlamethrowerGun gun ? gun.burnValues : null);
        if (poses == null || heats == null) return;
        Vec3 camera = context.camera().getPosition();
        float partial = context.tickCounter().getGameTimeDeltaPartialTick(false);
        MultiBufferSource.BufferSource buffers = client.renderBuffers().bufferSource();
        boolean rendered = false;
        for (Player target : client.level.players()) {
            if (target == client.player || !isLiving(target) || client.player.distanceToSqr(target) > 32 * 32) continue;
            int heat = Mth.clamp(heats.getOrDefault(target.getUUID(), 0), 0, 100);
            Vec3 position = target.getPosition(partial);
            if (position.distanceToSqr(camera) > 32 * 32) continue;
            poses.pushPose();
            poses.translate(position.x - camera.x, position.y - camera.y + target.getBbHeight() + 0.7,
                    position.z - camera.z);
            // 与原版名牌一致，使用相机完整朝向（包括俯仰），不能只绕 Y 轴转动。
            poses.mulPose(client.getEntityRenderDispatcher().cameraOrientation());
            poses.scale(-0.025F, -0.025F, 0.025F);
            Matrix4f matrix = poses.last().pose();
            // 普通名牌背景与 NORMAL 字体都保留深度测试，不使用透视 RenderType。
            VertexConsumer vertices = buffers.getBuffer(RenderType.textBackground());
            quad(vertices, matrix, -32, -2, 32, 9, 0xDD140E09);
            quad(vertices, matrix, -32, 11, 32, 16, 0xEE342012);
            if (heat > 0) quad(vertices, matrix, -31, 12, -31 + 62 * heat / 100.0F, 15, ORANGE);
            Component percentage = text("burn_percent", heat);
            client.font.drawInBatch(percentage, -client.font.width(percentage) / 2.0F, 0,
                    LIGHT, false, matrix, buffers, Font.DisplayMode.NORMAL, 0, LightTexture.FULL_BRIGHT);
            poses.popPose();
            rendered = true;
        }
        if (rendered) buffers.endBatch();
    }

    private static void quad(VertexConsumer vertices, Matrix4f matrix,
                             float left, float top, float right, float bottom, int color) {
        vertices.addVertex(matrix, left, top, 0).setColor(color).setLight(LightTexture.FULL_BRIGHT);
        vertices.addVertex(matrix, left, bottom, 0).setColor(color).setLight(LightTexture.FULL_BRIGHT);
        vertices.addVertex(matrix, right, bottom, 0).setColor(color).setLight(LightTexture.FULL_BRIGHT);
        vertices.addVertex(matrix, right, top, 0).setColor(color).setLight(LightTexture.FULL_BRIGHT);
    }
}
