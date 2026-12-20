package org.agmas.noellesroles.client.dragon;

import io.wifi.starrailexpress.client.gui.screen.ingame.LimitedInventoryScreen;
import io.wifi.starrailexpress.client.gui.screen.ingame.RoleInventoryScreenExtension;
import io.wifi.starrailexpress.client.particle.CustomParticleHandlers;
import io.wifi.starrailexpress.event.client.CommonInstinctEvents;
import io.wifi.starrailexpress.util.TrueFalseAndCustomResult;
import io.wifi.utils.client.betterrender.FakeGuiGraphics;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.fabricmc.fabric.api.event.Event;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.client.event.RoleHudRenderCallback;
import io.wifi.starrailexpress.event.AllowOtherCameraType;
import org.agmas.noellesroles.game.dragon.DragonBond;
import org.agmas.noellesroles.game.dragon.DragonData;
import org.agmas.noellesroles.game.dragon.DragonFlight;
import org.agmas.noellesroles.game.dragon.link.DragonInstinct;
import org.agmas.noellesroles.game.dragon.weapon.DragonProjectileRenderer;
import org.agmas.noellesroles.game.roles.killer.dream.DreamHealthComponent;
import org.agmas.noellesroles.init.ModEntities;
import org.agmas.noellesroles.init.ModItems;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.utils.MoneyUtils;
import org.joml.Vector3f;

public final class DragonClient implements RoleInventoryScreenExtension {
    private static final DustParticleOptions RUBY = new DustParticleOptions(new Vector3f(.98f, .045f, .065f), .86f);
    private static final DustParticleOptions ASH = new DustParticleOptions(new Vector3f(.07f, .035f, .06f), 1.55f);
    private Button revive;

    public static void register() {
        DragonInstinct.register();
        AllowOtherCameraType.EVENT.register((original, player) -> DragonFlight.riding(player)
                ? AllowOtherCameraType.ReturnCameraType.THIRD_PERSON_BACK
                : AllowOtherCameraType.ReturnCameraType.NO_CHANGE);
        EntityRendererRegistry.register(ModEntities.DRAGON_PROJECTILE, DragonProjectileRenderer::new);
        ModRoles.DRAGON_BOY.setInventoryScreenExtensionFactory(DragonClient::new);
        RoleHudRenderCallback.EVENT.register(ModRoles.DRAGON_BOY.identifier(), (g, delta) -> hud(g));
        RoleHudRenderCallback.EVENT.register(ModRoles.EVIL_DRAGON.identifier(), (g, delta) -> hud(g));
        var before = CommonInstinctEvents.ALIVE_COMMON_BEFORE_EVENT;
        var phase = Noellesroles.id("dragon_wounded");
        before.addPhaseOrdering(phase, Event.DEFAULT_PHASE);
        before.register(phase, (self, entity, enabled) -> {
            if (entity instanceof Player target && self != target && self.getMainHandItem().is(ModItems.DRAGON_SPEAR)
                    && DragonData.isBoy(self) && DragonData.isEnemy(target)
                    && DreamHealthComponent.KEY.get(target).currentHealth() < 15) {
                return TrueFalseAndCustomResult.custom(0xFF388CFF);
            }
            return TrueFalseAndCustomResult.pass();
        });
        CustomParticleHandlers.register(DragonBond.FX, DragonClient::burst);
        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            if (mc.level == null || mc.player == null || mc.isPaused()) return;
            // 远端玩家的位置插值可能晚于本机移动，渲染前以驾驶者的乘客挂点为准。
            if (mc.player.getFirstPassenger() instanceof Player rider && DragonFlight.riding(rider)) {
                mc.player.positionRider(rider);
            }
            for (Player p : mc.level.players()) {
                if (mc.player.distanceToSqr(p) > 4096 || (p == mc.player && mc.options.getCameraType().isFirstPerson())) continue;
                if (DragonData.isSmoke(p)) {
                    for (int i = 0; i < 5; i++) {
                        double a = i * 1.257 + .24 * p.tickCount;
                        mc.level.addParticle(i == 0 ? ASH : ParticleTypes.LARGE_SMOKE, p.getX() + .36 * Math.cos(a),
                                p.getY() + mc.level.random.nextDouble() * 1.5, p.getZ() + .36 * Math.sin(a), 0, .035, 0);
                    }
                } else if (DragonData.isFlying(p) && DragonData.isDragon(p)) {
                    Vec3 tail = p.position().subtract(p.getLookAngle().scale(1.65)).add(0, .95, 0);
                    mc.level.addParticle(ParticleTypes.SMALL_FLAME, tail.x, tail.y, tail.z, 0, .01, 0);
                }
            }
        });
    }

    private static Component label(String key, Object... args) {
        return Component.translatable("message.noellesroles.dragon." + key, args);
    }
    @Override public void onInventoryScreenInitTail(LimitedInventoryScreen screen) {
        revive = screen.addRoleWidget(Button.builder(label("revive"), button -> {
            ClientPlayNetworking.send(new DragonBond.Revive());
            screen.onClose();
        }).bounds(screen.width / 2 - 72, screen.height - 24, 144, 20).build());
    }
    @Override public void onInventoryScreenRender(LimitedInventoryScreen screen, GuiGraphics g, int x, int y, float delta) {
        if (revive == null) return;
        Player p = Minecraft.getInstance().player;
        DragonData d = DragonData.of(p);
        revive.visible = d != null && !p.isSpectator() && DragonData.hasFallenMate(p);
        if (!revive.visible) return;
        revive.active = d.reviveSeconds() == 0 && MoneyUtils.getBalance(p) >= DragonBond.REVIVE_COST;
        revive.setMessage(d.reviveSeconds() == 0 ? label("revive") : label("countdown", d.reviveSeconds()));
    }

    private static void hud(FakeGuiGraphics g) {
        Minecraft mc = Minecraft.getInstance();
        Player p = mc.player;
        DragonData d = DragonData.of(p);
        if (d == null || p.isSpectator()) return;
        if (DragonFlight.riding(p) && mc.getCameraEntity() == p && !mc.options.hideGui
                && !mc.options.getCameraType().isFirstPerson() && p.getMainHandItem().is(ModItems.DRAGON_SPEAR)) {
            int cx = g.guiWidth() / 2, cy = g.guiHeight() / 2;
            boolean ready = !DragonData.isSmoke(p) && !p.getCooldowns().isOnCooldown(ModItems.DRAGON_SPEAR);
            int tint = ready ? 0xFFFFEBCD : 0xFFAD9396;
            g.fill(cx - 2, cy - 2, cx + 3, cy + 3, 0xA0000000);
            g.fill(cx - 1, cy - 1, cx + 2, cy + 2, tint);
            if (ready) {
                g.fill(cx - 8, cy, cx - 4, cy + 1, tint);
                g.fill(cx + 5, cy, cx + 9, cy + 1, tint);
                g.fill(cx, cy + 5, cx + 1, cy + 9, tint);
            }
        }
        Component text;
        if (d.preparing()) text = label("preparing");
        else if (DragonData.isSmoke(p)) text = label("smoke");
        else if (DragonData.isFlying(p)) {
            Player mount = p.getVehicle() instanceof Player dragon ? dragon : p;
            text = label(d.shielded() ? "flight" : "exposed", (int) DragonFlight.clearance(mount));
        } else if (d.reviveSeconds() > 0) text = label("countdown", d.reviveSeconds());
        else if (DragonData.hasFallenMate(p)) {
            if (DragonData.isDragon(p)) text = label("solo");
            else text = label(MoneyUtils.getBalance(p) < DragonBond.REVIVE_COST ? "aid" : "revive");
        }
        else if (!DragonData.isBonded(p)) text = label("seek");
        else return;
        int w = mc.font.width(text), x = (g.guiWidth() - w) / 2, y = g.guiHeight() / 2 + 35;
        g.fill(x - 5, y - 3, x + w + 5, y + 11, 0xAF160D19);
        g.fill(x - 5, y - 3, x - 3, y + 11, 0xFFEB4332);
        g.drawString(mc.font, text, x, y, d.shielded() ? 0xFFFFD489 : 0xFFFFA499);
    }

    /** 一次形状包：双螺旋结契、俯冲火环、三道爪痕、破盾碎片和烟幕。 */
    private static void burst(ClientLevel level, Vec3 pos, int duration, float[] params) {
        if (params.length < 2) return;
        int kind = (int) params[0];
        double yaw = Math.toRadians(params[1]);
        for (int i = 0; i < 48; i++) {
            double t = (i % 24) / 23.0;
            double a = t * Math.PI * 2 + (i / 24) * Math.PI;
            double r = kind == 1 ? 1.6 : .72;
            Vec3 offset = new Vec3(r * Math.cos(a), .1 + t * 1.9, r * Math.sin(a));
            if (kind == 2) {
                double u = (i % 16) / 15.0;
                offset = new Vec3(u * 1.3 - .65 + (i / 16 - 1) * .24, 1.8 - u * 1.5, -.5 - Math.sin(u * Math.PI) * .25)
                        .yRot((float) -yaw);
            } else if (kind == 1) offset = offset.multiply(1, i < 24 ? .08 : 2.1, 1);
            Vec3 point = pos.add(offset);
            var particle = switch (kind) {
                case 1 -> i < 24 ? ParticleTypes.FLAME : RUBY;
                case 3 -> ParticleTypes.CRIT;
                case 4 -> ParticleTypes.LARGE_SMOKE;
                default -> i % 3 == 0 ? ParticleTypes.SMALL_FLAME : RUBY;
            };
            double v = kind == 3 ? .55 : .02;
            level.addParticle(particle, point.x, point.y, point.z, offset.x * v, kind == 1 ? -.1 : .04, offset.z * v);
        }
    }
}
