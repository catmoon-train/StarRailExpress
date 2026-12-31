package io.wifi.starrailexpress.game.modes.funny.nianshou;

import io.wifi.StarRailExpressID;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

/** 年兽只占用一个瞬时修饰符，切换招式时不会叠加上一个阶段的移速。 */
public enum NianMovement {
    NORMAL(0), ROOTED(-1), STARTLED(-0.9), SPRINT(0.3);

    private static final ResourceLocation ID = ResourceLocation.fromNamespaceAndPath(StarRailExpressID.MOD_ID, "nian_root");
    final double amount;

    NianMovement(double amount) { this.amount = amount; }

    void apply(Player player) {
        applyTo(player.getAttribute(Attributes.MOVEMENT_SPEED));
        if (this == ROOTED || this == STARTLED) {
            player.setDeltaMovement(Vec3.ZERO);
            player.hurtMarked = true;
        }
    }

    void applyTo(AttributeInstance speed) {
        if (speed == null) return;
        speed.removeModifier(ID);
        if (this != NORMAL) {
            speed.addTransientModifier(new AttributeModifier(ID, amount, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
        }
    }

    /** 列车的 getSpeed 直接计算步速，不读取原版属性总值。两端只取本模式已同步的修饰符。 */
    public static float multiplier(Player player) {
        return multiplier(player.getAttribute(Attributes.MOVEMENT_SPEED));
    }

    static float multiplier(AttributeInstance speed) {
        var modifier = speed == null ? null : speed.getModifier(ID);
        return modifier == null ? 1f : (float) (1 + modifier.amount());
    }
}
