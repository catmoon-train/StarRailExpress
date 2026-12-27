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

package io.wifi.starrailexpress.custommodifier;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.api.RoleTeam;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.customrole.CustomRoleData;
import io.wifi.starrailexpress.customrole.CustomRoleLoader;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.storage.LevelResource;
import org.agmas.harpymodloader.modifiers.HMLModifiers;
import org.agmas.harpymodloader.modifiers.ModifierType;
import org.agmas.harpymodloader.modifiers.SREModifier;
import org.agmas.noellesroles.utils.FlagUtils;
import org.agmas.noellesroles.utils.RoleUtils;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 自定义修饰符加载器。
 *
 * <p>
 * 与 {@code CustomRoleLoader} 对应：服务端从存档读 {@code sre_custom_modifiers.json} 建修饰符，
 * 客户端从 config 目录读同步副本，统一注册进 {@link HMLModifiers#MODIFIERS}。
 */
public final class CustomModifierLoader {

    /** englishId -> 配置数据 */
    private static final Map<String, CustomModifierData> loadedModifiers = new HashMap<>();
    /** englishId -> 已注册的修饰符实例 */
    private static final Map<String, SREModifier> registeredModifiers = new HashMap<>();

    /** 本模组各语言里的职业名表资源（与服务器当前语言表无关，见 {@link #localizedRoleNames}）。 */
    private static final String ROLE_NAME_KEY_PREFIX = "announcement.star.role.";
    private static final String[] ROLE_NAME_LANGS = { "zh_cn", "zh_tw", "en_us" };

    /** 职业 path -> 各语言显示名；懒加载一次后只读。 */
    private static volatile Map<String, Set<String>> roleDisplayNames;

    /**
     * 某职业在模组各语言文件里的显示名（不依赖服务器当前语言表）。
     *
     * <p>
     * 「仅作用于特定职业 / 不作用于特定职业 / 绑定职业」允许作者直接填职业显示名，
     * 而 {@code SRERole#getName().getString()} 依赖运行时 {@code Language} 表——
     * 专用服务器默认只装了原版 en_us（{@code loadServerLanguageId} 为空时），模组职业名的中文/英文都
     * 查不到，填显示名就会整条解析失败。这里直接读 {@code assets/role_name_goals/lang/*.json}，
     * 让显示名解析在任何服务端语言配置下都成立。
     */
    public static Set<String> localizedRoleNames(String rolePath) {
        if (rolePath == null || rolePath.isBlank())
            return Set.of();
        Set<String> names = roleDisplayNames().get(rolePath);
        return names == null ? Set.of() : names;
    }

    private static Map<String, Set<String>> roleDisplayNames() {
        Map<String, Set<String>> cached = roleDisplayNames;
        if (cached != null)
            return cached;
        Map<String, Set<String>> built = new HashMap<>();
        for (String lang : ROLE_NAME_LANGS) {
            String resource = "/assets/role_name_goals/lang/" + lang + ".json";
            try (InputStream in = CustomModifierLoader.class.getResourceAsStream(resource)) {
                if (in == null)
                    continue;
                JsonObject json = JsonParser
                        .parseReader(new InputStreamReader(in, StandardCharsets.UTF_8))
                        .getAsJsonObject();
                for (Map.Entry<String, JsonElement> entry : json.entrySet()) {
                    String key = entry.getKey();
                    if (key == null || !key.startsWith(ROLE_NAME_KEY_PREFIX))
                        continue;
                    JsonElement value = entry.getValue();
                    if (value == null || !value.isJsonPrimitive())
                        continue;
                    String name = value.getAsString();
                    if (name == null || name.isBlank())
                        continue;
                    built.computeIfAbsent(key.substring(ROLE_NAME_KEY_PREFIX.length()), k -> new LinkedHashSet<>())
                            .add(name.trim());
                }
            } catch (Exception e) {
                SRE.LOGGER.warn("[CustomModifier] Failed to read role names from {}: {}", resource, e.getMessage());
            }
        }
        roleDisplayNames = built;
        return built;
    }

    private CustomModifierLoader() {
    }

    // ==================== 重载 ====================

    /**
     * 服务端重载（从世界存档读取，权威）。
     *
     * <p>
     * 整个「清空 + 重新注册」整体持有 {@link HMLModifiers#LOCK}：客户端线程也会往<b>同一份</b>静态
     * 注册表里注册（同步内容下发后的应用，见 {@code ContentSyncClient}），若只锁单次注册，两次重载
     * 会交错执行，把本来就唯一的 id 判成重复。
     */
    public static void reload(MinecraftServer server) {
        synchronized (HMLModifiers.LOCK) {
            removeAll();
            CustomModifierConfig config;
            if (server != null) {
                Path worldPath = server.getWorldPath(LevelResource.ROOT);
                config = CustomModifierConfig.loadFromFile(worldPath);
            } else {
                config = CustomModifierConfig.getInstance();
            }
            if (config == null || config.modifiers == null) {
                config = new CustomModifierConfig();
            }
            registerAll(config, server);
            SRE.LOGGER.info("[CustomModifier] Loaded {} custom modifiers", config.modifiers.size());
        }
    }

    /** 客户端重载（从 config 目录读取同步副本）。同样整体持锁，理由见 {@link #reload(MinecraftServer)}。 */
    public static void reloadClient() {
        synchronized (HMLModifiers.LOCK) {
            removeAll();
            CustomModifierConfig config = CustomModifierConfig.loadFromDefaultPath();
            registerAll(config, null);
            SRE.LOGGER.info("[CustomModifier-Client] Reloaded {} custom modifiers from local config",
                    config.modifiers == null ? 0 : config.modifiers.size());
        }
    }

    /** 清理所有已注册的自定义修饰符（离开服务器 / 重载前）。 */
    public static void removeAll() {
        synchronized (HMLModifiers.LOCK) {
            for (SREModifier modifier : new ArrayList<>(HMLModifiers.MODIFIERS)) {
                if (!CustomModifierEntry.isCustomModifier(modifier))
                    continue;
                // 先清掉其它职业/修饰符里对它的关联引用，避免重载后残留旧实例
                for (SRERole role : TMMRoles.ROLES.values()) {
                    role.relatedModifiers.remove(modifier);
                }
                // 绑定职业的反向索引（role.boundModifiers）也必须清：
                // 漏掉这一步，每次重载都会在当前职业实例上多留一个上一个修饰符实例，
                // 开局分配时 HMLModifiers.getModifiersBoundToRole 会把新旧实例一起补发给玩家。
                // 由于集合按实例去重（identifier 相同但实例不同 → 都留下），同名修饰符会重复出现，
                // 而局内判定用的是当前注册实例（旧实例匹配不上），表现为「面板里一长串、实际只有一个」。
                for (SRERole boundRole : new ArrayList<>(modifier.getBoundRoles())) {
                    boundRole.removeBoundModifier(modifier);
                }
                for (SREModifier other : HMLModifiers.MODIFIERS) {
                    other.relatedModifiers.remove(modifier);
                    // 互斥列表同样要清，否则重载后旧实例残留在 opposingModifiers 里，
                    // 既会造成互斥判定失效（按实例比较），也会让介绍页出现重复条目
                    other.opposingModifiers.remove(modifier);
                    // 绑定列表同理：重载后旧实例残留在 boundModifiers 里会带出已删除的修饰符
                    other.boundModifiers.remove(modifier);
                }
                // 走注册表接口，保证 MODIFIERS_BY_ID / MODIFIERS_BY_PATH 索引与列表同步，
                // 否则重载后同名自定义修饰符会被判成重复而注册失败
                HMLModifiers.unregisterModifier(modifier);
            }
            loadedModifiers.clear();
            registeredModifiers.clear();
            HMLModifiers.refreshVersionTags();
        }
    }

    /** 与 {@code CustomRoleLoader.removeClientCache()} 对应。 */
    public static void removeClientCache() {
        removeAll();
    }

    // ==================== 注册 ====================

    /**
     * 注册所有配置中的自定义修饰符。
     *
     * @param server 服务端重载时传入，注册失败（id 冲突）会向全体玩家播报；客户端传 {@code null}
     */
    private static void registerAll(CustomModifierConfig config, MinecraftServer server) {
        if (config == null || config.modifiers == null)
            return;
        List<CustomModifierData> pending = new ArrayList<>();
        // 第一遍：创建并注册（关联关系需要所有实例都存在，放到第二遍）
        for (CustomModifierData data : config.modifiers) {
            try {
                if (data == null || data.englishId == null || data.englishId.isBlank())
                    continue;
                SREModifier modifier = createModifier(data);
                if (modifier == null) {
                    notifyDuplicated(server, data);
                    continue;
                }
                registeredModifiers.put(data.englishId, modifier);
                loadedModifiers.put(data.englishId, data);
                pending.add(data);
            } catch (Exception e) {
                SRE.LOGGER.error("[CustomModifier] Failed to register modifier: {}",
                        data == null ? "null" : data.englishId, e);
            }
        }
        // 第二遍：关联设置（仅作用于介绍页面）
        for (CustomModifierData data : pending) {
            SREModifier modifier = registeredModifiers.get(data.englishId);
            if (modifier == null)
                continue;
            try {
                applyRelations(data, modifier);
            } catch (Exception e) {
                SRE.LOGGER.error("[CustomModifier] Failed to apply relations: {}", data.englishId, e);
            }
        }
        // 自定义职业侧的「与修饰符互斥」重放：修饰符每次重载都会重建实例，
        // 旧实例里的排除名单跟着实例一起丢弃，必须重新把职业写回新实例的 cannotBeAppliedTo
        try {
            CustomRoleLoader.reapplyOpposingModifiers();
        } catch (Exception e) {
            SRE.LOGGER.error("[CustomModifier] Failed to reapply role opposing modifiers", e);
        }
        HMLModifiers.refreshVersionTags();
    }

    /** 依据配置创建一个自定义修饰符并注册进 {@link HMLModifiers#MODIFIERS}。 */
    public static SREModifier createModifier(CustomModifierData data) {
        if (data == null || data.englishId == null || data.englishId.isBlank())
            return null;

        SREModifier modifier = new CustomModifierEntry(data);

        // 基础
        modifier.setHidden(data.hidden);
        // 修饰符类型：默认中性（留空 / 写错都回退到中性）
        modifier.setModifierType(ModifierType.parse(data.modifierType));
        // 阵营修饰符标记：只接受杀手阵营 / 平民阵营，留空或写错按不标记处理
        modifier.setCampMark(parseCampMark(data.campMark, data.englishId));
        // 连锁型修饰符：被分配时还会把同一个修饰符随机分给另一名符合阵营 / 职业 / 互斥判断的玩家
        modifier.setChainModifier(data.chainModifier);
        // 作者自定义标签：挂成 flags，介绍页的分类筛选与 inner.* 语义都跟着生效
        FlagUtils.applyCustomFlags(modifier, data.tags);

        // 生成设置
        modifier.setDefaultMax(data.defaultMax);
        modifier.setDefaultEnableChance(data.defaultEnableChance);
        modifier.setDefaultEnableNeededPlayerCount(data.enableNeededPlayerCount);
        modifier.setDefaultMaxPlayerCount(data.enableMaxPlayerCount);
        if (data.spawnMaps != null && !data.spawnMaps.isEmpty()) {
            modifier.setDefaultSpawnMaps(data.spawnMaps.toArray(new String[0]));
        }

        // 生成限制：阵营
        RoleTeam[] cannotTeams = parseTeams(data.cannotAppliedToTeams);
        if (cannotTeams.length > 0) {
            modifier.setCannotAppliedToTeam(cannotTeams);
        } else if (hasConfiguredEntries(data.cannotAppliedToTeams)) {
            // 阵营黑名单填了却一条都解析不出来：限制只能撤回（fail-open），但必须报错，不能静默当成没填
            SRE.LOGGER.error("[CustomModifier] cannotAppliedToTeams of '{}' has no resolvable team (configured: {}); "
                    + "the team blacklist is IGNORED until the config is fixed",
                    data.englishId, data.cannotAppliedToTeams);
        }
        RoleTeam[] onlyTeams = parseTeams(data.canOnlyAppliedToTeams);
        if (onlyTeams.length > 0) {
            modifier.setCanOnlyBeAppliedToTeam(onlyTeams);
        } else if (hasConfiguredEntries(data.canOnlyAppliedToTeams)) {
            // 阵营白名单填了却一条都解析不出来：与职业白名单同一处理（空集合 = 不限制，绝不能退化成空）
            modifier.canOnlyBeAppliedToTeamUnresolved = true;
            SRE.LOGGER.error("[CustomModifier] canOnlyAppliedToTeams of '{}' has no resolvable team (configured: {}); "
                    + "kept the restriction by blocking it for every role until the config is fixed",
                    data.englishId, data.canOnlyAppliedToTeams);
        }
        // 生成限制：职业
        //
        // 这里必须用「宽松解析」（id / path / 职业显示名 / 原始翻译键），并且解析失败要留日志：
        // 老实现用严格解析 + 「解析结果为空就跳过 setCanOnlyBeAppliedTo」，作者照介绍页填了中文职业名
        // 时整个白名单会被静默丢掉，限制看起来「填了但不生效」（修饰符照样刷给所有职业）。
        HashSet<SRERole> cannotRoles = parseRoles(data.cannotBeAppliedTo, "cannotBeAppliedTo", data.englishId);
        if (!cannotRoles.isEmpty()) {
            modifier.setCannotBeAppliedTo(cannotRoles);
        } else if (hasConfiguredEntries(data.cannotBeAppliedTo)) {
            // 职业黑名单同理：解析不出职业只能撤回排除（fail-open，不能变成排除全职业），但必须报错
            SRE.LOGGER.error("[CustomModifier] cannotBeAppliedTo of '{}' has no resolvable role (configured: {}); "
                    + "the role blacklist is IGNORED until the config is fixed",
                    data.englishId, data.cannotBeAppliedTo);
        }
        HashSet<SRERole> onlyRoles = parseRoles(data.canOnlyBeAppliedTo, "canOnlyBeAppliedTo", data.englishId);
        if (!onlyRoles.isEmpty()) {
            modifier.setCanOnlyBeAppliedTo(onlyRoles);
        } else if (hasConfiguredEntries(data.canOnlyBeAppliedTo)) {
            // 配置里确实填了白名单，却一个职业都解析不出来（职业 id 写错 / 职业已被删除）。
            // 绝不能静默丢掉限制——那等于把这个修饰符放给所有职业，且没有任何提示（就是「仅作用于
            // 特定职业」失效的由来）。这里按「谁都不能获得」处理，并在日志里明确报错让作者去修配置。
            modifier.canOnlyBeAppliedToUnresolved = true;
            SRE.LOGGER.error("[CustomModifier] canOnlyBeAppliedTo of '{}' has no resolvable role (configured: {}); "
                    + "kept the restriction by blocking it for every role until the config is fixed",
                    data.englishId, data.canOnlyBeAppliedTo);
        }

        // 绑定职业：这些职业分配时必然获得本修饰符（介绍页的关联职业在 applyRelations 里补）
        for (SRERole role : parseRolesFlexible(data.bindRoles, "bindRoles", data.englishId)) {
            modifier.addBoundRole(role);
            // 绑定职业只是「必然补发」，不能绕过修饰符自己的适用性限制（白名单 / 黑名单 / 阵营限制…）：
            // 补发时未通过判定会跳过，这里把冲突记进日志，免得作者以为填了限制却还能被绑定职业拿到
            if (!RoleUtils.isModifierApplicable(modifier, role)) {
                SRE.LOGGER.warn("[CustomModifier] bindRoles of '{}' contains role '{}' which the modifier's own "
                        + "restrictions exclude; the restrictions win and the binding is ignored for that role",
                        data.englishId, role.identifier());
            }
        }

        // 运行时：每刻检查全局效果 / 条件触发
        CustomModifierRuntime.init();
        modifier.setServerGameTickEvent(player -> CustomModifierRuntime.serverTick(player, modifier));

        SREModifier registered = HMLModifiers.registerCustomModifier(modifier);
        if (registered == null) {
            SRE.LOGGER.error("[CustomModifier] Skipped duplicated modifier id: {}", data.englishId);
            return null;
        }
        return registered;
    }

    /**
     * 注册失败（id 冲突）时在服务端向全体玩家播报，与 {@code CustomRoleLoader} 的重复职业提示保持一致。
     * 客户端重载与单机无玩家列表时不播报，只留日志。
     */
    private static void notifyDuplicated(MinecraftServer server, CustomModifierData data) {
        if (server == null)
            return;
        server.getPlayerList().broadcastSystemMessage(
                Component.translatable("sre.custom_modifier.error.duplicated", displayNameOf(data), data.englishId)
                        .withStyle(ChatFormatting.RED),
                false);
    }

    /** 播报用名称：优先显示名，未填写时回退到英文 ID。 */
    private static String displayNameOf(CustomModifierData data) {
        if (data == null)
            return "";
        if (data.displayName == null || data.displayName.isBlank())
            return data.englishId == null ? "" : data.englishId;
        return data.displayName;
    }

    /**
     * 应用关联与互斥设置。
     *
     * <p>
     * 关联字段（{@code bothRelated*} / {@code related*} / {@code removeRelated*}）仅作用于介绍页面；
     * 互斥字段（{@code twoWayOpposingModifiers} / {@code opposingModifiers}）还会影响生成与运行时
     * （见 {@code ModifierOpposingHelper}）。
     *
     * <p>
     * {@code bindRoles}（绑定职业）除了在 {@link #createModifier} 里声明强制分配外，
     * 还会写一条单向关联职业，让 U 键介绍页的「关联职业」自动列出被绑定的职业。
     * 这一步放在关联循环之前，用户显式填的「单向移除关联职业」仍然能覆盖掉它。
     */
    private static void applyRelations(CustomModifierData data, SREModifier modifier) {
        // 绑定职业 → 介绍页关联职业（单向：只让修饰符页展示绑定关系）
        for (SRERole role : parseRolesFlexible(data.bindRoles, "bindRoles", data.englishId)) {
            modifier.addRelatedRole(role);
        }
        for (String id : safe(data.bothRelatedRoles)) {
            SRERole role = findRole(id);
            if (role != null)
                modifier.addBothRelatedRole(role);
        }
        for (String id : safe(data.relatedRoles)) {
            SRERole role = findRole(id);
            if (role != null)
                modifier.addRelatedRole(role);
        }
        for (String id : safe(data.removeRelatedRoles)) {
            SRERole role = findRole(id);
            if (role != null)
                modifier.removeRelatedRole(role);
        }
        for (String id : safe(data.bothRelatedModifiers)) {
            SREModifier other = findModifier(id);
            if (other != null && other != modifier)
                modifier.addBothRelatedModifier(other);
        }
        for (String id : safe(data.relatedModifiers)) {
            SREModifier other = findModifier(id);
            if (other != null && other != modifier)
                modifier.addRelatedModifier(other);
        }
        for (String id : safe(data.removeRelatedModifiers)) {
            SREModifier other = findModifier(id);
            if (other != null)
                modifier.removeRelatedModifier(other);
        }
        // 互斥修饰符：双向声明会同时写入对方，因此只在一侧填写也能生效
        for (String id : safe(data.twoWayOpposingModifiers)) {
            SREModifier other = findModifier(id);
            if (other != null && other != modifier)
                modifier.addTwoWayOpposingModifier(other);
        }
        for (String id : safe(data.opposingModifiers)) {
            SREModifier other = findModifier(id);
            if (other != null && other != modifier)
                modifier.addOpposingModifier(other);
        }
        // 修饰符绑定：获得本修饰符时必定一并获得这些修饰符（单向，补发由 ModifierBindingHelper 统一负责）
        for (String id : safe(data.boundModifiers)) {
            SREModifier other = findModifier(id);
            if (other == null) {
                SRE.LOGGER.warn("[CustomModifier] boundModifiers of '{}' references unknown modifier '{}' (ignored)",
                        data.englishId, id);
                continue;
            }
            if (other != modifier) {
                modifier.addBoundModifier(other);
            }
        }
    }

    // ==================== 查询 ====================

    /** 按 englishId 取配置数据。 */
    public static CustomModifierData getCustomModifierData(String englishId) {
        return loadedModifiers.get(englishId);
    }

    /**
     * 按 englishId 取配置数据，找不到时忽略大小写再找一次。
     *
     * <p>
     * 修饰符实例的 {@code identifier} 会把 id 转成小写，而注册表的键用的是配置里原始的大小写。
     * 工具里若只改了 id 的大小写，玩家身上已有的旧实例按原名就会查不到，
     * 会被误判成「已删除」而停用；这里补一次忽略大小写的匹配。
     * 不会歧义：{@link HMLModifiers#registerModifier(SREModifier)} 按小写后的完整 id 去重，
     * 仅大小写不同的两个 id 只有一个能注册成功。
     */
    public static CustomModifierData getCustomModifierDataIgnoreCase(String englishId) {
        if (englishId == null || englishId.isBlank())
            return null;
        CustomModifierData exact = loadedModifiers.get(englishId);
        if (exact != null)
            return exact;
        for (Map.Entry<String, CustomModifierData> entry : loadedModifiers.entrySet()) {
            if (entry.getKey() != null && entry.getKey().equalsIgnoreCase(englishId)) {
                return entry.getValue();
            }
        }
        return null;
    }

    /** 该修饰符对应的自定义配置数据（非自定义修饰符返回 null）。 */
    public static CustomModifierData getDataOf(SREModifier modifier) {
        if (!(modifier instanceof CustomModifierEntry entry))
            return null;
        return entry.getData();
    }

    /** 取已注册的自定义修饰符实例。 */
    public static SREModifier getRegisteredModifier(String englishId) {
        return registeredModifiers.get(englishId);
    }

    /** 已加载的自定义修饰符数据快照（用于编辑界面）。 */
    public static List<CustomModifierData> getAllData() {
        return new ArrayList<>(loadedModifiers.values());
    }

    /**
     * 查找已注册的同名自定义修饰符（限于 {@link CustomModifierData#NAMESPACE}，忽略大小写）。
     *
     * <p>
     * 与 {@link HMLModifiers#registerCustomModifier} 的判定口径一致（完整 id，命名空间敏感）：
     * 自定义修饰符只会与同一命名空间的同名 id 冲突，与内置修饰符共用 path 不算冲突。
     */
    public static SREModifier findExistingById(String englishId) {
        for (SREModifier modifier : HMLModifiers.MODIFIERS) {
            if (modifier.identifier() != null
                    && CustomModifierData.NAMESPACE.equals(modifier.identifier().getNamespace())
                    && modifier.identifier().getPath().equalsIgnoreCase(englishId)) {
                return modifier;
            }
        }
        return null;
    }

    /** 按「完整 id 或路径」查找职业。 */
    public static SRERole findRole(String configuredId) {
        if (configuredId == null || configuredId.isBlank())
            return null;
        String id = configuredId.trim();
        ResourceLocation location = ResourceLocation.tryParse(id);
        if (location != null) {
            SRERole role = TMMRoles.ROLES.get(location);
            if (role != null)
                return role;
        }
        String path = id.contains(":") ? id.substring(id.indexOf(':') + 1) : id;
        for (var entry : TMMRoles.ROLES.entrySet()) {
            if (entry.getKey().getPath().equals(path))
                return entry.getValue();
        }
        return null;
    }

    /**
     * 按「id / path / 职业名称」查找职业，供「绑定职业」输入框使用。
     *
     * <p>
     * 绑定职业是给作者手填的，允许直接写中文名称：先按 id / path 找（{@link #findRole}），
     * 找不到再按显示名匹配。除了当前语言的翻译名，还额外比对
     * {@code announcement.star.role.<path>} 原始翻译键与自定义职业配置的 {@code displayName}，
     * 避免服务端语言与填写者不一致时匹配不上。
     */
    public static SRERole findRoleFlexible(String configured) {
        SRERole byId = findRole(configured);
        if (byId != null) {
            return byId;
        }
        if (configured == null || configured.isBlank()) {
            return null;
        }
        String name = configured.trim();
        for (var entry : TMMRoles.ROLES.entrySet()) {
            SRERole role = entry.getValue();
            ResourceLocation id = entry.getKey();
            if (role == null || id == null) {
                continue;
            }
            if (nameEquals(role.getName().getString(), name)
                    || nameEquals(ROLE_NAME_KEY_PREFIX + id.getPath(), name)
                    || matchesLocalizedRoleName(id.getPath(), name)) {
                return role;
            }
            CustomRoleData customData = CustomRoleLoader.getCustomRoleData(id.getPath());
            if (customData != null && nameEquals(customData.displayName, name)) {
                return role;
            }
        }
        SRE.LOGGER.warn("[CustomModifier] Unknown bound role: {}", configured);
        return null;
    }

    /** 名称比较（忽略大小写与首尾空白，双方为 null / 空时不匹配）。 */
    private static boolean nameEquals(String a, String b) {
        if (a == null || a.isBlank() || b == null) {
            return false;
        }
        return a.trim().equalsIgnoreCase(b.trim());
    }

    /** 是否命中该职业在模组语言文件里的显示名（与服务器当前语言无关）。 */
    static boolean matchesLocalizedRoleName(String rolePath, String name) {
        for (String localized : localizedRoleNames(rolePath)) {
            if (nameEquals(localized, name)) {
                return true;
            }
        }
        return false;
    }

    /** 配置列表里是否真的填了内容（编辑器给空列表补的空行不算条目）。 */
    private static boolean hasConfiguredEntries(List<String> ids) {
        for (String id : safe(ids)) {
            if (id != null && !id.isBlank()) {
                return true;
            }
        }
        return false;
    }

    /**
     * 按「完整 id 或路径」查找修饰符。
     *
     * <p>
     * 完整 id（含命名空间）优先精确匹配；写成路径简写时才回退到忽略命名空间的 path 索引，此时若多个
     * 命名空间共用同一 path（例如内置 {@code xxx:tiny} 与自定义 {@code custommodifier:tiny}），
     * 得到的是最先注册的那个。要指定自定义修饰符请写全 {@code custommodifier:<englishId>}。
     */
    public static SREModifier findModifier(String configuredId) {
        if (configuredId == null || configuredId.isBlank())
            return null;
        String id = configuredId.trim();
        ResourceLocation location = ResourceLocation.tryParse(id);
        if (location != null) {
            SREModifier modifier = HMLModifiers.getModifier(location);
            if (modifier != null)
                return modifier;
        }
        String path = id.contains(":") ? id.substring(id.indexOf(':') + 1) : id;
        return HMLModifiers.getModifierByPath(path);
    }

    // ==================== 工具 ====================

    /**
     * 把配置里的职业 id 列表解析成职业实例。
     *
     * <p>
     * 用宽松解析（{@link #findRoleFlexible}：id / path / 显示名 / 原始翻译键），并对每个解析失败的
     * 条目记一条日志。老实现用严格 {@link #findRole} 且不报错，作者填了中文职业名时这一整条限制会
     * 被<b>静默丢掉</b>——配置看着填了，运行时限制却完全不存在。
     *
     * @param field 配置字段名（仅用于日志定位）
     */
    private static HashSet<SRERole> parseRoles(List<String> ids, String field, String modifierId) {
        HashSet<SRERole> result = new HashSet<>();
        for (String id : safe(ids)) {
            // 编辑器会给空列表补一条空行，空字符串不是「填错的职业」，直接跳过，别刷警告
            if (id == null || id.isBlank()) {
                continue;
            }
            SRERole role = findRoleFlexible(id);
            if (role != null) {
                result.add(role);
            } else {
                SRE.LOGGER.warn("[CustomModifier] {} of '{}' references unknown role '{}' (ignored)",
                        field, modifierId, id);
            }
        }
        return result;
    }

    /** 宽松版职业解析（id / path / 显示名 / 原始翻译键），失败只记日志。 */
    private static HashSet<SRERole> parseRolesFlexible(List<String> ids, String field, String modifierId) {
        HashSet<SRERole> result = new HashSet<>();
        for (String id : safe(ids)) {
            // 空行同样跳过（编辑器给空列表补的那一条），它不是配置错误
            if (id == null || id.isBlank()) {
                continue;
            }
            SRERole role = findRoleFlexible(id);
            if (role != null) {
                result.add(role);
            } else {
                SRE.LOGGER.warn("[CustomModifier] {} of '{}' references unknown role '{}' (ignored)",
                        field, modifierId, id);
            }
        }
        return result;
    }

    /**
     * 解析「阵营修饰符标记」：留空返回 {@code null}；只接受 {@code KILLER} / {@code CIVILIAN}，
     * 其它值（含警长、中立及其细分）记日志后忽略，避免把玩家错误地划进别的阵营。
     */
    private static RoleTeam parseCampMark(String name, String modifierId) {
        if (name == null || name.isBlank()) {
            return null;
        }
        String trimmed = name.trim().toUpperCase();
        if (RoleTeam.KILLER.name().equals(trimmed)) {
            return RoleTeam.KILLER;
        }
        if (RoleTeam.CIVILIAN.name().equals(trimmed)) {
            return RoleTeam.CIVILIAN;
        }
        SRE.LOGGER.warn("[CustomModifier] campMark of '{}' only accepts KILLER or CIVILIAN (configured: {}); ignored",
                modifierId, name);
        return null;
    }

    private static RoleTeam[] parseTeams(List<String> names) {
        List<RoleTeam> result = new ArrayList<>();
        for (String name : safe(names)) {
            try {
                result.add(RoleTeam.valueOf(name.trim().toUpperCase()));
            } catch (IllegalArgumentException ignored) {
                SRE.LOGGER.warn("[CustomModifier] Unknown team: {}", name);
            }
        }
        return result.toArray(new RoleTeam[0]);
    }

    private static List<String> safe(List<String> list) {
        return list == null ? List.of() : list;
    }
}
