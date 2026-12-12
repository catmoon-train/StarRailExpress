package org.agmas.noellesroles.role.vigilante;

import io.wifi.starrailexpress.api.NormalRole;
import io.wifi.starrailexpress.api.RoleSkill.RoleSkillContext;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.api.data.RoleData;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.game.ShopContent;
import io.wifi.starrailexpress.traindummy.TrainDummyCombat;
import io.wifi.starrailexpress.traindummy.TrainDummyEntity;
import io.wifi.starrailexpress.util.ParticleFx;
import io.wifi.starrailexpress.util.SREItemUtils;
import io.wifi.starrailexpress.util.ShopEntry;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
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

import java.util.List;
import java.util.Optional;
import java.util.function.Predicate;

/**
 * 微型调查兵（杀手阵营低概率职业）：
 * 平时为正常人形伪装，使用开关播放动画变身为 0.30 倍小型立体机动模式；
 * 依靠高机动双钢索、双刃与技能扣除目标虚拟生命，小型模式下被攻击时受击判定大幅扩大。
 */
public class OdmScoutRole extends NormalRole {
    public static final ResourceLocation DEATH_REASON = Noellesroles.id("odm_blades");
    public static final ResourceLocation SLASH_FX = Noellesroles.id("odm_blade_slash");
    public static final ResourceLocation SWITCH_FX = Noellesroles.id("odm_switch_burst");
    public static final ResourceLocation BLADE_DANCE_FX = Noellesroles.id("odm_blade_dance");

    public static final int GAS_REFILL_PRICE = 80;
    public static final int SHARP_BLADE_PRICE = 100;
    public static final int SWITCH_COOLDOWN_TICKS = 80;
    public static final int BLADE_MISS_COOLDOWN_TICKS = 9;
    public static final int BLADE_HIT_COOLDOWN_TICKS = 14;
    public static final double BLADE_SLASH_RANGE = 3.8D;
    public static final double BLADE_DANCE_RANGE = 3.8D;

    public OdmScoutRole(ResourceLocation identifier, int color, boolean isInnocent, boolean canUseKiller,
            SRERole.MoodType moodType, int maxSprintTime, boolean canSeeTime) {
        super(identifier, color, isInnocent, canUseKiller, moodType, maxSprintTime, canSeeTime);
        // 微型调查兵是新加入的职业，标记为测试中职业
        TestRoleHelper.markAsTestRole(this);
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
            data.transformTicks = 0;
            data.removeScale(sp);
        }
        SREItemUtils.clearItem(sp, ModItems.ODM_SWITCH);
        SREItemUtils.clearItem(sp, ModItems.ODM_GEAR);
        SREItemUtils.clearItem(sp, ModItems.ODM_BLADES);
    }

    @Override
    public List<ShopEntry> getShopEntries() {
        List<ShopEntry> shop = ShopContent.getDefaultKnifeEntries();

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

        return shop;
    }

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

    /** 是否已开启（或正在切换至）小型立体机动模式——仅在此状态下放大受击判定。 */
    public static boolean isTinyOdmActive(@Nullable Entity entity) {
        if (!isOdmScout(entity)) {
            return false;
        }
        OdmScoutRoleData data = RoleData.getNullable(OdmScoutRoleData.class, (Player) entity);
        return data != null && (data.miniMode || (data.transformTicks > 0 && data.transformToMini));
    }

    /** 右键立体机动开关：播放动画并切换正常人形 / 小型立体机动模式。 */
    public static InteractionResultHolder<ItemStack> useOdmSwitch(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!(player instanceof ServerPlayer sp) || !(level instanceof ServerLevel serverLevel)) {
            return InteractionResultHolder.sidedSuccess(stack, level.isClientSide());
        }
        if (!GameUtils.isPlayerAliveAndSurvival(sp) || !isOdmScout(sp)) {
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
        if (!sp.isCreative()) {
            sp.getCooldowns().addCooldown(ModItems.ODM_SWITCH, SWITCH_COOLDOWN_TICKS);
        }
        sp.swing(hand, true);
        return InteractionResultHolder.consume(stack);
    }

    private static boolean canStandNormal(ServerPlayer sp) {
        Vec3 pos = sp.position();
        AABB normalBox = new AABB(pos.x - 0.3D, pos.y, pos.z - 0.3D,
                pos.x + 0.3D, pos.y + 1.8D, pos.z + 0.3D).deflate(1.0E-4D);
        return sp.serverLevel().noCollision(sp, normalBox);
    }

    /** 开关动画结束时完成模式切换与装备同步。 */
    public static void finishTransform(ServerPlayer sp, OdmScoutRoleData data, boolean toMini) {
        data.miniMode = toMini;
        if (toMini) {
            data.ensureMiniScale(sp);
            SREItemUtils.clearItem(sp, ModItems.ODM_GEAR);
            SREItemUtils.clearItem(sp, ModItems.ODM_BLADES);
            RoleUtils.insertOrDropItem(sp, new ItemStack(ModItems.ODM_GEAR));
            RoleUtils.insertOrDropItem(sp, new ItemStack(ModItems.ODM_BLADES));
            setSwitchGlint(sp, true);
            sp.displayClientMessage(Component.translatable("message.noellesroles.odm_scout.mode_mini")
                    .withStyle(ChatFormatting.GREEN), true);
        } else {
            data.stopGrapple(sp, false);
            data.removeScale(sp);
            SREItemUtils.clearItem(sp, ModItems.ODM_GEAR);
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

    /** 右键立体机动装置：32 格双钢索瞬发锚定，支持空中随时换锚与空射脱索。 */
    public static InteractionResultHolder<ItemStack> useOdmGear(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!(player instanceof ServerPlayer sp) || !(level instanceof ServerLevel serverLevel)) {
            return InteractionResultHolder.sidedSuccess(stack, level.isClientSide());
        }
        if (!GameUtils.isPlayerAliveAndSurvival(sp) || !isOdmScout(sp)) {
            return InteractionResultHolder.fail(stack);
        }
        OdmScoutRoleData data = RoleData.getNullable(OdmScoutRoleData.class, sp);
        if (data == null || !data.miniMode || data.transformTicks > 0) {
            sp.displayClientMessage(Component.translatable("message.noellesroles.odm_scout.need_mini_mode")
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

        data.startGrapple(sp, leftAnchor, rightAnchor);
        serverLevel.playSound(null, eye.x, eye.y, eye.z, SoundEvents.CROSSBOW_SHOOT,
                SoundSource.PLAYERS, 0.85F, 1.45F);
        serverLevel.playSound(null, centerHit.x, centerHit.y, centerHit.z, SoundEvents.CHAIN_PLACE,
                SoundSource.PLAYERS, 0.7F, 1.25F);
        sp.swing(hand, true);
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

    /** 技能 1（瓦斯突袭）：高速喷射突进并赋予 4 秒旋风利刃强化。 */
    public static boolean triggerGasSurge(RoleSkillContext ctx) {
        ServerPlayer sp = ctx.player();
        if (!GameUtils.isPlayerAliveAndSurvival(sp) || !isOdmScout(sp)) {
            return false;
        }
        OdmScoutRoleData data = RoleData.getNullable(OdmScoutRoleData.class, sp);
        if (data == null || !data.miniMode || data.transformTicks > 0) {
            sp.displayClientMessage(Component.translatable("message.noellesroles.odm_scout.need_mini_mode")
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

    /** 技能 2（回旋刃舞）：消耗瓦斯原地/空中释放两段 360° 范围虚拟伤害斩击。 */
    public static boolean triggerBladeDance(RoleSkillContext ctx) {
        ServerPlayer sp = ctx.player();
        if (!GameUtils.isPlayerAliveAndSurvival(sp) || !isOdmScout(sp)) {
            return false;
        }
        OdmScoutRoleData data = RoleData.getNullable(OdmScoutRoleData.class, sp);
        if (data == null || !data.miniMode || data.transformTicks > 0) {
            sp.displayClientMessage(Component.translatable("message.noellesroles.odm_scout.need_mini_mode")
                    .withStyle(ChatFormatting.RED), true);
            return false;
        }
        if (data.infiniteGasTicks <= 0 && data.gas < OdmScoutPhysics.BLADE_DANCE_GAS_COST) {
            sp.displayClientMessage(Component.translatable("message.noellesroles.odm_scout.no_gas")
                    .withStyle(ChatFormatting.RED), true);
            return false;
        }
        data.startBladeDance();
        return true;
    }

    /** 执行一轮回旋刃舞脉冲斩击（由 OdmScoutRoleData 在第 1 / 第 7 tick 调用）。 */
    public static void performBladeDancePulse(ServerPlayer sp, OdmScoutRoleData data) {
        if (!GameUtils.isPlayerAliveAndSurvival(sp) || !data.miniMode) {
            return;
        }
        ServerLevel level = sp.serverLevel();
        Vec3 center = sp.getBoundingBox().getCenter();
        Vec3 look = sp.getViewVector(1.0F).normalize();
        ParticleFx.sendCustom(level, BLADE_DANCE_FX, center, 10,
                (float) look.x, (float) look.y, (float) look.z);
        level.playSound(null, sp.getX(), sp.getY(), sp.getZ(), SoundEvents.PLAYER_ATTACK_SWEEP,
                SoundSource.PLAYERS, 1.0F, 1.35F);
        level.playSound(null, sp.getX(), sp.getY(), sp.getZ(), NRSounds.KATANA_PARRY_2,
                SoundSource.PLAYERS, 0.85F, 1.25F);

        int dmg = OdmScoutPhysics.BLADE_DANCE_TICK_DAMAGE
                + (data.sharpBladeTicks > 0 ? OdmScoutPhysics.SHARP_BLADE_BONUS : 0);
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
            if (dummy.canReceiveHits() && center.distanceToSqr(dummy.getBoundingBox().getCenter()) <= BLADE_DANCE_RANGE * BLADE_DANCE_RANGE) {
                TrainDummyCombat.applyVirtualDamage(dummy, sp, dmg, DEATH_REASON, false, false);
            }
        }
    }

    /** 右键调查兵团双刃：扣除目标虚拟生命（地面 5 / 空中 7 / 突袭强化 10）。 */
    public static InteractionResultHolder<ItemStack> useOdmBlades(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!(player instanceof ServerPlayer sp) || !(level instanceof ServerLevel serverLevel)) {
            return InteractionResultHolder.sidedSuccess(stack, level.isClientSide());
        }
        if (!GameUtils.isPlayerAliveAndSurvival(sp) || !isOdmScout(sp)) {
            return InteractionResultHolder.fail(stack);
        }
        OdmScoutRoleData data = RoleData.getNullable(OdmScoutRoleData.class, sp);
        if (data == null || !data.miniMode || data.transformTicks > 0) {
            sp.displayClientMessage(Component.translatable("message.noellesroles.odm_scout.need_mini_mode")
                    .withStyle(ChatFormatting.RED), true);
            return InteractionResultHolder.fail(stack);
        }
        if (sp.getCooldowns().isOnCooldown(ModItems.ODM_BLADES)) {
            return InteractionResultHolder.fail(stack);
        }

        Vec3 look = sp.getViewVector(1.0F).normalize();
        boolean aerial = !sp.onGround() || sp.getDeltaMovement().lengthSqr() >= 0.16D;
        if (!sp.onGround()) {
            Vec3 lunge = sp.getDeltaMovement().scale(0.55D).add(look.scale(0.55D));
            sp.setDeltaMovement(lunge);
            sp.hurtMarked = true;
            sp.fallDistance = 0.0F;
        }

        Vec3 slashCenter = sp.getEyePosition().add(look.scale(1.1D));
        ParticleFx.sendCustom(serverLevel, SLASH_FX, slashCenter, 8,
                (float) look.x, (float) look.y, (float) look.z);
        serverLevel.playSound(null, sp.getX(), sp.getY(), sp.getZ(), SoundEvents.PLAYER_ATTACK_SWEEP,
                SoundSource.PLAYERS, 0.9F, 1.25F);
        serverLevel.playSound(null, sp.getX(), sp.getY(), sp.getZ(), NRSounds.KATANA_PARRY_2,
                SoundSource.PLAYERS, 0.7F, 1.35F);

        Entity target = findBladeSlashTarget(sp, serverLevel, look);
        executeVirtualBladeStrike(sp, data, target, aerial);
        sp.swing(hand, true);
        return InteractionResultHolder.consume(stack);
    }

    /** 左键直接挥砍到玩家或假人时复用虚拟生命斩击。 */
    public static void tryMeleeBladeHit(Player attacker, Entity targetEntity) {
        if (!(attacker instanceof ServerPlayer sp) || targetEntity == null) {
            return;
        }
        if (!GameUtils.isPlayerAliveAndSurvival(sp) || !isOdmScout(sp)) {
            return;
        }
        OdmScoutRoleData data = RoleData.getNullable(OdmScoutRoleData.class, sp);
        if (data == null || !data.miniMode || data.transformTicks > 0) {
            return;
        }
        if (sp.getCooldowns().isOnCooldown(ModItems.ODM_BLADES)) {
            return;
        }
        if (sp.distanceToSqr(targetEntity) > BLADE_SLASH_RANGE * BLADE_SLASH_RANGE) {
            return;
        }
        if (targetEntity instanceof ServerPlayer target) {
            SREGameWorldComponent game = SREGameWorldComponent.KEY.get(sp.level());
            if (target == sp || !GameUtils.isPlayerAliveAndSurvival(target)
                    || (game != null && game.isKillerTeam(target))) {
                return;
            }
        } else if (!(targetEntity instanceof TrainDummyEntity dummy && dummy.canReceiveHits())) {
            return;
        }

        Vec3 look = sp.getViewVector(1.0F).normalize();
        ParticleFx.sendCustom(sp.serverLevel(), SLASH_FX, sp.getEyePosition().add(look.scale(1.0D)), 8,
                (float) look.x, (float) look.y, (float) look.z);
        sp.serverLevel().playSound(null, sp.getX(), sp.getY(), sp.getZ(), SoundEvents.PLAYER_ATTACK_SWEEP,
                SoundSource.PLAYERS, 0.9F, 1.25F);
        boolean aerial = !sp.onGround() || sp.getDeltaMovement().lengthSqr() >= 0.16D;
        executeVirtualBladeStrike(sp, data, targetEntity, aerial);
    }

    @Nullable
    private static Entity findBladeSlashTarget(ServerPlayer attacker, ServerLevel level, Vec3 look) {
        Vec3 eye = attacker.getEyePosition();
        SREGameWorldComponent game = SREGameWorldComponent.KEY.get(level);
        Entity best = null;
        double bestDistSq = BLADE_SLASH_RANGE * BLADE_SLASH_RANGE;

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
            if (dist > 1.7D && dir.dot(look) < 0.42D) {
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
                    attacker.getBoundingBox().inflate(BLADE_SLASH_RANGE))) {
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

    private static void executeVirtualBladeStrike(ServerPlayer attacker, OdmScoutRoleData data,
            @Nullable Entity targetEntity, boolean aerial) {
        if (targetEntity == null) {
            if (!attacker.isCreative()) {
                attacker.getCooldowns().addCooldown(ModItems.ODM_BLADES, BLADE_MISS_COOLDOWN_TICKS);
            }
            return;
        }

        boolean surgeActive = data.surgeBuffTicks > 0;
        boolean sharpActive = data.sharpBladeTicks > 0;
        int damage = OdmScoutPhysics.resolveBladeDamage(aerial, surgeActive, sharpActive);
        boolean hit = false;

        if (targetEntity instanceof ServerPlayer target) {
            hit = DreamHealthComponent.KEY.get(target).hurt(attacker, damage, DEATH_REASON);
            if (hit && GameUtils.isPlayerAliveAndSurvival(target)) {
                SpecialWeaponHitFeedback.hit(attacker, target);
                SpecialWeaponHitFeedback.knockback(target, 0.35D,
                        attacker.getX() - target.getX(), attacker.getZ() - target.getZ());
            }
        } else if (targetEntity instanceof TrainDummyEntity dummy) {
            hit = TrainDummyCombat.applyVirtualDamage(dummy, attacker, damage, DEATH_REASON, false, false);
        }

        if (hit) {
            if (surgeActive) {
                data.surgeBuffTicks = 0;
                data.sync();
                attacker.serverLevel().playSound(null, attacker.getX(), attacker.getY(), attacker.getZ(),
                        NRSounds.KATANA_PARRY_1, SoundSource.PLAYERS, 1.0F, 1.4F);
            }
            if (!attacker.onGround()) {
                Vec3 vel = attacker.getDeltaMovement();
                attacker.setDeltaMovement(vel.x, Math.max(vel.y, 0.34D), vel.z);
                attacker.hurtMarked = true;
                attacker.fallDistance = 0.0F;
                attacker.connection.send(new ClientboundSetEntityMotionPacket(attacker));
            }
            if (!attacker.isCreative()) {
                attacker.getCooldowns().addCooldown(ModItems.ODM_BLADES, BLADE_HIT_COOLDOWN_TICKS);
            }
        } else if (!attacker.isCreative()) {
            attacker.getCooldowns().addCooldown(ModItems.ODM_BLADES, BLADE_MISS_COOLDOWN_TICKS);
        }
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

    /**
     * 仅在小型立体机动模式下放大受击判定：常规射线/近战未命中时，对路径周围的微型调查兵应用大幅扩展的受击盒。
     */
    @Nullable
    public static EntityHitResult findExpandedHit(Level level, Entity shooter, Vec3 start, Vec3 end,
            AABB searchBox, Predicate<Entity> filter, double maxDistSqr) {
        if (level == null || shooter == null || filter == null) {
            return null;
        }
        AABB padded = searchBox.inflate(OdmScoutPhysics.HURTBOX_SEARCH_PAD);
        List<Entity> candidates = level.getEntities(shooter, padded,
                entity -> isTinyOdmActive(entity) && filter.test(entity));
        if (candidates.isEmpty()) {
            return null;
        }

        Entity bestEntity = null;
        Vec3 bestPos = null;
        double bestDistSq = maxDistSqr;

        for (Entity candidate : candidates) {
            AABB expanded = OdmScoutPhysics.expandedHurtbox(candidate.getBoundingBox());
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

    /** 近战刀目标补检：仅在目标处于小型立体机动模式时扩展至宽范围。 */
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
}
