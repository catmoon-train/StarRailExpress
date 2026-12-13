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
    private int release;
    private Vec3 light;
    private Vec3 feet;
    private int token;
    private int orbAge;

    void reset() {
        permanent = false;
        release = hunt = orbAge = 0;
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
    }

    void packet(Minecraft mc, TrueDreamStateS2CPacket packet, DreamWorldDirector director, DreamWalker walker) {
        Vec3 pos = new Vec3(packet.startX(), packet.startY(), packet.startZ());
        switch (packet.stage()) {
            case STAGE_HUNT -> {
                if (!permanent) return;
                hunt = HUNT_TICKS;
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
            if (hunt == HUNT_TICKS || hunt == 65 || hunt == 38 || hunt == 21) {
                TrueDreamClient.playDreamSound(SoundEvents.WARDEN_HEARTBEAT, walker.position(), 0.65F, 0.88F);
            }
            if (hunt == 15) TrueDreamClient.playDreamSound(SoundEvents.PLAYER_HURT, walker.position(), 0.75F, 0.72F);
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
            mc.level.addParticle(ParticleTypes.END_ROD, true, light.x + Math.cos(angle) * 0.18,
                    y + Math.sin(angle * 2) * 0.12, light.z + Math.sin(angle) * 0.18, 0, 0.003, 0);
        }
        mc.level.addParticle(ParticleTypes.GLOW, true, light.x, y, light.z, 0, 0, 0);
        return true;
    }

    void overlay(FakeGuiGraphics graphics, float partial) {
        int w = graphics.guiWidth(), h = graphics.guiHeight();
        if (release > 0) {
            float age = RELEASE_TICKS - release + partial;
            float alpha = Mth.clamp(Math.min(0.6F + age / 12F, (RELEASE_TICKS - age) / 30F), 0, 1);
            graphics.fill(0, 0, w, h, ((int) (255 * alpha) << 24) | 0xFFFDF9);
        } else if (hunt > 0) {
            float p = 1F - (hunt - partial) / HUNT_TICKS;
            int shade = ((int) (p * p * 215) << 24) | 0x320614;
            graphics.fillGradient(0, 0, w, h / 2, shade, 0x00320614);
            graphics.fillGradient(0, h / 2, w, h, 0x00320614, shade);
            if (hunt <= 15) {
                float dark = Mth.clamp((15F - hunt + partial) / 8F, 0, 1);
                graphics.fill(0, 0, w, h, ((int) (dark * 255) << 24) | 0x070206);
            }
        } else if (light != null && feet != null) {
            int distance = Mth.ceil(feet.distanceTo(light));
            var text = Component.translatable(permanent ? "message.noellesroles.true_dream.revive_light"
                    : "message.noellesroles.true_dream.wake_light", distance);
            graphics.drawCenteredString(Minecraft.getInstance().font, text, w / 2, h * 3 / 4, 0xFFFFEABE);
        }
    }
}
