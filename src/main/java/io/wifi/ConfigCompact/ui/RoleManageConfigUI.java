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

package io.wifi.ConfigCompact.ui;

import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.unlock.RoleJourneyClient;
import me.shedaniel.clothconfig2.api.ConfigBuilder;
import me.shedaniel.clothconfig2.api.ConfigCategory;
import me.shedaniel.clothconfig2.api.ConfigEntryBuilder;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import org.agmas.harpymodloader.config.HarpyModLoaderConfig;
import org.agmas.harpymodloader.modifiers.HMLModifiers;
import org.agmas.noellesroles.utils.RoleUtils;
import org.agmas.noellesroles.client.intro.IntroMarkup;

import java.text.Collator;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map.Entry;
import java.util.Set;

public class RoleManageConfigUI {

    public static HashMap<String, Boolean> RoleEnableStatus = new HashMap<>();
    public static HashMap<String, Boolean> ModifierEnableStatus = new HashMap<>();

    // ── 人数快照（设置页显示用）────────────────────────────────────────
    // 服务端在回角色 / 修饰符开关快照时一起带上：forced* = 强制值（-1 = 用自动公式），
    // auto* = 服务端按当前人数算出的自动值。设置页据此显示「自动 (N)」还是具体数字。
    /** 强制杀手人数（-1 = 自动）。 */
    public static int forcedKillerCount = -1;
    /** 强制义警人数（-1 = 自动）。 */
    public static int forcedVigilanteCount = -1;
    /** 强制中立人数（-1 = 自动）。 */
    public static int forcedNeutralCount = -1;
    /** 按当前人数算出的自动杀手人数。 */
    public static int autoKillerCount;
    /** 按当前人数算出的自动义警人数。 */
    public static int autoVigilanteCount;
    /** 按当前人数算出的自动中立人数。 */
    public static int autoNeutralCount;

    /** 收到服务端快照时更新人数（{@code RoleEnableInfoPacket}）。 */
    public static void setRoleCounts(int killer, int vigilante, int neutral,
            int autoKiller, int autoVigilante, int autoNeutral) {
        forcedKillerCount = killer;
        forcedVigilanteCount = vigilante;
        forcedNeutralCount = neutral;
        autoKillerCount = autoKiller;
        autoVigilanteCount = autoVigilante;
        autoNeutralCount = autoNeutral;
    }

    /**
     * 乐观写入某一种强制人数（{@link #forcedKillerCount} 那一族）。
     *
     * <p>
     * 游戏设置页点 {@code +/-/自动} 后先用它把本地镜像改成新值：服务端会广播一份真快照回来覆盖，
     * 但在那之前界面就读到旧值、连续点第二次还会按旧值加减而丢步。取值口径与
     * {@code /setRoleCount <kind> <n>} 一致，{@code -1} = 自动。
     *
     * @param kind {@code killer} / {@code vigilante} / {@code neutral}，其它值忽略
     */
    public static void setForcedRoleCount(String kind, int value) {
        switch (kind) {
            case "killer" -> forcedKillerCount = value;
            case "vigilante" -> forcedVigilanteCount = value;
            case "neutral" -> forcedNeutralCount = value;
            default -> {
                // 未知种类不猜，交给服务端快照决定
            }
        }
    }

    // ── 本局覆盖（设置页可改，直接影响下一局）────────────────────────────
    /** 本局时长覆盖（分钟）；{@code -1} = 跟随模式默认。 */
    public static int roundMinutes = -1;
    /** 本局初始金币覆盖；{@code -1} = 跟随配置，{@code 0} = 真的不发钱。 */
    public static int roundStartingMoney = -1;
    /** 配置里的初始金币（「自动」时显示它）。 */
    public static int defaultStartingMoney;

    /** 收到服务端快照时更新本局覆盖。 */
    public static void setRoundOverrides(int minutes, int startingMoney, int defaultMoney) {
        roundMinutes = minutes;
        roundStartingMoney = startingMoney;
        defaultStartingMoney = defaultMoney;
    }

    // ── 职业权重快照（设置页「职业概率」页签用）────────────────────────────
    public static final HashMap<String, Float> RoleWeights = new HashMap<>();
    public static boolean useCustomRoleWeights = true;
    public static boolean roleWeightsSynced = false;

    /** 收到服务端快照时更新职业权重镜像。 */
    public static void setRoleWeights(HashMap<String, Float> weights, boolean useCustom) {
        RoleWeights.clear();
        if (weights != null) {
            RoleWeights.putAll(weights);
        }
        useCustomRoleWeights = useCustom;
        roleWeightsSynced = true;
    }

    /** 获取某职业在客户端镜像中的权重（未配置时默认 1.0f）。 */
    public static float getRoleWeight(String roleId) {
        if (roleId == null) {
            return 1.0f;
        }
        Float value = RoleWeights.get(roleId);
        return value != null && value >= 0f ? value : 1.0f;
    }

    /** 乐观写入单个职业的本地权重镜像。 */
    public static void setRoleWeightLocal(String roleId, float weight) {
        if (roleId != null) {
            RoleWeights.put(roleId, Math.max(0f, weight));
        }
    }

    /** 乐观重置单个职业的本地权重镜像。 */
    public static void resetRoleWeightLocal(String roleId) {
        if (roleId != null) {
            RoleWeights.remove(roleId);
        }
    }

    /** 乐观清空全部本地权重镜像。 */
    public static void resetAllRoleWeightsLocal() {
        RoleWeights.clear();
    }

    // ── 自定义卡刷新池排除快照（设置页「自定义卡」页签用）──────────────────
    public static final Set<String> CustomCardDisabledRoles = new HashSet<>();
    public static boolean customCardPoolSynced = false;

    public static void setCustomCardDisabledRoles(java.util.Collection<String> disabled) {
        CustomCardDisabledRoles.clear();
        if (disabled != null) {
            for (String id : disabled) {
                if (id != null && !id.isBlank()) {
                    CustomCardDisabledRoles.add(id);
                }
            }
        }
        customCardPoolSynced = true;
    }

    public static boolean isCustomCardRoleDisabled(String roleId) {
        return roleId != null && CustomCardDisabledRoles.contains(roleId);
    }

    public static void setCustomCardRoleDisabledLocal(String roleId, boolean disabled) {
        if (roleId == null || roleId.isBlank()) {
            return;
        }
        if (disabled) {
            CustomCardDisabledRoles.add(roleId);
        } else {
            CustomCardDisabledRoles.remove(roleId);
        }
    }

    public static class RoleAndModifierSyncInfo {
        public HashMap<String, Boolean> roleInfo;
        public HashMap<String, Boolean> modifierInfo;
        /**
         * 服务端强制人数（-1 = 用自动公式）。
         *
         * <p>
         * 字段带初始值是有意的：老服务端发来的 JSON 里没有这些字段时，Gson 会走无参构造，
         * 于是 forced* 保持 -1（= 自动）而不是 0（= 一人都不要），不会把界面显示成错的数字。
         */
        public int forcedKillerCount = -1;
        public int forcedVigilanteCount = -1;
        public int forcedNeutralCount = -1;
        /** 服务端按当前人数算出的自动值。 */
        public int autoKillerCount;
        public int autoVigilanteCount;
        public int autoNeutralCount;

        /** 本局时长覆盖（分钟）；-1 = 跟随模式默认。 */
        public int roundMinutes = -1;
        /** 本局初始金币覆盖；-1 = 跟随配置，0 = 真的不发钱。 */
        public int roundStartingMoney = -1;
        /** 配置里的初始金币（设置页显示「自动 (N)」用）。 */
        public int defaultStartingMoney;

        /** 自定义职业权重表与总开关。 */
        public HashMap<String, Float> roleWeights = new HashMap<>();
        public boolean useCustomRoleWeights = true;
        /** 自定义卡刷新池排除的职业 ID 列表。 */
        public ArrayList<String> customCardDisabledRoles = new ArrayList<>();

        public RoleAndModifierSyncInfo() {
            this(new HashMap<>(), new HashMap<>());
        }

        public RoleAndModifierSyncInfo(HashMap<ResourceLocation, Boolean> roleInfos,
                HashMap<ResourceLocation, Boolean> modifierInfos) {
            this.roleInfo = new HashMap<>();
            this.modifierInfo = new HashMap<>();
            for (var r : roleInfos.entrySet()) {
                this.roleInfo.put(r.getKey().toString(), r.getValue());
            }
            for (var r : modifierInfos.entrySet()) {
                this.modifierInfo.put(r.getKey().toString(), r.getValue());
            }
        }
    }

    public static void setRoleInfo(HashMap<String, Boolean> packetInfo) {
        RoleEnableStatus.clear();
        RoleEnableStatus.putAll(packetInfo);
    }

    public static void setModifierInfo(HashMap<String, Boolean> packetInfo) {
        ModifierEnableStatus.clear();
        ModifierEnableStatus.putAll(packetInfo);
    }

    public static Screen getScreen(Screen parent) {
        ConfigBuilder builder = ConfigBuilder.create()
                .setParentScreen(parent)
                .setTitle(Component.translatable("title.starrailexpress.role_config"));
        ConfigEntryBuilder entryBuilder = builder.entryBuilder();
        ConfigCategory roleCategory = builder
                .getOrCreateCategory(Component.translatable("category.starrailexpress.config.role"));
        ConfigCategory modifierCategory = builder
                .getOrCreateCategory(Component.translatable("category.starrailexpress.config.modifier"));
        if (Minecraft.getInstance().player == null) {
            RoleEnableStatus.clear();
            ModifierEnableStatus.clear();
        }
        if (RoleEnableStatus.isEmpty()) {
            RoleEnableStatus.clear();
            for (var info : TMMRoles.ROLES.keySet()) {
                if (HarpyModLoaderConfig.HANDLER.instance().getDisabled().contains(info.toString())) {
                    RoleEnableStatus.put(info.toString(), false);
                } else {
                    RoleEnableStatus.put(info.toString(), true);
                }
            }
        }
        if (ModifierEnableStatus.isEmpty()) {
            ModifierEnableStatus.clear();
            for (var info : HMLModifiers.MODIFIERS) {
                if (HarpyModLoaderConfig.HANDLER.instance().disabledModifiers.contains(info.identifier().toString())) {
                    ModifierEnableStatus.put(info.identifier().toString(), false);
                } else {
                    ModifierEnableStatus.put(info.identifier().toString(), true);
                }
            }
        }
        ArrayList<Entry<String, Boolean>> entrySets = new ArrayList<>(RoleEnableStatus.entrySet());
        Set<String> lockedAtOpen = Set.copyOf(RoleJourneyClient.state().locked());
        var changedRoles = new HashMap<String, Boolean>();
        sortRoles(entrySets, lockedAtOpen);
        for (var info : entrySets) {
            var roleId = info.getKey();
            Component label = Component.translatable("option.starrailexpress.role_enable_option",
                    RoleUtils.getTeamName(ResourceLocation.tryParse(roleId)),
                    RoleUtils.getRoleName(ResourceLocation.tryParse(roleId)), roleId);
            if (lockedAtOpen.contains(roleId)) {
                // 只读文字没有开关和「重置」按钮，也不会参与 Cloth 的批量重置。
                roleCategory.addEntry(entryBuilder.startTextDescription(Component.empty()
                        .append(Component.translatable("screen.game_manage.role_locked")
                                .withStyle(ChatFormatting.RED, ChatFormatting.BOLD))
                        .append("  ")
                        .append(label.copy().withStyle(ChatFormatting.GRAY, ChatFormatting.STRIKETHROUGH)))
                        .build());
                continue;
            }
            roleCategory.addEntry(
                    entryBuilder.startBooleanToggle(label, info.getValue())
                            .setRequirement(() -> !RoleJourneyClient.state().locked().contains(roleId))
                            .setDefaultValue(true) // Recommended: Used when user click "Reset"
                            .setTooltip(Component.translatable("option.starrailexpress.role_id_tooltip",
                                    info.getKey().toString(), IntroMarkup.readable(RoleUtils.getRoleDescription(roleId), null)))
                            .setSaveConsumer(newValue -> {
                                if (!RoleJourneyClient.state().locked().contains(roleId)
                                        && !newValue.equals(RoleEnableStatus.get(roleId))) {
                                    changedRoles.put(roleId, newValue);
                                    RoleEnableStatus.put(roleId, newValue);
                                }
                            })
                            .build());
        }
        for (var info : ModifierEnableStatus.entrySet()) {
            var roleId = info.getKey();
            modifierCategory.addEntry(
                    entryBuilder
                            .startBooleanToggle(
                                    Component.translatable("option.starrailexpress.modifier_enable_option",
                                            RoleUtils.getModifierName(ResourceLocation.tryParse(roleId)), roleId),
                                    info.getValue())
                            .setDefaultValue(true) // Recommended: Used when user click "Reset"
                            .setTooltip(Component.translatable("option.starrailexpress.role_id_tooltip",
                                    info.getKey().toString(), IntroMarkup.readable(RoleUtils.getModifierDescription(roleId), null)))
                            .setSaveConsumer(newValue -> ModifierEnableStatus.put(roleId, newValue))
                            .build());
        }

        builder.setSavingRunnable(() -> {
            // 保存其它职业或修饰符时，保留锁定职业的原始配置，不把解锁限制写成永久禁用。
            Set<String> locked = new HashSet<>(lockedAtOpen);
            locked.addAll(RoleJourneyClient.state().locked());
            var disabled = HarpyModLoaderConfig.HANDLER.instance().disabled;
            disabled.retainAll(locked);
            for (Entry<String, Boolean> entry : RoleEnableStatus.entrySet()) {
                if (!locked.contains(entry.getKey()) && !entry.getValue()) {
                    disabled.add(entry.getKey());
                }
            }
            HarpyModLoaderConfig.HANDLER.instance().disabledModifiers.clear();
            for (Entry<String, Boolean> entry : ModifierEnableStatus.entrySet()) {
                if (!entry.getValue()) {
                    HarpyModLoaderConfig.HANDLER.instance().disabledModifiers.add(entry.getKey());
                }
            }
            HarpyModLoaderConfig.HANDLER.save();

            if (Minecraft.getInstance().player != null && Minecraft.getInstance().player.connection != null
                    && !Minecraft.getInstance().isLocalServer()) {
                if (Minecraft.getInstance().player.hasPermissions(2)) {
                    String roleCommandPrefix = "setEnabledRole";
                    String modifierCommandPrefix = "setEnabledModifier";
                    if (locked.isEmpty()) {
                        Minecraft.getInstance().player.connection.sendCommand(roleCommandPrefix + " enableAll");
                    } else {
                        // 全量启用再逐个禁用会短暂放开未解锁职业，只发送已解锁项的实际改动。
                        for (var change : changedRoles.entrySet()) {
                            if (!locked.contains(change.getKey())) {
                                Minecraft.getInstance().player.connection.sendCommand(
                                        roleCommandPrefix + " " + change.getKey() + " " + change.getValue());
                            }
                        }
                    }
                    Minecraft.getInstance().player.connection.sendCommand(modifierCommandPrefix + " enableAll");
                    for (var role : HarpyModLoaderConfig.HANDLER.instance().disabledModifiers) {
                        Minecraft.getInstance().player.connection
                                .sendCommand(modifierCommandPrefix + " " + role + " false");
                    }
                    if (locked.isEmpty()) {
                        for (var role : disabled) {
                            Minecraft.getInstance().player.connection
                                    .sendCommand(roleCommandPrefix + " " + role + " false");
                        }
                    }
                }
            }
        });
        return builder.build();
    }

    private static void sortRoles(ArrayList<Entry<String, Boolean>> clone, Set<String> locked) {
        Collator collator = Collator.getInstance();
        boolean killerFirst = false;
        clone.sort((ea, eb) -> {
            int lockOrder = Boolean.compare(locked.contains(ea.getKey()), locked.contains(eb.getKey()));
            if (lockOrder != 0) {
                return lockOrder;
            }
            SRERole a = TMMRoles.ROLES.get(ResourceLocation.parse(ea.getKey()));
            SRERole b = TMMRoles.ROLES.get(ResourceLocation.parse(eb.getKey()));
            int rt_a = RoleUtils.getRoleType(a);
            int rt_b = RoleUtils.getRoleType(b);
            if (a != null && b != null) {
                if (rt_a > rt_b)
                    return killerFirst ? -1 : 1;
                if (rt_a < rt_b)
                    return killerFirst ? 1 : -1;
                if (a.identifier().getNamespace().equals(b.identifier().getNamespace())) {
                    String r_a = RoleUtils.getRoleName(a).getString();
                    String r_b = RoleUtils.getRoleName(b).getString();
                    return collator.compare(r_a, r_b);
                } else {
                    String nameSpaceA = a.identifier().getNamespace();
                    String nameSpaceB = b.identifier().getNamespace();
                    return collator.compare(nameSpaceA, nameSpaceB);
                }
            } else {
                return 0;
            }
        });
    }

    public static void startConfigUI() {
        Screen screen = getScreen(Minecraft.getInstance().screen);
        Minecraft.getInstance().setScreen(screen);
    }
}
