package org.agmas.noellesroles.role.vigilante;

import io.wifi.starrailexpress.api.NormalRole;
import io.wifi.starrailexpress.api.RoleSkill.RoleSkillContext;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.SREConfig;
import io.wifi.starrailexpress.api.data.RoleData;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerPsychoComponent;
import io.wifi.starrailexpress.event.CanCollideWith;
import io.wifi.starrailexpress.event.OnPlayerDeathWithKiller;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.game.ShopContent;
import io.wifi.starrailexpress.traindummy.TrainDummyCombat;
import io.wifi.starrailexpress.traindummy.TrainDummyEntity;
import io.wifi.starrailexpress.util.ParticleFx;
import io.wifi.starrailexpress.util.SREItemUtils;
import io.wifi.starrailexpress.util.ShopEntry;
import io.wifi.starrailexpress.util.TrueFalseResult;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import org.agmas.noellesroles.game.motion.Gesture;
import org.agmas.noellesroles.game.motion.SkillMotion;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.Noellesroles;
import io.wifi.starrailexpress.index.TMMItems;
import org.agmas.noellesroles.content.item.SpecialWeaponHitFeedback;
import org.agmas.noellesroles.game.roles.killer.dream.DreamHealthComponent;
import org.agmas.noellesroles.init.ModItems;
import org.agmas.noellesroles.init.NRSounds;
import org.agmas.noellesroles.packet.OdmScoutInputC2SPacket;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.role_data.vigilante.OdmScoutRoleData;
import org.agmas.noellesroles.utils.RoleUtils;
import org.agmas.noellesroles.utils.TestRoleHelper;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Predicate;

/**
 * 微型调查兵（杀手阵营低概率职业）：
 * 平时为正常人形伪装，使用开关动画切换至 0.18 倍小型立体机动模式（装置穿于胸口）；
 * 右键双刃武器发射钢索，左键连斩/Shift+左键回旋刃舞扣除虚拟生命（击杀后进入 10 秒击杀冷却）；
 * 疯魔模式下恢复正常体型、无实体碰撞、无击杀冷却、伤害 +50% 并可打出三段连招。
 */
public class OdmScoutRole extends NormalRole {
    public static final ResourceLocation DEATH_REASON = Noellesroles.id("odm_blades");
    public static final ResourceLocation SLASH_FX = Noellesroles.id("odm_blade_slash");
    public static final ResourceLocation SWITCH_FX = Noellesroles.id("odm_switch_burst");
    public static final ResourceLocation BLADE_DANCE_FX = Noellesroles.id("odm_blade_dance");

    public static final int GAS_REFILL_PRICE = 80;
    public static final int SHARP_BLADE_PRICE = 100;
    public static final int BLADE_MISS_COOLDOWN_TICKS = 8;
    public static final int BLADE_HIT_COOLDOWN_TICKS = 12;
    public static final double BLADE_SLASH_RANGE = 3.8D;
    public static final double BLADE_DANCE_RANGE = 3.8D;

    private static boolean eventsRegistered;

    public OdmScoutRole(ResourceLocation identifier, int color, boolean isInnocent, boolean canUseKiller,
            SRERole.MoodType moodType, int maxSprintTime, boolean canSeeTime) {
        super(identifier, color, isInnocent, canUseKiller, moodType, maxSprintTime, canSeeTime);
        // 微型调查兵是新加入的职业，标记为测试中职业
        TestRoleHelper.markAsTestRole(this);
    }

    /** 注册一次性的全局死亡冷却监听与玩家碰撞解除监听。 */
    public static void registerEvents() {
        if (eventsRegistered) {
            return;
        }
        eventsRegistered = true;

        OnPlayerDeathWithKiller.EVENT.register((victim, killer, deathReason) -> {
            if (!(killer instanceof ServerPlayer sk) || victim == killer) {
                return;
            }
            if (!DEATH_REASON.equals(deathReason) || !isOdmScout(sk)) {
                return;
            }
            if (isPsychoActive(sk) || sk.isCreative()) {
                return;
            }
            OdmScoutRoleData data = RoleData.getNullable(OdmScoutRoleData.class, sk);
            if (data != null) {
                data.setBladeCooldown(sk, OdmScoutPhysics.KILL_COOLDOWN_TICKS);
            }
        });

        CanCollideWith.PLAYER.register((player, other) -> {
            if (shouldBypassPlayerCollision(player) || shouldBypassPlayerCollision(other)) {
                return TrueFalseResult.FALSE;
            }
            return TrueFalseResult.PASS;
        });
    }

    private static boolean shouldBypassPlayerCollision(@Nullable Entity entity) {
        if (!isOdmScout(entity)) {
            return false;
        }
        if (isPsychoActive(entity)) {
            return true;
        }
        OdmScoutRoleData data = RoleData.getNullable(OdmScoutRoleData.class, (Player) entity);
        return data != null && data.miniMode;
    }

    @Override
    public List<ItemStack> getDefaultItems() {
        return List.of(new ItemStack(ModItems.ODM_SWITCH));
    }

    @Override
    public InteractionResult onDropItem(Player player, ItemStack item) {
        if (item.is(ModItems.ODM_SWITCH) || item.is(ModItems.ODM_GEAR) || item.is(ModItems.ODM_BLADES)) {
            return InteractionResult.FAIL;
        }
        return InteractionResult.PASS;
    }

    @Override
    public void onDeath(Player victim, boolean spawnBody, Player killer, ResourceLocation deathReason,
            boolean forceDeath) {
        if (!(victim instanceof ServerPlayer sp)) {
            return;
        }
        OdmScoutRoleData data = RoleData.getNullable(OdmScoutRoleData.class, sp);
        if (data != null) {
            data.stopGrapple(sp, false);
            data.miniMode = false;
            data.miniModeTicks = 0;
            data.autoTransform = false;
            data.transformTicks = 0;
            data.psychoActive = false;
            data.removeScale(sp);
            unequipChestGear(sp, data);
        } else if (sp.getItemBySlot(EquipmentSlot.CHEST).is(ModItems.ODM_GEAR)) {
            sp.setItemSlot(EquipmentSlot.CHEST, ItemStack.EMPTY);
        }
        SREItemUtils.clearItem(sp, ModItems.ODM_SWITCH);
        SREItemUtils.clearItem(sp, ModItems.ODM_GEAR);
        SREItemUtils.clearItem(sp, ModItems.ODM_BLADES);
    }

    @Override
    public List<ShopEntry> getShopEntries() {
        List<ShopEntry> shop = new ArrayList<>();

        ItemStack gasIcon = Items.BREEZE_ROD.getDefaultInstance();
        gasIcon.set(DataComponents.CUSTOM_NAME, Component.translatable("message.noellesroles.odm_scout.shop_gas_name"));
        gasIcon.set(DataComponents.LORE, new ItemLore(List.of(
                Component.translatable("message.noellesroles.odm_scout.shop_gas_lore"))));
        shop.add(new ShopEntry(gasIcon, GAS_REFILL_PRICE, ShopEntry.Type.TOOL) {
            @Override
            public boolean canBuy(@NotNull Player player) {
                if (player instanceof ServerPlayer sp) {
                    OdmScoutRoleData data = RoleData.getNullable(OdmScoutRoleData.class, sp);
                    if (data != null && data.gas >= OdmScoutPhysics.MAX_GAS - 0.5F && data.infiniteGasTicks > 0) {
                        this.setFailedMessage(Component.translatable("message.noellesroles.odm_scout.shop_gas_full"));
                        return false;
                    }
                }
                return super.canBuy(player);
            }

            @Override
            public boolean onBuy(@NotNull Player player) {
                if (!(player instanceof ServerPlayer sp)) {
                    return false;
                }
                OdmScoutRoleData data = RoleData.getNullable(OdmScoutRoleData.class, sp);
                if (data == null) {
                    return false;
                }
                data.refillGas();
                return true;
            }
        });

        ItemStack bladeIcon = Items.IRON_INGOT.getDefaultInstance();
        bladeIcon.set(DataComponents.CUSTOM_NAME, Component.translatable("message.noellesroles.odm_scout.shop_sharp_name"));
        bladeIcon.set(DataComponents.LORE, new ItemLore(List.of(
                Component.translatable("message.noellesroles.odm_scout.shop_sharp_lore"))));
        shop.add(new ShopEntry(bladeIcon, SHARP_BLADE_PRICE, ShopEntry.Type.WEAPON) {
            @Override
            public boolean canBuy(@NotNull Player player) {
                if (player instanceof ServerPlayer sp) {
                    OdmScoutRoleData data = RoleData.getNullable(OdmScoutRoleData.class, sp);
                    if (data != null && data.sharpBladeTicks > 100) {
                        this.setFailedMessage(Component.translatable("message.noellesroles.odm_scout.shop_sharp_active"));
                        return false;
                    }
                }
                return super.canBuy(player);
            }

            @Override
            public boolean onBuy(@NotNull Player player) {
                if (!(player instanceof ServerPlayer sp)) {
                    return false;
                }
                OdmScoutRoleData data = RoleData.getNullable(OdmScoutRoleData.class, sp);
                if (data == null) {
                    return false;
                }
                data.activateSharpBlades();
                return true;
            }
        });

        shop.add(ShopContent.getBlackoutShopEntry());
        shop.add(ShopContent.getPsychoShopEntry());
        shop.add(new ShopEntry(TMMItems.LOCKPICK.getDefaultInstance(), SREConfig.instance().lockpickPrice,
                ShopEntry.Type.TOOL));

        return shop;
    }

    // ───────────────────────── 疯魔（Psycho）特异化 ─────────────────────────

    @Override
    public List<Item> getPsychoSupportedWeapons(Player player) {
        return List.of(ModItems.ODM_BLADES);
    }

    @Override
    public boolean isPsychoSupportedWeapon(Player player, ItemStack stack) {
        return !stack.isEmpty() && stack.is(ModItems.ODM_BLADES);
    }

    @Override
    public boolean onPsychoGiveItem(Player player, SREPlayerPsychoComponent psychoComponent) {
        if (player instanceof ServerPlayer sp) {
            OdmScoutRoleData data = RoleData.getNullable(OdmScoutRoleData.class, sp);
            if (data != null) {
                equipChestGear(sp, data);
            }
            if (countInventoryItem(sp, ModItems.ODM_BLADES) <= 0) {
                RoleUtils.insertOrDropItem(sp, new ItemStack(ModItems.ODM_BLADES));
            }
            return true;
        }
        return false;
    }

    @Override
    public boolean shouldClearGrantedPsychoWeapon(Player player, Item weapon) {
        return false;
    }

    @Override
    public void onPsychoStart(Player player, SREPlayerPsychoComponent psychoComponent) {
        if (!(player instanceof ServerPlayer sp)) {
            return;
        }
        OdmScoutRoleData data = RoleData.getNullable(OdmScoutRoleData.class, sp);
        if (data == null) {
            return;
        }
        data.onPsychoEnter(sp);
        equipChestGear(sp, data);
        if (countInventoryItem(sp, ModItems.ODM_BLADES) <= 0) {
            RoleUtils.insertOrDropItem(sp, new ItemStack(ModItems.ODM_BLADES));
        }
        sp.inventoryMenu.broadcastChanges();
        sp.displayClientMessage(Component.translatable("message.noellesroles.odm_scout.psycho_start")
                .withStyle(ChatFormatting.DARK_RED), true);
    }

    @Override
    public void onPsychoOver(Player player, SREPlayerPsychoComponent psychoComponent) {
        if (!(player instanceof ServerPlayer sp)) {
            return;
        }
        OdmScoutRoleData data = RoleData.getNullable(OdmScoutRoleData.class, sp);
        if (data == null) {
            return;
        }
        data.onPsychoExit(sp);
        if (data.miniMode) {
            equipChestGear(sp, data);
            if (countInventoryItem(sp, ModItems.ODM_BLADES) <= 0) {
                RoleUtils.insertOrDropItem(sp, new ItemStack(ModItems.ODM_BLADES));
            }
            setSwitchGlint(sp, true);
        } else {
            unequipChestGear(sp, data);
            SREItemUtils.clearItem(sp, ModItems.ODM_BLADES);
            setSwitchGlint(sp, false);
        }
        sp.inventoryMenu.broadcastChanges();
    }

    // ───────────────────────── 状态与装备判定 ─────────────────────────

    /** 双端判定实体是否为存活中的微型调查兵。 */
    public static boolean isOdmScout(@Nullable Entity entity) {
        if (!(entity instanceof Player player) || player.level() == null) {
            return false;
        }
        if (!player.isAlive() || player.isSpectator()) {
            return false;
        }
        SREGameWorldComponent game = SREGameWorldComponent.KEY.get(player.level());
        return game != null && game.isRole(player, ModRoles.ODM_SCOUT);
    }

    /** 双端判定是否正处于疯魔特异态。 */
    public static boolean isPsychoActive(@Nullable Entity entity) {
        if (!isOdmScout(entity)) {
            return false;
        }
        SREPlayerPsychoComponent psycho = SREPlayerPsychoComponent.KEY.get((Player) entity);
        return psycho != null && psycho.getPsychoTicks() > 0;
    }

    /** 是否已开启小型立体机动模式（疯魔态下恢复正常体型，不再放大受击盒）。 */
    public static boolean isTinyOdmActive(@Nullable Entity entity) {
        if (!isOdmScout(entity) || isPsychoActive(entity)) {
            return false;
        }
        OdmScoutRoleData data = RoleData.getNullable(OdmScoutRoleData.class, (Player) entity);
        return data != null && (data.miniMode || (data.transformTicks > 0 && data.transformToMini));
    }

    /** 胸口是否装备了立体机动装置。 */
    public static boolean hasChestOdmGear(@Nullable Player player) {
        return player != null && player.getItemBySlot(EquipmentSlot.CHEST).is(ModItems.ODM_GEAR);
    }

    /** 双端判定是否具备使用胸口立体机动装置发射钢索/空中微操的条件。 */
    public static boolean canUseOdmGear(@Nullable Player player) {
        if (!isOdmScout(player) || !hasChestOdmGear(player)) {
            return false;
        }
        OdmScoutRoleData data = RoleData.getNullable(OdmScoutRoleData.class, player);
        return data != null && data.transformTicks == 0 && (data.miniMode || isPsychoActive(player));
    }

    private static void equipChestGear(ServerPlayer sp, OdmScoutRoleData data) {
        ItemStack chest = sp.getItemBySlot(EquipmentSlot.CHEST);
        boolean alreadyEquipped = chest.is(ModItems.ODM_GEAR);
        if (!alreadyEquipped) {
            data.savedChestItem = chest.isEmpty() ? ItemStack.EMPTY : chest.copy();
        }
        // SREItemUtils.clearItem 会遍历包含 armor 在内的全部 compartments，不能在穿戴后直接调用
        clearNonChestOdmGear(sp);
        if (!alreadyEquipped) {
            sp.setItemSlot(EquipmentSlot.CHEST, new ItemStack(ModItems.ODM_GEAR));
            sp.inventoryMenu.broadcastChanges();
        }
    }

    private static void clearNonChestOdmGear(ServerPlayer sp) {
        boolean removed = false;
        var inv = sp.getInventory();
        for (int i = 0; i < inv.items.size(); i++) {
            if (inv.items.get(i).is(ModItems.ODM_GEAR)) {
                inv.items.set(i, ItemStack.EMPTY);
                removed = true;
            }
        }
        for (int i = 0; i < inv.offhand.size(); i++) {
            if (inv.offhand.get(i).is(ModItems.ODM_GEAR)) {
                inv.offhand.set(i, ItemStack.EMPTY);
                removed = true;
            }
        }
        int chestIdx = EquipmentSlot.CHEST.getIndex();
        for (int i = 0; i < inv.armor.size(); i++) {
            if (i != chestIdx && inv.armor.get(i).is(ModItems.ODM_GEAR)) {
                inv.armor.set(i, ItemStack.EMPTY);
                removed = true;
            }
        }
        var craftSlots = sp.inventoryMenu.getCraftSlots();
        for (int i = 0; i < craftSlots.getContainerSize(); i++) {
            if (craftSlots.getItem(i).is(ModItems.ODM_GEAR)) {
                craftSlots.setItem(i, ItemStack.EMPTY);
                removed = true;
            }
        }
        if (sp.containerMenu.getCarried().is(ModItems.ODM_GEAR)) {
            sp.containerMenu.setCarried(ItemStack.EMPTY);
            removed = true;
        }
        if (sp.inventoryMenu != sp.containerMenu && sp.inventoryMenu.getCarried().is(ModItems.ODM_GEAR)) {
            sp.inventoryMenu.setCarried(ItemStack.EMPTY);
            removed = true;
        }
        if (removed) {
            sp.containerMenu.broadcastChanges();
            sp.inventoryMenu.slotsChanged(inv);
        }
    }

    private static void unequipChestGear(ServerPlayer sp, OdmScoutRoleData data) {
        if (sp.getItemBySlot(EquipmentSlot.CHEST).is(ModItems.ODM_GEAR)) {
            sp.setItemSlot(EquipmentSlot.CHEST,
                    data.savedChestItem.isEmpty() ? ItemStack.EMPTY : data.savedChestItem.copy());
        }
        data.savedChestItem = ItemStack.EMPTY;
        SREItemUtils.clearItem(sp, ModItems.ODM_GEAR);
    }

    private static int countInventoryItem(ServerPlayer sp, Item item) {
        int count = 0;
        for (int i = 0; i < sp.getInventory().getContainerSize(); i++) {
            ItemStack s = sp.getInventory().getItem(i);
            if (s.is(item)) {
                count += s.getCount();
            }
        }
        return count;
    }

    // ───────────────────────── 开关变身 ─────────────────────────

    /** 右键立体机动开关：播放动画并切换正常人形 / 小型立体机动模式。 */
    public static InteractionResultHolder<ItemStack> useOdmSwitch(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!(player instanceof ServerPlayer sp) || !(level instanceof ServerLevel serverLevel)) {
            return InteractionResultHolder.sidedSuccess(stack, level.isClientSide());
        }
        if (!GameUtils.isPlayerAliveAndSurvival(sp) || !isOdmScout(sp)) {
            return InteractionResultHolder.fail(stack);
        }
        if (isPsychoActive(sp)) {
            sp.displayClientMessage(Component.translatable("message.noellesroles.odm_scout.psycho_locked")
                    .withStyle(ChatFormatting.RED), true);
            return InteractionResultHolder.fail(stack);
        }
        if (sp.getCooldowns().isOnCooldown(ModItems.ODM_SWITCH)) {
            return InteractionResultHolder.fail(stack);
        }
        OdmScoutRoleData data = RoleData.getNullable(OdmScoutRoleData.class, sp);
        if (data == null || data.transformTicks > 0) {
            return InteractionResultHolder.fail(stack);
        }

        boolean toMini = !data.miniMode;
        if (!toMini && !canStandNormal(sp)) {
            sp.displayClientMessage(Component.translatable("message.noellesroles.odm_scout.no_space")
                    .withStyle(ChatFormatting.RED), true);
            return InteractionResultHolder.fail(stack);
        }

        data.beginTransform(sp, toMini);
        serverLevel.playSound(null, sp.getX(), sp.getY(), sp.getZ(), SoundEvents.IRON_TRAPDOOR_CLOSE,
                SoundSource.PLAYERS, 0.9F, toMini ? 1.35F : 0.85F);
        serverLevel.playSound(null, sp.getX(), sp.getY(), sp.getZ(), SoundEvents.PISTON_EXTEND,
                SoundSource.PLAYERS, 0.7F, toMini ? 1.4F : 0.9F);
        ParticleFx.sendCustom(serverLevel, SWITCH_FX, sp.getBoundingBox().getCenter(), 16,
                toMini ? 1.0F : 0.0F);
        sp.swing(hand, true);
        return InteractionResultHolder.consume(stack);
    }

    private static boolean canStandNormal(ServerPlayer sp) {
        Vec3 pos = sp.position();
        AABB normalBox = new AABB(pos.x - 0.3D, pos.y, pos.z - 0.3D,
                pos.x + 0.3D, pos.y + 1.8D, pos.z + 0.3D).deflate(1.0E-4D);
        return sp.serverLevel().noCollision(sp, normalBox);
    }

    /** 开关动画结束时完成模式切换、胸口穿戴立体机动与双刃同步。 */
    public static void finishTransform(ServerPlayer sp, OdmScoutRoleData data, boolean toMini) {
        data.miniMode = toMini;
        data.miniModeTicks = toMini ? OdmScoutPhysics.MINI_MODE_TICKS : 0;
        data.autoTransform = false;
        if (toMini) {
            data.ensureMiniScale(sp);
            equipChestGear(sp, data);
            if (countInventoryItem(sp, ModItems.ODM_BLADES) <= 0) {
                RoleUtils.insertOrDropItem(sp, new ItemStack(ModItems.ODM_BLADES));
            }
            setSwitchGlint(sp, true);
            sp.displayClientMessage(Component.translatable("message.noellesroles.odm_scout.mode_mini")
                    .withStyle(ChatFormatting.GREEN), true);
        } else {
            sp.getCooldowns().addCooldown(ModItems.ODM_SWITCH, OdmScoutPhysics.SWITCH_COOLDOWN_TICKS);
            data.stopGrapple(sp, false);
            data.removeScale(sp);
            unequipChestGear(sp, data);
            SREItemUtils.clearItem(sp, ModItems.ODM_BLADES);
            setSwitchGlint(sp, false);
            sp.displayClientMessage(Component.translatable("message.noellesroles.odm_scout.mode_normal")
                    .withStyle(ChatFormatting.YELLOW), true);
        }
        sp.inventoryMenu.broadcastChanges();
        data.sync();
    }

    private static void setSwitchGlint(ServerPlayer sp, boolean glowing) {
        for (int i = 0; i < sp.getInventory().getContainerSize(); i++) {
            ItemStack item = sp.getInventory().getItem(i);
            if (item.is(ModItems.ODM_SWITCH)) {
                item.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, glowing ? Boolean.TRUE : null);
            }
        }
    }

    // ───────────────────────── 立体机动发射与突袭 ─────────────────────────

    /** 右键双刃武器触发胸口立体机动装置：32 格双钢索瞬发锚定，空射脱索。 */
    public static InteractionResultHolder<ItemStack> useOdmGear(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!(player instanceof ServerPlayer sp) || !(level instanceof ServerLevel serverLevel)) {
            return InteractionResultHolder.consume(stack);
        }
        if (!GameUtils.isPlayerAliveAndSurvival(sp) || !isOdmScout(sp)) {
            return InteractionResultHolder.fail(stack);
        }
        OdmScoutRoleData data = RoleData.getNullable(OdmScoutRoleData.class, sp);
        if (data == null || data.transformTicks > 0 || (!data.miniMode && !isPsychoActive(sp))) {
            sp.displayClientMessage(Component.translatable("message.noellesroles.odm_scout.need_mini_mode")
                    .withStyle(ChatFormatting.RED), true);
            return InteractionResultHolder.fail(stack);
        }
        if (!hasChestOdmGear(sp)) {
            sp.displayClientMessage(Component.translatable("message.noellesroles.odm_scout.need_chest_gear")
                    .withStyle(ChatFormatting.RED), true);
            return InteractionResultHolder.fail(stack);
        }

        Vec3 eye = sp.getEyePosition();
        Vec3 view = sp.getViewVector(1.0F).normalize();
        Vec3 aim = eye.add(view.scale(OdmScoutPhysics.GRAPPLE_RANGE));
        BlockHitResult hit = serverLevel.clip(new ClipContext(eye, aim, ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE, sp));
        if (hit.getType() == HitResult.Type.MISS) {
            if (data.grappling) {
                data.lastOdmUseGameTime = serverLevel.getGameTime();
                data.stopGrapple(sp, true);
                serverLevel.playSound(null, sp.getX(), sp.getY(), sp.getZ(), SoundEvents.CHAIN_PLACE,
                        SoundSource.PLAYERS, 0.7F, 1.35F);
                return InteractionResultHolder.consume(stack);
            }
            sp.displayClientMessage(Component.translatable("message.noellesroles.odm_scout.no_anchor")
                    .withStyle(ChatFormatting.RED), true);
            return InteractionResultHolder.fail(stack);
        }

        if (data.infiniteGasTicks <= 0 && data.gas < OdmScoutPhysics.LAUNCH_GAS_COST) {
            sp.displayClientMessage(Component.translatable("message.noellesroles.odm_scout.no_gas")
                    .withStyle(ChatFormatting.RED), true);
            return InteractionResultHolder.fail(stack);
        }

        if (data.infiniteGasTicks <= 0) {
            data.gas = Math.max(0.0F, data.gas - OdmScoutPhysics.LAUNCH_GAS_COST);
        }

        Vec3 centerHit = hit.getLocation();
        double rightLen = Math.hypot(view.x, view.z);
        Vec3 right = rightLen > 1.0E-4D
                ? new Vec3(-view.z / rightLen, 0.0D, view.x / rightLen)
                : new Vec3(1.0D, 0.0D, 0.0D);

        Vec3 leftAnchor = resolveSideAnchor(serverLevel, sp, eye, centerHit, right.scale(-0.6D), right.scale(-0.35D));
        Vec3 rightAnchor = resolveSideAnchor(serverLevel, sp, eye, centerHit, right.scale(0.6D), right.scale(0.35D));

        data.lastOdmUseGameTime = serverLevel.getGameTime();
        data.startGrapple(sp, leftAnchor, rightAnchor);
        SkillMotion.play(sp, Gesture.PULL);
        serverLevel.playSound(null, eye.x, eye.y, eye.z, SoundEvents.CROSSBOW_SHOOT,
                SoundSource.PLAYERS, 0.85F, 1.45F);
        serverLevel.playSound(null, centerHit.x, centerHit.y, centerHit.z, SoundEvents.CHAIN_PLACE,
                SoundSource.PLAYERS, 0.7F, 1.25F);
        return InteractionResultHolder.consume(stack);
    }

    private static Vec3 resolveSideAnchor(ServerLevel level, ServerPlayer player, Vec3 eye, Vec3 centerHit,
            Vec3 probeOffset, Vec3 fallbackOffset) {
        Vec3 probeTarget = centerHit.add(probeOffset);
        Vec3 extended = eye.add(probeTarget.subtract(eye).normalize().scale(eye.distanceTo(probeTarget) + 1.2D));
        BlockHitResult sideHit = level.clip(new ClipContext(eye, extended, ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE, player));
        if (sideHit.getType() == HitResult.Type.BLOCK
                && sideHit.getLocation().distanceToSqr(centerHit) <= 4.0D) {
            return sideHit.getLocation();
        }
        return centerHit.add(fallbackOffset);
    }

    /** 唯一主动技能（瓦斯突袭）：高速喷射突进并赋予 4 秒旋风利刃强化。 */
    public static boolean triggerGasSurge(RoleSkillContext ctx) {
        ServerPlayer sp = ctx.player();
        if (!GameUtils.isPlayerAliveAndSurvival(sp) || !isOdmScout(sp)) {
            return false;
        }
        OdmScoutRoleData data = RoleData.getNullable(OdmScoutRoleData.class, sp);
        if (data == null || data.transformTicks > 0 || (!data.miniMode && !isPsychoActive(sp))) {
            sp.displayClientMessage(Component.translatable("message.noellesroles.odm_scout.need_mini_mode")
                    .withStyle(ChatFormatting.RED), true);
            return false;
        }
        if (!hasChestOdmGear(sp)) {
            sp.displayClientMessage(Component.translatable("message.noellesroles.odm_scout.need_chest_gear")
                    .withStyle(ChatFormatting.RED), true);
            return false;
        }
        if (data.infiniteGasTicks <= 0 && data.gas < OdmScoutPhysics.SURGE_GAS_COST) {
            sp.displayClientMessage(Component.translatable("message.noellesroles.odm_scout.no_gas")
                    .withStyle(ChatFormatting.RED), true);
            return false;
        }
        Vec3 look = sp.getViewVector(1.0F).normalize();
        Vec3 boostVel = look.scale(1.40D).add(0.0D, 0.15D, 0.0D);
        data.activateSurge(sp, boostVel);
        sp.serverLevel().playSound(null, sp.getX(), sp.getY(), sp.getZ(), SoundEvents.BREEZE_SHOOT,
                SoundSource.PLAYERS, 0.95F, 1.3F);
        sp.serverLevel().playSound(null, sp.getX(), sp.getY(), sp.getZ(), SoundEvents.FIREWORK_ROCKET_LAUNCH,
                SoundSource.PLAYERS, 0.6F, 1.45F);
        return true;
    }

    // ───────────────────────── 左键斩杀、Shift+左键刃舞与疯魔连招 ─────────────────────────

    /**
     * 调查兵团双刃统一左键入口（由 {@code onServerAttack} 与挥手包共享，同 tick 去重）。
     * 不写入原版 ItemCooldown，确保 10 秒击杀冷却绝不阻断右键立体机动。
     */
    public static void handleBladeLeftClick(ServerPlayer sp, @Nullable Entity directTarget) {
        if (!GameUtils.isPlayerAliveAndSurvival(sp) || !isOdmScout(sp)) {
            return;
        }
        OdmScoutRoleData data = RoleData.getNullable(OdmScoutRoleData.class, sp);
        boolean psycho = isPsychoActive(sp);
        if (data == null || data.transformTicks > 0 || (!data.miniMode && !psycho)) {
            return;
        }

        long now = sp.level().getGameTime();
        if (directTarget == null) {
            if (now - data.lastOdmUseGameTime <= 2L) {
                return;
            }
            if (now - data.lastDirectAttackGameTime <= 1L) {
                return;
            }
        } else {
            data.lastDirectAttackGameTime = now;
        }
        if (data.lastSwingGameTime == now) {
            return;
        }
        data.lastSwingGameTime = now;

        if (!psycho && data.isOnBladeCooldown(now)) {
            int remainSec = data.getBladeCooldownRemainingSeconds(now);
            if (remainSec > 1) {
                sp.displayClientMessage(Component.translatable(
                        "message.noellesroles.odm_scout.kill_cooldown", String.format("%d", remainSec))
                        .withStyle(ChatFormatting.RED), true);
            }
            return;
        }
        if (psycho && !sp.isShiftKeyDown() && data.isOnPsychoSwingCooldown(now)) {
            return;
        }

        if (sp.isShiftKeyDown()) {
            tryShiftBladeDance(sp, data, psycho, now);
            return;
        }

        if (psycho) {
            executePsychoCombo(sp, data, directTarget);
            return;
        }

        executeNormalBladeSlash(sp, data, directTarget);
    }

    private static void tryShiftBladeDance(ServerPlayer sp, OdmScoutRoleData data, boolean psycho, long now) {
        if (data.isOnBladeDanceCooldown(now)) {
            sp.displayClientMessage(Component.translatable(
                    "message.noellesroles.odm_scout.dance_cooldown",
                    String.format("%d", data.getBladeDanceCooldownRemainingSeconds(now)))
                    .withStyle(ChatFormatting.RED), true);
            return;
        }
        if (data.infiniteGasTicks <= 0 && data.gas < OdmScoutPhysics.BLADE_DANCE_GAS_COST) {
            sp.displayClientMessage(Component.translatable("message.noellesroles.odm_scout.no_gas")
                    .withStyle(ChatFormatting.RED), true);
            return;
        }
        int cd = psycho ? OdmScoutPhysics.BLADE_DANCE_COOLDOWN_TICKS / 2 : OdmScoutPhysics.BLADE_DANCE_COOLDOWN_TICKS;
        data.startBladeDance(sp, cd);
        SkillMotion.play(sp, Gesture.SLASH);
    }

    /** 执行一轮 Shift+左键回旋刃舞脉冲斩击。 */
    public static void performBladeDancePulse(ServerPlayer sp, OdmScoutRoleData data, boolean firstPulse) {
        boolean psycho = isPsychoActive(sp);
        if (!GameUtils.isPlayerAliveAndSurvival(sp) || (!data.miniMode && !psycho)) {
            return;
        }
        ServerLevel level = sp.serverLevel();
        Vec3 center = sp.getBoundingBox().getCenter();
        Vec3 look = sp.getViewVector(1.0F).normalize();
        ParticleFx.sendCustom(level, BLADE_DANCE_FX, center, 10,
                (float) look.x, (float) look.y, (float) look.z, psycho ? 1.0F : 0.0F);
        level.playSound(null, sp.getX(), sp.getY(), sp.getZ(), SoundEvents.PLAYER_ATTACK_SWEEP,
                SoundSource.PLAYERS, 1.0F, 1.35F);
        level.playSound(null, sp.getX(), sp.getY(), sp.getZ(), NRSounds.KATANA_PARRY_2,
                SoundSource.PLAYERS, 0.85F, 1.25F);

        int dmg = OdmScoutPhysics.resolveBladeDanceDamage(firstPulse, data.sharpBladeTicks > 0, psycho);
        SREGameWorldComponent game = SREGameWorldComponent.KEY.get(level);

        for (ServerPlayer target : level.players()) {
            if (target == sp || !GameUtils.isPlayerAliveAndSurvival(target)) {
                continue;
            }
            if (game != null && game.isKillerTeam(target)) {
                continue;
            }
            Vec3 targetCenter = target.getBoundingBox().getCenter();
            double distSq = center.distanceToSqr(targetCenter);
            if (distSq > BLADE_DANCE_RANGE * BLADE_DANCE_RANGE) {
                continue;
            }
            BlockHitResult wall = level.clip(new ClipContext(center, targetCenter,
                    ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, sp));
            if (wall.getType() == HitResult.Type.BLOCK
                    && wall.getLocation().distanceToSqr(center) + 0.15D < distSq) {
                continue;
            }
            boolean hit = DreamHealthComponent.KEY.get(target).hurt(sp, dmg, DEATH_REASON);
            if (hit && GameUtils.isPlayerAliveAndSurvival(target)) {
                SpecialWeaponHitFeedback.hit(sp, target);
                target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 30, 0, false, true, true));
            }
        }

        AABB dummyBox = sp.getBoundingBox().inflate(BLADE_DANCE_RANGE);
        for (TrainDummyEntity dummy : level.getEntitiesOfClass(TrainDummyEntity.class, dummyBox)) {
            if (dummy.canReceiveHits()
                    && center.distanceToSqr(dummy.getBoundingBox().getCenter()) <= BLADE_DANCE_RANGE * BLADE_DANCE_RANGE) {
                TrainDummyCombat.applyVirtualDamage(dummy, sp, dmg, DEATH_REASON, false, false);
            }
        }
    }

    private static void executeNormalBladeSlash(ServerPlayer sp, OdmScoutRoleData data,
            @Nullable Entity directTarget) {
        ServerLevel serverLevel = sp.serverLevel();
        Vec3 look = sp.getViewVector(1.0F).normalize();
        boolean aerial = !sp.onGround() || sp.getDeltaMovement().lengthSqr() >= 0.16D;
        if (!sp.onGround()) {
            Vec3 lunge = sp.getDeltaMovement().scale(0.55D).add(look.scale(0.50D));
            sp.setDeltaMovement(lunge);
            sp.hurtMarked = true;
            sp.fallDistance = 0.0F;
            sp.connection.send(new ClientboundSetEntityMotionPacket(sp));
        }

        boolean surgeActive = data.surgeBuffTicks > 0;
        float slashStyle = surgeActive ? 2.0F : data.nextSlashStyleParity();
        Vec3 slashCenter = sp.getEyePosition().add(look.scale(1.1D));
        ParticleFx.sendCustom(serverLevel, SLASH_FX, slashCenter, 8,
                (float) look.x, (float) look.y, (float) look.z, slashStyle);
        serverLevel.playSound(null, sp.getX(), sp.getY(), sp.getZ(), SoundEvents.PLAYER_ATTACK_SWEEP,
                SoundSource.PLAYERS, 0.9F, 1.25F);
        serverLevel.playSound(null, sp.getX(), sp.getY(), sp.getZ(), NRSounds.KATANA_PARRY_2,
                SoundSource.PLAYERS, 0.7F, 1.35F);

        Entity target = resolveDirectOrConeTarget(sp, serverLevel, look, directTarget, BLADE_SLASH_RANGE);
        if (target == null) {
            if (!sp.isCreative()) {
                data.setBladeCooldown(sp, BLADE_MISS_COOLDOWN_TICKS);
            }
            return;
        }

        int damage = OdmScoutPhysics.resolveBladeDamage(aerial, surgeActive, data.sharpBladeTicks > 0, false);
        boolean hit = applyVirtualBladeDamage(sp, target, damage, 0.35D);

        if (hit) {
            if (surgeActive) {
                data.surgeBuffTicks = 0;
                data.sync();
                serverLevel.playSound(null, sp.getX(), sp.getY(), sp.getZ(),
                        NRSounds.KATANA_PARRY_1, SoundSource.PLAYERS, 1.0F, 1.4F);
            }
            if (!sp.onGround()) {
                Vec3 vel = sp.getDeltaMovement();
                sp.setDeltaMovement(vel.x, Math.max(vel.y, 0.34D), vel.z);
                sp.hurtMarked = true;
                sp.fallDistance = 0.0F;
                sp.connection.send(new ClientboundSetEntityMotionPacket(sp));
            }
            if (!sp.isCreative()) {
                data.setBladeCooldown(sp, BLADE_HIT_COOLDOWN_TICKS);
            }
        } else if (!sp.isCreative()) {
            data.setBladeCooldown(sp, BLADE_MISS_COOLDOWN_TICKS);
        }
    }

    /** 疯魔模式三段左键连招：横斩(5) -> 交叉突刺(6) -> 旋风重劈群攻(9)。 */
    private static void executePsychoCombo(ServerPlayer sp, OdmScoutRoleData data, @Nullable Entity directTarget) {
        ServerLevel serverLevel = sp.serverLevel();
        Vec3 look = sp.getViewVector(1.0F).normalize();
        int step = Math.floorMod(data.psychoComboStep, 3);
        boolean surgeActive = data.surgeBuffTicks > 0;
        int damage = OdmScoutPhysics.resolvePsychoComboDamage(step, surgeActive, data.sharpBladeTicks > 0);

        if (step == 1) {
            Vec3 dash = look.scale(0.85D).add(0.0D, 0.08D, 0.0D);
            sp.setDeltaMovement(dash);
            sp.hurtMarked = true;
            sp.fallDistance = 0.0F;
            sp.connection.send(new ClientboundSetEntityMotionPacket(sp));
        }

        Vec3 slashCenter = sp.getEyePosition().add(look.scale(1.25D));
        if (step == 2) {
            ParticleFx.sendCustom(serverLevel, BLADE_DANCE_FX, slashCenter, 10,
                    (float) look.x, (float) look.y, (float) look.z, 1.0F);
        } else {
            ParticleFx.sendCustom(serverLevel, SLASH_FX, slashCenter, 8,
                    (float) look.x, (float) look.y, (float) look.z, 3.0F + step);
        }
        serverLevel.playSound(null, sp.getX(), sp.getY(), sp.getZ(), SoundEvents.PLAYER_ATTACK_SWEEP,
                SoundSource.PLAYERS, 1.0F, 1.05F + step * 0.15F);
        serverLevel.playSound(null, sp.getX(), sp.getY(), sp.getZ(),
                step == 2 ? NRSounds.KATANA_PARRY_1 : NRSounds.KATANA_PARRY_2,
                SoundSource.PLAYERS, 0.85F, 1.25F);

        boolean anyHit = false;
        if (step == 2) {
            List<Entity> targets = findSweepTargets(sp, serverLevel, look, 4.2D);
            for (Entity t : targets) {
                if (applyVirtualBladeDamage(sp, t, damage, 0.65D)) {
                    anyHit = true;
                }
            }
        } else {
            Entity target = resolveDirectOrConeTarget(sp, serverLevel, look, directTarget, 4.0D);
            if (target != null) {
                anyHit = applyVirtualBladeDamage(sp, target, damage, step == 1 ? 0.45D : 0.30D);
            }
        }

        if (anyHit) {
            if (surgeActive) {
                data.surgeBuffTicks = 0;
            }
            data.advancePsychoCombo(sp);
            int nextCd = step == 2 ? 10 : 6;
            data.setPsychoSwingCooldown(sp, nextCd);
        } else {
            data.resetPsychoCombo();
            data.setPsychoSwingCooldown(sp, 6);
        }
    }

    private static boolean applyVirtualBladeDamage(ServerPlayer attacker, Entity targetEntity,
            int damage, double knockback) {
        if (targetEntity instanceof ServerPlayer target) {
            boolean hit = DreamHealthComponent.KEY.get(target).hurt(attacker, damage, DEATH_REASON);
            if (hit && GameUtils.isPlayerAliveAndSurvival(target)) {
                SpecialWeaponHitFeedback.hit(attacker, target);
                SpecialWeaponHitFeedback.knockback(target, knockback,
                        attacker.getX() - target.getX(), attacker.getZ() - target.getZ());
            }
            return hit;
        }
        if (targetEntity instanceof TrainDummyEntity dummy && dummy.canReceiveHits()) {
            return TrainDummyCombat.applyVirtualDamage(dummy, attacker, damage, DEATH_REASON, false, false);
        }
        return false;
    }

    @Nullable
    private static Entity resolveDirectOrConeTarget(ServerPlayer attacker, ServerLevel level, Vec3 look,
            @Nullable Entity directTarget, double range) {
        SREGameWorldComponent game = SREGameWorldComponent.KEY.get(level);
        if (directTarget != null && attacker.distanceToSqr(directTarget) <= range * range) {
            if (directTarget instanceof ServerPlayer tp && tp != attacker
                    && GameUtils.isPlayerAliveAndSurvival(tp)
                    && (game == null || !game.isKillerTeam(tp))) {
                return tp;
            }
            if (directTarget instanceof TrainDummyEntity dummy && dummy.canReceiveHits()) {
                return dummy;
            }
        }
        return findBladeSlashTarget(attacker, level, look, range);
    }

    @Nullable
    private static Entity findBladeSlashTarget(ServerPlayer attacker, ServerLevel level, Vec3 look, double range) {
        Vec3 eye = attacker.getEyePosition();
        SREGameWorldComponent game = SREGameWorldComponent.KEY.get(level);
        Entity best = null;
        double bestDistSq = range * range;

        for (ServerPlayer candidate : level.players()) {
            if (candidate == attacker || !GameUtils.isPlayerAliveAndSurvival(candidate)) {
                continue;
            }
            if (game != null && game.isKillerTeam(candidate)) {
                continue;
            }
            Vec3 targetCenter = candidate.getBoundingBox().getCenter();
            double distSq = eye.distanceToSqr(targetCenter);
            if (distSq > bestDistSq) {
                continue;
            }
            double dist = Math.sqrt(distSq);
            Vec3 dir = dist > 1.0E-4D ? targetCenter.subtract(eye).scale(1.0D / dist) : look;
            if (dist > 1.7D && dir.dot(look) < 0.40D) {
                continue;
            }
            BlockHitResult wall = level.clip(new ClipContext(eye, targetCenter, ClipContext.Block.COLLIDER,
                    ClipContext.Fluid.NONE, attacker));
            if (wall.getType() == HitResult.Type.BLOCK
                    && wall.getLocation().distanceToSqr(eye) + 0.15D < distSq) {
                continue;
            }
            best = candidate;
            bestDistSq = distSq;
        }

        if (best == null) {
            for (TrainDummyEntity dummy : level.getEntitiesOfClass(TrainDummyEntity.class,
                    attacker.getBoundingBox().inflate(range))) {
                if (!dummy.canReceiveHits()) {
                    continue;
                }
                double distSq = eye.distanceToSqr(dummy.getBoundingBox().getCenter());
                if (distSq <= bestDistSq) {
                    best = dummy;
                    bestDistSq = distSq;
                }
            }
        }
        return best;
    }

    private static List<Entity> findSweepTargets(ServerPlayer attacker, ServerLevel level, Vec3 look, double range) {
        Vec3 eye = attacker.getEyePosition();
        SREGameWorldComponent game = SREGameWorldComponent.KEY.get(level);
        List<Entity> out = new ArrayList<>();
        double rangeSq = range * range;

        for (ServerPlayer candidate : level.players()) {
            if (candidate == attacker || !GameUtils.isPlayerAliveAndSurvival(candidate)) {
                continue;
            }
            if (game != null && game.isKillerTeam(candidate)) {
                continue;
            }
            Vec3 center = candidate.getBoundingBox().getCenter();
            double distSq = eye.distanceToSqr(center);
            if (distSq > rangeSq) {
                continue;
            }
            double dist = Math.sqrt(distSq);
            Vec3 dir = dist > 1.0E-4D ? center.subtract(eye).scale(1.0D / dist) : look;
            if (dist > 2.2D && dir.dot(look) < 0.25D) {
                continue;
            }
            BlockHitResult wall = level.clip(new ClipContext(eye, center, ClipContext.Block.COLLIDER,
                    ClipContext.Fluid.NONE, attacker));
            if (wall.getType() == HitResult.Type.BLOCK
                    && wall.getLocation().distanceToSqr(eye) + 0.15D < distSq) {
                continue;
            }
            out.add(candidate);
        }

        for (TrainDummyEntity dummy : level.getEntitiesOfClass(TrainDummyEntity.class,
                attacker.getBoundingBox().inflate(range))) {
            if (dummy.canReceiveHits() && eye.distanceToSqr(dummy.getBoundingBox().getCenter()) <= rangeSq) {
                out.add(dummy);
            }
        }
        return out;
    }

    /** 接收客户端挂索脱索、空格加压与空中微喷状态。 */
    public static void handleInput(ServerPlayer player, OdmScoutInputC2SPacket packet) {
        if (!GameUtils.isPlayerAliveAndSurvival(player) || !isOdmScout(player)) {
            return;
        }
        OdmScoutRoleData data = RoleData.getNullable(OdmScoutRoleData.class, player);
        if (data != null) {
            data.handleClientInput(player, packet.detach(), packet.boostHold(), packet.airHop());
        }
    }

    // ───────────────────────── 小型模式受击扩大 ─────────────────────────

    /**
     * 仅在非疯魔的小型立体机动模式下放大受击判定。
     */
    @Nullable
    public static EntityHitResult findExpandedHit(Level level, Entity shooter, Vec3 start, Vec3 end,
            AABB searchBox, Predicate<Entity> filter, double maxDistSqr) {
        if (level == null || shooter == null || filter == null) {
            return null;
        }
        boolean gun = shooter instanceof Player player && isGun(player.getMainHandItem());
        AABB padded = searchBox.inflate(gun ? OdmScoutPhysics.GUN_HURTBOX_WIDTH / 2 : OdmScoutPhysics.HURTBOX_SEARCH_PAD);
        List<Entity> candidates = level.getEntities(shooter, padded,
                entity -> isTinyOdmActive(entity) && filter.test(entity));
        if (candidates.isEmpty()) {
            return null;
        }

        Entity bestEntity = null;
        Vec3 bestPos = null;
        double bestDistSq = maxDistSqr;

        for (Entity candidate : candidates) {
            AABB expanded = gun ? OdmScoutPhysics.gunHurtbox(candidate.getBoundingBox())
                    : OdmScoutPhysics.expandedHurtbox(candidate.getBoundingBox());
            Optional<Vec3> hitOpt = expanded.contains(start)
                    ? Optional.of(start)
                    : expanded.clip(start, end);
            if (hitOpt.isEmpty()) {
                continue;
            }
            Vec3 hitPos = hitOpt.get();
            double distSq = start.distanceToSqr(hitPos);
            if (distSq > bestDistSq) {
                continue;
            }
            Vec3 targetCenter = candidate.getBoundingBox().getCenter();
            BlockHitResult wall = level.clip(new ClipContext(start, targetCenter,
                    ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, shooter));
            if (wall.getType() == HitResult.Type.BLOCK
                    && wall.getLocation().distanceTo(start) + 0.35D < start.distanceTo(targetCenter)) {
                continue;
            }
            bestDistSq = distSq;
            bestEntity = candidate;
            bestPos = hitPos;
        }

        return bestEntity != null ? new EntityHitResult(bestEntity, bestPos) : null;
    }

    /** 近战刀目标补检：仅在目标处于非疯魔的小型立体机动模式时扩展至宽范围。 */
    @Nullable
    public static EntityHitResult findExtendedKnifeTarget(Player user, double range) {
        if (user == null || user.level() == null) {
            return null;
        }
        HitResult rayHit = ProjectileUtil.getHitResultOnViewVector(user,
                entity -> isTinyOdmActive(entity) && GameUtils.isPlayerAliveAndSurvival((Player) entity), range);
        if (rayHit instanceof EntityHitResult entityHit) {
            return entityHit;
        }

        Vec3 eye = user.getEyePosition();
        Vec3 look = user.getViewVector(1.0F).normalize();
        Level level = user.level();
        AABB box = user.getBoundingBox().inflate(range);
        List<Entity> candidates = level.getEntities(user, box,
                entity -> isTinyOdmActive(entity) && GameUtils.isPlayerAliveAndSurvival((Player) entity));

        Entity best = null;
        double bestDistSq = range * range;
        for (Entity candidate : candidates) {
            Vec3 center = candidate.getBoundingBox().getCenter();
            double distSq = eye.distanceToSqr(center);
            if (distSq > bestDistSq) {
                continue;
            }
            double dist = Math.sqrt(distSq);
            Vec3 dir = dist > 1.0E-4D ? center.subtract(eye).scale(1.0D / dist) : look;
            if (dist > 2.2D && dir.dot(look) < 0.55D) {
                continue;
            }
            BlockHitResult wall = level.clip(new ClipContext(eye, center,
                    ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, user));
            if (wall.getType() == HitResult.Type.BLOCK
                    && wall.getLocation().distanceTo(eye) + 0.35D < dist) {
                continue;
            }
            best = candidate;
            bestDistSq = distSq;
        }
        return best != null ? new EntityHitResult(best, best.getBoundingBox().getCenter()) : null;
    }

    private static boolean isGun(ItemStack stack) {
        return stack.is(io.wifi.starrailexpress.index.tag.TMMItemTags.GUNS)
                || stack.is(TMMItems.SNIPER_RIFLE)
                || io.wifi.starrailexpress.customitem.CustomItemRuntime.isKind(stack,
                        io.wifi.starrailexpress.customitem.CustomItemData.Kind.GUN);
    }
}
