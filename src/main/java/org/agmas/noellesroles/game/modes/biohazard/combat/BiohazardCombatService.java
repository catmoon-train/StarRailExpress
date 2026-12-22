package org.agmas.noellesroles.game.modes.biohazard.combat;

import io.wifi.starrailexpress.cca.SREArmorPlayerComponent;
import io.wifi.starrailexpress.cca.SREPlayerShopComponent;
import io.wifi.starrailexpress.content.block_entity.SmallDoorBlockEntity;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.anticheat.ClickAntiCheat;
import org.agmas.noellesroles.content.effects.StatusAilmentHandler;
import net.minecraft.core.particles.ParticleTypes;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.index.TMMItems;
import io.wifi.starrailexpress.index.TMMSounds;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import io.wifi.starrailexpress.util.ParticleFx;
import org.agmas.noellesroles.content.item.ReinforcementItem;
import org.agmas.noellesroles.content.item.SpecialWeaponHitFeedback;
import org.agmas.noellesroles.game.modes.biohazard.BioFaction;
import org.agmas.noellesroles.game.modes.biohazard.BiohazardRules;
import org.agmas.noellesroles.game.modes.biohazard.BioStrain;
import org.agmas.noellesroles.game.modes.biohazard.cinematic.BiohazardIntroService;
import org.agmas.noellesroles.game.modes.biohazard.content.BioGunItem;
import org.agmas.noellesroles.game.modes.biohazard.content.BiohazardItems;
import org.agmas.noellesroles.game.modes.biohazard.content.BioShockGrenadeEntity;
import org.agmas.noellesroles.game.modes.biohazard.network.BiohazardPayloads;
import org.agmas.noellesroles.game.modes.biohazard.roguelike.BiohazardCardId;
import org.agmas.noellesroles.game.modes.biohazard.roguelike.BiohazardSynergy;
import org.agmas.noellesroles.game.modes.biohazard.session.BiohazardSession;
import org.agmas.noellesroles.game.modes.biohazard.session.BiohazardSessions;
import org.agmas.noellesroles.game.roles.killer.dream.DreamHealthComponent;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.vehicle.VehicleEntity;
import org.agmas.noellesroles.init.ModEntities;
import org.agmas.noellesroles.init.ModItems;
import org.agmas.noellesroles.vehicle.VehicleGunfire;
import org.joml.Vector3f;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

public final class BiohazardCombatService {
    private static final Map<UUID, Long> LAST_SHOT_TICK = new ConcurrentHashMap<>();

    private BiohazardCombatService() {}

    public static void clearRuntimeState() {
        LAST_SHOT_TICK.clear();
        ACID_ORBS.clear();
    }

    public static void handleGunAction(ServerPlayer shooter, BiohazardPayloads.BioGunActionC2SPayload payload) {
        ServerLevel level = shooter.serverLevel();
        if (shooter.isSpectator() || shooter.hasEffect(ModEffects.USED_BANED)) {
            return;
        }
        ItemStack stack = shooter.getMainHandItem();
        if (!(stack.getItem() instanceof BioGunItem gunItem)) {
            return;
        }
        BiohazardGunSpec spec = gunItem.spec();

        BiohazardSession session = BiohazardSessions.active(level);
        BiohazardSession.PlayerState st = null;
        if (session != null) {
            if (!GameUtils.isPlayerAliveAndSurvival(shooter)) {
                return;
            }
            BiohazardSession.Phase phase = session.phase();
            if (phase == BiohazardSession.Phase.INTRO || phase == BiohazardSession.Phase.ENDED) {
                return;
            }
            st = session.state(shooter.getUUID());
            if (st == null || !st.faction.isHumanAligned() || st.cocoonUntilTick > 0L) {
                return;
            }
        }

        if (payload.action() == BiohazardPayloads.BioGunActionC2SPayload.ACTION_RELOAD) {
            startReload(level, shooter, stack, gunItem, spec, session);
            return;
        }
        boolean isFire = payload.action() == BiohazardPayloads.BioGunActionC2SPayload.ACTION_FIRE
                || payload.action() == BiohazardPayloads.BioGunActionC2SPayload.ACTION_FIRE_ADS;
        if (!isFire) {
            return;
        }
        boolean isAds = payload.action() == BiohazardPayloads.BioGunActionC2SPayload.ACTION_FIRE_ADS;
        if (shooter.getCooldowns().isOnCooldown(gunItem)) {
            return;
        }
        long now = level.getGameTime();
        long prev = LAST_SHOT_TICK.getOrDefault(shooter.getUUID(), 0L);
        if (now - prev < Math.max(1, spec.fireIntervalTicks - 1)) return;
        if (!spec.hasInfiniteClip()) {
            int ammo = BioGunItem.getAmmo(stack, spec);
            if (ammo <= 0) {
                startReload(level, shooter, stack, gunItem, spec, session);
                return;
            }
            boolean commando = session != null && session.isCommandoHero(shooter.getUUID());
            boolean freeShot = commando || (session != null
                    && session.hasCard(shooter.getUUID(), BiohazardCardId.H_GUNSMITH_OVERCLOCK)
                    && shooter.getRandom().nextFloat() < 0.25F);
            if (!freeShot) {
                BioGunItem.setAmmo(stack, spec, ammo - 1);
            }
        }

        LAST_SHOT_TICK.put(shooter.getUUID(), now);
        if (shooter.isSprinting()) {
            shooter.setSprinting(false);
        }

        if (st != null) {
            st.shotCounter++;
        }
        int shotIdx = st != null ? st.shotCounter : 0;
        boolean silverShot = session != null && session.hasCard(shooter.getUUID(), BiohazardCardId.H_SHERIFF_SILVER_CORE)
                && (shotIdx % 4 == 0);
        boolean cryoShot = session != null && session.hasCard(shooter.getUUID(), BiohazardCardId.H_CRYO_ROUNDS)
                && (shotIdx % 3 == 0);
        boolean railShot = session != null && session.hasCard(shooter.getUUID(), BiohazardCardId.H_RAILGUN_CAPACITOR)
                && (now - prev >= 24L);
        boolean sniperFocus = session != null && session.hasCard(shooter.getUUID(), BiohazardCardId.H_EXECUTIONER_TRIGGER);
        boolean ballisticSyn = session != null && session.hasSynergy(shooter.getUUID(), BiohazardSynergy.BALLISTIC);
        int moralePct = session != null ? session.currentHumanMoralePct(level) : 100;

        float pitch = Mth.clamp(payload.pitch(), -90.0F, 90.0F);
        float yaw = payload.yaw();
        Vec3 forward = Vec3.directionFromRotation(pitch, yaw).normalize();
        Vec3 eye = shooter.getEyePosition(1.0F);
        float spread = spec.spread;
        if (isAds) {
            spread *= (spec.profile == BiohazardGunSpec.HEAVY_RIFLE ? 0.14F : 0.48F);
        }
        if (shooter.isShiftKeyDown()) {
            spread *= (spec.profile == BiohazardGunSpec.LMG ? 0.45F : (spec.profile == BiohazardGunSpec.M4A1 ? 0.50F : 0.65F));
            if (session != null && session.hasCard(shooter.getUUID(), BiohazardCardId.H_STABLE)) spread *= 0.8F;
        }
        if (sniperFocus) spread *= 0.55F;

        List<BiohazardPayloads.TraceSegment> segments = new ArrayList<>(spec.pellets);
        List<VehicleGunfire.Hit> vehicleHits = new ArrayList<>();
        for (int p = 0; p < spec.pellets; p++) {
            Vec3 dir = applySpread(forward, spread, shooter.getRandom());
            segments.add(tracePellet(level, session, shooter, spec, eye, dir,
                    silverShot, cryoShot, railShot, sniperFocus, ballisticSyn, moralePct, vehicleHits));
        }
        // 每颗弹丸沿自身散布方向求交，整枪判完再逐点结算，不让同一发霰弹打穿刚被摧毁的车。
        for (var hit : vehicleHits) {
            hit.damage(shooter, spec.bodyDamage * VehicleGunfire.HANDGUN / BiohazardGunSpec.PISTOL.bodyDamage);
        }

        BiohazardPayloads.BioGunShotFxS2CPayload fxPkt = new BiohazardPayloads.BioGunShotFxS2CPayload(
                shooter.getId(),
                (byte) spec.ordinal(),
                (float) eye.x, (float) eye.y - 0.08F, (float) eye.z,
                segments);
        for (ServerPlayer viewer : level.players()) {
            if (viewer.distanceToSqr(shooter) <= 68.0D * 68.0D) {
                ServerPlayNetworking.send(viewer, fxPkt);
            }
        }
    }

    private static void startReload(
            ServerLevel level,
            ServerPlayer shooter,
            ItemStack stack,
            BioGunItem gunItem,
            BiohazardGunSpec spec,
            BiohazardSession session) {
        if (spec.hasInfiniteClip() || shooter.getCooldowns().isOnCooldown(gunItem)) {
            return;
        }
        int cur = BioGunItem.getAmmo(stack, spec);
        if (cur >= spec.magSize) {
            return;
        }
        int reloadTicks = spec.reloadTicks;
        if (session != null) {
            if (session.hasCard(shooter.getUUID(), BiohazardCardId.H_SHERIFF_SILVER_CORE)) {
                reloadTicks = Math.max(12, Math.round(reloadTicks * 0.72F));
            }
            if (session.hasCard(shooter.getUUID(), BiohazardCardId.H_GUNSMITH_OVERCLOCK)) {
                reloadTicks = Math.max(10, Math.round(reloadTicks * 0.78F));
            }
            if (session.crisis().isOverdriveActive(level.getGameTime())) {
                reloadTicks = Math.max(8, reloadTicks / 2);
            }
            if (session.isCommandoHero(shooter.getUUID())) {
                reloadTicks = Math.min(reloadTicks, 10);
            }
        }
        if (session != null) reloadTicks = BiohazardRules.reloadDuration(reloadTicks);
        shooter.getCooldowns().addCooldown(gunItem, reloadTicks);
        if (session != null && session.hasCard(shooter.getUUID(), BiohazardCardId.H_REBOUND)) {
            shooter.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 30, 0, false, false, true));
        }
        BioGunItem.setAmmo(stack, spec, spec.magSize);

        if (session != null && session.hasCard(shooter.getUUID(), BiohazardCardId.H_ADRENALINE_STIM)) {
            shooter.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 50, 1, false, true, true));
        }
        if (session != null && session.hasSynergy(shooter.getUUID(), BiohazardSynergy.BALLISTIC)) {
            for (ServerPlayer z : level.players()) {
                if (GameUtils.isPlayerAliveAndSurvival(z) && session.factionOf(z.getUUID()).isInfected()
                        && !session.isTransforming(z.getUUID())
                        && z.distanceToSqr(shooter) <= 3.2D * 3.2D) {
                    Vec3 push = z.position().subtract(shooter.position());
                    if (push.lengthSqr() > 1e-4) {
                        Vec3 n = push.normalize();
                        SpecialWeaponHitFeedback.knockback(z, 0.65D, -n.x, -n.z);
                    }
                }
            }
        }

        var pkt = new BiohazardPayloads.BioReloadStateS2CPayload(shooter.getId(), (byte) spec.ordinal(), reloadTicks);
        for (ServerPlayer viewer : level.players()) {
            if (viewer.distanceToSqr(shooter) <= 48.0D * 48.0D) {
                ServerPlayNetworking.send(viewer, pkt);
            }
        }
    }

    private static BiohazardPayloads.TraceSegment tracePellet(
            ServerLevel level,
            BiohazardSession session,
            ServerPlayer shooter,
            BiohazardGunSpec spec,
            Vec3 eye,
            Vec3 dir,
            boolean silverShot,
            boolean cryoShot,
            boolean railShot,
            boolean sniperFocus,
            boolean ballisticSyn,
            int moralePct,
            List<VehicleGunfire.Hit> vehicleHits) {
        Vec3 maxEnd = eye.add(dir.scale(spec.range));
        BlockHitResult blockHit = level.clip(new ClipContext(
                eye, maxEnd, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, shooter));
        Vec3 wallEnd = blockHit.getType() != HitResult.Type.MISS ? blockHit.getLocation() : maxEnd;
        var car = VehicleGunfire.clip(shooter, eye, wallEnd);
        if (car != null) wallEnd = car.point();
        double maxDist = eye.distanceTo(wallEnd);
        if (session == null) {
            // 空军制式枪械在普通模式下要打玩家：生化模式的玩家命中结算全部依赖会话，
            // 无会话时走这条与之同规则的结算。
            if (spec == BiohazardGunSpec.AIRFORCE_SMG || spec == BiohazardGunSpec.AIRFORCE_AMR) {
                return traceAirForcePlayers(level, shooter, spec, eye, wallEnd, dir, blockHit, car, vehicleHits);
            }
            AABB sweepSandbox = new AABB(eye, wallEnd).inflate(0.5D);
            LivingEntity bestMob = null;
            double bestDist = maxDist;
            Vec3 bestHit = wallEnd;
            for (var ent : level.getEntities(shooter, sweepSandbox, e -> e instanceof LivingEntity && !(e instanceof net.minecraft.world.entity.player.Player) && e.isAlive())) {
                Optional<Vec3> hitOpt = ent.getBoundingBox().inflate(0.14D).clip(eye, wallEnd);
                if (hitOpt.isPresent()) {
                    double d = eye.distanceTo(hitOpt.get());
                    if (d < bestDist) {
                        bestDist = d;
                        bestMob = (LivingEntity) ent;
                        bestHit = hitOpt.get();
                    }
                }
            }
            if (bestMob != null) {
                bestMob.knockback(spec.knockback * 0.45D, -dir.x, -dir.z);
                bestMob.hurtMarked = true;
                boolean hs = bestHit.y >= bestMob.getY() + bestMob.getBbHeight() * 0.72D;
                return new BiohazardPayloads.TraceSegment((float) bestHit.x, (float) bestHit.y, (float) bestHit.z,
                        hs ? BiohazardPayloads.BioGunShotFxS2CPayload.HIT_HEADSHOT : BiohazardPayloads.BioGunShotFxS2CPayload.HIT_FLESH);
            }
            if (car != null) return vehicleImpact(vehicleHits, car);
            byte kind = spec.hasChainArc() ? BiohazardPayloads.BioGunShotFxS2CPayload.HIT_PLASMA
                    : (blockHit.getType() != HitResult.Type.MISS
                    ? BiohazardPayloads.BioGunShotFxS2CPayload.HIT_WALL
                    : BiohazardPayloads.BioGunShotFxS2CPayload.HIT_AIR);
            return new BiohazardPayloads.TraceSegment((float) wallEnd.x, (float) wallEnd.y, (float) wallEnd.z, kind);
        }

        record HitCandidate(ServerPlayer player, double dist, Vec3 pos) {}
        List<HitCandidate> candidates = new ArrayList<>();
        AABB sweepBox = new AABB(eye, wallEnd).inflate(0.5D);
        for (ServerPlayer target : level.players()) {
            if (target == shooter || !GameUtils.isPlayerAliveAndSurvival(target)) continue;
            AABB box = target.getBoundingBox().inflate(0.14D);
            if (!sweepBox.intersects(box)) continue;
            Optional<Vec3> hitOpt = box.clip(eye, wallEnd);
            BiohazardSession.PlayerState tst = session.state(target.getUUID());
            if (tst == null || !tst.faction.isInfected() || tst.cocoonUntilTick > 0L) continue;
            if (hitOpt.isPresent() && eye.distanceTo(hitOpt.get()) <= maxDist
                    && target.getRootVehicle() instanceof VehicleEntity carOccupied
                    && carOccupied != shooter.getRootVehicle() && (car == null || car.target() != carOccupied)) {
                vehicleHits.add(new VehicleGunfire.Hit(carOccupied, hitOpt.get()));
                continue;
            }
            if (hitOpt.isPresent()) {
                double d = eye.distanceTo(hitOpt.get());
                if (d <= maxDist) {
                    candidates.add(new HitCandidate(target, d, hitOpt.get()));
                }
            }
        }
        candidates.sort(Comparator.comparingDouble(HitCandidate::dist));

        if (candidates.isEmpty()) {
            if (car != null) return vehicleImpact(vehicleHits, car);
            byte kind;
            if (railShot) kind = BiohazardPayloads.BioGunShotFxS2CPayload.HIT_RAIL;
            else if (spec.hasChainArc()) kind = BiohazardPayloads.BioGunShotFxS2CPayload.HIT_PLASMA;
            else kind = blockHit.getType() != HitResult.Type.MISS
                    ? BiohazardPayloads.BioGunShotFxS2CPayload.HIT_WALL
                    : BiohazardPayloads.BioGunShotFxS2CPayload.HIT_AIR;
            return new BiohazardPayloads.TraceSegment((float) wallEnd.x, (float) wallEnd.y, (float) wallEnd.z, kind);
        }

        int pen = spec.maxPenetration + (ballisticSyn ? 1 : 0) + (railShot ? 1 : 0)
                + (spec.profile == BiohazardGunSpec.LMG && shooter.isShiftKeyDown() ? 1 : 0);
        boolean commando = session.isCommandoHero(shooter.getUUID());
        int maxHits = Math.min(pen, candidates.size());
        byte lastKind = BiohazardPayloads.BioGunShotFxS2CPayload.HIT_FLESH;
        Vec3 finalPos = wallEnd;

        for (int i = 0; i < maxHits; i++) {
            HitCandidate c = candidates.get(i);
            ServerPlayer target = c.player();
            finalPos = c.pos();
            boolean headshot = c.pos().y >= target.getY() + target.getBbHeight() * 0.72D;
            int dmg = headshot ? spec.headDamage : spec.bodyDamage;
            if (headshot && session.hasSynergy(target.getUUID(), BiohazardSynergy.MUTATION)) {
                int bonus = Math.max(0, spec.headDamage - spec.bodyDamage);
                dmg = spec.bodyDamage + Math.round(bonus * 0.75F);
            }
            if (silverShot) dmg = Math.round(dmg * 1.5F);
            if (railShot) dmg = Math.round(dmg * 1.6F);
            if (sniperFocus) dmg = Math.round(dmg * (headshot ? 1.25F : 1.15F));
            if (headshot && ballisticSyn) dmg = Math.round(dmg * 1.12F);
            if (commando) dmg = Math.round(dmg * BiohazardRules.COMMANDO_DAMAGE_SCALE);
            if (c.dist() > 12.0D && session.hasCard(shooter.getUUID(), BiohazardCardId.H_SNAPSHOT)) {
                dmg = Math.round(dmg * 1.08F);
            }

            DreamHealthComponent targetHp = DreamHealthComponent.KEY.get(target);
            if (cryoShot && targetHp.currentHealth() * 2 > targetHp.effectiveMaxHealth()) {
                dmg += 8;
            }
            dmg = BiohazardRules.scaleDamageByMorale(dmg, moralePct);

            if (railShot) {
                lastKind = BiohazardPayloads.BioGunShotFxS2CPayload.HIT_RAIL;
            } else if (spec.hasChainArc()) {
                lastKind = BiohazardPayloads.BioGunShotFxS2CPayload.HIT_PLASMA;
            } else {
                lastKind = headshot
                        ? BiohazardPayloads.BioGunShotFxS2CPayload.HIT_HEADSHOT
                        : BiohazardPayloads.BioGunShotFxS2CPayload.HIT_FLESH;
            }

            long hitNow = level.getGameTime();
            SpecialWeaponHitFeedback.hit(shooter, target);
            float kbMult = session.recordHitAndGetKnockbackMult(target, shooter, hitNow, true);
            var targetState = session.state(target.getUUID());
            boolean breakthrough = hitNow < targetState.breakthroughUntil;
            boolean recovery = targetState.ownedCards.contains(BiohazardCardId.Z_QUICK_RECOVERY);
            double kb = spec.knockback
                    * (breakthrough ? 0.5D : 1.0D)
                    * (targetState.ownedCards.contains(BiohazardCardId.Z_SHOCK_ABSORBER) ? 0.8D : 1.0D)
                    * (railShot ? 1.5D : 1.0D)
                    * (spec.profile == BiohazardGunSpec.SHOTGUN && c.dist() < 6.0D ? 1.35D : 1.0D)
                    * (session.hasCard(target.getUUID(), BiohazardCardId.Z_PHANTOM_STALK) ? 0.55D : 1.0D)
                    * (target.onGround() && session.hasCard(target.getUUID(), BiohazardCardId.Z_ANCHOR) ? 0.8D : 1.0D)
                    * (session.state(target.getUUID()).strain == BioStrain.BASTION ? 0.75D : 1.0D)
                    * kbMult;
            SpecialWeaponHitFeedback.knockback(target, kb, -dir.x, -dir.z);

            MobEffectInstance speed = target.getEffect(MobEffects.MOVEMENT_SPEED);
            MobEffectInstance slow = target.getEffect(MobEffects.MOVEMENT_SLOWDOWN);
            boolean capAtOne = breakthrough || session.hasCard(target.getUUID(), BiohazardCardId.Z_PHANTOM_STALK)
                    || session.hasCrowdArmor(target.getUUID(), hitNow);
            BiohazardRules.SlownessResult sr = BiohazardRules.computeNextSlowness(
                    speed != null, slow != null ? slow.getAmplifier() : -1, capAtOne);
            if (sr.removeSpeed() && !session.hasSynergy(target.getUUID(), BiohazardSynergy.COUNTERFLOW)) {
                target.removeEffect(MobEffects.MOVEMENT_SPEED);
            }
            int slowTicks = BiohazardRules.pressureTicks(spec.profile == BiohazardGunSpec.SMG ? 9 : sr.durationTicks(), recovery);
            target.addEffect(new MobEffectInstance(
                    MobEffects.MOVEMENT_SLOWDOWN, slowTicks, sr.amplifier(), false, true, true));

            if (cryoShot) {
                target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN,
                        BiohazardRules.pressureTicks(16, recovery), breakthrough ? 0 : 3, false, true, true));
                ParticleFx.sendCustom(level, BiohazardIntroService.FX_FROST_BURST, c.pos(), 12, 1.2F);
            }
            session.applyVirtualDamage(target, shooter, dmg, GameConstants.DeathReasons.GUN_SHOT, false, headshot);

            if (spec.hasChainArc() && i == 0) {
                boolean largeLobby = session.totalPlayers() >= 16;
                int maxChain = largeLobby ? 3 : 2;
                float chainRange = largeLobby ? 3.3F : 2.8F;
                double chainRangeSq = chainRange * chainRange;
                ParticleFx.sendCustom(level, BiohazardIntroService.FX_PLASMA_ARC, c.pos(), 10, chainRange);
                int chained = 0;
                for (ServerPlayer arcTarget : level.players()) {
                    if (chained >= maxChain) break;
                    if (arcTarget == target || arcTarget == shooter || !GameUtils.isPlayerAliveAndSurvival(arcTarget)) continue;
                    BiohazardSession.PlayerState ast = session.state(arcTarget.getUUID());
                    if (ast == null || !ast.faction.isInfected() || ast.cocoonUntilTick > 0L) continue;
                    if (arcTarget.position().distanceToSqr(target.position()) <= chainRangeSq) {
                        chained++;
                        int arcSlow = BiohazardRules.pressureTicks(10, ast.ownedCards.contains(BiohazardCardId.Z_QUICK_RECOVERY));
                        arcTarget.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, arcSlow,
                                hitNow < ast.breakthroughUntil ? 0 : 1, false, true, true));
                        session.applyVirtualDamage(arcTarget, shooter,
                                BiohazardRules.scaleDamageByMorale(BiohazardGunSpec.boostedDamage(8), moralePct),
                                GameConstants.DeathReasons.GUN_SHOT, false, false);
                    }
                }
            }
        }

        if (car != null && maxHits < pen) return vehicleImpact(vehicleHits, car);
        return new BiohazardPayloads.TraceSegment((float) finalPos.x, (float) finalPos.y, (float) finalPos.z, lastKind);
    }

    /**
     * 空军制式枪械在普通模式（没有生化会话）下对玩家的命中结算。
     *
     * <p>
     * 与生化模式里的玩家命中规则保持一致：按距离排序后取前 {@code maxPenetration} 个目标，
     * 命中点高于身高 72% 记为爆头；伤害、后坐力与压制缓慢都走同一套规则，
     * 只是没有卡牌与共鸣加成。死因统一为子弹（{@code gun_shot}），因此同样受小脑误杀惩罚。
     * 反器材重狙爆头额外无视护盾并直接致死。
     */
    private static BiohazardPayloads.TraceSegment traceAirForcePlayers(ServerLevel level, ServerPlayer shooter,
            BiohazardGunSpec spec, Vec3 eye, Vec3 wallEnd, Vec3 dir, BlockHitResult blockHit,
            VehicleGunfire.Hit car, List<VehicleGunfire.Hit> vehicleHits) {
        record HitCandidate(ServerPlayer player, double dist, Vec3 pos) {}
        List<HitCandidate> candidates = new ArrayList<>();
        AABB sweepBox = new AABB(eye, wallEnd).inflate(0.5D);
        for (ServerPlayer target : level.players()) {
            if (target == shooter || !GameUtils.isPlayerAliveAndSurvival(target)) continue;
            AABB box = target.getBoundingBox().inflate(0.14D);
            if (!sweepBox.intersects(box)) continue;
            Optional<Vec3> hitOpt = box.clip(eye, wallEnd);
            if (hitOpt.isPresent() && eye.distanceTo(hitOpt.get()) <= eye.distanceTo(wallEnd)
                    && target.getRootVehicle() instanceof VehicleEntity carOccupied
                    && carOccupied != shooter.getRootVehicle() && (car == null || car.target() != carOccupied)) {
                vehicleHits.add(new VehicleGunfire.Hit(carOccupied, hitOpt.get()));
                continue;
            }
            if (hitOpt.isPresent() && eye.distanceTo(hitOpt.get()) <= eye.distanceTo(wallEnd)) {
                candidates.add(new HitCandidate(target, eye.distanceTo(hitOpt.get()), hitOpt.get()));
            }
        }
        candidates.sort(Comparator.comparingDouble(HitCandidate::dist));
        if (candidates.isEmpty()) {
            if (car != null) return vehicleImpact(vehicleHits, car);
            byte kind = blockHit.getType() != HitResult.Type.MISS
                    ? BiohazardPayloads.BioGunShotFxS2CPayload.HIT_WALL
                    : BiohazardPayloads.BioGunShotFxS2CPayload.HIT_AIR;
            return new BiohazardPayloads.TraceSegment((float) wallEnd.x, (float) wallEnd.y, (float) wallEnd.z, kind);
        }

        int pen = spec.maxPenetration;
        int maxHits = Math.min(pen, candidates.size());
        byte lastKind = BiohazardPayloads.BioGunShotFxS2CPayload.HIT_FLESH;
        Vec3 finalPos = wallEnd;
        for (int i = 0; i < maxHits; i++) {
            HitCandidate c = candidates.get(i);
            ServerPlayer target = c.player();
            finalPos = c.pos();
            boolean headshot = c.pos().y >= target.getY() + target.getBbHeight() * 0.72D;
            int dmg = headshot ? spec.headDamage : spec.bodyDamage;
            lastKind = headshot
                    ? BiohazardPayloads.BioGunShotFxS2CPayload.HIT_HEADSHOT
                    : BiohazardPayloads.BioGunShotFxS2CPayload.HIT_FLESH;

            SpecialWeaponHitFeedback.hit(shooter, target);
            SpecialWeaponHitFeedback.knockback(target, spec.knockback, -dir.x, -dir.z);

            MobEffectInstance speed = target.getEffect(MobEffects.MOVEMENT_SPEED);
            MobEffectInstance slow = target.getEffect(MobEffects.MOVEMENT_SLOWDOWN);
            BiohazardRules.SlownessResult sr = BiohazardRules.computeNextSlowness(
                    speed != null, slow != null ? slow.getAmplifier() : -1, false);
            if (sr.removeSpeed()) {
                target.removeEffect(MobEffects.MOVEMENT_SPEED);
            }
            target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN,
                    BiohazardRules.pressureTicks(
                            spec.profile == BiohazardGunSpec.SMG ? 9 : sr.durationTicks(), false),
                    sr.amplifier(), false, true, true));

            boolean pierce = headshot && spec == BiohazardGunSpec.AIRFORCE_AMR;
            DreamHealthComponent health = DreamHealthComponent.KEY.get(target);
            health.hurt(shooter, dmg, GameConstants.DeathReasons.GUN_SHOT, pierce);
            // 爆头必杀：即使对方有额外虚拟血量上限，也直接判死（护盾已由 hurt 的无视护盾分支清空）。
            if (pierce && GameUtils.isPlayerAliveAndSurvival(target)) {
                health.setHealth(0);
                health.sync();
                GameUtils.forceKillPlayer(target, true, shooter, GameConstants.DeathReasons.GUN_SHOT);
            }
        }
        if (car != null && maxHits < pen) return vehicleImpact(vehicleHits, car);
        return new BiohazardPayloads.TraceSegment((float) finalPos.x, (float) finalPos.y, (float) finalPos.z, lastKind);
    }

    private static BiohazardPayloads.TraceSegment vehicleImpact(List<VehicleGunfire.Hit> hits, VehicleGunfire.Hit car) {
        hits.add(car);
        Vec3 point = car.point();
        return new BiohazardPayloads.TraceSegment((float) point.x, (float) point.y, (float) point.z,
                BiohazardPayloads.BioGunShotFxS2CPayload.HIT_WALL);
    }

    public static void swingClaw(ServerPlayer attacker) {
        ServerLevel level = attacker.serverLevel();
        BiohazardSession session = BiohazardSessions.active(level);
        if (session == null || (session.phase() != BiohazardSession.Phase.ACTIVE
                && session.phase() != BiohazardSession.Phase.CLIMAX)) return;
        var state = session.state(attacker.getUUID());
        if (state == null || !state.faction.isInfected() || state.permanentlyDead || state.respawnAtTick > 0
                || state.cocoonUntilTick > 0 || session.isTransforming(attacker.getUUID())
                || !GameUtils.isPlayerAliveAndSurvival(attacker)
                || attacker.isUsingItem() || attacker.hasEffect(ModEffects.USED_BANED)
                || ClickAntiCheat.isLocked(attacker) || StatusAilmentHandler.isIntellectLocked(attacker)) return;
        ItemStack held = attacker.getMainHandItem();
        if (!held.is(BiohazardItems.BIO_KNIFE) && !held.is(ModItems.DESPERADO_KNIFE)) return;
        long now = level.getGameTime();
        BioStrain strain = state.strain;
        ClawTiming timing = state.clawTiming;
        if (strain == null || !timing.beginCheck(now)) return;

        // 连续输入逐刻检测，动作与音效按挥爪节拍播放，伤害单独按目标限频。
        if (now > state.nextClawTick + 10L) state.clawHits = 0;
        boolean hidden = attacker.hasEffect(MobEffects.INVISIBILITY);
        if (strain == BioStrain.SHADE && hidden) attacker.removeEffect(MobEffects.INVISIBILITY);
        Vec3 eye = attacker.getEyePosition();
        Vec3 look = attacker.getViewVector(1.0F);
        boolean swing = timing.startSwing(now);
        if (swing) {
            attacker.swing(InteractionHand.MAIN_HAND, false);
            ParticleFx.sendCustom(level, BiohazardIntroService.FX_CLAW_ARC, eye.add(0, -0.25D, 0), ClawTiming.SWING_TICKS,
                    attacker.getYRot(), attacker.getXRot(), state.clawHits == 2 ? 1F : 0F);
            level.playSound(null, attacker.blockPosition(), SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 0.45F, 0.9F);
        }
        // 先选准星直击，其余按距离排序；即使准星落在空气也能扫到面前的人。
        record ClawHit(ServerPlayer player, Vec3 point, boolean direct) {}
        List<ClawHit> hits = new ArrayList<>(3);
        Vec3 reach = eye.add(look.scale(3.25D));
        for (ServerPlayer candidate : level.players()) {
            if (!timing.canHit(candidate.getUUID(), now)) continue;
            var victim = session.state(candidate.getUUID());
            if (victim == null || !victim.faction.isHumanAligned() || victim.cocoonUntilTick > 0 || victim.permanentlyDead
                    || !GameUtils.isPlayerAliveAndSurvival(candidate)) continue;
            AABB box = candidate.getBoundingBox();
            Vec3 direct = box.contains(eye) ? eye : box.clip(eye, reach).orElse(null);
            Vec3 point = direct != null ? direct : box.getCenter();
            Vec3 delta = point.subtract(eye);
            if (direct == null && !BiohazardRules.inClawArc(delta.lengthSqr(), look.dot(delta.normalize()))) continue;
            if (level.clip(new ClipContext(eye, point, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, attacker))
                    .getType() != HitResult.Type.MISS) continue;
            hits.add(new ClawHit(candidate, point, direct != null));
        }
        if (hits.isEmpty()) {
            // 等待上一次命中的间隔时，连续播放的空挥不打断连击。
            if (swing && now >= state.nextClawTick) state.clawHits = 0;
            return;
        }
        hits.sort(Comparator.comparing(ClawHit::direct).reversed().thenComparingDouble(hit -> hit.point().distanceToSqr(eye)));
        ServerPlayer target = hits.getFirst().player();
        Vec3 end = hits.getFirst().point();
        BioFaction tf = session.factionOf(target.getUUID());
        boolean targetHunter = tf == BioFaction.GHOST_HUNTER;
        int dmg = strain.damage(targetHunter);
        // 连击只跟随攻击者；仅强化形态基础伤害，不放大技能和卡牌。
        if (++state.clawHits >= 3) {
            state.clawHits = 0;
            int bonus = Math.round(dmg * 0.25F);
            dmg += bonus;
            ParticleFx.burst(level, ParticleTypes.ENCHANTED_HIT, end.x, end.y, end.z, 22, 0.24, 0.28, 0.24, 0.18);
            level.playSound(null, target.blockPosition(), SoundEvents.PLAYER_ATTACK_CRIT, SoundSource.PLAYERS, 0.9F, 0.85F);
            attacker.displayClientMessage(net.minecraft.network.chat.Component.translatable(
                    "message.noellesroles.biohazard.claw_combo", bonus).withColor(strain.color & 0xFFFFFF), true);
        } else {
            ParticleFx.burst(level, ParticleTypes.CRIT, end.x, end.y, end.z, 9, 0.14, 0.18, 0.14, 0.12);
        }
        if (strain == BioStrain.SEER) attacker.removeEffect(MobEffects.MOVEMENT_SLOWDOWN);
        if (strain == BioStrain.RAVAGER) {
            session.healInfectedHp(attacker, 6);
            if (now < state.strainEffectUntil) {
                dmg += 5;
                state.strainEffectUntil = 0;
            }
        }
        int cardDamage = 0;
        if (session.hasCard(attacker.getUUID(), BiohazardCardId.Z_BLOOD_HOUND)) {
            cardDamage += 10;
        }
        if (session.hasSynergy(attacker.getUUID(), BiohazardSynergy.STALKER)
                && hidden) {
            cardDamage += 20;
            attacker.removeEffect(MobEffects.INVISIBILITY);
        }
        if (session.hasCard(attacker.getUUID(), BiohazardCardId.Z_PARASITIC_LEECH)) {
            session.healInfectedHp(attacker, 40);
            SREPlayerShopComponent tShop = SREPlayerShopComponent.KEY.get(target);
            int stolen = Math.min(25, tShop.balance);
            if (stolen > 0) {
                tShop.addToBalance(-stolen);
                SREPlayerShopComponent.KEY.get(attacker).addToBalance(stolen);
            }
        }
        if (state.ownedCards.contains(BiohazardCardId.Z_SCENT)) {
            attacker.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 20, 1, false, false, true));
        }
        state.nextClawTick = now + strain.clawTicks;
        dmg += session.primaryClawEffects(attacker, target, state.clawHits == 0, hits.size() > 1);
        timing.recordHit(target.getUUID(), state.nextClawTick);
        SpecialWeaponHitFeedback.melee(attacker, target, attacker.isSprinting());
        session.applyVirtualDamage(target, attacker, dmg + Math.round(cardDamage * 0.65F), GameConstants.DeathReasons.KNIFE, true, false);
        for (int i = 1; i < Math.min(3, hits.size()); i++) {
            ServerPlayer secondary = hits.get(i).player();
            var faction = session.factionOf(secondary.getUUID());
            if (!faction.isHumanAligned() || !GameUtils.isPlayerAliveAndSurvival(secondary)) continue;
            int splash = BiohazardRules.clawSplashDamage(strain.damage(faction == BioFaction.GHOST_HUNTER));
            timing.recordHit(secondary.getUUID(), state.nextClawTick);
            SpecialWeaponHitFeedback.melee(attacker, secondary, false);
            session.applyVirtualDamage(secondary, attacker, splash, GameConstants.DeathReasons.KNIFE, true, false);
        }
    }

    public static boolean handleMeleeStab(ServerPlayer attacker, int targetId) {
        ServerLevel level = attacker.serverLevel();
        BiohazardSession session = BiohazardSessions.active(level);
        if (session == null || !GameUtils.isPlayerAliveAndSurvival(attacker)) {
            return false;
        }
        if (session.phase() == BiohazardSession.Phase.INTRO || session.phase() == BiohazardSession.Phase.INCUBATION
                || session.phase() == BiohazardSession.Phase.ENDED) {
            return true;
        }
        ItemStack held = attacker.getMainHandItem();
        boolean isBioKnife = held.is(BiohazardItems.BIO_KNIFE);
        boolean isTermClaw = held.is(ModItems.DESPERADO_KNIFE);
        if (!isBioKnife && !isTermClaw) {
            return false;
        }
        if (attacker.getCooldowns().isOnCooldown(held.getItem())) {
            return true;
        }
        if (!(level.getEntity(targetId) instanceof ServerPlayer target) || !GameUtils.isPlayerAliveAndSurvival(target)) {
            return true;
        }
        double reach = session.hasCard(attacker.getUUID(), BiohazardCardId.H_BLADE_MASTER) ? 4.8D : 4.0D;
        if (attacker.distanceToSqr(target) > reach * reach) {
            return true;
        }
        BioFaction af = session.factionOf(attacker.getUUID());
        BioFaction tf = session.factionOf(target.getUUID());
        if (!af.isHumanAligned() || !tf.isInfected()) {
            return true;
        }
        BiohazardSession.PlayerState tst = session.state(target.getUUID());
        if (tst == null || tst.cocoonUntilTick > 0L) {
            return true;
        }

        int dmg;
        int cd;
        if (af == BioFaction.GHOST_HUNTER) {
            boolean commando = session.isCommandoHero(attacker.getUUID());
            int base = commando ? BiohazardRules.COMMANDO_KNIFE_DAMAGE : BiohazardRules.HUNTER_BAT_DAMAGE;
            dmg = BiohazardRules.scaleDamageByMorale(base, session.currentHumanMoralePct(level));
            cd = commando ? BiohazardRules.KNIFE_HUMAN_COOLDOWN_TICKS : BiohazardRules.BAT_HUNTER_COOLDOWN_TICKS;
            if (session.hasSynergy(attacker.getUUID(), BiohazardSynergy.EXECUTION)) {
                cd = Math.max(5, Math.round(cd * 0.70F));
            }
        } else {
            int base = session.hasCard(attacker.getUUID(), BiohazardCardId.H_BLADE_MASTER)
                    ? BiohazardRules.HUMAN_BLADED_KNIFE_DAMAGE
                    : BiohazardRules.HUMAN_KNIFE_DAMAGE;
            dmg = BiohazardRules.scaleDamageByMorale(base, session.currentHumanMoralePct(level));
            cd = BiohazardRules.KNIFE_HUMAN_COOLDOWN_TICKS;
            if (session.hasSynergy(attacker.getUUID(), BiohazardSynergy.EXECUTION)) {
                cd = Math.max(5, Math.round(cd * 0.70F));
            }
        }

        attacker.getCooldowns().addCooldown(held.getItem(), cd);
        attacker.swing(InteractionHand.MAIN_HAND, true);
        level.playSound(null, attacker.blockPosition(), SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 0.9F, 1.15F);
        if (session.hasCard(attacker.getUUID(), BiohazardCardId.H_HAMSTRING)) {
            target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 20, 0, false, false, true));
        }
        SpecialWeaponHitFeedback.melee(attacker, target, attacker.isSprinting());
        session.applyVirtualDamage(target, attacker, Math.round(dmg * 0.65F), GameConstants.DeathReasons.KNIFE, true, false);
        return true;
    }

    public static void handleBatHit(ServerPlayer attacker, ServerPlayer target) {
        ServerLevel level = attacker.serverLevel();
        BiohazardSession session = BiohazardSessions.active(level);
        if (session == null || !GameUtils.isPlayerAliveAndSurvival(attacker) || !GameUtils.isPlayerAliveAndSurvival(target)) {
            return;
        }
        if (session.phase() == BiohazardSession.Phase.INTRO || session.phase() == BiohazardSession.Phase.INCUBATION
                || session.phase() == BiohazardSession.Phase.ENDED) {
            return;
        }
        if (attacker.getCooldowns().isOnCooldown(TMMItems.BAT)) {
            return;
        }
        BioFaction af = session.factionOf(attacker.getUUID());
        BioFaction tf = session.factionOf(target.getUUID());
        if (!af.isHumanAligned() || !tf.isInfected() || session.isTransforming(target.getUUID())) {
            return;
        }
        int cd = BiohazardRules.BAT_HUNTER_COOLDOWN_TICKS;
        if (session.hasSynergy(attacker.getUUID(), BiohazardSynergy.EXECUTION)) {
            cd = Math.max(5, Math.round(cd * 0.70F));
        }
        attacker.getCooldowns().addCooldown(TMMItems.BAT, cd);
        level.playSound(null, target.blockPosition(), SoundEvents.PLAYER_ATTACK_KNOCKBACK, SoundSource.PLAYERS, 1.0F, 0.85F);
        SpecialWeaponHitFeedback.melee(attacker, target, attacker.isSprinting());
        int dmg = BiohazardRules.scaleDamageByMorale(BiohazardRules.HUNTER_BAT_DAMAGE, session.currentHumanMoralePct(level));
        session.applyVirtualDamage(target, attacker, dmg, GameConstants.DeathReasons.BAT, true, false);
    }

    public static boolean handleGhostHunterRightClickBat(ServerLevel level, ServerPlayer attacker) {
        BiohazardSession session = BiohazardSessions.active(level);
        if (session == null || !GameUtils.isPlayerAliveAndSurvival(attacker)) {
            return false;
        }
        if (attacker.getCooldowns().isOnCooldown(TMMItems.BAT)) {
            return false;
        }
        Vec3 eye = attacker.getEyePosition(1.0F);
        Vec3 look = attacker.getViewVector(1.0F).normalize();
        ServerPlayer best = null;
        double bestDist = 3.8D;
        for (ServerPlayer candidate : level.players()) {
            if (candidate == attacker || !GameUtils.isPlayerAliveAndSurvival(candidate)) continue;
            if (!session.factionOf(candidate.getUUID()).isInfected() || session.isTransforming(candidate.getUUID())) continue;
            Vec3 to = candidate.getEyePosition(1.0F).subtract(eye);
            double dist = to.length();
            if (dist <= bestDist && dist > 1e-4 && to.normalize().dot(look) > 0.55D) {
                bestDist = dist;
                best = candidate;
            }
        }
        attacker.swing(InteractionHand.MAIN_HAND, true);
        if (best != null) {
            handleBatHit(attacker, best);
        } else {
            attacker.getCooldowns().addCooldown(TMMItems.BAT, BiohazardRules.BAT_HUNTER_COOLDOWN_TICKS);
            level.playSound(null, attacker.blockPosition(), SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 0.85F, 0.9F);
        }
        return true;
    }

    public static boolean canUseShockGrenade(ServerPlayer thrower) {
        BiohazardSession session = BiohazardSessions.active(thrower.serverLevel());
        return session != null && !session.isResultFrozen() && session.phase() != BiohazardSession.Phase.ENDED
                && session.phase() != BiohazardSession.Phase.INTRO && !thrower.isSpectator() && thrower.isAlive()
                && session.factionOf(thrower.getUUID()).isHumanAligned();
    }

    public static boolean useShockGrenade(ServerLevel level, ServerPlayer thrower, ItemStack stack, float velocity) {
        if (!canUseShockGrenade(thrower)) return false;
        BioShockGrenadeEntity grenade = new BioShockGrenadeEntity(ModEntities.BIO_SHOCK_GRENADE, level);
        grenade.setOwner(thrower);
        grenade.setItem(stack);
        grenade.setPos(thrower.getX(), thrower.getEyeY() - 0.1D, thrower.getZ());
        grenade.shootFromRotation(thrower, thrower.getXRot(), thrower.getYRot(), 0.0F, velocity, 1.0F);
        if (!level.addFreshEntity(grenade)) return false;
        level.playSound(null, thrower.getX(), thrower.getY(), thrower.getZ(), TMMSounds.ITEM_GRENADE_THROW,
                SoundSource.NEUTRAL, 0.5F, 1.0F + (level.random.nextFloat() - 0.5F) / 10.0F);
        return true;
    }

    public static void resolveShockGrenadeImpact(ServerLevel level, ServerPlayer thrower, Vec3 hit) {
        BiohazardSession session = BiohazardSessions.active(level);
        if (session == null || session.isResultFrozen() || session.phase() == BiohazardSession.Phase.ENDED
                || !session.factionOf(thrower.getUUID()).isHumanAligned()) return;
        ParticleFx.sendCustom(level, BiohazardIntroService.FX_SHOCK_WAVE, hit, 28, 4.5F);
        level.playSound(null, BlockPos.containing(hit), SoundEvents.GENERIC_EXPLODE.value(), SoundSource.PLAYERS, 0.85F, 1.35F);
        for (ServerPlayer target : level.players()) {
            if (session.isTransforming(target.getUUID())) continue;
            if (!GameUtils.isPlayerAliveAndSurvival(target) || !session.factionOf(target.getUUID()).isInfected()) continue;
            if (target.position().distanceToSqr(hit) <= 4.5D * 4.5D) {
                target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 50, 2, false, true, true));
                Vec3 push = target.position().subtract(hit);
                if (push.lengthSqr() > 1e-4) {
                    Vec3 norm = push.normalize();
                    SpecialWeaponHitFeedback.knockback(target, 0.95D, -norm.x, -norm.z);
                }
                session.applyVirtualDamage(target, thrower, 25, GameConstants.DeathReasons.GRENADE, false, false);
            }
        }
    }

    private static final DustParticleOptions ACID_TRAIL = new DustParticleOptions(new Vector3f(0.45F, 0.96F, 0.32F), 1.5F);
    private static final List<AcidOrb> ACID_ORBS = new ArrayList<>();

    private record AcidOrb(ServerLevel level, BiohazardSession session, UUID owner, Vec3 pos, Vec3 velocity, int life) {}

    public static boolean throwAcidOrb(ServerLevel level, ServerPlayer caster) {
        BiohazardSession session = BiohazardSessions.active(level);
        if (session == null || session.phase() == BiohazardSession.Phase.ENDED
                || !session.factionOf(caster.getUUID()).isInfected()) return false;
        if (session.isTransforming(caster.getUUID())) return false;
        ACID_ORBS.add(new AcidOrb(level, session, caster.getUUID(), caster.getEyePosition(),
                caster.getViewVector(1.0F).normalize().scale(1.25D).add(0, BiohazardRules.ACID_ORB_LIFT, 0), 60));
        return true;
    }

    public static void tickAcidOrbs(ServerLevel level) {
        if (ACID_ORBS.isEmpty()) return;
        BiohazardSession session = BiohazardSessions.active(level);
        for (int i = ACID_ORBS.size() - 1; i >= 0; i--) {
            AcidOrb orb = ACID_ORBS.get(i);
            if (orb.level != level) continue;
            if (session != orb.session || session.phase() == BiohazardSession.Phase.ENDED
                    || !(level.getPlayerByUUID(orb.owner) instanceof ServerPlayer caster)
                    || !session.factionOf(orb.owner).isInfected()) {
                ACID_ORBS.remove(i);
                continue;
            }

            Vec3 from = orb.pos;
            Vec3 next = from.add(orb.velocity);
            BlockHitResult block = level.clip(new ClipContext(from, next, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, caster));
            boolean collided = block.getType() == HitResult.Type.BLOCK;
            Vec3 end = collided ? block.getLocation() : next;
            // 只检测墙前的线段，并逐次缩短到最近的敌人。
            for (ServerPlayer target : level.players()) {
                if (!GameUtils.isPlayerAliveAndSurvival(target) || !session.factionOf(target.getUUID()).isHumanAligned()) continue;
                AABB box = target.getBoundingBox();
                Vec3 contact = box.contains(from) ? from : box.clip(from, end).orElse(null);
                if (contact != null) {
                    end = contact;
                    collided = true;
                }
            }
            ParticleFx.segment(level, ACID_TRAIL, from, end, 10, 0.035D, 0.0D);
            if (collided) {
                ACID_ORBS.remove(i);
                // 从碰撞面外侧检查遮挡，避免溅射穿墙。
                Vec3 origin = end.lerp(from, 0.001D);
                resolveAcidImpact(level, session, caster, end, origin);
                if (ACID_ORBS.isEmpty()) return;
            } else if (orb.life <= 1) {
                ACID_ORBS.remove(i);
            } else {
                ACID_ORBS.set(i, new AcidOrb(level, session, orb.owner, next,
                        orb.velocity.add(0, -BiohazardRules.ACID_ORB_GRAVITY, 0), orb.life - 1));
            }
        }
    }

    private static boolean acidVisible(ServerLevel level, ServerPlayer caster, Vec3 origin, Vec3 point, BlockPos door) {
        BlockHitResult obstruction = level.clip(new ClipContext(origin, point, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, caster));
        return obstruction.getType() == HitResult.Type.MISS || obstruction.getBlockPos().equals(door);
    }

    // 职业技能仍使用原有即时落点，仅右键物品走逐帧投掷。
    public static boolean useAcidBreachOrb(ServerLevel level, ServerPlayer caster) {
        BiohazardSession session = BiohazardSessions.active(level);
        if (session == null) return false;
        Vec3 hit = traceArcImpact(level, caster, 16.0D);
        resolveAcidImpact(level, session, caster, hit, null);
        return true;
    }

    private static void resolveAcidImpact(ServerLevel level, BiohazardSession session, ServerPlayer caster, Vec3 hit, Vec3 origin) {
        // 只有商店投掷物提供碰撞面外侧的溅射起点，职业技能保持原数值。
        double radius = origin == null ? 3.8D : BiohazardRules.ACID_ORB_RADIUS;
        int damage = origin == null ? 20 : BiohazardRules.ACID_ORB_DAMAGE;
        ParticleFx.sendCustom(level, BiohazardIntroService.FX_ACID_SPLASH, hit, 32, (float) radius);
        level.playSound(null, BlockPos.containing(hit), SoundEvents.SLIME_SQUISH, SoundSource.PLAYERS, 1.1F, 0.75F);

        for (ServerPlayer target : level.players()) {
            if (!GameUtils.isPlayerAliveAndSurvival(target) || !session.factionOf(target.getUUID()).isHumanAligned()) continue;
            if (target.position().distanceToSqr(hit) <= radius * radius
                    && (origin == null || acidVisible(level, caster, origin, target.getBoundingBox().getCenter(), null))) {
                target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 40, 1, false, true, true));
                session.applyVirtualDamage(target, caster, damage, GameConstants.DeathReasons.POISON, false, false);
            }
        }

        // 先按命中时的碰撞判定全部目标，避免本次破开的门让同一发酸液穿透到后方。
        BlockPos center = BlockPos.containing(hit);
        List<SmallDoorBlockEntity> affectedDoors = new ArrayList<>();
        for (BlockPos p : BlockPos.betweenClosed(center.offset(-2, -1, -2), center.offset(2, 2, 2))) {
            if (level.getBlockEntity(p) instanceof SmallDoorBlockEntity door && !door.isBlasted()
                    && (origin == null || Vec3.atCenterOf(p).distanceToSqr(hit) <= radius * radius)
                    && (origin == null || acidVisible(level, caster, origin, Vec3.atCenterOf(p), p))) {
                affectedDoors.add(door);
            }
        }
        for (SmallDoorBlockEntity door : affectedDoors) {
            BlockPos p = door.getBlockPos();
            if (ReinforcementItem.consumeReinforcement(door)) {
                level.playSound(null, p, SoundEvents.SHIELD_BREAK, SoundSource.BLOCKS, 0.9F, 1.0F);
            } else {
                door.blast();
                session.doors().markFatigue(p, level.getGameTime(), session.doorFatigueTicks());
            }
        }
    }

    private static Vec3 traceArcImpact(ServerLevel level, ServerPlayer player, double maxRange) {
        Vec3 pos = player.getEyePosition(1.0F);
        Vec3 vel = player.getViewVector(1.0F).normalize().scale(maxRange / 10.0D);
        for (int i = 0; i < 10; i++) {
            Vec3 next = pos.add(vel).add(0.0D, -0.04D * i, 0.0D);
            BlockHitResult hit = level.clip(new ClipContext(
                    pos, next, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
            if (hit.getType() != HitResult.Type.MISS) {
                return hit.getLocation();
            }
            pos = next;
        }
        return pos;
    }

    private static Vec3 applySpread(Vec3 dir, float spreadRad, net.minecraft.util.RandomSource rand) {
        if (spreadRad <= 1e-5F) {
            return dir;
        }
        double rx = (rand.nextDouble() * 2.0D - 1.0D) * spreadRad;
        double ry = (rand.nextDouble() * 2.0D - 1.0D) * spreadRad;
        double rz = (rand.nextDouble() * 2.0D - 1.0D) * spreadRad;
        return dir.add(rx, ry, rz).normalize();
    }
}
