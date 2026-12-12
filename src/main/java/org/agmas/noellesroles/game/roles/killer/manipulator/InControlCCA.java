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

package org.agmas.noellesroles.game.roles.killer.manipulator;

import io.wifi.starrailexpress.api.RoleComponent;
import io.wifi.starrailexpress.api.RoleSkill;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.api.data.RoleData;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.content.item.KnifeItem;
import io.wifi.starrailexpress.event.AllowPlayerDeathWithKiller;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.index.tag.TMMItemTags;
import io.wifi.starrailexpress.network.original.GunShootPayload;
import io.wifi.starrailexpress.network.original.KnifeStabPayload;
import io.wifi.starrailexpress.util.PlayerStaminaGetter;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetCarriedItemPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.packet.ManipulatorControlInputC2SPacket;
import org.agmas.noellesroles.packet.RemoteControlActionC2SPacket;
import org.agmas.noellesroles.packet.RemoteControlHostSyncS2CPacket;
import org.agmas.noellesroles.role_data.killer.ManipulatorRoleData;
import org.ladysnake.cca.api.v3.component.ComponentKey;
import org.ladysnake.cca.api.v3.component.ComponentRegistry;
import org.ladysnake.cca.api.v3.component.tick.ServerTickingComponent;
import pro.fazeclan.river.stupid_express.modifier.split_personality.cca.SplitPersonalityComponent;
import pro.fazeclan.river.stupid_express.network.SplitPersonalityInteractC2SPacket;
import pro.fazeclan.river.stupid_express.network.SplitPersonalityMoveC2SPacket;

import java.util.Set;
import java.util.UUID;

/**
 * 通用远程操控组件（宿主体侧）。
 *
 * <p>支持两种模式：
 * <ul>
 *   <li>{@link ControlMode#MANIPULATOR}: 操纵师附身（带黑屏/失明/各种禁令、限时、防虚空与环境致死回弹保护）。</li>
 *   <li>{@link ControlMode#SPLIT_PERSONALITY}: 双重人格第二人格接管主人格身体（无失明/黑屏、无环境免死、无倒计时、全功能自由操作）。</li>
 * </ul>
 */
public class InControlCCA implements RoleComponent, ServerTickingComponent {
    public static final ComponentKey<InControlCCA> KEY = ComponentRegistry.getOrCreate(
            ResourceLocation.fromNamespaceAndPath(Noellesroles.MOD_ID, "in_control"),
            InControlCCA.class);

    public enum ControlMode {
        NONE,
        MANIPULATOR,
        SPLIT_PERSONALITY;

        public static ControlMode byName(String name) {
            if (name == null || name.isEmpty()) {
                return NONE;
            }
            for (ControlMode m : values()) {
                if (m.name().equals(name)) {
                    return m;
                }
            }
            return NONE;
        }
    }

    public UUID controller;
    public Player player;
    public boolean isControlling = false;
    public ControlMode mode = ControlMode.NONE;
    public int controlTimer;

    // ==================== 远程输入状态 ====================
    private int inputBits = 0;
    private float inputYaw;
    private float inputPitch;
    private int inputFreshTicks = 0;
    private int pendingSlot = -1;
    private int jumpCooldown = 0;

    // ==================== 双重人格客户端预测校验状态 ====================
    private int lastClientMoveSeq = -1;
    private int moveFreshTicks = 0;
    private Vec3 lastAuthEndPos = null;

    // ==================== 防虚空（仅 MANIPULATOR 模式）：最近安全落点 ====================
    private boolean hasSafePos = false;
    private double safeX, safeY, safeZ;

    public InControlCCA(Player player) {
        this.player = player;
    }

    @Override
    public Player getPlayer() {
        return player;
    }

    @Override
    public boolean shouldSyncWith(ServerPlayer player) {
        return player == this.player
                || (this.controller != null && this.controller.equals(player.getUUID()));
    }

    public void sync() {
        KEY.sync(player);
    }

    @Override
    public void init() {
        this.controller = null;
        this.isControlling = false;
        this.mode = ControlMode.NONE;
        this.controlTimer = 0;
        resetTransientInputs();
        this.hasSafePos = false;
        sync();
    }

    @Override
    public void clear() {
        this.init();
    }

    private void resetTransientInputs() {
        this.inputBits = 0;
        this.inputFreshTicks = 0;
        this.pendingSlot = -1;
        this.jumpCooldown = 0;
        this.lastClientMoveSeq = -1;
        this.moveFreshTicks = 0;
        this.lastAuthEndPos = null;
    }

    public boolean isControlledBy(UUID uuid) {
        return isControlling && controller != null && controller.equals(uuid);
    }

    public boolean isSplitPersonalityControl() {
        return isControlling && mode == ControlMode.SPLIT_PERSONALITY;
    }

    public boolean isHazardProtected() {
        return isControlling && mode == ControlMode.MANIPULATOR;
    }

    /**
     * 开启双重人格远程控制（第二人格接管第一人格身体）。
     */
    public void startSplitPersonalityControl(UUID controllerUuid) {
        if (controllerUuid == null || controllerUuid.equals(player.getUUID())) {
            return;
        }
        this.controller = controllerUuid;
        this.isControlling = true;
        this.mode = ControlMode.SPLIT_PERSONALITY;
        this.controlTimer = 0;
        this.hasSafePos = false;
        resetTransientInputs();
        this.inputYaw = player.getYRot();
        this.inputPitch = player.getXRot();
        this.lastAuthEndPos = player.position();
        sync();
    }

    /**
     * 结束双重人格远程控制（交回第一人格）。
     */
    public void stopSplitPersonalityControl() {
        if (this.mode != ControlMode.SPLIT_PERSONALITY && !this.isControlling) {
            return;
        }
        if (this.mode == ControlMode.SPLIT_PERSONALITY) {
            if (player instanceof ServerPlayer sp) {
                if (sp.isUsingItem()) {
                    sp.releaseUsingItem();
                }
                sp.setShiftKeyDown(false);
                sp.setSprinting(false);
            }
            this.controller = null;
            this.isControlling = false;
            this.mode = ControlMode.NONE;
            this.controlTimer = 0;
            resetTransientInputs();
            sync();
        }
    }

    /**
     * 解析发送者当前正在远程操控的宿主玩家（兼容操纵师与双重人格）。
     */
    public static ServerPlayer resolveControlledHost(ServerPlayer sender) {
        if (sender == null || !(sender.level() instanceof net.minecraft.server.level.ServerLevel serverLevel)) {
            return null;
        }
        ManipulatorRoleData manipulatorData = RoleData.getNullable(ManipulatorRoleData.class, sender);
        if (manipulatorData != null && manipulatorData.isControlling && manipulatorData.target != null) {
            return serverLevel.getServer().getPlayerList().getPlayer(manipulatorData.target);
        }
        SplitPersonalityComponent spc = SplitPersonalityComponent.KEY.get(sender);
        if (spc != null && spc.isSecondPersonality() && spc.isSecondControllingMain()) {
            UUID mainId = spc.getMainPersonality();
            return mainId != null ? serverLevel.getServer().getPlayerList().getPlayer(mainId) : null;
        }
        return null;
    }

    public void applyControlInput(int bits, float yaw, float pitch) {
        applyControlInput(bits, yaw, pitch, -1);
    }

    private static float readStamina(ServerPlayer sp) {
        return sp instanceof PlayerStaminaGetter sg ? sg.starrailexpress$getStamina() : -1f;
    }

    private static boolean hasEnoughStaminaToSprint(ServerPlayer sp) {
        if (sp.hasEffect(ModEffects.MOVE_BANED) || ModEffects.hasInfiniteStamina(sp)) {
            return !sp.hasEffect(ModEffects.MOVE_BANED);
        }
        SREGameWorldComponent gw = SREGameWorldComponent.KEY.get(sp.level());
        SRERole role = gw != null ? gw.getRole(sp) : null;
        if (role == null || role.getMaxSprintTime(sp) == Integer.MAX_VALUE) {
            return true;
        }
        return !(sp instanceof PlayerStaminaGetter sg) || sg.starrailexpress$getStamina() > 0.0f;
    }

    private void sendCorrectionToController(ServerPlayer sp, int ackSeq) {
        ServerPlayer ctrl = controller();
        if (ctrl == null) {
            return;
        }
        Vec3 v = sp.getDeltaMovement();
        ServerPlayNetworking.send(ctrl, new RemoteControlHostSyncS2CPacket(
                sp.getX(), sp.getY(), sp.getZ(),
                v.x, v.y, v.z,
                sp.getYRot(), sp.getXRot(),
                sp.isShiftKeyDown(), sp.isSprinting(),
                sp.getInventory().selected,
                ackSeq, true, readStamina(sp)));
    }

    /**
     * 接收并校验副人格客户端的本地预测移动状态（主线程执行）。
     */
    public void applyPredictedMove(ServerPlayer sp, SplitPersonalityMoveC2SPacket pkt) {
        if (!isControlling || mode != ControlMode.SPLIT_PERSONALITY || sp == null) {
            return;
        }
        if (!Double.isFinite(pkt.x()) || !Double.isFinite(pkt.y()) || !Double.isFinite(pkt.z())
                || !Double.isFinite(pkt.vx()) || !Double.isFinite(pkt.vy()) || !Double.isFinite(pkt.vz())
                || !Float.isFinite(pkt.yaw()) || !Float.isFinite(pkt.pitch())) {
            sendCorrectionToController(sp, pkt.seq());
            return;
        }
        if (lastClientMoveSeq >= 0 && pkt.seq() <= lastClientMoveSeq && (lastClientMoveSeq - pkt.seq()) < 1000) {
            return;
        }

        // 若上次 tick 结束到本包到达期间宿主体被外部传送/击退，先纠偏控制端
        if (lastAuthEndPos != null && sp.position().distanceToSqr(lastAuthEndPos) > 0.25) {
            lastClientMoveSeq = pkt.seq();
            lastAuthEndPos = sp.position();
            sendCorrectionToController(sp, pkt.seq());
            return;
        }

        float clampedPitch = Mth.clamp(pkt.pitch(), -90.0f, 90.0f);
        this.inputYaw = pkt.yaw();
        this.inputPitch = clampedPitch;
        this.inputBits = pkt.movementBits();
        this.moveFreshTicks = 6;
        this.lastClientMoveSeq = pkt.seq();

        sp.setYRot(pkt.yaw());
        sp.setYHeadRot(pkt.yaw());
        sp.setXRot(clampedPitch);

        if (pkt.selectedSlot() >= 0 && pkt.selectedSlot() < 9 && sp.getInventory().selected != pkt.selectedSlot()) {
            sp.getInventory().selected = pkt.selectedSlot();
            sp.connection.send(new ClientboundSetCarriedItemPacket(pkt.selectedSlot()));
        }

        boolean moveBaned = sp.hasEffect(ModEffects.MOVE_BANED);
        boolean sneak = !moveBaned && pkt.sneaking();
        boolean sprint = !moveBaned && pkt.sprinting() && !sneak && !sp.isUsingItem() && hasEnoughStaminaToSprint(sp);
        sp.setShiftKeyDown(sneak);
        sp.setSprinting(sprint);

        boolean useHeld = (pkt.movementBits() & ManipulatorControlInputC2SPacket.BIT_USE) != 0;
        if (!useHeld) {
            if (sp.isUsingItem()) {
                sp.releaseUsingItem();
            }
            if (sp.getMainHandItem().is(pro.fazeclan.river.stupid_express.constants.SEItems.FLAMETHROWER)) {
                unregisterFlameWatcher(sp);
            }
        }

        if (moveBaned) {
            lastAuthEndPos = sp.position();
            if (sp.distanceToSqr(pkt.x(), pkt.y(), pkt.z()) > 0.04) {
                sendCorrectionToController(sp, pkt.seq());
            }
            return;
        }

        Vec3 before = sp.position();
        Vec3 reqDelta = new Vec3(pkt.x() - before.x, pkt.y() - before.y, pkt.z() - before.z);
        double horizDistSqr = reqDelta.x * reqDelta.x + reqDelta.z * reqDelta.z;
        float speed = Math.max(0.15f, sp.getSpeed());
        double maxHoriz = speed * 12.0 + 0.85;
        if (horizDistSqr > maxHoriz * maxHoriz || reqDelta.y > 1.65 || reqDelta.y < -4.5) {
            lastAuthEndPos = before;
            sendCorrectionToController(sp, pkt.seq());
            return;
        }

        sp.move(MoverType.SELF, reqDelta);
        Vec3 actual = sp.position();
        sp.setDeltaMovement(pkt.vx(), pkt.vy(), pkt.vz());
        sp.setOnGround(actual.y < before.y ? sp.onGround() : pkt.onGround());
        sp.hasImpulse = true;

        if (sp.onGround() || sp.isInWater() || sp.onClimbable()) {
            sp.fallDistance = 0f;
        } else if (actual.y < before.y) {
            sp.fallDistance += (float) (before.y - actual.y);
        }
        sp.checkInsideBlocks();

        lastAuthEndPos = actual;

        // 宿主体发生碰撞阻挡导致偏差超过 0.3 格时通知客户端纠偏
        if (actual.distanceToSqr(pkt.x(), pkt.y(), pkt.z()) > 0.09) {
            sendCorrectionToController(sp, pkt.seq());
        }
    }

    /**
     * 处理副人格发送的精确方块/实体/物品交互及背包槽位操作。
     */
    public void handleRemoteInteract(ServerPlayer sp, SplitPersonalityInteractC2SPacket pkt) {
        if (!isControlling || mode != ControlMode.SPLIT_PERSONALITY || sp == null || pkt == null) {
            return;
        }
        float clampedPitch = Mth.clamp(pkt.pitch(), -90.0f, 90.0f);
        this.inputYaw = pkt.yaw();
        this.inputPitch = clampedPitch;

        switch (pkt.kind()) {
            case USE_BLOCK -> {
                sp.setYRot(pkt.yaw());
                sp.setYHeadRot(pkt.yaw());
                sp.setXRot(clampedPitch);
                if (sp.getEyePosition().distanceToSqr(Vec3.atCenterOf(pkt.blockPos())) > 49.0) {
                    return;
                }
                InteractionHand hand = pkt.hand();
                ItemStack held = sp.getItemInHand(hand);
                InteractionResult blockRes = sp.gameMode.useItemOn(
                        sp, sp.serverLevel(), held, hand, pkt.toBlockHitResult());
                if (blockRes.consumesAction()) {
                    sp.swing(hand, true);
                    return;
                }
                if (hand == InteractionHand.MAIN_HAND
                        && held.is(pro.fazeclan.river.stupid_express.constants.SEItems.FLAMETHROWER)) {
                    pro.fazeclan.river.stupid_express.role.arsonist.FlamethrowerGun.tryUse(sp);
                    registerFlameWatcher(sp);
                    return;
                }
                if (!held.isEmpty() && !held.is(TMMItemTags.GUNS)) {
                    InteractionResult itemRes = sp.gameMode.useItem(sp, sp.serverLevel(), held, hand);
                    if (itemRes.consumesAction() && !(held.getItem() instanceof KnifeItem)) {
                        sp.swing(hand, true);
                    }
                }
            }
            case USE_ENTITY -> {
                sp.setYRot(pkt.yaw());
                sp.setYHeadRot(pkt.yaw());
                sp.setXRot(clampedPitch);
                Entity target = pkt.entityId() >= 0 ? sp.serverLevel().getEntity(pkt.entityId()) : null;
                InteractionHand hand = pkt.hand();
                ItemStack held = sp.getItemInHand(hand);
                if (target != null && sp.distanceToSqr(target) <= 36.0) {
                    InteractionResult res = pkt.hasHitLocation()
                            ? target.interactAt(sp, pkt.toHitVec(), hand)
                            : InteractionResult.PASS;
                    if (!res.consumesAction()) {
                        res = sp.interactOn(target, hand);
                    }
                    if (res.consumesAction()) {
                        sp.swing(hand, true);
                        return;
                    }
                }
                if (!held.isEmpty() && !held.is(TMMItemTags.GUNS)) {
                    InteractionResult itemRes = sp.gameMode.useItem(sp, sp.serverLevel(), held, hand);
                    if (itemRes.consumesAction() && !(held.getItem() instanceof KnifeItem)) {
                        sp.swing(hand, true);
                    }
                }
            }
            case USE_ITEM -> {
                sp.setYRot(pkt.yaw());
                sp.setYHeadRot(pkt.yaw());
                sp.setXRot(clampedPitch);
                InteractionHand hand = pkt.hand();
                ItemStack held = sp.getItemInHand(hand);
                if (hand == InteractionHand.MAIN_HAND
                        && held.is(pro.fazeclan.river.stupid_express.constants.SEItems.FLAMETHROWER)) {
                    pro.fazeclan.river.stupid_express.role.arsonist.FlamethrowerGun.tryUse(sp);
                    registerFlameWatcher(sp);
                    return;
                }
                if (!held.isEmpty()) {
                    InteractionResult itemRes = sp.gameMode.useItem(sp, sp.serverLevel(), held, hand);
                    if (itemRes.consumesAction() && !(held.getItem() instanceof KnifeItem)) {
                        sp.swing(hand, true);
                    }
                }
            }
            case INVENTORY_CLICK -> {
                if (sp.hasEffect(ModEffects.INVENTORY_BANED)) {
                    return;
                }
                int slotId = pkt.slotId();
                if (slotId != -999 && (slotId < 0 || slotId >= sp.inventoryMenu.slots.size())) {
                    return;
                }
                ClickType clickType = pkt.clickType();
                sp.inventoryMenu.clicked(slotId, pkt.button(), clickType, sp);
                sp.inventoryMenu.broadcastChanges();
                ServerPlayer ctrl = controller();
                if (ctrl != null) {
                    SplitPersonalityComponent.KEY.get(sp).sendInventoryAndCooldownsToSecond(sp, ctrl, true);
                }
            }
        }
    }

    /**
     * 接收远程操控端下发的移动输入与朝向。
     */
    public void applyControlInput(int bits, float yaw, float pitch, int selectedSlot) {
        this.inputBits = bits;
        this.inputYaw = yaw;
        this.inputPitch = Mth.clamp(pitch, -90.0f, 90.0f);
        this.inputFreshTicks = 5;
        if (selectedSlot >= 0 && selectedSlot < 9) {
            this.pendingSlot = selectedSlot;
        }
    }

    /**
     * 处理远程操控端发送的即时离散动作。
     */
    public void handleRemoteAction(ServerPlayer sp, RemoteControlActionC2SPacket packet) {
        if (!isControlling || sp == null) {
            return;
        }
        float clampedPitch = Mth.clamp(packet.pitch(), -90.0f, 90.0f);
        this.inputYaw = packet.yaw();
        this.inputPitch = clampedPitch;
        sp.setYRot(packet.yaw());
        sp.setYHeadRot(packet.yaw());
        sp.setYBodyRot(packet.yaw());
        sp.setXRot(clampedPitch);

        switch (packet.action()) {
            case SELECT_SLOT -> {
                int slot = packet.extra();
                if (slot >= 0 && slot < 9) {
                    sp.getInventory().selected = slot;
                    sp.connection.send(new ClientboundSetCarriedItemPacket(slot));
                }
            }
            case ATTACK -> {
                Entity target = packet.targetEntityId() >= 0
                        ? sp.serverLevel().getEntity(packet.targetEntityId())
                        : null;
                if (sp.getMainHandItem().getItem() instanceof KnifeItem && target != null) {
                    KnifeStabPayload.Receiver.stab(sp, target.getId());
                } else {
                    if (target != null && target.isAlive() && sp.distanceToSqr(target) <= 25.0) {
                        sp.attack(target);
                    }
                    sp.swing(InteractionHand.MAIN_HAND, true);
                }
            }
            case KNIFE_STAB -> {
                if (packet.targetEntityId() >= 0) {
                    KnifeStabPayload.Receiver.stab(sp, packet.targetEntityId());
                }
            }
            case GUN_SHOOT -> {
                GunShootPayload.Receiver.shoot(sp, packet.targetEntityId());
            }
            case USE_START -> {
                ItemStack mainHand = sp.getMainHandItem();
                if (mainHand.is(TMMItemTags.GUNS)) {
                    GunShootPayload.Receiver.shoot(sp, packet.targetEntityId());
                    return;
                }
                if (packet.targetEntityId() >= 0) {
                    Entity target = sp.serverLevel().getEntity(packet.targetEntityId());
                    if (target != null && sp.distanceToSqr(target) <= 25.0) {
                        InteractionResult entityResult = sp.interactOn(target, InteractionHand.MAIN_HAND);
                        if (entityResult.consumesAction()) {
                            sp.swing(InteractionHand.MAIN_HAND, true);
                            return;
                        }
                    }
                }
                double reach = 4.5;
                Vec3 eye = sp.getEyePosition();
                Vec3 look = sp.getViewVector(1.0f);
                Vec3 end = eye.add(look.scale(reach));
                BlockHitResult hit = sp.level().clip(new ClipContext(eye, end,
                        ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, sp));
                if (hit.getType() == HitResult.Type.BLOCK) {
                    InteractionResult blockResult = sp.gameMode.useItemOn(
                            sp, sp.serverLevel(), mainHand, InteractionHand.MAIN_HAND, hit);
                    if (blockResult.consumesAction()) {
                        sp.swing(InteractionHand.MAIN_HAND, true);
                        return;
                    }
                }
                // 喷火枪是持续使用物品，要走数据侧入口，否则只会触发一次空的 use()。
                if (mainHand.is(pro.fazeclan.river.stupid_express.constants.SEItems.FLAMETHROWER)) {
                    pro.fazeclan.river.stupid_express.role.arsonist.FlamethrowerGun.tryUse(sp);
                    // 操控者的客户端看不到这具身体的数据，注册进来后由服务端补发燃料与装填读数。
                    registerFlameWatcher(sp);
                    return;
                }
                if (!mainHand.isEmpty()) {
                    InteractionResult itemResult = sp.gameMode.useItem(
                            sp, sp.serverLevel(), mainHand, InteractionHand.MAIN_HAND);
                    if (itemResult.consumesAction() && !(mainHand.getItem() instanceof KnifeItem)) {
                        sp.swing(InteractionHand.MAIN_HAND, true);
                    }
                }
            }
            case USE_RELEASE -> {
                if (sp.isUsingItem()) {
                    sp.releaseUsingItem();
                }
                // 喷火枪不消耗扳机边沿，松手要显式通知服务端开始装填。
                if (sp.getMainHandItem().is(pro.fazeclan.river.stupid_express.constants.SEItems.FLAMETHROWER)) {
                    pro.fazeclan.river.stupid_express.role.arsonist.FlamethrowerGun.onHolderStopped(sp);
                }
            }
            case DROP_ONE -> sp.drop(false);
            case DROP_ALL -> sp.drop(true);
            case SWAP_OFFHAND -> {
                ItemStack main = sp.getItemInHand(InteractionHand.MAIN_HAND);
                ItemStack off = sp.getItemInHand(InteractionHand.OFF_HAND);
                sp.setItemInHand(InteractionHand.MAIN_HAND, off);
                sp.setItemInHand(InteractionHand.OFF_HAND, main);
                sp.stopUsingItem();
            }
            case USE_ABILITY -> RoleSkill.beginUseIgnoreSkillBannedEffects(sp);
        }
    }

    /** 让操控者接收这具身体喷火枪的燃料 / 装填读数。 */
    private void registerFlameWatcher(ServerPlayer host) {
        ServerPlayer viewer = controller();
        if (viewer == null) return;
        pro.fazeclan.river.stupid_express.role.arsonist.SimpleFlamethrowerState.addListener(host, viewer);
    }

    /** 松开扳机后不再需要这份读数；同时通知服务端开始装填并清掉残留燃烧值。 */
    private void unregisterFlameWatcher(ServerPlayer host) {
        ServerPlayer viewer = controller();
        if (viewer != null) {
            pro.fazeclan.river.stupid_express.role.arsonist.SimpleFlamethrowerState.removeListener(viewer);
        }
        pro.fazeclan.river.stupid_express.role.arsonist.SimpleFlamethrowerState
                .onRemoteRelease(host);
    }

    /** 当前操控这具身体的玩家（操纵师或双重人格），未处于操控状态时为 null。 */
    public ServerPlayer controller() {
        if (controller == null || !(player.level() instanceof net.minecraft.server.level.ServerLevel level)) {
            return null;
        }
        return level.getServer().getPlayerList().getPlayer(controller);
    }

    /**
     * 将被操控者弹回最近的安全落点并清零速度（仅限操纵师模式防自杀）。
     */
    public void bounceToSafe() {
        if (!isHazardProtected() || !(player instanceof ServerPlayer sp)) {
            return;
        }
        sp.setDeltaMovement(0, 0, 0);
        sp.fallDistance = 0;
        if (hasSafePos) {
            sp.teleportTo(safeX, safeY, safeZ);
            sp.connection.teleport(safeX, safeY, safeZ, sp.getYRot(), sp.getXRot());
        }
    }

    /**
     * 若该玩家当前正处于操纵师的危险环境豁免控制中，则将其弹回安全落点并返回 {@code true}。
     */
    public static boolean bounceBackIfControlled(Player player) {
        if (player == null) {
            return false;
        }
        InControlCCA cca = KEY.maybeGet(player).orElse(null);
        if (cca == null || !cca.isHazardProtected()) {
            return false;
        }
        cca.bounceToSafe();
        return true;
    }

    public static final Set<ResourceLocation> HAZARD_DEATHS = Set.of(
            GameConstants.DeathReasons.FELL_OUT_OF_TRAIN,
            GameConstants.DeathReasons.FALL_DAMAGE,
            GameConstants.DeathReasons.CANNOT_SWIM,
            GameConstants.DeathReasons.DROWNED,
            GameConstants.DeathReasons.LAVA,
            GameConstants.DeathReasons.FROZEN,
            GameConstants.DeathReasons.DEATH_IN_DARKNESS,
            GameConstants.DeathReasons.MANHOLE_SUFFOCATION,
            GameConstants.DeathReasons.STALACTITE_IMPALE,
            GameConstants.DeathReasons.BOULDER_CRUSH,
            GameConstants.DeathReasons.LOG_CRUSH,
            GameConstants.DeathReasons.INCINERATOR_PUSHED,
            GameConstants.DeathReasons.FLAMETHROWER_BURNED,
            GameConstants.DeathReasons.THIRST,
            GameConstants.DeathReasons.STARVED,
            GameConstants.DeathReasons.DRY_DEATH,
            GameConstants.DeathReasons.SELF_LOST,
            GameConstants.DeathReasons.ANCIENT_BITE);

    public static void registerEvents() {
        AllowPlayerDeathWithKiller.EVENT.register((victim, killer, deathReason) -> {
            if (!(victim instanceof ServerPlayer)) {
                return true;
            }
            return !blockHazardDeathIfControlled(victim, deathReason);
        });
    }

    public static boolean blockHazardDeathIfControlled(Player victim, ResourceLocation deathReason) {
        if (victim == null || !isHazardDeath(deathReason)) {
            return false;
        }
        InControlCCA cca = KEY.maybeGet(victim).orElse(null);
        if (cca == null || !cca.isHazardProtected()) {
            return false;
        }
        cca.bounceToSafe();
        return true;
    }

    public static boolean isHazardDeath(ResourceLocation reason) {
        return reason != null && HAZARD_DEATHS.contains(reason);
    }

    @Override
    public void readFromSyncNbt(CompoundTag compoundTag, HolderLookup.Provider provider) {
        isControlling = compoundTag.getBoolean("isControlling");
        controlTimer = compoundTag.getInt("controlTimer");
        mode = ControlMode.byName(compoundTag.getString("controlMode"));
        if (isControlling && mode == ControlMode.NONE) {
            mode = ControlMode.MANIPULATOR;
        }
        if (compoundTag.hasUUID("controller")) {
            controller = compoundTag.getUUID("controller");
        } else {
            controller = null;
        }
    }

    @Override
    public void writeToSyncNbt(CompoundTag compoundTag, HolderLookup.Provider provider) {
        compoundTag.putBoolean("isControlling", isControlling);
        compoundTag.putInt("controlTimer", controlTimer);
        compoundTag.putString("controlMode", mode.name());
        if (controller != null) {
            compoundTag.putUUID("controller", controller);
        }
    }

    public void stopControl() {
        if (isHazardProtected() && this.player.fallDistance > 3) {
            bounceToSafe();
        }
        this.isControlling = false;
        this.controlTimer = 0;
        this.controller = null;
        this.mode = ControlMode.NONE;
        if (this.player != null) {
            this.player.displayClientMessage(Component.translatable("message.noellesroles.manipulator.control_ended")
                    .withStyle(ChatFormatting.GREEN), true);
        }
        this.init();
        this.sync();
    }

    public void stopControlFromUpstream(boolean isTimeout) {
        if (this.mode == ControlMode.SPLIT_PERSONALITY) {
            this.stopSplitPersonalityControl();
            return;
        }
        if (this.controller != null) {
            if ((player instanceof ServerPlayer sp)) {
                var controller_p = sp.level().getPlayerByUUID(this.controller);
                if (controller_p != null) {
                    var controllerComponent = RoleData.getNullable(ManipulatorRoleData.class, controller_p);
                    if (controllerComponent != null) {
                        controllerComponent.stopControl(isTimeout);
                        this.controller = null;
                    }
                }
            }
        }
        this.stopControl();
        this.init();
    }

    @Override
    public void serverTick() {
        if (!GameUtils.isPlayerAliveAndSurvival(player)) {
            if (this.isControlling) {
                if (this.mode == ControlMode.SPLIT_PERSONALITY) {
                    this.stopSplitPersonalityControl();
                } else {
                    this.stopControlFromUpstream(false);
                }
            }
            return;
        }
        if (!isControlling) {
            return;
        }

        // 双重人格模式：无黑屏/禁令，无计时器，仅校验共享关系仍有效
        if (mode == ControlMode.SPLIT_PERSONALITY) {
            if (!(player instanceof ServerPlayer sp)) {
                return;
            }
            SplitPersonalityComponent spc = SplitPersonalityComponent.KEY.get(sp);
            if (spc == null || !spc.isSecondControllingMain()
                    || controller == null || !controller.equals(spc.getSecondPersonality())
                    || sp.serverLevel().getServer().getPlayerList().getPlayer(controller) == null) {
                stopSplitPersonalityControl();
                return;
            }
            tickSplitPersonalityHost(sp);
            return;
        }

        // 兼容旧 MANIPULATOR 模式
        if (mode == ControlMode.NONE) {
            mode = ControlMode.MANIPULATOR;
        }
        if (controlTimer > 0) {
            player.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 10, 0, true, false, true));
            player.addEffect(new MobEffectInstance(ModEffects.BLACK_MONITOR, 10, 0, true, false, true));
            player.addEffect(new MobEffectInstance(ModEffects.MOVE_BANED, 10, 0, true, false, true));
            player.addEffect(new MobEffectInstance(ModEffects.USED_BANED, 10, 0, true, false, true));
            player.addEffect(new MobEffectInstance(ModEffects.INVENTORY_BANED, 10, 0, true, false, true));
            player.addEffect(new MobEffectInstance(ModEffects.TURN_BANED, 10, 0, true, false, true));
            player.addEffect(new MobEffectInstance(ModEffects.SKILL_BANED, 10, 0, true, false, true));

            if (player instanceof ServerPlayer sp) {
                driveMovement(sp);
            }

            --controlTimer;
            if (controlTimer % 20 == 0) {
                sync();
            }
        }

        if (controlTimer <= 0) {
            this.stopControlFromUpstream(true);
        }
    }

    private void tickSplitPersonalityHost(ServerPlayer sp) {
        if (moveFreshTicks > 0) {
            moveFreshTicks--;
        } else {
            sp.setShiftKeyDown(false);
            sp.setSprinting(false);
            if (!sp.onGround() && !sp.isNoGravity()) {
                Vec3 v = sp.getDeltaMovement();
                double vy = (v.y - 0.08) * 0.98;
                sp.setDeltaMovement(v.x * 0.91, vy, v.z * 0.91);
                sp.move(MoverType.SELF, sp.getDeltaMovement());
            }
        }

        if (lastAuthEndPos != null && sp.position().distanceToSqr(lastAuthEndPos) > 0.25) {
            sendCorrectionToController(sp, Math.max(0, lastClientMoveSeq));
        }
        lastAuthEndPos = sp.position();

        Vec3 v = sp.getDeltaMovement();
        ServerPlayNetworking.send(sp, new RemoteControlHostSyncS2CPacket(
                sp.getX(), sp.getY(), sp.getZ(),
                v.x, v.y, v.z,
                sp.getYRot(), sp.getXRot(),
                sp.isShiftKeyDown(), sp.isSprinting(),
                sp.getInventory().selected,
                0, false, readStamina(sp)));
    }

    /**
     * 使用原版物理（移动属性、疾跑、潜行、跳跃、水中、梯子、方块摩擦、重力）驱动宿主体移动，
     * 并下发平滑同步包给宿主客户端。
     */
    private void driveMovement(ServerPlayer sp) {
        if (isHazardProtected()) {
            if (!hasSafePos) {
                hasSafePos = true;
                safeX = sp.getX();
                safeY = sp.getY();
                safeZ = sp.getZ();
            }
            if (sp.onGround() && sp.getY() > sp.level().getMinBuildHeight() + 1
                    && !sp.isInWater() && !sp.isUnderWater() && !sp.isInLava()) {
                hasSafePos = true;
                safeX = sp.getX();
                safeY = sp.getY();
                safeZ = sp.getZ();
            }
        }

        boolean fresh = inputFreshTicks > 0;
        if (fresh) {
            sp.setYRot(inputYaw);
            sp.setYHeadRot(inputYaw);
            sp.setYBodyRot(inputYaw);
            sp.setXRot(inputPitch);
        }

        if (pendingSlot >= 0 && pendingSlot < 9) {
            if (sp.getInventory().selected != pendingSlot) {
                sp.getInventory().selected = pendingSlot;
                sp.connection.send(new ClientboundSetCarriedItemPacket(pendingSlot));
            }
            pendingSlot = -1;
        }

        boolean sneak = fresh && (inputBits & ManipulatorControlInputC2SPacket.BIT_SNEAK) != 0;
        boolean forwardPressed = fresh && (inputBits & ManipulatorControlInputC2SPacket.BIT_FORWARD) != 0;
        boolean sprint = fresh && (inputBits & ManipulatorControlInputC2SPacket.BIT_SPRINT) != 0
                && forwardPressed && !sneak && !sp.isUsingItem();
        boolean jumpHeld = fresh && (inputBits & ManipulatorControlInputC2SPacket.BIT_JUMP) != 0;
        boolean useHeld = fresh && (inputBits & ManipulatorControlInputC2SPacket.BIT_USE) != 0;

        sp.setShiftKeyDown(sneak);
        sp.setSprinting(sprint);

        if (!useHeld) {
            if (sp.isUsingItem()) sp.releaseUsingItem();
            // 真正松开扳机走的是移动输入这条链路：喷火枪要在这里停火并进入装填。
            if (sp.getMainHandItem().is(pro.fazeclan.river.stupid_express.constants.SEItems.FLAMETHROWER)) {
                unregisterFlameWatcher(sp);
            }
        }

        float forward = 0f;
        float strafe = 0f;
        if (fresh) {
            if ((inputBits & ManipulatorControlInputC2SPacket.BIT_FORWARD) != 0) forward += 1f;
            if ((inputBits & ManipulatorControlInputC2SPacket.BIT_BACK) != 0) forward -= 1f;
            if ((inputBits & ManipulatorControlInputC2SPacket.BIT_LEFT) != 0) strafe += 1f;
            if ((inputBits & ManipulatorControlInputC2SPacket.BIT_RIGHT) != 0) strafe -= 1f;
        }

        if (sneak) {
            forward *= 0.3f;
            strafe *= 0.3f;
        }
        if (sp.isUsingItem()) {
            forward *= 0.2f;
            strafe *= 0.2f;
        }
        float lenSq = forward * forward + strafe * strafe;
        if (lenSq > 1.0f) {
            float inv = Mth.invSqrt(lenSq);
            forward *= inv;
            strafe *= inv;
        }

        if (jumpCooldown > 0) {
            jumpCooldown--;
        }
        if (!jumpHeld) {
            jumpCooldown = 0;
        }

        boolean inWater = sp.isInWater();
        boolean onClimbable = sp.onClimbable();
        BlockPos groundPos = sp.getBlockPosBelowThatAffectsMyMovement();
        float blockFriction = sp.onGround()
                ? sp.level().getBlockState(groundPos).getBlock().getFriction()
                : 0.91f;

        if (jumpHeld) {
            if (inWater) {
                sp.setDeltaMovement(sp.getDeltaMovement().add(0, 0.04, 0));
            } else if (sp.onGround() && jumpCooldown == 0) {
                sp.jumpFromGround();
                jumpCooldown = 10;
            }
        }

        float baseSpeed = sp.getSpeed();
        if (baseSpeed <= 0f) {
            baseSpeed = 0.1f;
        }
        float accel;
        if (inWater) {
            accel = 0.02f;
        } else if (sp.onGround()) {
            float denom = blockFriction * blockFriction * blockFriction;
            accel = baseSpeed * (0.21600002f / Math.max(0.01f, denom));
        } else {
            accel = sp.isSprinting() ? 0.026f : 0.02f;
        }

        sp.moveRelative(accel, new Vec3(strafe, 0, forward));

        if (onClimbable) {
            Vec3 v = sp.getDeltaMovement();
            double vy = v.y;
            if (jumpHeld || sp.horizontalCollision) {
                vy = 0.2;
            } else if (sneak) {
                vy = Math.max(vy, 0.0);
            } else {
                vy = Math.max(vy, -0.15);
            }
            sp.setDeltaMovement(Mth.clamp(v.x, -0.15, 0.15), vy, Mth.clamp(v.z, -0.15, 0.15));
        }

        Vec3 preMove = sp.getDeltaMovement();
        sp.move(MoverType.SELF, preMove);

        Vec3 postMove = sp.getDeltaMovement();
        double vx = postMove.x;
        double vy = postMove.y;
        double vz = postMove.z;

        if (sp.onGround() || inWater || onClimbable) {
            sp.fallDistance = 0f;
        } else if (vy < 0) {
            sp.fallDistance += (float) (-vy);
        }

        if (inWater) {
            vx *= 0.8;
            vy = (vy - 0.02) * 0.8;
            vz *= 0.8;
        } else {
            float drag = sp.onGround() ? blockFriction * 0.91f : 0.91f;
            vx *= drag;
            vz *= drag;
            if (!sp.isNoGravity()) {
                vy -= 0.08;
            }
            vy *= 0.98;
        }

        sp.setDeltaMovement(vx, vy, vz);
        sp.hasImpulse = true;

        if (isHazardProtected() && (sp.isInWater() || sp.isUnderWater() || sp.isInLava())) {
            bounceToSafe();
        }

        ServerPlayNetworking.send(sp, new RemoteControlHostSyncS2CPacket(
                sp.getX(), sp.getY(), sp.getZ(),
                vx, vy, vz,
                sp.getYRot(), sp.getXRot(),
                sp.isShiftKeyDown(), sp.isSprinting(),
                sp.getInventory().selected));

        if (inputFreshTicks > 0) {
            inputFreshTicks--;
        }
    }

    @Override
    public void writeToNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
    }

    @Override
    public void readFromNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
    }
}
