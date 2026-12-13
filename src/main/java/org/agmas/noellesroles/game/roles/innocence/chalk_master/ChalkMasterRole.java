package org.agmas.noellesroles.game.roles.innocence.chalk_master;

import io.wifi.starrailexpress.api.NormalRole;
import io.wifi.starrailexpress.api.RoleSkill;
import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.api.data.RoleData;
import io.wifi.starrailexpress.util.ShopEntry;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.init.ModItems;
import org.agmas.noellesroles.role_data.innocence.ChalkMasterRoleData;
import org.agmas.noellesroles.utils.TestRoleHelper;

import java.util.List;

public class ChalkMasterRole extends NormalRole {

    public ChalkMasterRole(ResourceLocation identifier) {
        super(identifier, 0xF2DFCE, true, false, MoodType.REAL, TMMRoles.CIVILIAN.getMaxSprintTime(), false);
        // 粉笔大师是新加入的职业，标记为测试中职业
        TestRoleHelper.markAsTestRole(this);
    }

    @Override
    public List<ItemStack> getDefaultItems() {
        return List.of(ModItems.CHALK_NORMAL.getDefaultInstance());
    }

    @Override
    public List<ShopEntry> getShopEntries() {
        return List.of(
                new ShopEntry(ModItems.CHALK_NORMAL.getDefaultInstance(), ChalkType.NORMAL.price(), ShopEntry.Type.TOOL),
                new ShopEntry(ModItems.CHALK_FORBID.getDefaultInstance(), ChalkType.FORBID.price(), ShopEntry.Type.TOOL),
                new ShopEntry(ModItems.CHALK_SPEED.getDefaultInstance(), ChalkType.SPEED.price(), ShopEntry.Type.TOOL),
                new ShopEntry(ModItems.CHALK_DARKNESS.getDefaultInstance(), ChalkType.DARKNESS.price(), ShopEntry.Type.TOOL),
                new ShopEntry(ModItems.CHALK_NIGHT_VISION.getDefaultInstance(), ChalkType.NIGHT_VISION.price(), ShopEntry.Type.TOOL),
                new ShopEntry(ModItems.CHALK_DASH.getDefaultInstance(), ChalkType.DASH.price(), ShopEntry.Type.TOOL));
    }

    public static boolean unlockColorSkill(RoleSkill.RoleSkillContext ctx) {
        ServerPlayer player = ctx.player();
        if (player == null || player.isSpectator() || !player.isAlive()) {
            return false;
        }
        ChalkMasterRoleData data = RoleData.getNullable(ChalkMasterRoleData.class, player);
        if (data == null) {
            return false;
        }
        if (data.isAllUnlocked()) {
            player.displayClientMessage(
                    Component.translatable("message.noellesroles.chalk_master.all_unlocked")
                            .withStyle(ChatFormatting.GOLD),
                    true);
            return false;
        }
        ChalkColor unlocked = data.unlockRandomNewColor(player.getRandom());
        if (unlocked == null) {
            return false;
        }
        data.sync();
        player.level().playSound(null, player.blockPosition(), SoundEvents.EXPERIENCE_ORB_PICKUP,
                SoundSource.PLAYERS, 0.7F, 1.3F);
        player.displayClientMessage(
                Component.translatable("message.noellesroles.chalk_master.color_unlocked",
                        unlocked.displayName(),
                        String.valueOf(data.unlockedCount()),
                        String.valueOf(ChalkColor.values().length))
                        .withStyle(ChatFormatting.GREEN),
                true);
        return true;
    }

    public static boolean switchColorSkill(Player player) {
        if (player == null || player.isSpectator() || !player.isAlive()) {
            return false;
        }
        ChalkMasterRoleData data = RoleData.getNullable(ChalkMasterRoleData.class, player);
        if (data == null) {
            return false;
        }
        if (data.unlockedCount() <= 1) {
            player.displayClientMessage(
                    Component.translatable("message.noellesroles.chalk_master.only_one_color")
                            .withStyle(ChatFormatting.YELLOW),
                    true);
            return false;
        }
        ChalkColor next = data.cycleNextUnlockedColor();
        data.sync();
        player.displayClientMessage(
                Component.translatable("message.noellesroles.chalk_master.color_switched", next.displayName())
                        .withStyle(ChatFormatting.WHITE),
                true);
        return true;
    }

    public static boolean canUseChalk(Player player, ChalkType type) {
        if (player == null || player.isSpectator() || !player.isAlive()) {
            return false;
        }
        if (player.hasEffect(ModEffects.USED_BANED)) {
            return false;
        }
        ChalkColor required = type.requiredColor();
        if (required == null) {
            return true;
        }
        ChalkMasterRoleData data = RoleData.getNullable(ChalkMasterRoleData.class, player);
        return data != null && data.hasColor(required);
    }

    public static int resolveDrawColorRgb(Player player, ChalkType type) {
        if (type != ChalkType.NORMAL) {
            return type.renderColor();
        }
        ChalkMasterRoleData data = RoleData.getNullable(ChalkMasterRoleData.class, player);
        if (data == null) {
            return ChalkColor.WHITE.rgb();
        }
        return data.getSelectedColor().rgb();
    }
}
