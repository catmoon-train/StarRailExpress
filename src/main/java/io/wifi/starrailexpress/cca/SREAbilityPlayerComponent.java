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

package io.wifi.starrailexpress.cca;

import io.wifi.starrailexpress.api.RoleComponent;
import io.wifi.starrailexpress.api.RoleMethodDispatcher;
import io.wifi.starrailexpress.api.RolePassive;
import io.wifi.starrailexpress.api.RoleSkill;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import org.agmas.harpymodloader.component.WorldModifierComponent;
import org.agmas.harpymodloader.modifiers.SREModifier;
import org.agmas.noellesroles.component.ModComponents;
import org.agmas.noellesroles.init.ModEffects;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.ladysnake.cca.api.v3.component.ComponentKey;
import org.ladysnake.cca.api.v3.component.tick.ClientTickingComponent;
import org.ladysnake.cca.api.v3.component.tick.ServerTickingComponent;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * 通用技能组件
 *
 * 用于管理玩家的技能冷却时间和使用次数
 * 该组件会自动在客户端和服务端之间同步
 *
 * 功能：
 * - 冷却时间管理（自动递减）
 * - 技能使用次数限制
 * - 自动同步到客户端（用于 HUD 显示）
 */
public class SREAbilityPlayerComponent
        implements RoleComponent, ServerTickingComponent, ClientTickingComponent {

    @Override
    public Player getPlayer() {
        return player;
    }

    /** 组件键 - 用于从玩家获取此组件 */
    public static final ComponentKey<SREAbilityPlayerComponent> KEY = ModComponents.ABILITY;

    // 持有该组件的玩家
    private final Player player;

    // 技能冷却时间（tick）
    public int cooldown = 0;
    public int duration = 0;

    // 技能剩余使用次数（-1 表示无限制）
    public int charges = -1;

    // 最大使用次数（用于 HUD 显示）
    public int maxCharges = -1;
    public UUID targetUUID = null;

    // 状态
    public int status = -1;

    private final Map<ResourceLocation, SkillState> skillStates = new HashMap<>();
    private int selectedSkill;
    private ResourceLocation castingSkill;
    private long lastHoldTick = Long.MIN_VALUE;

    private boolean exited = false;

    public boolean hasExited() {
        return exited;
    }

    public static final class SkillState {
        public int cooldown;
        public int charges = -1;
        public int maxCharges = -1;
        public int castCount;
    }

    /**
     * 构造函数
     */
    public SREAbilityPlayerComponent(Player player) {
        this.player = player;
    }

    /**
     * 重置组件状态
     * 在游戏开始时或角色分配时调用
     */
    @Override
    public void init() {
        init(true);
    }

    public void init(boolean sync) {
        this.targetUUID = null;
        this.exited = false;
        this.duration = 0;
        this.cooldown = 0;
        this.charges = -1;
        this.maxCharges = -1;
        this.status = -1;
        this.skillStates.clear();
        this.selectedSkill = 0;
        this.castingSkill = null;
        this.lastHoldTick = Long.MIN_VALUE;
        if (sync)
            this.sync();
    }

    @Override
    public void clear() {
        this.init();
    }

    /**
     * 设置持续时间
     * 
     * @param ticks 冷却时间（tick），20 tick = 1 秒
     */
    public void setDuration(int ticks) {
        this.duration = ticks;
        this.sync();
    }

    /**
     * 设置冷却时间
     * 
     * @param ticks 冷却时间（tick），20 tick = 1 秒
     */
    public void setCooldown(int ticks) {
        this.cooldown = ticks;
        this.sync();
    }

    /**
     * 设置技能使用次数
     * 
     * @param charges 使用次数
     */
    public void setCharges(int charges) {
        this.charges = charges;
        this.maxCharges = charges;
        this.sync();
    }

    /**
     * 使用一次技能
     * 
     * @return 是否成功使用
     */
    public boolean useAbility() {
        if (cooldown > 0) {
            return false;
        }
        if (charges == 0) {
            return false;
        }
        if (charges > 0) {
            charges--;
        }
        sync();
        return true;
    }

    /**
     * 检查技能是否可用
     */
    public boolean canUseAbility() {
        return cooldown <= 0 && (charges == -1 || charges > 0) && !this.player.hasEffect(ModEffects.SAFE_TIME);
    }

    public int getCooldown() {
        return this.cooldown;
    }

    public boolean hasDuration() {
        return this.duration > 0;
    }

    public boolean hasCooldown() {
        return this.cooldown > 0;
    }

    /** 是否存在统一或任一独立技能冷却，供外部刷新时避免空闲同步。 */
    public boolean hasAnyCooldown() {
        if (this.cooldown > 0) return true;
        for (SkillState state : skillStates.values()) if (state.cooldown > 0) return true;
        return false;
    }

    public int getSelectedSkill() {
        return selectedSkill;
    }

    public ResourceLocation getCastingSkill() {
        return castingSkill;
    }

    public SkillState getSkillState(ResourceLocation skillId) {
        return skillStates.computeIfAbsent(skillId, ignored -> new SkillState());
    }

    public void ensureSkills(List<RoleSkill.Definition> definitions) {
        for (RoleSkill.Definition definition : definitions) {
            SkillState state = getSkillState(definition.id());
            if (state.maxCharges == -1 && definition.maxCharges() > 0) {
                state.maxCharges = definition.maxCharges();
                state.charges = definition.maxCharges();
            }
        }
        if (!definitions.isEmpty()) {
            selectedSkill = Math.floorMod(selectedSkill, definitions.size());
            mirrorSelectedSkill(definitions);
        }
    }

    public void selectSkill(int slot, List<RoleSkill.Definition> definitions) {
        if (definitions.isEmpty()) {
            selectedSkill = 0;
            return;
        }
        selectedSkill = Math.floorMod(slot, definitions.size());
        ensureSkills(definitions);
        sync();
    }

    public boolean canUseSkill(ResourceLocation skillId) {
        SkillState state = getSkillState(skillId);
        return state.cooldown <= 0
                && (state.charges == -1 || state.charges > 0)
                && !player.hasEffect(ModEffects.SAFE_TIME);
    }

    public void showUnavailableMessage(ResourceLocation skillId) {
        SkillState state = getSkillState(skillId);
        if (state.cooldown > 0) {
            player.displayClientMessage(net.minecraft.network.chat.Component.translatable(
                    "message.sre.skill.cooldown", String.format("%.1f", state.cooldown / 20.0F)), true);
        } else if (state.charges == 0) {
            player.displayClientMessage(net.minecraft.network.chat.Component.translatable(
                    "message.sre.skill.no_charges"), true);
        }
    }

    public void addSkillCharges(RoleSkill.Definition definition, int count) {
        SkillState state = getSkillState(definition.id());
        state.cooldown = definition.cooldownTicks();
        if (state.maxCharges == -1 && definition.maxCharges() > 0) {
            state.maxCharges = definition.maxCharges();
            state.charges = definition.maxCharges();
        }
        state.charges += count;
        if (state.charges > state.maxCharges) {
            state.charges = state.maxCharges;
        }
        state.castCount++;
        castingSkill = definition.continuous() ? definition.id() : null;
        if (!definition.noCastCCA()) {
            cooldown = state.cooldown;
            charges = state.charges;
            maxCharges = state.maxCharges;
        }
        sync();
    }

    public void markSkillUsed(RoleSkill.Definition definition) {
        SkillState state = getSkillState(definition.id());
        if (definition.cooldownTicks() > 0) {
            state.cooldown = definition.cooldownTicks();
        }
        if (state.maxCharges == -1 && definition.maxCharges() > 0) {
            state.maxCharges = definition.maxCharges();
            state.charges = definition.maxCharges();
        }
        if (state.charges > 0) {
            state.charges--;
        }
        state.castCount++;
        castingSkill = definition.continuous() ? definition.id() : null;
        if (!definition.noCastCCA()) {
            cooldown = state.cooldown;
            charges = state.charges;
            maxCharges = state.maxCharges;
        }
        sync();
    }

    public void startContinuous(RoleSkill.Definition definition) {
        castingSkill = definition.id();
        lastHoldTick = Long.MIN_VALUE;
    }

    public int getCastCount(ResourceLocation skillId) {
        return getSkillState(skillId).castCount;
    }

    public void setSkillCooldown(ResourceLocation skillId, int ticks) {
        getSkillState(skillId).cooldown = Math.max(0, ticks);
        sync();
    }

    public boolean shouldRunHold(ResourceLocation skillId, int intervalTicks) {
        if (!skillId.equals(castingSkill)) {
            return false;
        }
        long now = player.level().getGameTime();
        if (lastHoldTick != Long.MIN_VALUE && now - lastHoldTick < intervalTicks) {
            return false;
        }
        lastHoldTick = now;
        return true;
    }

    public void stopCasting(ResourceLocation skillId) {
        if (skillId.equals(castingSkill)) {
            castingSkill = null;
            lastHoldTick = Long.MIN_VALUE;
            sync();
        }
    }

    public SkillState getSelectedSkillState(List<RoleSkill.Definition> definitions) {
        if (definitions.isEmpty()) {
            return null;
        }
        if (selectedSkill >= definitions.size()) {
            selectedSkill = selectedSkill % definitions.size();
        }
        var definition = definitions.get(selectedSkill);
        if (definition.noCastCCA()) {
            return null;
        }
        SkillState state = getSkillState(definition.id());
        return state;
    }

    private void mirrorSelectedSkill(List<RoleSkill.Definition> definitions) {
        if (definitions.isEmpty()) {
            return;
        }
        if (selectedSkill >= definitions.size()) {
            selectedSkill = selectedSkill % definitions.size();
        }
        var definition = definitions.get(selectedSkill);
        if (definition.noCastCCA()) {
            return;
        }
        SkillState state = getSkillState(definition.id());

        cooldown = state.cooldown;
        charges = state.charges;
        maxCharges = state.maxCharges;
    }

    /**
     * 重置所有技能冷却（包括统一冷却和独立技能状态冷却）
     * 用于外部（如疫使时刻触发时）立即刷新冷却
     */
    public void resetAllCooldowns() {
        this.cooldown = 0;
        for (SkillState state : skillStates.values()) {
            state.cooldown = 0;
        }
        this.sync();
    }

    /**
     * 减少全部技能冷却（统一冷却 + 各技能独立冷却），最低减到 0。
     *
     * @param ticks 减少多少 tick（20 tick = 1 秒）
     */
    public void reduceCooldowns(int ticks) {
        if (ticks <= 0) {
            return;
        }
        this.cooldown = Math.max(0, this.cooldown - ticks);
        for (SkillState state : this.skillStates.values()) {
            state.cooldown = Math.max(0, state.cooldown - ticks);
        }
        this.sync();
    }

    /**
     * 按百分比增加全部技能冷却（含角色所有技能的最大冷却比例加成与当前已有冷却）。
     *
     * @param percent    增加比例（如 0.40 表示 +40%）
     * @param roleSkills 该角色当前注册的统一技能定义列表（可为空）
     */
    public void increaseAllCooldownsByPercent(double percent, @Nullable List<RoleSkill.Definition> roleSkills) {
        if (percent <= 0.0D) {
            return;
        }
        Set<ResourceLocation> updatedIds = new HashSet<>();
        if (roleSkills != null) {
            for (RoleSkill.Definition def : roleSkills) {
                if (def.cooldownTicks() > 0) {
                    SkillState state = getSkillState(def.id());
                    int add = Math.max(1, (int) Math.round(def.cooldownTicks() * percent));
                    state.cooldown += add;
                    updatedIds.add(def.id());
                }
            }
        }
        for (Map.Entry<ResourceLocation, SkillState> entry : this.skillStates.entrySet()) {
            if (updatedIds.contains(entry.getKey())) {
                continue;
            }
            SkillState state = entry.getValue();
            if (state.cooldown > 0) {
                state.cooldown += Math.max(1, (int) Math.round(state.cooldown * percent));
            }
        }
        if (roleSkills != null && !roleSkills.isEmpty()) {
            mirrorSelectedSkill(roleSkills);
        } else if (this.cooldown > 0) {
            this.cooldown += Math.max(1, (int) Math.round(this.cooldown * percent));
        }
        this.sync();
    }

    /**
     * 获取冷却时间（秒）
     */
    public float getCooldownSeconds() {
        return cooldown / 20.0f;
    }

    /**
     * 同步到客户端
     */
    public void sync() {
        ModComponents.ABILITY.sync(this.player);
    }

    // ==================== Tick 处理 ====================

    @Override
    public void serverTick() {
        if (!io.wifi.starrailexpress.event.GameplayExtensionEvents.ALLOW_ABILITY_TICK.invoker().allow(player)) return;
        boolean unifiedStateChanged = false;
        boolean shouldSync = false;
        if (this.cooldown > 0) {
            this.cooldown--;

            if (this.cooldown % 400 == 0 || this.cooldown == 0) {
                shouldSync = true;
            }
        }
        if (this.duration > 0) {
            this.duration--;

            if (this.duration % 400 == 0 || this.duration == 0) {
                shouldSync = true;
            }
        }
        if (!skillStates.isEmpty()) {
            boolean hasZeroCooldown = false;
            for (SkillState state : skillStates.values()) {
                if (state.cooldown > 0) {
                    state.cooldown--;
                    unifiedStateChanged = true;
                    if (state.cooldown == 0) {
                        hasZeroCooldown = true;
                    }
                }
            }
            var role = SREGameWorldComponent.KEY.get(player.level()).getRole(player);
            List<RoleSkill.Definition> definitions = RoleSkill.getDefinitions(role);
            mirrorSelectedSkill(definitions);
            if (unifiedStateChanged && (player.level().getGameTime() % 400 == 0 || hasZeroCooldown)) {
                shouldSync = true;
            }
        }
        if (player instanceof ServerPlayer serverPlayer) {
            var gameWorldComponent = SREGameWorldComponent.KEY.get(player.level());
            if (gameWorldComponent.isRunning()) {
                RoleMethodDispatcher.callServerTick(serverPlayer, gameWorldComponent);
            }
            var worldModifierComponent = WorldModifierComponent.KEY.get(player.level());
            var modifiers = worldModifierComponent.getModifiers(player);
            for (SREModifier mo : modifiers) {
                mo.serverGameTickEvent(serverPlayer);
            }
            var role = SREGameWorldComponent.KEY.get(player.level()).getRole(player);
            RolePassive.tick(serverPlayer, role);
        }
        if (shouldSync) {
            sync();
        }
    }

    @Override
    public void clientTick() {
        if (!io.wifi.starrailexpress.event.GameplayExtensionEvents.ALLOW_ABILITY_TICK.invoker().allow(player)) return;
        if (this.cooldown > 1)
            this.cooldown--;
        if (this.duration > 1) {
            this.duration--;
        }
        for (SkillState state : skillStates.values()) {
            if (state.cooldown > 1) {
                state.cooldown--;
            }
        }
        var role = SREGameWorldComponent.KEY.get(player.level()).getRole(player);
        List<RoleSkill.Definition> definitions = RoleSkill.getDefinitions(role);
        if (!definitions.isEmpty()) {
            mirrorSelectedSkill(definitions);
        }

        if (SREGameWorldComponent.KEY.get(this.player.level()).isRunning()) {
            io.wifi.starrailexpress.api.RoleMethodDispatcher.callClientTick(this.player);
            var modifiers = WorldModifierComponent.KEY.get(this.player.level()).getModifiers(this.player);
            for (var mo : modifiers) {
                mo.clientGameTickEvent(player);
            }
        }
    }

    // ==================== NBT 序列化 ====================

    @Override
    public void writeToNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
    }

    @Override
    public void readFromNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
    }

    @Override
    public void writeToSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
        if (targetUUID != null) {
            tag.putUUID("targetUUID", targetUUID);
        }
        if (duration > 0) {
            tag.putInt("duration", duration);
        }
        tag.putInt("cooldown", this.cooldown);
        tag.putInt("charges", this.charges);
        tag.putInt("maxCharges", this.maxCharges);
        tag.putInt("status", this.status);
        tag.putInt("selectedSkill", this.selectedSkill);
        if (this.castingSkill != null) {
            tag.putString("castingSkill", this.castingSkill.toString());
        }
        CompoundTag statesTag = new CompoundTag();
        for (Map.Entry<ResourceLocation, SkillState> entry : skillStates.entrySet()) {
            CompoundTag stateTag = new CompoundTag();
            stateTag.putInt("cooldown", entry.getValue().cooldown);
            stateTag.putInt("charges", entry.getValue().charges);
            stateTag.putInt("maxCharges", entry.getValue().maxCharges);
            stateTag.putInt("castCount", entry.getValue().castCount);
            statesTag.put(entry.getKey().toString(), stateTag);
        }
        tag.put("skillStates", statesTag);
    }

    @Override
    public void readFromSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
        if (tag.hasUUID("targetUUID")) {
            targetUUID = tag.getUUID("targetUUID");
        }
        this.duration = tag.contains("duration") ? tag.getInt("duration") : 0;
        this.cooldown = tag.contains("cooldown") ? tag.getInt("cooldown") : 0;
        this.charges = tag.contains("charges") ? tag.getInt("charges") : -1;
        this.maxCharges = tag.contains("maxCharges") ? tag.getInt("maxCharges") : -1;
        this.status = tag.contains("status") ? tag.getInt("status") : -1;
        this.selectedSkill = tag.contains("selectedSkill") ? tag.getInt("selectedSkill") : 0;
        this.castingSkill = tag.contains("castingSkill")
                ? ResourceLocation.tryParse(tag.getString("castingSkill"))
                : null;
        this.skillStates.clear();
        if (tag.contains("skillStates")) {
            CompoundTag statesTag = tag.getCompound("skillStates");
            for (String key : statesTag.getAllKeys()) {
                ResourceLocation id = ResourceLocation.tryParse(key);
                if (id == null) {
                    continue;
                }
                CompoundTag stateTag = statesTag.getCompound(key);
                SkillState state = new SkillState();
                state.cooldown = stateTag.getInt("cooldown");
                state.charges = stateTag.contains("charges") ? stateTag.getInt("charges") : -1;
                state.maxCharges = stateTag.contains("maxCharges") ? stateTag.getInt("maxCharges") : -1;
                state.castCount = stateTag.getInt("castCount");
                this.skillStates.put(id, state);
            }
        }
    }

    public String getCooldownStr() {
        return String.format("%.1f", getCooldownSeconds());
    }

    public void clearTarget() {
        this.targetUUID = null;
        sync();
    }

    public void setTarget(Player target) {
        if (target != null)
            this.targetUUID = target.getUUID();
        else
            this.targetUUID = null;
        sync();
    }

    public void setTarget(UUID target) {
        this.targetUUID = target;
        sync();
    }

    public void setExited(boolean b) {
        this.exited = b;
    }
}
