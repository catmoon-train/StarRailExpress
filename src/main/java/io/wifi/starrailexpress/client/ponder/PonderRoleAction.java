/* GNU General Public License v3 or later */
package io.wifi.starrailexpress.client.ponder;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.nododiiiii.ponderer.runtime.api.StepBuildContext;
import com.nododiiiii.ponderer.runtime.api.StepCodec;
import com.nododiiiii.ponderer.runtime.api.StepType;
import net.createmod.ponder.api.PonderPalette;
import net.createmod.ponder.api.scene.SceneBuilder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

/** 只驱动本段的替身与道具；不触发真实攻击、投掷物逻辑或网络发包。 */
final class PonderRoleAction implements StepType<JsonObject> {
    @Override
    public String editorLabel() {
        return PonderSreExtension.text("ponder.starrailexpress.step.role_action");
    }

    @Override
    public StepCodec<JsonObject> codec() {
        return new StepCodec<>() {
            @Override public JsonObject decode(JsonObject data) { return data.deepCopy(); }
            @Override public JsonObject encode(JsonObject data) { return data.deepCopy(); }
        };
    }

    @Override
    public void build(JsonObject data, StepBuildContext context) {
        SceneBuilder scene = context.builder();
        String action = data.get("action").getAsString();
        if (action.equals("dismiss")) {
            scene.addInstruction(ps -> {
                ps.forEach(PonderStateOverlayElement.class, panel -> panel.setVisible(false));
                ps.forEach(PonderInfoOverlayElement.class, panel -> panel.setVisible(false));
                ps.forEach(PonderScreenOverlayElement.class, panel -> panel.setVisible(false));
                ps.forEach(PonderShopOverlayElement.class, panel -> panel.setVisible(false));
            });
            return;
        }
        int ticks = data.has("duration") ? Math.clamp(data.get("duration").getAsInt(), 1, 200) : 8;
        if (action.equals("line")) {
            PonderPalette color = PonderPalette.valueOf(data.get("color").getAsString());
            scene.overlay().showLine(color, position(data, "from"), position(data, "to"), ticks);
            return;
        }
        PonderPlayerElement actor = actor(context, data.get("linkId").getAsString());
        switch (action) {
            case "face" -> {
                float yaw = data.get("yaw").getAsFloat();
                scene.addInstruction(ps -> actor.facing(yaw, yaw, 0));
            }
            case "skin" -> {
                var texture = data.has("skin") ? ResourceLocation.parse(data.get("skin").getAsString()) : null;
                scene.addInstruction(ps -> actor.skin(texture));
            }
            case "swing" -> {
                for (int i = 1; i <= ticks; i++) {
                    float progress = i / (float) ticks;
                    scene.addInstruction(ps -> actor.swingProgress(progress));
                    scene.idle(1);
                }
                scene.addInstruction(ps -> actor.swingProgress(0));
            }
            case "outline" -> {
                String raw = data.has("color") ? data.get("color").getAsString() : "off";
                int argb = "off".equalsIgnoreCase(raw) || raw.isBlank()
                        ? PonderPlayerPreset.NO_OUTLINE
                        : (0xFF000000 | Integer.parseInt(
                                raw.replace("0x", "").replace("0X", "").replace("#", ""), 16));
                scene.addInstruction(ps -> actor.outline(argb, 1.0F, 0.12F));
            }
            case "spin" -> {
                float yaw = data.get("yaw").getAsFloat();
                for (int i = 1; i <= ticks; i++) {
                    float angle = yaw + 360.0F * i / ticks;
                    scene.addInstruction(ps -> actor.facing(angle, angle, 0));
                    scene.idle(1);
                }
            }
            case "glide" -> {
                Vec3 from = position(data, "from"), to = position(data, "to");
                // 骑手与坐骑共用同一帧，不将两段位移串起来播放。
                var rider = data.has("rider") ? actor(context, data.get("rider").getAsString()) : null;
                Vec3 offset = rider == null ? Vec3.ZERO : position(data, "offset");
                Vec3 anchor = data.has("anchor") ? position(data, "anchor") : null;
                for (int i = 1; i <= ticks; i++) {
                    double t = i / (double) ticks;
                    Vec3 point = from.lerp(to, t);
                    if (anchor != null) {
                        // 钢索始终连着缩小后的胸口与挂点，脱索后不留下整片残影。
                        Vec3 chest = point.add(0, 0.32, 0);
                        for (double side : new double[]{-0.12, 0.12}) {
                            scene.overlay().showLine(PonderPalette.WHITE, chest.add(0, 0, side),
                                    anchor.add(0, 0, side * 2), 2);
                        }
                    }
                    scene.addInstruction(ps -> {
                        actor.teleportTo(point);
                        if (rider != null) rider.teleportTo(point.add(offset));
                    });
                    scene.idle(1);
                }
            }
            case "throw" -> {
                Vec3 from = position(data, "from"), to = position(data, "to");
                double arc = data.get("arc").getAsDouble();
                ItemStack stack = new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse(data.get("item").getAsString())));
                scene.addInstruction(ps -> actor.heldItem(null));
                var link = scene.world().createItemEntity(from, Vec3.ZERO, stack);
                // 直射与抛物线共用时间轴。每个投掷物单独链接，不清除旁边的掉落物。
                for (int i = 1; i <= ticks; i++) {
                    double t = i / (double) ticks;
                    Vec3 point = from.lerp(to, t).add(0, 4 * arc * t * (1 - t), 0);
                    scene.world().modifyEntity(link, projectile -> {
                        projectile.setNoGravity(true);
                        projectile.setDeltaMovement(Vec3.ZERO);
                        projectile.setPos(point);
                    });
                    scene.idle(1);
                }
                scene.world().modifyEntity(link, Entity::discard);
            }
            default -> throw new IllegalArgumentException("未知职业分镜动作：" + action);
        }
    }

    private static PonderPlayerElement actor(StepBuildContext context, String id) {
        if (context.state().get(id) instanceof PonderPlayerElement element) return element;
        throw new IllegalArgumentException("职业分镜引用了不存在的演员：" + id);
    }

    private static Vec3 position(JsonObject data, String key) {
        JsonArray p = data.getAsJsonArray(key);
        return new Vec3(p.get(0).getAsDouble(), p.get(1).getAsDouble(), p.get(2).getAsDouble());
    }
}
