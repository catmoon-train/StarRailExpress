package org.agmas.noellesroles.mixin.roles.southern_cockroach;

import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.entity.player.Player;
import org.agmas.noellesroles.api.visual.SouthernCockroachVisualState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 为玩家实体增加职业及技能附着两种自动同步的公开外观标记。 */
@Mixin(Player.class)
public abstract class SouthernCockroachAppearanceDataMixin implements SouthernCockroachVisualState.Accessor {
    @Unique
    private static final EntityDataAccessor<Boolean> SOUTHERN_COCKROACH$ROLE_ENABLED =
            SynchedEntityData.defineId(Player.class, EntityDataSerializers.BOOLEAN);
    @Unique
    private static final EntityDataAccessor<Boolean> SOUTHERN_COCKROACH$SKILL_ATTACHED =
            SynchedEntityData.defineId(Player.class, EntityDataSerializers.BOOLEAN);

    @Inject(method = "defineSynchedData", at = @At("HEAD"))
    private void southernCockroach$defineAppearance(SynchedEntityData.Builder builder, CallbackInfo ci) {
        builder.define(SOUTHERN_COCKROACH$ROLE_ENABLED, false);
        builder.define(SOUTHERN_COCKROACH$SKILL_ATTACHED, false);
    }

    @Override
    public boolean southernCockroach$isRoleEnabled() {
        return ((Player) (Object) this).getEntityData().get(SOUTHERN_COCKROACH$ROLE_ENABLED);
    }

    @Override
    public boolean southernCockroach$isSkillAttached() {
        return ((Player) (Object) this).getEntityData().get(SOUTHERN_COCKROACH$SKILL_ATTACHED);
    }

    @Override
    public void southernCockroach$setRoleEnabled(boolean enabled) {
        ((Player) (Object) this).getEntityData().set(SOUTHERN_COCKROACH$ROLE_ENABLED, enabled);
    }

    @Override
    public void southernCockroach$setSkillAttached(boolean attached) {
        ((Player) (Object) this).getEntityData().set(SOUTHERN_COCKROACH$SKILL_ATTACHED, attached);
    }
}
