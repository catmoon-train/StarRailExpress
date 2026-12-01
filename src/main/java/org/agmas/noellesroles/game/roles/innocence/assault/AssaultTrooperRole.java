package org.agmas.noellesroles.game.roles.innocence.assault;

import io.wifi.starrailexpress.api.NormalRole;
import io.wifi.starrailexpress.api.RoleSkill;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.api.data.RoleData;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.content.command.StaminaCommand;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.util.PlayerStaminaGetter;
import io.wifi.starrailexpress.util.ShopEntry;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.agmas.noellesroles.init.ModItems;
import org.agmas.noellesroles.role_data.innocence.AssaultTrooperRoleData;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.List;

/**
 * 突击兵（平民阵营）：体力为平民的 1.6 倍，自带扑击手套，可购买钩索与备用扑击手套。
 * 技能「蓄能」先排空体力并记录扣除量，任意时间再次按下技能键恢复等量体力并获得 5 秒速度 I。
 */
public class AssaultTrooperRole extends NormalRole {
    /** 钩索售价。 */
    public static final int GRAPPLE_HOOK_PRICE = 125;
    /** 扑击手套售价。 */
    public static final int POUNCE_GLOVE_PRICE = 100;
    /** 蓄能二次按键的冷却（秒）。 */
    public static final int CHARGE_COOLDOWN_SECONDS = 60;
    /** 速度 I 持续 5 秒。 */
    private static final int SPEED_DURATION_TICKS = 5 * 20;

    public AssaultTrooperRole(ResourceLocation identifier, int color, boolean isInnocent, boolean canUseKiller,
            SRERole.MoodType moodType, int maxSprintTime, boolean canSeeTime) {
        super(identifier, color, isInnocent, canUseKiller, moodType, maxSprintTime, canSeeTime);
    }

    /** 开局自带一个扑击手套。 */
    @Override
    public List<ItemStack> getDefaultItems() {
        List<ItemStack> items = new ArrayList<>(super.getDefaultItems());
        items.add(ModItems.POUNCE_GLOVE.getDefaultInstance());
        return items;
    }

    /** 商店：钩索随时可买；扑击手套仅在快捷栏没有时才可购买。 */
    @Override
    public List<ShopEntry> getShopEntries() {
        List<ShopEntry> shop = new ArrayList<>();
        shop.add(new ShopEntry(ModItems.GRAPPLE_HOOK.getDefaultInstance(), GRAPPLE_HOOK_PRICE, ShopEntry.Type.TOOL));
        shop.add(new ShopEntry(ModItems.POUNCE_GLOVE.getDefaultInstance(), POUNCE_GLOVE_PRICE, ShopEntry.Type.TOOL) {
            @Override
            public boolean canBuy(@NotNull Player player) {
                if (findGloveInHotbar(player) != null) {
                    this.setFailedMessage(Component.translatable("message.noellesroles.assault_trooper.shop_has_glove"));
                    return false;
                }
                return super.canBuy(player);
            }
        });
        return shop;
    }

    /** 在快捷栏内寻找扑击手套。 */
    public static ItemStack findGloveInHotbar(Player player) {
        for (int i = 0; i < 9; i++) {
            ItemStack stack = player.getInventory().getItem(i);
            if (stack.is(ModItems.POUNCE_GLOVE)) {
                return stack;
            }
        }
        return null;
    }

    /**
     * 蓄能：第一次按键排空体力并记录扣除量且不进入冷却；再次按键恢复等量的体力、给予速度 I 并进入 60 秒冷却。
     *
     * @return 只有真正完成「恢复体力」的一次按键才返回 true，交由 RoleSkill 消耗冷却
     */
    public static boolean triggerCharge(RoleSkill.RoleSkillContext context) {
        ServerPlayer player = context.player();
        if (player.isSpectator()) {
            return false;
        }
        AssaultTrooperRoleData data = RoleData.getNullable(AssaultTrooperRoleData.class, player);
        if (data == null || data.onCooldown()) {
            return false;
        }
        if (!data.discharged) {
            int maxStamina = maxStamina(player);
            float current = player instanceof PlayerStaminaGetter getter
                    ? getter.starrailexpress$getStamina() : 0.0F;
            // -1 表示体力尚未初始化，按满体力计算本次扣除量
            data.storedStamina = current < 0.0F && maxStamina > 0 && maxStamina < Integer.MAX_VALUE
                    ? (float) maxStamina : Math.max(0.0F, current);
            StaminaCommand.setStamina(player, 0.0F, true);
            data.discharged = true;
            data.sync();
            player.displayClientMessage(Component.translatable("message.noellesroles.assault_trooper.discharged"), true);
            return false;
        }

        StaminaCommand.setStamina(player, data.storedStamina, true);
        player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, SPEED_DURATION_TICKS, 0, false, true, true));
        data.discharged = false;
        data.storedStamina = 0.0F;
        data.readyAt = GameUtils.getTicksFromGameStart(player.level()) + CHARGE_COOLDOWN_SECONDS * 20L;
        data.sync();
        player.displayClientMessage(Component.translatable("message.noellesroles.assault_trooper.recharged"), true);
        return true;
    }

    /** 取玩家当前职业定义的体力上限。 */
    private static int maxStamina(ServerPlayer player) {
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(player.level());
        SRERole role = gameWorld == null ? null : gameWorld.getRole(player);
        return role == null ? 0 : role.getMaxSprintTime(player);
    }
}
