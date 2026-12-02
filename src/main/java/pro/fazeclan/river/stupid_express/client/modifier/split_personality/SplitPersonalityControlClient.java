/*
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */

package pro.fazeclan.river.stupid_express.client.modifier.split_personality;

import io.wifi.starrailexpress.content.item.KnifeItem;
import io.wifi.starrailexpress.content.item.StandardRevolverItem;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.index.tag.TMMItemTags;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.NonNullList;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.content.entity.CanyuesaHorseEntity;
import org.agmas.noellesroles.content.entity.PigeonEntity;
import org.agmas.noellesroles.content.entity.PuppeteerBodyEntity;
import org.agmas.noellesroles.content.entity.RainbowHorseEntity;
import org.agmas.noellesroles.content.entity.SuperPigHorseEntity;
import org.agmas.noellesroles.content.entity.TripwireTrapEntity;
import org.agmas.noellesroles.game.roles.killer.manipulator.InControlCCA;
import org.agmas.noellesroles.packet.ManipulatorControlInputC2SPacket;
import org.agmas.noellesroles.packet.RemoteControlActionC2SPacket;
import org.agmas.noellesroles.packet.RemoteControlActionC2SPacket.Action;
import org.agmas.noellesroles.packet.RemoteControlHostSyncS2CPacket;
import pro.fazeclan.river.stupid_express.modifier.split_personality.cca.SplitPersonalityComponent;
import pro.fazeclan.river.stupid_express.network.SplitPersonalityHotbarS2CPacket;

import java.util.UUID;

/**
 * 双重人格客户端零延迟远程控制驱动器。
 * <p>第二人格作为旁观者附着在第一人格身上，切换控制权后通过本驱动器实时转发移动、视角、快捷栏、攻击、使用、丢弃、副手交换与技能释放。
 */
public final class SplitPersonalityControlClient {

    public static int hostSelectedSlot = 0;
    public static final NonNullList<ItemStack> hostHotbar = NonNullList.withSize(9, ItemStack.EMPTY);
    public static boolean hasHostHotbar = false;

    private static boolean boundToMainCamera = false;
    private static boolean wasUseDown = false;
    private static int useHoldTicks = 0;
    private static int pendingSlotToSend = -1;

    private SplitPersonalityControlClient() {
    }

    public static boolean isSecondMerged(Minecraft client) {
        if (client == null || client.player == null || client.level == null) {
            return false;
        }
        SplitPersonalityComponent spc = SplitPersonalityComponent.KEY.maybeGet(client.player).orElse(null);
        return spc != null && spc.isSecondPersonality() && spc.isMerged();
    }

    public static boolean isSecondControllingMain(Minecraft client) {
        if (client == null || client.player == null || client.level == null) {
            return false;
        }
        SplitPersonalityComponent spc = SplitPersonalityComponent.KEY.maybeGet(client.player).orElse(null);
        return spc != null && spc.isSecondPersonality() && spc.isSecondControllingMain();
    }

    public static boolean isMainControlledBySecond(Minecraft client) {
        if (client == null || client.player == null || client.level == null) {
            return false;
        }
        InControlCCA cca = InControlCCA.KEY.maybeGet(client.player).orElse(null);
        return cca != null && cca.isControlling && cca.isSplitPersonalityControl();
    }

    public static boolean isHostControlledByLocal(Player candidate) {
        if (candidate == null) {
            return false;
        }
        Minecraft client = Minecraft.getInstance();
        if (client == null || client.player == null || candidate == client.player) {
            return false;
        }
        SplitPersonalityComponent spc = SplitPersonalityComponent.KEY.maybeGet(client.player).orElse(null);
        return spc != null && spc.isSecondPersonality() && spc.isSecondControllingMain()
                && candidate.getUUID().equals(spc.getMainPersonality());
    }

    public static Player getMainHost(Minecraft client) {
        if (client == null || client.player == null || client.level == null) {
            return null;
        }
        SplitPersonalityComponent spc = SplitPersonalityComponent.KEY.maybeGet(client.player).orElse(null);
        if (spc == null || spc.getMainPersonality() == null) {
            return null;
        }
        return client.level.getPlayerByUUID(spc.getMainPersonality());
    }

    public static ItemStack getHostHeldItem(Player mainHost) {
        if (hasHostHotbar && hostSelectedSlot >= 0 && hostSelectedSlot < 9) {
            return hostHotbar.get(hostSelectedSlot);
        }
        return mainHost != null ? mainHost.getMainHandItem() : ItemStack.EMPTY;
    }

    public static void applyHotbarSync(SplitPersonalityHotbarS2CPacket packet) {
        hostSelectedSlot = Math.max(0, Math.min(8, packet.selectedSlot()));
        for (int i = 0; i < 9; i++) {
            hostHotbar.set(i, i < packet.items().size() ? packet.items().get(i).copy() : ItemStack.EMPTY);
        }
        hasHostHotbar = true;
    }

    public static void applyHostMovementSync(RemoteControlHostSyncS2CPacket packet) {
        Minecraft client = Minecraft.getInstance();
        LocalPlayer player = client.player;
        if (player == null) {
            return;
        }
        InControlCCA cca = InControlCCA.KEY.maybeGet(player).orElse(null);
        if (cca == null || !cca.isControlling) {
            return;
        }
        player.setPos(packet.x(), packet.y(), packet.z());
        player.setDeltaMovement(packet.vx(), packet.vy(), packet.vz());
        player.setYRot(packet.yaw());
        player.setYHeadRot(packet.yaw());
        player.setXRot(packet.pitch());
        player.yRotO = packet.yaw();
        player.xRotO = packet.pitch();
        player.setShiftKeyDown(packet.sneaking());
        player.setSprinting(packet.sprinting());
        if (packet.selectedSlot() >= 0 && packet.selectedSlot() < 9) {
            player.getInventory().selected = packet.selectedSlot();
        }
    }

    public static void onClientTick(Minecraft client) {
        if (client.player == null || client.level == null) {
            resetTransientState();
            return;
        }

        SplitPersonalityComponent spc = SplitPersonalityComponent.KEY.maybeGet(client.player).orElse(null);
        if (spc == null || !spc.isSecondPersonality() || !spc.isMerged()) {
            if (boundToMainCamera) {
                if (client.getCameraEntity() != client.player) {
                    client.setCameraEntity(client.player);
                }
                boundToMainCamera = false;
            }
            hasHostHotbar = false;
            wasUseDown = false;
            useHoldTicks = 0;
            pendingSlotToSend = -1;
            return;
        }

        Player mainHost = client.level.getPlayerByUUID(spc.getMainPersonality());
        if (mainHost != null && client.getCameraEntity() != mainHost) {
            client.setCameraEntity(mainHost);
            boundToMainCamera = true;
        }

        if (!spc.isSecondControllingMain() || mainHost == null) {
            if (wasUseDown) {
                wasUseDown = false;
                useHoldTicks = 0;
            }
            return;
        }

        // 零延迟视角预测：本地立即把控制端视角同步到主体实体
        float yaw = client.player.getYRot();
        float pitch = client.player.getXRot();
        mainHost.setYRot(yaw);
        mainHost.setYHeadRot(yaw);
        mainHost.setXRot(pitch);

        boolean noScreen = client.screen == null;
        int bits = 0;
        if (noScreen) {
            if (client.options.keyUp.isDown()) bits |= ManipulatorControlInputC2SPacket.BIT_FORWARD;
            if (client.options.keyDown.isDown()) bits |= ManipulatorControlInputC2SPacket.BIT_BACK;
            if (client.options.keyLeft.isDown()) bits |= ManipulatorControlInputC2SPacket.BIT_LEFT;
            if (client.options.keyRight.isDown()) bits |= ManipulatorControlInputC2SPacket.BIT_RIGHT;
            if (client.options.keyJump.isDown()) bits |= ManipulatorControlInputC2SPacket.BIT_JUMP;
            if (client.options.keySprint.isDown()) bits |= ManipulatorControlInputC2SPacket.BIT_SPRINT;
            if (client.options.keyShift.isDown()) bits |= ManipulatorControlInputC2SPacket.BIT_SNEAK;
            if (client.options.keyUse.isDown()) bits |= ManipulatorControlInputC2SPacket.BIT_USE;
            if (client.options.keyAttack.isDown()) bits |= ManipulatorControlInputC2SPacket.BIT_ATTACK;
        }

        int slotToSend = pendingSlotToSend;
        pendingSlotToSend = -1;
        ClientPlayNetworking.send(new ManipulatorControlInputC2SPacket(bits, yaw, pitch, slotToSend, false));

        if (!noScreen) {
            if (wasUseDown) {
                wasUseDown = false;
                useHoldTicks = 0;
                ClientPlayNetworking.send(new RemoteControlActionC2SPacket(Action.USE_RELEASE, -1, yaw, pitch, 0));
            }
            return;
        }

        // 丢弃（Q）与副手交换（F）——旁观者原版 handleKeybinds 会跳过这两个键，因此 consumeClick 在这里仍有效
        if (client.options.keyDrop.consumeClick()) {
            boolean dropAll = net.minecraft.client.gui.screens.Screen.hasControlDown();
            ClientPlayNetworking.send(new RemoteControlActionC2SPacket(
                    dropAll ? Action.DROP_ALL : Action.DROP_ONE, -1, yaw, pitch, 0));
        }
        if (client.options.keySwapOffhand.consumeClick()) {
            ClientPlayNetworking.send(new RemoteControlActionC2SPacket(Action.SWAP_OFFHAND, -1, yaw, pitch, 0));
        }

        // 右键蓄力 / 松开（含小刀蓄力刺杀）
        boolean useDown = client.options.keyUse.isDown();
        if (wasUseDown) {
            if (useDown) {
                useHoldTicks++;
            } else {
                wasUseDown = false;
                ItemStack held = getHostHeldItem(mainHost);
                if (held.getItem() instanceof KnifeItem knife
                        && useHoldTicks >= knife.getMinKnifeChargeTicks(held, mainHost)) {
                    Entity target = raycastEntityFromHost(mainHost, yaw, pitch, 4.0,
                            e -> e instanceof Player p && GameUtils.isPlayerAliveAndSurvival(p));
                    if (target != null) {
                        ClientPlayNetworking.send(new RemoteControlActionC2SPacket(
                                Action.KNIFE_STAB, target.getId(), yaw, pitch, 0));
                    }
                }
                useHoldTicks = 0;
                ClientPlayNetworking.send(new RemoteControlActionC2SPacket(Action.USE_RELEASE, -1, yaw, pitch, 0));
            }
        }
    }

    public static void onAttackPressed(Minecraft client) {
        Player mainHost = getMainHost(client);
        if (mainHost == null || client.player == null) {
            return;
        }
        float yaw = client.player.getYRot();
        float pitch = client.player.getXRot();
        Entity hit = raycastEntityFromHost(mainHost, yaw, pitch, 4.5,
                e -> !e.isSpectator() && e.isPickable());
        int targetId = hit != null ? hit.getId() : -1;
        ClientPlayNetworking.send(new RemoteControlActionC2SPacket(Action.ATTACK, targetId, yaw, pitch, 0));
        mainHost.swing(InteractionHand.MAIN_HAND);
    }

    public static void onUsePressed(Minecraft client) {
        Player mainHost = getMainHost(client);
        if (mainHost == null || client.player == null) {
            return;
        }
        float yaw = client.player.getYRot();
        float pitch = client.player.getXRot();
        ItemStack held = getHostHeldItem(mainHost);

        if (held.is(TMMItemTags.GUNS)) {
            Entity gunTarget = raycastGunTargetFromHost(mainHost, client.player, yaw, pitch);
            int targetId = gunTarget != null ? gunTarget.getId() : -1;
            ClientPlayNetworking.send(new RemoteControlActionC2SPacket(Action.GUN_SHOOT, targetId, yaw, pitch, 0));
            client.player.setXRot(client.player.getXRot() - 4.0f);
            StandardRevolverItem.spawnHandParticle();
            return;
        }

        Entity entityHit = raycastEntityFromHost(mainHost, yaw, pitch, 4.5,
                e -> !e.isSpectator() && e.isPickable());
        int targetId = entityHit != null ? entityHit.getId() : -1;
        ClientPlayNetworking.send(new RemoteControlActionC2SPacket(Action.USE_START, targetId, yaw, pitch, 0));
        wasUseDown = true;
        useHoldTicks = 0;
    }

    public static void onSelectSlot(int slot) {
        if (slot < 0 || slot >= 9) {
            return;
        }
        hostSelectedSlot = slot;
        pendingSlotToSend = slot;
        Minecraft client = Minecraft.getInstance();
        if (client.player != null) {
            ClientPlayNetworking.send(new RemoteControlActionC2SPacket(
                    Action.SELECT_SLOT, -1, client.player.getYRot(), client.player.getXRot(), slot));
        }
    }

    public static void onMouseScroll(double deltaY) {
        if (deltaY == 0.0) {
            return;
        }
        int step = deltaY > 0.0 ? -1 : 1;
        int next = (hostSelectedSlot + step + 9) % 9;
        onSelectSlot(next);
    }

    public static boolean onAbilityPressed(Minecraft client) {
        if (!isSecondControllingMain(client) || client.player == null) {
            return false;
        }
        ClientPlayNetworking.send(new RemoteControlActionC2SPacket(
                Action.USE_ABILITY, -1, client.player.getYRot(), client.player.getXRot(), 0));
        return true;
    }

    private static Entity raycastEntityFromHost(
            Player host,
            float yaw,
            float pitch,
            double reach,
            java.util.function.Predicate<Entity> filter) {
        Vec3 eye = host.getEyePosition(1.0f);
        Vec3 look = Vec3.directionFromRotation(pitch, yaw);
        Vec3 end = eye.add(look.scale(reach));

        BlockHitResult blockClip = host.level().clip(new ClipContext(
                eye, end, ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, host));
        double maxDistSqr = blockClip.getType() != HitResult.Type.MISS
                ? blockClip.getLocation().distanceToSqr(eye)
                : reach * reach;
        Vec3 clampedEnd = blockClip.getType() != HitResult.Type.MISS ? blockClip.getLocation() : end;

        AABB box = host.getBoundingBox().expandTowards(look.scale(reach)).inflate(1.0);
        LocalPlayer local = Minecraft.getInstance().player;
        EntityHitResult result = ProjectileUtil.getEntityHitResult(
                host, eye, clampedEnd, box,
                e -> e != host && e != local && filter.test(e),
                maxDistSqr);
        return result != null ? result.getEntity() : null;
    }

    private static Entity raycastGunTargetFromHost(Player host, LocalPlayer local, float yaw, float pitch) {
        Entity primary = raycastEntityFromHost(host, yaw, pitch, 20.0, entity -> {
            if (!io.wifi.starrailexpress.event.TargetingEvents.ALLOW_GUN_TARGET.invoker().allow(host, entity)) {
                return false;
            }
            return (entity instanceof Player p && GameUtils.isPlayerAliveAndSurvivalIgnoreShitSplit(p))
                    || entity instanceof PuppeteerBodyEntity
                    || entity instanceof PigeonEntity
                    || entity instanceof RainbowHorseEntity
                    || entity instanceof CanyuesaHorseEntity
                    || entity instanceof SuperPigHorseEntity;
        });
        if (primary != null) {
            return primary;
        }
        return raycastEntityFromHost(host, yaw, pitch, 20.0, entity -> entity instanceof TripwireTrapEntity);
    }

    private static void resetTransientState() {
        boundToMainCamera = false;
        hasHostHotbar = false;
        wasUseDown = false;
        useHoldTicks = 0;
        pendingSlotToSend = -1;
        hostSelectedSlot = 0;
        for (int i = 0; i < 9; i++) {
            hostHotbar.set(i, ItemStack.EMPTY);
        }
    }

    public static UUID getLocalMainPersonalityUuid(Minecraft client) {
        if (client == null || client.player == null) {
            return null;
        }
        SplitPersonalityComponent spc = SplitPersonalityComponent.KEY.maybeGet(client.player).orElse(null);
        return spc != null ? spc.getMainPersonality() : null;
    }
}
