package io.wifi.starrailexpress.customcontent;

import io.wifi.starrailexpress.customitem.CustomItemData;
import io.wifi.starrailexpress.customrole.CustomRoleData;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * 纯 Java 自定义职业与自定义物品配置校验器（供服务端加载与单元测试复用）。
 */
public final class CustomContentValidator {

    private static final Pattern ID_PATTERN = Pattern.compile("^[a-z0-9_]+$");

    public record ValidationResult(boolean valid, List<String> errors, List<String> warnings) {}

    private CustomContentValidator() {}

    public static ValidationResult validateRole(CustomRoleData role) {
        List<String> errors = new ArrayList<>();
        List<String> warnings = new ArrayList<>();
        if (role == null) {
            errors.add("Role data is null");
            return new ValidationResult(false, errors, warnings);
        }

        String id = role.englishId == null ? "" : role.englishId.trim().toLowerCase(Locale.ROOT);
        if (id.isEmpty()) {
            errors.add("englishId must not be blank");
        } else if (!ID_PATTERN.matcher(id).matches()) {
            errors.add("englishId '" + id + "' must match ^[a-z0-9_]+$");
        }

        if (role.displayName == null || role.displayName.isBlank()) {
            warnings.add("displayName is blank; UI will fall back to identifier");
        }
        if (role.colorR < 0 || role.colorR > 255 || role.colorG < 0 || role.colorG > 255
                || role.colorB < 0 || role.colorB > 255) {
            errors.add("colorR/colorG/colorB must be in [0, 255]");
        }
        String mood = role.moodType == null ? "REAL" : role.moodType.trim().toUpperCase(Locale.ROOT);
        if (!"REAL".equals(mood) && !"FAKE".equals(mood)) {
            errors.add("moodType must be REAL or FAKE, got: " + role.moodType);
        }
        if (role.hiddenTeam != null && !role.hiddenTeam.isBlank()) {
            String ht = role.hiddenTeam.trim().toUpperCase(Locale.ROOT);
            if (!"INNOCENT".equals(ht) && !"KILLER".equals(ht) && !"NEUTRAL".equals(ht)) {
                errors.add("hiddenTeam must be INNOCENT, KILLER, NEUTRAL, or blank");
            }
        }
        if (role.enableCustomWin) {
            boolean isPureNeutral = Boolean.TRUE.equals(role.setNeutrals)
                    && !Boolean.TRUE.equals(role.setNeutralForKiller);
            if (!isPureNeutral) {
                warnings.add("enableCustomWin requires setNeutrals=true and setNeutralForKiller=false to trigger at runtime");
            }
        }
        if (role.roundEventChance < 0 || role.roundEventChance > 10000) {
            errors.add("roundEventChance must be in [0, 10000] basis points");
        }
        if (role.preventDeathCharges < 0) {
            errors.add("preventDeathCharges cannot be negative");
        }

        checkFunctionRef("onStartFunction", role.onStartFunction, errors);
        checkFunctionRef("onKillFunction", role.onKillFunction, errors);
        checkFunctionRef("onDeathFunction", role.onDeathFunction, errors);
        checkFunctionRef("onTaskFinishFunction", role.onTaskFinishFunction, errors);
        checkFunctionRef("passiveTickFunction", role.passiveTickFunction, errors);
        checkFunctionRef("rightClickPlayerFunction", role.rightClickPlayerFunction, errors);
        checkFunctionRef("leftClickPlayerFunction", role.leftClickPlayerFunction, errors);
        checkFunctionRef("onPsychoStartFunction", role.onPsychoStartFunction, errors);
        checkFunctionRef("onPsychoOverFunction", role.onPsychoOverFunction, errors);
        checkFunctionRef("onShieldBrokenFunction", role.onShieldBrokenFunction, errors);
        checkFunctionRef("onDeathPreventedFunction", role.onDeathPreventedFunction, errors);
        checkFunctionRef("onGunHitFunction", role.onGunHitFunction, errors);
        checkFunctionRef("onKnifeHitFunction", role.onKnifeHitFunction, errors);
        checkFunctionRef("roundEventStartFunction", role.roundEventStartFunction, errors);
        checkFunctionRef("roundEventEndFunction", role.roundEventEndFunction, errors);
        checkFunctionRef("gameEndFunction", role.gameEndFunction, errors);
        checkFunctionRef("abilityFunctionId", role.abilityFunctionId, errors);
        checkFunctionRef("abilityDelayedFunctionId", role.abilityDelayedFunctionId, errors);
        checkFunctionRef("abilityToggleOffFunctionId", role.abilityToggleOffFunctionId, errors);

        if (role.enableAbility) {
            List<CustomRoleData.SkillData> effective = role.getEffectiveSkills();
            if (effective.isEmpty()) {
                warnings.add("enableAbility=true but no active skill has commands, functionId, or timed shield");
            }
            for (int i = 0; i < effective.size(); i++) {
                CustomRoleData.SkillData sd = effective.get(i);
                if (sd.cooldownSeconds < 0) {
                    errors.add("skill[" + i + "].cooldownSeconds cannot be negative");
                }
                if (sd.delaySeconds < 0) {
                    errors.add("skill[" + i + "].delaySeconds cannot be negative");
                }
                if (sd.requireTarget && sd.maxTargetRange <= 0) {
                    errors.add("skill[" + i + "].maxTargetRange must be > 0 when requireTarget=true");
                }
                checkFunctionRef("skill[" + i + "].functionId", sd.functionId, errors);
                checkFunctionRef("skill[" + i + "].delayedFunctionId", sd.delayedFunctionId, errors);
                checkFunctionRef("skill[" + i + "].toggleOffFunctionId", sd.toggleOffFunctionId, errors);
            }
        }

        if (role.passiveModules != null) {
            for (int i = 0; i < role.passiveModules.size(); i++) {
                CustomRoleData.PassiveModuleData pm = role.passiveModules.get(i);
                if (pm == null) continue;
                if (pm.intervalTicks <= 0) {
                    errors.add("passiveModules[" + i + "].intervalTicks must be >= 1");
                }
                checkFunctionRef("passiveModules[" + i + "].functionId", pm.functionId, errors);
            }
        }

        return new ValidationResult(errors.isEmpty(), errors, warnings);
    }

    public static ValidationResult validateItem(CustomItemData item) {
        List<String> errors = new ArrayList<>();
        List<String> warnings = new ArrayList<>();
        if (item == null) {
            errors.add("Item data is null");
            return new ValidationResult(false, errors, warnings);
        }

        String id = item.id == null ? "" : item.id.trim().toLowerCase(Locale.ROOT);
        if (id.isEmpty()) {
            errors.add("id must not be blank");
        } else if (!ID_PATTERN.matcher(id).matches()) {
            errors.add("id '" + id + "' must match ^[a-z0-9_]+$");
        }

        if (item.displayName == null || item.displayName.isBlank()) {
            warnings.add("displayName is blank; UI will fall back to id");
        }
        if (item.kind == null || item.kind.isBlank()) {
            errors.add("kind must be specified");
        } else {
            boolean validKind = false;
            for (CustomItemData.Kind k : CustomItemData.Kind.values()) {
                if (k.name().equalsIgnoreCase(item.kind.trim())) {
                    validKind = true;
                    break;
                }
            }
            if (!validKind) {
                errors.add("Unknown item kind: " + item.kind);
            }
        }
        if (item.maxStackSize < 1 || item.maxStackSize > 64) {
            errors.add("maxStackSize must be in [1, 64]");
        }
        if (item.durability < 0) {
            errors.add("durability cannot be negative");
        }
        checkResourceRef("useSound", item.useSound, errors);
        checkResourceRef("useParticle", item.useParticle, errors);
        checkResourceRef("fireSound", item.fireSound, errors);
        checkResourceRef("lethalDeathReason", item.lethalDeathReason, errors);
        checkResourceRef("killDeathReason", item.killDeathReason, errors);

        return new ValidationResult(errors.isEmpty(), errors, warnings);
    }

    private static void checkFunctionRef(String field, String fnId, List<String> errors) {
        if (fnId == null || fnId.isBlank()) {
            return;
        }
        String trimmed = fnId.trim();
        if (!trimmed.contains(":") || ResourceLocation.tryParse(trimmed) == null) {
            errors.add(field + " '" + trimmed + "' must be a valid <namespace>:<path> ResourceLocation");
        }
    }

    private static void checkResourceRef(String field, String rlStr, List<String> errors) {
        if (rlStr == null || rlStr.isBlank()) {
            return;
        }
        if (ResourceLocation.tryParse(rlStr.trim()) == null) {
            errors.add(field + " '" + rlStr + "' is not a valid ResourceLocation");
        }
    }
}
