package net.exmo.sre.npc.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import io.wifi.starrailexpress.index.DevItems;
import io.wifi.starrailexpress.index.SREBlocks;
import net.exmo.sre.npc.data.NpcConfigData;
import net.exmo.sre.npc.entity.SreNpcEntity;
import net.exmo.sre.npc.network.NpcPayloads;
import net.exmo.sre.npc.patch.NpcModuleRegistry;
import net.exmo.sre.npc.runtime.NpcPresetManager;
import net.exmo.sre.npc.runtime.NpcRuntimeManager;
import net.exmo.sre.npc.runtime.PersistentNpcManager;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

import java.util.Comparator;
import java.util.List;

/**
 * NPC 管理指令（{@code /sre:npc}，同时兼容 {@code /sre:dummy} 别名）。
 */
public final class NpcCommand {

    private NpcCommand() {
    }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(buildTree("sre:npc"));
        dispatcher.register(buildTree("sre:dummy"));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> buildTree(String root) {
        return Commands.literal(root)
                .requires(src -> src.hasPermission(2))
                .then(Commands.literal("create")
                        .then(Commands.argument("name", StringArgumentType.string())
                                .executes(ctx -> createPersistent(ctx.getSource(), StringArgumentType.getString(ctx, "name"), ""))
                                .then(Commands.argument("skin", StringArgumentType.string())
                                        .executes(ctx -> createPersistent(
                                                ctx.getSource(),
                                                StringArgumentType.getString(ctx, "name"),
                                                StringArgumentType.getString(ctx, "skin"))))))
                .then(Commands.literal("add")
                        .then(Commands.argument("name", StringArgumentType.string())
                                .executes(ctx -> createPersistent(ctx.getSource(), StringArgumentType.getString(ctx, "name"), ""))
                                .then(Commands.argument("skin", StringArgumentType.string())
                                        .executes(ctx -> createPersistent(
                                                ctx.getSource(),
                                                StringArgumentType.getString(ctx, "name"),
                                                StringArgumentType.getString(ctx, "skin"))))))
                .then(Commands.literal("edit")
                        .executes(ctx -> editNearestOrId(ctx.getSource(), ""))
                        .then(Commands.argument("idOrName", StringArgumentType.string())
                                .executes(ctx -> editNearestOrId(ctx.getSource(), StringArgumentType.getString(ctx, "idOrName")))))
                .then(Commands.literal("remove")
                        .then(Commands.argument("idOrName", StringArgumentType.greedyString())
                                .executes(ctx -> removePersistent(ctx.getSource(), StringArgumentType.getString(ctx, "idOrName")))))
                .then(Commands.literal("movehere")
                        .then(Commands.argument("idOrName", StringArgumentType.greedyString())
                                .executes(ctx -> moveHere(ctx.getSource(), StringArgumentType.getString(ctx, "idOrName")))))
                .then(Commands.literal("list")
                        .executes(ctx -> listNpcs(ctx.getSource())))
                .then(Commands.literal("reload")
                        .executes(ctx -> reloadAll(ctx.getSource())))
                .then(Commands.literal("tools")
                        .executes(ctx -> giveTools(ctx.getSource())))
                .then(Commands.literal("modules")
                        .executes(ctx -> listModules(ctx.getSource())))
                .then(Commands.literal("preset")
                        .then(Commands.literal("list")
                                .executes(ctx -> listPresets(ctx.getSource())))
                        .then(Commands.literal("save")
                                .then(Commands.argument("presetId", StringArgumentType.word())
                                        .executes(ctx -> saveNearestPreset(ctx.getSource(), StringArgumentType.getString(ctx, "presetId")))))
                        .then(Commands.literal("spawn")
                                .then(Commands.argument("presetId", StringArgumentType.word())
                                        .executes(ctx -> spawnFromPreset(ctx.getSource(), StringArgumentType.getString(ctx, "presetId"), ""))
                                        .then(Commands.argument("name", StringArgumentType.string())
                                                .executes(ctx -> spawnFromPreset(
                                                        ctx.getSource(),
                                                        StringArgumentType.getString(ctx, "presetId"),
                                                        StringArgumentType.getString(ctx, "name")))))));
    }

    private static int createPersistent(CommandSourceStack src, String name, String skin) {
        if (!(src.getEntity() instanceof ServerPlayer sp)) return 0;
        NpcConfigData cfg = new NpcConfigData();
        cfg.name = name;
        cfg.skinSource = skin == null ? "" : skin;
        cfg.persistentLobby = true;
        cfg.normalize();

        var entry = PersistentNpcManager.createOrUpdate(
                src.getServer(), null, sp.serverLevel().dimension(),
                sp.position(), sp.getYRot(), cfg);
        src.sendSuccess(() -> Component.literal("已创建大厅常驻 NPC [" + entry.id + "] " + entry.config.name)
                .withStyle(ChatFormatting.GREEN), true);
        return 1;
    }

    private static int editNearestOrId(CommandSourceStack src, String idOrName) {
        if (!(src.getEntity() instanceof ServerPlayer sp)) return 0;
        if (!idOrName.isBlank()) {
            var entry = PersistentNpcManager.findByIdOrName(idOrName);
            if (entry != null) {
                SreNpcEntity live = PersistentNpcManager.getLiveEntity(entry.id);
                if (live != null) {
                    NpcPayloads.sendOpenEntityEditor(sp, live);
                    return 1;
                }
            }
        }
        List<SreNpcEntity> near = sp.serverLevel().getEntitiesOfClass(
                SreNpcEntity.class, sp.getBoundingBox().inflate(12.0));
        SreNpcEntity closest = near.stream()
                .min(Comparator.comparingDouble(e -> e.distanceToSqr(sp)))
                .orElse(null);
        if (closest == null) {
            src.sendFailure(Component.literal("附近 12 格内未找到 NPC"));
            return 0;
        }
        NpcPayloads.sendOpenEntityEditor(sp, closest);
        return 1;
    }

    private static int removePersistent(CommandSourceStack src, String idOrName) {
        if (PersistentNpcManager.removeEntry(idOrName)) {
            src.sendSuccess(() -> Component.literal("已移除常驻 NPC: " + idOrName).withStyle(ChatFormatting.YELLOW), true);
            return 1;
        }
        src.sendFailure(Component.literal("未找到常驻 NPC: " + idOrName));
        return 0;
    }

    private static int moveHere(CommandSourceStack src, String idOrName) {
        if (!(src.getEntity() instanceof ServerPlayer sp)) return 0;
        var entry = PersistentNpcManager.findByIdOrName(idOrName);
        if (entry == null) {
            src.sendFailure(Component.literal("未找到常驻 NPC: " + idOrName));
            return 0;
        }
        PersistentNpcManager.moveEntry(src.getServer(), entry.id, sp.serverLevel().dimension(), sp.position(), sp.getYRot());
        src.sendSuccess(() -> Component.literal("已移动 NPC [" + entry.id + "] 到当前位置").withStyle(ChatFormatting.GREEN), true);
        return 1;
    }

    private static int listNpcs(CommandSourceStack src) {
        var list = PersistentNpcManager.getAll();
        src.sendSuccess(() -> Component.literal("=== 大厅常驻 NPC (" + list.size() + ") ===").withStyle(ChatFormatting.GOLD), false);
        for (var e : list) {
            src.sendSuccess(() -> Component.literal(String.format(" - [%s] %s (%s) @ %.1f, %.1f, %.1f",
                    e.id, e.config.name, e.dimension, e.x, e.y, e.z)).withStyle(ChatFormatting.GRAY), false);
        }
        return list.size();
    }

    private static int reloadAll(CommandSourceStack src) {
        PersistentNpcManager.load(src.getServer());
        NpcPresetManager.load(src.getServer());
        if (src.getLevel() != null) {
            NpcRuntimeManager.respawnMapNpcs(src.getLevel());
        }
        src.sendSuccess(() -> Component.literal("已重载常驻 NPC、预设模板与当前世界地图 NPC").withStyle(ChatFormatting.GREEN), true);
        return 1;
    }

    private static int listPresets(CommandSourceStack src) {
        var all = NpcPresetManager.getAll();
        src.sendSuccess(() -> Component.literal("=== NPC 预设模板 (" + all.size() + ") ===").withStyle(ChatFormatting.GOLD), false);
        all.forEach((id, cfg) -> {
            List<String> mods = NpcModuleRegistry.getEnabledIds(cfg);
            String modDesc = mods.isEmpty() ? "无" : String.join(",", mods);
            src.sendSuccess(() -> Component.literal(
                    String.format(" - %s : %s (模型=%s, 交互=%s, 模块=[%s])", id, cfg.name, cfg.modelType, cfg.interactMode, modDesc))
                    .withStyle(ChatFormatting.GRAY), false);
        });
        return all.size();
    }

    private static int listModules(CommandSourceStack src) {
        var all = NpcModuleRegistry.getAll();
        src.sendSuccess(() -> Component.literal("=== 已注册 NPC 模块 (" + all.size() + ") ===").withStyle(ChatFormatting.GOLD), false);
        all.values().forEach(m -> src.sendSuccess(() -> Component.literal(
                String.format(" - %s : %s", m.id(), m.displayName())).withStyle(ChatFormatting.GRAY), false));
        return all.size();
    }

    private static int saveNearestPreset(CommandSourceStack src, String rawId) {
        if (!(src.getEntity() instanceof ServerPlayer sp)) return 0;
        List<SreNpcEntity> near = sp.serverLevel().getEntitiesOfClass(
                SreNpcEntity.class, sp.getBoundingBox().inflate(12.0));
        SreNpcEntity closest = near.stream()
                .min(Comparator.comparingDouble(e -> e.distanceToSqr(sp)))
                .orElse(null);
        if (closest == null) {
            src.sendFailure(Component.literal("附近 12 格内未找到 NPC"));
            return 0;
        }
        String cleanId = NpcPresetManager.sanitizeId(rawId);
        if (NpcPresetManager.savePreset(src.getServer(), cleanId, closest.getConfig())) {
            src.sendSuccess(() -> Component.literal("已将 NPC [" + closest.getNpcName() + "] 保存为预设: " + cleanId)
                    .withStyle(ChatFormatting.GREEN), true);
            return 1;
        }
        src.sendFailure(Component.literal("预设保存失败: " + rawId));
        return 0;
    }

    private static int spawnFromPreset(CommandSourceStack src, String presetId, String customName) {
        if (!(src.getEntity() instanceof ServerPlayer sp)) return 0;
        NpcConfigData preset = NpcPresetManager.get(presetId);
        if (preset == null) {
            src.sendFailure(Component.literal("未找到预设: " + presetId));
            return 0;
        }
        NpcConfigData cfg = preset.copy();
        if (customName != null && !customName.isBlank()) {
            cfg.name = customName;
        }
        cfg.id = "";
        cfg.persistentLobby = true;
        cfg.normalize();
        var entry = PersistentNpcManager.createOrUpdate(
                src.getServer(), null, sp.serverLevel().dimension(),
                sp.position(), sp.getYRot(), cfg);
        src.sendSuccess(() -> Component.literal("已按预设 [" + presetId + "] 创建常驻 NPC [" + entry.id + "] " + entry.config.name)
                .withStyle(ChatFormatting.GREEN), true);
        return 1;
    }

    private static int giveTools(CommandSourceStack src) {
        if (!(src.getEntity() instanceof ServerPlayer sp)) return 0;
        sp.getInventory().add(new ItemStack(SREBlocks.NPC_SPAWN_BLOCK.asItem()));
        sp.getInventory().add(new ItemStack(DevItems.NPC_TOOL));
        sp.getInventory().add(new ItemStack(DevItems.DIALOGUE_TOOL));
        src.sendSuccess(() -> Component.literal("已发放 NPC 生成方块、NPC 配置棒与对话编辑器工具").withStyle(ChatFormatting.GREEN), false);
        return 1;
    }
}
