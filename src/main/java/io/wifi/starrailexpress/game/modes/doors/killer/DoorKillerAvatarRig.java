package io.wifi.starrailexpress.game.modes.doors.killer;

import com.mojang.math.Transformation;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Brightness;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.*;

/**
 * 8 大特殊杀手「实体降临 3D 怪诞灵体构装模型」：
 * 基于原版 Display 实体与客户端 GPU 插值（PosRotInterpolation + TransformationInterpolation）
 * 为每位现身杀手渲染独特且带呼吸/自转/开合骨骼动画的 3D 视觉化身，且零碰撞箱不遮挡警长射击判定。
 */
public final class DoorKillerAvatarRig {
    private record RigPart(UUID entityId, int slot, boolean blockCentered) {
    }

    private final Map<UUID, List<RigPart>> activeRigs = new HashMap<>();

    public void clearAll(ServerLevel level) {
        if (level != null) {
            for (List<RigPart> parts : activeRigs.values()) {
                discardParts(level, parts);
            }
        }
        activeRigs.clear();
    }

    public void destroyRig(ServerLevel level, UUID killerId) {
        List<RigPart> parts = activeRigs.remove(killerId);
        if (parts != null && level != null) {
            discardParts(level, parts);
        }
    }

    private static void discardParts(ServerLevel level, List<RigPart> parts) {
        for (RigPart part : parts) {
            Entity e = level.getEntity(part.entityId());
            if (e != null) {
                e.discard();
            }
        }
    }

    public void spawnRig(ServerLevel level, ServerPlayer killer, DoorKillerType type) {
        destroyRig(level, killer.getUUID());
        List<RigPart> parts = new ArrayList<>(4);
        int glowRgb = type.color & 0x00FFFFFF;

        switch (type) {
            case RUSH -> {
                // 0: 巨型咆哮暗影颅骨；1,2: 反向高速旋转的哭泣黑曜风暴环
                parts.add(createItemPart(level, killer, 0, new ItemStack(Items.WITHER_SKELETON_SKULL), glowRgb, true));
                parts.add(createBlockPart(level, killer, 1, Blocks.CRYING_OBSIDIAN.defaultBlockState(), glowRgb, false));
                parts.add(createBlockPart(level, killer, 2, Blocks.OBSIDIAN.defaultBlockState(), glowRgb, false));
            }
            case SEEK -> {
                // 0: 头顶独眼黑曜王冠；1: 猩红凝视魔瞳；2,3: 背后飘摆的暗影幽匿触须
                parts.add(createBlockPart(level, killer, 0, Blocks.BLACK_CONCRETE.defaultBlockState(), glowRgb, true));
                parts.add(createItemPart(level, killer, 1, new ItemStack(Items.ENDER_EYE), glowRgb, true));
                parts.add(createBlockPart(level, killer, 2, Blocks.SCULK.defaultBlockState(), glowRgb, false));
                parts.add(createBlockPart(level, killer, 3, Blocks.SCULK.defaultBlockState(), glowRgb, false));
            }
            case FIGURE -> {
                // 0: 盲眼盘根血肉巨颅；1,2: 随心跳张合的深红肋骨肩铠
                parts.add(createBlockPart(level, killer, 0, Blocks.MANGROVE_ROOTS.defaultBlockState(), glowRgb, false));
                parts.add(createBlockPart(level, killer, 1, Blocks.RED_NETHER_BRICKS.defaultBlockState(), glowRgb, false));
                parts.add(createBlockPart(level, killer, 2, Blocks.RED_NETHER_BRICKS.defaultBlockState(), glowRgb, false));
            }
            case SCREECH -> {
                // 0: 漆黑寄宿球核；1,2,3: 三向抽搐张开的紫晶尖啸触角
                parts.add(createBlockPart(level, killer, 0, Blocks.BLACK_CONCRETE.defaultBlockState(), glowRgb, false));
                parts.add(createBlockPart(level, killer, 1, Blocks.AMETHYST_CLUSTER.defaultBlockState(), glowRgb, true));
                parts.add(createBlockPart(level, killer, 2, Blocks.AMETHYST_CLUSTER.defaultBlockState(), glowRgb, true));
                parts.add(createBlockPart(level, killer, 3, Blocks.AMETHYST_CLUSTER.defaultBlockState(), glowRgb, true));
            }
            case EYES -> {
                // 0: 中央旋转紫晶魔核；1,2,3: 三颗分层公转浮动的全亮魔眼卫星
                parts.add(createBlockPart(level, killer, 0, Blocks.AMETHYST_BLOCK.defaultBlockState(), glowRgb, true));
                parts.add(createItemPart(level, killer, 1, new ItemStack(Items.ENDER_EYE), glowRgb, true));
                parts.add(createItemPart(level, killer, 2, new ItemStack(Items.ENDER_EYE), glowRgb, true));
                parts.add(createItemPart(level, killer, 3, new ItemStack(Items.ENDER_EYE), glowRgb, true));
            }
            case DUPE -> {
                // 0,1: 绕身旋转的残破诡门残片；2: 头顶跳动乱码门牌
                parts.add(createItemPart(level, killer, 0, new ItemStack(Items.DARK_OAK_DOOR), glowRgb, false));
                parts.add(createItemPart(level, killer, 1, new ItemStack(Items.DARK_OAK_DOOR), glowRgb, false));
                parts.add(createTextPart(level, killer, 2, Component.literal("§c§l0§k99§r§c§l?"), true));
            }
            case HALT -> {
                // 0: 灵魂提灯幽核；1,2: 反向旋转的半透明青色幽魂棱镜纱衣
                parts.add(createItemPart(level, killer, 0, new ItemStack(Items.SOUL_LANTERN), glowRgb, true));
                parts.add(createBlockPart(level, killer, 1, Blocks.CYAN_STAINED_GLASS.defaultBlockState(), glowRgb, true));
                parts.add(createBlockPart(level, killer, 2, Blocks.LIGHT_BLUE_STAINED_GLASS.defaultBlockState(), glowRgb, true));
            }
            case HIDE -> {
                // 0,1: 背部爆裂扇动的双扇深色衣柜门翼；2: 血红柜魔触须芯
                parts.add(createBlockPart(level, killer, 0, Blocks.DARK_OAK_PLANKS.defaultBlockState(), glowRgb, false));
                parts.add(createBlockPart(level, killer, 1, Blocks.DARK_OAK_PLANKS.defaultBlockState(), glowRgb, false));
                parts.add(createItemPart(level, killer, 2, new ItemStack(Items.CRIMSON_ROOTS), glowRgb, true));
            }
        }

        parts.removeIf(Objects::isNull);
        if (!parts.isEmpty()) {
            activeRigs.put(killer.getUUID(), parts);
            animateRig(level, killer, type, parts, level.getGameTime(), true);
        }
    }

    public void tickRig(ServerLevel level, ServerPlayer killer, DoorKillerType type, long now) {
        List<RigPart> parts = activeRigs.get(killer.getUUID());
        if (parts == null || parts.isEmpty()) {
            spawnRig(level, killer, type);
            return;
        }
        animateRig(level, killer, type, parts, now, false);
    }

    private void animateRig(ServerLevel level, ServerPlayer killer, DoorKillerType type,
                            List<RigPart> parts, long now, boolean immediate) {
        float t = now * 0.18f;
        float yawRad = -killer.getYRot() * Mth.DEG_TO_RAD;
        double baseX = killer.getX();
        double baseY = killer.getY();
        double baseZ = killer.getZ();
        boolean updateTransform = immediate || (now % 3L == 0L);

        for (RigPart part : parts) {
            Entity entity = level.getEntity(part.entityId());
            if (!(entity instanceof Display display)) continue;

            // 跟随玩家基准点，客户端由 PosRotInterpolationDuration(2) 做平滑运动插值
            display.teleportTo(baseX, baseY + 1.1, baseZ);
            if (!updateTransform) continue;

            if (!immediate) {
                display.setTransformationInterpolationDelay(0);
                display.setTransformationInterpolationDuration(3);
            }
            display.setTransformation(computePartTransform(type, part.slot(), t, yawRad));

            if (type == DoorKillerType.DUPE && part.slot() == 2 && display instanceof Display.TextDisplay td && now % 9L == 0L) {
                int fake = 10 + level.random.nextInt(89);
                td.setText(Component.literal("§c§l00" + fake + " §4§k?"));
            }
        }
    }

    private static Transformation computePartTransform(DoorKillerType type, int slot, float t, float yawRad) {
        switch (type) {
            case RUSH -> {
                if (slot == 0) {
                    float chomp = Mth.sin(t * 3.2f) * 0.22f;
                    Quaternionf rot = new Quaternionf().rotateY(yawRad).rotateX(chomp);
                    Vector3f scale = new Vector3f(1.85f, 1.85f + Mth.abs(chomp) * 0.35f, 1.85f);
                    Vector3f pos = new Vector3f(0f, 0.55f + Mth.sin(t * 2.0f) * 0.08f, 0f);
                    return new Transformation(pos, rot, scale, new Quaternionf());
                }
                float spin = (slot == 1 ? 1f : -1.3f) * t * 1.6f;
                float tilt = slot == 1 ? 0.42f : -0.42f;
                Quaternionf rot = new Quaternionf().rotateY(spin).rotateZ(tilt).rotateX(0.35f);
                Vector3f scale = new Vector3f(1.35f, 0.14f, 1.35f);
                return centeredBlockTransform(0f, 0.15f + (slot - 1) * 0.25f, 0f, rot, scale);
            }
            case SEEK -> {
                if (slot == 0) {
                    Quaternionf rot = new Quaternionf().rotateY(yawRad).rotateZ(Mth.PI * 0.25f);
                    return centeredBlockTransform(0f, 0.95f + Mth.sin(t) * 0.06f, 0f, rot, new Vector3f(0.46f, 0.72f, 0.22f));
                }
                if (slot == 1) {
                    float scan = Mth.sin(t * 1.5f) * 0.35f;
                    Quaternionf rot = new Quaternionf().rotateY(yawRad + scan);
                    return new Transformation(new Vector3f(0f, 0.96f + Mth.sin(t) * 0.06f, 0f),
                            rot, new Vector3f(1.15f, 1.15f, 1.15f), new Quaternionf());
                }
                float side = (slot == 2) ? -0.38f : 0.38f;
                float sway = Mth.sin(t * 2.1f + slot * 1.7f) * 0.32f;
                Quaternionf rot = new Quaternionf().rotateY(yawRad + sway).rotateX(0.55f);
                Vector3f offset = rotateYVec(side, 0.05f, -0.45f, yawRad);
                return centeredBlockTransform(offset.x, offset.y, offset.z, rot, new Vector3f(0.18f, 0.18f, 1.05f));
            }
            case FIGURE -> {
                float pulse = 1.0f + Math.max(0f, Mth.sin(t * 1.4f)) * 0.22f;
                if (slot == 0) {
                    Quaternionf rot = new Quaternionf().rotateY(yawRad).rotateX(Mth.sin(t * 0.9f) * 0.14f);
                    return centeredBlockTransform(0f, 0.62f, 0f, rot, new Vector3f(0.82f * pulse, 0.86f, 0.82f * pulse));
                }
                float side = (slot == 1) ? -0.52f : 0.52f;
                float flare = (slot == 1 ? -1f : 1f) * (0.28f + (pulse - 1.0f) * 0.7f);
                Quaternionf rot = new Quaternionf().rotateY(yawRad).rotateZ(flare);
                Vector3f offset = rotateYVec(side, 0.28f, -0.08f, yawRad);
                return centeredBlockTransform(offset.x, offset.y, offset.z, rot, new Vector3f(0.38f, 0.92f * pulse, 0.48f));
            }
            case SCREECH -> {
                if (slot == 0) {
                    float s = 0.62f + Mth.sin(t * 2.8f) * 0.08f;
                    Quaternionf rot = new Quaternionf().rotateY(t * 1.2f).rotateX(t * 0.8f);
                    return centeredBlockTransform(0f, 0.65f, 0f, rot, new Vector3f(s, s, s));
                }
                float angle = (slot - 1) * (Mth.TWO_PI / 3.0f) + t * 1.4f;
                float twitch = 0.65f + Mth.sin(t * 3.4f + slot) * 0.25f;
                Quaternionf rot = new Quaternionf().rotateY(angle).rotateX(twitch);
                return centeredBlockTransform(Mth.cos(angle) * 0.42f, 0.65f, Mth.sin(angle) * 0.42f,
                        rot, new Vector3f(0.45f, 0.75f, 0.45f));
            }
            case EYES -> {
                if (slot == 0) {
                    Quaternionf rot = new Quaternionf().rotateY(-t * 0.9f).rotateX(0.6f).rotateZ(0.6f);
                    return centeredBlockTransform(0f, 0.45f + Mth.sin(t) * 0.1f, 0f, rot, new Vector3f(0.48f, 0.48f, 0.48f));
                }
                float orbit = t * 1.15f + slot * (Mth.TWO_PI / 3.0f);
                float radius = 0.92f;
                float bob = Mth.sin(t * 1.8f + slot * 2.0f) * 0.24f + (slot - 2) * 0.22f;
                Quaternionf rot = new Quaternionf().rotateY(-orbit + Mth.HALF_PI);
                return new Transformation(
                        new Vector3f(Mth.cos(orbit) * radius, 0.55f + bob, Mth.sin(orbit) * radius),
                        rot, new Vector3f(1.2f, 1.2f, 1.2f), new Quaternionf());
            }
            case DUPE -> {
                if (slot == 2) {
                    return new Transformation(new Vector3f(0f, 1.25f + Mth.sin(t * 1.8f) * 0.08f, 0f),
                            new Quaternionf(), new Vector3f(1.1f, 1.1f, 1.1f), new Quaternionf());
                }
                float orbit = t * 1.05f + slot * Mth.PI;
                Quaternionf rot = new Quaternionf().rotateY(-orbit).rotateZ(0.18f * Mth.sin(t + slot));
                return new Transformation(
                        new Vector3f(Mth.cos(orbit) * 0.85f, 0.25f, Mth.sin(orbit) * 0.85f),
                        rot, new Vector3f(0.75f, 0.75f, 0.75f), new Quaternionf());
            }
            case HALT -> {
                float bob = Mth.sin(t * 1.3f) * 0.14f;
                if (slot == 0) {
                    return new Transformation(new Vector3f(0f, 0.55f + bob, 0f),
                            new Quaternionf().rotateY(t * 1.5f), new Vector3f(1.3f, 1.3f, 1.3f), new Quaternionf());
                }
                float spin = (slot == 1 ? 1f : -1f) * t * 0.85f;
                Quaternionf rot = new Quaternionf().rotateY(spin).rotateX(0.22f * slot);
                float w = slot == 1 ? 0.92f : 0.72f;
                return centeredBlockTransform(0f, 0.2f + bob, 0f, rot, new Vector3f(w, 1.45f, w));
            }
            case HIDE -> {
                if (slot == 2) {
                    Quaternionf rot = new Quaternionf().rotateY(yawRad).rotateX(0.35f);
                    Vector3f off = rotateYVec(0f, 0.35f, -0.32f, yawRad);
                    return new Transformation(off, rot, new Vector3f(1.35f, 1.35f, 1.35f), new Quaternionf());
                }
                float side = (slot == 0) ? -0.45f : 0.45f;
                float flap = (slot == 0 ? 1f : -1f) * (0.55f + Mth.sin(t * 2.4f) * 0.35f);
                Quaternionf rot = new Quaternionf().rotateY(yawRad + flap);
                Vector3f offset = rotateYVec(side, 0.25f, -0.42f, yawRad);
                return centeredBlockTransform(offset.x, offset.y, offset.z, rot, new Vector3f(0.14f, 1.42f, 0.72f));
            }
        }
        return Transformation.identity();
    }

    /**
     * BlockDisplay 原点在方块 [0,0,0] 角点，先将中心移至旋转轴再应用旋转与位移。
     */
    private static Transformation centeredBlockTransform(float tx, float ty, float tz, Quaternionf rot, Vector3f scale) {
        Vector3f half = new Vector3f(-0.5f * scale.x, -0.5f * scale.y, -0.5f * scale.z);
        rot.transform(half);
        return new Transformation(new Vector3f(tx + half.x, ty + half.y, tz + half.z), rot, scale, new Quaternionf());
    }

    private static Vector3f rotateYVec(float x, float y, float z, float yawRad) {
        float cos = Mth.cos(yawRad);
        float sin = Mth.sin(yawRad);
        return new Vector3f(x * cos + z * sin, y, -x * sin + z * cos);
    }

    private static RigPart createItemPart(ServerLevel level, ServerPlayer owner, int slot,
                                          ItemStack stack, int glowRgb, boolean fullBright) {
        Display.ItemDisplay d = EntityType.ITEM_DISPLAY.create(level);
        if (d == null) return null;
        configureCommonDisplay(d, owner, glowRgb, fullBright);
        d.setItemStack(stack);
        d.setItemTransform(ItemDisplayContext.HEAD);
        level.addFreshEntity(d);
        return new RigPart(d.getUUID(), slot, false);
    }

    private static RigPart createBlockPart(ServerLevel level, ServerPlayer owner, int slot,
                                           BlockState state, int glowRgb, boolean fullBright) {
        Display.BlockDisplay d = EntityType.BLOCK_DISPLAY.create(level);
        if (d == null) return null;
        configureCommonDisplay(d, owner, glowRgb, fullBright);
        d.setBlockState(state);
        level.addFreshEntity(d);
        return new RigPart(d.getUUID(), slot, true);
    }

    private static RigPart createTextPart(ServerLevel level, ServerPlayer owner, int slot,
                                          Component text, boolean fullBright) {
        Display.TextDisplay d = EntityType.TEXT_DISPLAY.create(level);
        if (d == null) return null;
        configureCommonDisplay(d, owner, 0xFF3333, fullBright);
        d.setText(text);
        d.setBillboardConstraints(Display.BillboardConstraints.CENTER);
        level.addFreshEntity(d);
        return new RigPart(d.getUUID(), slot, false);
    }

    private static void configureCommonDisplay(Display d, ServerPlayer owner, int glowRgb, boolean fullBright) {
        d.setPos(owner.getX(), owner.getY() + 1.1, owner.getZ());
        d.setNoGravity(true);
        d.setInvulnerable(true);
        d.setPosRotInterpolationDuration(2);
        d.setTransformationInterpolationDuration(3);
        d.setViewRange(0.9f);
        d.setGlowColorOverride(glowRgb);
        d.setGlowingTag(true);
        if (fullBright) {
            d.setBrightnessOverride(Brightness.FULL_BRIGHT);
        }
    }
}
