package io.wifi.starrailexpress.customrole;

import io.wifi.starrailexpress.api.data.RoleData;
import io.wifi.starrailexpress.cca.SREAbilityPlayerComponent;
import io.wifi.starrailexpress.cca.SREArmorPlayerComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerMinigameTaskComponent;
import io.wifi.starrailexpress.cca.SREPlayerMoodComponent;
import io.wifi.starrailexpress.cca.SREPlayerPsychoComponent;
import io.wifi.starrailexpress.cca.SREPlayerShopComponent;
import io.wifi.starrailexpress.customgui.CustomGuiManager;
import io.wifi.starrailexpress.customrole.CustomNormalRoleState.Progress;
import io.wifi.starrailexpress.customrole.CustomRoleData.Conditions;
import io.wifi.starrailexpress.customrole.CustomRoleData.EventModuleData;
import io.wifi.starrailexpress.customrole.CustomRoleData.Rewards;
import io.wifi.starrailexpress.customrole.CustomRoleData.SkillData;
import io.wifi.starrailexpress.customrole.CustomRoleData.Trigger;
import io.wifi.starrailexpress.game.GameUtils;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.agmas.noellesroles.game.roles.killer.dream.DreamHealthComponent;

import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/** 在原职业回调中分派事件，不为模块注册全局监听。 */
public final class CustomRoleModules {
    static final int MAX_MODULES = 64;
    private static final Pattern ID = Pattern.compile("[a-z0-9_.-]+:[a-z0-9_./-]+");
    private static final Pattern CUSTOM_ITEM_ID = Pattern.compile("[A-Za-z0-9_./+-]+");
    private static final Pattern TAG = Pattern.compile("[A-Za-z0-9_.+-]{1,64}");

    private CustomRoleModules() {}

    /** sanitize 后调用。不能把非法条件或消耗清成空值，否则会意外放行。 */
    public static String validate(CustomRoleData data) {
        if (data.eventModules.size() > MAX_MODULES) return "事件模块不能超过 64 个";
        for (int i = 0; i < data.eventModules.size(); i++) {
            EventModuleData m = data.eventModules.get(i);
            String where = "事件模块 " + (i + 1) + "：";
            try {
                Trigger.valueOf(m.event);
            } catch (IllegalArgumentException e) {
                return where + "未知事件 " + m.event;
            }
            String error = validateFields(m.conditions, m.rewards, m.functionId);
            if (error != null) return where + error;
        }
        String error = validateFields(data.abilityConditions, data.abilityRewards, data.abilityOpenGui, data.abilityCostItem);
        if (error != null) return "单技能：" + error;
        for (int i = 0; i < data.skillModules.size(); i++) {
            SkillData s = data.skillModules.get(i);
            error = validateFields(s.conditions, s.rewards, s.openGui, s.costItem);
            if (error != null) return "技能 " + (i + 1) + "：" + error;
        }
        if (data.enableAbility) {
            for (SkillData s : data.getEffectiveSkills()) {
                if (!s.requireTarget && (s.conditions.requireSight || !s.conditions.targetRole.isEmpty() || s.rewards.toTarget)) {
                    return "技能「" + s.name + "」需要开启选取目标";
                }
            }
        }
        return null;
    }

    private static String validateFields(Conditions c, Rewards r, String... extraIds) {
        for (String id : extraIds) if (!validId(id)) return "资源 ID 应为 namespace:path：" + id;
        for (String id : new String[]{c.heldItem, c.effectId, r.itemId, r.effectId, r.removeEffectId}) {
            if (!validId(id)) return "资源 ID 应为 namespace:path：" + id;
        }
        if (!c.usedItemId.isEmpty() && !CUSTOM_ITEM_ID.matcher(c.usedItemId).matches())
            return "使用物品 ID 应为不带命名空间的自定义物品编号：" + c.usedItemId;
        for (String tag : new String[]{c.requireTag, c.forbidTag, r.addTag, r.removeTag}) {
            if (!tag.isEmpty() && !TAG.matcher(tag).matches()) return "实体标签最多 64 位，只能含英文、数字及 _ . + -";
        }
        if (!c.requireTag.isEmpty() && c.requireTag.equals(c.forbidTag)) return "必需标签与禁止标签不能相同";
        if (!c.targetRole.isEmpty() && !validId(c.targetRole.contains(":") ? c.targetRole : "customrole:" + c.targetRole))
            return "目标职业 ID 非法";
        if (c.maxMood >= 0 && c.minMood > c.maxMood) return "最低心情不能高于最高心情";
        if (c.maxNearby >= 0 && c.minNearby > c.maxNearby) return "附近最少人数不能大于最多人数";
        if ((r.timedArmor > 0) != (r.timedArmorSeconds > 0)) return "临时护盾需要同时设置层数和秒数";
        return null;
    }

    private static boolean validId(String id) {
        return id.isEmpty() || ID.matcher(id).matches();
    }

    static boolean listens(CustomRoleData data, Trigger event) {
        for (EventModuleData m : data.eventModules) {
            if (event.name().equals(m.event) && m.active()) return true;
        }
        return false;
    }

    /** 在服务端成功使用自定义物品后调用一次，传入不带命名空间的物品编号。 */
    public static void onItemUse(ServerPlayer player, String itemId) {
        if (player == null || itemId == null || !CUSTOM_ITEM_ID.matcher(itemId).matches()) return;
        var role = SREGameWorldComponent.KEY.get(player.level()).getRole(player);
        if (!(role instanceof CustomNormalRole)) return;
        CustomRoleData data = CustomRoleLoader.getCustomRoleData(role.identifier().getPath());
        if (data != null) fire(data, Trigger.ITEM_USE, player, null, itemId);
    }

    static void fire(CustomRoleData data, Trigger event, ServerPlayer player, Player other, String detail) {
        if (data.eventModules.isEmpty()) return;
        long now = player.level().getGameTime();
        ServerPlayer target = other instanceof ServerPlayer sp ? sp : null;
        String skill = event == Trigger.SKILL_CAST && detail != null ? detail : "";
        String task = event == Trigger.TASK_FINISH && detail != null ? detail : "";
        String item = event == Trigger.ITEM_USE && detail != null ? detail : "";
        CustomNormalRoleState state = null;
        boolean dirty = false;
        for (int i = 0; i < data.eventModules.size(); i++) {
            EventModuleData m = data.eventModules.get(i);
            if (!event.name().equals(m.event) || !m.active()) continue;
            if (event == Trigger.TICK && (now % m.intervalTicks != 0 || !GameUtils.isPlayerAliveAndSurvival(player))) continue;
            if (state == null) state = RoleData.getNullable(CustomNormalRoleState.class, player);
            if (state == null) return;
            Progress old = state.eventProgress.getOrDefault(i, Progress.EMPTY);
            if (!old.available(m, now) || state.executingEvents.contains(i)
                    || !matches(m.conditions, m.rewards, player, target, task, skill, item)) continue;
            boolean success = old.count() + 1 >= m.every && (m.chance == 10000 || player.getRandom().nextInt(10000) < m.chance);
            Progress next = old.advance(m, now, success);
            if (!next.equals(old)) {
                state.eventProgress.put(i, next);
                dirty = true;
            }
            if (!success) continue;
            state.executingEvents.add(i);
            try {
                reward(m.rewards, player, target, data.initialArmorBartenderVisible);
                if (!m.commands.isEmpty() || !m.functionId.isEmpty()) {
                    CustomNormalRole.runCommandsAndFunction(m.commands, m.functionId, player, Map.of(
                            "<event>", event.name(), "<target>", target == null ? "" : target.getGameProfile().getName(),
                            "<task>", task, "<skill>", skill, "<item>", item));
                }
            } finally {
                state.executingEvents.remove(i);
            }
        }
        if (dirty && state != null) state.sync();
    }

    /** 原金币、心情及目标检查通过后，先打开界面；失败不产生消耗。 */
    static boolean prepareCast(SkillData skill, ServerPlayer player, ServerPlayer target) {
        if (!matches(skill.conditions, skill.rewards, player, target, "", skill.name, ""))
            return fail(player, "conditions", "未满足技能条件");
        if (skill.costTokens > 0 && SREPlayerMinigameTaskComponent.KEY.get(player).getTokens() < skill.costTokens)
            return fail(player, "tokens", "游戏币不足");
        ItemStack hand = player.getMainHandItem();
        if (!skill.costItem.isEmpty() && (!holds(hand, skill.costItem) || hand.getCount() < skill.costItemCount))
            return fail(player, "item", "主手物品不符或数量不足");
        if (!skill.openGui.isEmpty() && !CustomGuiManager.open(player, skill.openGui))
            return fail(player, "gui", "无法打开技能界面");
        if (!skill.openGui.isEmpty()) {
            // 旧容器的关闭回调可能影响主手物品或余额。
            if (!skill.costItem.isEmpty() && (hand != player.getMainHandItem() || !holds(hand, skill.costItem)
                    || hand.getCount() < skill.costItemCount)) {
                player.closeContainer();
                return fail(player, "item", "主手物品不符或数量不足");
            }
            if (skill.costTokens > 0 && SREPlayerMinigameTaskComponent.KEY.get(player).getTokens() < skill.costTokens) {
                player.closeContainer();
                return fail(player, "tokens", "游戏币不足");
            }
        }
        if (skill.costTokens > 0) SREPlayerMinigameTaskComponent.KEY.get(player).addTokens(-skill.costTokens);
        if (!skill.costItem.isEmpty()) hand.shrink(skill.costItemCount);
        return true;
    }

    private static boolean fail(ServerPlayer player, String key, String fallback) {
        player.displayClientMessage(Component.translatableWithFallback("sre.custom_role.skill." + key, fallback), true);
        return false;
    }

    private static boolean holds(ItemStack hand, String id) {
        return !hand.isEmpty() && BuiltInRegistries.ITEM.getKey(hand.getItem()).toString().equals(id);
    }

    static boolean matchesContext(Conditions c, String task, String skill, String item, Set<String> tags) {
        return (c.task.isEmpty() || c.task.equals(task)) && (c.skill.isEmpty() || c.skill.equals(skill))
                && (c.usedItemId.isEmpty() || c.usedItemId.equals(item))
                && (c.requireTag.isEmpty() || tags.contains(c.requireTag))
                && (c.forbidTag.isEmpty() || !tags.contains(c.forbidTag));
    }

    private static boolean matches(Conditions c, Rewards r, ServerPlayer p, ServerPlayer target,
            String task, String skill, String item) {
        if (!matchesContext(c, task, skill, item, p.getTags())) return false;
        if (r.toTarget || c.requireSight || !c.targetRole.isEmpty()) {
            if (target == null || target == p || target.level() != p.level()) return false;
            if (r.toTarget && !GameUtils.isPlayerAliveAndSurvival(target)) return false;
            if (c.requireSight && !p.hasLineOfSight(target)) return false;
            if (!c.targetRole.isEmpty()) {
                var role = SREGameWorldComponent.KEY.get(p.level()).getRole(target);
                if (role == null || !CustomNormalRole.roleIdMatches(role, c.targetRole)) return false;
            }
        }
        if (c.requireSneak && !p.isShiftKeyDown() || c.requireSprint && !p.isSprinting()
                || c.requireGround && !p.onGround() || c.requireWater && !p.isInWater()) return false;
        if (!c.heldItem.isEmpty() && !holds(p.getMainHandItem(), c.heldItem)) return false;
        if (c.requirePsycho && !SREPlayerPsychoComponent.KEY.get(p).inPsycho()) return false;
        if (c.minCoins >= 0 && SREPlayerShopComponent.KEY.get(p).balance < c.minCoins) return false;
        if (c.minTokens >= 0 && SREPlayerMinigameTaskComponent.KEY.get(p).getTokens() < c.minTokens) return false;
        if (c.minArmor >= 0 && SREArmorPlayerComponent.KEY.get(p).getAllArmorCount() < c.minArmor) return false;
        if (c.maxVirtualHealth >= 0 && DreamHealthComponent.KEY.get(p).currentHealth() > c.maxVirtualHealth) return false;
        if (c.minMood >= 0 || c.maxMood >= 0) {
            float mood = SREPlayerMoodComponent.KEY.get(p).getMood();
            if ((c.minMood >= 0 && mood < c.minMood) || (c.maxMood >= 0 && mood > c.maxMood)) return false;
        }
        if (!c.effectId.isEmpty() && BuiltInRegistries.MOB_EFFECT.getHolder(ResourceLocation.parse(c.effectId))
                .filter(p::hasEffect).isEmpty()) return false;
        if (c.minNearby >= 0 || c.maxNearby >= 0) {
            int count = 0;
            for (ServerPlayer other : p.serverLevel().players()) {
                if (other != p && p.distanceToSqr(other) <= c.nearbyRadius * c.nearbyRadius
                        && GameUtils.isPlayerAliveAndSurvival(other)) count++;
            }
            if (count < c.minNearby || (c.maxNearby >= 0 && count > c.maxNearby)) return false;
        }
        return true;
    }

    static void reward(Rewards r, ServerPlayer player, ServerPlayer target, boolean visible) {
        ServerPlayer p = r.toTarget ? target : player;
        if (!r.removeTag.isEmpty()) p.removeTag(r.removeTag);
        if (!r.addTag.isEmpty()) p.addTag(r.addTag);
        if (r.coins > 0) {
            var shop = SREPlayerShopComponent.KEY.get(p);
            shop.addToBalance(Math.min(r.coins, Integer.MAX_VALUE - Math.max(0, shop.balance)));
        }
        if (r.tokens > 0) {
            var wallet = SREPlayerMinigameTaskComponent.KEY.get(p);
            wallet.addTokens(Math.min(r.tokens, Integer.MAX_VALUE - Math.max(0, wallet.getTokens())));
        }
        if (r.mood > 0) {
            var mood = SREPlayerMoodComponent.KEY.get(p);
            mood.setMood(mood.getMood() + r.mood);
        }
        if (r.virtualHealth > 0) DreamHealthComponent.KEY.get(p).addHealth(r.virtualHealth);
        if (r.armor > 0) SREArmorPlayerComponent.KEY.get(p).addArmor(r.armor, visible);
        if (r.timedArmor > 0 && r.timedArmorSeconds > 0)
            SREArmorPlayerComponent.KEY.get(p).addTimedArmor(r.timedArmor, r.timedArmorSeconds * 20, true, visible);
        if (r.reduceCooldownSeconds > 0) SREAbilityPlayerComponent.KEY.get(p).reduceCooldowns(r.reduceCooldownSeconds * 20);
        if (r.extinguish) p.clearFire();
        if (!r.removeEffectId.isEmpty()) BuiltInRegistries.MOB_EFFECT.getHolder(ResourceLocation.parse(r.removeEffectId))
                .ifPresent(p::removeEffect);
        if (!r.effectId.isEmpty()) BuiltInRegistries.MOB_EFFECT.getHolder(ResourceLocation.parse(r.effectId))
                .ifPresent(effect -> p.addEffect(new MobEffectInstance(effect, r.effectSeconds * 20, r.amplifier)));
        if (!r.itemId.isEmpty()) {
            ItemStack items = CustomRoleLoader.parseConfiguredItem(r.itemId, r.itemCount);
            while (!items.isEmpty()) {
                ItemStack stack = items.split(items.getMaxStackSize());
                p.getInventory().add(stack);
                if (!stack.isEmpty()) p.drop(stack, false);
            }
        }
        if (!r.message.isEmpty()) p.displayClientMessage(Component.literal(r.message), true);
    }
}
