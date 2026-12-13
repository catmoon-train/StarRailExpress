package org.agmas.noellesroles.client.dream;

import com.mojang.authlib.GameProfile;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.init.ModEffects;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;

/** 只保留看见过的皮肤。梦醒后重新创建一次无声掠影，不沿用梦里的实体、道具或语音。 */
@Environment(EnvType.CLIENT)
final class DreamAfterimage {
    private PlayerSkin face;
    private LocalPlayer owner;
    private int delay;
    private int attempts;
    private DreamActor actor;

    void observe(DreamWorldDirector director, DreamWalker walker) {
        if (walker.tickCount % 5 != 0 || walker.isAbyssPlunging() || director.playingMemory()) return;
        Vec3 eye = walker.getInterpolatedEyePos(1);
        Vec3 look = Vec3.directionFromRotation(walker.getInterpolatedPitch(1), walker.getInterpolatedYaw(1));
        double best = 0.72D;
        for (DreamActor candidate : director.getActors()) {
            if (candidate.isCorpseState() || candidate.opacity(1) < 0.7F) continue;
            Vec3 target = candidate.getEyePosition();
            if (target.distanceToSqr(eye) > 196) continue;
            double dot = target.subtract(eye).normalize().dot(look);
            if (dot <= best || walker.level().clip(new ClipContext(eye, target, ClipContext.Block.COLLIDER,
                    ClipContext.Fluid.NONE, walker)).getType() != HitResult.Type.MISS) continue;
            best = dot;
            face = candidate.getSkin();
        }
    }

    void onExit(boolean wake, @Nullable LocalPlayer player) {
        actor = null;
        owner = null;
        if (!wake || face == null || player == null || !player.isAlive() || player.isSpectator()
                || player.getRandom().nextFloat() >= 0.35F) {
            face = null;
            return;
        }
        owner = player;
        delay = 16 + player.getRandom().nextInt(65);
        attempts = 4;
    }

    @Nullable DreamActor visible() {
        return actor;
    }

    void tick(Minecraft mc, LocalPlayer player) {
        if (owner == null) return;
        if (owner != player || !player.isAlive() || player.isSpectator() || player.isSleeping()
                || player.level() != mc.level || ModEffects.isInAnyDomain(player) || mc.screen != null) {
            onExit(false, null);
            return;
        }
        if (actor != null) {
            actor.tickActor(player.getEyePosition(), player.getLookAngle(), mc.level.random);
            if (actor.isPendingRemoval() || actor.distanceToSqr(player) < 4) onExit(false, null);
            return;
        }
        if (--delay > 0) return;
        var rng = mc.level.random;
        float side = rng.nextBoolean() ? 1F : -1F;
        Vec3 forward = Vec3.directionFromRotation(0, player.getYRot());
        Vec3 direction = Vec3.directionFromRotation(0, player.getYRot() + side * 38F);
        Vec3 spot = DreamWorldDirector.findWalkableSpot(mc.level, player.position(), 4, 9, true, direction, rng);
        if (spot != null) {
            Vec3 offset = spot.subtract(player.position()).multiply(1, 0, 1).normalize();
            double dot = offset.dot(forward);
            if (dot >= 0.64 && dot <= 0.94 && mc.level.players().stream().noneMatch(p -> p.distanceToSqr(spot) < 4)) {
                float yaw = player.getYRot() + (offset.dot(direction) > dot ? side : -side) * 80F;
                actor = new DreamActor(mc.level, new GameProfile(UUID.randomUUID(), "Glimpse"), null,
                        face, Component.empty(), DreamActor.RoleBehavior.AFTERIMAGE, DreamActor.FlawKind.NONE,
                        spot, yaw, ItemStack.EMPTY, 14 + rng.nextInt(5));
                return;
            }
        }
        delay = 6;
        if (--attempts == 0) onExit(false, null);
    }
}
