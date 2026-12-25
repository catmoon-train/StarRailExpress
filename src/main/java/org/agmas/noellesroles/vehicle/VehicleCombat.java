package org.agmas.noellesroles.vehicle;

import io.wifi.starrailexpress.content.entity.GrenadeEntity;
import io.wifi.starrailexpress.content.item.KnifeItem;
import io.wifi.starrailexpress.customitem.CustomItemCooldownKeys;
import io.wifi.starrailexpress.event.ItemGameplayEvents;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.game.KillerKnifeDurability;
import io.wifi.starrailexpress.index.TMMItems;
import io.wifi.starrailexpress.index.TMMSounds;
import io.wifi.starrailexpress.index.tag.TMMItemTags;
import io.wifi.starrailexpress.training.TrainingRules;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.FireworkRocketEntity;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemCooldowns;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.content.item.DesperadoGunItem;
import org.agmas.noellesroles.init.ModItems;
import org.agmas.noellesroles.utils.WeaponDestructibleTargets;
import org.jetbrains.annotations.Nullable;

import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 载具与“武器 / 投掷物 / 爆炸物”之间全部适配规则的唯一管理入口。
 *
 * <p>数值、冷却换算、近战与刀、投掷物、手榴弹与 C4 的处理都集中在本文件；
 * 其它文件只负责把对应时点转发进来（mixin、网络包、爆炸与烟花回调），
 * 不再各自判断“该打多少耐久 / 是否进冷却”。新增武器时只改这里。
 *
 * <p>统一规则：
 * <ul>
 *   <li>左轮等手枪、刀：每次扣除 {@link #REVOLVER_DAMAGE} 点耐久，武器冷却缩短为正常的三分之一。</li>
 *   <li>德林加手枪：命中载具同样会自动装填子弹（与命中玩家后的恢复一致）。</li>
 *   <li>狙击枪：{@link #SNIPER_MULTIPLIER} 倍伤害，不额外进入冷却。</li>
 *   <li>短管霰弹枪：{@link #SHOTGUN_MIN_MULTIPLIER}~{@link #SHOTGUN_MAX_MULTIPLIER} 倍伤害（按其判定距离），不额外进入冷却。</li>
 *   <li>球棒等近战武器左键：每次 {@link #MELEE_DAMAGE} 点耐久，不额外进入冷却。</li>
 *   <li>手榴弹、C4 爆炸波及载具：直接开始引爆载具；投出的 C4 遇到载具会吸附在上面，只由引爆器主动引爆。</li>
 *   <li>原版投掷物（箭矢、三叉戟、弩射出的烟花等）：{@link #PROJECTILE_DAMAGE} 点耐久，不额外进入冷却。</li>
 * </ul>
 */
public final class VehicleCombat {
    // ── 耐久数值 ──
    /** 左轮手枪对载具的单发耐久扣除，也是其它适配武器换算倍率的基准。 */
    public static final float REVOLVER_DAMAGE = 20.0F;
    /** 刀（右键刺杀）命中载具的耐久扣除，同左轮手枪。 */
    public static final float KNIFE_DAMAGE = REVOLVER_DAMAGE;
    /** 近战武器（球棒、双节棍等）左键敲击载具的耐久扣除，同左轮手枪。 */
    public static final float MELEE_DAMAGE = REVOLVER_DAMAGE;
    /** 原版投掷物（箭矢、三叉戟、烟花等）命中载具的耐久扣除，同左轮手枪。 */
    public static final float PROJECTILE_DAMAGE = REVOLVER_DAMAGE;
    /** 狙击枪倍率与伤害（普通枪的 2.5 倍）。 */
    public static final float SNIPER_MULTIPLIER = 2.5F;
    public static final float SNIPER_DAMAGE = REVOLVER_DAMAGE * SNIPER_MULTIPLIER;
    /** 短管霰弹枪倍率区间：贴身 3 倍，到达其判定距离边缘 1 倍。 */
    public static final float SHOTGUN_MAX_MULTIPLIER = 3.0F;
    public static final float SHOTGUN_MIN_MULTIPLIER = 1.0F;

    // ── 冷却规则 ──
    /** 刀 / 手枪命中载具后，冷却缩短为正常时长的 1/3。 */
    public static final int COOLDOWN_DIVISOR = 3;
    /**
     * 命中载具后等待「同一 tick 内真正写入冷却」的衔接窗口：键是可缩短的冷却键集合
     * （普通武器是物品本身，自定义列车物品是它专属的冷却键），按服务端 tick 清理。
     */
    private static final Map<ItemCooldowns, Set<Item>> PENDING_COOLDOWN_SCALE = new ConcurrentHashMap<>();

    // ── 距离 / 节奏 ──
    /** 刀右键刺杀与近战左键的可命中距离（与刀的客户端选取距离一致）。 */
    public static final double KNIFE_RANGE = 4.0D;
    public static final double MELEE_REACH = 4.0D;
    /** 近战左键需要的基本挥击蓄力，与项目内其它可摧毁目标的判定一致。 */
    public static final float MELEE_ATTACK_STRENGTH = 0.9F;

    private VehicleCombat() {
    }

    /** 在公共初始化阶段调用一次，注册需要事件转发的规则。 */
    public static void register() {
        // 刀右键：客户端准心优先选中载具（近战/格挡/玩家更近时仍交给原逻辑）。
        ItemGameplayEvents.KNIFE_TARGET.register(VehicleCombat::knifeTarget);
        // 原版近战、箭矢及其他走 LivingEntity.hurt 的攻击先扣车身；反射/斩杀类来源不在此拦截。
        ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) -> {
            if (entity instanceof ServerPlayer victim && source.getEntity() instanceof ServerPlayer attacker
                    && !source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)
                    && VehicleCombat.interceptRiderDamage(victim, attacker, amount)) return false;
            return true;
        });
        // 命中载具的缩冷却只对本 tick 有效，避免残留影响后续冷却写入。
        ServerTickEvents.END_WORLD_TICK.register(level -> PENDING_COOLDOWN_SCALE.clear());
    }

    // ────────────────────────────────────────────────
    //  武器类别判定（是否属于某类适配武器只在这里判断）
    // ────────────────────────────────────────────────

    public static boolean isKnife(ItemStack stack) {
        return !stack.isEmpty() && stack.getItem() instanceof KnifeItem;
    }

    public static boolean isGun(ItemStack stack) {
        return stack.is(TMMItemTags.GUNS);
    }

    public static boolean isSniper(ItemStack stack) {
        return stack.is(TMMItems.SNIPER_RIFLE);
    }

    public static boolean isShotgun(ItemStack stack) {
        return stack.is(ModItems.SHORT_SHOTGUN);
    }

    /**
     * 命中载具后会缩短冷却的武器：刀与手枪。狙击枪、短管霰弹枪、近战武器与原版投掷物不缩短。
     */
    public static boolean scalesVehicleCooldown(ItemStack stack) {
        return isKnife(stack) || isGun(stack);
    }

    /**
     * 可左键敲击载具的近战武器：球棒、双节棍等职业近战道具、原版斧剑与重锤。
     * 枪械（左轮、狙击、短管霰弹枪等）不在此列。
     */
    public static boolean isMeleeWeapon(ItemStack stack) {
        // 刀只走右键刺杀（命中后按三分之一进冷却），不能作为近战左键武器绕过冷却。
        if (stack.isEmpty() || isGun(stack) || isSniper(stack) || isShotgun(stack) || isKnife(stack)) return false;
        return WeaponDestructibleTargets.isMeleeWeapon(stack);
    }

    // ────────────────────────────────────────────────
    //  统一伤害 / 冷却入口
    // ────────────────────────────────────────────────

    /**
     * 统一结算：对载具某个部件造成耐久伤害，并按需缩短武器冷却。
     *
     * <p>缩短有两条入口，缺一条就会漏：命中之前已经把冷却写进 {@code ItemCooldowns} 的武器
     * （先扣弹 / 先写冷却再结算命中，例如 015 手枪、处刑枪的 {@code use()}）走
     * {@link #shortenActiveCooldown}，直接把剩余时间缩到三分之一；命中之后才写冷却的武器
     * （左轮、消音 / 强盗左轮、自定义枪械）走同 tick 待处理标记，
     * 由 {@code ItemCooldowns#addCooldown} 的 mixin 缩短这一次写入。
     */
    public static void hitVehicle(@Nullable VehicleEntity vehicle, @Nullable VehiclePart part,
            @Nullable ServerPlayer attacker, float damage, boolean scaleCooldown) {
        if (vehicle == null || !vehicle.isAlive() || vehicle.isRemoved()) return;
        if (!Float.isFinite(damage) || damage <= 0.0F) return;
        if (attacker != null && (attacker.isSpectator() || !attacker.isAlive()
                || !TrainingRules.canInteract(attacker, vehicle))) return;
        vehicle.hitByGun(attacker, part, damage);
        if (scaleCooldown && attacker != null) {
            // 手枪 / 刀命中载具：缩短冷却；德林加手枪额外自动装填子弹。
            // 已经在冷却中（冷却写在命中之前）就直接改剩余时间；还没写入才登记待处理标记，
            // 两者只会命中一条，不会把同一次命中缩短两次。
            if (!shortenActiveCooldown(attacker)) markCooldownScale(attacker);
            refillDerringer(attacker);
        }
    }


    /**
     * 来自己方的战斗伤害先由乘员所在载具承担。只处理尚有耐久且未进入自毁倒计时的真实载具；
     * 同车乘员自伤、环境伤害以及已起火车辆不会借此无限吸收。返回 true 时调用方必须跳过原玩家伤害。
     */
    public static boolean interceptRiderDamage(ServerPlayer victim, @Nullable ServerPlayer attacker, float damage) {
        if (victim == null || attacker == null || attacker == victim || !Float.isFinite(damage) || damage <= 0) return false;
        if (!(victim.getRootVehicle() instanceof VehicleEntity car) || !car.isAlive() || car.isRemoved()
                || car.fuse() > 0 || attacker.getRootVehicle() == car || attacker.isSpectator()
                || !attacker.isAlive() || !TrainingRules.canInteract(attacker, car)) return false;
        VehiclePart part = VehiclePart.at(car.seatBody(car.seat(victim)).local(victim.position()), car.model());
        hitVehicle(car, part, attacker, damage, false);
        return true;
    }

    /**
     * 当前手持武器会写入冷却的键。
     *
     * <p>普通武器写的就是物品本身；自定义列车物品的冷却键是它在
     * {@link CustomItemCooldownKeys} 里的<b>独立未注册物品</b>，与 {@code stack.getItem()} 不同，
     * 只拿手持物品去比会永远比不上，自定义枪械命中载具就永远缩不了冷却。
     */
    private static Set<Item> cooldownKeys(ItemStack stack) {
        Set<Item> keys = new LinkedHashSet<>();
        keys.add(stack.getItem());
        Item customKey = CustomItemCooldownKeys.keyFor(stack);
        if (customKey != null) keys.add(customKey);
        return keys;
    }

    /** 把“本次命中载具”标记成下一步写入冷却时缩短的请求。 */
    private static void markCooldownScale(ServerPlayer player) {
        ItemStack stack = player.getMainHandItem();
        if (!scalesVehicleCooldown(stack)) return;
        PENDING_COOLDOWN_SCALE.put(player.getCooldowns(), cooldownKeys(stack));
    }

    /**
     * 把<b>已经在冷却里</b>的手持武器剩余时间缩到三分之一。
     *
     * <p>用于冷却写在命中之前的路径（015 手枪先扣弹写冷却、处刑枪在 {@code use()} 里写冷却），
     * 这类路径的冷却写入不在命中之后、也不和命中在同一次 {@code addCooldown} 调用里，
     * 同 tick 待处理标记拦不到，只能改已经写入的那条 {@code CooldownInstance} 的剩余时长。
     *
     * @return 是否真的缩短了某条冷却；返回 true 时调用方不再登记待处理标记，避免同一次命中缩两次
     */
    private static boolean shortenActiveCooldown(ServerPlayer player) {
        ItemStack stack = player.getMainHandItem();
        if (!scalesVehicleCooldown(stack)) return false;
        ItemCooldowns cooldowns = player.getCooldowns();
        boolean shortened = false;
        for (Item key : cooldownKeys(stack)) {
            ItemCooldowns.CooldownInstance instance = cooldowns.cooldowns.get(key);
            if (instance == null) continue;
            int remaining = instance.endTime - cooldowns.tickCount;
            if (remaining <= 0) continue;
            int reduced = reducedCooldown(remaining);
            if (reduced >= remaining) continue;
            cooldowns.addCooldown(key, reduced);
            shortened = true;
        }
        return shortened;
    }

    /**
     * 德林加手枪命中载具后自动装填子弹：与命中玩家后的装填走同一入口（复位 USED，可以再次射击）。
     * 只对当前手持德林加（含亡命徒之枪）的枪械命中生效。
     */
    private static void refillDerringer(ServerPlayer player) {
        if (!DesperadoGunItem.isDerringerWeapon(player.getMainHandItem())) return;
        if (!GameUtils.refillDerringer(player, true)) return;
        player.inventoryMenu.broadcastChanges();
    }

    /** 把冷却时长缩短为正常的三分之一。 */
    public static int reducedCooldown(int ticks) {
        if (ticks <= 0) return ticks;
        return Math.max(1, ticks / COOLDOWN_DIVISOR);
    }

    /**
     * 供 {@code ItemCooldowns#addCooldown} 的 mixin 调用：若该冷却对象刚在本 tick
     * 用刀或手枪命中过载具，就把这次写入的冷却缩短到三分之一并消耗掉标记。
     * 只认本次命中登记的那些冷却键（自定义物品是它专属的冷却键），不会波及别的物品。
     */
    public static int applyCooldownScale(ItemCooldowns cooldowns, Item item, int ticks) {
        if (cooldowns == null || item == null || ticks <= 0) return ticks;
        Set<Item> pending = PENDING_COOLDOWN_SCALE.get(cooldowns);
        if (pending == null || !pending.contains(item)) return ticks;
        if (!PENDING_COOLDOWN_SCALE.remove(cooldowns, pending)) return ticks;
        return reducedCooldown(ticks);
    }

    // ────────────────────────────────────────────────
    //  近战武器左键敲击载具
    // ────────────────────────────────────────────────

    /**
     * 服务端左键攻击入口（由 {@code ServerPlayer#attack} 的 mixin 在其它攻击分支之前调用）。
     *
     * @return true 表示本次左键已由载具规则接管，需要取消原版攻击。
     */
    public static boolean onPlayerAttack(ServerPlayer player, @Nullable Entity target, InteractionHand hand) {
        if (player == null || !(target instanceof VehicleEntity vehicle)) return false;
        if (player.isSpectator() || !player.isAlive()) return false;
        ItemStack stack = player.getItemInHand(hand);
        if (!isMeleeWeapon(stack)) return false;
        // 武器自身在冷却中或挥击未成形：吞掉本次左键，不扣耐久也不额外进冷却。
        if (player.getCooldowns().isOnCooldown(stack.getItem())) return true;
        if (player.distanceToSqr(vehicle) > (MELEE_REACH + 1.0D) * (MELEE_REACH + 1.0D)) return false;
        if (player.getAttackStrengthScale(0.5F) < MELEE_ATTACK_STRENGTH) return true;
        if (!vehicle.isAlive() || vehicle.isRemoved() || !TrainingRules.canInteract(player, vehicle)) return true;
        hitVehicle(vehicle, partAlongView(player, vehicle, MELEE_REACH), player, MELEE_DAMAGE, false);
        player.resetAttackStrengthTicker();
        player.swing(hand, true);
        return true;
    }

    // ────────────────────────────────────────────────
    //  刀右键刺杀载具
    // ────────────────────────────────────────────────

    /** 客户端刀右键准心：选中载具时返回载具命中点，未选中返回 null 交给原逻辑。 */
    public static @Nullable HitResult knifeTarget(Player user) {
        if (user == null || user.isSpectator()) return null;
        Vec3 eye = user.getEyePosition();
        Vec3 end = eye.add(user.getViewVector(1.0F).scale(KNIFE_RANGE));
        VehicleGunfire.Hit hit = VehicleGunfire.clip(user, eye, end);
        if (hit == null || hit.point() == null || !(hit.target() instanceof VehicleEntity)) return null;
        // 方块更近时不抢刀。
        if (user.level().clip(new ClipContext(eye, hit.point(), ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE, user)).getType() != HitResult.Type.MISS) return null;
        // 玩家目标更近时仍由原刀击逻辑处理。
        EntityHitResult nearer = ProjectileUtil.getEntityHitResult(user.level(), user, eye, hit.point(),
                new AABB(eye, hit.point()).inflate(1.0D),
                entity -> entity instanceof Player other && other != user && other.isAlive() && !other.isSpectator(),
                0.0F);
        if (nearer != null) return null;
        return new EntityHitResult(hit.target(), hit.point());
    }

    /** 服务端刀右键结算：扣左轮等量耐久，并按三分之一写入刀的冷却。 */
    public static void knifeStab(ServerPlayer player, VehicleEntity vehicle) {
        if (player == null || vehicle == null || player.isSpectator() || !player.isAlive()) return;
        if (!vehicle.isAlive() || vehicle.isRemoved() || !TrainingRules.canInteract(player, vehicle)) return;
        ItemStack stack = player.getMainHandItem();
        if (!isKnife(stack)) return;
        if (player.distanceToSqr(vehicle) > (KNIFE_RANGE + 0.5D) * (KNIFE_RANGE + 0.5D)) return;
        if (player.getCooldowns().isOnCooldown(stack.getItem())) return;
        if (KillerKnifeDurability.isDurabilityModeEnabled(player.level())
                && KillerKnifeDurability.isMarkedKnife(stack) && KillerKnifeDurability.isDepleted(stack)) return;
        hitVehicle(vehicle, partAlongView(player, vehicle, KNIFE_RANGE), player, KNIFE_DAMAGE, false);
        player.swing(InteractionHand.MAIN_HAND);
        player.level().playSound(null, vehicle.getX(), vehicle.getY(), vehicle.getZ(),
                TMMSounds.ITEM_KNIFE_STAB, SoundSource.PLAYERS, 1.0F, 1.0F);
        if (!player.isCreative()) {
            int base = GameConstants.ITEM_COOLDOWNS.getOrDefault(stack.getItem(),
                    GameConstants.ITEM_COOLDOWNS.getOrDefault(TMMItems.KNIFE, 600));
            player.getCooldowns().addCooldown(stack.getItem(), reducedCooldown(base));
        }
    }

    // ────────────────────────────────────────────────
    //  枪械倍率换算
    // ────────────────────────────────────────────────

    /**
     * 短管霰弹枪对载具的伤害：在其判定距离内由 {@link #SHOTGUN_MAX_MULTIPLIER} 倍线性降到
     * {@link #SHOTGUN_MIN_MULTIPLIER} 倍，超出判定距离按最低倍率结算。
     */
    public static float shotgunDamage(double distance, double killRange) {
        double span = Math.max(1.0E-4D, killRange);
        double t = Math.min(1.0D, Math.max(0.0D, distance / span));
        float multiplier = SHOTGUN_MAX_MULTIPLIER
                + (SHOTGUN_MIN_MULTIPLIER - SHOTGUN_MAX_MULTIPLIER) * (float) t;
        return REVOLVER_DAMAGE * multiplier;
    }

    // ────────────────────────────────────────────────
    //  原版投掷物 / 通用 hurt 入口
    // ────────────────────────────────────────────────

    /** 原版投掷物：箭矢（含光灵箭）、三叉戟等箭类与烟花火箭。 */
    public static boolean isVanillaProjectile(@Nullable Entity entity) {
        return entity instanceof AbstractArrow || entity instanceof FireworkRocketEntity;
    }

    /**
     * 由 {@code VehicleEntity#hurt} 转发：统一处理近战兜底、原版投掷物与其它伤害来源。
     *
     * @return 是否真的结算了耐久伤害
     */
    public static boolean onHurt(VehicleEntity vehicle, DamageSource source, float amount) {
        if (vehicle == null || source == null) return false;
        Entity direct = source.getDirectEntity();
        if (direct instanceof ServerPlayer player) {
            // 左键近战的兜底入口：钩子被其它分支抢先时仍按近战规则扣耐久。
            if (!isMeleeWeapon(player.getMainHandItem())) return false;
            if (player.distanceToSqr(vehicle) > (MELEE_REACH + 1.0D) * (MELEE_REACH + 1.0D)) return false;
            hitVehicle(vehicle, partAlongView(player, vehicle, MELEE_REACH), player, MELEE_DAMAGE, false);
            return true;
        }
        if (direct == null) return false;
        ServerPlayer attacker = source.getEntity() instanceof ServerPlayer p ? p : null;
        VehiclePart part = VehiclePart.at(vehicle.local(direct.position()), vehicle.model());
        if (isVanillaProjectile(direct)) {
            hitVehicle(vehicle, part, attacker, PROJECTILE_DAMAGE, false);
            return true;
        }
        hitVehicle(vehicle, part, attacker, amount, false);
        return true;
    }

    /** 弩射出的烟花在爆炸范围内命中载具：按左轮等量耐久结算，不额外进冷却。 */
    public static void onFireworkExplode(FireworkRocketEntity rocket) {
        if (rocket == null || !rocket.isShotAtAngle() || !(rocket.level() instanceof ServerLevel level)) return;
        ServerPlayer attacker = rocket.getOwner() instanceof ServerPlayer p ? p : null;
        Vec3 center = rocket.position();
        for (VehicleEntity vehicle : level.getEntitiesOfClass(VehicleEntity.class,
                new AABB(center, center).inflate(5.0D), VehicleEntity::isAlive)) {
            if (vehicle.distanceToSqr(center) > 25.0D) continue;
            if (!GrenadeEntity.hasExplosionLineOfSight(level, center, vehicle)) continue;
            hitVehicle(vehicle, VehiclePart.at(vehicle.local(center), vehicle.model()), attacker,
                    PROJECTILE_DAMAGE, false);
        }
    }

    // ────────────────────────────────────────────────
    //  手榴弹 / C4：直接引爆载具
    // ────────────────────────────────────────────────

    /** 爆炸波及范围内的载具直接进入自毁倒计时（视线被墙隔断的不受影响）。 */
    public static void igniteInRadius(@Nullable Level level, @Nullable Vec3 center, double radius,
            @Nullable ServerPlayer attacker) {
        if (!(level instanceof ServerLevel serverLevel) || center == null || radius <= 0.0D) return;
        double limit = radius * radius;
        for (VehicleEntity vehicle : serverLevel.getEntitiesOfClass(VehicleEntity.class,
                new AABB(center, center).inflate(radius), VehicleEntity::isAlive)) {
            if (vehicle.getBoundingBox().distanceToSqr(center) > limit) continue;
            if (vehicle.fuse() > 0) continue;
            if (!GrenadeEntity.hasExplosionLineOfSight(serverLevel, center, vehicle)) continue;
            vehicle.ignite(attacker);
        }
    }

    // ────────────────────────────────────────────────
    //  C4 吸附载具与跟随
    // ────────────────────────────────────────────────

    /**
     * 寻找当前被投出的 C4 碰到的载具：优先按本 tick 位移线段与车体求交，
     * 位移过小时退化为包围盒邻接判定。
     */
    public static @Nullable VehicleEntity findVehicleForThrownC4(ServerLevel level, ItemEntity charge,
            @Nullable Vec3 previous) {
        if (level == null || charge == null) return null;
        Vec3 current = charge.position();
        Vec3 from = previous != null ? previous : current;
        Vec3 delta = current.subtract(from);
        AABB sweep = new AABB(from, current).inflate(1.0D);
        VehicleEntity nearest = null;
        double nearestDistance = Double.MAX_VALUE;
        for (VehicleEntity vehicle : level.getEntitiesOfClass(VehicleEntity.class, sweep,
                v -> v.isAlive() && !v.isRemoved() && v.fuse() == 0)) {
            boolean touched = delta.lengthSqr() > 1.0E-7D
                    ? vehicle.clipShot(from, current) != null
                    : vehicle.getBoundingBox().inflate(0.35D).contains(current);
            if (!touched && !vehicle.getBoundingBox().inflate(0.35D).contains(current)) continue;
            double distance = charge.distanceToSqr(vehicle);
            if (distance < nearestDistance) {
                nearestDistance = distance;
                nearest = vehicle;
            }
        }
        return nearest;
    }

    /**
     * 把 C4 贴到载具上：位置记录为相对载具的局部坐标，之后随载具移动。
     *
     * @return 吸附的局部坐标；失败返回 null
     */
    public static @Nullable Vec3 stickC4ToVehicle(ItemEntity charge, VehicleEntity vehicle) {
        if (charge == null || vehicle == null || vehicle.isRemoved() || !vehicle.isAlive()) return null;
        Vec3 local = vehicle.local(charge.position());
        Vec3 world = vehicle.world(local);
        charge.setPos(world.x, world.y, world.z);
        charge.setDeltaMovement(Vec3.ZERO);
        charge.setNoGravity(true);
        charge.setPickUpDelay(32767);
        charge.hasImpulse = true;
        return local;
    }

    /** 每 tick 让已吸附的 C4 跟随载具；载具失效时返回 false 交由调用方脱落。 */
    public static boolean followVehicleC4(ItemEntity charge, VehicleEntity vehicle, @Nullable Vec3 localAnchor) {
        if (charge == null || charge.isRemoved()) return false;
        if (vehicle == null || vehicle.isRemoved() || !vehicle.isAlive() || localAnchor == null) return false;
        Vec3 world = vehicle.world(localAnchor);
        charge.setDeltaMovement(Vec3.ZERO);
        charge.setNoGravity(true);
        charge.setPickUpDelay(32767);
        if (charge.position().distanceToSqr(world) > 1.0E-7D) {
            charge.setPos(world.x, world.y, world.z);
            charge.hasImpulse = true;
        }
        return true;
    }

    // ────────────────────────────────────────────────
    //  内部工具
    // ────────────────────────────────────────────────

    /** 沿玩家视线求出打到指定载具的部件，未对齐到车体时返回 null（只扣整车耐久）。 */
    private static @Nullable VehiclePart partAlongView(Player player, VehicleEntity vehicle, double range) {
        Vec3 eye = player.getEyePosition();
        VehicleGunfire.Hit hit = VehicleGunfire.clip(player, eye, eye.add(player.getViewVector(1.0F).scale(range)));
        return hit != null && hit.target() == vehicle ? hit.part() : null;
    }
}
