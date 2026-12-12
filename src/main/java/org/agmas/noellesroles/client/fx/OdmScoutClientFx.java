package org.agmas.noellesroles.client.fx;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import io.wifi.starrailexpress.api.data.RoleData;
import io.wifi.starrailexpress.client.SREClient;
import io.wifi.starrailexpress.client.particle.CustomParticleHandlers;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.client.event.RoleHudRenderCallback;
import org.agmas.noellesroles.client.gunfx.WeaponTrailImmediateDraw;
import org.agmas.noellesroles.packet.OdmScoutInputC2SPacket;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.role.vigilante.OdmScoutPhysics;
import org.agmas.noellesroles.role.vigilante.OdmScoutRole;
import org.agmas.noellesroles.role_data.vigilante.OdmScoutRoleData;
import org.joml.Vector3f;

/** 微型调查兵客户端特效：双钢索 3D 渲染、变身蒸汽、白烟尾迹、旋转刀光、瓦斯 HUD 与零延迟操作同步。 */
@Environment(EnvType.CLIENT)
public final class OdmScoutClientFx {
    private static final Vector3f SLASH_OUTER_COLOR = new Vector3f(0.82F, 0.96F, 1.0F);
    private static final Vector3f SLASH_CORE_COLOR = new Vector3f(1.0F, 1.0F, 1.0F);
    private static final Vector3f SWITCH_CYAN_COLOR = new Vector3f(0.48F, 0.96F, 0.92F);
    private static final Vector3f SWITCH_STEEL_COLOR = new Vector3f(0.85F, 0.90F, 0.95F);

    private static boolean registered;
    private static boolean prevDetach;
    private static boolean prevBoostHold;
    private static boolean prevJumpDown;
    private static int clientAirHopCooldown;
    private static int inputKeepalive;

    private OdmScoutClientFx() {
    }

    public static void register() {
        if (registered) {
            return;
        }
        registered = true;

        CustomParticleHandlers.register(OdmScoutRole.SLASH_FX, OdmScoutClientFx::paintDualSlash);
        CustomParticleHandlers.register(OdmScoutRole.SWITCH_FX, OdmScoutClientFx::paintSwitchBurst);
        CustomParticleHandlers.register(OdmScoutRole.BLADE_DANCE_FX, OdmScoutClientFx::paintBladeDance);

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (client.level == null || client.isPaused()) {
                return;
            }
            tickWorldSmoke(client.level);
            tickLocalControls(client);
        });

        RoleHudRenderCallback.EVENT.register(ModRoles.ODM_SCOUT_ID, (graphics, deltaTracker) -> {
            Minecraft client = Minecraft.getInstance();
            Player player = client.player;
            if (player == null || !SREClient.isPlayerAliveAndInSurvival()) {
                return;
            }
            OdmScoutRoleData data = RoleData.getNullable(OdmScoutRoleData.class, player);
            if (data == null) {
                return;
            }

            int screenWidth = client.getWindow().getGuiScaledWidth();
            int screenHeight = client.getWindow().getGuiScaledHeight();
            int barWidth = 104;
            int barHeight = 6;
            int x = screenWidth / 2 - barWidth / 2;
            int y = screenHeight - 54;

            if (data.transformTicks > 0) {
                float progress = 1.0F - Mth.clamp(data.transformTicks / (float) OdmScoutPhysics.TRANSFORM_TICKS, 0.0F, 1.0F);
                int filled = Math.round(barWidth * progress);
                graphics.fill(x - 1, y - 1, x + barWidth + 1, y + barHeight + 1, 0xAA0D1418);
                if (filled > 0) {
                    graphics.fill(x, y, x + filled, y + barHeight, 0xFF66FFE0);
                }
                Component label = Component.translatable(data.transformToMini
                        ? "message.noellesroles.odm_scout.hud_transform_mini"
                        : "message.noellesroles.odm_scout.hud_transform_normal");
                graphics.drawString(client.font, label, screenWidth / 2 - client.font.width(label) / 2, y - 10,
                        0xFF99FFE8, true);
                return;
            }

            if (!data.miniMode) {
                Component label = Component.translatable("message.noellesroles.odm_scout.hud_normal");
                graphics.drawString(client.font, label, screenWidth / 2 - client.font.width(label) / 2, y - 6,
                        0xFFD8E4EA, true);
                return;
            }

            float ratio = Mth.clamp(data.gas / OdmScoutPhysics.MAX_GAS, 0.0F, 1.0F);
            int filled = Math.round(barWidth * ratio);
            int fillColor = data.infiniteGasTicks > 0 ? 0xFF7DF9FF : (ratio < 0.25F ? 0xFFFF6B6B : 0xFFB8F2FF);

            graphics.fill(x - 1, y - 1, x + barWidth + 1, y + barHeight + 1, 0xAA0D1418);
            if (filled > 0) {
                graphics.fill(x, y, x + filled, y + barHeight, fillColor);
            }

            Component label = data.grappling
                    ? Component.translatable("message.noellesroles.odm_scout.hud_grappling",
                            String.format("%d", Math.round(ratio * 100.0F)))
                    : Component.translatable("message.noellesroles.odm_scout.hud_gas",
                            String.format("%d", Math.round(ratio * 100.0F)));
            graphics.drawString(client.font, label, screenWidth / 2 - client.font.width(label) / 2, y - 10,
                    0xFFE6FAFF, true);

            if (data.surgeBuffTicks > 0 || data.sharpBladeTicks > 0) {
                String key = data.surgeBuffTicks > 0
                        ? "message.noellesroles.odm_scout.hud_surge_buff"
                        : "message.noellesroles.odm_scout.hud_sharp_buff";
                int secs = Math.max(1, Math.round((data.surgeBuffTicks > 0 ? data.surgeBuffTicks : data.sharpBladeTicks) / 20.0F));
                Component buffLabel = Component.translatable(key, String.format("%d", secs));
                graphics.drawString(client.font, buffLabel, screenWidth / 2 - client.font.width(buffLabel) / 2,
                        y - 20, 0xFFFFE57F, true);
            }
        });
    }

    private static void tickLocalControls(Minecraft client) {
        if (clientAirHopCooldown > 0) {
            clientAirHopCooldown--;
        }
        Player player = client.player;
        if (player == null || !OdmScoutRole.isOdmScout(player)) {
            resetControls();
            return;
        }
        OdmScoutRoleData data = RoleData.getNullable(OdmScoutRoleData.class, player);
        if (data == null || !data.miniMode || data.transformTicks > 0) {
            resetControls();
            return;
        }
        if (!ClientPlayNetworking.canSend(OdmScoutInputC2SPacket.ID)) {
            return;
        }

        boolean detach = false;
        boolean jumpDown = false;
        if (client.screen == null) {
            detach = client.options.keyShift.isDown();
            jumpDown = client.options.keyJump.isDown();
        }
        boolean boostHold = data.grappling && jumpDown;
        boolean airHop = !data.grappling && !player.onGround() && !player.isInWater()
                && jumpDown && !prevJumpDown && clientAirHopCooldown <= 0
                && (data.infiniteGasTicks > 0 || data.gas >= OdmScoutPhysics.AIR_HOP_GAS_COST);
        prevJumpDown = jumpDown;

        if (airHop) {
            clientAirHopCooldown = 10;
            Vec3 look = player.getViewVector(1.0F);
            double flatLen = Math.hypot(look.x, look.z);
            Vec3 flat = flatLen > 1.0E-4D
                    ? new Vec3(look.x / flatLen, 0.0D, look.z / flatLen)
                    : Vec3.ZERO;
            Vec3 cur = player.getDeltaMovement();
            player.setDeltaMovement(cur.x + flat.x * 0.22D, Math.max(cur.y + 0.36D, 0.42D), cur.z + flat.z * 0.22D);
            player.resetFallDistance();
        }

        boolean shouldSend = airHop
                || (data.grappling && (detach != prevDetach || boostHold != prevBoostHold || (++inputKeepalive % 4 == 0)));
        if (shouldSend) {
            prevDetach = detach;
            prevBoostHold = boostHold;
            ClientPlayNetworking.send(new OdmScoutInputC2SPacket(detach, boostHold, airHop));
        }
    }

    private static void resetControls() {
        prevDetach = false;
        prevBoostHold = false;
        prevJumpDown = false;
        clientAirHopCooldown = 0;
        inputKeepalive = 0;
    }

    private static void tickWorldSmoke(ClientLevel level) {
        for (Player player : level.players()) {
            if (!OdmScoutRole.isOdmScout(player)) {
                continue;
            }
            OdmScoutRoleData data = RoleData.getNullable(OdmScoutRoleData.class, player);
            if (data == null) {
                continue;
            }
            if (data.transformTicks > 0) {
                double angle = (player.tickCount * 0.7D) % (Math.PI * 2.0D);
                double r = 0.45D;
                Vec3 center = player.position().add(0.0D, player.getBbHeight() * 0.5D, 0.0D);
                level.addParticle(ParticleTypes.CLOUD,
                        center.x + Math.cos(angle) * r, center.y, center.z + Math.sin(angle) * r,
                        0.0D, 0.03D, 0.0D);
                level.addParticle(new DustParticleOptions(SWITCH_CYAN_COLOR, 0.8F),
                        center.x - Math.cos(angle) * r, center.y + 0.1D, center.z - Math.sin(angle) * r,
                        0.0D, 0.02D, 0.0D);
                continue;
            }
            if (!data.miniMode) {
                continue;
            }
            boolean boostActive = data.boostSmokeTicks > 0 || (data.grappling && data.boostHolding);
            if (!data.grappling && !boostActive) {
                continue;
            }
            if (!boostActive && (player.tickCount % 2 != 0)) {
                continue;
            }
            Vec3 back = player.getViewVector(1.0F).scale(-0.25D);
            Vec3 waist = player.position().add(0.0D, player.getBbHeight() * 0.48D, 0.0D).add(back);
            int count = boostActive ? 3 : 1;
            for (int i = 0; i < count; i++) {
                double ox = (level.random.nextDouble() - 0.5D) * 0.16D;
                double oy = (level.random.nextDouble() - 0.5D) * 0.12D;
                double oz = (level.random.nextDouble() - 0.5D) * 0.16D;
                level.addParticle(boostActive ? ParticleTypes.POOF : ParticleTypes.CLOUD,
                        waist.x + ox, waist.y + oy, waist.z + oz,
                        back.x * 0.28D, -0.01D, back.z * 0.28D);
            }
        }
    }

    private static void paintDualSlash(ClientLevel level, Vec3 origin, int durationTicks, float[] params) {
        Vec3 forward = params.length >= 3
                ? new Vec3(params[0], params[1], params[2])
                : new Vec3(0.0D, 0.0D, 1.0D);
        if (forward.lengthSqr() < 1.0E-4D) {
            forward = new Vec3(0.0D, 0.0D, 1.0D);
        } else {
            forward = forward.normalize();
        }
        Vec3 upRef = Math.abs(forward.y) > 0.92D ? new Vec3(1.0D, 0.0D, 0.0D) : new Vec3(0.0D, 1.0D, 0.0D);
        Vec3 right = forward.cross(upRef).normalize();
        Vec3 localUp = right.cross(forward).normalize();

        level.addParticle(ParticleTypes.SWEEP_ATTACK, origin.x, origin.y, origin.z, 0.0D, 0.0D, 0.0D);

        int points = 18;
        double radius = 1.65D;
        for (int arc = 0; arc < 2; arc++) {
            double tilt = arc == 0 ? 0.55D : -0.55D;
            Vec3 planeSide = right.scale(Math.cos(tilt)).add(localUp.scale(Math.sin(tilt))).normalize();
            for (int i = 0; i <= points; i++) {
                double angle = -Math.PI * 0.45D + (Math.PI * 0.90D) * i / points;
                Vec3 pos = origin
                        .add(forward.scale(Math.cos(angle) * radius * 0.85D))
                        .add(planeSide.scale(Math.sin(angle) * radius));
                level.addParticle(
                        new DustParticleOptions(i % 2 == 0 ? SLASH_CORE_COLOR : SLASH_OUTER_COLOR, 0.8F),
                        pos.x, pos.y, pos.z, 0.0D, 0.0D, 0.0D);
            }
        }
    }

    private static void paintSwitchBurst(ClientLevel level, Vec3 origin, int durationTicks, float[] params) {
        boolean toMini = params.length == 0 || params[0] > 0.5F;
        int ringPoints = 24;
        double radius = toMini ? 0.75D : 1.05D;
        for (int i = 0; i < ringPoints; i++) {
            double angle = (Math.PI * 2.0D) * i / ringPoints;
            double vx = Math.cos(angle) * 0.14D;
            double vz = Math.sin(angle) * 0.14D;
            level.addParticle(ParticleTypes.CLOUD,
                    origin.x + Math.cos(angle) * radius * 0.35D,
                    origin.y,
                    origin.z + Math.sin(angle) * radius * 0.35D,
                    vx, 0.04D, vz);
            level.addParticle(new DustParticleOptions(i % 2 == 0 ? SWITCH_CYAN_COLOR : SWITCH_STEEL_COLOR, 0.85F),
                    origin.x + Math.cos(angle) * radius * 0.55D,
                    origin.y + 0.15D,
                    origin.z + Math.sin(angle) * radius * 0.55D,
                    0.0D, 0.03D, 0.0D);
        }
    }

    private static void paintBladeDance(ClientLevel level, Vec3 origin, int durationTicks, float[] params) {
        level.addParticle(ParticleTypes.SWEEP_ATTACK, origin.x, origin.y, origin.z, 0.0D, 0.0D, 0.0D);
        int points = 32;
        double radius = 3.2D;
        for (int ring = 0; ring < 2; ring++) {
            double tilt = ring == 0 ? 0.28D : -0.28D;
            for (int i = 0; i < points; i++) {
                double a = (Math.PI * 2.0D) * i / points;
                double px = origin.x + Math.cos(a) * radius;
                double py = origin.y + Math.sin(a) * radius * tilt;
                double pz = origin.z + Math.sin(a) * radius;
                level.addParticle(
                        new DustParticleOptions(i % 2 == 0 ? SLASH_CORE_COLOR : SLASH_OUTER_COLOR, 0.95F),
                        px, py, pz, 0.0D, 0.0D, 0.0D);
            }
        }
    }

    public static void renderWorld(WorldRenderContext context) {
        Minecraft client = Minecraft.getInstance();
        if (client.level == null) {
            return;
        }
        float partial = client.getTimer().getGameTimeDeltaPartialTick(false);
        Vec3 cameraPos = context.camera().getPosition();
        PoseStack matrices = context.matrixStack();

        boolean anyGrappling = false;
        for (Player player : client.level.players()) {
            if (!OdmScoutRole.isOdmScout(player)) {
                continue;
            }
            OdmScoutRoleData data = RoleData.getNullable(OdmScoutRoleData.class, player);
            if (data != null && data.miniMode && data.grappling) {
                anyGrappling = true;
                break;
            }
        }
        if (!anyGrappling) {
            return;
        }

        WeaponTrailImmediateDraw.drawLines(3.0F,
                consumer -> drawAllCables(client, matrices, cameraPos, partial, consumer, true));
        WeaponTrailImmediateDraw.drawLines(1.15F,
                consumer -> drawAllCables(client, matrices, cameraPos, partial, consumer, false));
    }

    private static void drawAllCables(Minecraft client, PoseStack matrices, Vec3 cameraPos, float partial,
            VertexConsumer consumer, boolean outerGlow) {
        for (Player player : client.level.players()) {
            if (!OdmScoutRole.isOdmScout(player)) {
                continue;
            }
            OdmScoutRoleData data = RoleData.getNullable(OdmScoutRoleData.class, player);
            if (data == null || !data.miniMode || !data.grappling) {
                continue;
            }

            Vec3 interpPos = player.getPosition(partial);
            float bodyYaw = Mth.rotLerp(partial, player.yBodyRotO, player.yBodyRot);
            double yawRad = Math.toRadians(bodyYaw);
            Vec3 right = new Vec3(-Math.cos(yawRad), 0.0D, -Math.sin(yawRad));

            boolean localFirstPerson = client.player == player && client.options.getCameraType().isFirstPerson();
            Vec3 waistCenter = localFirstPerson
                    ? player.getEyePosition(partial).add(0.0D, -0.18D, 0.0D)
                    : interpPos.add(0.0D, player.getBbHeight() * 0.52D, 0.0D);

            double hipOffset = localFirstPerson ? 0.24D : Math.max(0.12D, player.getBbWidth() * 0.65D);
            Vec3 leftStart = waistCenter.subtract(right.scale(hipOffset));
            Vec3 rightStart = waistCenter.add(right.scale(hipOffset));

            Vec3 leftEnd = new Vec3(data.leftAnchorX, data.leftAnchorY, data.leftAnchorZ);
            Vec3 rightEnd = new Vec3(data.rightAnchorX, data.rightAnchorY, data.rightAnchorZ);

            float r = outerGlow ? 0.55F : 0.94F;
            float g = outerGlow ? 0.72F : 0.97F;
            float b = outerGlow ? 0.88F : 1.00F;
            float alpha = outerGlow ? 0.35F : 0.92F;

            matrices.pushPose();
            matrices.translate(-cameraPos.x, -cameraPos.y, -cameraPos.z);
            drawCableSegment(matrices.last(), consumer, leftStart, leftEnd, r, g, b, alpha);
            drawCableSegment(matrices.last(), consumer, rightStart, rightEnd, r, g, b, alpha);
            matrices.popPose();
        }
    }

    private static void drawCableSegment(PoseStack.Pose pose, VertexConsumer consumer, Vec3 start, Vec3 end,
            float r, float g, float b, float alpha) {
        Vec3 delta = end.subtract(start);
        if (delta.lengthSqr() < 1.0E-4D) {
            return;
        }
        Vec3 normal = delta.normalize();
        consumer.addVertex(pose, (float) start.x, (float) start.y, (float) start.z)
                .setColor(r, g, b, alpha)
                .setNormal(pose, (float) normal.x, (float) normal.y, (float) normal.z);
        consumer.addVertex(pose, (float) end.x, (float) end.y, (float) end.z)
                .setColor(r, g, b, alpha)
                .setNormal(pose, (float) normal.x, (float) normal.y, (float) normal.z);
    }
}
