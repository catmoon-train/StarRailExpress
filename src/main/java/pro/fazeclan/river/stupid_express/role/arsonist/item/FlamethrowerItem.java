package pro.fazeclan.river.stupid_express.role.arsonist.item;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.Level;
import pro.fazeclan.river.stupid_express.role.arsonist.ArsonistRoleData;
import pro.fazeclan.river.stupid_express.role.arsonist.FlamethrowerGun;

/**
 * 持续使用物品负责记录按住右键，喷火与命中只在服务端结算。
 *
 * <p>喷火枪不限制职业：纵火犯在纵火时刻内按原规则喷火，其他职业（以及尚未分配职业的玩家）
 * 由 {@link FlamethrowerGun} 结算，同样受火力上限与装填冷却约束。
 */
public class FlamethrowerItem extends Item {
    public FlamethrowerItem(Properties properties) { super(properties); }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (level.isClientSide) {
            // 客机不在本地决定结果，只把使用请求转给服务端，避免与服务端判定不同步。
            return InteractionResultHolder.sidedSuccess(stack, true);
        }
        // 被操纵师 / 双重人格操控身体时，开火的是真实持有喷火枪的那具身体。
        if (!(player instanceof ServerPlayer requester)) return InteractionResultHolder.fail(stack);
        ServerPlayer holder = FlamethrowerGun.resolveUser(requester);
        if (hand != InteractionHand.MAIN_HAND || !holder.getMainHandItem().is(stack.getItem())) {
            return InteractionResultHolder.fail(stack);
        }
        var arsonist = ArsonistRoleData.of(holder);
        boolean started = arsonist != null && arsonist.canSpray() ? startUse(holder) : FlamethrowerGun.tryUse(holder);
        return started ? InteractionResultHolder.consume(stack) : InteractionResultHolder.fail(stack);
    }

    private static boolean startUse(ServerPlayer holder) {
        holder.startUsingItem(InteractionHand.MAIN_HAND);
        return true;
    }

    @Override public int getUseDuration(ItemStack stack, LivingEntity entity) { return 72000; }
    @Override public UseAnim getUseAnimation(ItemStack stack) { return UseAnim.NONE; }
}
