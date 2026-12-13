package org.agmas.noellesroles.role_data.vigilante;

import io.wifi.starrailexpress.api.data.RoleDataContext;
import io.wifi.starrailexpress.api.impl.SimpleRoleData;
import io.wifi.starrailexpress.cca.AreasWorldComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerPsychoComponent;
import io.wifi.starrailexpress.game.GameUtils;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.game.roles.SmallRoleJump;
import org.agmas.noellesroles.role.vigilante.OdmScoutPhysics;
import org.agmas.noellesroles.role.vigilante.OdmScoutRole;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** 微型调查兵职业数据：同步开关变身、小型模式、疯魔特异态、双钢索锚点、瓦斯与冷却。 */
public class OdmScoutRoleData extends SimpleRoleData {
    public static final ResourceLocation SCALE_ID = Noellesroles.id("odm_scout_scale");

    public boolean miniMode;
    private final SmallRoleJump mapJump = new SmallRoleJump();
    public int transformTicks;
    public boolean transformToMini;
    public boolean psychoActive;
    public int psychoComboStep;

    public boolean grappling;
    public boolean boostHolding;
    public double leftAnchorX;
    public double leftAnchorY;
    public double leftAnchorZ;
    public double rightAnchorX;
    public double rightAnchorY;
    public double rightAnchorZ;

    public float gas = OdmScoutPhysics.MAX_GAS;
    public int boostSmokeTicks;
    public int infiniteGasTicks;
    public int surgeBuffTicks;
    public int bladeDanceTicks;
    public int sharpBladeTicks;
    public int bladeCooldownTicks;
    public int bladeDanceCooldownTicks;

    public boolean prePsychoMiniMode;
    public ItemStack savedChestItem = ItemStack.EMPTY;
    public long lastSwingGameTime = -100L;
    public long lastDirectAttackGameTime = -100L;
    public long lastOdmUseGameTime = -100L;
    public int slashFlip;

    private int grappleTicks;
    private int syncThrottleTick;
    private boolean appliedNoGravity;
    private long lastAirHopGameTime = -100L;
    private long lastGroundTakeoffTime = -100L;
    private long bladeCooldownUntil;
    private long bladeDanceCooldownUntil;
    private long psychoSwingCooldownUntil;
    private final Map<UUID, Long> bumpCooldowns = new HashMap<>();
    private long psychoComboResetAt;
    /** 小型模式剩余时间（tick）。 */
    public int miniModeTicks;
    public boolean autoTransform;
    public OdmScoutRoleData(RoleDataContext context) {
        super(context);
    }

    /** 全体客户端可见，用于渲染钢索、变身蒸汽与旋转刀光。 */
    @Override
    public boolean shouldSyncWith(ServerPlayer player) {
        return true;
    }

    @Override
    public void init() {
        if (!(player instanceof ServerPlayer sp)) {
            return;
        }
        miniModeTicks = 0;
        autoTransform = false;
        transformTicks = 0;
        transformToMini = false;
        psychoActive = false;
        psychoComboStep = 0;
        prePsychoMiniMode = false;
        savedChestItem = ItemStack.EMPTY;
        grappling = false;
        boostHolding = false;
        gas = OdmScoutPhysics.MAX_GAS;
        boostSmokeTicks = 0;
        infiniteGasTicks = 0;
        surgeBuffTicks = 0;
        bladeDanceTicks = 0;
        sharpBladeTicks = 0;
        bladeCooldownTicks = 0;
        bladeDanceCooldownTicks = 0;
        bladeCooldownUntil = 0L;
        bladeDanceCooldownUntil = 0L;
        psychoSwingCooldownUntil = 0L;
        psychoComboResetAt = 0L;
        lastSwingGameTime = -100L;
        lastDirectAttackGameTime = -100L;
        lastOdmUseGameTime = -100L;
        slashFlip = 0;
        grappleTicks = 0;
        bumpCooldowns.clear();
        removeScale(sp);
        sync();
    }

    @Override
    public void clear() {
        if (!(player instanceof ServerPlayer sp)) {
            return;
        }
        stopGrapple(sp, false);
        miniMode = false;
        transformTicks = 0;
        transformToMini = false;
        psychoActive = false;
        psychoComboStep = 0;
        prePsychoMiniMode = false;
        savedChestItem = ItemStack.EMPTY;
        boostHolding = false;
        boostSmokeTicks = 0;
        infiniteGasTicks = 0;
        surgeBuffTicks = 0;
        bladeDanceTicks = 0;
        sharpBladeTicks = 0;
        bladeCooldownTicks = 0;
        bladeDanceCooldownTicks = 0;
        bladeCooldownUntil = 0L;
        bladeDanceCooldownUntil = 0L;
        psychoSwingCooldownUntil = 0L;
        lastSwingGameTime = -100L;
        lastDirectAttackGameTime = -100L;
        lastOdmUseGameTime = -100L;
        slashFlip = 0;
        bumpCooldowns.clear();
        removeScale(sp);
    }

    @Override
    public void clientTick() {
        if (miniMode && !psychoActive && transformTicks == 0 && miniModeTicks > 0
                && SREGameWorldComponent.KEY.get(player.level()).getGameStatus() == SREGameWorldComponent.GameStatus.ACTIVE
                && GameUtils.isPlayerAliveAndSurvival(player)) {
            miniModeTicks--;
        }
    }

    @Override
    public void serverTick() {
        if (!(player instanceof ServerPlayer sp)) {
            return;
        }
        SREGameWorldComponent game = SREGameWorldComponent.KEY.get(sp.level());
        if (game == null || game.getGameStatus() != SREGameWorldComponent.GameStatus.ACTIVE
                || !GameUtils.isPlayerAliveAndSurvival(sp)) {
            if (grappling) {
                stopGrapple(sp, false);
            }
            if (transformTicks > 0) {
                transformTicks = 0;
                sync();
            }
            return;
        }

        long now = sp.level().getGameTime();
        boolean stateChanged = false;
        boolean realPsycho = SREPlayerPsychoComponent.KEY.get(sp).getPsychoTicks() > 0;
        if (psychoActive != realPsycho) {
            psychoActive = realPsycho;
            if (!psychoActive) {
                psychoComboStep = 0;
            }
            stateChanged = true;
        }

        if (psychoActive) {
            removeScale(sp);
            if (bladeCooldownUntil > now) {
                bladeCooldownUntil = 0L;
                stateChanged = true;
            }
            if (psychoComboStep != 0 && now > psychoComboResetAt) {
                psychoComboStep = 0;
                stateChanged = true;
            }
        } else if (transformTicks > 0) {
            transformTicks--;
            float progress = 1.0F - (transformTicks / (float) OdmScoutPhysics.TRANSFORM_TICKS);
            applyScale(sp, OdmScoutPhysics.transformScale(progress, transformToMini));
            if (transformTicks == OdmScoutPhysics.TRANSFORM_TICKS - 6) {
                sp.serverLevel().playSound(null, sp.getX(), sp.getY(), sp.getZ(), SoundEvents.BREEZE_SHOOT,
                        SoundSource.PLAYERS, 0.85F, transformToMini ? 1.4F : 0.9F);
                sp.serverLevel().playSound(null, sp.getX(), sp.getY(), sp.getZ(), SoundEvents.FIREWORK_ROCKET_LAUNCH,
                        SoundSource.PLAYERS, 0.45F, transformToMini ? 1.5F : 1.0F);
            }
            if (transformTicks == 0) {
                OdmScoutRole.finishTransform(sp, this, transformToMini);
                return;
            }
        } else if (miniMode) {
            if (miniModeTicks > 0 && --miniModeTicks == 0) {
                beginAutoNormalTransform(sp, this);
                return;
            }
            ensureMiniScale(sp);
            pushAwayOverlappingPlayers(sp, now);
        } else {
            removeScale(sp);
        }

        if (infiniteGasTicks > 0) {
            infiniteGasTicks--;
        }
        if (boostSmokeTicks > 0) {
            boostSmokeTicks--;
            if (boostSmokeTicks == 0) {
                stateChanged = true;
            }
        }
        if (surgeBuffTicks > 0) {
            surgeBuffTicks--;
            if (surgeBuffTicks == 0) {
                stateChanged = true;
            }
        }
        if (sharpBladeTicks > 0) {
            sharpBladeTicks--;
            if (sharpBladeTicks == 0) {
                stateChanged = true;
            }
        }
        if (bladeDanceTicks > 0) {
            bladeDanceTicks--;
            if (bladeDanceTicks == 11 || bladeDanceTicks == 5) {
                OdmScoutRole.performBladeDancePulse(sp, this, bladeDanceTicks == 11);
            }
            if (bladeDanceTicks == 0) {
                stateChanged = true;
            }
        }

        int nextBladeCd = (int) Math.max(0L, bladeCooldownUntil - now);
        int nextDanceCd = (int) Math.max(0L, bladeDanceCooldownUntil - now);
        boolean cdFlipped = (nextBladeCd == 0) != (bladeCooldownTicks == 0)
                || (nextDanceCd == 0) != (bladeDanceCooldownTicks == 0);
        bladeCooldownTicks = nextBladeCd;
        bladeDanceCooldownTicks = nextDanceCd;
        if (cdFlipped) {
            stateChanged = true;
        }

        float prevGas = gas;
        boolean canGear = OdmScoutRole.canUseOdmGear(sp);
        if (grappling) {
            Vec3 center = sp.getBoundingBox().getCenter();
            Vec3 anchorCenter = getAnchorCenter();
            double dist = center.distanceTo(anchorCenter);
            AABB playArea = AreasWorldComponent.KEY.get(sp.serverLevel()).getPlayArea();
            if (!canGear
                    || dist > OdmScoutPhysics.GRAPPLE_RANGE + 14.0D
                    || dist < OdmScoutPhysics.AUTO_RELEASE_DIST
                    || grappleTicks++ >= OdmScoutPhysics.MAX_GRAPPLE_TICKS
                    || gas <= 0.0F
                    || (playArea != null && !playArea.contains(sp.position()))) {
                stopGrapple(sp, true);
                return;
            }

            boolean boosting = boostHolding && gas > 0.0F;
            gas = OdmScoutPhysics.stepGas(gas, true, boosting, sp.onGround(), infiniteGasTicks > 0);
            if (!appliedNoGravity) {
                sp.setNoGravity(true);
                appliedNoGravity = true;
            }
            sp.fallDistance = 0.0F;
            if (gas <= 0.0F) {
                stopGrapple(sp, true);
                return;
            }
        } else {
            if (appliedNoGravity) {
                sp.setNoGravity(false);
                appliedNoGravity = false;
            }
            boostHolding = false;
            gas = OdmScoutPhysics.stepGas(gas, false, false, sp.onGround(), infiniteGasTicks > 0);
            if ((miniMode || psychoActive) && !sp.onGround()) {
                sp.fallDistance = 0.0F;
            }
        }

        boolean cooldownActive = bladeCooldownTicks > 0 || bladeDanceCooldownTicks > 0;
        if (stateChanged || ((Math.abs(gas - prevGas) > 0.01F || cooldownActive) && (++syncThrottleTick % 4 == 0))) {
            sync();
        }
    }

    /** 碰撞到其他玩家时向相反方向平滑推开双方，防止卡在同一点。 */
    private void pushAwayOverlappingPlayers(ServerPlayer sp, long now) {
        AABB box = sp.getBoundingBox().inflate(0.28D);
        for (ServerPlayer other : sp.serverLevel().players()) {
            if (other == sp || !GameUtils.isPlayerAliveAndSurvival(other)) {
                continue;
            }
            if (OdmScoutRole.isPsychoActive(other)) {
                continue;
            }
            if (!box.intersects(other.getBoundingBox())) {
                continue;
            }
            Long readyAt = bumpCooldowns.get(other.getUUID());
            if (readyAt != null && now < readyAt) {
                continue;
            }
            bumpCooldowns.put(other.getUUID(), now + 6L);

            Vec3 sep = OdmScoutPhysics.computeBumpSeparation(sp.position(), other.position(), sp.getViewVector(1.0F));
            Vec3 selfVel = sp.getDeltaMovement();
            sp.setDeltaMovement(sep.x * 0.46D, Math.max(selfVel.y, 0.14D), sep.z * 0.46D);
            sp.hurtMarked = true;
            sp.connection.send(new ClientboundSetEntityMotionPacket(sp));

            Vec3 otherVel = other.getDeltaMovement();
            other.setDeltaMovement(-sep.x * 0.38D, Math.max(otherVel.y, 0.12D), -sep.z * 0.38D);
            other.hurtMarked = true;
            other.connection.send(new ClientboundSetEntityMotionPacket(other));
        }
    }

    public Vec3 getAnchorCenter() {
        return new Vec3(
                (leftAnchorX + rightAnchorX) * 0.5D,
                (leftAnchorY + rightAnchorY) * 0.5D,
                (leftAnchorZ + rightAnchorZ) * 0.5D);
    }

    public void beginTransform(ServerPlayer sp, boolean toMini) {
        if (grappling) {
            stopGrapple(sp, false);
        }
        this.transformToMini = toMini;
        this.transformTicks = OdmScoutPhysics.TRANSFORM_TICKS;
        mapJump.restore(sp);
        sync();
    }

    /** 计时结束后自动开始恢复正常体型。 */
    public static void beginAutoNormalTransform(ServerPlayer player, OdmScoutRoleData data) {
        data.autoTransform = true;
        data.beginTransform(player, false);
    }

    public void startGrapple(ServerPlayer sp, Vec3 left, Vec3 right) {
        this.grappling = true;
        this.leftAnchorX = left.x;
        this.leftAnchorY = left.y;
        this.leftAnchorZ = left.z;
        this.rightAnchorX = right.x;
        this.rightAnchorY = right.y;
        this.rightAnchorZ = right.z;
        this.grappleTicks = 0;
        sp.setNoGravity(true);
        this.appliedNoGravity = true;
        sp.fallDistance = 0.0F;
        sync();
    }

    public void stopGrapple(ServerPlayer sp, boolean keepMomentum) {
        boolean wasGrappling = this.grappling;
        this.grappling = false;
        this.boostHolding = false;
        this.grappleTicks = 0;
        if (this.appliedNoGravity) {
            sp.setNoGravity(false);
            this.appliedNoGravity = false;
        }
        if (!keepMomentum) {
            sp.setDeltaMovement(Vec3.ZERO);
            sp.hurtMarked = true;
        }
        sp.fallDistance = 0.0F;
        if (wasGrappling) {
            sync();
        }
    }

    public boolean tryGroundTakeoff(Player player) {
        if (infiniteGasTicks <= 0 && gas < OdmScoutPhysics.GROUND_TAKEOFF_GAS_COST) return false;
        lastGroundTakeoffTime = player.level().getGameTime();
        if (infiniteGasTicks <= 0) gas -= OdmScoutPhysics.GROUND_TAKEOFF_GAS_COST;
        if (player instanceof ServerPlayer) sync();
        return true;
    }

    public boolean justTookOff(Player player) {
        long elapsed = player.level().getGameTime() - lastGroundTakeoffTime;
        return elapsed >= 0 && elapsed <= 1;
    }

    public void handleClientInput(ServerPlayer sp, boolean detach, boolean boostHold, boolean airHop) {
        if (!OdmScoutRole.canUseOdmGear(sp)) {
            if (grappling) {
                stopGrapple(sp, false);
            }
            return;
        }
        if (detach && grappling) {
            stopGrapple(sp, true);
            return;
        }
        if (grappling && this.boostHolding != boostHold) {
            this.boostHolding = boostHold;
            sync();
        } else {
            this.boostHolding = grappling && boostHold;
        }
        if (airHop && !grappling && !sp.onGround() && !justTookOff(sp)) {
            long now = sp.level().getGameTime();
            if (now - lastAirHopGameTime >= 10L
                    && (infiniteGasTicks > 0 || gas >= OdmScoutPhysics.AIR_HOP_GAS_COST)) {
                lastAirHopGameTime = now;
                if (infiniteGasTicks <= 0) {
                    gas = Math.max(0.0F, gas - OdmScoutPhysics.AIR_HOP_GAS_COST);
                }
                boostSmokeTicks = Math.max(boostSmokeTicks, 6);
                sp.fallDistance = 0.0F;
                sp.serverLevel().playSound(null, sp.getX(), sp.getY(), sp.getZ(), SoundEvents.BREEZE_SHOOT,
                        SoundSource.PLAYERS, 0.55F, 1.45F);
                sync();
            }
        }
    }

    public void activateSurge(ServerPlayer sp, Vec3 boostVel) {
        if (infiniteGasTicks <= 0) {
            gas = Math.max(0.0F, gas - OdmScoutPhysics.SURGE_GAS_COST);
        }
        boostSmokeTicks = 14;
        surgeBuffTicks = 80;
        sp.setDeltaMovement(boostVel);
        sp.hurtMarked = true;
        sp.fallDistance = 0.0F;
        sp.connection.send(new ClientboundSetEntityMotionPacket(sp));
        sync();
    }

    public void startBladeDance(ServerPlayer sp, int cooldownTicks) {
        if (infiniteGasTicks <= 0) {
            gas = Math.max(0.0F, gas - OdmScoutPhysics.BLADE_DANCE_GAS_COST);
        }
        bladeDanceTicks = 12;
        boostSmokeTicks = Math.max(boostSmokeTicks, 10);
        setBladeDanceCooldown(sp, cooldownTicks);
        sync();
    }

    public boolean isOnBladeCooldown(long now) {
        return now < bladeCooldownUntil;
    }

    public boolean isOnPsychoSwingCooldown(long now) {
        return now < psychoSwingCooldownUntil;
    }

    public void setPsychoSwingCooldown(ServerPlayer sp, int ticks) {
        psychoSwingCooldownUntil = sp.level().getGameTime() + ticks;
    }

    public int nextSlashStyleParity() {
        return (slashFlip++) & 1;
    }

    public int getBladeCooldownRemainingSeconds(long now) {
        return (int) Math.max(1L, Math.ceil((bladeCooldownUntil - now) / 20.0D));
    }

    public void setBladeCooldown(ServerPlayer sp, int ticks) {
        long target = sp.level().getGameTime() + ticks;
        if (target > bladeCooldownUntil) {
            bladeCooldownUntil = target;
            bladeCooldownTicks = ticks;
            sync();
        }
    }

    public boolean isOnBladeDanceCooldown(long now) {
        return now < bladeDanceCooldownUntil;
    }

    public int getBladeDanceCooldownRemainingSeconds(long now) {
        return (int) Math.max(1L, Math.ceil((bladeDanceCooldownUntil - now) / 20.0D));
    }

    public void setBladeDanceCooldown(ServerPlayer sp, int ticks) {
        bladeDanceCooldownUntil = sp.level().getGameTime() + ticks;
        bladeDanceCooldownTicks = ticks;
    }

    public void advancePsychoCombo(ServerPlayer sp) {
        psychoComboStep = (psychoComboStep + 1) % 3;
        psychoComboResetAt = sp.level().getGameTime() + 60L;
        sync();
    }

    public void resetPsychoCombo() {
        psychoComboStep = 0;
        psychoComboResetAt = 0L;
    }

    public void onPsychoEnter(ServerPlayer sp) {
        prePsychoMiniMode = miniMode;
        psychoActive = true;
        transformTicks = 0;
        transformToMini = false;
        bladeCooldownUntil = 0L;
        bladeCooldownTicks = 0;
        bladeDanceCooldownUntil = 0L;
        bladeDanceCooldownTicks = 0;
        psychoSwingCooldownUntil = 0L;
        gas = OdmScoutPhysics.MAX_GAS;
        resetPsychoCombo();
        removeScale(sp);
        sync();
    }

    public void onPsychoExit(ServerPlayer sp) {
        psychoActive = false;
        resetPsychoCombo();
        stopGrapple(sp, false);
        if (prePsychoMiniMode) {
            miniMode = true;
            ensureMiniScale(sp);
        } else {
            miniMode = false;
            removeScale(sp);
        }
        sync();
    }

    public void refillGas() {
        gas = OdmScoutPhysics.MAX_GAS;
        infiniteGasTicks = 6 * 20;
        sync();
    }

    public void activateSharpBlades() {
        sharpBladeTicks = 20 * 20;
        sync();
    }

    public void ensureMiniScale(ServerPlayer sp) {
        mapJump.enable(sp);
        var scale = sp.getAttribute(Attributes.SCALE);
        if (scale == null) {
            return;
        }
        var existing = scale.getModifier(SCALE_ID);
        double targetAmount = OdmScoutPhysics.PLAYER_SCALE - OdmScoutPhysics.NORMAL_SCALE;
        if (existing == null || Math.abs(existing.amount() - targetAmount) > 1.0E-4D) {
            applyScale(sp, OdmScoutPhysics.PLAYER_SCALE);
        }
    }

    public void applyScale(ServerPlayer sp, double targetScale) {
        var scale = sp.getAttribute(Attributes.SCALE);
        if (scale == null) {
            return;
        }
        scale.removeModifier(SCALE_ID);
        double delta = targetScale - OdmScoutPhysics.NORMAL_SCALE;
        if (Math.abs(delta) > 1.0E-4D) {
            scale.addTransientModifier(new AttributeModifier(
                    SCALE_ID, delta, AttributeModifier.Operation.ADD_VALUE));
        }
        sp.refreshDimensions();
    }

    public void removeScale(ServerPlayer sp) {
        mapJump.restore(sp);
        var scale = sp.getAttribute(Attributes.SCALE);
        if (scale != null && scale.getModifier(SCALE_ID) != null) {
            scale.removeModifier(SCALE_ID);
            sp.refreshDimensions();
        }
    }

    @Override
    public void writeToSyncNbt(CompoundTag tag, HolderLookup.Provider provider) {
        tag.putBoolean("mini", miniMode);
        tag.putInt("miniTicks", miniModeTicks);
        tag.putBoolean("autoTransform", autoTransform);
        tag.putInt("tfTicks", transformTicks);
        tag.putBoolean("tfToMini", transformToMini);
        tag.putBoolean("psycho", psychoActive);
        tag.putInt("combo", psychoComboStep);
        tag.putBoolean("grappling", grappling);
        tag.putBoolean("boostHold", boostHolding);
        tag.putDouble("lx", leftAnchorX);
        tag.putDouble("ly", leftAnchorY);
        tag.putDouble("lz", leftAnchorZ);
        tag.putDouble("rx", rightAnchorX);
        tag.putDouble("ry", rightAnchorY);
        tag.putDouble("rz", rightAnchorZ);
        tag.putFloat("gas", gas);
        tag.putInt("smoke", boostSmokeTicks);
        tag.putInt("infGas", infiniteGasTicks);
        tag.putInt("surge", surgeBuffTicks);
        tag.putInt("dance", bladeDanceTicks);
        tag.putInt("sharp", sharpBladeTicks);
        tag.putInt("bCd", bladeCooldownTicks);
        tag.putInt("dCd", bladeDanceCooldownTicks);
    }

    @Override
    public void readFromSyncNbt(CompoundTag tag, HolderLookup.Provider provider) {
        miniMode = tag.getBoolean("mini");
        miniModeTicks = tag.getInt("miniTicks");
        autoTransform = tag.getBoolean("autoTransform");
        transformTicks = tag.getInt("tfTicks");
        transformToMini = tag.getBoolean("tfToMini");
        psychoActive = tag.getBoolean("psycho");
        psychoComboStep = tag.getInt("combo");
        grappling = tag.getBoolean("grappling");
        boostHolding = tag.getBoolean("boostHold");
        leftAnchorX = tag.getDouble("lx");
        leftAnchorY = tag.getDouble("ly");
        leftAnchorZ = tag.getDouble("lz");
        rightAnchorX = tag.getDouble("rx");
        rightAnchorY = tag.getDouble("ry");
        rightAnchorZ = tag.getDouble("rz");
        gas = tag.contains("gas") ? tag.getFloat("gas") : OdmScoutPhysics.MAX_GAS;
        boostSmokeTicks = tag.getInt("smoke");
        infiniteGasTicks = tag.getInt("infGas");
        surgeBuffTicks = tag.getInt("surge");
        bladeDanceTicks = tag.getInt("dance");
        sharpBladeTicks = tag.getInt("sharp");
        bladeCooldownTicks = tag.getInt("bCd");
        bladeDanceCooldownTicks = tag.getInt("dCd");
    }
}
