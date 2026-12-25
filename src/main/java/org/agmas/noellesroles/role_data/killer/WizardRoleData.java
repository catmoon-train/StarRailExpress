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

package org.agmas.noellesroles.role_data.killer;

import io.wifi.starrailexpress.api.data.RoleDataContext;
import io.wifi.starrailexpress.api.impl.SimpleRoleData;
import org.agmas.noellesroles.ConfigWorldComponent;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerShopComponent;
import io.wifi.starrailexpress.cca.SREWorldBlackoutComponent;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.game.SkillCastAnnounce;
import io.wifi.starrailexpress.network.TriggerScreenEdgeEffectPayload;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import org.agmas.noellesroles.utils.ReplayEventLog;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import org.agmas.noellesroles.game.motion.Gesture;
import org.agmas.noellesroles.game.motion.SkillMotion;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.game.roles.killer.wizard.WizardSpells;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.config.NoellesRolesConfig;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.init.ModItems;
import org.agmas.noellesroles.role.ModRoles;
import org.jetbrains.annotations.NotNull;
import java.util.*;

public class WizardRoleData extends SimpleRoleData {

    private static Gesture gesture(Spell spell) {
        return switch (spell) {
            case ARMOR -> Gesture.WARD;
            case FROST -> Gesture.WAVE;
            case SHADOW -> Gesture.VEIL;
            case EXPLOSION -> Gesture.SLAM;
            case BLINK -> Gesture.WARP;
        };
    }

    public enum Spell {
        ARMOR,
        FROST,
        SHADOW,
        EXPLOSION,
        BLINK
    }

    public float mana = 0f;
    public Spell selectedSpell = Spell.ARMOR;
    public boolean explosionArmed = false;
    public int potionShieldTicks = 0;
    public boolean armorUsed = false;
    public int frostCooldownTicks = 0;
    public int shadowCooldownTicks = 0;
    public int explosionCooldownTicks = 0;
    public int blinkCooldownTicks = 0;
    /** 九环火球术本局累计击杀数（仅作统计；单次上限见 {@code wizardFireballMaxKills}）。 */
    public int fireballKills = 0;

    private boolean initializedStartingState = false;
    private boolean potionKilledPlayer = false;
    private final Map<UUID, FireArrowMark> fireArrowMarks = new HashMap<>();

    public WizardRoleData(RoleDataContext context) {
        super(context);
    }

    @Override
    public boolean shouldSyncWith(ServerPlayer player) {
        return this.player == player;
    }

    @Override
    public void init() {
        this.mana = 0f;
        this.selectedSpell = Spell.ARMOR;
        this.explosionArmed = false;
        this.potionShieldTicks = 0;
        this.armorUsed = false;
        this.frostCooldownTicks = 0;
        this.shadowCooldownTicks = 0;
        this.explosionCooldownTicks = 0;
        this.blinkCooldownTicks = 0;
        this.fireballKills = 0;
        this.initializedStartingState = false;
        this.fireArrowMarks.clear();
        sync();
    }

    @Override
    public void clear() {
        this.mana = 0f;
        this.explosionArmed = false;
        this.potionShieldTicks = 0;
        this.armorUsed = false;
        this.frostCooldownTicks = 0;
        this.shadowCooldownTicks = 0;
        this.explosionCooldownTicks = 0;
        this.blinkCooldownTicks = 0;
        this.fireballKills = 0;
        this.initializedStartingState = false;
        this.fireArrowMarks.clear();
        sync();
    }

    private NoellesRolesConfig config() {
        return NoellesRolesConfig.HANDLER.instance();
    }

    public float maxMana() {
        return 500f;
    }

    @Override
    public void serverTick() {
        if (!(player instanceof ServerPlayer sp)) {
            return;
        }
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(sp.level());
        if (!gameWorld.isRole(sp, ModRoles.WIZARD)) {
            return;
        }

        // 法杖与魔药已由 RoleInitialItems 在角色分配时统一发放；这里只初始化魔素与金币。
        if (!initializedStartingState && GameUtils.isPlayerAliveAndSurvival(sp)) {
            this.mana = Math.min(maxMana(), config().wizardStartingMana);
            clearCoins(sp);
            initializedStartingState = true;
            sync();
        }

        if (potionShieldTicks > 0) {
            potionShieldTicks--;
            if (potionShieldTicks == 0) {
                expirePotionShield(sp);
            }
        }

        boolean anyCooldownActive = frostCooldownTicks > 0 || shadowCooldownTicks > 0 || explosionCooldownTicks > 0
                || blinkCooldownTicks > 0;
        if (frostCooldownTicks > 0)
            frostCooldownTicks--;
        if (shadowCooldownTicks > 0)
            shadowCooldownTicks--;
        if (explosionCooldownTicks > 0)
            explosionCooldownTicks--;
        if (blinkCooldownTicks > 0)
            blinkCooldownTicks--;
        // sync once per second while any cooldown is counting down
        if (anyCooldownActive && sp.level().getGameTime() % 20 == 0) {
            sync();
        }

        SREPlayerShopComponent shop = SREPlayerShopComponent.KEY.get(sp);
        if (shop.balance != 0) {
            if (shop.balance > 0) {
                addMana(shop.balance * config().wizardManaPerCoin);
            }
            clearCoins(sp);
        }

        tickFireArrowMarks(sp);
    }

    public void addMana(float amount) {
        this.mana = Mth.clamp(this.mana + amount, 0f, maxMana());
        sync();
    }

    public boolean hasMana(float amount) {
        return this.mana >= amount;
    }

    public void spendMana(float amount) {
        this.mana = Math.max(0f, this.mana - amount);
        sync();
    }

    private void clearCoins(ServerPlayer sp) {
        SREPlayerShopComponent shop = SREPlayerShopComponent.KEY.get(sp);
        if (shop.balance != 0) {
            shop.balance = 0;
            shop.sync();
        }
    }

    public void cycleSpell() {
        Spell[] all = Spell.values();
        selectedSpell = all[(selectedSpell.ordinal() + 1) % all.length];
        sync();
        if (player instanceof ServerPlayer sp) {
            sp.displayClientMessage(Component.translatable("message.noellesroles.wizard.switch_spell",
                    Component.translatable("hud.noellesroles.wizard.spell." + selectedSpell.name().toLowerCase()))
                    .withStyle(ChatFormatting.LIGHT_PURPLE), true);
        }
    }

    public void castSelectedSpell() {
        if (!(player instanceof ServerPlayer sp) || !GameUtils.isPlayerAliveAndSurvival(sp)) {
            return;
        }
        boolean used = switch (selectedSpell) {
            case ARMOR -> {
                castArmorPrompt(sp);
                yield false;
            }
            case FROST -> castFrost(sp);
            case SHADOW -> castShadow(sp);
            case EXPLOSION -> castExplosion(sp);
            case BLINK -> castBlink(sp);
        };
        if (used) {
            SkillMotion.play(sp, gesture(selectedSpell));
            SkillCastAnnounce.tryAnnounce(sp, ModRoles.WIZARD, null);

            ConfigWorldComponent.onPlayerUsedSkill(sp);
        }
    }

    /** 商店快捷施法入口：跳过法术轮盘直接施放指定法术（自身法力/冷却校验不变）。 */
    public boolean quickCast(Spell spell) {
        if (!(player instanceof ServerPlayer sp) || !GameUtils.isPlayerAliveAndSurvival(sp)) {
            return false;
        }
        boolean used = switch (spell) {
            case ARMOR -> false; // 屏障需要指定队友，走原有背包头像交互
            case FROST -> castFrost(sp);
            case SHADOW -> castShadow(sp);
            case EXPLOSION -> castExplosion(sp);
            case BLINK -> castBlink(sp);
        };
        if (used) {
            SkillMotion.play(sp, gesture(spell));
            ConfigWorldComponent.onPlayerUsedSkill(sp);
        }
        return used;
    }

    private void castArmorPrompt(ServerPlayer sp) {
        if (armorUsed) {
            sp.displayClientMessage(Component.translatable("message.noellesroles.wizard.armor_used")
                    .withStyle(ChatFormatting.RED), true);
            return;
        }
        if (!hasMana(config().wizardArmorMinMana)) {
            notEnoughMana(sp);
            return;
        }
        sp.displayClientMessage(Component.translatable("message.noellesroles.wizard.armor_prompt")
                .withStyle(ChatFormatting.AQUA), true);
    }

    public boolean grantShieldTo(ServerPlayer caster, ServerPlayer target) {
        if (armorUsed || !hasMana(config().wizardArmorMinMana) || target == null || target == caster
                || !GameUtils.isPlayerAliveAndSurvival(target)) {
            return false;
        }
        spendMana(mana);
        armorUsed = true;
        io.wifi.starrailexpress.cca.SREArmorPlayerComponent.KEY.get(target).addTimedArmor(
                1, GameConstants.getInTicks(0, config().wizardShieldDurationSeconds), false);
        spawnAura(target, ParticleTypes.ENCHANT);
        target.level().playSound(null, target.blockPosition(), SoundEvents.ANVIL_USE, SoundSource.PLAYERS, 0.6f, 1.6f);
        caster.displayClientMessage(Component.translatable("message.noellesroles.wizard.armor_done",
                target.getDisplayName()).withStyle(ChatFormatting.AQUA), true);
        caster.getCooldowns().addCooldown(ModItems.WIZARD_STAFF,
                io.wifi.starrailexpress.game.GameConstants.ITEM_COOLDOWNS.get(
                        io.wifi.starrailexpress.index.TMMItems.KNIFE));
        SkillMotion.play(caster, Gesture.WARD);
        ConfigWorldComponent.onPlayerUsedSkill(caster);
        return true;
    }

    private boolean castFrost(ServerPlayer sp) {
        if (frostCooldownTicks > 0) {
            sp.displayClientMessage(Component.translatable("message.noellesroles.wizard.spell_cooldown",
                    Math.max(1, (frostCooldownTicks + 19) / 20)).withStyle(ChatFormatting.RED), true);
            return false;
        }
        if (!hasMana(config().wizardFrostMinMana)) {
            notEnoughMana(sp);
            return false;
        }
        spendMana(mana / 2f);
        frostCooldownTicks = GameConstants.getInTicks(0, config().wizardFrostCooldownSeconds);
        sync();
        int duration = GameConstants.getInTicks(0, config().wizardFrostSeconds);
        double range = config().wizardFrostRange;
        int affected = 0;
        for (Player p : sp.level().players()) {
            if (p == sp || !GameUtils.isPlayerAliveAndSurvival(p)) {
                continue;
            }
            if (p.distanceTo(sp) > range) {
                continue;
            }
            p.addEffect(new MobEffectInstance(ModEffects.MOVE_BANED, duration, 0, false, false, true));
            p.addEffect(new MobEffectInstance(ModEffects.TURN_BANED, duration, 0, false, false, true));
            spawnAura(p, ParticleTypes.SNOWFLAKE);
            affected++;
        }
        castFx(sp, SoundEvents.GLASS_BREAK, ParticleTypes.SNOWFLAKE);
        sp.displayClientMessage(Component.translatable("message.noellesroles.wizard.frost_cast", affected)
                .withStyle(ChatFormatting.AQUA), true);
        return true;
    }

    private boolean castShadow(ServerPlayer sp) {
        SREWorldBlackoutComponent blackout = SREWorldBlackoutComponent.KEY.get(sp.level());
        if (!blackout.isBlackoutActive()) {
            sp.displayClientMessage(Component.translatable("message.noellesroles.wizard.shadow_blackout_only")
                    .withStyle(ChatFormatting.RED), true);
            return false;
        }
        if (shadowCooldownTicks > 0) {
            sp.displayClientMessage(Component.translatable("message.noellesroles.wizard.spell_cooldown",
                    Math.max(1, (shadowCooldownTicks + 19) / 20)).withStyle(ChatFormatting.RED), true);
            return false;
        }
        if (!hasMana(config().wizardShadowCost)) {
            notEnoughMana(sp);
            return false;
        }
        spendMana(config().wizardShadowCost);
        shadowCooldownTicks = GameConstants.getInTicks(0, config().wizardShadowCooldownSeconds);
        sync();
        extendShadowDarkness(sp, GameConstants.getInTicks(0, config().wizardShadowSeconds));
        castFx(sp, SoundEvents.WITHER_AMBIENT, ParticleTypes.SMOKE);
        sp.displayClientMessage(Component.translatable("message.noellesroles.wizard.shadow_cast")
                .withStyle(ChatFormatting.DARK_PURPLE), true);
        return true;
    }

    private void extendShadowDarkness(ServerPlayer sp, int extension) {
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(sp.level());
        for (Player p : sp.level().players()) {
            if (!GameUtils.isPlayerAliveAndSurvival(p)) {
                continue;
            }
            SRERole role = gameWorld.getRole(p);
            if (role != null && role.canUseKiller()) {
                continue;
            }
            int blindness = p.hasEffect(MobEffects.BLINDNESS) ? p.getEffect(MobEffects.BLINDNESS).getDuration() : 0;
            int darkness = p.hasEffect(MobEffects.DARKNESS) ? p.getEffect(MobEffects.DARKNESS).getDuration() : 0;
            p.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, blindness + extension, 0, false, false, false));
            p.addEffect(new MobEffectInstance(MobEffects.DARKNESS, darkness + extension, 0, false, false, false));
        }
    }

    private boolean castExplosion(ServerPlayer sp) {
        // 注意：这里不再按本局累计击杀数封禁施放。
        // wizardFireballMaxKills 是「一次九环火球最多杀几人」，上限在 WizardSpells.explode 里按单次结算。
        // 旧逻辑用累计额度，巫师杀掉 3 人后就永久无法再用这个技能，与配置语义不符。
        if (config().wizardFireballMaxKills <= 0) {
            sp.displayClientMessage(Component.translatable("message.noellesroles.wizard.fireball_kill_limit",
                    config().wizardFireballMaxKills).withStyle(ChatFormatting.RED), true);
            return false;
        }
        if (explosionArmed) {
            sp.displayClientMessage(Component.translatable("message.noellesroles.wizard.explosion_already")
                    .withStyle(ChatFormatting.GOLD), true);
            return false;
        }
        if (explosionCooldownTicks > 0) {
            sp.displayClientMessage(Component.translatable("message.noellesroles.wizard.spell_cooldown",
                    Math.max(1, (explosionCooldownTicks + 19) / 20)).withStyle(ChatFormatting.RED), true);
            return false;
        }
        if (!hasMana(config().wizardExplosionMinMana)) {
            notEnoughMana(sp);
            return false;
        }
        spendMana(mana * Math.max(0, Math.min(100, config().wizardExplosionManaPercentCost)) / 100f);
        explosionArmed = true;
        explosionCooldownTicks = GameConstants.getInTicks(0, config().wizardExplosionCooldownSeconds);
        sync();
        castFx(sp, SoundEvents.FIRECHARGE_USE, ParticleTypes.LAVA);
        sp.displayClientMessage(Component.translatable("message.noellesroles.wizard.explosion_armed")
                .withStyle(ChatFormatting.RED), true);
        return true;
    }

    /**
     * 闪影步：向视线方向短距离瞬移（遇方块提前落点），留下一缕烟雾。
     * 平价机动技，弥补巫师「只会开炮」的单一玩法。
     */
    private boolean castBlink(ServerPlayer sp) {
        if (blinkCooldownTicks > 0) {
            sp.displayClientMessage(Component.translatable("message.noellesroles.wizard.spell_cooldown",
                    Math.max(1, (blinkCooldownTicks + 19) / 20)).withStyle(ChatFormatting.RED), true);
            return false;
        }
        if (!hasMana(config().wizardBlinkCost)) {
            notEnoughMana(sp);
            return false;
        }
        if (!(sp.level() instanceof ServerLevel sl)) {
            return false;
        }

        Vec3 eye = sp.getEyePosition();
        // 位移只取水平方向（无 Y 轴分量）；垂直看时退化为面朝方向
        Vec3 look = sp.getLookAngle();
        Vec3 dir = new Vec3(look.x, 0, look.z);
        dir = dir.lengthSqr() < 1.0e-4
                ? Vec3.directionFromRotation(0, sp.getYRot())
                : dir.normalize();
        double maxDist = Math.max(2.0, config().wizardBlinkDistance);
        Vec3 wanted = eye.add(dir.scale(maxDist));
        var hit = sl.clip(new net.minecraft.world.level.ClipContext(eye, wanted,
                net.minecraft.world.level.ClipContext.Block.COLLIDER,
                net.minecraft.world.level.ClipContext.Fluid.NONE, sp));
        Vec3 target = hit.getType() == net.minecraft.world.phys.HitResult.Type.MISS
                ? wanted
                : hit.getLocation().subtract(dir.scale(0.6));
        // 落点取脚部高度，并避免卡进方块
        Vec3 feet = new Vec3(target.x, target.y - sp.getEyeHeight(), target.z);
        if (feet.y < sp.getY() - 6) {
            feet = new Vec3(feet.x, sp.getY(), feet.z);
        }

        spendMana(config().wizardBlinkCost);
        blinkCooldownTicks = GameConstants.getInTicks(0, config().wizardBlinkCooldownSeconds);
        sync();

        Vec3 from = sp.position();
        sp.teleportTo(sl, feet.x, feet.y, feet.z, Set.of(), sp.getYRot(), sp.getXRot());
        sp.setDeltaMovement(Vec3.ZERO);
        sp.fallDistance = 0.0F;
        sl.sendParticles(ParticleTypes.LARGE_SMOKE, from.x, from.y + 1.0, from.z, 16, 0.3, 0.6, 0.3, 0.02);
        sl.sendParticles(ParticleTypes.WITCH, feet.x, feet.y + 1.0, feet.z, 10, 0.3, 0.6, 0.3, 0.02);
        sl.playSound(null, sp.blockPosition(), SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 0.7f, 1.3f);
        sp.displayClientMessage(Component.translatable("message.noellesroles.wizard.blink_cast")
                .withStyle(ChatFormatting.LIGHT_PURPLE), true);
        return true;
    }

    public void castStaff(ServerPlayer sp) {
        if (explosionArmed) {
            explosionArmed = false;
            sync();
            WizardSpells.castNineRingFireball(this, sp);
            // 回放记录：xxx 使用法杖释放了 xx
            ReplayEventLog.record("replay.event.wand.spell", ReplayEventLog.player(sp),
                    Component.translatable("replay.event.wand.spell.nine_ring_fireball"));
        } else {
            if (sp.getCooldowns().isOnCooldown(ModItems.WIZARD_STAFF)) {
                return;
            }
            if (sp.level() instanceof ServerLevel sl) {
                sl.playSound(null, sp.blockPosition(), SoundEvents.BLAZE_SHOOT,
                        SoundSource.PLAYERS, 0.8f, 1.2f);
            }
            WizardSpells.castFireArrow(this, sp);
            // 回放记录：xxx 使用法杖释放了 xx
            ReplayEventLog.record("replay.event.wand.spell", ReplayEventLog.player(sp),
                    Component.translatable("replay.event.wand.spell.fire_arrow"));
        }
    }

    public void onFireArrowHit(ServerPlayer caster, ServerPlayer target) {
        FireArrowMark mark = fireArrowMarks.computeIfAbsent(target.getUUID(), ignored -> new FireArrowMark());
        if (mark.deathTicks > 0) {
            return;
        }
        mark.hits++;
        int needed = 3;
        if (mark.hits >= needed) {
            mark.deathTicks = GameConstants.getInTicks(0, config().wizardFireArrowDeathDelaySeconds);
            target.displayClientMessage(Component.translatable("message.noellesroles.wizard.fire_arrow_hit")
                    .withStyle(ChatFormatting.RED), true);
            // 致命标记：受害者屏幕边缘泛起浓重暗红，强化“被暗杀”的临场感
            sendScreenEdge(target, 0.85f);
            // 施法者获得明确的击杀反馈（含目标名字）
            caster.displayClientMessage(Component.translatable("message.noellesroles.wizard.fire_arrow_kill_caster",
                    target.getDisplayName(),
                    Math.max(1, config().wizardFireArrowDeathDelaySeconds)).withStyle(ChatFormatting.DARK_RED), true);
        } else {
            target.displayClientMessage(Component.translatable("message.noellesroles.wizard.fire_arrow_stack",
                    mark.hits, needed).withStyle(ChatFormatting.GOLD), true);
            // 非致命命中：较淡的暗红警示
            sendScreenEdge(target, 0.45f);
            // 施法者获得命中反馈（含目标名字与当前层数）
            caster.displayClientMessage(Component.translatable("message.noellesroles.wizard.fire_arrow_hit_caster",
                    target.getDisplayName(), mark.hits, needed).withStyle(ChatFormatting.GOLD), true);
        }
        sync();
    }

    /** 向受害者发送屏幕边缘暗红效果，渲染“被暗杀”的临场压迫感。 */
    private void sendScreenEdge(ServerPlayer target, float intensity) {
        ServerPlayNetworking.send(target,
                new TriggerScreenEdgeEffectPayload(0x780000, 700L, intensity));
    }

    private void tickFireArrowMarks(ServerPlayer caster) {
        if (fireArrowMarks.isEmpty()) {
            return;
        }
        // 快照迭代：击杀链可能重入并改动 fireArrowMarks（职业撤销/回溯都会 clear 本集合）。
        for (Map.Entry<UUID, FireArrowMark> entry : new ArrayList<>(fireArrowMarks.entrySet())) {
            Player target = caster.level().getPlayerByUUID(entry.getKey());
            if (!(target instanceof ServerPlayer serverTarget) || !GameUtils.isPlayerAliveAndSurvival(target)) {
                fireArrowMarks.remove(entry.getKey(), entry.getValue());
                continue;
            }
            FireArrowMark mark = entry.getValue();
            if (mark.deathTicks <= 0) {
                continue;
            }
            mark.deathTicks--;
            if (mark.deathTicks <= 0) {
                GameUtils.killPlayer(serverTarget, true, caster, Noellesroles.id("wizard_fire_arrow"));
                onKillWhileShielded();
                caster.getCooldowns().addCooldown(ModItems.WIZARD_STAFF,
                        io.wifi.starrailexpress.game.GameConstants.ITEM_COOLDOWNS.get(
                                io.wifi.starrailexpress.index.TMMItems.KNIFE));
                fireArrowMarks.remove(entry.getKey(), entry.getValue());
            }
        }
    }

    public boolean usePotion(ServerPlayer sp) {
        if (sp.getCooldowns().isOnCooldown(ModItems.WIZARD_POTION)) {
            sp.displayClientMessage(Component.translatable("message.noellesroles.wizard.potion_cd",
                    Math.max(1, Math.round(sp.getCooldowns().getCooldownPercent(ModItems.WIZARD_POTION, 0f)
                            * 160)))
                    .withStyle(ChatFormatting.RED), true);
            return false;
        }
        sp.getCooldowns().addCooldown(ModItems.WIZARD_POTION, GameConstants.getInTicks(0, 160));
        addMana(config().wizardPotionManaGain);
        io.wifi.starrailexpress.cca.SREArmorPlayerComponent.KEY.get(sp).addArmor();
        potionShieldTicks = GameConstants.getInTicks(0, config().wizardPotionImmuneSeconds);
        potionKilledPlayer = false;
        sync();
        castFx(sp, SoundEvents.BREWING_STAND_BREW, ParticleTypes.WITCH);
        sp.displayClientMessage(Component.translatable("message.noellesroles.wizard.potion_used")
                .withStyle(ChatFormatting.LIGHT_PURPLE), true);
        return true;
    }

    public void onPotionShieldBroken() {
        if (potionShieldTicks <= 0) {
            return;
        }
        potionShieldTicks = 0;
        spendMana(config().wizardPotionManaGain);
        applyPotionKillPenalty();
        sync();
    }

    private void expirePotionShield(ServerPlayer sp) {
        io.wifi.starrailexpress.cca.SREArmorPlayerComponent armor = io.wifi.starrailexpress.cca.SREArmorPlayerComponent.KEY
                .get(sp);
        if (armor.getArmor() > 0) {
            armor.removeArmor();
        }
        applyPotionKillPenalty();
        sync();
    }

    private void applyPotionKillPenalty() {
        if (potionKilledPlayer)
            return;
        float penalty = this.mana / 2f;
        if (penalty > 0) {
            spendMana(penalty);
            if (player instanceof ServerPlayer sp) {
                sp.displayClientMessage(Component.translatable("message.noellesroles.wizard.potion_no_kill_penalty",
                        Math.round(penalty))
                        .withStyle(ChatFormatting.RED), true);
            }
        }
    }

    public void onKillWhileShielded() {
        if (potionShieldTicks > 0) {
            potionKilledPlayer = true;
        }
    }

    private void notEnoughMana(ServerPlayer sp) {
        sp.displayClientMessage(Component.translatable("message.noellesroles.wizard.no_mana")
                .withStyle(ChatFormatting.RED), true);
    }

    private void castFx(ServerPlayer sp, net.minecraft.sounds.SoundEvent sound,
            net.minecraft.core.particles.ParticleOptions particle) {
        if (sp.level() instanceof ServerLevel sl) {
            sl.playSound(null, sp.blockPosition(), sound, SoundSource.PLAYERS, 1.2f, 1.0f);
            Vec3 eye = sp.getEyePosition();
            sl.sendParticles(particle, eye.x, eye.y, eye.z, 40, 0.6, 0.6, 0.6, 0.1);
        }
    }

    private void spawnAura(Player target, net.minecraft.core.particles.ParticleOptions particle) {
        if (target.level() instanceof ServerLevel sl) {
            sl.sendParticles(particle, target.getX(), target.getY() + 1.0, target.getZ(),
                    20, 0.4, 0.8, 0.4, 0.05);
        }
    }

    @Override
    public void writeToSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
        tag.putFloat("mana", this.mana);
        tag.putInt("selectedSpell", this.selectedSpell.ordinal());
        tag.putBoolean("explosionArmed", this.explosionArmed);
        tag.putInt("potionShieldTicks", this.potionShieldTicks);
        tag.putBoolean("armorUsed", this.armorUsed);
        tag.putInt("frostCooldownTicks", this.frostCooldownTicks);
        tag.putInt("shadowCooldownTicks", this.shadowCooldownTicks);
        tag.putInt("explosionCooldownTicks", this.explosionCooldownTicks);
        tag.putInt("blinkCooldownTicks", this.blinkCooldownTicks);
        tag.putInt("fireballKills", this.fireballKills);
    }

    @Override
    public void readFromSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
        this.mana = tag.getFloat("mana");
        this.selectedSpell = Spell.values()[Math.floorMod(tag.getInt("selectedSpell"), Spell.values().length)];
        this.explosionArmed = tag.getBoolean("explosionArmed");
        this.potionShieldTicks = tag.getInt("potionShieldTicks");
        this.armorUsed = tag.getBoolean("armorUsed");
        this.frostCooldownTicks = tag.getInt("frostCooldownTicks");
        this.shadowCooldownTicks = tag.getInt("shadowCooldownTicks");
        this.explosionCooldownTicks = tag.getInt("explosionCooldownTicks");
        this.blinkCooldownTicks = tag.getInt("blinkCooldownTicks");
        this.fireballKills = tag.getInt("fireballKills");
    }

    private static final class FireArrowMark {
        int hits;
        int deathTicks;
    }
}
