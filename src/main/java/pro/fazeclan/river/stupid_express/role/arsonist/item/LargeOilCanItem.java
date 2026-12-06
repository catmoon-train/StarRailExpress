package pro.fazeclan.river.stupid_express.role.arsonist.item;

import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.content.item.ChargeableThrowableItem;
import io.wifi.starrailexpress.game.GameUtils;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.init.ModEntities;
import pro.fazeclan.river.stupid_express.constants.SERoles;
import pro.fazeclan.river.stupid_express.role.arsonist.ArsonistRoleData;
import pro.fazeclan.river.stupid_express.role.arsonist.LargeOilCanEntity;

/** 纵火犯一次性大油罐：按住右键拉栓蓄力，松手掷出，蓄得越久出手越快，随后可遥控飞行。 */
public class LargeOilCanItem extends ChargeableThrowableItem {
    /** 原出手速度，与遥控飞行速度保持一致。 */
    private static final float FULL_THROW_SPEED = 0.325F;

    public LargeOilCanItem(Properties properties) {
        super(properties);
    }

    @Override
    protected boolean canStartCharging(Level level, Player player, ItemStack stack, InteractionHand hand) {
        var game = SREGameWorldComponent.KEY.get(level);
        return game.isRunning() && game.isRole(player, SERoles.ARSONIST)
                && GameUtils.isPlayerAliveAndSurvival(player) && game.isSkillAvailable
                && !player.hasEffect(ModEffects.SKILL_BANED) && !player.hasEffect(ModEffects.USED_BANED)
                && !player.getCooldowns().isOnCooldown(this);
    }

    @Override
    protected float getFullChargeSpeed(ItemStack stack, LivingEntity user) {
        return FULL_THROW_SPEED;
    }

    @Override
    protected void onThrow(Level level, LivingEntity user, ItemStack stack, float velocity) {
        if (!(user instanceof ServerPlayer owner)) {
            return;
        }
        ArsonistRoleData data = ArsonistRoleData.of(owner);
        if (data == null || data.arsonMoment || data.activeOilCan != null) {
            return;
        }
        LargeOilCanEntity can = new LargeOilCanEntity(ModEntities.LARGE_OIL_CAN, level);
        can.setOwner(owner);
        // 生成在视线前方：相机留在玩家身上时，油罐才不会被近裁剪面吞掉，玩家能直接看见它飞出去。
        Vec3 eye = owner.getEyePosition();
        Vec3 ahead = owner.getLookAngle().scale(1.1D);
        can.setPos(eye.x + ahead.x, eye.y + ahead.y - 0.15D, eye.z + ahead.z);
        can.setYRot(owner.getYRot());
        can.setXRot(owner.getXRot());
        can.setDeltaMovement(owner.getLookAngle().scale(velocity).add(0, 0.075D, 0));
        if (!level.addFreshEntity(can)) {
            return;
        }
        data.activeOilCan = can.getUUID();
        owner.getCooldowns().addCooldown(this, 60 * 20);
        owner.displayClientMessage(Component.translatable("item.stupid_express.large_oil_can.control"), true);
    }
}
