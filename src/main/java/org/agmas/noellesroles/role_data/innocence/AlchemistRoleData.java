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

package org.agmas.noellesroles.role_data.innocence;
import io.wifi.utils.SreI18n;

import io.wifi.starrailexpress.api.data.RoleDataContext;
import io.wifi.starrailexpress.api.impl.SimpleRoleData;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerShopComponent;
import net.minecraft.ChatFormatting;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import org.agmas.noellesroles.game.motion.Gesture;
import org.agmas.noellesroles.game.motion.SkillMotion;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.ItemStack;
import org.agmas.noellesroles.init.ModItems;
import org.agmas.noellesroles.role.ModRoles;

public class AlchemistRoleData extends SimpleRoleData {

    /** 组件键 */


    /** 蹲下获取素材间隔（20秒 = 400 tick） */
    public static final int MATERIAL_GATHER_INTERVAL = 20 * 20;

    /** 每次蹲下获取的素材数量 */
    public static final int MATERIALS_PER_GATHER = 1;

    /** 调制药剂需要的素材数量 */
    public static final int MATERIALS_TO_CRAFT = 1;

    /** 药剂最大调制次数 */
    public static final int MAX_CRAFT_COUNT = 2;

    /** 药剂类型枚举 */
    public static final int POTION_ADRENALINE = 0; // 肾上腺素 - 100金币
    public static final int POTION_ANTIBIOTIC = 1; // 抗生素 - 100金币
    public static final int POTION_HEDINGHONG = 2; // 鹤顶红 - 175金币
    public static final int POTION_DOGSKIN_PLASTER = 3; // 狗皮膏药 - 150金币

    /** 药剂总数 */
    public static final int POTION_COUNT = 4;


    /** 蹲下获取素材计时器 */
    private int materialGatherTimer = MATERIAL_GATHER_INTERVAL;

    /** 当前选择的药剂索引 */
    private int currentPotionIndex = POTION_ADRENALINE;

    /** 每种药剂的已调制次数 */
    private final int[] potionCraftCounts = new int[POTION_COUNT];

    /**
     * 构造函数
     */
    public AlchemistRoleData(RoleDataContext context) {
        super(context);
    }


    @Override
    public void readFromSyncNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
        if (!tag.contains("MaterialGatherTimer")) {
            this.clear();
            return;
        }
        this.materialGatherTimer = tag.getInt("MaterialGatherTimer");
        this.currentPotionIndex = tag.getInt("CurrentPotionIndex");

        // 读取药剂调制次数
        for (int i = 0; i < POTION_COUNT; i++) {
            this.potionCraftCounts[i] = tag.getInt("PotionCraftCount_" + i);
        }
    }

    @Override
    public void writeToSyncNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
        var gameWorldComponent = SREGameWorldComponent.KEY.get(this.player.level());
        if (!gameWorldComponent.isRunning()) {
            return;
        }
        if (!gameWorldComponent.isRole(this.player, ModRoles.ALCHEMIST)) {
            return;
        }
        tag.putInt("MaterialGatherTimer", this.materialGatherTimer);
        tag.putInt("CurrentPotionIndex", this.currentPotionIndex);

        // 保存药剂调制次数
        for (int i = 0; i < POTION_COUNT; i++) {
            tag.putInt("PotionCraftCount_" + i, this.potionCraftCounts[i]);
        }
    }

    @Override
    public void init() {
        this.materialGatherTimer = MATERIAL_GATHER_INTERVAL;
        this.currentPotionIndex = POTION_ADRENALINE;
        for (int i = 0; i < POTION_COUNT; i++) {
            this.potionCraftCounts[i] = 0;
        }
        sync();
    }

    @Override
    public void clear() {
        this.init();
    }

    @Override
    public void writeToRewindNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
        // 回溯快照：绕过 writeToSyncNbt 的 isRunning/isRole 守卫，始终写入完整状态
        tag.putInt("MaterialGatherTimer", this.materialGatherTimer);
        tag.putInt("CurrentPotionIndex", this.currentPotionIndex);
        for (int i = 0; i < POTION_COUNT; i++) {
            tag.putInt("PotionCraftCount_" + i, this.potionCraftCounts[i]);
        }
    }

    @Override
    public void readFromRewindNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
        // 回溯恢复：纯回填字段，不触发 clear()/sync()
        this.materialGatherTimer = tag.getInt("MaterialGatherTimer");
        this.currentPotionIndex = tag.getInt("CurrentPotionIndex");
        for (int i = 0; i < POTION_COUNT; i++) {
            this.potionCraftCounts[i] = tag.getInt("PotionCraftCount_" + i);
        }
    }

    @Override
    public void serverTick() {
        SREGameWorldComponent gameWorldComponent = SREGameWorldComponent.KEY.get(player.level());
        if (!gameWorldComponent.isRunning())
            return;
        if (!gameWorldComponent.isRole(player, ModRoles.ALCHEMIST))
            return;
        // 检查玩家是否是旁观者模式，旁观者不能获取炼金素材
        if (player.isSpectator())
            return;
        // 检查游戏是否开始、玩家是否是药剂师角色
        {
            // 检查玩家是否蹲下
            if (player.isShiftKeyDown()) {
                if (materialGatherTimer > 0) {
                    // 每10秒同步一次到客户端
                    if (materialGatherTimer % 200 == 0) {
                        sync();
                    }
                    // 计时中，减少计时器
                    materialGatherTimer--;
                    if (materialGatherTimer == 0) {
                        // 计时结束，获取素材
                        gatherMaterials();
                        // 重置计时器为初始状态（需要重新蹲下30秒）
                        materialGatherTimer = MATERIAL_GATHER_INTERVAL;
                        sync();
                    }
                }
                // 如果计时器为0，说明刚获得素材，已经被重置为MATERIAL_GATHER_INTERVAL，需要继续蹲下30秒
            } else {
                // 不蹲下时重置计时器到初始状态
                if (materialGatherTimer != MATERIAL_GATHER_INTERVAL) {
                    materialGatherTimer = MATERIAL_GATHER_INTERVAL;
                }
            }
        }
    }

    /**
     * 获取药剂素材
     */
    private void gatherMaterials() {
        if (!(player instanceof ServerPlayer serverPlayer))
            return;

        // 给予玩家药剂素材
        ItemStack materials = new ItemStack(ModItems.ALCHEMY_MATERIAL, MATERIALS_PER_GATHER);
        if (!player.getInventory().add(materials)) {
            // 背包满了，丢弃在地上
            player.drop(materials, false);
        }

        serverPlayer.displayClientMessage(
                Component.translatable("message.noellesroles.alchemist.material_gathered", MATERIALS_PER_GATHER)
                        .withStyle(ChatFormatting.GREEN),
                true);

        // 播放获取素材的音效
        serverPlayer.level().playSound(null, serverPlayer.getX(), serverPlayer.getY(), serverPlayer.getZ(),
                SoundEvents.BREWING_STAND_BREW, SoundSource.PLAYERS, 0.8F, 1.0F);
    }

    /**
     * 切换药剂（蹲下按技能键）
     */
    public void switchPotion() {
        currentPotionIndex = (currentPotionIndex + 1) % POTION_COUNT;

        if (player instanceof ServerPlayer serverPlayer) {
            Component potionName = getPotionName(currentPotionIndex);
            serverPlayer.displayClientMessage(
                    Component.translatable("message.noellesroles.alchemist.potion_selected", potionName)
                            .withStyle(ChatFormatting.LIGHT_PURPLE),
                    true);
        }

        sync();
    }

    /**
     * 调制当前药剂（直接按技能键）
     */
    public void craftPotion() {
        if (!(player instanceof ServerPlayer serverPlayer))
            return;

        // 检查当前药剂的调制次数
        if (potionCraftCounts[currentPotionIndex] >= MAX_CRAFT_COUNT) {
            serverPlayer.displayClientMessage(
                    Component.translatable("message.noellesroles.alchemist.max_craft_reached")
                            .withStyle(ChatFormatting.RED),
                    true);
            return;
        }

        // 检查素材是否足够
        int materialCount = countMaterials();
        if (materialCount < MATERIALS_TO_CRAFT) {
            serverPlayer.displayClientMessage(
                    Component.translatable("message.noellesroles.alchemist.insufficient_materials", MATERIALS_TO_CRAFT)
                            .withStyle(ChatFormatting.RED),
                    true);
            return;
        }

        // 检查金币是否足够
        int goldCost = getPotionCost(currentPotionIndex);
        SREPlayerShopComponent shopComponent = SREPlayerShopComponent.KEY.get(player);
        if (shopComponent.balance < goldCost) {
            serverPlayer.displayClientMessage(
                    Component.translatable("message.noellesroles.alchemist.insufficient_gold", goldCost)
                            .withStyle(ChatFormatting.RED),
                    true);
            return;
        }

        // 消耗素材
        removeMaterials(MATERIALS_TO_CRAFT);

        // 扣除金币
        shopComponent.balance -= goldCost;
        shopComponent.sync();

        // 给予药剂
        ItemStack potion = getPotionItemStack(currentPotionIndex);
        if (!player.getInventory().add(potion)) {
            // 背包满了，丢弃在地上
            player.drop(potion, false);
        }

        // 增加调制次数
        potionCraftCounts[currentPotionIndex]++;
        SkillMotion.play(serverPlayer, Gesture.BREW);

        // 通知玩家
        Component potionName = getPotionName(currentPotionIndex);
        serverPlayer.displayClientMessage(
                Component.translatable("message.noellesroles.alchemist.potion_crafted", potionName)
                        .withStyle(ChatFormatting.GOLD),
                true);

        // 播放调制成功的音效
        serverPlayer.level().playSound(null, serverPlayer.getX(), serverPlayer.getY(), serverPlayer.getZ(),
                SoundEvents.BREWING_STAND_BREW, SoundSource.PLAYERS, 1.2F, 1.0F);

        sync();
    }

    /**
     * 获取当前药剂索引
     */
    public int getCurrentPotionIndex() {
        return currentPotionIndex;
    }

    /**
     * 获取蹲下获取素材剩余时间（秒）
     */
    public int getMaterialGatherRemainingSeconds() {
        return (materialGatherTimer + 19) / 20;
    }

    /**
     * 获取当前药剂的调制次数
     */
    public int getPotionCraftCount(int potionIndex) {
        if (potionIndex < 0 || potionIndex >= POTION_COUNT) {
            return 0;
        }
        return potionCraftCounts[potionIndex];
    }

    /**
     * 获取当前药剂的调制次数
     */
    public int getCurrentPotionCraftCount() {
        return potionCraftCounts[currentPotionIndex];
    }

    /**
     * 计算玩家背包中的药剂素材数量
     */
    private int countMaterials() {
        int count = 0;
        for (ItemStack stack : player.getInventory().items) {
            if (stack.is(ModItems.ALCHEMY_MATERIAL)) {
                count += stack.getCount();
            }
        }
        return count;
    }

    /**
     * 从玩家背包中移除指定数量的药剂素材
     */
    private void removeMaterials(int amount) {
        int remaining = amount;
        for (ItemStack stack : player.getInventory().items) {
            if (stack.is(ModItems.ALCHEMY_MATERIAL) && remaining > 0) {
                int stackCount = stack.getCount();
                if (stackCount <= remaining) {
                    remaining -= stackCount;
                    stack.setCount(0);
                } else {
                    stack.shrink(remaining);
                    remaining = 0;
                }
            }
        }
    }

    /**
     * 获取药剂的名称
     */
    private Component getPotionName(int potionIndex) {
        return switch (potionIndex) {
            case POTION_ADRENALINE -> Component.translatable("potion.noellesroles.adrenaline");
            case POTION_ANTIBIOTIC -> Component.translatable("potion.noellesroles.antibiotic");
            case POTION_HEDINGHONG -> Component.translatable("potion.noellesroles.hedinghong");
            case POTION_DOGSKIN_PLASTER -> Component.translatable("potion.noellesroles.dogskin_plaster");
            default -> Component.translatable("sre.auto.c72f389d34d3");
        };
    }

    /**
     * 获取药剂的调制金币花费
     */
    public static int getPotionCost(int potionIndex) {
        return switch (potionIndex) {
            case POTION_ADRENALINE, POTION_ANTIBIOTIC -> 100;
            case POTION_HEDINGHONG -> 200;
            case POTION_DOGSKIN_PLASTER -> 150;
            default -> 0;
        };
    }

    /**
     * 获取药剂的key（用于翻译）
     */
    public static String getPotionKey(int potionIndex) {
        return switch (potionIndex) {
            case AlchemistRoleData.POTION_ADRENALINE -> "adrenaline";
            case AlchemistRoleData.POTION_ANTIBIOTIC -> "antibiotic";
            case AlchemistRoleData.POTION_HEDINGHONG -> "hedinghong";
            case AlchemistRoleData.POTION_DOGSKIN_PLASTER -> "dogskin_plaster";
            default -> "unknown";
        };
    }

    /**
     * 获取药剂的物品栈
     */
    public static ItemStack getPotionItemStack(int potionIndex) {
        return switch (potionIndex) {
            case POTION_ADRENALINE -> new ItemStack(ModItems.ADRENALINE);
            case POTION_ANTIBIOTIC -> new ItemStack(ModItems.ANTIBIOTIC);
            case POTION_HEDINGHONG -> new ItemStack(ModItems.HEDINGHONG);
            case POTION_DOGSKIN_PLASTER -> new ItemStack(ModItems.DOGSKIN_PLASTER);
            default -> ItemStack.EMPTY;
        };
    }

    @Override
    public void clientTick() {
        SREGameWorldComponent gameWorldComponent = SREGameWorldComponent.KEY.get(player.level());
        if (!gameWorldComponent.isRunning())
            return;
        if (!gameWorldComponent.isRole(player, ModRoles.ALCHEMIST))
            return;
        // 检查游戏是否开始、玩家是否是药剂师角色
        {
            // 检查玩家是否蹲下
            if (player.isShiftKeyDown()) {
                if (materialGatherTimer > 1) {
                    // 计时中，减少计时器
                    materialGatherTimer--;
                }
                // 如果计时器为0，说明刚获得素材，已经被重置为MATERIAL_GATHER_INTERVAL，需要继续蹲下30秒
            } else {
                // 不蹲下时重置计时器到初始状态
                materialGatherTimer = MATERIAL_GATHER_INTERVAL;
            }
        }
    }


}
