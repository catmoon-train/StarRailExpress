package io.wifi.starrailexpress.game;

import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.event.OnPlayerDeathWithKiller;
import io.wifi.starrailexpress.network.PacketTracker;
import io.wifi.starrailexpress.network.packet.CustomParticleS2CPayload;
import java.util.List;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.network.protocol.game.ServerboundInteractPacket;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

/** 只在处理左键攻击时记录服务端确认的命中；一次攻击最多发送一次反馈。 */
public final class MeleeHitFeedback {
    public static final ResourceLocation ID = SRE.id("confirmed_melee_hit");
    private static final ThreadLocal<Attack> CURRENT = new ThreadLocal<>();

    private MeleeHitFeedback() {}

    public static void register() {
        ServerLivingEntityEvents.AFTER_DAMAGE.register((target, source, baseDamage, damageTaken, blocked) -> {
            if (!blocked && damageTaken > 0 && source.is(DamageTypes.PLAYER_ATTACK)
                    && source.getDirectEntity() instanceof ServerPlayer attacker) {
                confirm(attacker, target);
            }
        });
        OnPlayerDeathWithKiller.FINAL_EVENT.register((victim, killer, reason) -> confirm(killer, victim));
    }

    public static ServerboundInteractPacket.Handler trackAttack(ServerPlayer attacker, ServerboundInteractPacket.Handler handler) {
        return new ServerboundInteractPacket.Handler() {
            @Override public void onInteraction(InteractionHand hand) {
                handler.onInteraction(hand);
            }

            @Override public void onInteraction(InteractionHand hand, Vec3 location) {
                handler.onInteraction(hand, location);
            }

            @Override public void onAttack() {
                aroundAttack(attacker, handler::onAttack);
            }
        };
    }

    private static void aroundAttack(ServerPlayer attacker, Runnable attack) {
        Attack previous = CURRENT.get();
        Attack current = new Attack(attacker);
        CURRENT.set(current);
        try {
            attack.run();
        } finally {
            if (previous == null) CURRENT.remove();
            else CURRENT.set(previous);
        }
        if (current.hitPos != null) {
            Vec3 pos = current.hitPos;
            PacketTracker.sendToClient(attacker, new CustomParticleS2CPayload(List.of(
                    CustomParticleS2CPayload.Entry.at(ID, pos.x, pos.y, pos.z, 0))));
        }
    }

    public static void confirm(Entity attacker, Entity target) {
        Attack current = CURRENT.get();
        if (current == null || current.attacker != attacker || current.hitPos != null || target == attacker) return;
        if (target instanceof Player || target instanceof io.wifi.starrailexpress.traindummy.TrainDummyEntity
                || target instanceof net.exmo.sre.npc.entity.SreNpcEntity
                || target instanceof org.agmas.noellesroles.content.entity.PuppeteerBodyEntity) {
            current.hitPos = target.position().add(0, target.getBbHeight() * 0.58, 0);
        }
    }

    private static final class Attack {
        private final ServerPlayer attacker;
        private Vec3 hitPos;

        private Attack(ServerPlayer attacker) {
            this.attacker = attacker;
        }
    }
}
