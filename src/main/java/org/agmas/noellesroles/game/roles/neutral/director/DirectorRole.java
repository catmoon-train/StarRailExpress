package org.agmas.noellesroles.game.roles.neutral.director;

import io.wifi.starrailexpress.api.CustomWinnerRole;
import io.wifi.starrailexpress.api.RoleSkill.RoleSkillContext;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.api.data.RoleData;
import io.wifi.starrailexpress.cca.SREGameRoundEndComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.game.GameUtils.WinStatus;
import io.wifi.starrailexpress.index.TMMItems;
import io.wifi.starrailexpress.util.ShopEntry;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.entity.player.Player;
import org.agmas.noellesroles.content.item.FilmItem;
import org.agmas.noellesroles.game.fake_steve.FakeSteveDirector;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.init.ModItems;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.role_data.neutral.DirectorRoleData;
import org.agmas.noellesroles.utils.TestRoleHelper;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * 导演（Director）：独立胜利中立职业。
 */
public class DirectorRole extends CustomWinnerRole {

    public static final int SILVER_SCREEN_PRICE = 100;
    public static final int LOCKPICK_PRICE = 150;
    public static final int RECORDER_PRICE = 100;
    public static final int CONCEIVE_DURATION_TICKS = 40 * 20;
    public static final int CONCEIVE_COOLDOWN_SECONDS = 100;

    public DirectorRole(ResourceLocation identifier, int color, boolean isInnocent, boolean canUseKiller,
            MoodType moodType, int maxSprintTime, boolean canSeeTime) {
        super(identifier, color, isInnocent, canUseKiller, moodType, maxSprintTime, canSeeTime);
        // 导演是新加入的职业，标记为测试中职业
        TestRoleHelper.markAsTestRole(this);
    }

    @Override
    public List<ItemStack> getDefaultItems() {
        return List.of(ModItems.SILVER_SCREEN.getDefaultInstance(), ModItems.RECORDER.getDefaultInstance());
    }

    @Override
    public List<ShopEntry> getShopEntries() {
        return getShopEntries(null);
    }

    @Override
    public List<ShopEntry> getShopEntries(@Nullable Player player) {
        List<ShopEntry> shop = new ArrayList<>();
        shop.add(new ShopEntry(ModItems.SILVER_SCREEN.getDefaultInstance(), SILVER_SCREEN_PRICE, ShopEntry.Type.TOOL));
        shop.add(new ShopEntry(TMMItems.LOCKPICK.getDefaultInstance(), LOCKPICK_PRICE, ShopEntry.Type.TOOL));
        // 录像机：背包里已经有时不重复出售。
        if (player == null || !hasRecorder(player)) {
            shop.add(new ShopEntry(ModItems.RECORDER.getDefaultInstance(), RECORDER_PRICE, ShopEntry.Type.TOOL));
        }
        return shop;
    }

    /** 玩家背包（含副手）中是否已有录像机。 */
    public static boolean hasRecorder(Player player) {
        if (player == null) {
            return false;
        }
        for (ItemStack stack : player.getInventory().items) {
            if (stack.is(ModItems.RECORDER)) {
                return true;
            }
        }
        return player.getOffhandItem().is(ModItems.RECORDER);
    }

    @Override
    public boolean didPlayerWin(ServerPlayer player, boolean original, WinStatus winStatus) {
        SREGameRoundEndComponent roundEnd = SREGameRoundEndComponent.KEY.get(player.level());
        if ((winStatus == WinStatus.CUSTOM || winStatus == WinStatus.CUSTOM_COMPONENT)
                && roundEnd != null && "director".equals(roundEnd.CustomWinnerID)) {
            return true;
        }
        return false;
    }

    public static int resolveRequiredFilmCount(ServerPlayer director) {
        if (director == null || !(director.level() instanceof ServerLevel level)) {
            return 1;
        }
        SREGameWorldComponent game = SREGameWorldComponent.KEY.get(level);
        int startingCount = game.getStartingPlayerCount();
        if (startingCount <= 0) {
            startingCount = GameUtils.getStartingPlayerCount(level);
        }
        if (startingCount <= 0) {
            startingCount = level.players().size();
        }
        return Math.max(1, startingCount / 6);
    }

    /** 一技能：构想（40 秒无敌、隐身、水墨滤镜、里世界标记与里世界视野；冷却 100 秒）。 */
    public static boolean useConceive(RoleSkillContext context) {
        ServerPlayer player = context.player();
        if (player == null || !GameUtils.isPlayerAliveAndSurvival(player)) {
            return false;
        }
        if (!SREGameWorldComponent.KEY.get(player.level()).isRole(player, ModRoles.DIRECTOR)) {
            return false;
        }
        DirectorRoleData data = RoleData.getNullable(DirectorRoleData.class, player);
        if (data == null) {
            return false;
        }

        player.addEffect(new MobEffectInstance(ModEffects.INVINCIBLE, CONCEIVE_DURATION_TICKS, 0, true, false, true));
        player.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, CONCEIVE_DURATION_TICKS, 0, true, false, true));
        player.addEffect(
                new MobEffectInstance(ModEffects.INK_WASH_FILTER, CONCEIVE_DURATION_TICKS, 0, true, false, true));
        player.addEffect(
                new MobEffectInstance(ModEffects.NOSTALGIST_BACKWORLD, CONCEIVE_DURATION_TICKS, 0, true, false, true));
        player.addEffect(
                new MobEffectInstance(ModEffects.BACKWORLD_OUTLINE, CONCEIVE_DURATION_TICKS, 0, true, false, true));

        data.conceiveUntilTick = GameUtils.getTicksFromGameStart(player.level()) + CONCEIVE_DURATION_TICKS;
        data.sync();

        player.playNotifySound(SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.PLAYERS, 0.9F, 1.1F);
        player.displayClientMessage(
                Component.translatable("message.noellesroles.director.conceive_started", CONCEIVE_DURATION_TICKS / 20)
                        .withStyle(ChatFormatting.AQUA),
                true);
        return true;
    }

    /** 二技能：预演（手持胶片加入预演名单；蹲下按技能键删除最近一次加入的胶片）。 */
    public static boolean useRehearse(RoleSkillContext context) {
        ServerPlayer player = context.player();
        if (player == null || !GameUtils.isPlayerAliveAndSurvival(player)) {
            return false;
        }
        if (!SREGameWorldComponent.KEY.get(player.level()).isRole(player, ModRoles.DIRECTOR)) {
            return false;
        }
        DirectorRoleData data = RoleData.getNullable(DirectorRoleData.class, player);
        if (data == null) {
            return false;
        }
        if (data.openingUsed) {
            player.displayClientMessage(
                    Component.translatable("message.noellesroles.director.rehearse_locked")
                            .withStyle(ChatFormatting.RED),
                    true);
            return false;
        }

        if (player.isShiftKeyDown()) {
            if (data.rehearsalList.isEmpty()) {
                player.displayClientMessage(
                        Component.translatable("message.noellesroles.director.rehearse_empty")
                                .withStyle(ChatFormatting.RED),
                        true);
                return false;
            }
            DirectorWeaponType removed = data.rehearsalList.remove(data.rehearsalList.size() - 1);
            data.sync();
            player.playNotifySound(SoundEvents.UI_BUTTON_CLICK.value(), SoundSource.PLAYERS, 0.8F, 0.8F);
            player.displayClientMessage(
                    Component.translatable("message.noellesroles.director.rehearse_removed", removed.displayName())
                            .withStyle(ChatFormatting.YELLOW),
                    true);
            return true;
        }

        ItemStack filmStack = findHeldFilm(player);
        if (filmStack.isEmpty()) {
            player.displayClientMessage(
                    Component.translatable("message.noellesroles.director.need_film")
                            .withStyle(ChatFormatting.RED),
                    true);
            return false;
        }
        DirectorWeaponType weapon = FilmItem.getWeaponType(filmStack);
        if (weapon == null) {
            player.displayClientMessage(
                    Component.translatable("message.noellesroles.director.film_blank")
                            .withStyle(ChatFormatting.RED),
                    true);
            return false;
        }

        int required = resolveRequiredFilmCount(player);
        data.requiredFilmCount = required;
        if (data.rehearsalList.size() >= required) {
            player.displayClientMessage(
                    Component.translatable("message.noellesroles.director.rehearse_full", required)
                            .withStyle(ChatFormatting.RED),
                    true);
            return false;
        }

        if (!player.isCreative()) {
            filmStack.shrink(1);
        }
        data.rehearsalList.add(weapon);
        data.sync();
        player.playNotifySound(SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.PLAYERS, 0.8F, 1.2F);
        player.displayClientMessage(
                Component.translatable("message.noellesroles.director.rehearse_added",
                        weapon.displayName(), data.rehearsalList.size(), required)
                        .withStyle(ChatFormatting.GREEN),
                true);
        return true;
    }

    private static ItemStack findHeldFilm(ServerPlayer player) {
        ItemStack main = player.getMainHandItem();
        if (!main.isEmpty() && main.is(ModItems.FILM)) {
            return main;
        }
        ItemStack off = player.getOffhandItem();
        if (!off.isEmpty() && off.is(ModItems.FILM)) {
            return off;
        }
        return ItemStack.EMPTY;
    }

    /** 三技能：开幕（一局一次）。 */
    public static boolean useOpening(RoleSkillContext context) {
        ServerPlayer player = context.player();
        if (player == null || !GameUtils.isPlayerAliveAndSurvival(player)) {
            return false;
        }
        if (!SREGameWorldComponent.KEY.get(player.level()).isRole(player, ModRoles.DIRECTOR)) {
            return false;
        }
        DirectorRoleData data = RoleData.getNullable(DirectorRoleData.class, player);
        if (data == null) {
            return false;
        }
        return DirectorOpeningManager.startOpening(player, data);
    }

    /** 背包选人：设置或更改“主演”（未开幕前可随时更改，被选者不知情）。 */
    public static void selectLeadActor(ServerPlayer director, UUID targetUuid) {
        if (director == null || targetUuid == null || !GameUtils.isPlayerAliveAndSurvival(director)) {
            return;
        }
        SREGameWorldComponent game = SREGameWorldComponent.KEY.get(director.level());
        if (!game.isRunning() || !game.isRole(director, ModRoles.DIRECTOR)) {
            return;
        }
        DirectorRoleData data = RoleData.getNullable(DirectorRoleData.class, director);
        if (data == null) {
            return;
        }
        if (data.openingUsed) {
            director.displayClientMessage(
                    Component.translatable("message.noellesroles.director.actor_locked")
                            .withStyle(ChatFormatting.RED),
                    true);
            return;
        }
        ServerPlayer target = director.serverLevel().getServer().getPlayerList().getPlayer(targetUuid);
        if (target == null || target.equals(director) || target.level() != director.level()
                || !GameUtils.isPlayerAliveAndSurvival(target)
                || FakeSteveDirector.isReplaced(target)) {
            director.displayClientMessage(
                    Component.translatable("message.noellesroles.director.actor_unavailable")
                            .withStyle(ChatFormatting.RED),
                    true);
            return;
        }
        SRERole targetRole = game.getRole(target);
        if (targetRole == null || !targetRole.canBeRandomedDefination()) {
            director.displayClientMessage(
                    Component.translatable("message.noellesroles.director.actor_excluded")
                            .withStyle(ChatFormatting.RED),
                    true);
            return;
        }

        data.selectedActorUuid = target.getUUID();
        data.selectedActorName = target.getScoreboardName();
        data.sync();
        director.playNotifySound(SoundEvents.UI_BUTTON_CLICK.value(), SoundSource.PLAYERS, 0.8F, 1.15F);
        director.displayClientMessage(
                Component.translatable("message.noellesroles.director.actor_selected", target.getName())
                        .withStyle(ChatFormatting.GOLD),
                true);
    }
}
