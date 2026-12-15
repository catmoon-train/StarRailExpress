package org.agmas.noellesroles.client.dream;

import io.wifi.utils.client.betterrender.FakeGuiGraphics;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.packet.TrueDreamActionC2SPacket;
import org.agmas.noellesroles.packet.TrueDreamStateS2CPacket;

import static org.agmas.noellesroles.content.effects.TrueDreamPolicy.*;

/** 只负责演出和方向输入，不在客户端决定死亡、光团概率或复活。 */
@Environment(EnvType.CLIENT)
final class DreamLoopClient {
    private static final int RELEASE_TICKS = 42;
    boolean permanent;
    private int hunt;
    private int beatIn;
    private static final int IMPACT = 14;
    private int lastBeat;

    float pressure() {
        return hunt <= 0 ? 0F : 1F - (float) hunt / HUNT_TICKS;
    }

    // 按剩余 tick 插值。逼近在冲击前四刻收住，给心跳留出空拍。
    private float phase(float partial, float start, float end) {
        if (hunt <= 0) return 0F;
        float t = Mth.clamp((start - hunt + partial) / (start - end), 0F, 1F);
        return t * t * (3F - 2F * t);
    }

    private float tension(float partial) {
        return 0.38F * phase(partial, HUNT_TICKS, 40) + 0.62F * phase(partial, 52, IMPACT + 4);
    }

    float fovOffset(float partial) {
        return -10F * tension(partial) + 2.5F * phase(partial, IMPACT, 10);
    }

    float collapse(float partial) {
        return phase(partial, IMPACT, 6);
    }

    boolean falling() {
        return hunt > 0 && hunt <= IMPACT;
    }

    float pitch(float partial, float view) {
        float recoil = -1.5F * phase(partial, 36, IMPACT + 4) + 4F * phase(partial, IMPACT, 11);
        return Mth.lerp(collapse(partial), view + recoil, -7F);
    }

    private int reopening;

    void startReopening() {
        reopening = 10;
    }

    float defocus() {
        float partial = Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(false);
        return phase(partial, IMPACT, 5);
    }
    private int release;
    private Vec3 light;
    private Vec3 feet;
    private int token;
    private int orbAge;

    void reset() {
        permanent = false;
        release = hunt = orbAge = reopening = 0;
        beatIn = 0;
        lastBeat = 0;
        light = feet = null;
    }

    void release() {
        reset();
        release = RELEASE_TICKS;
    }

    boolean deafened() {
        return release > 12;
    }

    boolean busy() {
        return hunt > 0 || light != null;
    }

    void tickTransition() {
        if (release > 0) release--;
        if (reopening > 0) reopening--;
    }

    void packet(Minecraft mc, TrueDreamStateS2CPacket packet, DreamWorldDirector director, DreamWalker walker) {
        Vec3 pos = new Vec3(packet.startX(), packet.startY(), packet.startZ());
        switch (packet.stage()) {
            case STAGE_HUNT -> {
                if (!permanent) return;
                hunt = HUNT_TICKS;
                lastBeat = beatIn = 0;
                director.beginHunt(mc, walker);
            }
            case STAGE_ORB -> {
                director.interruptScene(walker);
                hunt = orbAge = 0;
                light = pos;
                feet = null;
                token = (int) packet.seed();
            }
            case STAGE_ORB_POSITION -> {
                if (light == null || token != (int) packet.seed()) return;
                if (feet == null) {
                    float yaw = (float) Math.toDegrees(Math.atan2(light.z - pos.z, light.x - pos.x)) - 90F;
                    walker.teleportDreamPos(pos, Mth.wrapDegrees(yaw - walker.getInterpolatedYaw(1)));
                    walker.replayStep(pos, yaw, 5F, true);
                    TrueDreamClient.playDreamSound(SoundEvents.AMETHYST_BLOCK_CHIME, light.add(0, 1, 0), 0.75F, 1.25F);
                }
                feet = pos;
            }
            case STAGE_ORB_END -> light = feet = null;
            default -> { }
        }
    }

    boolean tick(Minecraft mc, DreamWalker walker, DreamWorldDirector director, int forward, int left) {
        if (hunt > 0) {
            float p = pressure();
            if (--beatIn <= 0 && hunt > 26) {
                beatIn = Mth.floor(20F - 12F * p);
                lastBeat = hunt - 1;
                TrueDreamClient.playDreamSound(SoundEvents.WARDEN_HEARTBEAT, walker.getEyePosition(),
                        0.72F + 0.25F * p, 0.84F + 0.45F * p);
            }
            if (hunt == IMPACT + 1) {
                TrueDreamClient.playDreamSound(SoundEvents.PLAYER_HURT, walker.position(), 0.75F, 0.72F);
            }
            if (hunt > 1) hunt--;
            walker.tickMove(forward > 0 && hunt > 30, forward < 0 && hunt > 30,
                    left > 0 && hunt > 30, left < 0 && hunt > 30, false, true, false);
            director.tickHunt(walker);
            return true;
        }
        if (light == null) return false;
        if (feet == null) return true;
        orbAge++;
        if (mc.screen == null && (forward != 0 || left != 0)) {
            int yaw = Math.floorMod(Math.round(walker.getInterpolatedYaw(1)
                    - (float) Math.toDegrees(Math.atan2(left, forward))), 360);
            ClientPlayNetworking.send(new TrueDreamActionC2SPacket(TrueDreamActionC2SPacket.ACTION_ORB_MOVE, yaw, token));
        }
        walker.replayStep(feet, walker.getInterpolatedYaw(1), walker.getInterpolatedPitch(1), false);
        double y = light.y + 1.15 + 0.12 * Math.sin(orbAge * 0.11);
        for (int i = 0; i < 4; i++) {
            double angle = orbAge * 0.22 + i * Math.PI / 2;
            DreamParticles.add(mc.level, ParticleTypes.END_ROD, light.x + Math.cos(angle) * 0.18,
                    y + Math.sin(angle * 2) * 0.12, light.z + Math.sin(angle) * 0.18, 0, 0.003, 0);
        }
        DreamParticles.add(mc.level, ParticleTypes.GLOW, light.x, y, light.z, 0, 0, 0);
        return true;
    }

    void overlay(FakeGuiGraphics graphics, float partial) {
        int w = graphics.guiWidth(), h = graphics.guiHeight();
        if (reopening > 0) {
            float t = Mth.clamp((10 - reopening + partial - 4) / 6F, 0, 1);
            float shut = 1F - t * t * (3F - 2F * t);
            TrueDreamClient.eyelids(graphics, w, h, shut);
            graphics.fill(0, 0, w, h, Math.round(255 * shut) << 24);
        } else if (release > 0) {
            float age = RELEASE_TICKS - release + partial;
            float alpha = Mth.clamp(Math.min(0.6F + age / 12F, (RELEASE_TICKS - age) / 30F), 0, 1);
            graphics.fill(0, 0, w, h, ((int) (255 * alpha) << 24) | 0xFFFDF9);
        } else if (hunt > 0) {
            float p = tension(partial);
            float pulse = phase(partial, lastBeat, lastBeat - 2) - phase(partial, lastBeat - 2, lastBeat - 8);
            int shade = ((int) (p * 168 + pulse * 14) << 24) | 0x260812;
            graphics.fillGradient(0, 0, w, h / 2, shade, 0x00320614);
            graphics.fillGradient(0, h / 2, w, h, 0x00320614, shade);
            int edge = (int) (w * (0.12F + 0.11F * p));
            for (int i = 0; i < 12; i++) {
                float t = 1F - i / 12F;
                int tint = ((int) ((110F * p + 10F * pulse) * t * t) << 24) | 0x310914;
                int x = i * edge / 12, end = (i + 1) * edge / 12;
                graphics.fill(x, 0, end, h, tint);
                graphics.fill(w - end, 0, w - x, h, tint);
            }
            // 先侧倒到地面，再合拢眼睑；即使下一轮网络包迟到也保持全黑。
            float shut = 0.1F * phase(partial, 34, IMPACT + 4) + 0.9F * phase(partial, 8, 3);
            if (shut > 0) TrueDreamClient.eyelids(graphics, w, h, shut);
            int black = Math.round(255F * phase(partial, 6, 3));
            if (black > 0) graphics.fill(0, 0, w, h, black << 24);
        } else if (light != null && feet != null) {
            int distance = Mth.ceil(feet.distanceTo(light));
            var text = Component.translatable(permanent ? "message.noellesroles.true_dream.revive_light"
                    : "message.noellesroles.true_dream.wake_light", distance);
            graphics.drawCenteredString(Minecraft.getInstance().font, text, w / 2, h * 3 / 4, 0xFFFFEABE);
        }
    }
}
