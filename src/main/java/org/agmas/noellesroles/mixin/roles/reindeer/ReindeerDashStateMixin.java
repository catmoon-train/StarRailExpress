package org.agmas.noellesroles.mixin.roles.reindeer;

import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.entity.player.Player;
import org.agmas.noellesroles.game.christmas.role.ReindeerData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Player.class)
public abstract class ReindeerDashStateMixin implements ReindeerData.DashState {
    @Unique private static final EntityDataAccessor<Long> REINDEER_DASH_END =
            SynchedEntityData.defineId(Player.class, EntityDataSerializers.LONG);

    @Inject(method = "defineSynchedData", at = @At("HEAD"))
    private void reindeer$defineDash(SynchedEntityData.Builder builder, CallbackInfo ci) {
        builder.define(REINDEER_DASH_END, 0L);
    }

    @Override public long reindeer$dashEnd() {
        return ((Player) (Object) this).getEntityData().get(REINDEER_DASH_END);
    }

    @Override public void reindeer$setDashEnd(long tick) {
        ((Player) (Object) this).getEntityData().set(REINDEER_DASH_END, tick);
    }
}
