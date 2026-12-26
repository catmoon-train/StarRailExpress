package org.agmas.noellesroles.game.dragon;

import io.wifi.starrailexpress.api.RoleSkill;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.event.CanCollideWith;
import io.wifi.starrailexpress.event.GameplayExtensionEvents;
import io.wifi.starrailexpress.event.ShopEvents;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.network.packet.CustomParticleS2CPayload;
import io.wifi.starrailexpress.util.ParticleFx;
import io.wifi.starrailexpress.util.TrueFalseResult;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.game.dragon.weapon.DragonWeapons;
import org.agmas.noellesroles.game.economy.MoneyFlow;
import org.agmas.noellesroles.game.roles.killer.dream.DreamHealthComponent;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.utils.MoneyUtils;

import java.util.List;

public final class DragonBond {
    static final ResourceLocation SUMMON = Noellesroles.id("dragon_summon");
    public static final int REVIVE_COST = DragonRules.REVIVE_COST;
    public static final ResourceLocation FX = Noellesroles.id("dragon_bond");
    public record Revive() implements CustomPacketPayload {
        static final Type<Revive> TYPE = new Type<>(Noellesroles.id("dragon_revive"));
        @Override public Type<Revive> type() { return TYPE; }
    }

    public static void register() {
        DragonWeapons.register();
        org.agmas.noellesroles.game.dragon.link.DragonLink.register();
        PayloadTypeRegistry.playC2S().register(Revive.TYPE, StreamCodec.<RegistryFriendlyByteBuf, Revive>unit(new Revive()));
        ServerPlayNetworking.registerGlobalReceiver(Revive.TYPE, (packet, ctx) -> revive(ctx.player()));
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            DragonFlight.cancelSummon(handler.player);
            DragonFlight.end(handler.player);
        });
        // 在玩家防叠人判定施加水平推力前拦截，仅对直接骑乘的羁绊双方生效。
        CanCollideWith.ENTITY.register((self, other) -> {
            if (self instanceof Player a && other instanceof Player b
                    && (a.getVehicle() == b || b.getVehicle() == a) && DragonData.partners(a, b)) {
                return TrueFalseResult.FALSE;
            }
            return TrueFalseResult.PASS;
        });
        UseEntityCallback.EVENT.register((p, world, hand, entity, hit) -> {
            if (hand != InteractionHand.MAIN_HAND || !p.isShiftKeyDown() || !p.getMainHandItem().isEmpty()
                    || !(entity instanceof Player target) || p == target || DragonData.of(p) == null
                    || DragonData.isBonded(p) || !SREGameWorldComponent.KEY.get(world).isRunning()) return InteractionResult.PASS;
            if (p instanceof ServerPlayer sp && target instanceof ServerPlayer other && available(sp, other)
                    && sp.distanceToSqr(other) <= 16 && sp.hasLineOfSight(other)
                    && DragonData.of(other) != null && !DragonData.isBonded(other)
                    && DragonData.isBoy(p) != DragonData.isBoy(other)) {
                DragonData a = DragonData.of(p), b = DragonData.of(other);
                a.mate = other.getUUID();
                b.mate = p.getUUID();
                a.sync();
                b.sync();
                tell(sp, "bond", other.getDisplayName());
                tell(other, "bond", sp.getDisplayName());
                var fx = new CustomParticleS2CPayload(List.of(CustomParticleS2CPayload.Entry.at(
                        FX, sp.getX(), sp.getY(), sp.getZ(), 12, 0, sp.getYRot())));
                ServerPlayNetworking.send(sp, fx);
                ServerPlayNetworking.send(other, fx);
                sp.playNotifySound(SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 1f, .65f);
                other.playNotifySound(SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 1f, .65f);
                return InteractionResult.SUCCESS;
            }
            return InteractionResult.PASS;
        });
        io.wifi.starrailexpress.event.ShouldGiveKillerBalance.EVENT.register((victim, killer, reason) ->
                killer instanceof ServerPlayer sp && DragonData.isDragon(sp) && DragonData.unlocked(sp)
                        ? TrueFalseResult.TRUE : TrueFalseResult.PASS);
        GameplayExtensionEvents.QUEST_REWARD.register((p, quest, streak, parallel, reward) -> DragonData.isDragon(p) ? 30 : reward);
        // 在税收等金额转换前认领原始流水，转入后只走一次收款人的收入修正。
        var phase = Noellesroles.id("dragon_income");
        ShopEvents.MODIFY_INCOME.addPhaseOrdering(phase, net.fabricmc.fabric.api.event.Event.DEFAULT_PHASE);
        ShopEvents.MODIFY_INCOME.register(phase, DragonBond::routeIncome);
        GameplayExtensionEvents.ALLOW_KILL_ENTRY.register(DragonDamage::allowKill);
        RoleSkill.register(ModRoles.DRAGON_BOY, RoleSkill.skill(SUMMON, "skill.noellesroles.dragon_summon",
                ctx -> summon(ctx.player())).cooldownSeconds(75).showOnHud(true).recordReplay().build());
        RoleSkill.register(ModRoles.EVIL_DRAGON,
                RoleSkill.skill(Noellesroles.id("dragon_claw"), "skill.noellesroles.dragon_claw", DragonBond::claw)
                        .visibleWhen(p -> !DragonData.isFlying(p)).showOnHud(true).recordReplay().build(),
                RoleSkill.skill(Noellesroles.id("dragon_flame"), "skill.noellesroles.dragon_flame", ctx -> flame(ctx.player()))
                        .visibleWhen(DragonData::isFlying).cooldownTicks(150).showOnHud(true).recordReplay().build(),
                RoleSkill.skill(Noellesroles.id("dragon_vault"), "skill.noellesroles.dragon_vault", ctx -> vault(ctx.player()))
                        .shifted(true).cooldownSeconds(30).showOnHud(true).recordReplay().build());
    }

    static void tell(ServerPlayer p, String key, Object... args) {
        p.displayClientMessage(Component.translatable("message.noellesroles.dragon." + key, args), true);
    }
    static void fx(ServerPlayer p, int kind) {
        ParticleFx.sendCustom(p.serverLevel(), FX, p.position(), 12, kind, p.getYRot());
    }
    static boolean available(ServerPlayer p, ServerPlayer other) {
        return other != null && other.level() == p.level() && !p.hasDisconnected() && !other.hasDisconnected()
                && GameUtils.isPlayerAliveAndSurvival(p)
                && GameUtils.isPlayerAliveAndSurvival(other);
    }

    private static int routeIncome(Player player, int amount) {
        if (amount <= 0 || !(player instanceof ServerPlayer sp)) return amount;
        DragonData d = DragonData.of(sp);
        if (d == null || d.sharing) return amount;
        ServerPlayer rider = DragonData.isBoy(sp) ? sp : DragonData.partner(sp);
        // 转账前确认少年仍活着，避免把恶龙单飞所得打折或转给旁观者。
        if (rider == null || !GameUtils.isPlayerAliveAndSurvival(rider)) return amount;
        var type = MoneyFlow.takeIncomeForTransfer(sp, amount);
        int payout = DragonRules.riderIncome(amount, type == MoneyFlow.IncomeType.KILL);
        if (payout == 0) return 0;
        MoneyFlow.recordIncome(rider, type, payout);
        if (rider == sp) return payout;
        DragonData recipient = DragonData.of(rider);
        recipient.sharing = true;
        try { MoneyUtils.addToBalance(rider, payout); }
        finally { recipient.sharing = false; }
        return 0;
    }

    private static boolean summon(ServerPlayer boy) {
        DragonData d = DragonData.of(boy);
        ServerPlayer dragon = DragonData.partner(boy);
        if (d == null || d.flying || d.preparing() || !available(boy, dragon) || DragonData.isFlying(dragon)) {
            tell(boy, DragonData.isBonded(boy) ? "unavailable" : "seek");
            return false;
        }
        long now = boy.level().getGameTime();
        if (d.pending != null && !DragonRules.covers(now, d.pending.tick())) {
            DragonDamage.resolve(boy, boy, d);
            if (!available(boy, dragon)) return false;
        }
        descend(boy, dragon, false);
        if (d.pending != null) DragonDamage.resolve(boy, dragon, d);
        else d.summonedAt = now;
        return true;
    }

    /** 疯魔只复用召降和通知，不触发技能的代挡窗口，也不改动技能冷却。 */
    static void descend(ServerPlayer boy, ServerPlayer dragon, boolean psycho) {
        // 逐层向上试探，避免把龙送到车顶或塞入天花板。
        Vec3 pos = boy.position();
        for (int i = 1; i <= 10; i++) {
            Vec3 next = boy.position().add(0, .5 * i, 0);
            if (boy.level().getBlockCollisions(dragon, dragon.getBoundingBox().move(next.subtract(dragon.position()))).iterator().hasNext()) break;
            pos = next;
        }
        dragon.stopRiding();
        dragon.teleportTo(pos.x, pos.y, pos.z);
        dragon.setDeltaMovement(0, -.55, 0);
        dragon.hurtMarked = true;
        dragon.fallDistance = 0;
        fx(boy, 1);
        notifySummon(dragon, psycho ? "called_psycho" : "called_skill");
    }

    static void notifySummon(ServerPlayer dragon, String key) {
        dragon.playNotifySound(SoundEvents.ENDER_DRAGON_FLAP, SoundSource.PLAYERS, 1f, .8f);
        dragon.connection.send(new ClientboundSetTitlesAnimationPacket(2, 30, 6));
        dragon.connection.send(new ClientboundSetSubtitleTextPacket(Component.translatable(
                "message.noellesroles.dragon." + key)));
        dragon.connection.send(new ClientboundSetTitleTextPacket(Component.empty()));
    }

    private static boolean ready(ServerPlayer p) {
        if (!DragonData.unlocked(p)) { tell(p, "seek"); return false; }
        return DragonData.isDragon(p) && GameUtils.isPlayerAliveAndSurvival(p) && !DragonData.isSmoke(p);
    }
    private static boolean claw(RoleSkill.RoleSkillContext ctx) {
        ServerPlayer p = ctx.player();
        if (!ready(p) || DragonData.isFlying(p)) return false;
        Vec3 from = p.getEyePosition();
        Vec3 end = p.level().clip(new ClipContext(from, from.add(p.getLookAngle().scale(3.5)),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p)).getLocation();
        ServerPlayer target = null;
        double best = Double.MAX_VALUE;
        for (ServerPlayer enemy : p.serverLevel().players()) {
            if (enemy == p || enemy.distanceToSqr(p) > 25 || !DragonData.isEnemy(enemy) || !p.hasLineOfSight(enemy)) continue;
            var box = enemy.getBoundingBox().inflate(.22);
            Vec3 hit = box.contains(from) ? from : box.clip(from, end).orElse(null);
            if (hit != null && from.distanceToSqr(hit) < best) {
                best = from.distanceToSqr(hit);
                target = enemy;
            }
        }
        if (target == null) { tell(p, "aim"); return false; }
        p.swing(InteractionHand.MAIN_HAND, true);
        ParticleFx.sendCustom(p.serverLevel(), FX, target.position(), 8, 2, p.getYRot());
        p.serverLevel().playSound(null, target.blockPosition(), SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 1f, .7f);
        boolean solo = DragonData.hasFallenMate(p);
        if (solo) DragonWeapons.bleed(p, target);
        else DreamHealthComponent.KEY.get(target).hurt(p, 10, Noellesroles.id("dragon_claw"));
        ctx.setSkillCooldown(DragonRules.clawCooldown(solo));
        return true;
    }
    private static boolean flame(ServerPlayer p) {
        if (!ready(p) || !DragonData.isFlying(p)) return false;
        DragonData d = DragonData.of(p);
        if (!DragonWeapons.fireball(p)) return false;
        d.jawUntil = p.level().getGameTime() + 12;
        d.sync();
        return true;
    }
    private static boolean vault(ServerPlayer p) {
        if (!ready(p)) return false;
        if (DragonData.isFlying(p)) {
            if (!DragonData.isPsycho(p)) {
                ServerPlayer boy = DragonData.partner(p);
                if (!available(p, boy)) return false;
                smoke(boy);
            }
        } else {
            Vec3 v = p.getLookAngle().scale(1.55);
            p.setDeltaMovement(v.x, Math.clamp(v.y + .45, .3, 1.05), v.z);
            p.hurtMarked = true;
        }
        smoke(p);
        return true;
    }
    static void smoke(ServerPlayer p) {
        DragonData d = DragonData.of(p);
        d.smokeUntil = p.level().getGameTime() + 100;
        d.sync();
        fx(p, 4);
    }

    private static void revive(ServerPlayer boy) {
        if (!DragonData.isBoy(boy) || !GameUtils.isPlayerAliveAndSurvival(boy)
                || !SREGameWorldComponent.KEY.get(boy.level()).isRunning()) return;
        DragonData d = DragonData.of(boy);
        ServerPlayer dragon = d == null ? null : d.fallenMate(boy);
        if (dragon == null || d.reviveAt != 0) {
            tell(boy, "dead_only");
            return;
        }
        if (!MoneyUtils.cost(boy, REVIVE_COST)) { MoneyUtils.sendNotEnoughtMoneyMessage(boy, REVIVE_COST); return; }
        // 挂冻结感知的局内时钟（GameUtils#getTicksFromGameStart）：会议 / 时停冻结期间不递增，
        // 30 秒复活倒计时不会在开会时被烧掉，也不会散会瞬间就到点。
        d.reviveAt = GameUtils.getTicksFromGameStart(boy.level()) + DragonRules.REVIVE_DELAY_TICKS;
        d.nextAid = 0;
        d.syncTo(boy);
        tell(boy, "waiting");
        tell(dragon, "waiting");
    }
    static void tickAid(ServerPlayer boy, DragonData d, long now) {
        if (!GameUtils.isPlayerAliveAndSurvival(boy)
                || !DragonRules.needsAid(MoneyUtils.getBalance(boy), DragonData.hasFallenMate(boy), d.reviveAt != 0)) {
            d.nextAid = 0;
            return;
        }
        if (d.nextAid == 0) d.nextAid = now + DragonRules.AID_INTERVAL;
        if (now < d.nextAid) return;
        d.nextAid = now + DragonRules.AID_INTERVAL;
        MoneyFlow.recordIncome(boy, MoneyFlow.IncomeType.SKILL, DragonRules.AID_AMOUNT);
        MoneyUtils.addToBalance(boy, DragonRules.AID_AMOUNT);
    }
    static void refund(ServerPlayer boy, DragonData d) {
        d.reviveAt = 0;
        MoneyUtils.setBalance(boy, MoneyUtils.getBalance(boy) + REVIVE_COST);
        d.syncTo(boy);
        tell(boy, "refund");
    }
    static void tickRevive(ServerPlayer boy, DragonData d) {
        ServerPlayer dragon = d.fallenMate(boy);
        if (dragon == null || !DragonData.isBoy(boy) || !GameUtils.isPlayerAliveAndSurvival(boy)) {
            refund(boy, d);
            return;
        }
        long now = GameUtils.getTicksFromGameStart(boy.level());
        // 局内时钟被重置（残值落到很远的将来）时按完整时长重新排定，避免这条复活永远不到期。
        if (d.reviveAt > now + DragonRules.REVIVE_DELAY_TICKS) {
            d.reviveAt = now + DragonRules.REVIVE_DELAY_TICKS;
            d.syncTo(boy);
        }
        // 会议 / 时停冻结期间 now 不递增，倒计时自动停住，不会在会上或散会瞬间复活。
        if (now < d.reviveAt) return;
        d.reviveAt = 0;
        d.syncTo(boy);
        Vec3 spawn = GameUtils.getPlayerRoomSpawnPos(dragon);
        if (spawn == null) spawn = boy.position();
        GameUtils.revivePlayer(dragon, spawn.x, spawn.y, spawn.z);
        if (dragon.isSpectator()) {
            refund(boy, d);
            return;
        }
        var body = org.agmas.noellesroles.component.DefibrillatorComponent.findPlayerBodyEntity(dragon);
        if (body != null) body.discard();
        var hp = DreamHealthComponent.KEY.get(dragon);
        hp.setHealth(hp.effectiveMaxHealth());
        fx(dragon, 0);
        tell(boy, "revived");
    }
}
