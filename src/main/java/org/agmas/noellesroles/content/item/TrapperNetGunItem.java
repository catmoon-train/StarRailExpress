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

package org.agmas.noellesroles.content.item;

import io.wifi.starrailexpress.api.data.RoleData;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.content.item.ChargeableThrowableItem;
import io.wifi.starrailexpress.game.GameUtils;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.content.entity.TrapperNetEntity;
import org.agmas.noellesroles.init.ModEntities;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.role_data.killer.TrapperRoleData;
import org.jetbrains.annotations.NotNull;

import java.util.List;

/**
 * 设陷者大招物品「捕网枪」。
 *
 * <p>通过 G 键（选中「捕网」类型）花费 130 金币购得，<b>购得即可使用</b>（无初始冷却）。
 * 按住右键拉栓蓄力，松手发射一张捕网，蓄得越久扔得越远；命中玩家或落地后
 * 禁锢半径 5 格内的玩家 8s（无法移动/使用物品/使用技能）。每次发射后进入 150s 冷却。
 */
public class TrapperNetGunItem extends ChargeableThrowableItem {

    public TrapperNetGunItem(Properties properties) {
        super(properties);
    }

    @Override
    protected boolean canStartCharging(Level world, Player user, ItemStack stack, InteractionHand hand) {
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(world);
        if (!gameWorld.isRunning() || !GameUtils.isPlayerAliveAndSurvival(user)
                || !gameWorld.isRole(user, ModRoles.TRAPPER)) {
            return false;
        }
        TrapperRoleData comp = RoleData.getNullable(TrapperRoleData.class, user);
        if (comp == null || comp.netGunCooldownTicks > 0) {
            if (comp != null && comp.netGunCooldownTicks > 0 && !world.isClientSide()) {
                user.displayClientMessage(
                        Component.translatable("message.noellesroles.trapper.on_cooldown",
                                        Math.max(1, (comp.netGunCooldownTicks + 19) / 20))
                                .withStyle(ChatFormatting.RED), true);
            }
            return false;
        }
        return true;
    }

    @Override
    protected void playThrowSound(Level world, LivingEntity user) {
        world.playSound(null, user.blockPosition(), SoundEvents.CROSSBOW_SHOOT, SoundSource.PLAYERS, 1.2f, 0.7f);
        world.playSound(null, user.blockPosition(), SoundEvents.ENDER_DRAGON_GROWL, SoundSource.PLAYERS, 1.2f, 0.7f);
    }

    @Override
    protected float getFullChargeSpeed(ItemStack stack, LivingEntity user) {
        return 1.3F;
    }

    @Override
    protected void onThrow(Level world, LivingEntity user, ItemStack stack, float velocity) {
        if (!(user instanceof ServerPlayer sp) || !(world instanceof ServerLevel serverLevel)) {
            return;
        }
        TrapperRoleData comp = RoleData.getNullable(TrapperRoleData.class, sp);
        if (comp == null || comp.netGunCooldownTicks > 0) {
            return;
        }

        TrapperNetEntity net = new TrapperNetEntity(ModEntities.TRAPPER_NET, serverLevel);
        net.setOwner(sp);
        Vec3 eye = sp.getEyePosition();
        net.setPos(eye.x, eye.y - 0.2, eye.z);
        net.shootFromRotation(sp, sp.getXRot(), sp.getYRot(), 0.0f, velocity, 0.5f);
        serverLevel.addFreshEntity(net);

        serverLevel.sendParticles(ParticleTypes.CLOUD,
                eye.x, eye.y, eye.z, 14, 0.2, 0.2, 0.2, 0.24);

        // ---- 后坐力（视角 + 物理推力） ----
        RandomSource random = sp.getRandom();
        float pitchRecoil = -6.0f - random.nextFloat() * 3.0f;
        float yawRecoil = (random.nextFloat() - 0.5f) * 5.0f;
        sp.turn(yawRecoil, pitchRecoil);

        Vec3 lookVec = sp.getLookAngle();
        sp.setDeltaMovement(sp.getDeltaMovement().add(lookVec.scale(-1.8D)));
        sp.connection.send(new ClientboundSetEntityMotionPacket(sp));

        comp.netGunCooldownTicks = TrapperRoleData.NET_GUN_COOLDOWN_TICKS;
        comp.sync();
        sp.displayClientMessage(
                Component.translatable("message.noellesroles.trapper.net_fired")
                        .withStyle(ChatFormatting.GREEN), true);
    }

    @Override
    public void appendHoverText(@NotNull ItemStack stack, TooltipContext context,
            @NotNull List<Component> tooltip, @NotNull TooltipFlag flag) {
        tooltip.add(Component.translatable("item.noellesroles.trapper_net_gun.tooltip")
                .withStyle(ChatFormatting.GRAY));
    }
}
