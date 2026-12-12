package org.agmas.noellesroles.game.modes.biohazard.client;

import io.wifi.starrailexpress.cca.SREArmorPlayerComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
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
    private BiohazardHudRenderer() {}

    public static void render(GuiGraphics g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        int w = mc.getWindow().getGuiScaledWidth();
        int h = mc.getWindow().getGuiScaledHeight();

        BiohazardIntroClient.render(g, w, h);

        if (!BiohazardClientState.isActive() || mc.player == null || mc.options.hideGui) {
            return;
        }
        Font font = mc.font;

        renderTopStatusBar(g, font, w);
        renderCrosshairAndHitmarker(g, font, mc.player, w, h);
        renderBottomRightPanels(g, font, mc.player, w, h);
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
        int cx = w / 2;
        int cy = h / 2;
        long now = System.currentTimeMillis();

        ItemStack held = player.getMainHandItem();
        if (held.getItem() instanceof BioGunItem gunItem) {
            BiohazardGunSpec spec = gunItem.spec();
            BioGunClientAnimState.SampledAnim anim = BioGunClientAnimState.sample(player.getUUID());
            float speedFactor = (float) Math.min(1.0D, player.getDeltaMovement().horizontalDistance() * 6.0D);
            float braceMult = 1.0F - anim.braceProgress * 0.35F;
            int gap = Math.round((4 + spec.spread * 95.0F + anim.spreadBloom * 8.0F + speedFactor * 4.0F) * braceMult);
            int len = 5;
            int col = anim.reloading ? 0xFFEBCB8B : (anim.braceProgress > 0.5F ? 0xFF88E8C8 : 0xFFE5E9F0);

            g.fill(cx - gap - len, cy, cx - gap, cy + 1, col);
            g.fill(cx + gap + 1, cy, cx + gap + 1 + len, cy + 1, col);
            g.fill(cx, cy - gap - len, cx + 1, cy - gap, col);
            g.fill(cx, cy + gap + 1, cx + 1, cy + gap + 1 + len, col);

            boolean railReady = BiohazardClientState.ownedCards().contains(BiohazardCardId.H_RAILGUN_CAPACITOR)
                    && (now - BiohazardClientState.lastLocalFireClientMs() >= 1200L);
            g.fill(cx, cy, cx + 1, cy + 1, railReady ? 0xFF00E5FF : 0xFF4ECDC4);
        }

        long hitAge = now - BiohazardClientState.lastHitMarkerMs();
        if (hitAge >= 0L && hitAge < 190L) {
            byte flags = BiohazardClientState.lastHitFlags();
            boolean hs = (flags & BiohazardPayloads.BioHitFeedbackS2CPayload.FLAG_HEADSHOT) != 0;
            boolean kill = (flags & BiohazardPayloads.BioHitFeedbackS2CPayload.FLAG_KILL) != 0;
            boolean sb = (flags & BiohazardPayloads.BioHitFeedbackS2CPayload.FLAG_SHIELD_BREAK) != 0;
            int color = kill ? 0xFFFF3B3B : (hs ? 0xFFFFD166 : (sb ? 0xFF38E8C6 : 0xFFFFFFFF));
            int reach = hs || kill ? 8 : 6;
            for (int d = 3; d <= reach; d++) {
                g.fill(cx - d, cy - d, cx - d + 1, cy - d + 1, color);
                g.fill(cx + d, cy - d, cx + d + 1, cy - d + 1, color);
                g.fill(cx - d, cy + d, cx - d + 1, cy + d + 1, color);
                g.fill(cx + d, cy + d, cx + d + 1, cy + d + 1, color);
            }
        }

        if (now < BiohazardClientState.targetBarExpireMs()) {
            int bw = 110;
            int bx = cx - bw / 2;
            int by = cy + 20;
            g.fill(bx - 1, by - 1, bx + bw + 1, by + 11, 0xA010141C);
            float frac = Math.max(0.0F, Math.min(1.0F,
                    (float) BiohazardClientState.targetHp() / (float) BiohazardClientState.targetMaxHp()));
            g.fill(bx, by, bx + Math.round(bw * frac), by + 4, 0xFFFF595E);
            String label = BiohazardClientState.targetName() + " [" + BiohazardClientState.targetHp()
                    + " | " + BiohazardClientState.targetShields() + "S]";
            g.drawCenteredString(font, label, cx, by + 5, 0xFFE5E9F0);
        }
    }

    private static void renderBottomRightPanels(GuiGraphics g, Font font, Player player, int w, int h) {
        int right = w - 10;
        int y = h - 22;

        int vHp = DreamHealthComponent.KEY.get(player).currentHealth();
        int vMax = Math.max(20, DreamHealthComponent.KEY.get(player).effectiveMaxHealth());
        int shields = SREArmorPlayerComponent.KEY.get(player).getAllArmorCount();
        Component selfHpTxt = Component.translatable("biohazard.hud.virtual_hp", vHp, vMax, shields);
        int sw = font.width(selfHpTxt);
        g.fill(right - Math.max(120, sw + 12), y - 4, right, y + 12, 0x9C0B0E14);
        g.drawString(font, selfHpTxt, right - sw - 6, y, 0xFF88E8C8, true);
        y -= 20;

        ItemStack held = player.getMainHandItem();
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

        SREGameWorldComponent gwc = SREGameWorldComponent.KEY.get(player.level());
        boolean infected = gwc.isRole(player, BiohazardRoles.BIO_INFECTED) || gwc.isRole(player, BiohazardRoles.BIO_TERMINATOR);
        if (infected && gwc.isRole(player, BiohazardRoles.BIO_INFECTED)) {
            int rage = BiohazardClientState.rage();
            Component rageTxt = rage >= 100
                    ? Component.translatable("biohazard.hud.evolved_brute")
                    : Component.translatable("biohazard.hud.rage", rage);
            int rw = font.width(rageTxt);
            g.fill(right - Math.max(115, rw + 12), y - 4, right, y + 12, 0x9C230B10);
            g.drawString(font, rageTxt, right - rw - 6, y, 0xFFFF758F, true);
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

        if (BiohazardClientState.canAwakenHunter()) {
            boolean commandoReady = player.getMainHandItem().getItem() instanceof BioGunItem bg
                    && bg.spec() != BiohazardGunSpec.PISTOL;
            Component hunterTxt = Component.translatable(
                    commandoReady ? "biohazard.hud.commando_ready" : "biohazard.hud.hunter_ready");
            int hw = font.width(hunterTxt);
            int bgCol = commandoReady ? 0xC02B1F0B : 0xC00B2B29;
            int fgCol = commandoReady ? 0xFFFFD166 : 0xFF38E8C6;
            g.fill(right - hw - 14, y - 4, right, y + 12, bgCol);
            g.renderOutline(right - hw - 14, y - 4, hw + 14, 16, fgCol);
            g.drawString(font, hunterTxt, right - hw - 7, y, fgCol, true);
            y -= 20;
        }

        List<BiohazardCardId> cards = BiohazardClientState.ownedCards();
        if (!cards.isEmpty()) {
            for (int i = cards.size() - 1; i >= 0; i--) {
                BiohazardCardId c = cards.get(i);
                Component cName = Component.translatable(c.nameKey());
                int cw = font.width(cName);
                g.fill(right - cw - 12, y - 3, right, y + 11, 0x8810141C);
                g.drawString(font, cName, right - cw - 6, y, c.badgeColor, true);
                y -= 15;
            }
            List<BiohazardSynergy> synergies = BiohazardSynergy.activeSynergies(cards);
            for (int i = synergies.size() - 1; i >= 0; i--) {
                BiohazardSynergy s = synergies.get(i);
                Component sName = Component.translatable("biohazard.hud.synergy_badge", Component.translatable(s.nameKey()));
                int sw2 = font.width(sName);
                g.fill(right - sw2 - 14, y - 3, right, y + 11, 0xB8182230);
                g.renderOutline(right - sw2 - 14, y - 3, sw2 + 14, 14, s.color);
                g.drawString(font, sName, right - sw2 - 7, y, s.color, true);
                y -= 16;
            }
        }
    }
}
