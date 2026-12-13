package net.exmo.sre.npc.client;

import io.wifi.starrailexpress.client.ui.SRETheme;
import net.exmo.sre.npc.data.NpcConfigData;
import net.exmo.sre.npc.data.NpcDropEntry;
import net.exmo.sre.npc.data.NpcItemSpec;
import net.exmo.sre.npc.data.NpcTradeOffer;
import net.exmo.sre.npc.data.NpcWaypoint;
import net.exmo.sre.npc.entity.SreNpcEntity;
import net.exmo.sre.npc.network.NpcPayloads;
import net.exmo.sre.npc.runtime.NpcItemStackHelper;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 全功能 NPC 视觉化配置界面：5 个分页支持模型/皮肤/装备复制/掉落/交易/对话/路径点/三大拓展补丁。
 */
@Environment(EnvType.CLIENT)
public class NpcConfigScreen extends Screen {

    private static final List<String> MODEL_PRESETS = List.of(
            "minecraft:player", "minecraft:villager", "minecraft:iron_golem",
            "minecraft:skeleton", "minecraft:zombie", "minecraft:armor_stand", "minecraft:pillager");
    private static final List<String> ARM_STYLES = List.of("AUTO", "WIDE", "SLIM");
    private static final List<String> POSES = List.of("STANDING", "CROUCHING", "SITTING", "SLEEPING");
    private static final List<String> INTERACT_MODES = List.of(
            "DIALOGUE", "MODULE_SERVICE", "TRADE", "DIALOGUE_AND_TRADE", "WITNESS", "NONE");
    private static final List<String> MOVE_MODES = List.of("STATIONARY", "PATROL_LOOP", "PATROL_PINGPONG", "PATROL_ONCE", "WANDER");
    private static final List<String> CLUE_PRECISIONS = List.of("VAGUE", "MEDIUM", "EXACT");
    private static final List<String> FLEE_MODES = List.of("WITNESS_OR_HURT", "ARMED_PLAYERS", "ALWAYS_PLAYERS", "KILLER_NEARBY");
    private static final List<String> GUARD_MODES = List.of("WARN_AND_EXPOSE", "WARN_ARMED", "EXPOSE_KILLER", "PURSUE_AND_STRIKE");
    private static final String[] TAB_NAMES = {"基础/模型", "战斗/装备", "交互/交易", "巡逻/路径", "NPC模块"};
    private static final String[] MODULE_TITLES = {
            "目击者", "逃跑反应", "安保警卫", "头顶气泡",
            "船医医疗", "情报线人", "随行保镖", "电力技师", "盲盒赌徒",
            "法医验尸", "列车乘务", "餐车调酒", "悬赏委托", "安检监控"
    };
    private static final String[] MODULE_DESCS = {
            "目击附近行凶/发现尸体，提供盘问与封口",
            "被攻击或目击危险玩家时自动导航逃离",
            "巡检持械玩家、响警报并施加发光/追击",
            "定期在头顶显示日常台词或受惊台词",
            "治疗解毒/限购护盾及限额舒缓光环",
            "限次购买实时风声（含杀手假线报反制）",
            "付费雇佣贴身护卫，契约后带休整冷却",
            "合闸供电（含全局冷却与杀手破坏反制）",
            "负期望轮盘抽奖（金币/物品/增益/整蛊）",
            "现场尸检死因与毒理自检（含销毁物证）",
            "复位卡死/爆破车门、调换任务或紧急锁厢",
            "功能特调鸡尾酒、社交敬酒与暗中掺假毒",
            "发放限时巡查/任务/勘查悬赏，凭实绩领奖",
            "过闸金属探测蜂鸣与表观通行日志（可黑入）"
    };

    private final boolean isBlockMode;
    private final @Nullable BlockPos blockPos;
    private final int entityId;
    private final String persistentId;
    private final double anchorX, anchorY, anchorZ;
    private final float anchorYaw;
    private final NpcConfigData config;
    private final List<String> dialogueIds;
    private final Map<String, NpcConfigData> presets;
    private final List<String> presetIds;

    private int activeTab = 0;
    private int selectedTradeIdx = 0;
    private int selectedDropIdx = 0;
    private int selectedWpIdx = 0;
    private int selectedModuleIdx = 0;
    private int moduleListScroll = 0;
    private String selectedPresetId = "";
    private @Nullable SreNpcEntity previewEntity;
    private boolean previewDirty = true;

    private int panelX, panelY, panelW, panelH;
    private final List<LabeledBox> labels = new ArrayList<>();
    private final List<Runnable> commitHooks = new ArrayList<>();

    private record LabeledBox(int x, int y, String label) {
    }

    private NpcConfigScreen(boolean isBlockMode, @Nullable BlockPos blockPos,
                            int entityId, String persistentId,
                            double ax, double ay, double az, float ayaw,
                            NpcConfigData config, List<String> dialogueIds,
                            Map<String, NpcConfigData> presets) {
        super(Component.literal("NPC 配置编辑器"));
        this.isBlockMode = isBlockMode;
        this.blockPos = blockPos;
        this.entityId = entityId;
        this.persistentId = persistentId == null ? "" : persistentId;
        this.anchorX = ax;
        this.anchorY = ay;
        this.anchorZ = az;
        this.anchorYaw = ayaw;
        this.config = config.copy();
        this.config.normalize();
        this.dialogueIds = dialogueIds != null ? dialogueIds : List.of();
        this.presets = presets != null ? presets : new LinkedHashMap<>();
        this.presetIds = new ArrayList<>(this.presets.keySet());
        Collections.sort(this.presetIds);
        if (!this.presetIds.isEmpty()) {
            this.selectedPresetId = this.presetIds.get(0);
        }
    }

    public static NpcConfigScreen forBlock(BlockPos pos, NpcConfigData cfg, List<String> dialogueIds,
                                           Map<String, NpcConfigData> presets) {
        return new NpcConfigScreen(true, pos, -1, "",
                pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, 0f, cfg, dialogueIds, presets);
    }

    public static NpcConfigScreen forEntity(int entityId, String persistentId,
                                            double x, double y, double z, float yaw,
                                            NpcConfigData cfg, List<String> dialogueIds,
                                            Map<String, NpcConfigData> presets) {
        return new NpcConfigScreen(false, null, entityId, persistentId, x, y, z, yaw, cfg, dialogueIds, presets);
    }

    @Override
    protected void init() {
        this.panelW = Math.min(640, this.width - 20);
        this.panelH = Math.min(360, this.height - 20);
        this.panelX = (this.width - this.panelW) / 2;
        this.panelY = (this.height - this.panelH) / 2;
        rebuildTab();
    }

    private void commitCurrentTab() {
        for (Runnable r : commitHooks) r.run();
        config.normalize();
    }

    private void switchTab(int tab) {
        commitCurrentTab();
        this.activeTab = tab;
        rebuildTab();
    }

    private void rebuildTab() {
        this.clearWidgets();
        labels.clear();
        commitHooks.clear();
        this.previewDirty = true;

        int tabW = (panelW - 24) / TAB_NAMES.length;
        for (int i = 0; i < TAB_NAMES.length; i++) {
            final int t = i;
            String label = (i == activeTab ? "▶ " : "") + TAB_NAMES[i];
            this.addRenderableWidget(Button.builder(Component.literal(label), b -> switchTab(t))
                    .bounds(panelX + 12 + i * tabW, panelY + 26, tabW - 4, 20)
                    .build());
        }

        int bodyX = panelX + 14;
        int bodyY = panelY + 56;
        switch (activeTab) {
            case 0 -> buildBasicTab(bodyX, bodyY);
            case 1 -> buildCombatEquipTab(bodyX, bodyY);
            case 2 -> buildInteractTradeTab(bodyX, bodyY);
            case 3 -> buildPathTab(bodyX, bodyY);
            case 4 -> buildPatchTab(bodyX, bodyY);
        }

        int footerY = panelY + panelH - 28;
        this.addRenderableWidget(Button.builder(Component.literal("保存并应用"), b -> saveAndClose())
                .bounds(panelX + panelW - 180, footerY, 90, 20).build());
        this.addRenderableWidget(Button.builder(Component.literal("取消"), b -> onClose())
                .bounds(panelX + panelW - 82, footerY, 70, 20).build());
    }

    private void buildBasicTab(int x, int y) {
        int colW = 195;
        EditBox nameBox = addBox(x, y, colW, "显示名称", config.name, 64);
        EditBox subBox = addBox(x, y + 34, colW, "副标题", config.subtitle, 64);
        EditBox colorBox = addBox(x, y + 68, 92, "名称颜色", config.nameColor, 10);
        EditBox scaleBox = addBox(x + 103, y + 68, 92, "模型缩放", String.valueOf(config.scale), 8);

        EditBox modelBox = addBox(x, y + 102, colW - 54, "模型类型", config.modelType, 96);
        this.addRenderableWidget(Button.builder(Component.literal("预设"), b -> {
            commitCurrentTab();
            config.modelType = NpcClientSpecFormat.cycleValue(config.modelType, MODEL_PRESETS);
            rebuildTab();
        }).bounds(x + colW - 50, y + 112, 50, 18).build());

        EditBox skinBox = addBox(x, y + 136, colW, "皮肤(玩家名/UUID/URL)", config.skinSource, 256);

        int cx = x + colW + 16;
        this.addRenderableWidget(Button.builder(Component.literal("显示名牌: " + (config.showName ? "开" : "关")), b -> {
            commitCurrentTab();
            config.showName = !config.showName;
            rebuildTab();
        }).bounds(cx, y + 10, 180, 20).build());

        this.addRenderableWidget(Button.builder(Component.literal("手臂粗细: " + config.armStyle), b -> {
            commitCurrentTab();
            config.armStyle = NpcClientSpecFormat.cycleValue(config.armStyle, ARM_STYLES);
            rebuildTab();
        }).bounds(cx, y + 36, 180, 20).build());

        this.addRenderableWidget(Button.builder(Component.literal("姿态: " + config.pose), b -> {
            commitCurrentTab();
            config.pose = NpcClientSpecFormat.cycleValue(config.pose, POSES);
            rebuildTab();
        }).bounds(cx, y + 62, 180, 20).build());

        this.addRenderableWidget(Button.builder(Component.literal("注视最近玩家: " + (config.lookAtNearestPlayer ? "开" : "关")), b -> {
            commitCurrentTab();
            config.lookAtNearestPlayer = !config.lookAtNearestPlayer;
            rebuildTab();
        }).bounds(cx, y + 88, 180, 20).build());

        this.addRenderableWidget(Button.builder(Component.literal("无重力: " + (config.noGravity ? "开" : "关")), b -> {
            commitCurrentTab();
            config.noGravity = !config.noGravity;
            rebuildTab();
        }).bounds(cx, y + 114, 180, 20).build());

        if (!isBlockMode) {
            this.addRenderableWidget(Button.builder(Component.literal("大厅常驻模式: " + (config.persistentLobby ? "是" : "否")), b -> {
                commitCurrentTab();
                config.persistentLobby = !config.persistentLobby;
                rebuildTab();
            }).bounds(cx, y + 140, 180, 20).build());
        }

        // 预设模板切换、套用与保存
        int preY = y + 174;
        String preLabel = selectedPresetId.isEmpty() ? "预设库: 无" : "预设: " + selectedPresetId;
        this.addRenderableWidget(Button.builder(Component.literal(preLabel), b -> {
            if (!presetIds.isEmpty()) {
                selectedPresetId = NpcClientSpecFormat.cycleValue(selectedPresetId, presetIds);
                rebuildTab();
            }
        }).bounds(x, preY, 150, 20).build());
        this.addRenderableWidget(Button.builder(Component.literal("套用预设"), b -> {
            NpcConfigData p = presets.get(selectedPresetId);
            if (p != null) {
                commitCurrentTab();
                applyPresetKeepingIdentity(p);
                rebuildTab();
            }
        }).bounds(x + 156, preY, 76, 20).build());
        this.addRenderableWidget(Button.builder(Component.literal("另存为预设"), b -> {
            commitCurrentTab();
            String saveId = config.name.replaceAll("[^a-zA-Z0-9_\\-]", "_").toLowerCase(java.util.Locale.ROOT);
            if (saveId.isBlank()) saveId = "preset_" + System.currentTimeMillis() % 10000;
            presets.put(saveId, config.copy());
            if (!presetIds.contains(saveId)) {
                presetIds.add(saveId);
                Collections.sort(presetIds);
            }
            selectedPresetId = saveId;
            ClientPlayNetworking.send(new NpcPayloads.SaveNpcPresetC2SPayload(saveId, config.toJson()));
            rebuildTab();
        }).bounds(x + 238, preY, 84, 20).build());

        commitHooks.add(() -> {
            config.name = nameBox.getValue();
            config.subtitle = subBox.getValue();
            config.nameColor = colorBox.getValue();
            config.scale = NpcClientSpecFormat.parseFloatSafe(scaleBox.getValue(), config.scale);
            config.modelType = modelBox.getValue();
            config.skinSource = skinBox.getValue();
        });
    }

    private void buildCombatEquipTab(int x, int y) {
        this.addRenderableWidget(Button.builder(Component.literal("可被杀死: " + (config.killable ? "是" : "否")), b -> {
            commitCurrentTab();
            config.killable = !config.killable;
            rebuildTab();
        }).bounds(x, y + 4, 130, 20).build());
        this.addRenderableWidget(Button.builder(Component.translatable("screen.starrailexpress.npc.faction",
                Component.translatable("screen.starrailexpress.npc.faction." + config.faction.name().toLowerCase(java.util.Locale.ROOT))), b -> {
            commitCurrentTab();
            NpcConfigData.Faction[] factions = NpcConfigData.Faction.values();
            config.faction = factions[(config.faction.ordinal() + 1) % factions.length];
            rebuildTab();
        }).bounds(x, y + 212, 150, 20).build());

        EditBox hpBox = addBox(x + 140, y, 80, "最大血量", String.valueOf(config.maxHealth), 10);
        EditBox respawnBox = addBox(x + 228, y, 90, "复活tick(-1不复活)", String.valueOf(config.respawnDelayTicks), 10);
        EditBox killCoinBox = addBox(x + 326, y, 85, "击杀赏金", String.valueOf(config.rewardCoinsOnKill), 10);

        this.addRenderableWidget(Button.builder(Component.literal("死后尸体: " + (config.spawnCorpseOnDeath ? "开" : "关")), b -> {
            commitCurrentTab();
            config.spawnCorpseOnDeath = !config.spawnCorpseOnDeath;
            rebuildTab();
        }).bounds(x + 420, y + 10, 95, 20).build());

        this.addRenderableWidget(Button.builder(Component.literal("掉落装备: " + (config.dropEquipmentOnDeath ? "开" : "关")), b -> {
            commitCurrentTab();
            config.dropEquipmentOnDeath = !config.dropEquipmentOnDeath;
            rebuildTab();
        }).bounds(x + 520, y + 10, 90, 20).build());

        // 6 装备槽
        List<EditBox> eqBoxes = new ArrayList<>();
        String[] eqLabels = {"主手(mainhand)", "副手(offhand)", "头盔(head)", "胸甲(chest)", "护腿(legs)", "靴子(feet)"};
        for (int i = 0; i < NpcConfigData.EQUIPMENT_KEYS.size(); i++) {
            String key = NpcConfigData.EQUIPMENT_KEYS.get(i);
            int ex = x + (i % 2) * 205;
            int ey = y + 36 + (i / 2) * 34;
            eqBoxes.add(addBox(ex, ey, 195, eqLabels[i], NpcClientSpecFormat.formatSpec(config.equipment.get(key)), 160));
        }

        // 一键复制当前玩家手上/身上装备
        int copyY = y + 142;
        this.addRenderableWidget(Button.builder(Component.literal("复制手持主手"), b -> {
            commitCurrentTab();
            copyPlayerSlot(EquipmentSlot.MAINHAND, "mainhand");
            rebuildTab();
        }).bounds(x, copyY, 96, 18).build());
        this.addRenderableWidget(Button.builder(Component.literal("复制副手"), b -> {
            commitCurrentTab();
            copyPlayerSlot(EquipmentSlot.OFFHAND, "offhand");
            rebuildTab();
        }).bounds(x + 102, copyY, 80, 18).build());
        this.addRenderableWidget(Button.builder(Component.literal("复制穿戴护甲"), b -> {
            commitCurrentTab();
            copyPlayerSlot(EquipmentSlot.HEAD, "head");
            copyPlayerSlot(EquipmentSlot.CHEST, "chest");
            copyPlayerSlot(EquipmentSlot.LEGS, "legs");
            copyPlayerSlot(EquipmentSlot.FEET, "feet");
            rebuildTab();
        }).bounds(x + 188, copyY, 100, 18).build());
        this.addRenderableWidget(Button.builder(Component.literal("主手设为掉落"), b -> {
            commitCurrentTab();
            if (minecraft != null && minecraft.player != null && minecraft.level != null) {
                ItemStack held = minecraft.player.getMainHandItem();
                if (!held.isEmpty()) {
                    NpcDropEntry d = new NpcDropEntry();
                    d.item = NpcItemStackHelper.fromItemStack(held, minecraft.level.registryAccess());
                    d.minCount = d.item.count;
                    d.maxCount = d.item.count;
                    config.drops.add(d);
                    selectedDropIdx = config.drops.size() - 1;
                }
            }
            rebuildTab();
        }).bounds(x + 294, copyY, 96, 18).build());

        // 右侧：事件触发函数/指令 & 掉落物
        int rx = x + 416;
        EditBox spawnFn = addBox(rx, y + 36, 195, "生成函数/指令(;)分隔", joinFnCmd(config.onSpawnFunction, config.onSpawnCommand), 200);
        EditBox intFn = addBox(rx, y + 70, 195, "交互函数/指令(;)分隔", joinFnCmd(config.onInteractFunction, config.onInteractCommand), 200);
        EditBox hurtFn = addBox(rx, y + 104, 195, "受伤函数/指令(;)分隔", joinFnCmd(config.onHurtFunction, config.onHurtCommand), 200);
        EditBox deathFn = addBox(rx, y + 138, 195, "死亡函数/指令(;)分隔", joinFnCmd(config.onDeathFunction, config.onDeathCommand), 200);

        // 底部掉落条目快速编辑
        int dropY = y + 172;
        this.addRenderableWidget(Button.builder(Component.literal("+掉落"), b -> {
            commitCurrentTab();
            NpcDropEntry d = new NpcDropEntry();
            d.item = new NpcItemSpec("minecraft:emerald", 1);
            config.drops.add(d);
            selectedDropIdx = config.drops.size() - 1;
            rebuildTab();
        }).bounds(x, dropY + 10, 56, 18).build());
        this.addRenderableWidget(Button.builder(Component.literal("切换掉落(" + config.drops.size() + ")"), b -> {
            commitCurrentTab();
            if (!config.drops.isEmpty()) selectedDropIdx = (selectedDropIdx + 1) % config.drops.size();
            rebuildTab();
        }).bounds(x + 60, dropY + 10, 110, 18).build());
        this.addRenderableWidget(Button.builder(Component.literal("-删当前"), b -> {
            commitCurrentTab();
            if (selectedDropIdx >= 0 && selectedDropIdx < config.drops.size()) {
                config.drops.remove(selectedDropIdx);
                selectedDropIdx = Math.max(0, selectedDropIdx - 1);
            }
            rebuildTab();
        }).bounds(x + 174, dropY + 10, 62, 18).build());

        NpcDropEntry curDrop = (!config.drops.isEmpty() && selectedDropIdx < config.drops.size())
                ? config.drops.get(Math.max(0, selectedDropIdx)) : null;
        EditBox dropItemBox = addBox(x + 244, dropY, 170, "掉落物品(id*数量)", curDrop == null ? "" : NpcClientSpecFormat.formatSpec(curDrop.item), 128);
        EditBox dropChanceBox = addBox(x + 422, dropY, 90, "概率(0~1)", curDrop == null ? "1.0" : String.valueOf(curDrop.chance), 10);
        EditBox dropMaxBox = addBox(x + 520, dropY, 90, "最大数量", curDrop == null ? "1" : String.valueOf(curDrop.maxCount), 6);

        commitHooks.add(() -> {
            config.maxHealth = NpcClientSpecFormat.parseDoubleSafe(hpBox.getValue(), config.maxHealth);
            config.respawnDelayTicks = NpcClientSpecFormat.parseIntSafe(respawnBox.getValue(), config.respawnDelayTicks);
            config.rewardCoinsOnKill = NpcClientSpecFormat.parseIntSafe(killCoinBox.getValue(), config.rewardCoinsOnKill);
            for (int i = 0; i < NpcConfigData.EQUIPMENT_KEYS.size(); i++) {
                String key = NpcConfigData.EQUIPMENT_KEYS.get(i);
                NpcItemSpec spec = NpcClientSpecFormat.parseSpec(eqBoxes.get(i).getValue());
                if (spec.isEmpty()) config.equipment.remove(key);
                else config.equipment.put(key, spec);
            }
            String[] sp = splitFnCmd(spawnFn.getValue());
            config.onSpawnFunction = sp[0]; config.onSpawnCommand = sp[1];
            String[] in = splitFnCmd(intFn.getValue());
            config.onInteractFunction = in[0]; config.onInteractCommand = in[1];
            String[] hu = splitFnCmd(hurtFn.getValue());
            config.onHurtFunction = hu[0]; config.onHurtCommand = hu[1];
            String[] de = splitFnCmd(deathFn.getValue());
            config.onDeathFunction = de[0]; config.onDeathCommand = de[1];
            if (curDrop != null) {
                curDrop.item = NpcClientSpecFormat.parseSpec(dropItemBox.getValue());
                curDrop.chance = NpcClientSpecFormat.parseDoubleSafe(dropChanceBox.getValue(), curDrop.chance);
                curDrop.minCount = curDrop.item.count;
                curDrop.maxCount = Math.max(curDrop.minCount, NpcClientSpecFormat.parseIntSafe(dropMaxBox.getValue(), curDrop.maxCount));
            }
        });
    }

    private void buildInteractTradeTab(int x, int y) {
        this.addRenderableWidget(Button.builder(Component.literal("交互模式: " + config.interactMode), b -> {
            commitCurrentTab();
            config.interactMode = NpcClientSpecFormat.cycleValue(config.interactMode, INTERACT_MODES);
            rebuildTab();
        }).bounds(x, y + 8, 195, 20).build());

        EditBox dlgBox = addBox(x + 205, y, 165, "绑定对话 ID", config.dialogueId, 96);
        this.addRenderableWidget(Button.builder(Component.literal("选现有"), b -> {
            commitCurrentTab();
            if (!dialogueIds.isEmpty()) {
                config.dialogueId = NpcClientSpecFormat.cycleValue(config.dialogueId, dialogueIds);
            }
            rebuildTab();
        }).bounds(x + 376, y + 10, 62, 18).build());

        this.addRenderableWidget(Button.builder(Component.literal("对话编辑器"), b ->
                ClientPlayNetworking.send(new NpcPayloads.RequestDialogueEditorC2SPayload()))
                .bounds(x + 444, y + 10, 90, 18).build());

        EditBox tradeTitleBox = addBox(x, y + 36, 195, "交易界面标题", config.tradeTitle, 64);

        this.addRenderableWidget(Button.builder(Component.literal("+新增交易"), b -> {
            commitCurrentTab();
            NpcTradeOffer offer = new NpcTradeOffer();
            offer.costCoins = 10;
            offer.rewardItems.add(new NpcItemSpec("minecraft:apple", 1));
            config.trades.add(offer);
            selectedTradeIdx = config.trades.size() - 1;
            rebuildTab();
        }).bounds(x + 205, y + 46, 80, 20).build());

        this.addRenderableWidget(Button.builder(Component.literal("切换配方(" + (config.trades.isEmpty() ? 0 : (selectedTradeIdx + 1)) + "/" + config.trades.size() + ")"), b -> {
            commitCurrentTab();
            if (!config.trades.isEmpty()) selectedTradeIdx = (selectedTradeIdx + 1) % config.trades.size();
            rebuildTab();
        }).bounds(x + 292, y + 46, 130, 20).build());

        this.addRenderableWidget(Button.builder(Component.literal("-删除配方"), b -> {
            commitCurrentTab();
            if (selectedTradeIdx >= 0 && selectedTradeIdx < config.trades.size()) {
                config.trades.remove(selectedTradeIdx);
                selectedTradeIdx = Math.max(0, selectedTradeIdx - 1);
            }
            rebuildTab();
        }).bounds(x + 428, y + 46, 80, 20).build());

        NpcTradeOffer cur = (!config.trades.isEmpty() && selectedTradeIdx < config.trades.size())
                ? config.trades.get(Math.max(0, selectedTradeIdx)) : null;

        EditBox costCoinsBox = addBox(x, y + 76, 95, "消耗金币", cur == null ? "0" : String.valueOf(cur.costCoins), 10);
        EditBox rewardCoinsBox = addBox(x + 103, y + 76, 95, "获得金币", cur == null ? "0" : String.valueOf(cur.rewardCoins), 10);
        EditBox maxUsesBox = addBox(x + 206, y + 76, 95, "全局限购(-1无限)", cur == null ? "-1" : String.valueOf(cur.maxUses), 8);
        EditBox descBox = addBox(x + 310, y + 76, 300, "配方说明", cur == null ? "" : cur.description, 64);

        EditBox costItemsBox = addBox(x, y + 112, 300, "消耗物品(以物换物, 逗号分隔 id*数量)",
                cur == null ? "" : NpcClientSpecFormat.formatSpecList(cur.costItems), 240);
        EditBox rewardItemsBox = addBox(x + 310, y + 112, 300, "获得物品(逗号分隔 id*数量)",
                cur == null ? "" : NpcClientSpecFormat.formatSpecList(cur.rewardItems), 240);

        EditBox fnCmdBox = addBox(x, y + 148, 390, "交易触发函数/指令(;)分隔",
                cur == null ? "" : joinFnCmd(cur.function, cur.command), 200);

        boolean onceFlag = cur != null && cur.oncePerPlayer;
        this.addRenderableWidget(Button.builder(Component.literal("每人限一次: " + (onceFlag ? "是" : "否")), b -> {
            commitCurrentTab();
            if (cur != null) cur.oncePerPlayer = !cur.oncePerPlayer;
            rebuildTab();
        }).bounds(x + 400, y + 158, 120, 20).build());

        this.addRenderableWidget(Button.builder(Component.literal("+主手入消耗"), b -> {
            commitCurrentTab();
            if (cur != null && minecraft != null && minecraft.player != null && minecraft.level != null) {
                ItemStack held = minecraft.player.getMainHandItem();
                if (!held.isEmpty()) {
                    cur.costItems.add(NpcItemStackHelper.fromItemStack(held, minecraft.level.registryAccess()));
                }
            }
            rebuildTab();
        }).bounds(x, y + 184, 100, 18).build());

        this.addRenderableWidget(Button.builder(Component.literal("+主手入奖励"), b -> {
            commitCurrentTab();
            if (cur != null && minecraft != null && minecraft.player != null && minecraft.level != null) {
                ItemStack held = minecraft.player.getMainHandItem();
                if (!held.isEmpty()) {
                    cur.rewardItems.add(NpcItemStackHelper.fromItemStack(held, minecraft.level.registryAccess()));
                }
            }
            rebuildTab();
        }).bounds(x + 106, y + 184, 100, 18).build());

        commitHooks.add(() -> {
            config.dialogueId = dlgBox.getValue();
            config.tradeTitle = tradeTitleBox.getValue();
            if (cur != null) {
                cur.costCoins = NpcClientSpecFormat.parseIntSafe(costCoinsBox.getValue(), cur.costCoins);
                cur.rewardCoins = NpcClientSpecFormat.parseIntSafe(rewardCoinsBox.getValue(), cur.rewardCoins);
                cur.maxUses = NpcClientSpecFormat.parseIntSafe(maxUsesBox.getValue(), cur.maxUses);
                cur.description = descBox.getValue();
                cur.costItems = NpcClientSpecFormat.parseSpecList(costItemsBox.getValue());
                cur.rewardItems = NpcClientSpecFormat.parseSpecList(rewardItemsBox.getValue());
                String[] fc = splitFnCmd(fnCmdBox.getValue());
                cur.function = fc[0]; cur.command = fc[1];
            }
        });
    }

    private void buildPathTab(int x, int y) {
        this.addRenderableWidget(Button.builder(Component.literal("移动模式: " + config.movementMode), b -> {
            commitCurrentTab();
            config.movementMode = NpcClientSpecFormat.cycleValue(config.movementMode, MOVE_MODES);
            rebuildTab();
        }).bounds(x, y + 8, 200, 20).build());

        EditBox speedBox = addBox(x + 210, y, 90, "移动速度", String.valueOf(config.moveSpeed), 8);
        EditBox wanderBox = addBox(x + 308, y, 90, "游荡半径", String.valueOf(config.wanderRadius), 8);

        this.addRenderableWidget(Button.builder(Component.literal("+脚下添加路点"), b -> {
            commitCurrentTab();
            if (minecraft != null && minecraft.player != null) {
                var p = minecraft.player;
                config.waypoints.add(new NpcWaypoint(p.getX(), p.getY(), p.getZ(), p.getYRot(), 20, 1.0, ""));
            } else {
                config.waypoints.add(new NpcWaypoint(anchorX, anchorY, anchorZ, anchorYaw, 20, 1.0, ""));
            }
            if ("STATIONARY".equals(config.movementMode)) config.movementMode = "PATROL_LOOP";
            selectedWpIdx = config.waypoints.size() - 1;
            rebuildTab();
        }).bounds(x, y + 40, 110, 20).build());

        this.addRenderableWidget(Button.builder(Component.literal("切换路点(" + (config.waypoints.isEmpty() ? 0 : (selectedWpIdx + 1)) + "/" + config.waypoints.size() + ")"), b -> {
            commitCurrentTab();
            if (!config.waypoints.isEmpty()) selectedWpIdx = (selectedWpIdx + 1) % config.waypoints.size();
            rebuildTab();
        }).bounds(x + 118, y + 40, 130, 20).build());

        this.addRenderableWidget(Button.builder(Component.literal("-删除当前"), b -> {
            commitCurrentTab();
            if (selectedWpIdx >= 0 && selectedWpIdx < config.waypoints.size()) {
                config.waypoints.remove(selectedWpIdx);
                selectedWpIdx = Math.max(0, selectedWpIdx - 1);
            }
            rebuildTab();
        }).bounds(x + 256, y + 40, 82, 20).build());

        this.addRenderableWidget(Button.builder(Component.literal("清空路径"), b -> {
            commitCurrentTab();
            config.waypoints.clear();
            selectedWpIdx = 0;
            rebuildTab();
        }).bounds(x + 344, y + 40, 74, 20).build());

        NpcWaypoint wp = (!config.waypoints.isEmpty() && selectedWpIdx < config.waypoints.size())
                ? config.waypoints.get(Math.max(0, selectedWpIdx)) : null;
        EditBox wx = addBox(x, y + 72, 95, "X", wp == null ? "" : fmt(wp.x), 14);
        EditBox wy = addBox(x + 102, y + 72, 95, "Y", wp == null ? "" : fmt(wp.y), 14);
        EditBox wz = addBox(x + 204, y + 72, 95, "Z", wp == null ? "" : fmt(wp.z), 14);
        EditBox wyaw = addBox(x + 306, y + 72, 70, "Yaw", wp == null ? "" : fmt(wp.yaw), 10);
        EditBox wPause = addBox(x, y + 108, 95, "停留tick", wp == null ? "20" : String.valueOf(wp.pauseTicks), 8);
        EditBox wSpeed = addBox(x + 102, y + 108, 95, "路点倍速", wp == null ? "1.0" : String.valueOf(wp.speed), 8);
        EditBox wAction = addBox(x + 204, y + 108, 210, "动作(SAY:/POSE:/FN:/CMD:/SWING)", wp == null ? "" : wp.action, 96);

        commitHooks.add(() -> {
            config.moveSpeed = NpcClientSpecFormat.parseDoubleSafe(speedBox.getValue(), config.moveSpeed);
            config.wanderRadius = NpcClientSpecFormat.parseDoubleSafe(wanderBox.getValue(), config.wanderRadius);
            if (wp != null) {
                wp.x = NpcClientSpecFormat.parseDoubleSafe(wx.getValue(), wp.x);
                wp.y = NpcClientSpecFormat.parseDoubleSafe(wy.getValue(), wp.y);
                wp.z = NpcClientSpecFormat.parseDoubleSafe(wz.getValue(), wp.z);
                wp.yaw = NpcClientSpecFormat.parseFloatSafe(wyaw.getValue(), wp.yaw);
                wp.pauseTicks = NpcClientSpecFormat.parseIntSafe(wPause.getValue(), wp.pauseTicks);
                wp.speed = NpcClientSpecFormat.parseDoubleSafe(wSpeed.getValue(), wp.speed);
                wp.action = wAction.getValue();
            }
        });
    }

    private void buildPatchTab(int x, int y) {
        int navW = 122;
        int visibleCount = 8;
        int maxScroll = Math.max(0, MODULE_TITLES.length - visibleCount);
        moduleListScroll = Math.max(0, Math.min(maxScroll, moduleListScroll));

        this.addRenderableWidget(Button.builder(Component.literal("▲"), b -> {
            commitCurrentTab();
            moduleListScroll = Math.max(0, moduleListScroll - 1);
            rebuildTab();
        }).bounds(x, y, 22, 16).build());
        this.addRenderableWidget(Button.builder(Component.literal("▼"), b -> {
            commitCurrentTab();
            moduleListScroll = Math.min(maxScroll, moduleListScroll + 1);
            rebuildTab();
        }).bounds(x + navW - 22, y, 22, 16).build());

        for (int i = 0; i < visibleCount; i++) {
            final int idx = moduleListScroll + i;
            if (idx >= MODULE_TITLES.length) break;
            String mark = isModuleEnabled(idx) ? "[✓]" : "[ ]";
            String label = (selectedModuleIdx == idx ? "▶" : " ") + mark + " " + MODULE_TITLES[idx];
            this.addRenderableWidget(Button.builder(Component.literal(label), b -> {
                commitCurrentTab();
                selectedModuleIdx = idx;
                rebuildTab();
            }).bounds(x, y + 20 + i * 20, navW, 18).build());
        }

        boolean hubMode = "MODULE_SERVICE".equals(config.interactMode);
        this.addRenderableWidget(Button.builder(Component.literal(hubMode ? "交互: 模块终端[✓]" : "设为模块终端交互"), b -> {
            commitCurrentTab();
            config.interactMode = "MODULE_SERVICE";
            rebuildTab();
        }).bounds(x, y + 186, navW, 20).build());

        int dx = x + navW + 14;
        int dw = panelW - 28 - navW - 14;
        int cy = y + 24;

        switch (selectedModuleIdx) {
            case 0 -> buildWitnessModuleDetail(dx, cy, dw);
            case 1 -> buildFleeModuleDetail(dx, cy, dw);
            case 2 -> buildGuardModuleDetail(dx, cy, dw);
            case 3 -> buildChatterModuleDetail(dx, cy, dw);
            case 4 -> buildMedicModuleDetail(dx, cy, dw);
            case 5 -> buildInformantModuleDetail(dx, cy, dw);
            case 6 -> buildEscortModuleDetail(dx, cy, dw);
            case 7 -> buildTechnicianModuleDetail(dx, cy, dw);
            case 8 -> buildGamblerModuleDetail(dx, cy, dw);
            case 9 -> buildCoronerModuleDetail(dx, cy, dw);
            case 10 -> buildConductorModuleDetail(dx, cy, dw);
            case 11 -> buildBartenderModuleDetail(dx, cy, dw);
            case 12 -> buildBountyModuleDetail(dx, cy, dw);
            case 13 -> buildSurveillanceModuleDetail(dx, cy, dw);
        }
    }

    private boolean isModuleEnabled(int idx) {
        return switch (idx) {
            case 0 -> config.witness.enabled;
            case 1 -> config.flee.enabled;
            case 2 -> config.guard.enabled;
            case 3 -> config.chatter.enabled;
            case 4 -> config.medic.enabled;
            case 5 -> config.informant.enabled;
            case 6 -> config.escort.enabled;
            case 7 -> config.technician.enabled;
            case 8 -> config.gambler.enabled;
            case 9 -> config.coroner.enabled;
            case 10 -> config.conductor.enabled;
            case 11 -> config.bartender.enabled;
            case 12 -> config.bounty.enabled;
            case 13 -> config.surveillance.enabled;
            default -> false;
        };
    }

    private int countEnabledModules() {
        int c = 0;
        for (int i = 0; i < MODULE_TITLES.length; i++) {
            if (isModuleEnabled(i)) c++;
        }
        return c;
    }

    private void buildWitnessModuleDetail(int dx, int y, int dw) {
        this.addRenderableWidget(Button.builder(Component.literal("启用: " + (config.witness.enabled ? "开" : "关")), b -> {
            commitCurrentTab();
            config.witness.enabled = !config.witness.enabled;
            rebuildTab();
        }).bounds(dx, y, 100, 18).build());
        this.addRenderableWidget(Button.builder(Component.literal("精度: " + config.witness.cluePrecision), b -> {
            commitCurrentTab();
            config.witness.cluePrecision = NpcClientSpecFormat.cycleValue(config.witness.cluePrecision, CLUE_PRECISIONS);
            rebuildTab();
        }).bounds(dx + 104, y, 114, 18).build());
        this.addRenderableWidget(Button.builder(Component.literal("指认凶手: " + (config.witness.canIdentifyKiller ? "是" : "否")), b -> {
            commitCurrentTab();
            config.witness.canIdentifyKiller = !config.witness.canIdentifyKiller;
            rebuildTab();
        }).bounds(dx + 222, y, 104, 18).build());
        this.addRenderableWidget(Button.builder(Component.literal("目击逃跑: " + (config.witness.fleeOnWitness ? "是" : "否")), b -> {
            commitCurrentTab();
            config.witness.fleeOnWitness = !config.witness.fleeOnWitness;
            rebuildTab();
        }).bounds(dx + 330, y, 104, 18).build());

        this.addRenderableWidget(Button.builder(Component.literal("发现尸体: " + (config.witness.discoverCorpses ? "开" : "关")), b -> {
            commitCurrentTab();
            config.witness.discoverCorpses = !config.witness.discoverCorpses;
            rebuildTab();
        }).bounds(dx, y + 22, 110, 18).build());
        this.addRenderableWidget(Button.builder(Component.literal("惊动警卫: " + (config.witness.alertNearbyGuards ? "开" : "关")), b -> {
            commitCurrentTab();
            config.witness.alertNearbyGuards = !config.witness.alertNearbyGuards;
            rebuildTab();
        }).bounds(dx + 116, y + 22, 110, 18).build());

        EditBox wRadius = addBox(dx, y + 48, 108, "目击半径", String.valueOf(config.witness.detectRadius), 8);
        EditBox wMem = addBox(dx + 114, y + 48, 108, "记忆秒数", String.valueOf(config.witness.memorySeconds), 8);
        EditBox wBribe = addBox(dx + 228, y + 48, 108, "封口费金币", String.valueOf(config.witness.bribeCoins), 8);
        EditBox wDlg = addBox(dx, y + 86, Math.min(340, dw), "盘问自定义对话(可空)", config.witness.interrogateDialogueId, 64);

        commitHooks.add(() -> {
            config.witness.detectRadius = NpcClientSpecFormat.parseDoubleSafe(wRadius.getValue(), config.witness.detectRadius);
            config.witness.memorySeconds = NpcClientSpecFormat.parseIntSafe(wMem.getValue(), config.witness.memorySeconds);
            config.witness.bribeCoins = NpcClientSpecFormat.parseIntSafe(wBribe.getValue(), config.witness.bribeCoins);
            config.witness.interrogateDialogueId = wDlg.getValue();
        });
    }

    private void buildFleeModuleDetail(int dx, int y, int dw) {
        this.addRenderableWidget(Button.builder(Component.literal("启用逃跑: " + (config.flee.enabled ? "开启" : "关闭")), b -> {
            commitCurrentTab();
            config.flee.enabled = !config.flee.enabled;
            rebuildTab();
        }).bounds(dx, y, 130, 18).build());
        this.addRenderableWidget(Button.builder(Component.literal("触发方式: " + config.flee.triggerMode), b -> {
            commitCurrentTab();
            config.flee.triggerMode = NpcClientSpecFormat.cycleValue(config.flee.triggerMode, FLEE_MODES);
            rebuildTab();
        }).bounds(dx + 136, y, 230, 18).build());

        EditBox fRad = addBox(dx, y + 30, 105, "警戒半径", String.valueOf(config.flee.triggerRadius), 8);
        EditBox fDist = addBox(dx + 111, y + 30, 105, "逃跑距离", String.valueOf(config.flee.fleeDistance), 8);
        EditBox fMult = addBox(dx + 222, y + 30, 105, "逃跑倍率", String.valueOf(config.flee.fleeSpeedMultiplier), 8);
        EditBox fCalm = addBox(dx + 333, y + 30, 105, "冷静秒数", String.valueOf(config.flee.calmDownSeconds), 8);

        commitHooks.add(() -> {
            config.flee.triggerRadius = NpcClientSpecFormat.parseDoubleSafe(fRad.getValue(), config.flee.triggerRadius);
            config.flee.fleeDistance = NpcClientSpecFormat.parseDoubleSafe(fDist.getValue(), config.flee.fleeDistance);
            config.flee.fleeSpeedMultiplier = NpcClientSpecFormat.parseDoubleSafe(fMult.getValue(), config.flee.fleeSpeedMultiplier);
            config.flee.calmDownSeconds = NpcClientSpecFormat.parseIntSafe(fCalm.getValue(), config.flee.calmDownSeconds);
        });
    }

    private void buildGuardModuleDetail(int dx, int y, int dw) {
        this.addRenderableWidget(Button.builder(Component.literal("启用安保: " + (config.guard.enabled ? "开启" : "关闭")), b -> {
            commitCurrentTab();
            config.guard.enabled = !config.guard.enabled;
            rebuildTab();
        }).bounds(dx, y, 130, 18).build());
        this.addRenderableWidget(Button.builder(Component.literal("反应模式: " + config.guard.reactMode), b -> {
            commitCurrentTab();
            config.guard.reactMode = NpcClientSpecFormat.cycleValue(config.guard.reactMode, GUARD_MODES);
            rebuildTab();
        }).bounds(dx + 136, y, 230, 18).build());

        EditBox gRad = addBox(dx, y + 30, 105, "警卫半径", String.valueOf(config.guard.guardRadius), 8);
        EditBox gGlow = addBox(dx + 111, y + 30, 105, "曝光发光秒", String.valueOf(config.guard.exposeGlowSeconds), 6);
        EditBox gSlow = addBox(dx + 222, y + 30, 105, "减速秒数", String.valueOf(config.guard.stunSlowSeconds), 6);
        EditBox gDmg = addBox(dx + 333, y + 30, 105, "追击伤害", String.valueOf(config.guard.strikeDamage), 8);
        EditBox gFnCmd = addBox(dx, y + 68, Math.min(438, dw), "警卫触发函数/指令(;)分隔",
                joinFnCmd(config.guard.onTriggerFunction, config.guard.onTriggerCommand), 200);

        commitHooks.add(() -> {
            config.guard.guardRadius = NpcClientSpecFormat.parseDoubleSafe(gRad.getValue(), config.guard.guardRadius);
            config.guard.exposeGlowSeconds = NpcClientSpecFormat.parseIntSafe(gGlow.getValue(), config.guard.exposeGlowSeconds);
            config.guard.stunSlowSeconds = NpcClientSpecFormat.parseIntSafe(gSlow.getValue(), config.guard.stunSlowSeconds);
            config.guard.strikeDamage = NpcClientSpecFormat.parseDoubleSafe(gDmg.getValue(), config.guard.strikeDamage);
            String[] gfc = splitFnCmd(gFnCmd.getValue());
            config.guard.onTriggerFunction = gfc[0];
            config.guard.onTriggerCommand = gfc[1];
        });
    }

    private void buildChatterModuleDetail(int dx, int y, int dw) {
        this.addRenderableWidget(Button.builder(Component.literal("启用头顶气泡: " + (config.chatter.enabled ? "开启" : "关闭")), b -> {
            commitCurrentTab();
            config.chatter.enabled = !config.chatter.enabled;
            rebuildTab();
        }).bounds(dx, y, 150, 18).build());

        EditBox cInt = addBox(dx, y + 28, 130, "发言间隔tick", String.valueOf(config.chatter.intervalTicks), 8);
        EditBox cDur = addBox(dx + 140, y + 28, 130, "显示时长tick", String.valueOf(config.chatter.bubbleDurationTicks), 8);
        EditBox cLines = addBox(dx, y + 66, Math.min(450, dw), "日常气泡台词(;)分隔", String.join(";", config.chatter.lines), 512);
        EditBox cPanic = addBox(dx, y + 104, Math.min(450, dw), "目击惊恐台词(;)分隔", String.join(";", config.chatter.witnessPanicLines), 512);

        commitHooks.add(() -> {
            config.chatter.intervalTicks = NpcClientSpecFormat.parseIntSafe(cInt.getValue(), config.chatter.intervalTicks);
            config.chatter.bubbleDurationTicks = NpcClientSpecFormat.parseIntSafe(cDur.getValue(), config.chatter.bubbleDurationTicks);
            config.chatter.lines = splitSemicolon(cLines.getValue());
            config.chatter.witnessPanicLines = splitSemicolon(cPanic.getValue());
        });
    }

    private void buildMedicModuleDetail(int dx, int y, int dw) {
        this.addRenderableWidget(Button.builder(Component.literal("启用: " + (config.medic.enabled ? "开" : "关")), b -> {
            commitCurrentTab();
            config.medic.enabled = !config.medic.enabled;
            rebuildTab();
        }).bounds(dx, y, 96, 18).build());
        this.addRenderableWidget(Button.builder(Component.literal("被动光环: " + (config.medic.passiveAura ? "开" : "关")), b -> {
            commitCurrentTab();
            config.medic.passiveAura = !config.medic.passiveAura;
            rebuildTab();
        }).bounds(dx + 102, y, 110, 18).build());
        this.addRenderableWidget(Button.builder(Component.literal("清除中毒: " + (config.medic.curePoison ? "是" : "否")), b -> {
            commitCurrentTab();
            config.medic.curePoison = !config.medic.curePoison;
            rebuildTab();
        }).bounds(dx + 218, y, 108, 18).build());
        this.addRenderableWidget(Button.builder(Component.literal("回满体力: " + (config.medic.refillStamina ? "是" : "否")), b -> {
            commitCurrentTab();
            config.medic.refillStamina = !config.medic.refillStamina;
            rebuildTab();
        }).bounds(dx + 332, y, 108, 18).build());

        EditBox mTreat = addBox(dx, y + 28, 105, "医疗收费金币", String.valueOf(config.medic.treatCostCoins), 8);
        EditBox mShieldCost = addBox(dx + 111, y + 28, 105, "护盾收费金币", String.valueOf(config.medic.shieldCostCoins), 8);
        EditBox mShieldSec = addBox(dx + 222, y + 28, 105, "护盾秒数(0关闭)", String.valueOf(config.medic.timedShieldSeconds), 8);
        EditBox mCd = addBox(dx + 333, y + 28, 105, "服务冷却秒数", String.valueOf(config.medic.cooldownSeconds), 8);

        EditBox mMood = addBox(dx, y + 66, 105, "恢复精神(0~1)", String.valueOf(config.medic.restoreMoodAmount), 8);
        EditBox mRad = addBox(dx + 111, y + 66, 105, "光环半径", String.valueOf(config.medic.auraRadius), 8);
        EditBox mInt = addBox(dx + 222, y + 66, 105, "光环间隔tick", String.valueOf(config.medic.auraIntervalTicks), 8);
        EditBox mHeal = addBox(dx + 333, y + 66, 105, "光环回血量", String.valueOf(config.medic.auraHealAmount), 8);
        EditBox mAuraMood = addBox(dx, y + 104, 130, "光环精神增量(0~1)", String.valueOf(config.medic.auraMoodGain), 8);
        EditBox mMoodCap = addBox(dx + 136, y + 104, 130, "光环精神上限(0.2~1)", String.valueOf(config.medic.auraMaxMoodCap), 8);
        EditBox mMaxShield = addBox(dx + 272, y + 104, 130, "限购护盾数(-1无限)", String.valueOf(config.medic.maxShieldsPerPlayer), 8);

        commitHooks.add(() -> {
            config.medic.treatCostCoins = NpcClientSpecFormat.parseIntSafe(mTreat.getValue(), config.medic.treatCostCoins);
            config.medic.shieldCostCoins = NpcClientSpecFormat.parseIntSafe(mShieldCost.getValue(), config.medic.shieldCostCoins);
            config.medic.timedShieldSeconds = NpcClientSpecFormat.parseIntSafe(mShieldSec.getValue(), config.medic.timedShieldSeconds);
            config.medic.cooldownSeconds = NpcClientSpecFormat.parseIntSafe(mCd.getValue(), config.medic.cooldownSeconds);
            config.medic.restoreMoodAmount = NpcClientSpecFormat.parseFloatSafe(mMood.getValue(), config.medic.restoreMoodAmount);
            config.medic.auraRadius = NpcClientSpecFormat.parseDoubleSafe(mRad.getValue(), config.medic.auraRadius);
            config.medic.auraIntervalTicks = NpcClientSpecFormat.parseIntSafe(mInt.getValue(), config.medic.auraIntervalTicks);
            config.medic.auraHealAmount = NpcClientSpecFormat.parseFloatSafe(mHeal.getValue(), config.medic.auraHealAmount);
            config.medic.auraMoodGain = NpcClientSpecFormat.parseFloatSafe(mAuraMood.getValue(), config.medic.auraMoodGain);
            config.medic.auraMaxMoodCap = NpcClientSpecFormat.parseFloatSafe(mMoodCap.getValue(), config.medic.auraMaxMoodCap);
            config.medic.maxShieldsPerPlayer = NpcClientSpecFormat.parseIntSafe(mMaxShield.getValue(), config.medic.maxShieldsPerPlayer);
        });
    }

    private void buildInformantModuleDetail(int dx, int y, int dw) {
        this.addRenderableWidget(Button.builder(Component.literal("启用: " + (config.informant.enabled ? "开" : "关")), b -> {
            commitCurrentTab();
            config.informant.enabled = !config.informant.enabled;
            rebuildTab();
        }).bounds(dx, y, 96, 18).build());
        this.addRenderableWidget(Button.builder(Component.literal("幸存人数: " + (config.informant.allowAliveCensus ? "开" : "关")), b -> {
            commitCurrentTab();
            config.informant.allowAliveCensus = !config.informant.allowAliveCensus;
            rebuildTab();
        }).bounds(dx + 102, y, 108, 18).build());
        this.addRenderableWidget(Button.builder(Component.literal("身份风声: " + (config.informant.allowRolePresence ? "开" : "关")), b -> {
            commitCurrentTab();
            config.informant.allowRolePresence = !config.informant.allowRolePresence;
            rebuildTab();
        }).bounds(dx + 216, y, 108, 18).build());
        this.addRenderableWidget(Button.builder(Component.literal("危险雷达: " + (config.informant.allowSuspectRadar ? "开" : "关")), b -> {
            commitCurrentTab();
            config.informant.allowSuspectRadar = !config.informant.allowSuspectRadar;
            rebuildTab();
        }).bounds(dx + 330, y, 108, 18).build());

        this.addRenderableWidget(Button.builder(Component.literal("遗体定位: " + (config.informant.allowCorpseLocator ? "开" : "关")), b -> {
            commitCurrentTab();
            config.informant.allowCorpseLocator = !config.informant.allowCorpseLocator;
            rebuildTab();
        }).bounds(dx, y + 22, 114, 18).build());
        this.addRenderableWidget(Button.builder(Component.literal("近距显名: " + (config.informant.revealSuspectName ? "是" : "否")), b -> {
            commitCurrentTab();
            config.informant.revealSuspectName = !config.informant.revealSuspectName;
            rebuildTab();
        }).bounds(dx + 120, y + 22, 114, 18).build());
        this.addRenderableWidget(Button.builder(Component.literal("杀手假线报: " + (config.informant.allowKillerMisinfo ? "开" : "关")), b -> {
            commitCurrentTab();
            config.informant.allowKillerMisinfo = !config.informant.allowKillerMisinfo;
            rebuildTab();
        }).bounds(dx + 240, y + 22, 126, 18).build());

        EditBox iCost = addBox(dx, y + 48, 105, "情报收费金币", String.valueOf(config.informant.intelCostCoins), 8);
        EditBox iCd = addBox(dx + 111, y + 48, 105, "冷却秒数", String.valueOf(config.informant.cooldownSeconds), 8);
        EditBox iAcc = addBox(dx + 222, y + 48, 105, "准确度(0.1~1)", String.valueOf(config.informant.accuracy), 8);
        EditBox iRad = addBox(dx + 333, y + 48, 105, "雷达扫描半径", String.valueOf(config.informant.scanRadius), 8);
        EditBox iMax = addBox(dx, y + 86, 140, "限购次数(-1无限)", String.valueOf(config.informant.maxPurchasesPerPlayer), 8);
        EditBox iMis = addBox(dx + 148, y + 86, 140, "假线报贿赂金币", String.valueOf(config.informant.misinfoCostCoins), 8);

        commitHooks.add(() -> {
            config.informant.intelCostCoins = NpcClientSpecFormat.parseIntSafe(iCost.getValue(), config.informant.intelCostCoins);
            config.informant.cooldownSeconds = NpcClientSpecFormat.parseIntSafe(iCd.getValue(), config.informant.cooldownSeconds);
            config.informant.accuracy = NpcClientSpecFormat.parseDoubleSafe(iAcc.getValue(), config.informant.accuracy);
            config.informant.scanRadius = NpcClientSpecFormat.parseDoubleSafe(iRad.getValue(), config.informant.scanRadius);
            config.informant.maxPurchasesPerPlayer = NpcClientSpecFormat.parseIntSafe(iMax.getValue(), config.informant.maxPurchasesPerPlayer);
            config.informant.misinfoCostCoins = NpcClientSpecFormat.parseIntSafe(iMis.getValue(), config.informant.misinfoCostCoins);
        });
    }

    private void buildEscortModuleDetail(int dx, int y, int dw) {
        this.addRenderableWidget(Button.builder(Component.literal("启用保镖: " + (config.escort.enabled ? "开" : "关")), b -> {
            commitCurrentTab();
            config.escort.enabled = !config.escort.enabled;
            rebuildTab();
        }).bounds(dx, y, 116, 18).build());
        this.addRenderableWidget(Button.builder(Component.literal("拦截持械威胁: " + (config.escort.interceptThreats ? "是" : "否")), b -> {
            commitCurrentTab();
            config.escort.interceptThreats = !config.escort.interceptThreats;
            rebuildTab();
        }).bounds(dx + 122, y, 146, 18).build());
        this.addRenderableWidget(Button.builder(Component.literal("雇佣附赠护盾: " + (config.escort.grantHireShield ? "是" : "否")), b -> {
            commitCurrentTab();
            config.escort.grantHireShield = !config.escort.grantHireShield;
            rebuildTab();
        }).bounds(dx + 274, y, 146, 18).build());

        EditBox eCost = addBox(dx, y + 30, 105, "雇佣收费金币", String.valueOf(config.escort.hireCostCoins), 8);
        EditBox eDur = addBox(dx + 111, y + 30, 105, "护卫时长(秒)", String.valueOf(config.escort.durationSeconds), 8);
        EditBox eDist = addBox(dx + 222, y + 30, 105, "跟随距离", String.valueOf(config.escort.followDistance), 8);
        EditBox eTp = addBox(dx + 333, y + 30, 105, "远距传送距离", String.valueOf(config.escort.teleportDistance), 8);
        EditBox eMood = addBox(dx, y + 68, 140, "每秒安抚精神增量", String.valueOf(config.escort.ownerMoodRegenPerSecond), 8);
        EditBox eRest = addBox(dx + 148, y + 68, 140, "契约后休整冷却(秒)", String.valueOf(config.escort.restCooldownSeconds), 8);

        commitHooks.add(() -> {
            config.escort.hireCostCoins = NpcClientSpecFormat.parseIntSafe(eCost.getValue(), config.escort.hireCostCoins);
            config.escort.durationSeconds = NpcClientSpecFormat.parseIntSafe(eDur.getValue(), config.escort.durationSeconds);
            config.escort.followDistance = NpcClientSpecFormat.parseDoubleSafe(eDist.getValue(), config.escort.followDistance);
            config.escort.teleportDistance = NpcClientSpecFormat.parseDoubleSafe(eTp.getValue(), config.escort.teleportDistance);
            config.escort.ownerMoodRegenPerSecond = NpcClientSpecFormat.parseFloatSafe(eMood.getValue(), config.escort.ownerMoodRegenPerSecond);
            config.escort.restCooldownSeconds = NpcClientSpecFormat.parseIntSafe(eRest.getValue(), config.escort.restCooldownSeconds);
        });
    }

    private void buildTechnicianModuleDetail(int dx, int y, int dw) {
        this.addRenderableWidget(Button.builder(Component.literal("启用: " + (config.technician.enabled ? "开" : "关")), b -> {
            commitCurrentTab();
            config.technician.enabled = !config.technician.enabled;
            rebuildTab();
        }).bounds(dx, y, 88, 18).build());
        this.addRenderableWidget(Button.builder(Component.literal("自动修电: " + (config.technician.autoRepairBlackout ? "开" : "关")), b -> {
            commitCurrentTab();
            config.technician.autoRepairBlackout = !config.technician.autoRepairBlackout;
            rebuildTab();
        }).bounds(dx + 92, y, 110, 18).build());
        this.addRenderableWidget(Button.builder(Component.literal("出售夜视: " + (config.technician.offerNightVision ? "是" : "否")), b -> {
            commitCurrentTab();
            config.technician.offerNightVision = !config.technician.offerNightVision;
            rebuildTab();
        }).bounds(dx + 206, y, 110, 18).build());
        this.addRenderableWidget(Button.builder(Component.literal("杀手破坏: " + (config.technician.allowKillerSabotage ? "开" : "关")), b -> {
            commitCurrentTab();
            config.technician.allowKillerSabotage = !config.technician.allowKillerSabotage;
            rebuildTab();
        }).bounds(dx + 320, y, 116, 18).build());

        EditBox tAuto = addBox(dx, y + 30, 105, "自动修电秒数", String.valueOf(config.technician.autoRepairSeconds), 8);
        EditBox tInst = addBox(dx + 111, y + 30, 105, "加急合闸金币", String.valueOf(config.technician.instantRepairCostCoins), 8);
        EditBox tNvCost = addBox(dx + 222, y + 30, 105, "夜视服务金币", String.valueOf(config.technician.nightVisionCostCoins), 8);
        EditBox tNvSec = addBox(dx + 333, y + 30, 105, "夜视持续秒数", String.valueOf(config.technician.nightVisionSeconds), 8);
        EditBox tGlobalCd = addBox(dx, y + 68, 130, "合闸全局冷却(秒)", String.valueOf(config.technician.repairCooldownSeconds), 8);
        EditBox tSabCost = addBox(dx + 138, y + 68, 130, "破坏继电器金币", String.valueOf(config.technician.sabotageCostCoins), 8);
        EditBox tSabSec = addBox(dx + 276, y + 68, 130, "瘫痪禁修秒数", String.valueOf(config.technician.sabotageSeconds), 8);

        commitHooks.add(() -> {
            config.technician.autoRepairSeconds = NpcClientSpecFormat.parseIntSafe(tAuto.getValue(), config.technician.autoRepairSeconds);
            config.technician.instantRepairCostCoins = NpcClientSpecFormat.parseIntSafe(tInst.getValue(), config.technician.instantRepairCostCoins);
            config.technician.nightVisionCostCoins = NpcClientSpecFormat.parseIntSafe(tNvCost.getValue(), config.technician.nightVisionCostCoins);
            config.technician.nightVisionSeconds = NpcClientSpecFormat.parseIntSafe(tNvSec.getValue(), config.technician.nightVisionSeconds);
            config.technician.repairCooldownSeconds = NpcClientSpecFormat.parseIntSafe(tGlobalCd.getValue(), config.technician.repairCooldownSeconds);
            config.technician.sabotageCostCoins = NpcClientSpecFormat.parseIntSafe(tSabCost.getValue(), config.technician.sabotageCostCoins);
            config.technician.sabotageSeconds = NpcClientSpecFormat.parseIntSafe(tSabSec.getValue(), config.technician.sabotageSeconds);
        });
    }

    private void buildGamblerModuleDetail(int dx, int y, int dw) {
        this.addRenderableWidget(Button.builder(Component.literal("启用赌徒: " + (config.gambler.enabled ? "开" : "关")), b -> {
            commitCurrentTab();
            config.gambler.enabled = !config.gambler.enabled;
            rebuildTab();
        }).bounds(dx, y, 116, 18).build());
        this.addRenderableWidget(Button.builder(Component.literal("未中奖恶作剧: " + (config.gambler.enablePrankOnLose ? "开" : "关")), b -> {
            commitCurrentTab();
            config.gambler.enablePrankOnLose = !config.gambler.enablePrankOnLose;
            rebuildTab();
        }).bounds(dx + 122, y, 146, 18).build());

        EditBox gCost = addBox(dx, y + 28, 100, "单抽金币", String.valueOf(config.gambler.rollCostCoins), 8);
        EditBox gMax = addBox(dx + 106, y + 28, 112, "限抽次数(-1无限)", String.valueOf(config.gambler.maxPlaysPerPlayer), 8);
        EditBox gCd = addBox(dx + 224, y + 28, 100, "抽奖冷却(秒)", String.valueOf(config.gambler.cooldownSeconds), 8);
        EditBox gJack = addBox(dx + 330, y + 28, 100, "头奖金币", String.valueOf(config.gambler.jackpotCoins), 8);

        EditBox gP1 = addBox(dx, y + 66, 120, "头奖概率(0~1)", String.valueOf(config.gambler.jackpotChance), 8);
        EditBox gP2 = addBox(dx + 128, y + 66, 120, "物品概率(0~1)", String.valueOf(config.gambler.itemRewardChance), 8);
        EditBox gP3 = addBox(dx + 256, y + 66, 120, "增益概率(0~1)", String.valueOf(config.gambler.buffRewardChance), 8);

        EditBox gPool = addBox(dx, y + 104, Math.min(330, dw - 110), "奖池物品(逗号分隔 id*数)",
                NpcClientSpecFormat.formatSpecList(config.gambler.prizePool), 256);
        this.addRenderableWidget(Button.builder(Component.literal("+主手入奖池"), b -> {
            commitCurrentTab();
            if (minecraft != null && minecraft.player != null && minecraft.level != null) {
                ItemStack held = minecraft.player.getMainHandItem();
                if (!held.isEmpty()) {
                    config.gambler.prizePool.add(NpcItemStackHelper.fromItemStack(held, minecraft.level.registryAccess()));
                }
            }
            rebuildTab();
        }).bounds(dx + Math.min(330, dw - 110) + 6, y + 114, 100, 18).build());

        commitHooks.add(() -> {
            config.gambler.rollCostCoins = NpcClientSpecFormat.parseIntSafe(gCost.getValue(), config.gambler.rollCostCoins);
            config.gambler.maxPlaysPerPlayer = NpcClientSpecFormat.parseIntSafe(gMax.getValue(), config.gambler.maxPlaysPerPlayer);
            config.gambler.cooldownSeconds = NpcClientSpecFormat.parseIntSafe(gCd.getValue(), config.gambler.cooldownSeconds);
            config.gambler.jackpotCoins = NpcClientSpecFormat.parseIntSafe(gJack.getValue(), config.gambler.jackpotCoins);
            config.gambler.jackpotChance = NpcClientSpecFormat.parseDoubleSafe(gP1.getValue(), config.gambler.jackpotChance);
            config.gambler.itemRewardChance = NpcClientSpecFormat.parseDoubleSafe(gP2.getValue(), config.gambler.itemRewardChance);
            config.gambler.buffRewardChance = NpcClientSpecFormat.parseDoubleSafe(gP3.getValue(), config.gambler.buffRewardChance);
            config.gambler.prizePool = NpcClientSpecFormat.parseSpecList(gPool.getValue());
        });
    }

    private void buildCoronerModuleDetail(int dx, int y, int dw) {
        this.addRenderableWidget(Button.builder(Component.literal("启用法医: " + (config.coroner.enabled ? "开" : "关")), b -> {
            commitCurrentTab();
            config.coroner.enabled = !config.coroner.enabled;
            rebuildTab();
        }).bounds(dx, y, 108, 18).build());
        this.addRenderableWidget(Button.builder(Component.literal("识破假尸: " + (config.coroner.allowDetectFakeBody ? "是" : "否")), b -> {
            commitCurrentTab();
            config.coroner.allowDetectFakeBody = !config.coroner.allowDetectFakeBody;
            rebuildTab();
        }).bounds(dx + 114, y, 114, 18).build());
        this.addRenderableWidget(Button.builder(Component.literal("杀手毁证: " + (config.coroner.allowKillerTamper ? "开" : "关")), b -> {
            commitCurrentTab();
            config.coroner.allowKillerTamper = !config.coroner.allowKillerTamper;
            rebuildTab();
        }).bounds(dx + 234, y, 114, 18).build());

        EditBox cRad = addBox(dx, y + 30, 105, "验尸半径", String.valueOf(config.coroner.autopsyRadius), 8);
        EditBox cCost = addBox(dx + 111, y + 30, 105, "验尸收费金币", String.valueOf(config.coroner.autopsyCostCoins), 8);
        EditBox cTox = addBox(dx + 222, y + 30, 105, "毒理自检金币", String.valueOf(config.coroner.toxScreenCostCoins), 8);
        EditBox cCd = addBox(dx + 333, y + 30, 105, "服务冷却(秒)", String.valueOf(config.coroner.cooldownSeconds), 8);
        EditBox cMax = addBox(dx, y + 68, 130, "限检次数(-1无限)", String.valueOf(config.coroner.maxAutopsiesPerPlayer), 8);
        EditBox cTamp = addBox(dx + 138, y + 68, 130, "杀手毁证收费", String.valueOf(config.coroner.tamperCostCoins), 8);

        commitHooks.add(() -> {
            config.coroner.autopsyRadius = NpcClientSpecFormat.parseDoubleSafe(cRad.getValue(), config.coroner.autopsyRadius);
            config.coroner.autopsyCostCoins = NpcClientSpecFormat.parseIntSafe(cCost.getValue(), config.coroner.autopsyCostCoins);
            config.coroner.toxScreenCostCoins = NpcClientSpecFormat.parseIntSafe(cTox.getValue(), config.coroner.toxScreenCostCoins);
            config.coroner.cooldownSeconds = NpcClientSpecFormat.parseIntSafe(cCd.getValue(), config.coroner.cooldownSeconds);
            config.coroner.maxAutopsiesPerPlayer = NpcClientSpecFormat.parseIntSafe(cMax.getValue(), config.coroner.maxAutopsiesPerPlayer);
            config.coroner.tamperCostCoins = NpcClientSpecFormat.parseIntSafe(cTamp.getValue(), config.coroner.tamperCostCoins);
        });
    }

    private void buildConductorModuleDetail(int dx, int y, int dw) {
        this.addRenderableWidget(Button.builder(Component.literal("启用: " + (config.conductor.enabled ? "开" : "关")), b -> {
            commitCurrentTab();
            config.conductor.enabled = !config.conductor.enabled;
            rebuildTab();
        }).bounds(dx, y, 88, 18).build());
        this.addRenderableWidget(Button.builder(Component.literal("修爆破门: " + (config.conductor.repairBlastedDoors ? "是" : "否")), b -> {
            commitCurrentTab();
            config.conductor.repairBlastedDoors = !config.conductor.repairBlastedDoors;
            rebuildTab();
        }).bounds(dx + 92, y, 108, 18).build());
        this.addRenderableWidget(Button.builder(Component.literal("换任务: " + (config.conductor.allowTaskReroll ? "开" : "关")), b -> {
            commitCurrentTab();
            config.conductor.allowTaskReroll = !config.conductor.allowTaskReroll;
            rebuildTab();
        }).bounds(dx + 204, y, 98, 18).build());
        this.addRenderableWidget(Button.builder(Component.literal("杀手锁厢: " + (config.conductor.allowKillerLockdown ? "开" : "关")), b -> {
            commitCurrentTab();
            config.conductor.allowKillerLockdown = !config.conductor.allowKillerLockdown;
            rebuildTab();
        }).bounds(dx + 306, y, 110, 18).build());

        EditBox dRad = addBox(dx, y + 28, 105, "门控半径", String.valueOf(config.conductor.doorRadius), 8);
        EditBox dCost = addBox(dx + 111, y + 28, 105, "复位门收费", String.valueOf(config.conductor.doorServiceCostCoins), 8);
        EditBox dCd = addBox(dx + 222, y + 28, 105, "门控冷却(秒)", String.valueOf(config.conductor.doorCooldownSeconds), 8);
        EditBox rCost = addBox(dx + 333, y + 28, 105, "换任务收费", String.valueOf(config.conductor.rerollTaskCostCoins), 8);
        EditBox rMax = addBox(dx, y + 66, 105, "换任务限次", String.valueOf(config.conductor.maxRerollsPerPlayer), 8);
        EditBox lCost = addBox(dx + 111, y + 66, 105, "杀手锁厢收费", String.valueOf(config.conductor.lockdownCostCoins), 8);
        EditBox lSec = addBox(dx + 222, y + 66, 105, "锁厢持续(秒)", String.valueOf(config.conductor.lockdownSeconds), 8);
        EditBox lCd = addBox(dx + 333, y + 66, 105, "锁厢冷却(秒)", String.valueOf(config.conductor.lockdownCooldownSeconds), 8);

        commitHooks.add(() -> {
            config.conductor.doorRadius = NpcClientSpecFormat.parseDoubleSafe(dRad.getValue(), config.conductor.doorRadius);
            config.conductor.doorServiceCostCoins = NpcClientSpecFormat.parseIntSafe(dCost.getValue(), config.conductor.doorServiceCostCoins);
            config.conductor.doorCooldownSeconds = NpcClientSpecFormat.parseIntSafe(dCd.getValue(), config.conductor.doorCooldownSeconds);
            config.conductor.rerollTaskCostCoins = NpcClientSpecFormat.parseIntSafe(rCost.getValue(), config.conductor.rerollTaskCostCoins);
            config.conductor.maxRerollsPerPlayer = NpcClientSpecFormat.parseIntSafe(rMax.getValue(), config.conductor.maxRerollsPerPlayer);
            config.conductor.lockdownCostCoins = NpcClientSpecFormat.parseIntSafe(lCost.getValue(), config.conductor.lockdownCostCoins);
            config.conductor.lockdownSeconds = NpcClientSpecFormat.parseIntSafe(lSec.getValue(), config.conductor.lockdownSeconds);
            config.conductor.lockdownCooldownSeconds = NpcClientSpecFormat.parseIntSafe(lCd.getValue(), config.conductor.lockdownCooldownSeconds);
        });
    }

    private void buildBartenderModuleDetail(int dx, int y, int dw) {
        this.addRenderableWidget(Button.builder(Component.literal("启用调酒: " + (config.bartender.enabled ? "开" : "关")), b -> {
            commitCurrentTab();
            config.bartender.enabled = !config.bartender.enabled;
            rebuildTab();
        }).bounds(dx, y, 110, 18).build());
        this.addRenderableWidget(Button.builder(Component.literal("全员敬酒: " + (config.bartender.allowRoundToast ? "开" : "关")), b -> {
            commitCurrentTab();
            config.bartender.allowRoundToast = !config.bartender.allowRoundToast;
            rebuildTab();
        }).bounds(dx + 116, y, 116, 18).build());
        this.addRenderableWidget(Button.builder(Component.literal("杀手掺假毒: " + (config.bartender.allowKillerSpike ? "开" : "关")), b -> {
            commitCurrentTab();
            config.bartender.allowKillerSpike = !config.bartender.allowKillerSpike;
            rebuildTab();
        }).bounds(dx + 238, y, 122, 18).build());

        EditBox bCost = addBox(dx, y + 30, 105, "单杯调酒金币", String.valueOf(config.bartender.drinkCostCoins), 8);
        EditBox bMax = addBox(dx + 111, y + 30, 105, "每人限饮杯数", String.valueOf(config.bartender.maxDrinksPerPlayer), 8);
        EditBox bCd = addBox(dx + 222, y + 30, 105, "饮酒冷却(秒)", String.valueOf(config.bartender.cooldownSeconds), 8);
        EditBox bToast = addBox(dx + 333, y + 30, 105, "敬酒请客金币", String.valueOf(config.bartender.toastCostCoins), 8);
        EditBox bRad = addBox(dx, y + 68, 130, "敬酒波及半径", String.valueOf(config.bartender.socialRadius), 8);
        EditBox bTcd = addBox(dx + 138, y + 68, 130, "敬酒冷却(秒)", String.valueOf(config.bartender.toastCooldownSeconds), 8);
        EditBox bSpike = addBox(dx + 276, y + 68, 130, "杀手下药金币", String.valueOf(config.bartender.spikeCostCoins), 8);

        commitHooks.add(() -> {
            config.bartender.drinkCostCoins = NpcClientSpecFormat.parseIntSafe(bCost.getValue(), config.bartender.drinkCostCoins);
            config.bartender.maxDrinksPerPlayer = NpcClientSpecFormat.parseIntSafe(bMax.getValue(), config.bartender.maxDrinksPerPlayer);
            config.bartender.cooldownSeconds = NpcClientSpecFormat.parseIntSafe(bCd.getValue(), config.bartender.cooldownSeconds);
            config.bartender.toastCostCoins = NpcClientSpecFormat.parseIntSafe(bToast.getValue(), config.bartender.toastCostCoins);
            config.bartender.socialRadius = NpcClientSpecFormat.parseDoubleSafe(bRad.getValue(), config.bartender.socialRadius);
            config.bartender.toastCooldownSeconds = NpcClientSpecFormat.parseIntSafe(bTcd.getValue(), config.bartender.toastCooldownSeconds);
            config.bartender.spikeCostCoins = NpcClientSpecFormat.parseIntSafe(bSpike.getValue(), config.bartender.spikeCostCoins);
        });
    }

    private void buildBountyModuleDetail(int dx, int y, int dw) {
        this.addRenderableWidget(Button.builder(Component.literal("启用: " + (config.bounty.enabled ? "开" : "关")), b -> {
            commitCurrentTab();
            config.bounty.enabled = !config.bounty.enabled;
            rebuildTab();
        }).bounds(dx, y, 88, 18).build());
        this.addRenderableWidget(Button.builder(Component.literal("任务单: " + (config.bounty.allowTaskBounty ? "开" : "关")), b -> {
            commitCurrentTab();
            config.bounty.allowTaskBounty = !config.bounty.allowTaskBounty;
            rebuildTab();
        }).bounds(dx + 92, y, 102, 18).build());
        this.addRenderableWidget(Button.builder(Component.literal("巡查单: " + (config.bounty.allowSurviveBounty ? "开" : "关")), b -> {
            commitCurrentTab();
            config.bounty.allowSurviveBounty = !config.bounty.allowSurviveBounty;
            rebuildTab();
        }).bounds(dx + 198, y, 102, 18).build());
        this.addRenderableWidget(Button.builder(Component.literal("勘尸单: " + (config.bounty.allowCorpseReportBounty ? "开" : "关")), b -> {
            commitCurrentTab();
            config.bounty.allowCorpseReportBounty = !config.bounty.allowCorpseReportBounty;
            rebuildTab();
        }).bounds(dx + 304, y, 102, 18).build());

        EditBox oCoin = addBox(dx, y + 30, 105, "赏金金币", String.valueOf(config.bounty.rewardCoins), 8);
        EditBox oTok = addBox(dx + 111, y + 30, 105, "奖励游戏币", String.valueOf(config.bounty.bonusMinigameTokens), 8);
        EditBox oMax = addBox(dx + 222, y + 30, 105, "每人限接次数", String.valueOf(config.bounty.maxClaimsPerPlayer), 8);
        EditBox oSec = addBox(dx + 333, y + 30, 105, "巡查要求秒数", String.valueOf(config.bounty.surviveSeconds), 8);
        EditBox oDist = addBox(dx, y + 68, 140, "巡查要求离岗距离", String.valueOf(config.bounty.minTravelDistance), 8);

        commitHooks.add(() -> {
            config.bounty.rewardCoins = NpcClientSpecFormat.parseIntSafe(oCoin.getValue(), config.bounty.rewardCoins);
            config.bounty.bonusMinigameTokens = NpcClientSpecFormat.parseIntSafe(oTok.getValue(), config.bounty.bonusMinigameTokens);
            config.bounty.maxClaimsPerPlayer = NpcClientSpecFormat.parseIntSafe(oMax.getValue(), config.bounty.maxClaimsPerPlayer);
            config.bounty.surviveSeconds = NpcClientSpecFormat.parseIntSafe(oSec.getValue(), config.bounty.surviveSeconds);
            config.bounty.minTravelDistance = NpcClientSpecFormat.parseDoubleSafe(oDist.getValue(), config.bounty.minTravelDistance);
        });
    }

    private void buildSurveillanceModuleDetail(int dx, int y, int dw) {
        this.addRenderableWidget(Button.builder(Component.literal("启用安检: " + (config.surveillance.enabled ? "开" : "关")), b -> {
            commitCurrentTab();
            config.surveillance.enabled = !config.surveillance.enabled;
            rebuildTab();
        }).bounds(dx, y, 110, 18).build());
        this.addRenderableWidget(Button.builder(Component.literal("金属蜂鸣门: " + (config.surveillance.metalDetector ? "开" : "关")), b -> {
            commitCurrentTab();
            config.surveillance.metalDetector = !config.surveillance.metalDetector;
            rebuildTab();
        }).bounds(dx + 116, y, 122, 18).build());
        this.addRenderableWidget(Button.builder(Component.literal("杀手可黑入: " + (config.surveillance.allowKillerHack ? "是" : "否")), b -> {
            commitCurrentTab();
            config.surveillance.allowKillerHack = !config.surveillance.allowKillerHack;
            rebuildTab();
        }).bounds(dx + 244, y, 122, 18).build());

        EditBox sRad = addBox(dx, y + 30, 105, "监控视线半径", String.valueOf(config.surveillance.scanRadius), 8);
        EditBox sGate = addBox(dx + 111, y + 30, 105, "安检门触发半径", String.valueOf(config.surveillance.detectorGateRadius), 8);
        EditBox sLog = addBox(dx + 222, y + 30, 105, "日志保留条数", String.valueOf(config.surveillance.maxLogEntries), 8);
        EditBox sBeep = addBox(dx + 333, y + 30, 105, "蜂鸣冷却(秒)", String.valueOf(config.surveillance.detectorCooldownSeconds), 8);
        EditBox sQcost = addBox(dx, y + 68, 105, "查日志收费", String.valueOf(config.surveillance.queryCostCoins), 8);
        EditBox sQcd = addBox(dx + 111, y + 68, 105, "查档冷却(秒)", String.valueOf(config.surveillance.queryCooldownSeconds), 8);
        EditBox sHcost = addBox(dx + 222, y + 68, 105, "黑入破坏金币", String.valueOf(config.surveillance.hackCostCoins), 8);
        EditBox sHsec = addBox(dx + 333, y + 68, 105, "瘫痪时长(秒)", String.valueOf(config.surveillance.hackDisableSeconds), 8);

        commitHooks.add(() -> {
            config.surveillance.scanRadius = NpcClientSpecFormat.parseDoubleSafe(sRad.getValue(), config.surveillance.scanRadius);
            config.surveillance.detectorGateRadius = NpcClientSpecFormat.parseDoubleSafe(sGate.getValue(), config.surveillance.detectorGateRadius);
            config.surveillance.maxLogEntries = NpcClientSpecFormat.parseIntSafe(sLog.getValue(), config.surveillance.maxLogEntries);
            config.surveillance.detectorCooldownSeconds = NpcClientSpecFormat.parseIntSafe(sBeep.getValue(), config.surveillance.detectorCooldownSeconds);
            config.surveillance.queryCostCoins = NpcClientSpecFormat.parseIntSafe(sQcost.getValue(), config.surveillance.queryCostCoins);
            config.surveillance.queryCooldownSeconds = NpcClientSpecFormat.parseIntSafe(sQcd.getValue(), config.surveillance.queryCooldownSeconds);
            config.surveillance.hackCostCoins = NpcClientSpecFormat.parseIntSafe(sHcost.getValue(), config.surveillance.hackCostCoins);
            config.surveillance.hackDisableSeconds = NpcClientSpecFormat.parseIntSafe(sHsec.getValue(), config.surveillance.hackDisableSeconds);
        });
    }

    private void applyPresetKeepingIdentity(NpcConfigData preset) {
        String keepId = config.id;
        boolean keepPersistent = config.persistentLobby;
        List<NpcWaypoint> keepWaypoints = new ArrayList<>(config.waypoints);
        NpcConfigData copy = preset.copy();
        copy.id = keepId;
        if (!isBlockMode) {
            copy.persistentLobby = keepPersistent || copy.persistentLobby;
        } else {
            copy.persistentLobby = false;
        }
        if (!keepWaypoints.isEmpty()) {
            copy.waypoints = keepWaypoints;
        }
        String json = copy.toJson();
        NpcConfigData applied = NpcConfigData.fromJson(json);
        config.name = applied.name;
        config.subtitle = applied.subtitle;
        config.nameColor = applied.nameColor;
        config.showName = applied.showName;
        config.modelType = applied.modelType;
        config.armStyle = applied.armStyle;
        config.skinSource = applied.skinSource;
        config.scale = applied.scale;
        config.pose = applied.pose;
        config.equipment = applied.equipment;
        config.killable = applied.killable;
        config.maxHealth = applied.maxHealth;
        config.respawnDelayTicks = applied.respawnDelayTicks;
        config.dropEquipmentOnDeath = applied.dropEquipmentOnDeath;
        config.spawnCorpseOnDeath = applied.spawnCorpseOnDeath;
        config.rewardCoinsOnKill = applied.rewardCoinsOnKill;
        config.drops = applied.drops;
        config.interactMode = applied.interactMode;
        config.dialogueId = applied.dialogueId;
        config.tradeTitle = applied.tradeTitle;
        config.trades = applied.trades;
        config.movementMode = applied.movementMode;
        config.moveSpeed = applied.moveSpeed;
        config.wanderRadius = applied.wanderRadius;
        config.witness = applied.witness;
        config.flee = applied.flee;
        config.chatter = applied.chatter;
        config.guard = applied.guard;
        config.medic = applied.medic;
        config.informant = applied.informant;
        config.escort = applied.escort;
        config.technician = applied.technician;
        config.gambler = applied.gambler;
        config.coroner = applied.coroner;
        config.conductor = applied.conductor;
        config.bartender = applied.bartender;
        config.bounty = applied.bounty;
        config.surveillance = applied.surveillance;
        config.normalize();
        previewDirty = true;
    }

    private void copyPlayerSlot(EquipmentSlot slot, String key) {
        if (minecraft == null || minecraft.player == null || minecraft.level == null) return;
        ItemStack st = minecraft.player.getItemBySlot(slot);
        HolderLookup.Provider reg = minecraft.level.registryAccess();
        if (st.isEmpty()) config.equipment.remove(key);
        else config.equipment.put(key, NpcItemStackHelper.fromItemStack(st, reg));
    }

    private EditBox addBox(int x, int y, int w, String label, String val, int maxLen) {
        labels.add(new LabeledBox(x, y, label));
        EditBox box = NpcClientSpecFormat.createBox(this.font, x, y + 10, w, 18, val, maxLen);
        box.setResponder(s -> this.previewDirty = true);
        this.addRenderableWidget(box);
        return box;
    }

    private void saveAndClose() {
        commitCurrentTab();
        if (isBlockMode && blockPos != null) {
            ClientPlayNetworking.send(new NpcPayloads.SaveBlockConfigC2SPayload(blockPos, config.toJson()));
        } else {
            ClientPlayNetworking.send(new NpcPayloads.SaveEntityConfigC2SPayload(entityId, persistentId, config.toJson()));
        }
        onClose();
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
        g.fill(0, 0, this.width, this.height, SRETheme.withAlpha(SRETheme.BLACK, 165));
        g.fill(panelX, panelY, panelX + panelW, panelY + panelH, SRETheme.SURFACE_TOP);
        NpcClientSpecFormat.drawBorder(g, panelX, panelY, panelW, panelH, SRETheme.BORDER);

        String header = isBlockMode
                ? "NPC 生成方块配置 (" + blockPos.getX() + ", " + blockPos.getY() + ", " + blockPos.getZ() + ")"
                : "NPC 实体配置" + (persistentId.isEmpty() ? "" : " [" + persistentId + "]");
        g.drawString(this.font, header, panelX + 14, panelY + 10, SRETheme.TITLE, false);

        if (activeTab == 4) {
            int bodyY = panelY + 56;
            int navW = 122;
            g.drawString(this.font, countEnabledModules() + "/" + MODULE_TITLES.length,
                    panelX + 14 + navW / 2 - 14, bodyY + 4, SRETheme.TEXT, false);

            int dx = panelX + 14 + navW + 14;
            int cardX1 = dx - 6;
            int cardY1 = bodyY;
            int cardX2 = panelX + panelW - 14;
            int cardY2 = bodyY + 256;
            g.fill(cardX1, cardY1, cardX2, cardY2, SRETheme.CARD_BG);
            NpcClientSpecFormat.drawBorder(g, cardX1, cardY1, cardX2 - cardX1, cardY2 - cardY1, SRETheme.CARD_BORDER);
            if (selectedModuleIdx >= 0 && selectedModuleIdx < MODULE_TITLES.length) {
                g.drawString(this.font, MODULE_TITLES[selectedModuleIdx] + "模块设置", dx, bodyY + 7, SRETheme.TITLE, false);
                g.drawString(this.font, MODULE_DESCS[selectedModuleIdx], dx + 108, bodyY + 7, SRETheme.MUTED, false);
            }
        }

        for (LabeledBox lb : labels) {
            g.drawString(this.font, lb.label(), lb.x(), lb.y(), SRETheme.MUTED, false);
        }

        // 在基础分页与路径分页右侧显示实时 3D 实体预览
        if ((activeTab == 0 || activeTab == 3) && this.minecraft != null && this.minecraft.level != null) {
            int px1 = panelX + panelW - 190;
            int py1 = panelY + 60;
            int px2 = panelX + panelW - 16;
            int py2 = panelY + panelH - 42;
            g.fill(px1, py1, px2, py2, SRETheme.CARD_BG);
            NpcClientSpecFormat.drawBorder(g, px1, py1, px2 - px1, py2 - py1, SRETheme.CARD_BORDER);

            if (previewEntity == null || previewEntity.level() != this.minecraft.level) {
                previewEntity = SreNpcEntity.TYPE.create(this.minecraft.level);
            }
            if (previewEntity != null) {
                if (previewDirty) {
                    commitCurrentTab();
                    previewEntity.applyClientPreviewConfig(config);
                    previewDirty = false;
                }
                InventoryScreen.renderEntityInInventoryFollowsMouse(
                        g, px1, py1, px2, py2, 46, 0.0625F, mouseX, mouseY, previewEntity);
            }
        }

        super.render(g, mouseX, mouseY, delta);
    }

    private static String joinFnCmd(String fn, String cmd) {
        if ((fn == null || fn.isEmpty()) && (cmd == null || cmd.isEmpty())) return "";
        return (fn == null ? "" : fn) + " ; " + (cmd == null ? "" : cmd);
    }

    private static String[] splitFnCmd(String raw) {
        if (raw == null || raw.isBlank()) return new String[]{"", ""};
        int sep = raw.indexOf(';');
        if (sep < 0) return new String[]{raw.trim(), ""};
        return new String[]{raw.substring(0, sep).trim(), raw.substring(sep + 1).trim()};
    }

    private static List<String> splitSemicolon(String raw) {
        List<String> out = new ArrayList<>();
        if (raw == null || raw.isBlank()) return out;
        for (String s : raw.split(";")) {
            if (!s.isBlank()) out.add(s.trim());
        }
        return out;
    }

    private static String fmt(double v) {
        return String.format(java.util.Locale.ROOT, "%.2f", v);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (activeTab == 4 && mouseX < panelX + 150) {
            int maxScroll = Math.max(0, MODULE_TITLES.length - 8);
            moduleListScroll = Math.max(0, Math.min(maxScroll, moduleListScroll - (int) Math.signum(scrollY)));
            commitCurrentTab();
            rebuildTab();
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
