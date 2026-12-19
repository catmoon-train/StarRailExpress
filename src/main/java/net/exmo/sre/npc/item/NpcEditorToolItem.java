package net.exmo.sre.npc.item;
import io.wifi.utils.SreI18n;

import io.wifi.starrailexpress.index.DevItems;
import net.exmo.sre.npc.block.NpcSpawnBlockEntity;
import net.exmo.sre.npc.data.NpcConfigData;
import net.exmo.sre.npc.data.NpcWaypoint;
import net.exmo.sre.npc.entity.SreNpcEntity;
import net.exmo.sre.npc.network.NpcPayloads;
import net.exmo.sre.npc.runtime.PersistentNpcManager;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;

import java.util.List;

/**
 * NPC 综合配置与 3D 路径可视化编辑棒：
 * - 右键 NPC / 生成方块：选中并打开配置界面
 * - Shift + 右键 NPC / 生成方块：切换路径点录制模式
 * - 路径录制模式下右键地面：追加巡逻路径点；Shift + 右键空气：清空路径点
 */
public class NpcEditorToolItem extends Item {

    private static final String TAG_TYPE = "SelectedType";
    private static final String TAG_BX = "BlockX";
    private static final String TAG_BY = "BlockY";
    private static final String TAG_BZ = "BlockZ";
    private static final String TAG_ENTITY_ID = "EntityId";
    private static final String TAG_PATH_MODE = "PathMode";

    public NpcEditorToolItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult useOn(UseOnContext ctx) {
        Player player = ctx.getPlayer();
        if (player == null || !player.isCreative()) return InteractionResult.PASS;
        Level level = ctx.getLevel();
        BlockPos pos = ctx.getClickedPos();
        ItemStack stack = ctx.getItemInHand();

        if (level.getBlockEntity(pos) instanceof NpcSpawnBlockEntity be) {
            if (!level.isClientSide() && player instanceof ServerPlayer sp && sp.hasPermissions(2)) {
                setSelectedBlock(stack, pos);
                if (sp.isShiftKeyDown()) {
                    boolean next = !isPathMode(stack);
                    setPathMode(stack, next);
                    sp.displayClientMessage((next ? Component.translatable("sre.auto.ff4feccf5195")
                            : Component.translatable("sre.auto.a8af5f4c22cf"))
                            .withStyle(next ? ChatFormatting.GREEN : ChatFormatting.YELLOW), true);
                } else {
                    NpcPayloads.sendOpenBlockEditor(sp, pos, be.getConfig());
                }
            }
            return InteractionResult.SUCCESS;
        }

        if (isPathMode(stack)) {
            if (!level.isClientSide() && player instanceof ServerPlayer sp && sp.hasPermissions(2)) {
                BlockPos targetPos = pos.above();
                int mode = sp.isShiftKeyDown() ? PATH_OP_UNDO : PATH_OP_TOGGLE_AT;
                applyWaypointOpToSelection(sp, stack, targetPos.getX() + 0.5, targetPos.getY(), targetPos.getZ() + 0.5, sp.getYRot(), mode);
            }
            return InteractionResult.SUCCESS;
        }
        return InteractionResult.PASS;
    }

    @Override
    public InteractionResult interactLivingEntity(ItemStack stack, Player player, LivingEntity target, InteractionHand hand) {
        if (!(target instanceof SreNpcEntity npc) || !player.isCreative()) {
            return InteractionResult.PASS;
        }
        if (!player.level().isClientSide() && player instanceof ServerPlayer sp && sp.hasPermissions(2)) {
            // 同步更新物品栏中真实握持的 ItemStack
            ItemStack realStack = sp.getItemInHand(hand);
            setSelectedEntity(realStack, npc.getId());
            if (sp.isShiftKeyDown()) {
                boolean next = !isPathMode(realStack);
                setPathMode(realStack, next);
                sp.displayClientMessage((next ? Component.translatable("sre.auto.ff4feccf5195")
                        : Component.translatable("sre.auto.a8af5f4c22cf"))
                        .withStyle(next ? ChatFormatting.GREEN : ChatFormatting.YELLOW), true);
            } else {
                NpcPayloads.sendOpenEntityEditor(sp, npc);
            }
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!player.isCreative() || !isPathMode(stack)) {
            return InteractionResultHolder.pass(stack);
        }
        if (!level.isClientSide() && player instanceof ServerPlayer sp && sp.hasPermissions(2)) {
            if (sp.isShiftKeyDown()) {
                applyWaypointOpToSelection(sp, stack, 0, 0, 0, 0, PATH_OP_CLEAR);
            } else {
                applyWaypointOpToSelection(sp, stack, sp.getX(), sp.getY(), sp.getZ(), sp.getYRot(), PATH_OP_ADD);
            }
        }
        return InteractionResultHolder.success(stack);
    }

    private static final int PATH_OP_ADD = 0;
    private static final int PATH_OP_TOGGLE_AT = 1;
    private static final int PATH_OP_UNDO = 2;
    private static final int PATH_OP_CLEAR = 3;

    private static void applyWaypointOpToSelection(ServerPlayer sp, ItemStack stack,
                                                   double x, double y, double z, float yaw, int op) {
        CompoundTag tag = readTag(stack);
        String type = tag.getString(TAG_TYPE);
        if ("block".equals(type)) {
            BlockPos pos = new BlockPos(tag.getInt(TAG_BX), tag.getInt(TAG_BY), tag.getInt(TAG_BZ));
            if (sp.serverLevel().getBlockEntity(pos) instanceof NpcSpawnBlockEntity be) {
                NpcConfigData cfg = be.getConfig().copy();
                modifyWaypoints(sp, cfg, x, y, z, yaw, op);
                be.setConfig(cfg);
            }
        } else if ("entity".equals(type)) {
            int entityId = tag.getInt(TAG_ENTITY_ID);
            if (sp.serverLevel().getEntity(entityId) instanceof SreNpcEntity npc) {
                NpcConfigData cfg = npc.getConfig().copy();
                modifyWaypoints(sp, cfg, x, y, z, yaw, op);
                if (cfg.persistentLobby && !cfg.id.isEmpty()) {
                    PersistentNpcManager.updateConfig(sp.getServer(), cfg.id, cfg);
                } else {
                    npc.applyConfig(cfg);
                }
            }
        } else {
            sp.displayClientMessage(Component.translatable("sre.auto.a3f39ee1c206").withStyle(ChatFormatting.RED), true);
        }
    }

    private static void modifyWaypoints(ServerPlayer sp, NpcConfigData cfg,
                                        double x, double y, double z, float yaw, int op) {
        if (op == PATH_OP_CLEAR) {
            cfg.waypoints.clear();
            sp.displayClientMessage(Component.translatable("message.sre.npc.path_cleared").withStyle(ChatFormatting.YELLOW), true);
            return;
        }
        if (op == PATH_OP_UNDO) {
            if (!cfg.waypoints.isEmpty()) {
                int removedIdx = cfg.waypoints.size();
                cfg.waypoints.remove(cfg.waypoints.size() - 1);
                sp.displayClientMessage(Component.translatable("sre.auto.0c7e4ac40e1f").append(String.valueOf(removedIdx)).append(Component.translatable("sre.auto.7471a4c0aebe")).append(String.valueOf(cfg.waypoints.size())).append(")").withStyle(ChatFormatting.YELLOW), true);
            }
            return;
        }
        if (op == PATH_OP_TOGGLE_AT) {
            for (int i = 0; i < cfg.waypoints.size(); i++) {
                NpcWaypoint wp = cfg.waypoints.get(i);
                double dx = wp.x - x;
                double dy = wp.y - y;
                double dz = wp.z - z;
                if (dx * dx + dy * dy + dz * dz <= 0.85 * 0.85) {
                    cfg.waypoints.remove(i);
                    sp.displayClientMessage(Component.translatable("sre.auto.c53416e787e9").append(String.valueOf((i + 1))).append(Component.translatable("sre.auto.7471a4c0aebe")).append(String.valueOf(cfg.waypoints.size())).append(")").withStyle(ChatFormatting.YELLOW), true);
                    return;
                }
            }
        }
        cfg.waypoints.add(new NpcWaypoint(x, y, z, yaw, 20, 1.0, ""));
        if ("STATIONARY".equals(cfg.movementMode)) {
            cfg.movementMode = "PATROL_LOOP";
        }
        sp.displayClientMessage(Component.translatable("message.sre.npc.path_added", cfg.waypoints.size())
                .withStyle(ChatFormatting.GREEN), true);
    }

    public static boolean isSelectedBlock(Player player, BlockPos pos) {
        for (ItemStack st : List.of(player.getMainHandItem(), player.getOffhandItem())) {
            if (!st.is(DevItems.NPC_TOOL)) continue;
            CompoundTag tag = readTag(st);
            if ("block".equals(tag.getString(TAG_TYPE))
                    && tag.getInt(TAG_BX) == pos.getX()
                    && tag.getInt(TAG_BY) == pos.getY()
                    && tag.getInt(TAG_BZ) == pos.getZ()) {
                return true;
            }
        }
        return false;
    }

    public static boolean isSelectedEntity(Player player, int entityId) {
        for (ItemStack st : List.of(player.getMainHandItem(), player.getOffhandItem())) {
            if (!st.is(DevItems.NPC_TOOL)) continue;
            CompoundTag tag = readTag(st);
            if ("entity".equals(tag.getString(TAG_TYPE)) && tag.getInt(TAG_ENTITY_ID) == entityId) {
                return true;
            }
        }
        return false;
    }

    private static void setSelectedBlock(ItemStack stack, BlockPos pos) {
        CompoundTag tag = readTag(stack);
        tag.putString(TAG_TYPE, "block");
        tag.putInt(TAG_BX, pos.getX());
        tag.putInt(TAG_BY, pos.getY());
        tag.putInt(TAG_BZ, pos.getZ());
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
    }

    private static void setSelectedEntity(ItemStack stack, int entityId) {
        CompoundTag tag = readTag(stack);
        tag.putString(TAG_TYPE, "entity");
        tag.putInt(TAG_ENTITY_ID, entityId);
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
    }

    private static boolean isPathMode(ItemStack stack) {
        return readTag(stack).getBoolean(TAG_PATH_MODE);
    }

    private static void setPathMode(ItemStack stack, boolean pathMode) {
        CompoundTag tag = readTag(stack);
        tag.putBoolean(TAG_PATH_MODE, pathMode);
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
    }

    private static CompoundTag readTag(ItemStack stack) {
        CustomData cd = stack.get(DataComponents.CUSTOM_DATA);
        return cd == null ? new CompoundTag() : cd.copyTag();
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext ctx, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("sre.auto.817b92240a4d").withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("sre.auto.e6b09d37f73e").withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("sre.auto.7c840631f88c").withStyle(ChatFormatting.DARK_GRAY));
    }
}
