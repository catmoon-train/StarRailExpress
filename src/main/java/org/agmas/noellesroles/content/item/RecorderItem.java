package org.agmas.noellesroles.content.item;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import io.github.mortuusars.exposure.Exposure;
import org.agmas.noellesroles.game.roles.neutral.director.DirectorRecorderManager;

import java.util.List;

/**
 * 导演专属道具：录像机。
 * <p>
 * 右键启动录像：播放 Exposure 照相机的快门声，并在 20 秒内记录「以自身为锥顶点、前方 10 格锥形范围内」
 * 发生的、导演可记录的死因（刀、左轮、球棒、短管霰弹枪、手榴弹、飞刀、飞斧、弹幕），
 * 每记录到一次就给予一张对应死因的胶片。
 * 20 秒录制结束后录像机进入 60 秒的原版物品冷却。
 */
public class RecorderItem extends Item {

    public RecorderItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (level.isClientSide) {
            return InteractionResultHolder.success(stack);
        }
        if (player instanceof ServerPlayer sp) {
            DirectorRecorderManager.startRecording(sp);
        }
        return InteractionResultHolder.consume(stack);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("item.noellesroles.recorder.tooltip").withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("item.noellesroles.recorder.tooltip.record")
                .withStyle(ChatFormatting.DARK_GRAY));
        tooltip.add(Component.translatable("item.noellesroles.recorder.tooltip.cooldown")
                .withStyle(ChatFormatting.DARK_GRAY));
        super.appendHoverText(stack, context, tooltip, flag);
    }

    /** 播放 Exposure 照相机的快门声（仅使用者自己听得到）。 */
    public static void playShutterSound(ServerPlayer player) {
        player.playNotifySound(Exposure.SoundEvents.SHUTTER_OPEN.get(), SoundSource.PLAYERS, 1.0F, 1.0F);
        player.playNotifySound(Exposure.SoundEvents.SHUTTER_CLOSE.get(), SoundSource.PLAYERS, 1.0F, 1.0F);
    }
}
