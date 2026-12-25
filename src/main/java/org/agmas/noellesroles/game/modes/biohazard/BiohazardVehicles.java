package org.agmas.noellesroles.game.modes.biohazard;

import io.wifi.starrailexpress.cca.AreasWorldComponent;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.vehicle.MechWeapon;
import org.agmas.noellesroles.vehicle.VehicleEntity;
import org.agmas.noellesroles.vehicle.VehicleModel;
import org.agmas.noellesroles.vehicle.VehicleSpec;
import org.agmas.noellesroles.vehicle.Vehicles;
import org.jetbrains.annotations.Nullable;

import java.util.Locale;

import static org.agmas.noellesroles.vehicle.VehicleSpec.Setting.*;

public final class BiohazardVehicles {
    public static final int RPG_BIO_CENTER = 240;
    public static final int RPG_BIO_EDGE = 85;
    public static final int GUNSHIP_BIO_GUN_DAMAGE = 20;
    public static final int GUNSHIP_BIO_ROCKET_DAMAGE = 115;
    public static final int MAX_ACTIVE_BIO_VEHICLES = 6;
    public static final int AUTO_DEPLOY_INTERVAL_TICKS = 35 * 20;

    public static final Preset[] AUTO_DEPLOY_CYCLE = {
            Preset.TANK,
            Preset.BASTION,
            Preset.AETHER,
            Preset.GUNSHIP
    };

    public enum Preset {
        TANK("tank", VehicleModel.TANK),
        BASTION("bastion", VehicleModel.BASTION),
        AETHER("aether", VehicleModel.AETHER),
        GUNSHIP("gunship", VehicleModel.GUNSHIP),
        JEEP("jeep", VehicleModel.JEEP),
        HELICOPTER("helicopter", VehicleModel.HELICOPTER);

        public final String id;
        public final VehicleModel model;

        Preset(String id, VehicleModel model) {
            this.id = id;
            this.model = model;
        }

        public static @Nullable Preset byId(String id) {
            if (id == null) return null;
            String normalized = id.toLowerCase(Locale.ROOT);
            for (Preset preset : values()) {
                if (preset.id.equals(normalized) || preset.name().toLowerCase(Locale.ROOT).equals(normalized)) {
                    return preset;
                }
            }
            return null;
        }

        public VehicleSpec spec() {
            VehicleSpec spec = new VehicleSpec(model);
            spec.set(FUEL, 0);
            spec.set(AUTO_START, 1);
            spec.set(INFINITE_AMMO, 1);
            spec.set(PARTS, 1);
            switch (this) {
                case TANK -> {
                    spec.set(HEALTH, 1200);
                    spec.set(SPEED, 48);
                    spec.set(TURN, 34);
                    spec.set(CRITICAL, 10);
                    spec.set(DELAY, 4);
                    spec.set(RADIUS, 8);
                    spec.set(DAMAGE, 60);
                    spec.set(SHELL_CENTER, 260);
                    spec.set(SHELL_EDGE, 95);
                }
                case BASTION -> {
                    spec.set(HEALTH, 950);
                    spec.set(SPEED, 92);
                    spec.set(TURN, 34);
                    spec.set(CRITICAL, 10);
                    spec.set(DELAY, 4);
                    spec.set(RADIUS, 7);
                    spec.set(DAMAGE, 55);
                    spec.weapon(0, MechWeapon.CANNON);
                    spec.weaponDamage(0, 22);
                    spec.weapon(1, MechWeapon.ROCKET);
                    spec.weaponDamage(1, 135);
                }
                case AETHER -> {
                    spec.set(HEALTH, 720);
                    spec.set(SPEED, 118);
                    spec.set(TURN, 38);
                    spec.set(CRITICAL, 10);
                    spec.set(DELAY, 4);
                    spec.set(RADIUS, 6);
                    spec.set(DAMAGE, 45);
                    spec.weapon(0, MechWeapon.PULSE);
                    spec.weaponDamage(0, 42);
                    spec.weapon(1, MechWeapon.SABER);
                    spec.weaponDamage(1, 175);
                }
                case GUNSHIP -> {
                    spec.set(HEALTH, 680);
                    spec.set(SPEED, 116);
                    spec.set(TURN, 40);
                    spec.set(CRITICAL, 12);
                    spec.set(DELAY, 4);
                    spec.set(RADIUS, 8);
                    spec.set(DAMAGE, 60);
                    spec.set(SHELL_CENTER, 240);
                    spec.set(SHELL_EDGE, 85);
                }
                case JEEP -> {
                    spec.set(HEALTH, 420);
                    spec.set(SPEED, 96);
                    spec.set(TURN, 42);
                    spec.set(CRITICAL, 10);
                    spec.set(DELAY, 3);
                    spec.set(RADIUS, 5);
                    spec.set(DAMAGE, 40);
                    spec.set(IMPACT, 140);
                }
                case HELICOPTER -> {
                    spec.set(HEALTH, 460);
                    spec.set(SPEED, 128);
                    spec.set(TURN, 42);
                    spec.set(CRITICAL, 10);
                    spec.set(DELAY, 3);
                    spec.set(RADIUS, 6);
                    spec.set(DAMAGE, 45);
                }
            }
            return spec;
        }

        public ItemStack card() {
            ItemStack stack = Vehicles.card(spec());
            stack.set(DataComponents.CUSTOM_NAME, Component.translatable("vehicle.biohazard." + id));
            return stack;
        }

        public String summary() {
            VehicleSpec s = spec();
            return switch (this) {
                case TANK -> "HP " + s.get(HEALTH) + ", Shell " + s.get(SHELL_CENTER) + "/" + s.get(SHELL_EDGE);
                case BASTION -> "HP " + s.get(HEALTH) + ", Cannon " + s.weaponDamage(0) + ", Rocket " + s.weaponDamage(1);
                case AETHER -> "HP " + s.get(HEALTH) + ", Pulse " + s.weaponDamage(0) + ", Saber " + s.weaponDamage(1);
                case GUNSHIP -> "HP " + s.get(HEALTH) + ", Gun " + GUNSHIP_BIO_GUN_DAMAGE + ", Rocket " + GUNSHIP_BIO_ROCKET_DAMAGE + ", Heavy " + s.get(SHELL_CENTER) + "/" + s.get(SHELL_EDGE);
                case JEEP -> "HP " + s.get(HEALTH) + ", Speed " + s.get(SPEED) + ", Impact " + s.get(IMPACT);
                case HELICOPTER -> "HP " + s.get(HEALTH) + ", Speed " + s.get(SPEED);
            };
        }
    }

    private BiohazardVehicles() {}

    public static boolean spawnPreset(ServerLevel level, Vec3 pos, float yaw, Preset preset) {
        return Vehicles.spawnVehicle(level, pos, yaw, preset.spec());
    }

    public static @Nullable Vec3 spawnNearPlayer(ServerLevel level, ServerPlayer anchor, Preset preset) {
        float baseYaw = anchor.getYRot();
        Vec3 origin = anchor.position();
        double[] radii = {6.0D, 9.0D, 12.0D, 16.0D};
        for (double radius : radii) {
            for (int i = 0; i < 8; i++) {
                float angle = baseYaw + i * 45.0F;
                double rad = Math.toRadians(angle);
                double x = origin.x - Math.sin(rad) * radius;
                double z = origin.z + Math.cos(rad) * radius;
                Vec3 candidate = trySpawnColumn(level, x, origin.y, z, baseYaw, preset);
                if (candidate != null) return candidate;
            }
        }
        AreasWorldComponent areas = AreasWorldComponent.KEY.get(level);
        double[][] offsets = {{0, 0}, {3, 0}, {-3, 0}, {0, 3}, {0, -3}};
        for (Vec3 room : areas.getRoomPositions().values()) {
            for (double[] off : offsets) {
                Vec3 candidate = trySpawnColumn(level, room.x + off[0], room.y, room.z + off[1], baseYaw, preset);
                if (candidate != null) return candidate;
            }
        }
        return null;
    }

    private static @Nullable Vec3 trySpawnColumn(ServerLevel level, double x, double baseY, double z, float yaw, Preset preset) {
        if (preset.model.flying()) {
            double[] heights = {1.0D, 4.0D, 7.0D};
            for (double dy : heights) {
                Vec3 pos = new Vec3(x, baseY + dy, z);
                if (level.hasChunkAt(BlockPos.containing(pos)) && spawnPreset(level, pos, yaw, preset)) {
                    return pos;
                }
            }
            return null;
        }
        int startY = (int) Math.floor(baseY);
        for (int dy = 3; dy >= -2; dy--) {
            BlockPos bp = BlockPos.containing(x, startY + dy, z);
            if (!level.hasChunkAt(bp)) continue;
            if (!level.getBlockState(bp).getCollisionShape(level, bp).isEmpty()) continue;
            BlockPos below = bp.below();
            if (level.getBlockState(below).getCollisionShape(level, below).isEmpty()) continue;
            Vec3 pos = new Vec3(x, bp.getY() + 0.01D, z);
            if (spawnPreset(level, pos, yaw, preset)) {
                return pos;
            }
        }
        return null;
    }

    public static int countActiveVehicles(ServerLevel level) {
        int count = 0;
        for (Entity entity : level.getAllEntities()) {
            if (entity instanceof VehicleEntity vehicle && vehicle.isAlive() && !vehicle.isCarriage()) {
                count++;
            }
        }
        return count;
    }
}
