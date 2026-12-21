package org.agmas.noellesroles.game.modes.biohazard.client;

import com.mojang.math.Axis;
import io.wifi.starrailexpress.cca.SREArmorPlayerComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.agmas.noellesroles.client.hud.UnifiedSkillHud;
import org.agmas.noellesroles.game.modes.biohazard.InfectedGrowth;
import org.agmas.noellesroles.game.modes.biohazard.combat.BiohazardGunSpec;
import org.agmas.noellesroles.game.modes.biohazard.content.BioGunItem;
import org.agmas.noellesroles.game.modes.biohazard.network.BiohazardPayloads;
import org.agmas.noellesroles.game.modes.biohazard.roguelike.BiohazardCardId;
import org.agmas.noellesroles.game.modes.biohazard.roguelike.BiohazardSynergy;
import org.agmas.noellesroles.game.modes.biohazard.role.BiohazardRoles;
import org.agmas.noellesroles.game.roles.killer.dream.DreamHealthComponent;

import java.util.List;

@Environment(EnvType.CLIENT)
public final class BiohazardHudRenderer {
    private static float smoothHpDisplay = -1.0F;
    private static float chipHpTrail = -1.0F;
    private static long lastHpAnimMs = System.currentTimeMillis();

    private BiohazardHudRenderer() {}

    public static void render(GuiGraphics g, DeltaTracker delta) {
        if (org.agmas.noellesroles.game.modes.breach.client.BreachClient.active()) return;
        Minecraft mc = Minecraft.getInstance();
        int w = mc.getWindow().getGuiScaledWidth();
        int h = mc.getWindow().getGuiScaledHeight();

        BiohazardIntroClient.render(g, w, h);
        int sealed = BiohazardClientState.transformationTicks();
        if (sealed > 0 && mc.screen == null) {
            int edge = 12 + Math.round(6 * Mth.sin(sealed * 0.3F));
            g.fillGradient(0, 0, w, edge, 0xB592163C, 0x0092163C);
            g.fillGradient(0, h - edge, w, h, 0x0092163C, 0xB592163C);
            g.drawCenteredString(mc.font, Component.translatable("biohazard.hud.transforming", Math.ceilDiv(sealed, 20)),
                    w / 2, h / 2 + 24, 0xFF8BF3C9);
        }

        if (!BiohazardClientState.isActive()) {
            smoothHpDisplay = -1.0F;
            chipHpTrail = -1.0F;
            if (mc.player != null && !mc.options.hideGui && !mc.player.isSpectator()
                    && mc.options.getCameraType().isFirstPerson()
                    && !net.exmo.sre.camera.client.AdvancedCameraDirector.shouldHideHudForCamera()
                    && mc.player.getMainHandItem().getItem() instanceof BioGunItem) {
                renderCrosshairAndHitmarker(g, mc.font, mc.player, w, h);
            }
            return;
        }
        if (mc.player == null || mc.options.hideGui) {
            smoothHpDisplay = -1.0F;
            chipHpTrail = -1.0F;
            return;
        }
        Font font = mc.font;

        renderTopStatusBar(g, font, w);
        renderRespawnTimer(g, font, w, h);
        renderObjectiveCompass(g, font, mc.player, w, h);
        renderCrosshairAndHitmarker(g, font, mc.player, w, h);
        int statusTop = renderBottomRightPanels(g, font, mc.player, w, h);
        renderTacticalFeed(g, font, w, statusTop - 4);
        renderCardBadges(g, font, w, h);
    }

    private static void renderRespawnTimer(GuiGraphics g, Font font, int w, int h) {
        int duration = BiohazardClientState.respawnDurationSeconds();
        if (duration <= 0) return;
        int seconds = BiohazardClientState.personalTimerSeconds();
        String time = seconds / 60 + ":" + (seconds % 60 < 10 ? "0" : "") + seconds % 60;
        Component label = Component.translatable("biohazard.hud.respawn", time);
        int width = Math.max(128, font.width(label) + 24);
        int left = (w - width) / 2;
        int y = Math.min(h / 2 + 38, h - 62);
        int accent = seconds <= 5 ? 0xFF79EDB6 : 0xFFFFD166;
        g.fill(left, y, left + width, y + 25, 0xDE0D121A);
        g.renderOutline(left, y, width, 25, 0xFF394557);
        g.drawCenteredString(font, label, w / 2, y + 5, accent);
        g.fill(left + 6, y + 18, left + width - 6, y + 21, 0xFF303B4C);
        int filled = Math.round((width - 12) * (1F - seconds / (float) duration));
        g.fill(left + 6, y + 18, left + 6 + filled, y + 21, accent);
    }

    private static void renderTopStatusBar(GuiGraphics g, Font font, int w) {
        int barW = 248;
        int x0 = (w - barW) / 2;
        g.fill(x0, 6, x0 + barW, 24, 0xA80B0E14);
        g.renderOutline(x0, 6, barW, 18, 0xFF2E3440);

        int humans = BiohazardClientState.aliveHumans() + BiohazardClientState.aliveHunters();
        int infected = BiohazardClientState.aliveInfected();
        Component humTxt = Component.translatable("biohazard.hud.humans", humans);
        Component infTxt = Component.translatable("biohazard.hud.infected", infected);

        g.drawString(font, humTxt, x0 + 8, 11, 0xFF4ECDC4, true);
        int iw = font.width(infTxt);
        g.drawString(font, infTxt, x0 + barW - iw - 8, 11, 0xFFFF595E, true);

        byte phase = BiohazardClientState.phase();
        Component phaseTxt = switch (phase) {
            case 0 -> Component.translatable("biohazard.phase.intro");
            case 1 -> Component.translatable("biohazard.phase.incubation", BiohazardClientState.personalTimerSeconds());
            case 3 -> Component.translatable("biohazard.phase.climax");
            default -> Component.translatable("biohazard.phase.active");
        };
        g.drawCenteredString(font, phaseTxt, w / 2, 11, 0xFFEBCB8B);

        byte tier = BiohazardClientState.scaleTier();
        Component tierTxt = Component.translatable("biohazard.hud.tier." + Math.max(0, Math.min(2, tier)));
        int tw = font.width(tierTxt);
        g.fill(x0 - tw - 12, 6, x0 - 4, 24, 0xA80B0E14);
        g.renderOutline(x0 - tw - 12, 6, tw + 8, 18, 0xFF3E4C5E);
        g.drawString(font, tierTxt, x0 - tw - 8, 11, 0xFFD8DEE9, true);

        int morale = BiohazardClientState.moralePct();
        if (morale > 100 && phase >= 2) {
            Component mTxt = Component.translatable("biohazard.hud.morale", morale);
            g.drawString(font, mTxt, x0 + barW + 6, 11, 0xFFFFD166, true);
        }

        byte crisis = BiohazardClientState.crisisType();
        if (crisis != 0) {
            String key = switch (crisis) {
                case 1 -> "biohazard.crisis.blackout";
                case 2 -> "biohazard.crisis.short_circuit";
                case 3 -> "biohazard.crisis.airdrop";
                case 4 -> "biohazard.crisis.toxic";
                case 5 -> "biohazard.crisis.overdrive";
                default -> "";
            };
            if (!key.isEmpty()) {
                Component cTxt = Component.translatable(key, BiohazardClientState.crisisSeconds());
                int cw = font.width(cTxt) + 16;
                int bg = crisis == 5 ? 0xB80B2738 : 0xB82B0B10;
                int tc = crisis == 5 ? 0xFF4ECDC4 : 0xFFFF758F;
                g.fill((w - cw) / 2, 27, (w + cw) / 2, 41, bg);
                g.drawCenteredString(font, cTxt, w / 2, 30, tc);
            }
        }
    }

    private static void renderCrosshairAndHitmarker(GuiGraphics g, Font font, Player player, int w, int h) {
        if (org.agmas.noellesroles.vehicle.client.TankSight.gunner() != null) return;
        int cx = w / 2;
        int cy = h / 2;
        long now = System.currentTimeMillis();

        ItemStack held = player.getMainHandItem();
        if (held.getItem() instanceof BioGunItem gunItem) {
            BiohazardGunSpec spec = gunItem.spec();
            BioGunClientAnimState.SampledAnim anim = BioGunClientAnimState.sample(player.getUUID());
            float ads = anim.reloading ? 0.0F : anim.adsProgress;
            if (spec.hasScopeOverlay() && ads > 0.72F) {
                renderSniperScopeOverlay(g, font, player, held, spec, ads, w, h);
            }
            float hipAlpha = Math.max(0.0F, 1.0F - ads * 1.45F);
            if (hipAlpha > 0.05F) {
                float speedFactor = (float) Math.min(1.0D, player.getDeltaMovement().horizontalDistance() * 6.0D);
                float braceMult = 1.0F - anim.braceProgress * 0.35F;
                int gap = Math.round((4 + spec.spread * 95.0F + anim.spreadBloom * 8.0F + speedFactor * 4.0F) * braceMult);
                int len = 5;
                int baseRgb = anim.reloading ? 0xEBCB8B : (anim.braceProgress > 0.5F ? 0x88E8C8 : 0xE5E9F0);
                int col = (Math.round(255 * hipAlpha) << 24) | baseRgb;

                g.fill(cx - gap - len, cy, cx - gap, cy + 1, col);
                g.fill(cx + gap + 1, cy, cx + gap + 1 + len, cy + 1, col);
                g.fill(cx, cy - gap - len, cx + 1, cy - gap, col);
                g.fill(cx, cy + gap + 1, cx + 1, cy + gap + 1 + len, col);

                boolean railReady = BiohazardClientState.ownedCards().contains(BiohazardCardId.H_RAILGUN_CAPACITOR)
                        && (now - BiohazardClientState.lastLocalFireClientMs() >= 1200L);
                int dotCol = (Math.round(255 * hipAlpha) << 24) | (railReady ? 0x00E5FF : 0x4ECDC4);
                g.fill(cx, cy, cx + 1, cy + 1, dotCol);
            }

            if (anim.reloading) {
                int barW = 36;
                int bx = cx - barW / 2;
                int by = cy + 12;
                g.fill(bx - 1, by - 1, bx + barW + 1, by + 4, 0xB00B0E14);
                g.fill(bx, by, bx + Math.round(barW * Mth.clamp(anim.reloadProgress, 0.0F, 1.0F)), by + 3, 0xFFFFD166);
            } else if (!spec.hasInfiniteClip()) {
                int curAmmo = BioGunItem.getAmmo(held, spec);
                if (curAmmo <= Math.max(2, spec.magSize / 4)) {
                    float pulse = 0.55F + 0.45F * Mth.sin(now * 0.014F);
                    int alpha = Math.round(255 * pulse);
                    int warnCol = (alpha << 24) | (curAmmo <= 0 ? 0xFF4444 : 0xFFD166);
                    Component lowTxt = Component.translatable(
                            curAmmo <= 0 ? "biohazard.hud.empty_mag" : "biohazard.hud.low_ammo");
                    g.drawCenteredString(font, lowTxt, cx, cy + 11, warnCol);
                }
            }
        }

        // 受击方向指示弧（护盾青色 / 肉体猩红）
        for (BiohazardClientState.HurtIndicator hi : BiohazardClientState.hurtIndicators()) {
            long age = now - hi.spawnMs();
            if (age < 0L || age >= 950L) continue;
            float fade = 1.0F - (age / 950.0F);
            double dx = hi.worldX() - player.getX();
            double dz = hi.worldZ() - player.getZ();
            double yawRad = Math.toRadians(player.getYRot());
            double sinY = Math.sin(yawRad);
            double cosY = Math.cos(yawRad);
            double fwd = -dx * sinY + dz * cosY;
            double right = -dx * cosY - dz * sinY;
            double len = Math.sqrt(fwd * fwd + right * right);
            if (len < 0.05D) continue;
            double ux = right / len;
            double uy = -fwd / len;
            double px = cx + ux * 26.0D;
            double py = cy + uy * 26.0D;
            double tx = -uy;
            double ty = ux;
            int a = Math.max(20, Math.round(225.0F * fade));
            int argb = (a << 24) | (hi.shieldHit() ? 0x38E8C6 : 0xFF3344);
            for (int k = -3; k <= 3; k++) {
                int ix = (int) Math.round(px + tx * k);
                int iy = (int) Math.round(py + ty * k);
                g.fill(ix - 1, iy - 1, ix + 1, iy + 1, argb);
            }
        }

        if (!BiohazardClientState.isActive()) return;
        long hitAge = now - BiohazardClientState.lastHitMarkerMs();
        if (hitAge >= 0L && hitAge < 750L && BiohazardClientState.lastHitDamage() > 0) {
            byte flags = BiohazardClientState.lastHitFlags();
            boolean hs = (flags & BiohazardPayloads.BioHitFeedbackS2CPayload.FLAG_HEADSHOT) != 0;
            boolean kill = (flags & BiohazardPayloads.BioHitFeedbackS2CPayload.FLAG_KILL) != 0;
            boolean sb = (flags & BiohazardPayloads.BioHitFeedbackS2CPayload.FLAG_SHIELD_BREAK) != 0;
            boolean claw = (flags & BiohazardPayloads.BioHitFeedbackS2CPayload.FLAG_CLAW) != 0;
            boolean melee = (flags & BiohazardPayloads.BioHitFeedbackS2CPayload.FLAG_MELEE) != 0;
            int rgb = kill ? 0xFF535B : sb ? 0x38E8C6 : hs ? 0xFFD166 : claw ? 0xB7F765 : melee ? 0x87CBFF : 0xFFFFFF;
            float age = hitAge / 750F;
            int alpha = Math.max(4, Math.round(255 * (1 - age * age)));
            float scale = (kill || hs || sb ? 1.18F : 1F) + 0.24F * Math.max(0, 1 - age * 5);
            g.pose().pushPose();
            g.pose().translate(cx + 17, cy - 9 - 8 * age, 0);
            g.pose().scale(scale, scale, 1);
            g.drawString(font, "-" + BiohazardClientState.lastHitDamage(), 0, 0, alpha << 24 | rgb, true);
            g.pose().popPose();
            if (hitAge < 230L) {
                float t = hitAge / 230F;
                int color = Math.round(255 * (1 - t * t)) << 24 | rgb;
                int gap = 3 + Math.round(4 * Math.max(0, 1 - 3 * t));
                int length = hs || kill || sb ? 6 : 4;
                if (claw) {
                    for (int i = -1; i <= 1; i++) {
                        for (int d = -length; d <= length; d++) {
                            int x = cx + 4 * i - d / 2;
                            g.fill(x, cy + d, x + 1, cy + d + 1, color);
                        }
                    }
                } else {
                    for (int d = gap; d < gap + length; d++) {
                        int width = melee ? 2 : 1;
                        g.fill(cx - d, cy - d, cx - d + width, cy - d + 1, color);
                        g.fill(cx + d, cy + d, cx + d + width, cy + d + 1, color);
                        if (!melee || kill) {
                            g.fill(cx + d, cy - d, cx + d + 1, cy - d + 1, color);
                            g.fill(cx - d, cy + d, cx - d + 1, cy + d + 1, color);
                        }
                    }
                }
                if (sb) {
                    int offset = 9 + Math.round(5 * t);
                    g.fill(cx - offset - 1, cy - 3, cx - offset + 1, cy + 4, color);
                    g.fill(cx + offset - 1, cy - 3, cx + offset + 1, cy + 4, color);
                }
            }
        }

        if (now < BiohazardClientState.targetBarExpireMs()) {
            Minecraft mc = Minecraft.getInstance();
            var targetEnt = mc.level != null && BiohazardClientState.targetEntityId() >= 0
                    ? mc.level.getEntity(BiohazardClientState.targetEntityId())
                    : null;
            boolean deadTarget = BiohazardClientState.targetHp() <= 0
                    || (BiohazardClientState.targetEntityId() >= 0 && (targetEnt == null || !targetEnt.isAlive()
                    || (targetEnt instanceof Player tp && (tp.isSpectator() || DreamHealthComponent.KEY.get(tp).currentHealth() <= 0))));
            if (deadTarget) {
                BiohazardClientState.clearTargetBar();
            } else {
                int bw = 110;
                int bx = cx - bw / 2;
                int by = cy + 20;
                g.fill(bx - 1, by - 1, bx + bw + 1, by + 11, 0xA010141C);
                float frac = Math.max(0.0F, Math.min(1.0F,
                        (float) BiohazardClientState.targetHp() / (float) BiohazardClientState.targetMaxHp()));
                g.fill(bx, by, bx + Math.round(bw * frac), by + 4, 0xFFFF595E);
                String label = BiohazardClientState.targetShields() > 0
                        ? (BiohazardClientState.targetName() + " [" + BiohazardClientState.targetHp()
                        + "/" + BiohazardClientState.targetMaxHp() + " | " + BiohazardClientState.targetShields() + "S]")
                        : (BiohazardClientState.targetName() + " [" + BiohazardClientState.targetHp()
                        + " / " + BiohazardClientState.targetMaxHp() + "]");
                g.drawCenteredString(font, label, cx, by + 5, 0xFFE5E9F0);
            }
        }
    }

    private static int renderBottomRightPanels(GuiGraphics g, Font font, Player player, int w, int h) {
        int bottom = UnifiedSkillHud.getExtraContentBottomY(h, 0);
        ItemStack held = player.getMainHandItem();
        SREGameWorldComponent gwc = SREGameWorldComponent.KEY.get(player.level());
        boolean showRage = gwc.isRole(player, BiohazardRoles.BIO_INFECTED);
        boolean infected = showRage || gwc.isRole(player, BiohazardRoles.BIO_TERMINATOR);
        var strain = BiohazardClientState.strain();
        var identity = BiohazardClientState.humanSkill();
        boolean awaken = BiohazardClientState.canAwakenHunter();
        // 血条和进化提示常驻，其余按实际行数预留；优先压缩战报区域。
        int rows = 1 + (held.getItem() instanceof BioGunItem ? 1 : 0)
                + ((infected ? strain != null : identity != null) ? 1 : 0)
                + (showRage ? 1 : 0) + (awaken ? 1 : 0);
        float scale = Math.min(1F, Math.min((w / 2 - 24) / 160F, (bottom - 62F) / (20 + rows * 20)));
        if (scale <= 0) return bottom;
        g.pose().pushPose();
        g.pose().translate(w - 8, bottom, 0);
        g.pose().scale(scale, scale, 1F);
        int right = 0;
        int y = -12;

        int vHp = DreamHealthComponent.KEY.get(player).currentHealth();
        int vMax = Math.max(20, DreamHealthComponent.KEY.get(player).effectiveMaxHealth());
        int shields = SREArmorPlayerComponent.KEY.get(player).getAllArmorCount();
        long nowMs = System.currentTimeMillis();
        float dtHp = Mth.clamp((nowMs - lastHpAnimMs) / 1000.0F, 0.001F, 0.1F);
        lastHpAnimMs = nowMs;
        if (smoothHpDisplay < 0.0F) {
            smoothHpDisplay = vHp;
            chipHpTrail = vHp;
        } else {
            smoothHpDisplay = Mth.lerp(Math.min(1.0F, dtHp * 16.0F), smoothHpDisplay, vHp);
            chipHpTrail = Math.max(smoothHpDisplay, chipHpTrail - dtHp * 36.0F);
        }

        Component selfHpTxt = shields > 0
                ? Component.translatable("biohazard.hud.virtual_hp", vHp, vMax, shields)
                : Component.translatable("biohazard.hud.virtual_hp_pure", vHp, vMax);
        int sw = font.width(selfHpTxt);
        int hpBoxW = Math.max(134, sw + 12);
        g.fill(right - hpBoxW, y - 8, right, y + 12, 0xA80B0E14);
        int barX = right - hpBoxW + 6;
        int barY = y - 5;
        int innerW = hpBoxW - 12;
        g.fill(barX, barY, barX + innerW, barY + 3, 0xFF1A202C);
        float trailFrac = Mth.clamp(chipHpTrail / (float) vMax, 0.0F, 1.0F);
        float hpFrac = Mth.clamp(smoothHpDisplay / (float) vMax, 0.0F, 1.0F);
        if (trailFrac > hpFrac) {
            g.fill(barX, barY, barX + Math.round(innerW * trailFrac), barY + 3, 0xFFF5F5F5);
        }
        int hpBarCol = vHp <= 25 ? 0xFFFF4D6D : (shields > 0 ? 0xFF38E8C6 : 0xFF88E8C8);
        g.fill(barX, barY, barX + Math.round(innerW * hpFrac), barY + 3, hpBarCol);
        g.drawString(font, selfHpTxt, right - sw - 6, y, 0xFF88E8C8, true);
        if (shields > 0) {
            int pipCount = Math.min(14, shields);
            int px = right - 9;
            for (int p = 0; p < pipCount; p++) {
                g.fill(px - p * 6, y - 12, px - p * 6 + 4, y - 9, 0xFF38E8C6);
            }
        }
        y -= 24;

        if (held.getItem() instanceof BioGunItem gunItem) {
            BiohazardGunSpec spec = gunItem.spec();
            BioGunClientAnimState.SampledAnim anim = BioGunClientAnimState.sample(player.getUUID());
            Component ammoTxt;
            if (anim.reloading) {
                ammoTxt = Component.translatable("biohazard.hud.reloading", Math.round(anim.reloadProgress * 100));
            } else if (spec.hasInfiniteClip()) {
                ammoTxt = Component.translatable("biohazard.hud.ammo_inf");
            } else {
                ammoTxt = Component.translatable("biohazard.hud.ammo", BioGunItem.getAmmo(held, spec), spec.magSize);
            }
            int aw = font.width(ammoTxt);
            int boxW = Math.max(115, aw + 12);
            g.fill(right - boxW, y - 4, right, y + 12, 0x9C111622);
            if (anim.barrelHeat > 0.05F) {
                g.fill(right - boxW, y + 11, right - boxW + Math.round(boxW * anim.barrelHeat), y + 12,
                        spec.hasChainArc() ? 0xFF38E8C6 : 0xFFFF6B35);
            }
            g.drawString(font, ammoTxt, right - aw - 6, y, anim.reloading ? 0xFFEBCB8B : 0xFFE5E9F0, true);
            y -= 20;
        }

        if (infected && strain != null) {
            int xp = BiohazardClientState.growthXp();
            int rank = InfectedGrowth.level(xp);
            String progress = rank == InfectedGrowth.MAX_LEVEL ? "MAX" : (xp % InfectedGrowth.XP_PER_LEVEL) + "/" + InfectedGrowth.XP_PER_LEVEL;
            Component title = Component.translatable(strain.key() + ".name").append("  Lv." + rank + "  " + progress);
            int left = right - font.width(title) - 14;
            g.fill(left, y - 4, right, y + 12, 0xBC111823);
            g.fill(left, y - 4, left + 2, y + 12, strain.color);
            g.drawString(font, title, left + 8, y, strain.color, true);
            y -= 20;
        }
        if (showRage) {
            int rage = BiohazardClientState.rage();
            Component rageTxt = rage >= 100
                    ? Component.translatable("biohazard.hud.evolved_brute")
                    : Component.translatable("biohazard.hud.rage", rage);
            int rw = font.width(rageTxt);
            g.fill(right - Math.max(115, rw + 12), y - 4, right, y + 12, 0x9C230B10);
            g.drawString(font, rageTxt, right - rw - 6, y, 0xFFFF758F, true);
            y -= 20;
        }

        if (!infected && identity != null) {
            Component name = Component.translatable(identity.nameKey());
            int left = right - font.width(name) - 14;
            g.fill(left, y - 4, right, y + 12, 0xBC111823);
            g.fill(left, y - 4, left + 2, y + 12, 0xFF69DDC5);
            g.drawString(font, name, left + 8, y, 0xFF96EFDC, true);
            y -= 20;
        }
        int pending = BiohazardClientState.pendingOffers();
        if (pending > 0 && BiohazardClientState.currentOffer() != null) {
            Component draftTxt = Component.translatable("biohazard.hud.draft_ready", pending);
            int dw = font.width(draftTxt);
            g.fill(right - dw - 14, y - 4, right, y + 12, 0xC02A220C);
            g.renderOutline(right - dw - 14, y - 4, dw + 14, 16, 0xFFEBCB8B);
            g.drawString(font, draftTxt, right - dw - 7, y, 0xFFFFD166, true);
            y -= 20;
        } else {
            Component chargeTxt = Component.translatable("biohazard.hud.draft_charge", BiohazardClientState.draftCharge());
            int cw = font.width(chargeTxt);
            g.fill(right - cw - 12, y - 4, right, y + 12, 0x800B0E14);
            g.drawString(font, chargeTxt, right - cw - 6, y, 0xFF88C0D0, true);
            y -= 20;
        }

        if (awaken) {
            boolean commandoReady = player.getMainHandItem().getItem() instanceof BioGunItem bg
                    && bg.spec().profile != BiohazardGunSpec.PISTOL;
            boolean selected = io.wifi.starrailexpress.cca.SREAbilityPlayerComponent.KEY.get(player).getSelectedSkill() == 0;
            Component hunterTxt = selected ? Component.translatable(
                    commandoReady ? "biohazard.hud.commando_ready" : "biohazard.hud.hunter_ready",
                    org.agmas.noellesroles.client.NoellesrolesClient.abilityBind.getTranslatedKeyMessage())
                    : Component.translatable("biohazard.hud.switch_awaken",
                    org.agmas.noellesroles.client.NoellesrolesClient.nextAbilityBind.getTranslatedKeyMessage());
            int hw = font.width(hunterTxt);
            int bgCol = commandoReady ? 0xC02B1F0B : 0xC00B2B29;
            int fgCol = commandoReady ? 0xFFFFD166 : 0xFF38E8C6;
            g.fill(right - hw - 14, y - 4, right, y + 12, bgCol);
            g.renderOutline(right - hw - 14, y - 4, hw + 14, 16, fgCol);
            g.drawString(font, hunterTxt, right - hw - 7, y, fgCol, true);
            y -= 20;
        }

        g.pose().popPose();
        return bottom + Mth.floor((y + 16) * scale);
    }

    private static void renderCardBadges(GuiGraphics g, Font font, int w, int h) {
        List<BiohazardCardId> cards = BiohazardClientState.ownedCards();
        if (cards.isEmpty()) return;
        List<BiohazardSynergy> synergies = BiohazardSynergy.activeSynergies(cards);
        int rows = cards.size() + synergies.size();
        float scale = Mth.clamp((h - 112F) / (rows * 16), 0.75F, 1F);
        int capacity = Math.max(1, Mth.floor((h - 112) / (16 * scale)));
        int maxWidth = Mth.floor((w / 2 - 32) / scale) - 14;
        g.pose().pushPose();
        g.pose().translate(8, 62, 0);
        g.pose().scale(scale, scale, 1F);
        for (int i = 0; i < Math.min(rows, capacity); i++) {
            Component label;
            int color;
            boolean synergy = i < synergies.size();
            if (i == capacity - 1 && rows > capacity) {
                label = Component.literal("+" + (rows - i));
                color = 0xFFD8DEE9;
                synergy = false;
            } else if (synergy) {
                BiohazardSynergy s = synergies.get(i);
                label = Component.translatable("biohazard.hud.synergy_badge", Component.translatable(s.nameKey()));
                color = s.color;
            } else {
                BiohazardCardId card = cards.get(rows - 1 - i);
                label = Component.translatable(card.nameKey());
                color = card.badgeColor;
            }
            int y = i * 16;
            int width = Math.min(maxWidth, font.width(label)) + 14;
            g.fill(0, y, width, y + 14, synergy ? 0xB8182230 : 0x8810141C);
            if (synergy) g.renderOutline(0, y, width, 14, color);
            g.drawString(font, font.plainSubstrByWidth(label.getString(), maxWidth), 7, y + 3, color, true);
        }
        g.pose().popPose();
    }

    private static void renderTacticalFeed(GuiGraphics g, Font font, int w, int bottom) {
        List<BiohazardClientState.EventFeedEntry> entries = BiohazardClientState.eventFeed();
        if (entries.isEmpty()) return;
        long now = System.currentTimeMillis();
        int y = 62;
        int right = w - 8;
        for (int i = entries.size() - 1; i >= 0 && y + 13 <= bottom; i--) {
            BiohazardClientState.EventFeedEntry e = entries.get(i);
            long age = now - e.spawnMs();
            if (age < 0L || age >= 5500L) continue;
            float slide = Mth.clamp(age / 160.0F, 0.0F, 1.0F);
            float fade = age > 4700L ? Mth.clamp((5500L - age) / 800.0F, 0.0F, 1.0F) : 1.0F;
            int xOff = Math.round((1.0F - slide) * 36.0F);
            int accent;
            Component msg;
            switch (e.kind()) {
                case BiohazardPayloads.BioTacticalCueS2CPayload.KIND_FEED_INFECT -> {
                    accent = 0xFFFF595E;
                    msg = Component.translatable("biohazard.feed.infect", e.actor(), e.target());
                }
                case BiohazardPayloads.BioTacticalCueS2CPayload.KIND_FEED_GUN_KO -> {
                    accent = 0xFFFFD166;
                    msg = Component.translatable("biohazard.feed.ko", e.actor(), e.target());
                }
                case BiohazardPayloads.BioTacticalCueS2CPayload.KIND_FEED_EXEC -> {
                    accent = 0xFFFF4D6D;
                    msg = Component.translatable(e.value() == 1 ? "biohazard.feed.melee_down" : "biohazard.feed.exec",
                            e.actor(), e.target());
                }
                case BiohazardPayloads.BioTacticalCueS2CPayload.KIND_FEED_AWAKEN -> {
                    accent = e.value() == 1 ? 0xFFFFD166 : 0xFF38E8C6;
                    msg = Component.translatable(
                            e.value() == 1 ? "biohazard.feed.commando" : "biohazard.feed.hunter", e.actor());
                }
                case BiohazardPayloads.BioTacticalCueS2CPayload.KIND_FEED_EVOLVE -> {
                    accent = 0xFFD946EF;
                    msg = Component.translatable("biohazard.feed.evolve", e.actor());
                }
                case BiohazardPayloads.BioTacticalCueS2CPayload.KIND_FEED_OBJECTIVE -> {
                    if (e.value() == 1) {
                        accent = 0xFF66E3FF;
                        msg = Component.translatable("biohazard.feed.airdrop", e.actor(),
                                Component.translatable("item.noellesroles." + e.target()));
                    } else {
                        accent = 0xFFFF5E7E;
                        msg = Component.translatable("biohazard.feed.spore", e.actor());
                    }
                }
                default -> { continue; }
            }
            String text = font.plainSubstrByWidth(msg.getString(), w / 2 - 30);
            int tw = font.width(text);
            int alphaText = Math.max(20, Math.round(255 * fade));
            int alphaBg = Math.max(16, Math.round(168 * fade));
            int bx0 = right - tw - 14 + xOff;
            g.fill(bx0, y, right + xOff, y + 13, (alphaBg << 24) | 0x0B0E14);
            g.fill(bx0, y, bx0 + 2, y + 13, (alphaText << 24) | (accent & 0xFFFFFF));
            g.drawString(font, text, bx0 + 6, y + 2, (alphaText << 24) | (accent & 0xFFFFFF), true);
            y += 15;
        }
    }

    private static void renderObjectiveCompass(GuiGraphics g, Font font, Player player, int w, int h) {
        List<BiohazardPayloads.ZoneEntry> zones = BiohazardClientState.zoneMarkers();
        if (player.isSpectator() || h < 150) return;
        SREGameWorldComponent gwc = SREGameWorldComponent.KEY.get(player.level());
        boolean infected = gwc.isRole(player, BiohazardRoles.BIO_INFECTED)
                || gwc.isRole(player, BiohazardRoles.BIO_TERMINATOR);

        // 只提示最近的可领取目标。方位相对相机，距离按服务端的玩家脚底坐标计算。
        BiohazardPayloads.ZoneEntry nearest = null;
        double best = Double.POSITIVE_INFINITY;
        for (BiohazardPayloads.ZoneEntry z : zones) {
            boolean relevant = infected
                    ? z.kind() == BiohazardPayloads.ZoneEntry.KIND_SPORE
                    : (z.kind() == BiohazardPayloads.ZoneEntry.KIND_AIRDROP
                    || z.kind() == BiohazardPayloads.ZoneEntry.KIND_SUPPLY_CACHE);
            if (!relevant) continue;
            double distance = player.distanceToSqr(z.x(), z.y(), z.z());
            if (distance <= z.radius() * z.radius() || distance >= best) continue;
            nearest = z;
            best = distance;
        }
        var contact = infected ? BiohazardClientState.nearestHuman() : null;
        if (contact != null) {
            var entity = player.level().getEntity(contact.entityId());
            // 只判断追踪和距离，不把转身、遮挡或隐身当成超距。
            if (entity instanceof Player human) {
                if (BiohazardClient.hiddenFromInstinct(human) || !human.isAlive() || human.isSpectator()
                        || human.shouldRenderAtSqrDistance(player.distanceToSqr(human))) contact = null;
            } else if (entity != null || contact.pos().closerToCenterThan(player.position(), 16)) {
                contact = null;
            }
        }
        if (contact != null) {
            var pos = contact.pos();
            drawCompassMarker(g, font, w, nearest == null ? 0 : -1,
                    pos.getX() + 0.5D - player.getX(), pos.getY() - player.getY(), pos.getZ() + 0.5D - player.getZ(),
                    contact.awakened() ? BiohazardClient.HERO_COLOR : BiohazardClient.CIVILIAN_COLOR,
                    contact.awakened() ? "biohazard.zone.hero" : "biohazard.zone.civilian");
        }
        if (nearest == null) return;
        boolean airdrop = nearest.kind() == BiohazardPayloads.ZoneEntry.KIND_AIRDROP;
        drawCompassMarker(g, font, w, contact == null ? 0 : 1,
                nearest.x() - player.getX(), nearest.y() - player.getY(), nearest.z() - player.getZ(),
                airdrop ? 0xFF66E3FF : infected ? 0xFFFF5E7E : 0xFFFFD166,
                airdrop ? "biohazard.zone.airdrop" : infected ? "biohazard.zone.spore" : "biohazard.zone.supply");
    }

    private static void drawCompassMarker(GuiGraphics g, Font font, int w, int side,
            double dx, double dy, double dz, int col, String key) {
        float yaw = Minecraft.getInstance().gameRenderer.getMainCamera().getYRot();
        float angle = Mth.wrapDegrees((float) Math.toDegrees(Math.atan2(-dx, dz)) - yaw);
        boolean vertical = dx * dx + dz * dz < 0.25D;
        var label = Component.translatable(key, Math.round(Math.sqrt(dx * dx + dy * dy + dz * dz)));
        if (Math.abs(dy) >= 1.8D) label.append((dy > 0 ? "  ↑" : "  ↓") + Math.round(Math.abs(dy)) + "m");
        int maxWidth = (side == 0 ? w : w / 2) - 10;
        String text = font.plainSubstrByWidth(label.getString(), maxWidth - 24);
        int width = font.width(text) + 24;
        int x = side == 0 ? (w - width) / 2 : side < 0 ? w / 2 - width - 2 : w / 2 + 2;
        int y = BiohazardClientState.crisisType() == 0 ? 28 : 44;
        g.fill(x, y, x + width, y + 14, 0xBB0B1018);
        g.fill(x, y + 13, x + width, y + 14, (col & 0xFFFFFF) | 0x66000000);
        g.drawString(font, text, x + 18, y + 3, col, true);
        // 旋转箭头只表达水平转向，楼层差单独标注；正上/下方不再给出任意转向。
        if (vertical) {
            g.drawCenteredString(font, "◆", x + 9, y + 3, col);
            return;
        }
        g.pose().pushPose();
        g.pose().translate(x + 9, y + 7, 0);
        g.pose().mulPose(Axis.ZP.rotationDegrees(angle));
        g.fill(-1, -4, 1, 4, col);
        for (int i = 1; i <= 3; i++) {
            g.fill(-i - 1, -4 + i, -i, -2 + i, col);
            g.fill(i, -4 + i, i + 1, -2 + i, col);
        }
        g.pose().popPose();
    }

    private static void renderSniperScopeOverlay(
            GuiGraphics g, Font font, Player player, ItemStack stack, BiohazardGunSpec spec, float ads, int w, int h) {
        drawScope(g, font, w, h, BioGunItem.getAmmo(stack, spec), spec.magSize);
    }

    public static void drawScope(GuiGraphics g, Font font, int w, int h, int ammo, int capacity) {
        int cx = w / 2;
        int cy = h / 2;
        int rad = Math.max(84, Math.min(w, h) * 38 / 100);
        int black = 0xFA05070A;

        // 用阶梯圆形遮罩构造干净无材质依赖的狙击镜片视窗
        g.fill(0, 0, w, Math.max(0, cy - rad), black);
        g.fill(0, Math.min(h, cy + rad), w, h, black);
        for (int dy = -rad; dy < rad; dy++) {
            int halfChord = (int) Math.round(Math.sqrt(Math.max(0.0D, (double) rad * rad - (double) dy * dy)));
            int y = cy + dy;
            if (y < 0 || y >= h) continue;
            if (cx - halfChord > 0) g.fill(0, y, cx - halfChord, y + 1, black);
            if (cx + halfChord < w) g.fill(cx + halfChord, y, w, y + 1, black);
        }

        // 精密密位十字分划线与中心亮青准星点
        g.fill(cx - rad, cy, cx + rad, cy + 1, 0xC0121820);
        g.fill(cx, cy - rad, cx + 1, cy + rad, 0xC0121820);
        g.fill(cx - rad, cy, cx - 22, cy + 1, 0xFF05070A);
        g.fill(cx + 22, cy, cx + rad, cy + 1, 0xFF05070A);
        g.fill(cx, cy + 20, cx + 1, cy + rad, 0xFF05070A);
        for (int k = 1; k <= 4; k++) {
            int off = k * 14;
            int tickH = k % 2 == 0 ? 4 : 2;
            g.fill(cx - off, cy - tickH, cx - off + 1, cy + tickH + 1, 0xCC0A0E14);
            g.fill(cx + off, cy - tickH, cx + off + 1, cy + tickH + 1, 0xCC0A0E14);
            g.fill(cx - tickH, cy + off, cx + tickH + 1, cy + off + 1, 0xCC0A0E14);
        }
        g.fill(cx - 1, cy - 1, cx + 2, cy + 2, 0xFF38E8C6);

        String info = "2.6x  |  " + ammo + "/" + capacity;
        g.drawCenteredString(font, info, cx, cy + rad - 16, 0xAA88E8C8);
    }
}
