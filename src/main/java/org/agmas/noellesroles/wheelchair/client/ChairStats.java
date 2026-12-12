package org.agmas.noellesroles.wheelchair.client;

import com.google.gson.JsonObject;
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

        float leftMax = 0f;
        float rightMax = 0f;
        float centerMax = 0f;
        int trackCount = 0;
        int motorCount = 0;
        float motorBoost = 0f;
        boolean hasChargedBattery = false;
        boolean infinitePower = false;
        int chargeSum = 0;
        int maxChargeSum = 0;
        int seats = 0;
        int cargoMax = 0;
        long totalWeight = 0;
        int weapons = 0;
        float handling = 0f;
        boolean hasDriveGear = false;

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
            float baseDefSpeed = def.has("speed") ? def.get("speed").getAsFloat() : 1f;

            int charge = 0;
            boolean enabled = false;
            float drive = behavior.equals("motor") ? 0.25f : baseDefSpeed;
            int cargoLimit = Math.min(54, capacity);

            if (isPreviewEntry) {
                if (previewInvModule != null) {
                    charge = previewInvModule.has("charge") ? previewInvModule.get("charge").getAsInt() : 0;
                    enabled = previewInvModule.has("enabled") && previewInvModule.get("enabled").getAsBoolean();
                    if (previewInvModule.has("drive")) drive = previewInvModule.get("drive").getAsFloat();
                } else {
                    charge = behavior.equals("battery") ? capacity : (behavior.equals("shock_gun") ? 100 : 0);
                    enabled = behavior.equals("motor");
                }
            } else {
                charge = entry.has("charge") ? entry.get("charge").getAsInt() : 0;
                enabled = entry.has("enabled") && entry.get("enabled").getAsBoolean();
                if (entry.has("capacity")) cargoLimit = entry.get("capacity").getAsInt();
                if (entry.has("properties")) {
                    var props = entry.getAsJsonObject("properties");
                    if (props.has("speed")) drive = props.get("speed").getAsFloat();
                    if (props.has("boost")) drive = props.get("boost").getAsFloat();
                }
            }

            switch (behavior) {
                case "wheel", "track" -> {
                    hasDriveGear = true;
                    if (behavior.equals("track")) trackCount++;
                    var pos = entry.getAsJsonObject("spec").getAsJsonArray("position");
                    double px = pos.get(0).getAsDouble();
                    if (px > 0.01) leftMax = Math.max(leftMax, drive);
                    else if (px < -0.01) rightMax = Math.max(rightMax, drive);
                    else centerMax = Math.max(centerMax, drive);
                }
                case "motor" -> {
                    motorCount++;
                    if (enabled) motorBoost += drive;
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
                case "hub_bearing", "slew_bearing" -> handling += 0.25f;
                case "differential_bearing" -> handling += 0.20f;
                case "rigid_bearing" -> handling += 0.10f;
            }
        }

        float baseSpeed = (leftMax > 0f || rightMax > 0f) ? (leftMax + rightMax) * 0.5f : centerMax;
        float effectiveSpeed = baseSpeed * (hasChargedBattery ? (1f + motorBoost) : 1f);
        float totalHandling = (hasDriveGear ? 0.40f : 0f) + handling;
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
