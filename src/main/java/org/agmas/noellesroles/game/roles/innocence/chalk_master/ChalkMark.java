package org.agmas.noellesroles.game.roles.innocence.chalk_master;

import net.minecraft.resources.ResourceLocation;

public record ChalkMark(
        int id,
        ResourceLocation dimension,
        ChalkType type,
        int colorRgb,
        boolean entityAttached,
        int entityId,
        float x,
        float y,
        float z,
        float nx,
        float ny,
        float nz,
        boolean connected,
        float prevX,
        float prevY,
        float prevZ,
        long createdGameTime,
        long expireGameTime) {

    public boolean isExpired(long gameTime) {
        return gameTime >= expireGameTime;
    }

    public float remainingSeconds(long gameTime) {
        return Math.max(0.0F, (expireGameTime - gameTime) / 20.0F);
    }
}
