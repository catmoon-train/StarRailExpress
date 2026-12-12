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

import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.client.SREClient;
import io.wifi.starrailexpress.content.item.KnifeItem;
import io.wifi.starrailexpress.content.item.StandardRevolverItem;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.index.tag.TMMItemTags;
import io.wifi.starrailexpress.rules.RoleVisibilityRules;
import io.wifi.starrailexpress.util.PlayerStaminaGetter;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.Util;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.NonNullList;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemCooldowns;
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
import org.agmas.noellesroles.content.item.StalkerKnifeItem;
import org.agmas.noellesroles.game.roles.killer.manipulator.InControlCCA;
import org.agmas.noellesroles.game.roles.neutral.monokuma.YinYangSwordItem;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.init.ModItems;
import org.agmas.noellesroles.packet.ManipulatorControlInputC2SPacket;
import org.agmas.noellesroles.packet.RemoteControlActionC2SPacket;
import org.agmas.noellesroles.packet.RemoteControlActionC2SPacket.Action;
import org.agmas.noellesroles.packet.RemoteControlHostSyncS2CPacket;
import org.agmas.noellesroles.packet.TryThrowItemPacket;
import pro.fazeclan.river.stupid_express.modifier.split_personality.cca.SplitPersonalityComponent;
import pro.fazeclan.river.stupid_express.network.SplitPersonalityHotbarS2CPacket;
import pro.fazeclan.river.stupid_express.network.SplitPersonalityInteractC2SPacket;
import pro.fazeclan.river.stupid_express.network.SplitPersonalityInventorySyncS2CPacket;
import pro.fazeclan.river.stupid_express.network.SplitPersonalityMoveC2SPacket;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;

/**
 * 双重人格客户端零延迟物理预测与远程控制驱动器。
 * <p>第二人格作为旁观者附着在第一人格身上，掌控身体期间本地运行完整原版物理移动与体力模拟，
 * 同时将预测状态、精确交互、背包操作与职业技能实时代理到宿主体第一人格。
 */
public final class SplitPersonalityControlClient {

    public static int hostSelectedSlot = 0;
    public static final NonNullList<ItemStack> hostHotbar = NonNullList.withSize(9, ItemStack.EMPTY);
    public static boolean hasHostHotbar = false;

    private static boolean boundToMainCamera = false;
    private static boolean wasUseDown = false;
    private static int useHoldTicks = 0;
    private static int pendingSlotToSend = -1;

    private static int moveSeq = 0;
    private static boolean wasSecondControllingLastTick = false;
    private static boolean wasMainControllingLastTick = true;
    private static int predictedJumpCooldown = 0;
    private static boolean wasForwardDown = false;
    private static long lastForwardTapMs = 0L;
    private static boolean doubleTapSprinting = false;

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

    /**
     * 若传入的是合体中的副人格本地玩家，则解析为其对应的宿主体第一人格；否则原样返回。
     */
    public static Player resolveBodyPlayer(Player fallback) {
        if (fallback == null) {
            return null;
        }
        Minecraft client = Minecraft.getInstance();
        if (client == null || client.player == null || client.level == null) {
            return fallback;
        }
        if (fallback == client.player || fallback.getUUID().equals(client.player.getUUID())) {
            if (isSecondMerged(client)) {
                Player mainHost = getMainHost(client);
                if (mainHost != null) {
                    return mainHost;
                }
            }
        }
        return fallback;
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
        Player mainHost = getMainHost(Minecraft.getInstance());
        if (mainHost != null) {
            Inventory inv = mainHost.getInventory();
            inv.selected = hostSelectedSlot;
            for (int i = 0; i < 9; i++) {
                inv.items.set(i, hostHotbar.get(i).copy());
            }
        }
    }

    public static void applyInventorySync(SplitPersonalityInventorySyncS2CPacket packet) {
        hostSelectedSlot = Math.max(0, Math.min(8, packet.selectedSlot()));
        for (int i = 0; i < 9; i++) {
            hostHotbar.set(i, i < packet.items().size() ? packet.items().get(i).copy() : ItemStack.EMPTY);
        }
        hasHostHotbar = true;

        Player mainHost = getMainHost(Minecraft.getInstance());
        if (mainHost == null) {
            return;
        }
        Inventory inv = mainHost.getInventory();
        inv.selected = hostSelectedSlot;
        for (int i = 0; i < 36 && i < packet.items().size(); i++) {
            inv.items.set(i, packet.items().get(i).copy());
        }
        for (int i = 0; i < 4 && (36 + i) < packet.items().size(); i++) {
            inv.armor.set(i, packet.items().get(36 + i).copy());
        }
        if (40 < packet.items().size()) {
            inv.offhand.set(0, packet.items().get(40).copy());
        }

        ItemCooldowns cooldowns = mainHost.getCooldowns();
        Map<Item, Integer> activeFromServer = new HashMap<>();
        for (SplitPersonalityInventorySyncS2CPacket.CooldownEntry entry : packet.cooldowns()) {
            BuiltInRegistries.ITEM.getOptional(entry.itemId())
                    .ifPresent(item -> activeFromServer.put(item, entry.remainingTicks()));
        }
        Iterator<Map.Entry<Item, ItemCooldowns.CooldownInstance>> it = cooldowns.cooldowns.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<Item, ItemCooldowns.CooldownInstance> e = it.next();
            if (!activeFromServer.containsKey(e.getKey())) {
                it.remove();
            }
        }
        for (Map.Entry<Item, Integer> e : activeFromServer.entrySet()) {
            ItemCooldowns.CooldownInstance existing = cooldowns.cooldowns.get(e.getKey());
            int currentRemaining = existing != null ? existing.endTime - cooldowns.tickCount : 0;
            if (existing == null || Math.abs(currentRemaining - e.getValue()) > 3) {
                cooldowns.addCooldown(e.getKey(), e.getValue());
            }
        }
        if (!(Minecraft.getInstance().screen instanceof io.wifi.starrailexpress.client.gui.screen.ingame.LimitedInventoryScreen)) {
            mainHost.inventoryMenu.setCarried(ItemStack.EMPTY);
        }
    }

    public static void applyHostMovementSync(RemoteControlHostSyncS2CPacket packet) {
        Minecraft client = Minecraft.getInstance();
        LocalPlayer player = client.player;
        if (player == null || client.level == null) {
            return;
        }

        // 情况 1：副人格本地预测期间收到服务端强制纠偏包
        if (isSecondControllingMain(client)) {
            if (!packet.forceCorrection()) {
                return;
            }
            Player mainHost = getMainHost(client);
            if (mainHost != null) {
                mainHost.setPos(packet.x(), packet.y(), packet.z());
                mainHost.xo = packet.x();
                mainHost.yo = packet.y();
                mainHost.zo = packet.z();
                mainHost.setDeltaMovement(packet.vx(), packet.vy(), packet.vz());
                mainHost.setShiftKeyDown(packet.sneaking());
                mainHost.setSprinting(packet.sprinting());
                if (packet.selectedSlot() >= 0 && packet.selectedSlot() < 9) {
                    hostSelectedSlot = packet.selectedSlot();
                    mainHost.getInventory().selected = packet.selectedSlot();
                }
                if (packet.stamina() >= 0f && mainHost instanceof PlayerStaminaGetter sg) {
                    sg.starrailexpress$setStamina(packet.stamina());
                }
                player.setPos(packet.x(), packet.y(), packet.z());
                player.xo = packet.x();
                player.yo = packet.y();
                player.zo = packet.z();
            }
            return;
        }

        // 情况 2：观察态主人格同步身体状态
        InControlCCA cca = InControlCCA.KEY.maybeGet(player).orElse(null);
        if (cca == null || !cca.isControlling) {
            return;
        }
        player.setPos(packet.x(), packet.y(), packet.z());
        player.setDeltaMovement(packet.vx(), packet.vy(), packet.vz());
        // 第一人称观察时同步副人格视角；第三人称自由视角时不强锁鼠标转向
        if (!cca.isSplitPersonalityControl() || client.options.getCameraType().isFirstPerson()) {
            player.setYRot(packet.yaw());
            player.setYHeadRot(packet.yaw());
            player.setXRot(packet.pitch());
            player.yRotO = packet.yaw();
            player.xRotO = packet.pitch();
        }
        player.setShiftKeyDown(packet.sneaking());
        player.setSprinting(packet.sprinting());
        if (packet.selectedSlot() >= 0 && packet.selectedSlot() < 9) {
            player.getInventory().selected = packet.selectedSlot();
        }
        if (packet.stamina() >= 0f && player instanceof PlayerStaminaGetter sg) {
            sg.starrailexpress$setStamina(packet.stamina());
        }
    }

    public static void onClientTick(Minecraft client) {
        if (client.player == null || client.level == null) {
            resetTransientState();
            return;
        }

        SplitPersonalityComponent spc = SplitPersonalityComponent.KEY.maybeGet(client.player).orElse(null);
        if (spc != null && spc.isMerged() && spc.isMainPersonality()) {
            boolean nowMainActive = spc.isCurrentlyActive();
            if (nowMainActive && !wasMainControllingLastTick) {
                resetCameraIfDisallowedByRole(client, client.player);
            }
            wasMainControllingLastTick = nowMainActive;
        } else {
            wasMainControllingLastTick = true;
        }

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
            wasSecondControllingLastTick = false;
            predictedJumpCooldown = 0;
            doubleTapSprinting = false;
            wasForwardDown = false;
            return;
        }

        Player mainHost = client.level.getPlayerByUUID(spc.getMainPersonality());
        if (mainHost != null && client.getCameraEntity() != mainHost) {
            client.setCameraEntity(mainHost);
            boundToMainCamera = true;
        }

        boolean nowControlling = spc.isSecondControllingMain() && mainHost != null;
        if (!nowControlling) {
            if (wasUseDown) {
                wasUseDown = false;
                useHoldTicks = 0;
            }
            wasSecondControllingLastTick = false;
            predictedJumpCooldown = 0;
            doubleTapSprinting = false;
            wasForwardDown = false;
            return;
        }

        if (!wasSecondControllingLastTick) {
            client.player.setYRot(mainHost.getYRot());
            client.player.setXRot(mainHost.getXRot());
            client.player.yRotO = mainHost.getYRot();
            client.player.xRotO = mainHost.getXRot();
            predictedJumpCooldown = 0;
            doubleTapSprinting = false;
            wasForwardDown = false;
            resetCameraIfDisallowedByRole(client, mainHost);
        }
        wasSecondControllingLastTick = true;

        stepHostPrediction(client, mainHost);
    }

    private static void stepHostPrediction(Minecraft client, Player mainHost) {
        float yaw = client.player.getYRot();
        float pitch = Mth.clamp(client.player.getXRot(), -90.0f, 90.0f);
        mainHost.setYRot(yaw);
        mainHost.setYHeadRot(yaw);
        mainHost.setXRot(pitch);

        boolean noScreen = client.screen == null;
        boolean moveBaned = mainHost.hasEffect(ModEffects.MOVE_BANED);
        int bits = 0;
        boolean forwardKeyDown = false;
        boolean backKeyDown = false;
        boolean leftKeyDown = false;
        boolean rightKeyDown = false;
        boolean jumpHeld = false;
        boolean rawSneak = false;
        boolean sprintKeyDown = false;

        if (noScreen) {
            forwardKeyDown = client.options.keyUp.isDown();
            backKeyDown = client.options.keyDown.isDown();
            leftKeyDown = client.options.keyLeft.isDown();
            rightKeyDown = client.options.keyRight.isDown();
            jumpHeld = client.options.keyJump.isDown();
            rawSneak = client.options.keyShift.isDown();
            sprintKeyDown = client.options.keySprint.isDown();

            if (forwardKeyDown) bits |= ManipulatorControlInputC2SPacket.BIT_FORWARD;
            if (backKeyDown) bits |= ManipulatorControlInputC2SPacket.BIT_BACK;
            if (leftKeyDown) bits |= ManipulatorControlInputC2SPacket.BIT_LEFT;
            if (rightKeyDown) bits |= ManipulatorControlInputC2SPacket.BIT_RIGHT;
            if (jumpHeld) bits |= ManipulatorControlInputC2SPacket.BIT_JUMP;
            if (sprintKeyDown) bits |= ManipulatorControlInputC2SPacket.BIT_SPRINT;
            if (rawSneak) bits |= ManipulatorControlInputC2SPacket.BIT_SNEAK;
            if (client.options.keyUse.isDown()) bits |= ManipulatorControlInputC2SPacket.BIT_USE;
            if (client.options.keyAttack.isDown()) bits |= ManipulatorControlInputC2SPacket.BIT_ATTACK;
        }

        // 双击 W 疾跑判定（与原版 7 ticks / ~350ms 窗口对齐）
        if (forwardKeyDown && !wasForwardDown) {
            long now = Util.getMillis();
            if (now - lastForwardTapMs <= 350L) {
                doubleTapSprinting = true;
            }
            lastForwardTapMs = now;
        }
        wasForwardDown = forwardKeyDown;
        if (!forwardKeyDown) {
            doubleTapSprinting = false;
        }

        boolean forceCrouch = !mainHost.level().noCollision(
                mainHost, mainHost.getDimensions(Pose.STANDING).makeBoundingBox(mainHost.position()));
        boolean sneak = !moveBaned && (rawSneak || forceCrouch);

        float forward = 0f;
        float strafe = 0f;
        if (!moveBaned) {
            if (forwardKeyDown) forward += 1f;
            if (backKeyDown) forward -= 1f;
            if (leftKeyDown) strafe += 1f;
            if (rightKeyDown) strafe -= 1f;
        }
        if (sneak) {
            forward *= 0.3f;
            strafe *= 0.3f;
        }
        if (mainHost.isUsingItem()) {
            forward *= 0.2f;
            strafe *= 0.2f;
        }
        float lenSq = forward * forward + strafe * strafe;
        if (lenSq > 1.0f) {
            float inv = Mth.invSqrt(lenSq);
            forward *= inv;
            strafe *= inv;
        }
        forward *= 0.98f;
        strafe *= 0.98f;

        boolean wantSprint = !moveBaned && (sprintKeyDown || doubleTapSprinting)
                && forward > 0.0f && !sneak && !mainHost.isUsingItem() && !mainHost.horizontalCollision;

        // 客户端同步模拟 SRE 体力值，使体力条零延迟响应
        boolean sprintAllowed = updatePredictedStamina(mainHost, wantSprint);
        boolean sprint = wantSprint && sprintAllowed;
        if (sprint) {
            bits |= ManipulatorControlInputC2SPacket.BIT_SPRINT;
        } else {
            doubleTapSprinting = false;
        }

        mainHost.setShiftKeyDown(sneak);
        mainHost.setSprinting(sprint);
        mainHost.setPose(sneak ? Pose.CROUCHING : Pose.STANDING);
        mainHost.xxa = strafe;
        mainHost.zza = forward;

        if (predictedJumpCooldown > 0) {
            predictedJumpCooldown--;
        }
        if (!jumpHeld) {
            predictedJumpCooldown = 0;
        }
        if (!moveBaned && jumpHeld) {
            if (mainHost.isInWater()) {
                mainHost.setDeltaMovement(mainHost.getDeltaMovement().add(0, 0.04, 0));
            } else if (mainHost.onGround() && predictedJumpCooldown == 0) {
                mainHost.jumpFromGround();
                predictedJumpCooldown = 10;
            }
        }

        if (!moveBaned) {
            mainHost.travel(new Vec3(strafe, 0.0, forward));
            mainHost.calculateEntityAnimation(false);
        }

        // 本地旁观实体实时跟随宿主体位置
        client.player.setPos(mainHost.getX(), mainHost.getY(), mainHost.getZ());
        client.player.xo = mainHost.xo;
        client.player.yo = mainHost.yo;
        client.player.zo = mainHost.zo;

        int slotToSend = pendingSlotToSend >= 0 ? pendingSlotToSend : hostSelectedSlot;
        pendingSlotToSend = -1;
        Vec3 v = mainHost.getDeltaMovement();
        ClientPlayNetworking.send(new SplitPersonalityMoveC2SPacket(
                ++moveSeq,
                mainHost.getX(), mainHost.getY(), mainHost.getZ(),
                v.x, v.y, v.z,
                yaw, pitch,
                bits, slotToSend,
                mainHost.onGround(), sneak, sprint));

        if (!noScreen) {
            if (wasUseDown) {
                wasUseDown = false;
                useHoldTicks = 0;
                ClientPlayNetworking.send(new RemoteControlActionC2SPacket(Action.USE_RELEASE, -1, yaw, pitch, 0));
            }
            return;
        }

        if (client.options.keyDrop.consumeClick()) {
            ItemStack dropHeld = getHostHeldItem(mainHost);
            if (dropHeld.getItem() == ModItems.THROWING_KNIFE
                    || dropHeld.is(ModItems.TOMATO)
                    || dropHeld.getItem() instanceof StalkerKnifeItem
                    || dropHeld.getItem() instanceof YinYangSwordItem) {
                ClientPlayNetworking.send(new TryThrowItemPacket());
            } else {
                boolean dropAll = net.minecraft.client.gui.screens.Screen.hasControlDown();
                ClientPlayNetworking.send(new RemoteControlActionC2SPacket(
                        dropAll ? Action.DROP_ALL : Action.DROP_ONE, -1, yaw, pitch, 0));
            }
        }
        if (client.options.keySwapOffhand.consumeClick()) {
            ClientPlayNetworking.send(new RemoteControlActionC2SPacket(Action.SWAP_OFFHAND, -1, yaw, pitch, 0));
        }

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

    private static boolean updatePredictedStamina(Player mainHost, boolean wantSprint) {
        if (!(mainHost instanceof PlayerStaminaGetter sg) || SREClient.gameComponent == null
                || !SREClient.gameComponent.isRunning()) {
            return true;
        }
        SRERole role = SREClient.gameComponent.getRole(mainHost);
        int maxSprintTime = role != null ? role.getMaxSprintTime(mainHost) : Integer.MAX_VALUE;
        if (role == null || maxSprintTime == Integer.MAX_VALUE || ModEffects.hasInfiniteStamina(mainHost)) {
            return true;
        }
        if (maxSprintTime < 0) {
            return true;
        }
        float stamina = sg.starrailexpress$getStamina();
        if (stamina <= -0.99f) {
            stamina = maxSprintTime;
        }
        float maxWithEffects = maxSprintTime * ModEffects.getStaminaCapacityMultiplier(mainHost);
        float recoveryRate = 0.4f * ModEffects.getStaminaRecoveryMultiplier(mainHost);
        if (wantSprint && stamina > 0.0f) {
            stamina = Math.max(stamina - 1.0f, 0.0f);
        } else {
            stamina = Math.min(stamina + recoveryRate, maxWithEffects);
        }
        stamina = Math.min(stamina, maxWithEffects);
        sg.starrailexpress$setStamina(stamina);
        return stamina > 0.0f;
    }

    private static void resetCameraIfDisallowedByRole(Minecraft client, Player bodyPlayer) {
        if (client == null || client.options == null || bodyPlayer == null || SREClient.gameComponent == null) {
            return;
        }
        if (!GameUtils.isGameRunning(bodyPlayer)) {
            return;
        }
        SRERole role = SREClient.gameComponent.getRole(bodyPlayer);
        boolean allowed = (role != null && RoleVisibilityRules.canUseOtherPerson.stream().anyMatch(p -> p.test(role)))
                || RoleVisibilityRules.canUseOtherPersonPlayer.stream().anyMatch(p -> p.test(bodyPlayer));
        if (!allowed && client.options.getCameraType() != CameraType.FIRST_PERSON) {
            client.options.setCameraType(CameraType.FIRST_PERSON);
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
        client.player.swing(InteractionHand.MAIN_HAND);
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

        double reach = 4.5;
        Vec3 eye = mainHost.getEyePosition(1.0f);
        Vec3 look = Vec3.directionFromRotation(pitch, yaw);
        Vec3 end = eye.add(look.scale(reach));
        BlockHitResult blockClip = mainHost.level().clip(new ClipContext(
                eye, end, ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, mainHost));
        double maxDistSqr = blockClip.getType() != HitResult.Type.MISS
                ? blockClip.getLocation().distanceToSqr(eye)
                : reach * reach;
        Vec3 clampedEnd = blockClip.getType() != HitResult.Type.MISS ? blockClip.getLocation() : end;
        AABB box = mainHost.getBoundingBox().expandTowards(look.scale(reach)).inflate(1.0);
        EntityHitResult entityHit = ProjectileUtil.getEntityHitResult(
                mainHost, eye, clampedEnd, box,
                e -> e != mainHost && e != client.player && !e.isSpectator() && e.isPickable(),
                maxDistSqr);

        if (entityHit != null && entityHit.getEntity() != null) {
            Vec3 relHit = entityHit.getLocation().subtract(entityHit.getEntity().position());
            ClientPlayNetworking.send(SplitPersonalityInteractC2SPacket.useEntity(
                    entityHit.getEntity().getId(), InteractionHand.MAIN_HAND, relHit, yaw, pitch));
        } else if (blockClip.getType() == HitResult.Type.BLOCK) {
            ClientPlayNetworking.send(SplitPersonalityInteractC2SPacket.useBlock(
                    InteractionHand.MAIN_HAND, blockClip, yaw, pitch));
        } else {
            ClientPlayNetworking.send(SplitPersonalityInteractC2SPacket.useItem(
                    InteractionHand.MAIN_HAND, yaw, pitch));
        }

        wasUseDown = true;
        useHoldTicks = 0;
    }

    public static void sendInventoryClick(int slotId, int button, ClickType clickType) {
        Minecraft client = Minecraft.getInstance();
        if (!isSecondControllingMain(client)) {
            return;
        }
        Player mainHost = getMainHost(client);
        if (mainHost != null) {
            mainHost.inventoryMenu.clicked(slotId, button, clickType, mainHost);
        }
        ClientPlayNetworking.send(SplitPersonalityInteractC2SPacket.inventoryClick(slotId, button, clickType));
    }

    public static void onSelectSlot(int slot) {
        if (slot < 0 || slot >= 9) {
            return;
        }
        hostSelectedSlot = slot;
        pendingSlotToSend = slot;
        Minecraft client = Minecraft.getInstance();
        Player mainHost = getMainHost(client);
        if (mainHost != null) {
            mainHost.getInventory().selected = slot;
        }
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
        wasSecondControllingLastTick = false;
        wasMainControllingLastTick = true;
        predictedJumpCooldown = 0;
        doubleTapSprinting = false;
        wasForwardDown = false;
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
