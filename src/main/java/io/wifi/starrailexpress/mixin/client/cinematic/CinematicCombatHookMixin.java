package io.wifi.starrailexpress.mixin.client.cinematic;

import io.wifi.starrailexpress.client.cinematic.CinematicFeelClient;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.traindummy.TrainDummyEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import org.agmas.noellesroles.content.entity.PuppeteerBodyEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MultiPlayerGameMode.class)
public class CinematicCombatHookMixin {

    @Inject(method = "attack", at = @At("HEAD"))
    private void sre$cinematicMeleeAttack(Player player, Entity target, CallbackInfo ci) {
        if (!CinematicFeelClient.isEnabled() || target == null) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || player != mc.player || player.isSpectator()) {
            return;
        }
        boolean validTarget = (target instanceof Player targetPlayer && GameUtils.isPlayerAliveAndSurvival(targetPlayer))
                || (target instanceof TrainDummyEntity dummy && dummy.canReceiveHits())
                || (target instanceof net.exmo.sre.npc.entity.SreNpcEntity npc && npc.canReceiveHits())
                || (target instanceof PuppeteerBodyEntity);
        if (validTarget) {
            CinematicFeelClient.onMeleeHit(target);
        }
    }
}
