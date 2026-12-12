package org.agmas.noellesroles.role_data.vigilante;

import io.wifi.starrailexpress.api.data.RoleDataContext;
import io.wifi.starrailexpress.api.impl.SimpleRoleData;
import io.wifi.starrailexpress.cca.AreasWorldComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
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
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.role.vigilante.OdmScoutPhysics;
import org.agmas.noellesroles.role.vigilante.OdmScoutRole;

/** 微型调查兵职业数据：同步开关变身动画、小型模式、双钢索锚点、瓦斯余量与技能强化。 */
public class OdmScoutRoleData extends SimpleRoleData {
    public static final ResourceLocation SCALE_ID = Noellesroles.id("odm_scout_scale");

    public boolean miniMode;
    public int transformTicks;
    public boolean transformToMini;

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

    private int grappleTicks;
    private int syncThrottleTick;
    private boolean appliedNoGravity;
    private long lastAirHopGameTime = -100L;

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
        miniMode = false;
        transformTicks = 0;
        transformToMini = false;
        grappling = false;
        boostHolding = false;
        gas = OdmScoutPhysics.MAX_GAS;
        boostSmokeTicks = 0;
        infiniteGasTicks = 0;
        surgeBuffTicks = 0;
        bladeDanceTicks = 0;
        sharpBladeTicks = 0;
        grappleTicks = 0;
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
        boostHolding = false;
        boostSmokeTicks = 0;
        infiniteGasTicks = 0;
        surgeBuffTicks = 0;
        bladeDanceTicks = 0;
        sharpBladeTicks = 0;
        removeScale(sp);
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

        boolean stateChanged = false;

        if (transformTicks > 0) {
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
            ensureMiniScale(sp);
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
                OdmScoutRole.performBladeDancePulse(sp, this);
            }
            if (bladeDanceTicks == 0) {
                stateChanged = true;
            }
        }

        float prevGas = gas;
        if (grappling) {
            Vec3 center = sp.getBoundingBox().getCenter();
            Vec3 anchorCenter = getAnchorCenter();
            double dist = center.distanceTo(anchorCenter);
            AABB playArea = AreasWorldComponent.KEY.get(sp.serverLevel()).getPlayArea();
            if (!miniMode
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
            if (miniMode && !sp.onGround()) {
                sp.fallDistance = 0.0F;
            }
        }

        if (stateChanged || (Math.abs(gas - prevGas) > 0.01F && (++syncThrottleTick % 4 == 0))) {
            sync();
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
        sync();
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

    public void handleClientInput(ServerPlayer sp, boolean detach, boolean boostHold, boolean airHop) {
        if (!miniMode || transformTicks > 0) {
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
        if (airHop && !grappling && !sp.onGround()) {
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

    public void startBladeDance() {
        if (infiniteGasTicks <= 0) {
            gas = Math.max(0.0F, gas - OdmScoutPhysics.BLADE_DANCE_GAS_COST);
        }
        bladeDanceTicks = 12;
        boostSmokeTicks = Math.max(boostSmokeTicks, 10);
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
        var scale = sp.getAttribute(Attributes.SCALE);
        if (scale != null && scale.getModifier(SCALE_ID) != null) {
            scale.removeModifier(SCALE_ID);
            sp.refreshDimensions();
        }
    }

    @Override
    public void writeToSyncNbt(CompoundTag tag, HolderLookup.Provider provider) {
        tag.putBoolean("mini", miniMode);
        tag.putInt("tfTicks", transformTicks);
        tag.putBoolean("tfToMini", transformToMini);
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
    }

    @Override
    public void readFromSyncNbt(CompoundTag tag, HolderLookup.Provider provider) {
        miniMode = tag.getBoolean("mini");
        transformTicks = tag.getInt("tfTicks");
        transformToMini = tag.getBoolean("tfToMini");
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
    }
}
