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

package io.wifi.starrailexpress.customrole;

import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.SREConfig;
import io.wifi.starrailexpress.api.CustomWinnerRoleInterface;
import io.wifi.starrailexpress.api.ExtraEffectRole;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.api.data.RoleData;
import io.wifi.starrailexpress.cca.SREAbilityPlayerComponent;
import io.wifi.starrailexpress.cca.SREArmorPlayerComponent;
import io.wifi.starrailexpress.cca.SREGameRoundEndComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerMoodComponent;
import io.wifi.starrailexpress.cca.SREPlayerPsychoComponent;
import io.wifi.starrailexpress.cca.SREPlayerShopComponent;
import io.wifi.starrailexpress.client.network.CustomRoleClientNetwork;
import io.wifi.starrailexpress.content.entity.PlayerBodyEntity;
import io.wifi.starrailexpress.customitem.CustomItemLoader;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.game.GameUtils.WinStatus;
import io.wifi.starrailexpress.game.ShopContent;
import io.wifi.starrailexpress.index.tag.TMMItemTags;
import io.wifi.starrailexpress.util.ShopEntry;
import io.wifi.starrailexpress.util.TrueFalseResult;
import net.fabricmc.api.EnvType;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.agmas.harpymodloader.component.WorldModifierComponent;
import org.agmas.harpymodloader.modifiers.HMLModifiers;
import org.agmas.harpymodloader.modifiers.SREModifier;
import org.agmas.noellesroles.game.roles.killer.dream.DreamHealthComponent;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Predicate;

/**
 * 支持自定义商店和初始物品的自定义职业基类
 */
public class CustomNormalRole extends ExtraEffectRole implements CustomWinnerRoleInterface {
    private List<ShopEntry> customShop;
    private List<ItemStack> defaultItems = List.of();

    private static final ResourceLocation ATTR_SCALE_ID = SRE.id("custom_role_scale");
    private static final ResourceLocation ATTR_SPEED_ID = SRE.id("custom_role_speed");
    private static final ResourceLocation ATTR_JUMP_ID = SRE.id("custom_role_jump");

    public CustomNormalRole(ResourceLocation id, int color, boolean isInnocent, boolean canUseKiller,
            SRERole.MoodType mood, int maxSprintTime, boolean canSeeTime,
            ArrayList<MobEffectInstance> effects, List<ShopEntry> shop) {
        super(id, color, isInnocent, canUseKiller, mood, maxSprintTime, canSeeTime, effects);
        this.customShop = shop;
    }

    @Override
    public List<ShopEntry> getShopEntries() {
        if (customShop != null) {
            if (customShop.isEmpty()) {
                if (canUseKiller()) {
                    return ShopContent.getDefaultKnifeEntries();
                }
            }
            return customShop;
        }
        return super.getShopEntries();
    }

    @Override
    public List<ItemStack> getDefaultItems() {
        if (defaultItems != null && !defaultItems.isEmpty())
            return defaultItems;
        return super.getDefaultItems();
    }

    public void setCustomShop(List<ShopEntry> shop) {
        this.customShop = shop;
    }

    public void setDefaultItems(List<ItemStack> items) {
        this.defaultItems = items;
    }

    private static String fixNewlines(String text) {
        return text.replace("\\n", "\n");
    }

    @Override
    public Component getName() {
        var id = this.identifier();
        var customData = CustomRoleLoader
                .getCustomRoleData(id.getPath());
        if (customData != null && !customData.displayName.isEmpty()) {
            return Component.literal(customData.displayName);
        }
        if (FabricLoader.getInstance().getEnvironmentType().equals(EnvType.CLIENT)) {
            // 服务端不可用时，回退到客户端网络同步的数据
            customData = CustomRoleClientNetwork
                    .getSyncedRole(id.getPath());
            if (customData != null && !customData.displayName.isEmpty()) {
                return Component.literal(customData.displayName);
            }
        }
        return Component.literal(id.toString());
    }

    @Override
    public Component getDescription() {
        var id = this.identifier();
        var cd = CustomRoleLoader.getCustomRoleData(id.getPath());
        if (cd != null && !cd.description.isEmpty()) {
            return Component.literal(fixNewlines(cd.description));
        }
        if (FabricLoader.getInstance().getEnvironmentType().equals(EnvType.CLIENT)) {
            cd = CustomRoleClientNetwork.getSyncedRole(id.getPath());
            if (cd != null && !cd.description.isEmpty()) {
                return Component.literal(fixNewlines(cd.description));
            }
        }
        return Component.literal(id.toString());

    }

    /** 配置里的简单介绍（未填写时返回空串）。 */
    private String configuredSimpleDescription() {
        var id = this.identifier();
        var cd = CustomRoleLoader.getCustomRoleData(id.getPath());
        if (cd != null && cd.simpleDescription != null && !cd.simpleDescription.isBlank()) {
            return fixNewlines(cd.simpleDescription);
        }
        if (FabricLoader.getInstance().getEnvironmentType().equals(EnvType.CLIENT)) {
            cd = CustomRoleClientNetwork.getSyncedRole(id.getPath());
            if (cd != null && cd.simpleDescription != null && !cd.simpleDescription.isBlank()) {
                return fixNewlines(cd.simpleDescription);
            }
        }
        return "";
    }

    /**
     * 简单介绍：填写了「简单介绍」就用它，没填则自动回退到「详细介绍」。
     */
    @Override
    public Component getSimpleDescription() {
        String simple = configuredSimpleDescription();
        if (!simple.isBlank()) {
            return Component.literal(simple);
        }
        return getDescription();
    }

    @Override
    public boolean hasSimpleDescription() {
        return true;
    }

    public String getRawStory() {
        var id = this.identifier();
        var cd = CustomRoleLoader.getCustomRoleData(id.getPath());
        if (cd != null && cd.story != null && !cd.story.isBlank()) {
            return fixNewlines(cd.story);
        }
        if (FabricLoader.getInstance().getEnvironmentType().equals(EnvType.CLIENT)) {
            cd = CustomRoleClientNetwork.getSyncedRole(id.getPath());
            if (cd != null && cd.story != null && !cd.story.isBlank()) {
                return fixNewlines(cd.story);
            }
        }
        return "";
    }

    public boolean hasStory() {
        return !getRawStory().isBlank();
    }

    @Override
    public Component getGoal() {
        var cd = CustomRoleLoader.getCustomRoleData(this.identifier().getPath());
        if (cd != null && !cd.goals.isEmpty())
            return Component.literal(cd.goals);
        return super.getGoal();
    }

    @Override
    public void onInit(MinecraftServer server, ServerPlayer player) {
        super.onInit(server, player);
        CustomRoleData cd = CustomRoleLoader.getCustomRoleData(this.identifier().getPath());
        if (cd == null) {
            return;
        }
        applyMultiplier(player, Attributes.SCALE, ATTR_SCALE_ID, cd.playerScale, 0.4D, 2.5D);
        applyMultiplier(player, Attributes.MOVEMENT_SPEED, ATTR_SPEED_ID, cd.movementSpeedMultiplier, 0.2D, 3.0D);
        applyMultiplier(player, Attributes.JUMP_STRENGTH, ATTR_JUMP_ID, cd.jumpStrengthMultiplier, 0.2D, 3.0D);
        if (cd.bonusVirtualMaxHealth > 0) {
            DreamHealthComponent dh = DreamHealthComponent.KEY.get(player);
            dh.setBonusMaxHealth(Math.min(200, cd.bonusVirtualMaxHealth));
            dh.setHealth(dh.effectiveMaxHealth());
        }
        CustomNormalRoleState state = RoleData.getNullable(CustomNormalRoleState.class, player);
        if (state != null) {
            state.skillUses.clear();
            state.activeToggles.clear();
            state.eventProgress.clear();
            state.lastRightClickTick = Long.MIN_VALUE;
            state.lastLeftClickTick = Long.MIN_VALUE;
            state.remainingDeathSaves = Math.max(0, cd.preventDeathCharges);
            state.sync();
        }
        if (cd.initialArmor > 0 || (cd.initialTimedArmor > 0 && cd.initialTimedArmorSeconds > 0)) {
            SREArmorPlayerComponent armor = SREArmorPlayerComponent.KEY.get(player);
            if (cd.initialArmor > 0) {
                armor.addArmor(Math.min(20, cd.initialArmor), cd.initialArmorBartenderVisible);
            }
            if (cd.initialTimedArmor > 0 && cd.initialTimedArmorSeconds > 0) {
                armor.addTimedArmor(Math.min(20, cd.initialTimedArmor),
                        cd.initialTimedArmorSeconds * 20, true, cd.initialArmorBartenderVisible);
            }
        }
        if (cd.initialCoinCount >= 0) {
            SREPlayerShopComponent.KEY.get(player).setBalance(cd.initialCoinCount);
        }
        CustomRoleModules.fire(cd, CustomRoleData.Trigger.START, player, null, null);
        runCommandsAndFunction(cd.onStartCommands, cd.onStartFunction, player, Map.of());
    }

    @Override
    public void onRemove(ServerPlayer player) {
        super.onRemove(player);
        removeModifier(player, Attributes.SCALE, ATTR_SCALE_ID);
        removeModifier(player, Attributes.MOVEMENT_SPEED, ATTR_SPEED_ID);
        removeModifier(player, Attributes.JUMP_STRENGTH, ATTR_JUMP_ID);
        CustomRoleData cd = CustomRoleLoader.getCustomRoleData(this.identifier().getPath());
        if (cd != null && cd.bonusVirtualMaxHealth > 0) {
            DreamHealthComponent dh = DreamHealthComponent.KEY.get(player);
            if (dh.bonusMaxHealth > 0) {
                dh.setBonusMaxHealth(0);
                dh.setHealth(dh.effectiveMaxHealth());
            }
        }
    }

    @Override
    public void serverTick(ServerPlayer player) {
        super.serverTick(player);
        CustomRoleData cd = CustomRoleLoader.getCustomRoleData(this.identifier().getPath());
        if (cd != null) CustomRoleModules.fire(cd, CustomRoleData.Trigger.TICK, player, null, null);
        if (cd != null && cd.passiveTickInterval > 0
                && ((cd.passiveTickCommands != null && !cd.passiveTickCommands.isEmpty())
                        || (cd.passiveTickFunction != null && !cd.passiveTickFunction.isBlank()))) {
            if (GameUtils.isPlayerAliveAndSurvival(player) && player.level().getGameTime() % cd.passiveTickInterval == 0L) {
                runCommandsAndFunction(cd.passiveTickCommands, cd.passiveTickFunction, player, Map.of());
            }
        }
    }

    @Override
    public void onKill(Player victim, boolean spawnBody, @Nullable Player killer, ResourceLocation deathReason) {
        super.onKill(victim, spawnBody, killer, deathReason);
        if (!(killer instanceof ServerPlayer sp)) {
            return;
        }
        CustomRoleData cd = CustomRoleLoader.getCustomRoleData(this.identifier().getPath());
        if (cd == null) {
            return;
        }
        if (cd.killHealMood != 0.0F) {
            SREPlayerMoodComponent mood = SREPlayerMoodComponent.KEY.get(sp);
            mood.setMood(mood.getMood() + cd.killHealMood);
        }
        if (cd.killResetSkillCooldown) {
            SREAbilityPlayerComponent.KEY.get(sp).resetAllCooldowns();
        } else if (cd.killReduceCooldownSeconds > 0) {
            SREAbilityPlayerComponent.KEY.get(sp).reduceCooldowns(cd.killReduceCooldownSeconds * 20);
        }
        CustomRoleModules.fire(cd, CustomRoleData.Trigger.KILL, sp, victim, null);
        String victimName = victim != null ? victim.getGameProfile().getName() : "";
        runCommandsAndFunction(cd.onKillCommands, cd.onKillFunction, sp, Map.of("<victim>", victimName));
    }

    @Override
    public boolean allowDeath(Player victim, @Nullable Player killer, ResourceLocation deathReason, boolean spawnBody) {
        if (deathReason != null && deathReason.equals(GameConstants.DeathReasons.FELL_OUT_OF_TRAIN)) {
            return super.allowDeath(victim, killer, deathReason, spawnBody);
        }
        if (victim instanceof ServerPlayer sp) {
            CustomRoleData cd = CustomRoleLoader.getCustomRoleData(this.identifier().getPath());
            if (cd != null && cd.preventDeathCharges > 0) {
                CustomNormalRoleState state = RoleData.getNullable(CustomNormalRoleState.class, sp);
                int remaining = state != null ? state.remainingDeathSaves : cd.preventDeathCharges;
                if (remaining < 0) {
                    remaining = cd.preventDeathCharges;
                }
                if (remaining > 0) {
                    if (state != null) {
                        state.remainingDeathSaves = remaining - 1;
                        state.sync();
                    }
                    if (cd.preventDeathTimedArmorSeconds > 0) {
                        SREArmorPlayerComponent.KEY.get(sp).addTimedArmor(
                                1, cd.preventDeathTimedArmorSeconds * 20, true, cd.initialArmorBartenderVisible);
                    }
                    if (cd.preventDeathSound != null && !cd.preventDeathSound.isBlank()) {
                        ResourceLocation soundRl = ResourceLocation.tryParse(cd.preventDeathSound.trim());
                        if (soundRl != null) {
                            BuiltInRegistries.SOUND_EVENT.getOptional(soundRl).ifPresent(se ->
                                    sp.serverLevel().playSound(null, sp.getX(), sp.getY(), sp.getZ(),
                                            se, SoundSource.PLAYERS, 1.0F, 1.0F));
                        }
                    }
                    CustomRoleModules.fire(cd, CustomRoleData.Trigger.DEATH_PREVENTED, sp, killer, null);
                    String killerName = killer != null ? killer.getGameProfile().getName() : "";
                    runCommandsAndFunction(cd.onDeathPreventedCommands, cd.onDeathPreventedFunction,
                            sp, Map.of("<killer>", killerName));
                    return false;
                }
            }
        }
        return super.allowDeath(victim, killer, deathReason, spawnBody);
    }

    @Override
    public void onDeath(Player victim, boolean spawnBody, @Nullable Player killer, ResourceLocation deathReason,
            boolean forceDeath) {
        super.onDeath(victim, spawnBody, killer, deathReason, forceDeath);
        if (victim instanceof ServerPlayer sp) {
            CustomRoleData cd = CustomRoleLoader.getCustomRoleData(this.identifier().getPath());
            if (cd != null) {
                CustomRoleModules.fire(cd, CustomRoleData.Trigger.DEATH, sp, killer, null);
                String killerName = killer != null ? killer.getGameProfile().getName() : "";
                runCommandsAndFunction(cd.onDeathCommands, cd.onDeathFunction, sp, Map.of("<killer>", killerName));
            }
        }
    }

    @Override
    public void onDeathWithBody(Player victim, boolean spawnBody, @Nullable Player killer, ResourceLocation deathReason,
            PlayerBodyEntity body) {
        super.onDeathWithBody(victim, spawnBody, killer, deathReason, body);
        CustomRoleData cd = CustomRoleLoader.getCustomRoleData(this.identifier().getPath());
        if (cd != null && cd.vaporizeOwnBodyOnDeath && body != null && !body.level().isClientSide()) {
            body.discard();
        }
    }

    @Override
    public void onPsychoStart(Player player, SREPlayerPsychoComponent psychoComponent) {
        super.onPsychoStart(player, psychoComponent);
        if (player instanceof ServerPlayer sp) {
            CustomRoleData cd = CustomRoleLoader.getCustomRoleData(this.identifier().getPath());
            if (cd != null) {
                CustomRoleModules.fire(cd, CustomRoleData.Trigger.PSYCHO_START, sp, null, null);
                runCommandsAndFunction(cd.onPsychoStartCommands, cd.onPsychoStartFunction, sp, Map.of());
            }
        }
    }

    @Override
    public void onPsychoOver(Player player, SREPlayerPsychoComponent psychoComponent) {
        super.onPsychoOver(player, psychoComponent);
        if (player instanceof ServerPlayer sp) {
            CustomRoleData cd = CustomRoleLoader.getCustomRoleData(this.identifier().getPath());
            if (cd != null) {
                CustomRoleModules.fire(cd, CustomRoleData.Trigger.PSYCHO_OVER, sp, null, null);
                runCommandsAndFunction(cd.onPsychoOverCommands, cd.onPsychoOverFunction, sp, Map.of());
            }
        }
    }

    @Override
    public boolean onUseGun(Player player) {
        CustomRoleData cd = CustomRoleLoader.getCustomRoleData(this.identifier().getPath());
        if (cd != null && cd.canUseGun != null) {
            return cd.canUseGun;
        }
        return super.onUseGun(player);
    }

    @Override
    public boolean onUseDerringer(Player player) {
        CustomRoleData cd = CustomRoleLoader.getCustomRoleData(this.identifier().getPath());
        if (cd != null && cd.canUseDerringer != null) {
            return cd.canUseDerringer;
        }
        return super.onUseDerringer(player);
    }

    @Override
    public boolean onUseKnife(Player player) {
        CustomRoleData cd = CustomRoleLoader.getCustomRoleData(this.identifier().getPath());
        if (cd != null && cd.canUseKnife != null) {
            return cd.canUseKnife;
        }
        return super.onUseKnife(player);
    }

    @Override
    public boolean onGunHit(Player killer, Player victim) {
        if (killer instanceof ServerPlayer sp) {
            CustomRoleData cd = CustomRoleLoader.getCustomRoleData(this.identifier().getPath());
            if (cd != null) {
                String victimName = victim != null ? victim.getGameProfile().getName() : "";
                runCommandsAndFunction(cd.onGunHitCommands, cd.onGunHitFunction,
                        sp, Map.of("<victim>", victimName, "<target>", victimName));
            }
        }
        return super.onGunHit(killer, victim);
    }

    @Override
    public boolean onUseKnifeHit(Player player, Player target) {
        if (player instanceof ServerPlayer sp) {
            CustomRoleData cd = CustomRoleLoader.getCustomRoleData(this.identifier().getPath());
            if (cd != null) {
                String targetName = target != null ? target.getGameProfile().getName() : "";
                runCommandsAndFunction(cd.onKnifeHitCommands, cd.onKnifeHitFunction,
                        sp, Map.of("<victim>", targetName, "<target>", targetName));
            }
        }
        return super.onUseKnifeHit(player, target);
    }

    @Override
    public TrueFalseResult onPickUpItem(Player player, ItemStack stack) {
        CustomRoleData cd = CustomRoleLoader.getCustomRoleData(this.identifier().getPath());
        if (cd != null && stack != null && !stack.isEmpty()) {
            boolean hasBlacklist = cd.pickupBlacklistItems != null && !cd.pickupBlacklistItems.isEmpty();
            if (hasBlacklist && matchesAnyItemSpec(stack, cd.pickupBlacklistItems)) {
                return TrueFalseResult.FALSE;
            }
            // 可拾取左轮分支：自身物品栏持有指定物品时，禁止拾取枪械（左轮）
            if (stack.is(TMMItemTags.GUNS)
                    && cd.revolverPickupBlockItems != null && !cd.revolverPickupBlockItems.isEmpty()
                    && inventoryContainsAnyItemSpec(player, cd.revolverPickupBlockItems)) {
                return TrueFalseResult.FALSE;
            }
            if (cd.pickupWhitelistOnly) {
                return matchesAnyItemSpec(stack, cd.pickupWhitelistItems)
                        ? TrueFalseResult.TRUE : TrueFalseResult.FALSE;
            }
        }
        return super.onPickUpItem(player, stack);
    }

    @Override
    public void onFinishQuest(Player player, String quest) {
        super.onFinishQuest(player, quest);
        if (player instanceof ServerPlayer sp) {
            CustomRoleData cd = CustomRoleLoader.getCustomRoleData(this.identifier().getPath());
            if (cd != null) {
                CustomRoleModules.fire(cd, CustomRoleData.Trigger.TASK_FINISH, sp, null, quest);
                runCommandsAndFunction(cd.onTaskFinishCommands, cd.onTaskFinishFunction,
                        sp, Map.of("<task>", quest == null ? "" : quest));
            }
        }
    }

    @Override
    public InteractionResult rightClickEntity(Player player, Entity victim) {
        if (!(player instanceof ServerPlayer sp) || !(victim instanceof ServerPlayer target) || sp == target) {
            return super.rightClickEntity(player, victim);
        }
        CustomRoleData cd = CustomRoleLoader.getCustomRoleData(this.identifier().getPath());
        boolean hasAction = cd != null && ((cd.rightClickPlayerCommands != null && !cd.rightClickPlayerCommands.isEmpty())
                || (cd.rightClickPlayerFunction != null && !cd.rightClickPlayerFunction.isBlank())
                || CustomRoleModules.listens(cd, CustomRoleData.Trigger.RIGHT_CLICK));
        if (cd == null || !cd.enableRightClickPlayer || !hasAction) {
            return super.rightClickEntity(player, victim);
        }
        if (!GameUtils.isPlayerAliveAndSurvival(sp) || target.isSpectator()) {
            return InteractionResult.PASS;
        }
        double maxRange = Math.max(0.5D, cd.rightClickPlayerMaxRange);
        if (sp.distanceToSqr(target) > maxRange * maxRange) {
            return InteractionResult.PASS;
        }
        CustomNormalRoleState state = RoleData.getNullable(CustomNormalRoleState.class, sp);
        long now = sp.level().getGameTime();
        int cdTicks = Math.max(0, cd.rightClickPlayerCooldownTicks);
        if (state != null && state.lastRightClickTick != Long.MIN_VALUE && now - state.lastRightClickTick < cdTicks) {
            long remSec = Math.max(1L, (cdTicks - (now - state.lastRightClickTick) + 19L) / 20L);
            sp.displayClientMessage(Component.translatable("message.sre.skill.cooldown", String.valueOf(remSec)), true);
            return InteractionResult.FAIL;
        }
        if (state != null) {
            state.lastRightClickTick = now;
            state.sync();
        }
        CustomRoleModules.fire(cd, CustomRoleData.Trigger.RIGHT_CLICK, sp, target, null);
        runCommandsAndFunction(cd.rightClickPlayerCommands, cd.rightClickPlayerFunction,
                sp, Map.of("<target>", target.getGameProfile().getName()));
        return InteractionResult.SUCCESS;
    }

    @Override
    public InteractionResult leftClickEntity(Player player, Entity victim) {
        if (!(player instanceof ServerPlayer sp) || !(victim instanceof ServerPlayer target) || sp == target) {
            return super.leftClickEntity(player, victim);
        }
        CustomRoleData cd = CustomRoleLoader.getCustomRoleData(this.identifier().getPath());
        boolean hasAction = cd != null && ((cd.leftClickPlayerCommands != null && !cd.leftClickPlayerCommands.isEmpty())
                || (cd.leftClickPlayerFunction != null && !cd.leftClickPlayerFunction.isBlank())
                || CustomRoleModules.listens(cd, CustomRoleData.Trigger.LEFT_CLICK));
        if (cd == null || !cd.enableLeftClickPlayer || !hasAction) {
            return super.leftClickEntity(player, victim);
        }
        if (!GameUtils.isPlayerAliveAndSurvival(sp) || target.isSpectator()) {
            return InteractionResult.PASS;
        }
        CustomNormalRoleState state = RoleData.getNullable(CustomNormalRoleState.class, sp);
        long now = sp.level().getGameTime();
        int cdTicks = Math.max(0, cd.leftClickPlayerCooldownTicks);
        if (state != null && state.lastLeftClickTick != Long.MIN_VALUE && now - state.lastLeftClickTick < cdTicks) {
            return cd.leftClickPlayerCancelAttack ? InteractionResult.CONSUME : InteractionResult.PASS;
        }
        if (state != null) {
            state.lastLeftClickTick = now;
            state.sync();
        }
        CustomRoleModules.fire(cd, CustomRoleData.Trigger.LEFT_CLICK, sp, target, null);
        runCommandsAndFunction(cd.leftClickPlayerCommands, cd.leftClickPlayerFunction,
                sp, Map.of("<target>", target.getGameProfile().getName()));
        return cd.leftClickPlayerCancelAttack ? InteractionResult.CONSUME : InteractionResult.PASS;
    }

    public static void runCommandsAndFunction(List<String> cmds, String fnId,
            ServerPlayer player, Map<String, String> tokens) {
        runCommands(cmds, player, tokens);
        runFunctionMacro(fnId, player, tokens);
    }

    public static void runFunctionMacro(String fnId, ServerPlayer player, Map<String, String> extraTokens) {
        if (fnId == null || fnId.isBlank() || player == null || player.getServer() == null) {
            return;
        }
        ResourceLocation rl = ResourceLocation.tryParse(fnId.trim());
        if (rl == null) {
            return;
        }
        CompoundTag macroTag = new CompoundTag();
        macroTag.putString("player", player.getGameProfile().getName());
        macroTag.putString("uuid", player.getStringUUID());
        SRERole role = SREGameWorldComponent.KEY.get(player.level()).getRole(player);
        macroTag.putString("role", role != null ? role.identifier().toString() : "");
        macroTag.putString("x", String.format(Locale.ROOT, "%.2f", player.getX()));
        macroTag.putString("y", String.format(Locale.ROOT, "%.2f", player.getY()));
        macroTag.putString("z", String.format(Locale.ROOT, "%.2f", player.getZ()));
        if (extraTokens != null) {
            for (Map.Entry<String, String> e : extraTokens.entrySet()) {
                if (e.getKey() == null || e.getValue() == null) continue;
                String key = e.getKey().replace("<", "").replace(">", "").trim();
                if (!key.isEmpty()) {
                    macroTag.putString(key, e.getValue());
                }
            }
        }
        try {
            MinecraftServer server = player.getServer();
            server.getCommands().performPrefixedCommand(
                    server.createCommandSourceStack()
                            .withPermission(SREConfig.instance().customRolePermission)
                            .withSuppressedOutput()
                            .withEntity(player)
                            .withLevel(player.serverLevel())
                            .withPosition(player.position())
                            .withRotation(player.getRotationVector()),
                    "function " + rl + " " + macroTag);
        } catch (Exception e) {
            SRE.LOGGER.warn("[CustomRole] Failed to run mcfunction '{}': {}", rl, e.getMessage());
        }
    }

    private static boolean matchesAnyItemSpec(ItemStack stack, List<String> specs) {
        if (specs == null || specs.isEmpty()) {
            return false;
        }
        String customId = CustomItemLoader.getCustomItemId(stack);
        ResourceLocation itemRl = BuiltInRegistries.ITEM.getKey(stack.getItem());
        String rlStr = itemRl != null ? itemRl.toString() : "";
        String path = itemRl != null ? itemRl.getPath() : "";
        for (String raw : specs) {
            if (raw == null || raw.isBlank()) continue;
            String spec = raw.trim().toLowerCase(Locale.ROOT);
            if (!customId.isEmpty() && (spec.equals(customId) || spec.equals("customitem:" + customId))) {
                return true;
            }
            if (!rlStr.isEmpty() && (spec.equalsIgnoreCase(rlStr) || spec.equalsIgnoreCase(path))) {
                return true;
            }
        }
        return false;
    }

    /** 玩家自身物品栏（含副手）里是否存在匹配任意物品条目的物品。 */
    private static boolean inventoryContainsAnyItemSpec(Player player, List<String> specs) {
        if (player == null || specs == null || specs.isEmpty()) {
            return false;
        }
        var inventory = player.getInventory();
        for (int i = 0; i < inventory.getContainerSize(); i++) {
            ItemStack stack = inventory.getItem(i);
            if (!stack.isEmpty() && matchesAnyItemSpec(stack, specs)) {
                return true;
            }
        }
        ItemStack offhand = player.getOffhandItem();
        return !offhand.isEmpty() && matchesAnyItemSpec(offhand, specs);
    }

    private static void runCommands(List<String> cmds, ServerPlayer player, Map<String, String> tokens) {
        if (cmds == null || cmds.isEmpty()) {
            return;
        }
        for (String cmd : cmds) {
            CustomRoleLoader.executeConfiguredCommand(cmd, player, tokens);
        }
    }

    private static void applyMultiplier(ServerPlayer player, Holder<Attribute> attr, ResourceLocation id,
            double rawVal, double min, double max) {
        AttributeInstance inst = player.getAttribute(attr);
        if (inst == null) {
            return;
        }
        inst.removeModifier(id);
        double clamped = Math.max(min, Math.min(max, rawVal));
        if (Math.abs(clamped - 1.0D) > 0.001D) {
            inst.addTransientModifier(new AttributeModifier(id, clamped - 1.0D, AttributeModifier.Operation.ADD_MULTIPLIED_BASE));
        }
    }

    private static void removeModifier(ServerPlayer player, Holder<Attribute> attr, ResourceLocation id) {
        AttributeInstance inst = player.getAttribute(attr);
        if (inst != null) {
            inst.removeModifier(id);
        }
    }

    // ════════════════════════════════════════════════════════════════
    // 跟随获胜（参考黑白熊 / 雇佣兵 / 骷髅跟随召唤者）
    // 结算时由 SREMurderGameMode.isPlayerTheWinner 自动调用 didPlayerWin。
    // ════════════════════════════════════════════════════════════════

    @Override
    public boolean didPlayerWin(ServerPlayer player, boolean original, WinStatus winStatus) {
        if (winStatus == WinStatus.NONE || winStatus == WinStatus.NOT_MODIFY) {
            return original;
        }
        CustomRoleData cd = CustomRoleLoader.getCustomRoleData(this.identifier().getPath());
        if (cd == null || !cd.enableFollowWin) {
            return original;
        }
        String condition = normalizeOption(cd.followWinCondition, "UNCONDITIONAL");
        String faction = normalizeOption(cd.followWinFaction, "NONE");

        // 跟随条件：存活到最后 —— 结算时必须存活
        if ("SURVIVE_TO_END".equals(condition) && !GameUtils.isPlayerAliveAndSurvival(player)) {
            return false;
        }
        // 含中立的最终结算：任何职业胜利，只要他还活着就算胜利
        if ("FINAL_INCL_NEUTRAL".equals(faction) && !GameUtils.isPlayerAliveAndSurvival(player)) {
            return false;
        }

        ServerLevel level = player.serverLevel();
        SREGameWorldComponent game = SREGameWorldComponent.KEY.get(level);
        SREGameRoundEndComponent roundEnd = SREGameRoundEndComponent.KEY.get(level);

        // 1) 跟随特定职业：填写的职业获胜他就跟随获胜
        if (cd.followWinRoleId != null && !cd.followWinRoleId.isBlank()
                && followedRoleWon(level, game, roundEnd, winStatus, cd.followWinRoleId)) {
            return true;
        }
        // 2) 跟随带特定修饰符的玩家获胜
        if (cd.followWinModifierId != null && !cd.followWinModifierId.isBlank()
                && modifierHolderWon(level, game, roundEnd, winStatus, cd.followWinModifierId)) {
            return true;
        }

        // 3) 跟随阵营（"在该阵营玩家周围"条件：周围 6 格内需有该阵营的存活玩家）
        boolean nearRequired = "NEAR_FACTION".equals(condition);
        switch (faction) {
            case "KILLER_ONLY" -> {
                if (!winStatus.isKillerWin()) {
                    return false;
                }
                return !nearRequired || hasNearbyFactionPlayer(level, game, player, SRERole::isKillerTeam);
            }
            case "INNOCENT_ONLY" -> {
                if (!winStatus.isInnocentWin()) {
                    return false;
                }
                return !nearRequired || hasNearbyFactionPlayer(level, game, player, SRERole::winWithInnocent);
            }
            case "FINAL_EXCL_NEUTRAL" -> {
                if (!(winStatus.isInnocentWin() || winStatus.isKillerWin())) {
                    return false;
                }
                return !nearRequired || hasNearbyFactionPlayer(level, game, player,
                        role -> (winStatus.isInnocentWin() && role.winWithInnocent())
                                || (winStatus.isKillerWin() && role.winWithKiller()));
            }
            case "FINAL_INCL_NEUTRAL" -> {
                // 任何职业胜利即可（存活要求见上方检查）
                return true;
            }
            default -> {
                // 未设置阵营且条件为"在该阵营玩家周围"时，退化为黑白熊行为：跟随最近存活玩家的阵营
                if (nearRequired) {
                    return nearestPlayerWon(level, game, player, winStatus);
                }
                return original;
            }
        }
    }

    /** 跟随特定职业是否获胜。 */
    private static boolean followedRoleWon(ServerLevel level, SREGameWorldComponent game,
            SREGameRoundEndComponent roundEnd, WinStatus winStatus, String roleIdInput) {
        // 内置特殊胜负（赌徒/年兽/记录者/漏网之鱼）：胜负状态本身对应特定职业
        String path = stripNamespace(roleIdInput).toLowerCase(Locale.ROOT);
        if ((winStatus == WinStatus.GAMBLER && path.equals("gambler"))
                || (winStatus == WinStatus.NIAN_SHOU && path.equals("nianshou"))
                || (winStatus == WinStatus.RECORDER && path.equals("recorder"))
                || (winStatus == WinStatus.LOOSE_END && path.equals("loose_end"))) {
            return true;
        }
        // 自定义独立胜利：结算方职业路径匹配（对齐 isPlayerTheWinner 的 CUSTOM 分支）
        if (winStatus == WinStatus.CUSTOM || winStatus == WinStatus.CUSTOM_COMPONENT) {
            if (roundEnd == null) {
                return false;
            }
            if (roundEnd.CustomWinnerID != null && roundEnd.CustomWinnerID.equals(path)) {
                return true;
            }
            return roundEnd.CustomWinnerExtraRoleIds != null
                    && roundEnd.CustomWinnerExtraRoleIds.contains(path);
        }
        // 常规阵营胜利：指定职业随该结果获胜（winWithKiller / winWithInnocent）
        for (ServerPlayer p : level.players()) {
            SRERole role = game.getRole(p);
            if (role == null || !roleIdMatches(role, roleIdInput)) {
                continue;
            }
            if (winStatus.isKillerWin() && role.winWithKiller()) {
                return true;
            }
            if (winStatus.isInnocentWin() && role.winWithInnocent()) {
                return true;
            }
        }
        return false;
    }

    /** 带特定修饰符的玩家是否获胜。 */
    private static boolean modifierHolderWon(ServerLevel level, SREGameWorldComponent game,
            SREGameRoundEndComponent roundEnd, WinStatus winStatus, String modifierIdInput) {
        SREModifier modifier = HMLModifiers.getModifier(resolveId(modifierIdInput));
        if (modifier == null) {
            return false;
        }
        WorldModifierComponent modifiers = WorldModifierComponent.KEY.get(level);
        if (modifiers == null) {
            return false;
        }
        for (ServerPlayer p : level.players()) {
            if (!modifiers.isModifier(p, modifier)) {
                continue;
            }
            // 自定义独立胜利 / 恋人等：获胜玩家在 CustomWinnerPlayers 名单中
            if ((winStatus == WinStatus.CUSTOM || winStatus == WinStatus.CUSTOM_COMPONENT
                    || winStatus == WinStatus.LOVERS)
                    && roundEnd != null && roundEnd.CustomWinnerPlayers != null
                    && roundEnd.CustomWinnerPlayers.contains(p.getUUID())) {
                return true;
            }
            SRERole role = game.getRole(p);
            if (role == null) {
                continue;
            }
            if (winStatus.isKillerWin() && role.winWithKiller()) {
                return true;
            }
            if (winStatus.isInnocentWin() && role.winWithInnocent()) {
                return true;
            }
        }
        return false;
    }

    /** 周围 radius 格内是否存在满足条件的存活玩家（"在该阵营玩家周围"，黑白同款 6 格）。 */
    private static boolean hasNearbyFactionPlayer(ServerLevel level, SREGameWorldComponent game,
            ServerPlayer player, Predicate<SRERole> match) {
        double radiusSq = 6 * 6;
        for (ServerPlayer p : level.players()) {
            if (p.getUUID().equals(player.getUUID()) || !GameUtils.isPlayerAliveAndSurvival(p)) {
                continue;
            }
            if (p.distanceToSqr(player) > radiusSq) {
                continue;
            }
            SRERole role = game.getRole(p);
            if (role != null && match.test(role)) {
                return true;
            }
        }
        return false;
    }

    /** 黑白熊同款：跟随最近存活玩家的阵营获胜。 */
    private static boolean nearestPlayerWon(ServerLevel level, SREGameWorldComponent game,
            ServerPlayer player, WinStatus winStatus) {
        ServerPlayer nearest = null;
        double best = Double.MAX_VALUE;
        for (ServerPlayer p : level.players()) {
            if (p.getUUID().equals(player.getUUID()) || !GameUtils.isPlayerAliveAndSurvival(p)) {
                continue;
            }
            double d = p.distanceToSqr(player);
            if (d < best) {
                best = d;
                nearest = p;
            }
        }
        if (nearest == null) {
            return false;
        }
        SRERole role = game.getRole(nearest);
        if (role == null) {
            return false;
        }
        if (role.isInnocent() && winStatus.isInnocentWin()) {
            return true;
        }
        return role.isKiller() && winStatus.isKillerWin();
    }

    static boolean roleIdMatches(SRERole role, String configuredId) {
        if (configuredId == null) {
            return false;
        }
        String id = configuredId.trim();
        if (id.isEmpty()) {
            return false;
        }
        ResourceLocation actual = role.identifier();
        return id.indexOf(':') >= 0
                ? actual.toString().equalsIgnoreCase(id)
                : actual.getPath().equalsIgnoreCase(id);
    }

    private static String stripNamespace(String id) {
        if (id == null) {
            return "";
        }
        String trimmed = id.trim();
        int idx = trimmed.indexOf(':');
        return idx >= 0 ? trimmed.substring(idx + 1) : trimmed;
    }

    /** 解析 id：优先按 命名空间:路径 解析，无命名空间时回退到 noellesroles 命名空间。 */
    private static ResourceLocation resolveId(String input) {
        String id = input == null ? "" : input.trim();
        if (id.isEmpty()) {
            return null;
        }
        ResourceLocation rl = ResourceLocation.tryParse(id);
        if (rl != null) {
            return rl;
        }
        return ResourceLocation.tryParse("noellesroles:" + id);
    }

    private static String normalizeOption(String value, String def) {
        return value == null || value.isBlank() ? def : value.trim().toUpperCase(Locale.ROOT);
    }
}
