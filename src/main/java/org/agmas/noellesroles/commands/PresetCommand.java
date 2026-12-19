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

package org.agmas.noellesroles.commands;
import io.wifi.utils.SreI18n;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.ArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import org.agmas.noellesroles.game.presets.Preset;

import java.util.List;
import java.util.Map;

/**
 * 预设命令
 * /noellesroles preset apply <name> - 启用指定预设
 * /noellesroles preset list - 列出所有预设
 * /noellesroles preset create <name> <description> - 创建自定义预设
 * /noellesroles preset delete <name> - 删除自定义预设
 * /noellesroles preset save <name> <description> - 保存当前状态为预设
 */
public class PresetCommand {

    public static void register() {
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> {
            var presetCommand = Commands.literal("noellesroles")
                    .requires(source -> source.hasPermission(2))
                    .then(Commands.literal("preset")
                            .then(registerApplySubcommand())
                            .then(registerListSubcommand())
                            .then(registerCreateSubcommand())
                            .then(registerDeleteSubcommand())
                            .then(registerSaveSubcommand()));
            dispatcher.register(presetCommand);
        });
    }

    private static ArgumentBuilder<CommandSourceStack, ?> registerApplySubcommand() {
        return Commands.literal("apply")
                .then(Commands.argument("name", StringArgumentType.string())
                        .suggests((context, builder) -> {
                            for (String name : Preset.PresetManager.getAllPresetNames()) {
                                builder.suggest(name, Component.literal(Preset.PresetManager.getDisplayName(name)));
                            }
                            return builder.buildFuture();
                        })
                        .executes(context -> {
                            String presetName = StringArgumentType.getString(context, "name");
                            return applyPreset(context, presetName);
                        }));
    }

    private static ArgumentBuilder<CommandSourceStack, ?> registerListSubcommand() {
        return Commands.literal("list")
                .executes(context -> {
                    return listPresets(context);
                });
    }

    private static ArgumentBuilder<CommandSourceStack, ?> registerCreateSubcommand() {
        return Commands.literal("create")
                .then(Commands.argument("name", StringArgumentType.string())
                        .then(Commands.argument("description", StringArgumentType.greedyString())
                                .executes(context -> {
                                    String name = StringArgumentType.getString(context, "name");
                                    String description = StringArgumentType.getString(context, "description");
                                    return createPreset(context, name, description);
                                })));
    }

    private static ArgumentBuilder<CommandSourceStack, ?> registerDeleteSubcommand() {
        return Commands.literal("delete")
                .then(Commands.argument("name", StringArgumentType.string())
                        .suggests((context, builder) -> {
                            for (String name : Preset.PresetManager.getAllPresetNames()) {
                                if (!Preset.PresetManager.isDefaultPreset(name)) {
                                    builder.suggest(name, Component.literal(Preset.PresetManager.getDisplayName(name)));
                                }
                            }
                            return builder.buildFuture();
                        })
                        .executes(context -> {
                            String name = StringArgumentType.getString(context, "name");
                            return deletePreset(context, name);
                        }));
    }

    private static ArgumentBuilder<CommandSourceStack, ?> registerSaveSubcommand() {
        return Commands.literal("save")
                .then(Commands.argument("name", StringArgumentType.string())
                        .then(Commands.argument("description", StringArgumentType.greedyString())
                                .executes(context -> {
                                    String name = StringArgumentType.getString(context, "name");
                                    String description = StringArgumentType.getString(context, "description");
                                    return savePreset(context, name, description);
                                })));
    }

    private static int applyPreset(CommandContext<CommandSourceStack> context, String presetName) {
        Preset preset = Preset.PresetManager.getPreset(presetName);
        if (preset == null) {
            context.getSource().sendFailure(Component.translatable("sre.auto.b580700ca50a").append(String.valueOf(presetName)).append(Component.translatable("sre.auto.bd55fcc45b25")));
            return 0;
        }

        Preset.RoleSettings roleSettings = preset.getRoles();
        Preset.ModifierSettings modifierSettings = preset.getModifiers();

        int rolesApplied = applyRoles(roleSettings);
        int modifiersApplied = applyModifiers(modifierSettings);

        context.getSource().sendSuccess(() -> Component.translatable("sre.auto.7cde9fe39201").append(String.valueOf(Preset.PresetManager.getDisplayName(presetName))), true);
        context.getSource().sendSuccess(() -> Component.translatable("sre.auto.09a1a88dc9b5").append(String.valueOf(rolesApplied)).append(Component.translatable("sre.auto.3463aeb9c763")), false);
        context.getSource().sendSuccess(() -> Component.translatable("sre.auto.ded547d61267").append(String.valueOf(roleSettings.getDisabled().size())).append(Component.translatable("sre.auto.3463aeb9c763")), false);
        context.getSource().sendSuccess(() -> Component.translatable("sre.auto.09a1a88dc9b5").append(String.valueOf(modifiersApplied)).append(Component.translatable("sre.auto.a3b64126319e")), false);
        context.getSource().sendSuccess(() -> Component.translatable("sre.auto.ded547d61267").append(String.valueOf(modifierSettings.getDisabled().size())).append(Component.translatable("sre.auto.a3b64126319e")), false);
        if (preset.getDescription() != null && !preset.getDescription().isEmpty()) {
            context.getSource().sendSuccess(() -> Component.translatable("sre.auto.f21d613aae61").append(String.valueOf(preset.getDescription())), false);
        }

        return 1;
    }

    /**
     * 通过名称直接应用预设（不依赖命令上下文，供服务端内部调用）。
     *
     * @param presetName 预设名称
     * @return 是否成功应用
     */
    public static boolean applyPresetByName(String presetName) {
        Preset preset = Preset.PresetManager.getPreset(presetName);
        if (preset == null) {
            return false;
        }
        applyRoles(preset.getRoles());
        applyModifiers(preset.getModifiers());
        return true;
    }

    private static int applyRoles(Preset.RoleSettings roleSettings) {
        int applied = 0;
        List<String> enabled = roleSettings.getEnabled();
        List<String> disabled = roleSettings.getDisabled();

        org.agmas.harpymodloader.config.HarpyModLoaderConfig config = 
            org.agmas.harpymodloader.config.HarpyModLoaderConfig.HANDLER.instance();
        
        // 清空disabled列表，重新添加禁用的角色
        config.getDisabled().clear();
        
        // 将需要禁用的角色添加到disabled列表
        for (String roleId : disabled) {
            config.getDisabled().add(roleId);
            applied++;
        }
        
        // 确保启用的角色不在disabled列表中
        for (String roleId : enabled) {
            if (config.getDisabled().contains(roleId)) {
                config.getDisabled().remove(roleId);
            }
            applied++;
        }
        
        // 保存配置
        org.agmas.harpymodloader.config.HarpyModLoaderConfig.HANDLER.save();

        return applied;
    }

    private static int applyModifiers(Preset.ModifierSettings modifierSettings) {
        int applied = 0;
        List<String> enabled = modifierSettings.getEnabled();
        List<String> disabled = modifierSettings.getDisabled();

        org.agmas.harpymodloader.config.HarpyModLoaderConfig config =
            org.agmas.harpymodloader.config.HarpyModLoaderConfig.HANDLER.instance();

        // 清空disabledModifiers列表，重新添加禁用的修饰符
        config.disabledModifiers.clear();

        // 将需要禁用的修饰符添加到disabledModifiers列表
        for (String modifierId : disabled) {
            config.disabledModifiers.add(modifierId);
            applied++;
        }

        // 确保启用的修饰符不在disabledModifiers列表中
        for (String modifierId : enabled) {
            if (config.disabledModifiers.contains(modifierId)) {
                config.disabledModifiers.remove(modifierId);
            }
            applied++;
        }

        // 保存配置
        org.agmas.harpymodloader.config.HarpyModLoaderConfig.HANDLER.save();

        return applied;
    }

    private static int listPresets(CommandContext<CommandSourceStack> context) {
        Map<String, String> descriptions = Preset.PresetManager.getAllPresetDescriptions();

        if (descriptions.isEmpty()) {
            context.getSource().sendFailure(Component.translatable("sre.auto.c576463cb017"));
            return 0;
        }

        context.getSource().sendSuccess(() -> Component.translatable("sre.auto.98d0644f8a9c"), false);
        for (Map.Entry<String, String> entry : descriptions.entrySet()) {
            final String key = entry.getKey();
            final String value = entry.getValue();
            String line = "  " + Preset.PresetManager.getDisplayName(key);
            if (value != null && !value.isEmpty()) {
                line += " - " + value;
            }
            final String finalLine = line;
            context.getSource().sendSuccess(() -> Component.literal(finalLine), false);
        }

        return 1;
    }

    private static int createPreset(CommandContext<CommandSourceStack> context, String name, String description) {
        if (Preset.PresetManager.isDefaultPreset(name)) {
            context.getSource().sendFailure(Component.translatable("sre.auto.4e9d4847ed2e").append(String.valueOf(name)).append("'"));
            return 0;
        }

        Preset preset = new Preset(description);
        Preset.PresetManager.addCustomPreset(name, preset);

        context.getSource().sendSuccess(() -> Component.translatable("sre.auto.b414119f83ae").append(String.valueOf(name)), true);
        context.getSource().sendSuccess(() -> Component.translatable("sre.auto.f21d613aae61").append(String.valueOf(description)), false);
        context.getSource().sendSuccess(() -> Component.translatable("sre.auto.1bcfebfacbd1").append(String.valueOf(name)).append(Component.translatable("sre.auto.f05e44fbe68a")), false);

        return 1;
    }

    private static int deletePreset(CommandContext<CommandSourceStack> context, String name) {
        if (Preset.PresetManager.isDefaultPreset(name)) {
            context.getSource().sendFailure(Component.translatable("sre.auto.670b98a63948").append(String.valueOf(name)).append("'"));
            return 0;
        }

        if (Preset.PresetManager.getPreset(name) == null) {
            context.getSource().sendFailure(Component.translatable("sre.auto.b580700ca50a").append(String.valueOf(name)).append(Component.translatable("sre.auto.bd55fcc45b25")));
            return 0;
        }

        Preset.PresetManager.removeCustomPreset(name);
        context.getSource().sendSuccess(() -> Component.translatable("sre.auto.7479481e3b67").append(String.valueOf(name)), true);

        return 1;
    }

    private static int savePreset(CommandContext<CommandSourceStack> context, String name, String description) {
        if (Preset.PresetManager.isDefaultPreset(name)) {
            context.getSource().sendFailure(Component.translatable("sre.auto.4e9d4847ed2e").append(String.valueOf(name)).append("'"));
            return 0;
        }

        org.agmas.harpymodloader.config.HarpyModLoaderConfig config =
            org.agmas.harpymodloader.config.HarpyModLoaderConfig.HANDLER.instance();

        // 创建角色设置
        Preset.RoleSettings roleSettings = new Preset.RoleSettings();
        java.util.List<String> enabledRoles = new java.util.ArrayList<>();
        java.util.List<String> disabledRoles = new java.util.ArrayList<>();

        // 遍历所有角色
        for (Object roleObj : io.wifi.starrailexpress.api.TMMRoles.ROLES.values()) {
            try {
                // 通过反射获取角色ID
                java.lang.reflect.Method identifierMethod = roleObj.getClass().getMethod("identifier");
                Object identifierObj = identifierMethod.invoke(roleObj);

                String roleId = identifierObj.toString();

                if (config.getDisabled().contains(roleId)) {
                    disabledRoles.add(roleId);
                } else {
                    enabledRoles.add(roleId);
                }
            } catch (Exception e) {
                e.printStackTrace();
            }
        }

        roleSettings.setEnabled(enabledRoles);
        roleSettings.setDisabled(disabledRoles);

        // 创建修饰符设置
        Preset.ModifierSettings modifierSettings = new Preset.ModifierSettings();
        java.util.List<String> enabledModifiers = new java.util.ArrayList<>();
        java.util.List<String> disabledModifiers = new java.util.ArrayList<>();

        // 遍历所有修饰符
        for (Object modifierObj : org.agmas.harpymodloader.modifiers.HMLModifiers.MODIFIERS) {
            try {
                // 通过反射获取修饰符ID
                java.lang.reflect.Method identifierMethod = modifierObj.getClass().getMethod("identifier");
                Object identifierObj = identifierMethod.invoke(modifierObj);

                String modifierId = identifierObj.toString();

                if (config.disabledModifiers.contains(modifierId)) {
                    disabledModifiers.add(modifierId);
                } else {
                    enabledModifiers.add(modifierId);
                }
            } catch (Exception e) {
                e.printStackTrace();
            }
        }

        modifierSettings.setEnabled(enabledModifiers);
        modifierSettings.setDisabled(disabledModifiers);

        // 创建预设并保存
        Preset preset = new Preset(description);
        preset.setRoles(roleSettings);
        preset.setModifiers(modifierSettings);
        Preset.PresetManager.addCustomPreset(name, preset);

        context.getSource().sendSuccess(() -> Component.translatable("sre.auto.30eb8a9ea968").append(String.valueOf(name)), true);
        context.getSource().sendSuccess(() -> Component.translatable("sre.auto.192e1ad89065").append(String.valueOf(enabledRoles.size())), false);
        context.getSource().sendSuccess(() -> Component.translatable("sre.auto.c99cfa5bfc43").append(String.valueOf(disabledRoles.size())), false);
        context.getSource().sendSuccess(() -> Component.translatable("sre.auto.69396cdea1ad").append(String.valueOf(enabledModifiers.size())), false);
        context.getSource().sendSuccess(() -> Component.translatable("sre.auto.6fb89a5fc734").append(String.valueOf(disabledModifiers.size())), false);
        context.getSource().sendSuccess(() -> Component.translatable("sre.auto.f21d613aae61").append(String.valueOf(description)), false);
        context.getSource().sendSuccess(() -> Component.translatable("sre.auto.1bcfebfacbd1").append(String.valueOf(name)).append(Component.translatable("sre.auto.f05e44fbe68a")), false);

        return 1;
    }
}
