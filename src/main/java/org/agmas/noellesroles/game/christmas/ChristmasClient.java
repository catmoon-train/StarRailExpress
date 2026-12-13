package org.agmas.noellesroles.game.christmas;

import io.wifi.starrailexpress.event.AllowOtherCameraType;
import org.agmas.noellesroles.game.christmas.role.ReindeerData;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.game.christmas.gift.ChristmasFx;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/** 客户端仅显示服务端授权的内容，并播放彩炮礼花枪粒子喷射动画。 */
@Environment(EnvType.CLIENT)
public final class ChristmasClient {
    private static final DustParticleOptions RED_FROST = new DustParticleOptions(new Vector3f(1f, .12f, .2f), .85f);
    private static final DustParticleOptions[] CONFETTI_COLORS = {
            new DustParticleOptions(new Vector3f(0.95f, 0.16f, 0.22f), 1.15f), // 圣诞红
            new DustParticleOptions(new Vector3f(1.00f, 0.82f, 0.18f), 1.25f), // 鎏金
            new DustParticleOptions(new Vector3f(0.18f, 0.80f, 0.36f), 1.10f), // 松翠绿
            new DustParticleOptions(new Vector3f(0.28f, 0.78f, 1.00f), 1.10f), // 冰晶蓝
            new DustParticleOptions(new Vector3f(1.00f, 0.48f, 0.76f), 1.15f), // 糖果粉
            new DustParticleOptions(new Vector3f(1.00f, 0.56f, 0.16f), 1.10f), // 暖橘
            new DustParticleOptions(new Vector3f(0.98f, 0.98f, 1.00f), 1.00f), // 纯白
            new DustParticleOptions(new Vector3f(0.76f, 0.42f, 1.00f), 1.15f)  // 亮紫
    };
    private static final DustParticleOptions[] TRICK_COLORS = {
            new DustParticleOptions(new Vector3f(0.32f, 0.76f, 0.18f), 1.15f),
            new DustParticleOptions(new Vector3f(0.55f, 0.20f, 0.80f), 1.15f),
            new DustParticleOptions(new Vector3f(0.15f, 0.15f, 0.18f), 1.00f)
    };

    private static final List<ActiveBurst> ACTIVE_BURSTS = new ArrayList<>();
    private static ChristmasNetwork.Snapshot state;
    private static ClientLevel world;
    private static long receivedAt;
    private static boolean registered;

    private static final class ActiveBurst {
        final Vec3 origin;
        final Vec3 dir;
        final int style;
        final int intensity;
        int age;
        final int maxAge;

        ActiveBurst(Vec3 origin, Vec3 dir, int style, int intensity) {
            this.origin = origin;
            this.dir = dir.lengthSqr() > 1e-4 ? dir.normalize() : new Vec3(0, 1, 0);
            this.style = style;
            this.intensity = intensity;
            this.maxAge = style == ChristmasFx.STYLE_TREE_MIRACLE ? 12 : 6;
        }
    }

    private ChristmasClient() {}

    public static void register() {
        if (registered) return;
        registered = true;
        AllowOtherCameraType.EVENT.register((original, player) -> ReindeerData.isDashing(player)
                ? AllowOtherCameraType.ReturnCameraType.THIRD_PERSON_BACK
                : AllowOtherCameraType.ReturnCameraType.NO_CHANGE);
        ClientPlayNetworking.registerGlobalReceiver(ChristmasNetwork.Snapshot.ID, (packet, context) ->
                context.client().execute(() -> {
                    ClientLevel level = context.client().level;
                    if (level == null || !level.dimension().location().equals(packet.dimension())) return;
                    if (!packet.active()) { clear(); return; }
                    world = level;
                    state = packet;
                    receivedAt = level.getGameTime();
                }));
        ClientPlayNetworking.registerGlobalReceiver(ChristmasNetwork.ConfettiBurstPayload.ID, (packet, context) ->
                context.client().execute(() -> {
                    ClientLevel level = context.client().level;
                    if (level == null || !level.dimension().location().equals(packet.dimension())) return;
                    ACTIVE_BURSTS.add(new ActiveBurst(
                            new Vec3(packet.x(), packet.y(), packet.z()),
                            new Vec3(packet.dx(), packet.dy(), packet.dz()),
                            packet.style(), packet.intensity()));
                }));
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> clear());
        ClientTickEvents.END_CLIENT_TICK.register(ChristmasClient::tick);
        HudRenderCallback.EVENT.register((graphics, delta) -> render(graphics));
    }

    private static void clear() {
        world = null;
        state = null;
        ACTIVE_BURSTS.clear();
    }

    private static boolean valid(Minecraft client) {
        if (state == null) return false;
        if (client.level != world || client.player == null || client.player.isSpectator()
                || !client.player.isAlive() || world.getGameTime() - receivedAt > 60) {
            clear();
            return false;
        }
        return true;
    }

    private static void tick(Minecraft client) {
        if (client.level != null && !ACTIVE_BURSTS.isEmpty()) {
            tickBursts(client.level);
        }
        if (!valid(client) || world.getGameTime() % 4 != 0) return;
        for (BlockPos pos : state.fakeGifts()) {
            if (!pos.closerThan(client.player.blockPosition(), 48)) continue;
            for (int i = 0; i < 4; i++) {
                double angle = world.getGameTime() * .12 + i * Math.PI / 2;
                world.addParticle(RED_FROST, pos.getX() + .5 + .48 * Math.cos(angle),
                        pos.getY() + .85, pos.getZ() + .5 + .48 * Math.sin(angle), 0, .015, 0);
            }
        }
        for (BlockPos pos : state.trappedTrees()) {
            if (!pos.closerThan(client.player.blockPosition(), 48)) continue;
            for (int i = 0; i < 5; i++) {
                double angle = world.getGameTime() * .16 + i * (Math.PI * 2 / 5);
                world.addParticle(RED_FROST, pos.getX() + .5 + 1.1 * Math.cos(angle),
                        pos.getY() + .9, pos.getZ() + .5 + 1.1 * Math.sin(angle), 0, .025, 0);
            }
        }
    }

    private static void tickBursts(ClientLevel level) {
        var rng = level.getRandom();
        Iterator<ActiveBurst> it = ACTIVE_BURSTS.iterator();
        while (it.hasNext()) {
            ActiveBurst b = it.next();
            int count = (b.style == ChristmasFx.STYLE_TREE_MIRACLE ? 18 : 12) * b.intensity;
            Vec3 axis = b.dir;
            Vec3 upRef = Math.abs(axis.y) > 0.9 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0);
            Vec3 right = axis.cross(upRef).normalize();
            Vec3 up = right.cross(axis).normalize();

            for (int i = 0; i < count; i++) {
                double cone = b.style == ChristmasFx.STYLE_TREE_MIRACLE ? 0.58 : 0.38;
                double rx = (rng.nextDouble() - 0.5) * 2.0 * cone;
                double ry = (rng.nextDouble() - 0.5) * 2.0 * cone;
                Vec3 shot = axis.add(right.scale(rx)).add(up.scale(ry)).normalize();
                double speed = (0.28 + rng.nextDouble() * 0.42) * (1.0 + 0.12 * b.intensity);
                Vec3 pos = b.origin.add(shot.scale(0.2 + b.age * 0.14));
                DustParticleOptions[] palette = b.style == ChristmasFx.STYLE_TRICK ? TRICK_COLORS : CONFETTI_COLORS;
                DustParticleOptions dust = palette[rng.nextInt(palette.length)];
                level.addParticle(dust, pos.x, pos.y, pos.z,
                        shot.x * speed, shot.y * speed + 0.08, shot.z * speed);

                if (i % 4 == 0 && b.style != ChristmasFx.STYLE_TRICK) {
                    level.addParticle(ParticleTypes.FIREWORK, pos.x, pos.y, pos.z,
                            shot.x * speed * 0.65, shot.y * speed * 0.65 + 0.05, shot.z * speed * 0.65);
                } else if (i % 6 == 0 && b.style != ChristmasFx.STYLE_TRICK) {
                    level.addParticle(ParticleTypes.END_ROD, pos.x, pos.y, pos.z,
                            shot.x * speed * 0.4, shot.y * speed * 0.4 + 0.04, shot.z * speed * 0.4);
                }
            }
            if (b.age == 0 && b.style != ChristmasFx.STYLE_TRICK) {
                Vec3 endPos = b.origin.add(b.dir.scale(1.6));
                for (int i = 0; i < 8; i++) {
                    double a = i * Math.PI / 4;
                    level.addParticle(ParticleTypes.HAPPY_VILLAGER,
                            endPos.x + 0.55 * Math.cos(a), endPos.y + 0.2, endPos.z + 0.55 * Math.sin(a),
                            0, 0.04, 0);
                }
            }
            b.age++;
            if (b.age >= b.maxAge) {
                it.remove();
            }
        }
    }

    private static void render(GuiGraphics graphics) {
        Minecraft client = Minecraft.getInstance();
        if (!valid(client) || client.options.hideGui) return;
        int width = graphics.guiWidth();
        if (state.bombTicks() > 0) {
            Component text = Component.translatable("hud.noellesroles.christmas.bomb", (state.bombTicks() + 19) / 20);
            graphics.drawCenteredString(client.font, text, width / 2, graphics.guiHeight() / 2 + 40, 0xFFFF5555);
        }
        if (state.cheerTarget() > 0) {
            int y = 22;
            int panelW = 152;
            int extraRows = state.wishes().isEmpty() ? 0 : Math.min(state.wishes().size(), 4) * 11 + 14;
            int panelH = 44 + extraRows;
            graphics.fill(6, y - 4, 6 + panelW, y - 4 + panelH, 0x77101820);

            Component treeLine = Component.translatable("hud.noellesroles.christmas.tree_level",
                    state.treeLevel(), state.treeOrnaments(), state.treeOrnamentTarget());
            graphics.drawString(client.font, treeLine, 10, y, 0xFF8BE28B);
            y += 11;

            Component cheerLabel = Component.translatable("hud.noellesroles.christmas.cheer",
                    state.cheer(), state.cheerTarget());
            graphics.drawString(client.font, cheerLabel, 10, y, 0xFFFFD980);
            y += 10;

            int barW = panelW - 10;
            float ratio = Math.min(1f, state.cheer() / (float) Math.max(1, state.cheerTarget()));
            graphics.fill(10, y, 10 + barW, y + 5, 0x99303844);
            int barCol = state.miracleLit() ? 0xFF66EEFF : (state.miracleReady() ? 0xFFFFE044 : 0xFFE64949);
            graphics.fill(10, y, 10 + Math.round(barW * ratio), y + 5, barCol);
            y += 8;

            Component stage = state.miracleLit()
                    ? Component.translatable("hud.noellesroles.christmas.stage_carnival")
                    : (state.miracleReady()
                            ? Component.translatable("hud.noellesroles.christmas.stage_miracle")
                            : Component.translatable("hud.noellesroles.christmas.stage_deliver"));
            graphics.drawString(client.font, stage, 10, y, state.miracleReady() ? 0xFFFFEC66 : 0xFFD8E4F0);
            y += 12;

            if (!state.wishes().isEmpty()) {
                graphics.drawString(client.font, Component.translatable("hud.noellesroles.christmas.wishlist"), 10, y, 0xFFFFD980);
                for (var wish : state.wishes()) {
                    y += 11;
                    if (y > graphics.guiHeight() - 50) break;
                    String info = wish.position() == null ? "? " + wish.name()
                            : direction(client, wish.position()) + " " + wish.name() + " (" + distance(client, wish.position()) + "m)";
                    graphics.drawString(client.font, Component.literal(info), 10, y, 0xFFFFFFFF);
                }
            }
        }
    }

    private static int distance(Minecraft client, BlockPos position) {
        return (int) Math.round(Math.sqrt(client.player.blockPosition().distSqr(position)));
    }

    private static String direction(Minecraft client, BlockPos position) {
        double dx = position.getX() + .5 - client.player.getX();
        double dz = position.getZ() + .5 - client.player.getZ();
        if (dx * dx + dz * dz < 1) return "•";
        double relative = Math.toDegrees(Math.atan2(-dx, dz)) - client.player.getYRot();
        String[] arrows = {"↑", "↗", "→", "↘", "↓", "↙", "←", "↖"};
        return arrows[Math.floorMod((int) Math.round(relative / 45), 8)];
    }
}
