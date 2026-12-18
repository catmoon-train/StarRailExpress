package org.agmas.noellesroles.wheelchair.client;

import com.google.gson.JsonObject;
import net.minecraft.resources.ResourceLocation;
import org.agmas.noellesroles.wheelchair.ChairData.ModuleInstance;
import org.agmas.noellesroles.wheelchair.DrivePhysics;
import org.agmas.noellesroles.wheelchair.ChairGroundSupport;
import org.agmas.noellesroles.wheelchair.ChairGuide;
import net.minecraft.world.phys.Vec3;
import java.util.ArrayList;
import org.jetbrains.annotations.Nullable;

final class ChairStats {
    record Snapshot(
            float speed,
            float handling,
            float stepHeight,
            int charge,
            int maxCharge,
            boolean infinitePower,
            int seats,
            int cargoMax,
            long totalWeight,
            int weapons,
            boolean unpoweredMotors
    ) {}

    private ChairStats() {}

    static Snapshot compute(JsonObject slots, JsonObject catalog,
                            @Nullable String previewSlot, @Nullable String previewModuleId,
                            @Nullable JsonObject previewInvModule) {
        if (slots == null || catalog == null) {
            return new Snapshot(0, 0, 0.6f, 0, 0, false, 0, 0, 0, 0, false);
        }

        record Gear(String id, boolean track, float rolling, float grip) {}
        var gears = new ArrayList<Gear>();
        var support = new ChairGroundSupport();
        int contacts = 0;
        float drivenGrip = 0, rolling = 0;
        int trackCount = 0;
        int motorCount = 0;
        float motorPower = 0f;
        boolean hasChargedBattery = false;
        boolean infinitePower = false;
        int chargeSum = 0;
        int maxChargeSum = 0;
        int seats = 0;
        int cargoMax = 0;
        long totalWeight = 0;
        int weapons = 0;
        float handling = 0f;

        boolean replacing = previewSlot != null && previewModuleId != null;

        for (String id : slots.keySet()) {
            if (replacing && id.startsWith(previewSlot + "/")) {
                continue;
            }
            var entry = slots.getAsJsonObject(id);
            String modId;
            boolean isPreviewEntry = false;
            if (replacing && id.equals(previewSlot)) {
                modId = previewModuleId;
                isPreviewEntry = true;
            } else {
                modId = entry.has("module") ? entry.get("module").getAsString() : "";
            }
            if (modId.isEmpty() || !catalog.has(modId)) {
                continue;
            }
            var def = catalog.getAsJsonObject(modId);
            String behavior = def.has("behavior") ? def.get("behavior").getAsString() : "";
            long weight = def.has("weight") ? def.get("weight").getAsLong() : 0L;
            totalWeight += weight;

            int capacity = def.has("capacity") ? def.get("capacity").getAsInt() : 0;
            var instance = isPreviewEntry ? previewInvModule : entry;
            var props = instance != null && instance.has("properties") ? instance.getAsJsonObject("properties") : def;
            float grip = props.has("grip") ? props.get("grip").getAsFloat() : 1f;
            float power = props.has("power") ? props.get("power").getAsFloat() : .65f;
            boolean connected = instance == null ? ModuleInstance.factoryConnected(ResourceLocation.parse(modId))
                : instance.has("connected") && instance.get("connected").getAsBoolean();

            int charge = 0;
            boolean enabled = false;
            int cargoLimit = Math.min(54, capacity);

            if (isPreviewEntry) {
                if (previewInvModule != null) {
                    charge = previewInvModule.has("charge") ? previewInvModule.get("charge").getAsInt() : 0;
                    enabled = previewInvModule.has("enabled") && previewInvModule.get("enabled").getAsBoolean();
                } else {
                    charge = behavior.equals("battery") ? capacity : (behavior.equals("shock_gun") ? 100 : 0);
                    enabled = false;
                }
            } else {
                charge = entry.has("charge") ? entry.get("charge").getAsInt() : 0;
                enabled = entry.has("enabled") && entry.get("enabled").getAsBoolean();
                if (entry.has("capacity")) cargoLimit = entry.get("capacity").getAsInt();
            }

            switch (behavior) {
                case "wheel", "track" -> {
                    var definition = ChairGuide.client.modules().get(ResourceLocation.parse(modId));
                    if (definition == null) continue;
                    var pos = entry.getAsJsonObject("spec").getAsJsonArray("position");
                    support.add(id, new Vec3(pos.get(0).getAsDouble(), pos.get(1).getAsDouble(),
                        pos.get(2).getAsDouble()), definition, 0);
                    boolean track = behavior.equals("track");
                    gears.add(new Gear(id, track, definition.rollingResistance(), connected || track ? grip : 0));
                }
                case "motor" -> {
                    motorCount++;
                    if (enabled) motorPower += power;
                }
                case "battery" -> {
                    if ("noellesroles:creative_battery".equals(modId)) {
                        infinitePower = true;
                        hasChargedBattery = true;
                    } else {
                        chargeSum += charge;
                        maxChargeSum += capacity;
                        if (charge > 0) hasChargedBattery = true;
                    }
                }
                case "seat" -> seats++;
                case "cargo" -> cargoMax += cargoLimit;
                case "cannon", "grapple", "shock_gun" -> weapons++;
                case "hub_bearing", "handlebar_bearing", "slew_bearing" -> handling += 0.25f;
                case "differential_bearing" -> handling += 0.20f;
                case "rigid_bearing" -> handling += 0.10f;
            }
        }

        support.solve();
        for (var gear : gears) {
            if (!support.grounded(gear.id())) continue;
            contacts++;
            if (gear.track()) trackCount++;
            float load = support.loadFactor(gear.id());
            rolling += gear.rolling() * load;
            drivenGrip += gear.grip() * load;
        }
        float available = DrivePhysics.MANUAL_POWER + (hasChargedBattery ? motorPower : 0);
        float effectiveSpeed = contacts == 0 || seats == 0 ? 0 : DrivePhysics.estimate(
            available, DrivePhysics.traction(drivenGrip, contacts), rolling / contacts);
        float totalHandling = (contacts > 0 ? 0.40f : 0f) + handling;
        float stepHeight = 0.6f + Math.min(4, trackCount) * 0.5f;
        boolean unpoweredMotors = motorCount > 0 && !hasChargedBattery;

        return new Snapshot(
                effectiveSpeed,
                Math.min(1.5f, totalHandling),
                stepHeight,
                chargeSum,
                maxChargeSum,
                infinitePower,
                seats,
                cargoMax,
                totalWeight,
                weapons,
                unpoweredMotors
        );
    }
}
