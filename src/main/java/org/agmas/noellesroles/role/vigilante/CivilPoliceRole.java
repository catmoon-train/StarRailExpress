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

package org.agmas.noellesroles.role.vigilante;

import io.wifi.starrailexpress.api.NormalRole;
import io.wifi.starrailexpress.api.RoleSkill.RoleSkillContext;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.api.data.RoleData;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.event.OnPlayerDeathWithKiller;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.util.SREItemUtils;
import io.wifi.starrailexpress.util.ShopEntry;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import org.agmas.noellesroles.content.item.HandCuffsItem;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.init.ModItems;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.role_data.vigilante.CivilPoliceRoleData;
import org.agmas.noellesroles.role_data.vigilante.PatrollerRoleData;
import org.agmas.noellesroles.utils.TestRoleHelper;
import org.agmas.noellesroles.vehicle.VehicleEntity;
import org.agmas.noellesroles.vehicle.VehicleModel;
import org.agmas.noellesroles.vehicle.VehicleSpec;
import org.agmas.noellesroles.vehicle.Vehicles;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 民警（警长阵营·特殊警长）。
 *
 * <ul>
 * <li>完成 2 个任务后获得一把消音左轮（与警长一致的任务奖励链）。</li>
 * <li>目睹凶杀案时获得一辆警车（判定沿用巡警：50 格内且视线可见死者，每局一次）。</li>
 * <li>商店：警车 300 金币（快捷栏内已有警车时不可购买）、手铐 150 金币、油桶 125 金币。</li>
 * <li>技能·逮捕（冷却 75 秒）：把被铐住的玩家送进 10 格内警车的后座，并施加「无法下车」。</li>
 * <li>技能·释放（无冷却）：对着后座里被铐住的玩家或对着警车使用，放人并摘下手铐。</li>
 * <li>警车上没有「可活动玩家」时，20 秒后被逮捕的玩家会自动解开手铐并下车。</li>
 * </ul>
 */
public class CivilPoliceRole extends NormalRole {

    /** 商店：警车价格。 */
    public static final int POLICE_CAR_PRICE = 300;
    /** 商店：手铐价格。 */
    public static final int HANDCUFFS_PRICE = 150;
    /** 商店：油桶价格。 */
    public static final int FUEL_CAN_PRICE = 125;
    /** 民警警车的血量（在现成巡逻警车基础上做的平衡性下调）。 */
    public static final int POLICE_CAR_HEALTH = 200;
    /** 技能·逮捕的冷却（秒）。 */
    public static final int ARREST_COOLDOWN_SECONDS = 75;
    /** 逮捕要求警车与被铐玩家的最大距离（格）。 */
    public static final double ARREST_CAR_RANGE = 10.0D;
    /** 警车上没有可活动玩家时，自动放人的等待时间（刻）。 */
    public static final int AUTO_RELEASE_TICKS = 20 * 20;
    /** 目睹凶杀案的最大距离（格）。 */
    private static final double WITNESS_RANGE = 50.0D;
    /** 「无法下车」的单次维持时长（刻），每次续期时若剩余不足则重新施加。 */
    private static final int NO_DISMOUNT_TICKS = 100;

    /** 被押送玩家 → 押送记录（警车 UUID + 无人看管的计时）。 */
    private static final Map<UUID, JailEntry> JAILED = new ConcurrentHashMap<>();
    private static boolean eventsRegistered;

    /** 一条押送记录。{@code idleTicks} 为「警车上没有可活动玩家」的累计刻数。 */
    private record JailEntry(UUID carUuid, int idleTicks) {
        JailEntry tick() {
            return new JailEntry(carUuid, idleTicks + 1);
        }

        JailEntry reset() {
            return new JailEntry(carUuid, 0);
        }
    }

    public CivilPoliceRole(ResourceLocation identifier, int color, boolean isInnocent, boolean canUseKiller,
            SRERole.MoodType moodType, int maxSprintTime, boolean canSeeTime) {
        super(identifier, color, isInnocent, canUseKiller, moodType, maxSprintTime, canSeeTime);
        // 民警是新加入的职业，标记为测试中职业
        TestRoleHelper.markAsTestRole(this);
    }

    /** 民警的警车道具：现成的巡逻警车（PATROL），血量下调为 {@link #POLICE_CAR_HEALTH}。 */
    public static ItemStack policeCarStack() {
        VehicleSpec spec = new VehicleSpec(VehicleModel.PATROL);
        spec.set(VehicleSpec.Setting.HEALTH, POLICE_CAR_HEALTH);
        return Vehicles.card(spec);
    }

    /** 判断某个物品堆是不是警车道具（车型为 PATROL 的载具卡）。 */
    public static boolean isPoliceCar(ItemStack stack) {
        if (!stack.is(Vehicles.CARD)) {
            return false;
        }
        VehicleSpec spec = VehicleSpec.read(
                stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag());
        return spec.model() == VehicleModel.PATROL;
    }

    /** 快捷栏（前 9 格）里是否已经有警车道具。 */
    public static boolean hasPoliceCarInHotbar(Player player) {
        for (int slot = 0; slot < 9; slot++) {
            if (isPoliceCar(player.getInventory().getItem(slot))) {
                return true;
            }
        }
        return false;
    }

    @Override
    public List<ShopEntry> getShopEntries() {
        List<ShopEntry> shop = new ArrayList<>();
        shop.add(new ShopEntry(policeCarStack(), POLICE_CAR_PRICE, ShopEntry.Type.TOOL) {
            @Override
            public boolean canBuy(Player player) {
                return super.canBuy(player) && !hasPoliceCarInHotbar(player);
            }

            @Override
            public boolean onBuy(Player player) {
                return SREItemUtils.insertOrDropItem(player, policeCarStack());
            }
        });
        shop.add(new ShopEntry(ModItems.FUEL_CAN.getDefaultInstance(), FUEL_CAN_PRICE, ShopEntry.Type.TOOL));
        shop.add(new ShopEntry(ModItems.HANDCUFFS.getDefaultInstance(), HANDCUFFS_PRICE, ShopEntry.Type.TOOL));
        return shop;
    }

    // ------------------------------------------------------------------
    // 技能
    // ------------------------------------------------------------------

    /** 技能·逮捕：把准心指向的被铐玩家送进附近警车后座，并施加「无法下车」。 */
    public static boolean arrest(RoleSkillContext ctx) {
        ServerPlayer cop = ctx.player();
        if (cop.isSpectator()) {
            return false;
        }
        ServerPlayer target = ctx.getTargetAsPlayer();
        if (target == null || target == cop || !GameUtils.isPlayerAliveAndSurvival(target)) {
            tell(cop, "message.noellesroles.civil_police.arrest_no_target", ChatFormatting.RED);
            return false;
        }
        if (!HandCuffsItem.hasHandCuff(target)) {
            tell(cop, "message.noellesroles.civil_police.arrest_not_cuffed", ChatFormatting.RED);
            return false;
        }
        if (JAILED.containsKey(target.getUUID())) {
            tell(cop, "message.noellesroles.civil_police.arrest_already", ChatFormatting.RED);
            return false;
        }
        VehicleEntity car = nearestPoliceCar(target, ARREST_CAR_RANGE);
        if (car == null) {
            tell(cop, "message.noellesroles.civil_police.arrest_no_car", ChatFormatting.RED);
            return false;
        }
        // 目标可能正骑着别的东西，先让他下来再送进后座。
        if (target.isPassenger()) {
            target.stopRiding();
        }
        if (!car.seatInBack(target)) {
            tell(cop, "message.noellesroles.civil_police.arrest_car_full", ChatFormatting.RED);
            return false;
        }
        keepNoDismount(target);
        JAILED.put(target.getUUID(), new JailEntry(car.getUUID(), 0));
        tell(cop, "message.noellesroles.civil_police.arrest_done", target.getName());
        tell(target, "message.noellesroles.civil_police.arrested", cop.getName());
        return true;
    }

    /** 技能·释放：对着后座里被铐住的玩家或对着警车使用，放人并摘下手铐（无冷却）。 */
    public static boolean release(RoleSkillContext ctx) {
        ServerPlayer cop = ctx.player();
        if (cop.isSpectator()) {
            return false;
        }
        if (ctx.target() == null) {
            tell(cop, "message.noellesroles.civil_police.release_no_target", ChatFormatting.RED);
            return false;
        }
        VehicleEntity car = ctx.getTargetAs(VehicleEntity.class);
        if (car != null) {
            int released = 0;
            for (Entity passenger : car.getPassengers()) {
                if (passenger instanceof ServerPlayer arrestee && JAILED.containsKey(arrestee.getUUID())) {
                    freeArrestee(cop, arrestee);
                    released++;
                }
            }
            if (released <= 0) {
                tell(cop, "message.noellesroles.civil_police.release_none_in_car", ChatFormatting.RED);
                return false;
            }
            return true;
        }
        ServerPlayer target = ctx.getTargetAsPlayer();
        if (target == null || !JAILED.containsKey(target.getUUID())) {
            tell(cop, "message.noellesroles.civil_police.release_not_arrested", ChatFormatting.RED);
            return false;
        }
        freeArrestee(cop, target);
        return true;
    }

    // ------------------------------------------------------------------
    // 押送维持 / 自动放人
    // ------------------------------------------------------------------

    private static void freeArrestee(@Nullable ServerPlayer cop, ServerPlayer arrestee) {
        JAILED.remove(arrestee.getUUID());
        arrestee.stopRiding();
        arrestee.removeEffect(ModEffects.NO_DISMOUNT);
        ItemStack cuffs = HandCuffsItem.putOffHandCuff(arrestee);
        if (cuffs != null && !cuffs.isEmpty()) {
            if (cop != null && !cop.isSpectator()) {
                SREItemUtils.insertOrDropItem(cop, cuffs);
            } else {
                arrestee.drop(cuffs, false);
            }
        }
        if (cop != null) {
            tell(cop, "message.noellesroles.civil_police.release_done", arrestee.getName());
        }
        tell(arrestee, "message.noellesroles.civil_police.released");
    }

    /** 被押送期间持续持有「无法下车」。 */
    private static void keepNoDismount(ServerPlayer arrestee) {
        MobEffectInstance current = arrestee.getEffect(ModEffects.NO_DISMOUNT);
        if (current == null || current.getDuration() <= 40) {
            arrestee.addEffect(new MobEffectInstance(ModEffects.NO_DISMOUNT, NO_DISMOUNT_TICKS, 0, false, false, true));
        }
    }

    /** 目标附近最近的、后座仍有余位的警车（含损坏中的车会被跳过）。 */
    private static @Nullable VehicleEntity nearestPoliceCar(Entity target, double range) {
        List<VehicleEntity> cars = target.level().getEntitiesOfClass(VehicleEntity.class,
                target.getBoundingBox().inflate(range),
                car -> car.isAlive() && car.fuse() == 0 && car.model() == VehicleModel.PATROL
                        && car.hasFreeBackSeat());
        return cars.stream().min(Comparator.comparingDouble(car -> car.distanceToSqr(target))).orElse(null);
    }

    /** 判定「不可活动玩家」的补集：车上是否还有不是被逮捕状态的玩家。 */
    private static boolean hasActiveOccupant(VehicleEntity car) {
        for (Entity passenger : car.getPassengers()) {
            if (!(passenger instanceof Player player)) {
                continue;
            }
            boolean arrested = JAILED.containsKey(player.getUUID()) && car.inBackSeat(player)
                    && HandCuffsItem.hasHandCuff(player) && player.hasEffect(ModEffects.NO_DISMOUNT);
            if (!arrested) {
                return true;
            }
        }
        return false;
    }

    private static void tickJail(MinecraftServer server) {
        if (JAILED.isEmpty()) {
            return;
        }
        for (UUID uuid : new ArrayList<>(JAILED.keySet())) {
            JailEntry entry = JAILED.get(uuid);
            if (entry == null) {
                continue;
            }
            ServerPlayer arrestee = server.getPlayerList().getPlayer(uuid);
            if (arrestee == null || arrestee.isSpectator() || !arrestee.isAlive()) {
                JAILED.remove(uuid);
                continue;
            }
            Entity rawCar = arrestee.serverLevel().getEntity(entry.carUuid());
            if (!(rawCar instanceof VehicleEntity car) || !car.isAlive() || car.fuse() > 0) {
                // 警车没了：就地放人。
                freeArrestee(null, arrestee);
                continue;
            }
            if (arrestee.getVehicle() != car || !car.inBackSeat(arrestee) || !HandCuffsItem.hasHandCuff(arrestee)) {
                // 已经不在后座或被摘了手铐：维持结束。
                JAILED.remove(uuid);
                arrestee.removeEffect(ModEffects.NO_DISMOUNT);
                continue;
            }
            keepNoDismount(arrestee);
            if (hasActiveOccupant(car)) {
                JAILED.put(uuid, entry.reset());
                continue;
            }
            entry = entry.tick();
            if (entry.idleTicks() >= AUTO_RELEASE_TICKS) {
                freeArrestee(null, arrestee);
                continue;
            }
            JAILED.put(uuid, entry);
        }
    }

    // ------------------------------------------------------------------
    // 事件注册
    // ------------------------------------------------------------------

    /** 注册目睹凶杀案领警车与押送维持的全局事件（只注册一次）。 */
    public static void registerEvents() {
        if (eventsRegistered) {
            return;
        }
        eventsRegistered = true;

        // 目睹凶杀案：与巡警同一套视野/距离判定，每局只能领一次警车。
        OnPlayerDeathWithKiller.EVENT.register((victim, killer, deathReason) -> {
            SREGameWorldComponent game = SREGameWorldComponent.KEY.get(victim.level());
            if (game == null || !game.isRunning()) {
                return;
            }
            for (Player player : victim.level().players()) {
                if (player.getUUID().equals(victim.getUUID())) {
                    continue;
                }
                if (!game.isRole(player, ModRoles.CIVIL_POLICE)) {
                    continue;
                }
                if (!GameUtils.isPlayerAliveAndSurvival(player)) {
                    continue;
                }
                if (player.distanceToSqr(victim) > WITNESS_RANGE * WITNESS_RANGE
                        || !PatrollerRoleData.isBoundTargetVisible(victim, player)) {
                    continue;
                }
                RoleData.getOptional(CivilPoliceRoleData.class, player).ifPresent(data -> {
                    if (data.witnessCarGranted) {
                        return;
                    }
                    data.witnessCarGranted = true;
                    data.sync();
                    if (player instanceof ServerPlayer cop) {
                        SREItemUtils.insertOrDropItem(cop, policeCarStack());
                        cop.displayClientMessage(
                                Component.translatable("message.noellesroles.civil_police.witness_car")
                                        .withStyle(ChatFormatting.GOLD),
                                false);
                    }
                });
            }
        });

        ServerTickEvents.END_SERVER_TICK.register(CivilPoliceRole::tickJail);
    }

    private static void tell(Player player, String key, Object... args) {
        player.displayClientMessage(Component.translatable(key, args).withStyle(ChatFormatting.GOLD), true);
    }
}
