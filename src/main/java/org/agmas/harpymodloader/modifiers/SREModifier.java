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

package org.agmas.harpymodloader.modifiers;

import io.wifi.starrailexpress.api.RoleTeam;
import io.wifi.starrailexpress.api.SREAbstractInfoClass;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.utils.RandomSelector;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import org.agmas.harpymodloader.SREDisableManager;
import org.agmas.noellesroles.config.SpawnInfoConfig.SpawnInfo;

import java.util.*;
import java.util.function.Consumer;

public class SREModifier extends SREAbstractInfoClass {
    private ResourceLocation identifier;
    public boolean canSetSpawnInfoInConfig = true;
    public int color;
    public HashSet<SRERole> cannotBeAppliedTo = null;
    public HashSet<SRERole> canOnlyBeAppliedTo = null;
    /**
     * 白名单（{@link #canOnlyBeAppliedTo}）在配置里填了内容、但一条都没能解析成职业时为 {@code true}。
     *
     * <p>
     * {@code canOnlyBeAppliedTo} 为空表示「不限制」，所以「填了但解析失败」绝不能落到空集合上——
     * 那会让限制被静默丢掉、修饰符变成全职业可刷。置了本标记时所有适用性判定一律按
     * 「谁都不能获得」处理（见 {@code SREMurderGameMode#canAssignModifierToPlayer}、
     * {@code RoleUtils#isModifierApplicable}、{@code ForcedModifierPlanner#isBoundRoleSatisfied}），
     * 直到配置改正。
     */
    public boolean canOnlyBeAppliedToUnresolved = false;
    /** 是否只分配给真实杀手阵营（{@link io.wifi.starrailexpress.api.RoleTeam#KILLER}），不含杀手方中立。 */
    public boolean killerOnly = false;
    public boolean civilianOnly = false;
    public boolean notVigilante = false;
    /**
     * 阵营修饰符标记：拥有本修饰符的玩家会被纳入这个阵营（见 {@link #setCampMark(RoleTeam)}）。
     *
     * <p>
     * 只接受 {@link RoleTeam#CIVILIAN}（平民阵营）与 {@link RoleTeam#KILLER}（杀手阵营），
     * 其它阵营一律拒绝；默认 {@code null} 表示不标记。
     */
    private RoleTeam campMark = null;
    /**
     * 绑定职业：拥有这些职业的玩家在分配修饰符时<b>必然</b>拿到本修饰符。
     *
     * <p>
     * 与 {@link #canOnlyBeAppliedTo}（只有这些职业才可能刷到）方向相反：本字段是「一定发给这些职业」，
     * 绕过刷新数量、生成概率、玩家修饰符上限等限制，效果等价于内置职业在
     * {@link SRERole#onAssignedModifiers} 里手动往集合里塞修饰符（例如 {@code hinanawi_tenshi}
     * 自带「夜猫子」）。声明方式见 {@link #addBoundRole}，生效方式见
     * {@code SREMurderGameMode.assignModifiers}。
     *
     * <p>
     * 另外，声明绑定职业时该职业会自动出现在本修饰符 U 键介绍页的「关联职业」里
     * （由自定义修饰符加载器写入 {@link #addRelatedRole}）。
     */
    public final HashSet<SRERole> boundRoles = new HashSet<>();
    /**
     * 互斥修饰符：同一名玩家身上不会同时出现这些修饰符。
     *
     * <p>
     * 与 {@link SRERole#opposingRoles}（互斥职业）对应，共三处生效：
     * <ul>
     * <li>生成阶段：{@code SREMurderGameMode.canAssignModifierToPlayer} 会跳过已有互斥修饰符的玩家</li>
     * <li>运行时：{@link ModifierOpposingHelper} 兜底移除与该修饰符冲突的旧修饰符（后到者优先）</li>
     * <li>介绍页面（U 键）：「互斥修饰符」分组</li>
     * </ul>
     */
    public final HashSet<SREModifier> opposingModifiers = new HashSet<>();
    /**
     * 绑定修饰符：本修饰符被分配 / 获得时，这些修饰符<b>必定</b>一并获得（单向，见 {@link #addBoundModifier}）。
     *
     * <p>
     * 与 {@link #opposingModifiers}（互斥）方向相反，实际补发与传递闭包由 {@link ModifierBindingHelper} 负责：
     * 绑定方不会绕过被绑定方自己的阵营 / 职业限制，两者互斥时绑定作废（不会互相顶掉）。
     */
    public final HashSet<SREModifier> boundModifiers = new HashSet<>();
    /**
     * 连锁型修饰符：类似恋人 / 双重人格 / 双生之子 —— 被分配时还会把<b>同一个</b>修饰符随机分给
     * 另一名符合「阵营 + 职业 + 互斥」判断的玩家（见 {@link #setChainModifier} 与 {@link ModifierChainHelper}）。
     */
    public boolean chainModifier = false;
    /**
     * 连锁型修饰符的专用配对处理器（恋人 / 双重人格 / 双生之子这类需要额外状态或组件的场合）。
     * 为 {@code null} 时由 {@link ModifierChainHelper} 走通用随机配对。
     */
    private Consumer<ServerPlayer> chainHandler = null;
    /**
     * 按阵营整体排除：这些阵营的职业不会获得此修饰符。
     * 与 {@link #cannotBeAppliedTo}（按具体职业排除）叠加生效，见 {@link #setCannotAppliedToTeam}。
     */
    public final EnumSet<RoleTeam> cannotBeAppliedToTeams = EnumSet.noneOf(RoleTeam.class);
    /**
     * 只作用于这些阵营：设置后只有它们的职业会获得此修饰符（为空表示不限制）。
     * 与 {@link #cannotBeAppliedToTeams} 同时设置时，黑名单优先否决。见 {@link #setCanOnlyBeAppliedToTeam}。
     */
    public final EnumSet<RoleTeam> canOnlyBeAppliedToTeams = EnumSet.noneOf(RoleTeam.class);
    /**
     * 阵营白名单（{@link #canOnlyBeAppliedToTeams}）在配置里填了阵营、但一个都没能解析出来时为 {@code true}。
     *
     * <p>
     * 与 {@link #canOnlyBeAppliedToUnresolved} 同一个道理：{@code canOnlyBeAppliedToTeams} 为空表示
     * 「不限制」，所以「填了但解析失败」不能退化成空集合（那会让阵营限制静默失效），
     * 置了本标记时 {@link #isTeamApplicable} 一律返回 {@code false}。
     */
    public boolean canOnlyBeAppliedToTeamUnresolved = false;
    public Consumer<ServerPlayer> serverTickEvent = null;
    public Consumer<Player> clientTickEvent = null;
    public int defaultMaxCount = 1;
    public SpawnInfo spawnInfo = new SpawnInfo();
    public int defaultEnableChance = 10000;
    public int defaultNeedPlayerCount = 6;
    public int defaultMaxPlayerCount = -1;
    public boolean isOtherModeRole = false;
    public ArrayList<String> defaultSpawnMaps = new ArrayList<>();
    /**
     * 修饰符类型：正面 / 中性 / 负面 / 转职 / 标记，默认 {@link ModifierType#NEUTRAL}（中性）。
     *
     * <p>
     * 只用于展示（U 键介绍页的「修饰符类型」栏）与标识，不影响生成、分配与生效逻辑。见 {@link #setModifierType}。
     */
    private ModifierType modifierType = ModifierType.DEFAULT;

    @Override
    public SREModifier setAddedVersion(String versionName) {
        super.setAddedVersion(versionName);
        return this;
    }

    /**
     * 添加与此相关的职业。互相添加。用于职业介绍。
     * 
     * @return
     */
    public SREModifier addBothRelatedRole(SRERole... role) {
        for (var i : role) {
            if (i != null) {
                this.relatedRoles.add(i);
                i.addRelatedModifier(this);
            }
        }
        return this;
    }

    /**
     * 添加与此相关的职业。用于职业介绍。
     * 
     * @return
     */
    public SREModifier addRelatedRole(SRERole... role) {
        for (var i : role) {
            if (i != null)
                this.relatedRoles.add(i);
        }
        return this;
    }

    /**
     * 删除与此相关的职业。用于职业介绍。
     * 
     * @return
     */
    public SREModifier removeRelatedRole(SRERole... role) {
        for (var i : role) {
            if (i != null)
                this.relatedRoles.remove(i);
        }
        return this;
    }

    /**
     * 添加绑定职业：这些职业的玩家分配时必然获得本修饰符。
     *
     * <p>
     * 与互斥声明一样双向生效（写入 {@link #boundRoles}），介绍页不会自动写关联，
     * 需要展示时由调用方再 {@link #addBothRelatedRole(SRERole...)} 或
     * {@link #addRelatedRole(SRERole...)}。
     *
     * @param role 绑定的职业，{@code null} 会被忽略
     * @return this
     */
    public SREModifier addBoundRole(SRERole... role) {
        for (var r : role) {
            if (r != null){
                this.boundRoles.add(r);
                r.boundModifiers.add(this);
            }
        }
        return this;
    }

    /** 绑定职业（不可直接修改返回值）。 */
    public Set<SRERole> getBoundRoles() {
        return Collections.unmodifiableSet(this.boundRoles);
    }

    /**
     * 是否绑定了给定职业。
     *
     * @param role 职业，{@code null} 时返回 {@code false}
     */
    public boolean isBoundToRole(SRERole role) {
        return role != null && this.boundRoles.contains(role);
    }

    /**
     * 添加与此相关的修饰符。互相添加。用于职业介绍。
     * 
     * @return
     */
    public SREModifier addBothRelatedModifier(SREModifier... modifier) {
        for (var i : modifier) {
            if (i != null) {
                this.relatedModifiers.add(i);
                i.addRelatedModifier(this);
            }
        }
        return this;
    }

    /**
     * 添加与此相关的修饰符。用于职业介绍。
     * 
     * @return
     */
    public SREModifier addRelatedModifier(SREModifier... modifier) {
        for (var i : modifier) {
            if (i != null)
                this.relatedModifiers.add(i);
        }
        return this;
    }

    /**
     * 删除与此相关的修饰符。用于职业介绍。
     * 
     * @return
     */
    public SREModifier removeRelatedModifier(SREModifier... role) {
        for (var i : role) {
            if (i != null)
                this.relatedModifiers.remove(i);
        }
        return this;
    }

    /**
     * 删除互斥修饰符（单向，只清本实例这一侧声明的记录）。
     *
     * @param modifier 要删除的修饰符，{@code null} 会被忽略
     * @return this
     */
    public SREModifier removeOpposingModifier(SREModifier... modifier) {
        for (var m : modifier) {
            if (m != null)
                this.opposingModifiers.remove(m);
        }
        return this;
    }

    /**
     * 获取互斥修饰符（按 identifier 去重，避免重载后的重复展示）。
     *
     * @return 互斥修饰符副本，可直接用于介绍页面渲染
     */
    public Set<SREModifier> getOpposingModifiers() {
        Set<SREModifier> result = new HashSet<>();
        Set<ResourceLocation> seen = new HashSet<>();
        for (SREModifier m : this.opposingModifiers) {
            if (m != null && m.identifier() != null && seen.add(m.identifier())) {
                result.add(m);
            }
        }
        return result;
    }

    /**
     * 添加双向互斥修饰符：双方都不会与对方出现在同一名玩家身上。
     *
     * @param modifier 互斥的修饰符，{@code null} 与自身会被忽略
     * @return this
     */
    public SREModifier addTwoWayOpposingModifier(SREModifier... modifier) {
        for (var m : modifier) {
            if (m == null || m == this)
                continue;
            this.opposingModifiers.add(m);
            m.opposingModifiers.add(this);
        }
        return this;
    }

    /**
     * 添加单向互斥修饰符：本修饰符不会被分配给已持有该修饰符的玩家。
     *
     * <p>
     * 判定时同时读取双方的声明（见 {@link #isOpposingModifier}），因此单向声明同样能阻止两者共存。
     *
     * @param modifier 互斥的修饰符，{@code null} 与自身会被忽略
     * @return this
     */
    public SREModifier addOpposingModifier(SREModifier... modifier) {
        for (var m : modifier) {
            if (m != null && m != this)
                this.opposingModifiers.add(m);
        }
        return this;
    }

    /**
     * 设置单向互斥修饰符（先清空原有列表）。
     *
     * @param modifiers 互斥修饰符，{@code null} 表示只清空
     * @return this
     */
    public SREModifier setOpposingModifiers(Collection<SREModifier> modifiers) {
        this.opposingModifiers.clear();
        if (modifiers != null) {
            for (SREModifier m : modifiers) {
                if (m != null && m != this)
                    this.opposingModifiers.add(m);
            }
        }
        return this;
    }

    /**
     * 是否为互斥关系（双向判定：任意一侧声明过即成立）。
     *
     * @param other 另一个修饰符，{@code null} 或自身时返回 {@code false}
     */
    public boolean isOpposingModifier(SREModifier other) {
        if (other == null || other == this)
            return false;
        return this.opposingModifiers.contains(other) || other.opposingModifiers.contains(this);
    }

    /**
     * 是否与给定集合中的任意一个修饰符互斥。
     *
     * @param others 待判定的修饰符集合，{@code null} 或空集合返回 {@code false}
     */
    public boolean isOpposingWithAny(Collection<SREModifier> others) {
        if (others == null || others.isEmpty())
            return false;
        for (SREModifier other : others) {
            if (isOpposingModifier(other))
                return true;
        }
        return false;
    }

    /**
     * 添加显示FLAG
     */
    public SREModifier addFlag(String... flag) {
        for (var i : flag) {
            this.flags.add(i);
        }
        return this;
    }

    /**
     * 是否为指定flag
     * 
     * @param flags
     * @return
     */
    public boolean isFlag(String... flags) {
        for (var f : flags) {
            if (!this.flags.contains(f))
                return false;
        }
        return true;

    }

    /**
     * 是否为指定flag，带inner.的标签。
     * 
     * @param flags
     * @return
     */
    public boolean isFlagWithInner(Set<String> flags) {
        var test = new HashSet<>(flags);
        if (test.contains("inner.enable")) {
            test.remove("inner.enable");
            if (SREDisableManager.isModifierDisabled(this))
                return false;
        }
        if (test.contains("inner.disable")) {
            test.remove("inner.disable");
            if (!SREDisableManager.isModifierDisabled(this))
                return false;
        }

        Optional<String> versionTag = test.stream().filter((t) -> t.startsWith("inner.version.")).findFirst();
        if (versionTag.isPresent()) {
            String judgeVersion = versionTag.get();
            String version = judgeVersion.substring("inner.version.".length());
            if (this.addedVersion.equals(version)) {
                test.remove(judgeVersion);
            } else {
                return false;
            }
        }
        return this.flags.containsAll(test);
    }

    /**
     * 是否为指定flag
     * 
     * @param flags
     * @return
     */
    public boolean isFlag(HashSet<String> flags) {
        return this.flags.containsAll(flags);
    }

    /**
     * 获取显示FLAG
     */
    public HashSet<String> getFlags() {
        return this.flags;
    }

    /**
     * 删除显示FLAG
     */
    public SREModifier removeFlag(String... flag) {
        for (var i : flag) {
            this.flags.remove(i);
        }
        return this;
    }

    public SREModifier setCanSetSpawnInfoInConfig(boolean flag) {
        this.canSetSpawnInfoInConfig = flag;
        return this;
    }

    public boolean canSetSpawnInfoInConfig() {
        return this.canSetSpawnInfoInConfig;
    }

    public SREModifier setClientGameTickEvent(Consumer<Player> event) {
        this.clientTickEvent = event;
        return this;
    };

    public SREModifier setServerGameTickEvent(Consumer<ServerPlayer> event) {
        this.serverTickEvent = event;
        return this;
    };

    public void autoGameTickEvent(Player player) {
        if (player instanceof ServerPlayer sl) {
            this.serverGameTickEvent(sl);
        } else {
            this.clientGameTickEvent(player);
        }
    }

    public void clientGameTickEvent(Player player) {
        if (clientTickEvent != null)
            clientTickEvent.accept(player);
    }

    public void serverGameTickEvent(ServerPlayer player) {
        if (serverTickEvent != null)
            serverTickEvent.accept(player);
    }

    /**
     * 在启用的状态下，默认的最大分配数量。
     * 
     * @param count 最大数量。-2代表不限制
     * @return
     */
    public SREModifier setDefaultMax(int count) {
        defaultMaxCount = count;
        this.spawnInfo.maxSpawn = defaultMaxCount;
        return this;
    };

    public SREModifier addDefaultSpawnMaps(String... maps) {
        return this.setDefaultSpawnMaps(maps);
    };

    public SREModifier setDefaultSpawnMaps(String... maps) {
        for (String s : maps) {
            this.defaultSpawnMaps.add(s);
        }
        this.spawnInfo.addMaps(maps);
        return this;
    };

    /**
     * 默认启用最大玩家数 -1禁用
     * 
     * @param count
     * @return
     */
    public SREModifier setDefaultMaxPlayerCount(int count) {
        defaultMaxPlayerCount = count;
        this.spawnInfo.maxEnabledPlayer = count;
        return this;
    };

    /**
     * 默认需要玩家数
     * 
     * @param count
     * @return
     */
    public SREModifier setDefaultEnableNeededPlayerCount(int count) {
        defaultNeedPlayerCount = count;
        this.spawnInfo.minEnabledPlayer = count;

        return this;
    };

    /**
     * 默认启用概率（1/10000）
     * 
     * @param chance
     * @return
     */
    public SREModifier setDefaultEnableChance(int chance) {
        defaultEnableChance = chance;
        this.spawnInfo.enableChance = chance;

        return this;
    };

    /**
     * 生成设置
     * 
     * @param chance
     * @return
     */
    public SREModifier setSpawnInfo(SpawnInfo spinfo) {
        this.spawnInfo = spinfo;
        return this;
    };

    /**
     * 修饰符普通玩家不可视
     * 隐藏修饰符
     * 
     * @return
     */
    public SREModifier setHidden(boolean flag) {
        if (flag)
            this.addFlag("inner.hidden");
        else
            this.removeFlag("inner.hidden");
        return this;
    }

    /**
     * 设置修饰符类型：
     * <ul>
     * <li>{@link ModifierType#POSITIVE} 正面修饰符：对玩家有益</li>
     * <li>{@link ModifierType#NEUTRAL} 中性修饰符：对玩家不好不坏，或兼有益与有害（默认）</li>
     * <li>{@link ModifierType#NEGATIVE} 负面修饰符：对玩家有害</li>
     * <li>{@link ModifierType#ROLE_CHANGE} 转职修饰符：其修饰符效果会导致玩家职业发生转变</li>
     * <li>{@link ModifierType#MARKER} 标记修饰符：仅用于代码作标记与判定</li>
     * </ul>
     *
     * <p>
     * 不调用本方法时默认为中性（{@link ModifierType#DEFAULT}）。类型只用于标识与展示
     * （U 键介绍页「修饰符类型」栏），不参与修饰符的生成、分配与生效逻辑。
     *
     * @param type 修饰符类型，{@code null} 按中性处理
     * @return this
     */
    public SREModifier setModifierType(ModifierType type) {
        this.modifierType = type == null ? ModifierType.DEFAULT : type;
        return this;
    }

    /** 获取修饰符类型（未设置时为中性 {@link ModifierType#NEUTRAL}）。 */
    public ModifierType getModifierType() {
        return this.modifierType == null ? ModifierType.DEFAULT : this.modifierType;
    }

    /** 是否为指定修饰符类型，{@code null} 返回 {@code false}。 */
    public boolean isModifierType(ModifierType type) {
        return type != null && getModifierType() == type;
    }

    // ==================== 统一适用性判定（阵营 / 职业） ====================

    /**
     * 修饰符能否应用在该职业上（阵营与职业限制的<b>唯一</b>判定口径）。
     *
     * <p>
     * 依次判定：显式职业白名单（含「填了却解析不出职业」的 fail-closed 处理）→ 职业黑名单
     * （{@link #cannotBeAppliedTo}，即 {@link #addCannotBeAppliedToRole} 的「职业互斥」）→
     * 平民专属 / 杀手专属 / 警长除外 → {@link #isTeamApplicable}（{@link #cannotBeAppliedToTeams} /
     * {@link #canOnlyBeAppliedToTeams}，按权威阵营 {@link RoleTeam} 判定，隐藏身份不参与）。
     *
     * <p>
     * 随机分配（{@code SREMurderGameMode}）、强制修饰符（{@code ForcedModifierPlanner}）、
     * 链表重构 / 连锁配对（{@link ModifierChainHelper}）与换职业清理（{@code RoleUtils}）都走它。
     *
     * @param role 目标职业；{@code null} 时返回 {@code false}
     */
    public boolean isApplicableTo(SRERole role) {
        return isApplicableTo(role, role);
    }

    /**
     * 玩家维度的适用性判定（开局分配 / 连锁配对 / 绑定补发 / 强制修饰符都走这个重载）。
     *
     * <p>职业白名单与黑名单按玩家的<b>能力职业</b>（{@code role}）判定；阵营限制
     * （平民专属 / 杀手专属 / 警长除外 / 阵营白黑名单）按玩家的<b>实际阵营</b>
     * （{@code campRole}，取自 {@code SREGameWorldComponent#getAllegianceRole}）判定。
     *
     * <p>例如潜伏中的迷途船长：能力职业是船长（平民），实际阵营是杀手 —— 按杀手阵营筛修饰符，
     * 于是不会再被分到平民专属的修饰符（远征队等），杀手专属的修饰符也不会被阵营判定挡住。
     *
     * @param role     玩家的能力职业
     * @param campRole 玩家的实际阵营职业；{@code null} 时退回 {@code role}
     */
    public boolean isApplicableTo(SRERole role, SRERole campRole) {
        if (role == null) {
            return false;
        }
        if (!allowsRoleByExplicitWhitelist(role)) {
            return false;
        }
        if (this.cannotBeAppliedTo != null && this.cannotBeAppliedTo.contains(role)) {
            return false;
        }
        return isCampApplicable(campRole == null ? role : campRole);
    }

    /**
     * 阵营限制判定：平民专属 / 杀手专属 / 警长除外 → {@link #isTeamApplicable}。
     *
     * <p>判定对象是玩家的实际阵营（{@link RoleTeam} 权威口径，隐藏身份不参与）。
     *
     * @param campRole 玩家的实际阵营职业
     */
    public boolean isCampApplicable(SRERole campRole) {
        // 阵营判定统一走真实阵营（RoleTeam，不看隐藏身份）；killerOnly 只给真实杀手阵营。
        // civilianOnly 用 isCivilianOnlyEligible：「判定中算平民、结算中算中立」的职业（如藤原妹红）
        // 不拿平民专属修饰符，且该口径统一由 RoleTeam 维护（职业互斥仍在 isApplicableTo 里先判）。
        if (this.civilianOnly && !RoleTeam.isCivilianOnlyEligible(campRole)) {
            return false;
        }
        if (this.killerOnly && !RoleTeam.isKiller(campRole)) {
            return false;
        }
        if (this.notVigilante && RoleTeam.isSheriff(campRole)) {
            return false;
        }
        return isTeamApplicable(campRole);
    }

    /**
     * 本修饰符是否属于「按阵营划分」的修饰符：平民专属 / 杀手专属 / 警长除外，
     * 或声明了阵营白名单 / 黑名单（{@link #canOnlyBeAppliedToTeams} / {@link #cannotBeAppliedToTeams}）。
     *
     * <p>给「特殊潜伏职业」的过滤用：迷航者在船长阶段虽然按杀手阵营登记（所以要挡掉平民专属的），
     * 但他终究是潜伏者 —— 平民专属与杀手专属的修饰符一律不发，只有按职业划分的限制照常生效。
     */
    public boolean isTeamScoped() {
        if (this.civilianOnly || this.killerOnly || this.notVigilante) {
            return true;
        }
        if (this.canOnlyBeAppliedToTeams != null && !this.canOnlyBeAppliedToTeams.isEmpty()) {
            return true;
        }
        return this.cannotBeAppliedToTeams != null && !this.cannotBeAppliedToTeams.isEmpty();
    }

    // ==================== 职业白 / 黑名单（职业互斥） ====================

    /**
     * 职业互斥：这些职业<b>必定不会</b>获得本修饰符（可多次调用叠加）。
     *
     * <p>
     * 与 {@link #cannotBeAppliedTo} 对应，但用职业对象而不是集合直接操作。连锁型修饰符
     * （恋人 / 双生之子 / 双重人格等）的另一名玩家同样按本限制筛选。
     *
     * @param roles 互斥职业，{@code null} 会被忽略
     * @return this
     */
    public SREModifier addCannotBeAppliedToRole(SRERole... roles) {
        if (roles != null) {
            for (SRERole role : roles) {
                if (role == null) {
                    continue;
                }
                if (this.cannotBeAppliedTo == null) {
                    this.cannotBeAppliedTo = new HashSet<>();
                }
                this.cannotBeAppliedTo.add(role);
            }
        }
        return this;
    }

    /** 取消 {@link #addCannotBeAppliedToRole} 添加的职业互斥。 */
    public SREModifier removeCannotBeAppliedToRole(SRERole... roles) {
        if (roles != null && this.cannotBeAppliedTo != null) {
            for (SRERole role : roles) {
                if (role != null) {
                    this.cannotBeAppliedTo.remove(role);
                }
            }
        }
        return this;
    }

    /**
     * 职业白名单：只有这些职业才可能获得本修饰符（可多次调用叠加）。
     *
     * @param roles 允许的职业，{@code null} 会被忽略
     * @return this
     */
    public SREModifier addCanOnlyBeAppliedToRole(SRERole... roles) {
        if (roles != null) {
            for (SRERole role : roles) {
                if (role == null) {
                    continue;
                }
                if (this.canOnlyBeAppliedTo == null) {
                    this.canOnlyBeAppliedTo = new HashSet<>();
                }
                this.canOnlyBeAppliedTo.add(role);
            }
        }
        return this;
    }

    /** 取消 {@link #addCanOnlyBeAppliedToRole} 添加的职业白名单。 */
    public SREModifier removeCanOnlyBeAppliedToRole(SRERole... roles) {
        if (roles != null && this.canOnlyBeAppliedTo != null) {
            for (SRERole role : roles) {
                if (role != null) {
                    this.canOnlyBeAppliedTo.remove(role);
                }
            }
        }
        return this;
    }

    // ==================== 修饰符绑定（本修饰符 → 必定一并获得） ====================

    /**
     * 修饰符绑定：获得本修饰符时<b>必定</b>一并获得这些修饰符（单向，可多次调用叠加）。
     *
     * <p>
     * 与互斥声明一样由统一的运行时监听补发（{@link ModifierBindingHelper}）：绑定方不会绕过被绑定方
     * 自己的阵营 / 职业限制，绑定链会传递展开且防环；若被绑定方与本修饰符互斥，则这条绑定作废。
     *
     * @param modifiers 被绑定的修饰符，{@code null} 与自身会被忽略
     * @return this
     */
    public SREModifier addBoundModifier(SREModifier... modifiers) {
        if (modifiers != null) {
            for (SREModifier modifier : modifiers) {
                if (modifier != null && modifier != this) {
                    this.boundModifiers.add(modifier);
                }
            }
        }
        return this;
    }

    /**
     * 双向修饰符绑定：双方获得任意一方时都会带上另一方。
     *
     * @param modifiers 绑定的修饰符，{@code null} 与自身会被忽略
     * @return this
     */
    public SREModifier addBothBoundModifier(SREModifier... modifiers) {
        if (modifiers != null) {
            for (SREModifier modifier : modifiers) {
                if (modifier == null || modifier == this) {
                    continue;
                }
                this.boundModifiers.add(modifier);
                modifier.boundModifiers.add(this);
            }
        }
        return this;
    }

    /** 取消 {@link #addBoundModifier} 添加的绑定（单向，只清本实例这一侧）。 */
    public SREModifier removeBoundModifier(SREModifier... modifiers) {
        if (modifiers != null) {
            for (SREModifier modifier : modifiers) {
                if (modifier != null) {
                    this.boundModifiers.remove(modifier);
                }
            }
        }
        return this;
    }

    /** 获取绑定的修饰符（只读；按 identifier 去重，避免重载后的重复展示）。 */
    public Set<SREModifier> getBoundModifiers() {
        Set<SREModifier> result = new HashSet<>();
        Set<ResourceLocation> seen = new HashSet<>();
        for (SREModifier m : this.boundModifiers) {
            if (m != null && m.identifier() != null && seen.add(m.identifier())) {
                result.add(m);
            }
        }
        return Collections.unmodifiableSet(result);
    }

    /** 是否绑定了给定修饰符（{@code null} 返回 {@code false}）。 */
    public boolean isBoundModifier(SREModifier other) {
        return other != null && this.boundModifiers.contains(other);
    }

    // ==================== 连锁型修饰符 ====================

    /**
     * 设置本修饰符是否为连锁型修饰符：被分配时还会把<b>同一个</b>修饰符随机分给另一名符合
     * 「阵营 + 职业 + 互斥」判断的玩家（没有合格伙伴时会把发起者身上的本修饰符移除）。
     *
     * <p>
     * 恋人 / 双重人格 / 双生之子这类需要额外组件或状态的连锁，用
     * {@link #setChainHandler(Consumer)} 注册专用配对处理器；其余连锁修饰符走
     * {@link ModifierChainHelper} 的通用随机配对。
     *
     * @param chain 是否为连锁型修饰符
     * @return this
     */
    public SREModifier setChainModifier(boolean chain) {
        this.chainModifier = chain;
        return this;
    }

    /** 是否为连锁型修饰符（默认 {@code false}）。 */
    public boolean isChainModifier() {
        return this.chainModifier;
    }

    /**
     * 注册连锁型修饰符的专用配对处理器；注册后自动视为连锁型修饰符。
     *
     * @param handler 配对处理器（参数为刚获得本修饰符的玩家）；{@code null} 表示改回通用配对
     * @return this
     */
    public SREModifier setChainHandler(Consumer<ServerPlayer> handler) {
        this.chainHandler = handler;
        if (handler != null) {
            this.chainModifier = true;
        }
        return this;
    }

    /** 是否注册了专用连锁配对处理器。 */
    public boolean hasChainHandler() {
        return this.chainHandler != null;
    }

    /** 执行已注册的专用连锁配对处理器（未注册时什么都不做）。 */
    public void runChainHandler(ServerPlayer player) {
        if (this.chainHandler != null) {
            this.chainHandler.accept(player);
        }
    }

    public SREModifier(ResourceLocation identifier, int color, Collection<SRERole> cannotBeAppliedTo,
            Collection<SRERole> canOnlyBeAppliedTo, boolean killerOnly, boolean civilianOnly) {
        this.identifier = identifier;
        this.color = color;
        if (cannotBeAppliedTo != null)
            this.cannotBeAppliedTo = new HashSet<SRERole>(cannotBeAppliedTo);
        if (canOnlyBeAppliedTo != null)
            this.canOnlyBeAppliedTo = new HashSet<SRERole>(canOnlyBeAppliedTo);
        this.killerOnly = killerOnly;
        this.civilianOnly = civilianOnly;
    }

    @Override
    public ResourceLocation identifier() {
        return this.identifier;
    }

    @Override
    public Component getName() {
        return getName(false);
    }

    public MutableComponent getName(boolean color) {
        String key = "announcement.star.modifier." + identifier().getPath();
        if (!Language.getInstance().has(key)) {
            key = "announcement.star.modifier." + identifier().toLanguageKey();
        }
        final MutableComponent text = Component
                .translatable(key);
        if (color) {
            return text.withColor(color());
        }
        return text;
    }

    @Override
    public int color() {
        return this.color;
    }

    public HashSet<SRERole> canOnlyBeAppliedTo() {
        return canOnlyBeAppliedTo;
    }

    public HashSet<SRERole> cannotBeAppliedTo() {
        return cannotBeAppliedTo;
    }

    public void setCannotBeAppliedTo(HashSet<SRERole> cannotBeAppliedTo) {
        this.cannotBeAppliedTo = cannotBeAppliedTo;
    }

    public void setCanOnlyBeAppliedTo(HashSet<SRERole> canOnlyBeAppliedTo) {
        this.canOnlyBeAppliedTo = canOnlyBeAppliedTo;
    }

    /**
     * 显式职业白名单（{@link #canOnlyBeAppliedTo}）是否允许该职业。
     *
     * <p>
     * 没填白名单 = 不限制；白名单填了内容却解析不出职业
     * （{@link #canOnlyBeAppliedToUnresolved}）= 谁都不允许。
     * 「绑定职业」补发也必须过这一关，否则「绑定」会把「仅作用于特定职业」直接绕过。
     */
    public boolean allowsRoleByExplicitWhitelist(SRERole role) {
        if (this.canOnlyBeAppliedToUnresolved) {
            return false;
        }
        if (this.canOnlyBeAppliedTo == null || this.canOnlyBeAppliedTo.isEmpty()) {
            return true;
        }
        return role != null && this.canOnlyBeAppliedTo.contains(role);
    }

    /**
     * 获取一局里最大可出现此修饰符数量。-1表示不变。
     * 
     * @param gameWorldComponent
     * @param serverLevel
     * @param players
     * @return
     */
    public int getRoundMaxCount(ServerLevel serverLevel, SREGameWorldComponent gameWorldComponent,
            List<ServerPlayer> players, String mapName) {
        if (spawnInfo.maxSpawn == -1)
            return -1;
        // 优先使用 spawnInfo（来自用户配置），若未设置则不回退。如果要设置默认的请设置canSetSpawnInfoInConfig为false
        int chance = this.spawnInfo.enableChance;
        if (chance >= 0) {
            if (!RandomSelector.tryChance(chance, 10000)) {
                return 0;
            }
        }
        int minPlayer = this.spawnInfo.minEnabledPlayer;
        if (minPlayer >= 0) {
            int playerCount = players.size();
            if (playerCount < minPlayer) {
                return 0;
            }
        }
        int maxPlayer = this.spawnInfo.maxEnabledPlayer;
        if (maxPlayer >= 0) {
            int playerCount = players.size();
            if (playerCount > maxPlayer) {
                return 0;
            }
        }
        if (!this.spawnInfo.map.isEmpty()) {
            if (!this.spawnInfo.map.contains(mapName))
                return 0;
        }
        return spawnInfo.maxSpawn;
    }

    public SREModifier setCannotAppliedToVigilante(boolean flag) {
        this.notVigilante = flag;
        return this;
    }

    /**
     * 按阵营排除：不把此修饰符分配给这些阵营的职业（可多次调用叠加）。
     *
     * <p>
     * 例：{@code setCannotAppliedToTeam(RoleTeam.KILLER, RoleTeam.NEUTRAL_KILLER)}
     * 表示不给杀手与杀手方中立。
     *
     * @param teams 阵营，{@code null} 会被忽略
     * @return this
     */
    public SREModifier setCannotAppliedToTeam(RoleTeam... teams) {
        if (teams != null) {
            for (RoleTeam team : teams) {
                if (team != null) {
                    this.cannotBeAppliedToTeams.add(team);
                }
            }
        }
        return this;
    }

    /**
     * 取消 {@link #setCannotAppliedToTeam} 添加的阵营排除。
     *
     * @param teams 要取消的阵营，{@code null} 会被忽略
     * @return this
     */
    public SREModifier removeCannotAppliedToTeam(RoleTeam... teams) {
        if (teams != null) {
            for (RoleTeam team : teams) {
                if (team != null) {
                    this.cannotBeAppliedToTeams.remove(team);
                }
            }
        }
        return this;
    }

    /**
     * 该职业是否因阵营排除（{@link #cannotBeAppliedToTeams}）而不应获得此修饰符。
     *
     * @param role 目标职业，{@code null} 时返回 false
     */
    public boolean isTeamExcluded(SRERole role) {
        if (role == null || this.cannotBeAppliedToTeams.isEmpty()) {
            return false;
        }
        for (RoleTeam team : this.cannotBeAppliedToTeams) {
            // 专属修饰符按「真实阵营」口径：隐藏身份不参与修饰符适用性判定。
            if (team.matches(role)) {
                return true;
            }
        }
        return false;
    }

    /**
     * 只作用于指定阵营：设置后，只有这些阵营的职业会获得此修饰符（可多次调用叠加，命中其中任意一个即可）。
     *
     * <p>
     * 例：{@code setCanOnlyBeAppliedToTeam(RoleTeam.CIVILIAN, RoleTeam.SHERIFF)} 表示只给好人阵营。
     * 若同时设置了 {@link #setCannotAppliedToTeam}，黑名单优先（命中黑名单必定不通过）。
     *
     * @param teams 阵营，{@code null} 会被忽略
     * @return this
     */
    public SREModifier setCanOnlyBeAppliedToTeam(RoleTeam... teams) {
        if (teams != null) {
            for (RoleTeam team : teams) {
                if (team != null) {
                    this.canOnlyBeAppliedToTeams.add(team);
                }
            }
        }
        return this;
    }

    /**
     * 取消 {@link #setCanOnlyBeAppliedToTeam} 添加的阵营白名单。
     *
     * @param teams 要取消的阵营，{@code null} 会被忽略
     * @return this
     */
    public SREModifier removeCanOnlyBeAppliedToTeam(RoleTeam... teams) {
        if (teams != null) {
            for (RoleTeam team : teams) {
                if (team != null) {
                    this.canOnlyBeAppliedToTeams.remove(team);
                }
            }
        }
        return this;
    }

    /**
     * 阵营综合判定：该职业是否允许获得此修饰符。
     *
     * <ul>
     * <li>命中 {@link #cannotBeAppliedToTeams} 中任意一个阵营 → 不允许</li>
     * <li>{@link #canOnlyBeAppliedToTeams} 非空且一个都没命中 → 不允许</li>
     * <li>两者都未设置（或白名单非空但职业未知）→ 允许</li>
     * </ul>
     *
     * @param role 目标职业，{@code null} 时只做黑名单判定
     */
    public boolean isTeamApplicable(SRERole role) {
        // 阵营白名单填了却解析不出阵营：按「谁都不允许」处理，不能当成没限制
        if (this.canOnlyBeAppliedToTeamUnresolved) {
            return false;
        }
        if (isTeamExcluded(role)) {
            return false;
        }
        if (this.canOnlyBeAppliedToTeams.isEmpty() || role == null) {
            // 职业未知时按原 canOnlyBeAppliedTo 的处理方式：不否决
            return true;
        }
        for (RoleTeam team : this.canOnlyBeAppliedToTeams) {
            // 专属修饰符按「真实阵营」口径：隐藏身份不参与修饰符适用性判定。
            if (!team.matches(role)) {
                continue;
            }
            // 平民阵营白名单与 civilianOnly 同口径：结算中立的职业（如藤原妹红）不算平民。
            if (team == RoleTeam.CIVILIAN && !RoleTeam.isCivilianOnlyEligible(role)) {
                continue;
            }
            return true;
        }
        return false;
    }

    // ==================== 阵营修饰符标记 ====================

    /**
     * 阵营修饰符标记：声明「拥有本修饰符的玩家被纳入哪个阵营」，默认没有。
     *
     * <p>
     * 与 {@link #civilianOnly} / {@link #killerOnly}（限制修饰符<b>发给谁</b>）不同，本方法决定
     * <b>拿到之后</b>的阵营归属：玩家一旦持有本修饰符，所有走权威阵营判定的地方
     * （{@link RoleTeam#isKiller(SRERole)}、{@link RoleTeam#isKillerTeam(SRERole)}、
     * {@link RoleTeam#isInnocentCamp(SRERole)}、{@link RoleTeam#isInnocentTeam(SRERole)}
     * 以及它们挂在 {@code SREGameWorldComponent#getAllegianceRole} 上的玩家维度入口）都会把他
     * 按该阵营对待，能力职业不变。
     *
     * <p>
     * 只接受 {@link RoleTeam#KILLER}（杀手阵营）与 {@link RoleTeam#CIVILIAN}（平民阵营），
     * 其余阵营（警长 / 中立及其细分）一律拒绝；传 {@code null} 表示取消标记。
     *
     * @param team 要纳入的阵营，只能为 {@code KILLER} 或 {@code CIVILIAN}；{@code null} 取消标记
     * @return this
     * @throws IllegalArgumentException 传入了杀手 / 平民以外的阵营
     */
    public SREModifier setCampMark(RoleTeam team) {
        if (team == null) {
            this.campMark = null;
            return this;
        }
        if (team != RoleTeam.KILLER && team != RoleTeam.CIVILIAN) {
            throw new IllegalArgumentException(
                    "campMark only accepts RoleTeam.KILLER or RoleTeam.CIVILIAN, got: " + team);
        }
        this.campMark = team;
        return this;
    }

    /** 阵营修饰符标记：拥有本修饰符的玩家被纳入的阵营；未设置时为 {@code null}。 */
    public RoleTeam getCampMark() {
        return this.campMark;
    }

    /** 是否声明了阵营修饰符标记（默认没有）。 */
    public boolean hasCampMark() {
        return this.campMark != null;
    }

    /**
     * 是否是"其它模式"的修饰符（用于U键职业介绍页面的模式筛选）
     * 
     * @return 是否为其他模式修饰符
     */
    public boolean isOtherModeRole() {
        return this.isOtherModeRole;
    }

    /**
     * 设置是否为"其它模式"的修饰符
     * 
     * @param isOtherModeRole 是否为其他模式修饰符
     * @return this
     */
    public SREModifier setOtherModeRole(boolean isOtherModeRole) {
        this.isOtherModeRole = isOtherModeRole;
        if (isOtherModeRole)
            this.canSetSpawnInfoInConfig = false;
        this.addFlag("inner.other_gamemode");
        return this;
    }

    /**
     * 标记此修饰符「仅生成在以下模式」的修饰符（可填多个模式路径或完整 ID）。
     *
     * <p>只做标记与判断，不改变实际刷出逻辑；U 键介绍据此自动生成分类并索引到模式页。
     */
    @Override
    public SREModifier setExclusiveModes(String... modes) {
        super.setExclusiveModes(modes);
        return this;
    }

    /** 追加一个「仅生成在以下模式」标记。 */
    @Override
    public SREModifier addExclusiveMode(String mode) {
        super.addExclusiveMode(mode);
        return this;
    }

    @Override
    public Component getDescription() {
        String key = "info.screen.modifier." + this.identifier().getPath();
        if (!Language.getInstance().has(key)) {
            return Component.translatable("info.screen.role.desc.error", key);
        }
        return Component.translatable(key);
    }

    @Override
    public Component getSimpleDescription() {
        String key = "info.screen.modifier." + this.identifier().getPath() + ".simple";
        if (!Language.getInstance().has(key) || Language.getInstance().getOrDefault(key, "").isEmpty()) {
            return getDescription();
        }
        return Component
                .translatable("info.screen.modifier." + this.identifier().getPath() + ".simple");
    }

    @Override
    public boolean hasSimpleDescription() {
        var id = this.identifier();
        String path = "info.screen.modifier." + id.getPath() + ".simple";
        if (!Language.getInstance().has(path)) {
            return false;
        }
        return true;
    }
}
