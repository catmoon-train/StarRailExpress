package org.agmas.noellesroles.game.dragon;

import io.wifi.starrailexpress.api.NormalRole;
import io.wifi.starrailexpress.api.AreasSettingUtils.MapSpecialFeatures;
import io.wifi.starrailexpress.cca.SREPlayerPsychoComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerShopComponent;
import io.wifi.starrailexpress.cca.SREWorldBlackoutComponent;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.game.ShopContent;
import io.wifi.starrailexpress.index.TMMItems;
import io.wifi.starrailexpress.util.SREItemUtils;
import io.wifi.starrailexpress.util.ShopEntry;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import org.agmas.noellesroles.init.ModItems;
import org.agmas.noellesroles.utils.TestRoleHelper;

import java.util.List;

/** 两个独立职业，共用羁绊数据。少年持矛，恶龙负责飞行。 */
public final class DragonRole extends NormalRole {
    private final boolean boy;

    public DragonRole(ResourceLocation id, boolean boy) {
        super(id, boy ? 0xFFDF4534 : 0xFFA52D50, false, boy, MoodType.FAKE, Integer.MAX_VALUE, true);
        this.boy = boy;
        setRoleData(DragonData::new);
        setDefaultMax(1);
        // 仅在超过 18 人的对局中自然刷新（至少 19 人）。
        setDefaultEnableNeededPlayerCount(19);
        // 仅「大图且可跳跃」地图生成：一个组合条件同时判定 BIGMAP + CAN_JUMP
        setSpecialMapRolesCondition(DragonRole::isSupportedMap);
        setCanBeRandomedByOtherRoles(false);
        setCanSeeCoin(true);
        setCanPickUpRevolver(false);
        if (!boy) {
            setNeutralForKiller(true);
            setCanSeeTeammateKillerRole(false);
            setCanUseInstinctAndNightVision(true);
        }
        // 4.5 版本新增职业
        setAddedVersion("4.5"); // versiontag 4.5
        TestRoleHelper.markAsTestRole(this);
    }

    /** 仅「大图（BIGMAP）」且「可跳跃（CAN_JUMP）」的地图才允许恶龙少年 / 恶龙生成。 */
    public static boolean isSupportedMap(java.util.Set<MapSpecialFeatures> features) {
        return features != null && features.contains(MapSpecialFeatures.BIGMAP)
                && features.contains(MapSpecialFeatures.CAN_JUMP);
    }

    @Override public List<ShopEntry> getShopEntries() {
        if (!boy) return List.of(new ShopEntry(TMMItems.PSYCHO_MODE.getDefaultInstance(),
                DragonRules.SOLO_PSYCHO_COST, ShopEntry.Type.WEAPON) {
            @Override public boolean canDisplay(Player player) {
                return DragonData.isDragon(player) && DragonData.hasFallenMate(player);
            }
            private boolean ready(Player player) {
                return canDisplay(player) && GameUtils.isPlayerAliveAndSurvival(player)
                        && SREGameWorldComponent.KEY.get(player.level()).isRunning()
                        && !player.getCooldowns().isOnCooldown(TMMItems.PSYCHO_MODE)
                        && !DragonData.isPsycho(player) && !DragonData.isFlying(player)
                        && !player.isPassenger() && !player.isVehicle();
            }
            @Override public boolean canBuy(Player player) {
                return ready(player) && super.canBuy(player);
            }
            @Override public boolean onBuy(Player player) {
                return player instanceof ServerPlayer && ready(player) && SREPlayerShopComponent.usePsychoMode(player);
            }
        });
        return List.of(new ShopEntry(ModItems.DRAGON_SPEAR.getDefaultInstance(), 60, ShopEntry.Type.WEAPON) {
                    @Override public boolean canBuy(Player player) {
                        return SREItemUtils.countItem(player, ModItems.DRAGON_SPEAR) == 0 && super.canBuy(player);
                    }
                },
                new ShopEntry(ModItems.AREA_BLACKOUT.getDefaultInstance(), 200, ShopEntry.Type.TOOL) {
                    @Override public boolean onBuy(Player player) {
                        var blackout = SREWorldBlackoutComponent.KEY.get(player.level());
                        if (player.getCooldowns().isOnCooldown(ModItems.AREA_BLACKOUT) || blackout.isBlackoutActive()
                                || !blackout.triggerBlackout(player.blockPosition(), 30, true,
                                SREWorldBlackoutComponent.getMaxDuration(player.level()))) return false;
                        player.getCooldowns().addCooldown(ModItems.AREA_BLACKOUT,
                                Math.max(2400, GameConstants.getBlackoutCooldownGlobal()));
                        return true;
                    }
                }, new ShopEntry(TMMItems.LOCKPICK.getDefaultInstance(), 100, ShopEntry.Type.TOOL),
                ShopContent.getPsychoShopEntry());
    }

    @Override public Item getPsychoItem() {
        return boy ? ModItems.DRAGON_SPEAR : null;
    }

    @Override public boolean onPsychoGiveItem(Player player, SREPlayerPsychoComponent psycho) {
        // 单飞由恶龙自身技能攻击，不发放通用疯魔球棒。
        return boy ? super.onPsychoGiveItem(player, psycho) : DragonData.hasFallenMate(player);
    }

    @Override public void onPsychoStart(Player player, SREPlayerPsychoComponent psycho) {
        if (!(player instanceof ServerPlayer sp)) return;
        if (boy) sp.getCooldowns().removeCooldown(ModItems.DRAGON_SPEAR);
        DragonFlight.start(sp, psycho);
    }

    @Override public void onPsychoOver(Player player, SREPlayerPsychoComponent psycho) {
        if (player instanceof ServerPlayer sp) DragonFlight.end(sp);
    }

    @Override public void onDeath(Player victim, boolean spawnBody, Player killer, ResourceLocation reason, boolean forced) {
        super.onDeath(victim, spawnBody, killer, reason, forced);
        if (victim instanceof ServerPlayer sp) DragonData.died(sp);
    }
}
