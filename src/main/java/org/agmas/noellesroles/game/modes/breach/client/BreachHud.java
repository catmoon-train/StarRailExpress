package org.agmas.noellesroles.game.modes.breach.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import org.agmas.noellesroles.game.modes.breach.Arsenal;
import org.agmas.noellesroles.game.modes.breach.BreachMovement;
import org.agmas.noellesroles.game.modes.breach.BreachNet.Phase;
import java.util.ArrayDeque;
import static org.agmas.noellesroles.game.modes.breach.client.BreachClient.*;

final class BreachHud {
    private static final int MINT = 0xff65ffdc, RED = 0xffff697c, GOLD = 0xffffce72, DARK = 0xda0c1826;
    private static final int ICE = 0xff8ddaff, MUTED = 0xff92a4b4;
    private static final Arsenal[] GUNS = Arsenal.values();
    private static final org.agmas.noellesroles.game.modes.breach.BreachNet.Agent[] AGENTS =
            org.agmas.noellesroles.game.modes.breach.BreachNet.Agent.values();
    private static float gap = 2;
    private static long frame;
    private record Entry(String label, int color, int expires) {}
    private static final ArrayDeque<Entry> feed = new ArrayDeque<>();
    private static int ticks;
    private static boolean wasLocal;
    static int kick, hit, hurt, damage;
    static boolean head, broken;
    static void reset() {
        feed.clear();
        ticks = 0;
        wasLocal = false;
        clearLocal();
        BreachAfterimage.reset();
    }
    private static void clearLocal() {
        BreachFeedback.reset();
        kick = hit = damage = 0;
        head = broken = false;
        gap = 2;
        frame = 0;
    }
    static void tick() {
        ticks++;
        BreachAfterimage.tick();
        boolean local = BreachFeedback.local();
        if (!local && (wasLocal || kick > 0 || hit > 0 || hurt > 0)) clearLocal();
        wasLocal = local;
        if (kick > 0) kick--;
        if (hit > 0) hit--;
        if (hurt > 0) hurt--;
        while (!feed.isEmpty() && ticks >= feed.getLast().expires) feed.removeLast();
    }
    static void death(CompoundTag tag) {
        var player = Minecraft.getInstance().player;
        if (player != null && tag.hasUUID("victim") && player.getUUID().equals(tag.getUUID("victim"))) clearLocal();
        BreachAfterimage.spawn(tag);
    }
    static void kill(CompoundTag tag, boolean self) {
        death(tag);
        int weapon = tag.getInt("gun");
        String name = Component.translatable("item.noellesroles." + (weapon < 0 ? "breach_blade" : Arsenal.values()[weapon].model().itemId)).getString();
        String text = tag.getString("killer") + "  / " + name + (tag.getBoolean("head") ? " * " : " / ") + tag.getString("target");
        feed.addFirst(new Entry(text, self ? MINT : -1, ticks+85));
        if (feed.size() > 4) feed.removeLast();
        if (self) BreachFeedback.award(tag);
    }
    static void alert(String key, int color) {
        feed.addFirst(new Entry(tr(key), color, ticks + 55));
        if (feed.size() > 4) feed.removeLast();
    }
    private static void drawBlind(GuiGraphics g, int w, int h) {
        int blind = state.getInt("blind");
        if (blind <= 0 || !BreachFeedback.local()) return;
        float a = Math.min(1f, blind / 7f) * .62f;
        int c = ((int)(a * 255) << 24) | 0x060b13;
        int band = Math.max(40, h / 6);
        g.fillGradient(0, 0, w, band, c, 0);
        g.fillGradient(0, h - band, w, h, 0, c);
        g.fillGradient(0, 0, w / 4, h, c, 0);
        g.fillGradient(w - w / 4, 0, w, h, 0, c);
    }
    private static void drawControlChips(GuiGraphics g, int x, int y) {
        int[] ticks = {state.getInt("slowTicks"), state.getInt("stun"), state.getInt("blind"), state.getInt("silenced")};
        String[] keys = {"control.slow", "control.stun", "control.blind", "silence"};
        int[] colors = {0xff8ddaff, 0xffffce72, 0xffbd8bff, 0xffff697c};
        var font = Minecraft.getInstance().font;
        String[] labels = new String[4];
        int total = 0;
        for (int i = 0; i < 4; i++) if (ticks[i] > 0) {
            labels[i] = tr(keys[i]) + "  " + ((ticks[i] + 19) / 20) + "s";
            total += font.width(labels[i]) + 12;
        }
        if (total <= 0) return;
        int px = x - total / 2;
        for (int i = 0; i < 4; i++) if (labels[i] != null) {
            int w = font.width(labels[i]) + 10;
            g.fill(px, y - 5, px + w, y + 7, 0xd20a1826);
            g.fill(px, y - 5, px + 2, y + 7, colors[i]);
            g.drawString(font, labels[i], px + 6, y - 2, 0xffeefcff);
            px += w + 2;
        }
    }
    private static String tr(String key) { return Component.translatable("breach." + key).getString(); }
    static void draw(GuiGraphics g) {
        var mc = Minecraft.getInstance();
        if (mc.player == null || mc.options.hideGui || mc.screen instanceof BuyScreen || mc.screen instanceof TacticalMapScreen
                || mc.screen instanceof SmokeMapScreen) return;
        if (phase() == Phase.DRAFT) return;
        int w = g.guiWidth(), h = g.guiHeight(), x = w/2, y = h/2;
        var f = mc.font;
        int gunId = state.getInt("gun");
        boolean gunner = org.agmas.noellesroles.vehicle.client.TankSight.gunner() != null;
        boolean scoped = !gunner && sniperScopeVisible();
        if (scoped) {
            g.pose().pushPose();
            g.pose().translate(w*.5f-x-.5f,h*.5f-y-.5f,0);
            org.agmas.noellesroles.game.modes.biohazard.client.BiohazardHudRenderer.drawScope(
                    g, f, w, h, BreachRecoil.ammo(), GUNS[gunId].capacity);
            g.pose().popPose();
        }
        BreachFeedback.vignette(g);
        drawBlind(g, w, h);
        int sec = (state.getInt("time") + 19)/20;
        boolean attack = state.getBoolean("attack"), armed = phase() == Phase.ARMED;
        int color = armed || sec <= 10 ? RED : -1;
        int mapSize = Math.min(98, Math.min(w/5, h/3));
        int space = x-mapSize-66;
        for (int side=0;side<2;side++) {
            int sign = side==0 ? -1 : 1, tint = side==0 ? MINT : RED;
            int cx = x + sign*36;
            g.fillGradient(cx-12,4,cx+12,23,side==0?0xe31b615d:0xe3893047,DARK);
            g.fill(cx-12,4,cx+12,5,tint);
            label(g,""+state.getInt(side==0?"us":"them"),cx,14,1.35f,-1);
            int[] agents = state.getIntArray(side==0?"friends":"enemies");
            int step = Math.min(18,space/Math.max(1,agents.length));
            if (step < 10) {
                int alive = 0;
                for (var id : agents) if (id >= 0) alive++;
                label(g,alive+"/"+agents.length,x+sign*65,14,1,tint);
                continue;
            }
            for (int i=0;i<agents.length;i++) {
                int id = agents[i], px = x + sign*(51+step*i+step/2);
                g.fill(px-step/2,5,px+step/2-1,22,DARK);
                BreachIcons.agent(g, id<0 ? ~id : id, px,13,step-3,id<0 ? 0xff536172 : AGENTS[id].color);
                g.fill(px-step/2,21,px+step/2-1,22,id<0 ? 0xff435063 : tint);
            }
        }
        g.fillGradient(x-23,4,x+23,23,0xf005101d,DARK);
        label(g,sec/60 + ":" + (sec%60 < 10 ? "0" : "") + sec%60,x,14,1.32f,color);
        String round = state.getBoolean("overtime") ? tr("overtime") : "R"+state.getInt("round")+" / "+state.getInt("target");
        String phaseLabel = round+"   "+tr(attack ? "attack" : "defend")+"  ·  "+tr("phase."+phase().ordinal());
        int half = Math.min(x-mapSize-12, f.width(phaseLabel)/2+7);
        g.fill(x-half,24,x+half,36,DARK);
        label(g,phaseLabel,x,30,Math.min(.92f,(2*half-4f)/f.width(phaseLabel)),armed?RED:-1);
        if (phase() == Phase.END) {
            boolean won = state.getBoolean("won");
            g.fill(x-73,40,x+73,59,DARK);
            g.drawCenteredString(f, tr(won ? "win" : "loss")+"  /  "+tr(state.getString("result")),x,46,won ? MINT : RED);
        }
        if (phase() != Phase.END) drawControlChips(g, x, 48);
        drawMap(g,mapSize,false);
        int row = phase()==Phase.END ? 62 : 39;
        for (var e : feed) {
            String line = f.plainSubstrByWidth(e.label, w/3);
            g.fill(w-f.width(line)-12,row,w-3,row+13,DARK);
            g.drawString(f,line,w-f.width(line)-7,row+3,e.color);
            row += 15;
        }
        if (state.getInt("hp") == 0) { g.drawCenteredString(f,tr("out"),x,h-48,RED); return; }
        boolean watching = state.contains("watch");
        drawLoadout(g, w, h, gunId);
        if (state.contains("prepareToken")) {
            int slot = state.getInt("prepareSlot"), left = state.getInt("prepareLeft");
            var skill = AGENTS[state.getInt("agent")].skills.get(slot);
            var name = Component.translatable(skill.key);
            var action = left > 0 ? Component.translatable("breach.skill.prepare", name)
                    : Component.translatable("breach.skill.confirm", name, mc.options.keyUse.getTranslatedKeyMessage(), key(slot));
            int tint = SkillPreview.invalid ? RED : left > 0 ? GOLD : MINT;
            g.renderOutline(x - 4, y - 4, 9, 9, tint);
            g.fill(x, y, x+1, y+1, -1);
            int halfWidth = Math.min(w/2-5, f.width(action)/2+7);
            g.fill(x-halfWidth,y+17,x+halfWidth,y+32,DARK);
            label(g, action.getString(), x, y+24, Math.min(.9f, (2*halfWidth-6f)/Math.max(1,f.width(action))), tint);
            g.fill(x-halfWidth,y+31,x+halfWidth-2*halfWidth*left/Math.max(1,skill.prepareTicks()),y+32,tint);
        } else if (!gunner && !SmokeAim.active() && state.getInt("casting") == 0) reticle(g, gunId < 0 ? null : GUNS[gunId], scoped);
        if (watching) {
            label(g,Component.translatable("breach.watching",state.getString("watchName")).getString(),x,h-64,1,ICE);
            return;
        }
        BreachFeedback.medal(g, x, y);
        String hint = "";
        if (phase() == Phase.BUY) hint = "["+key(3)+"] " + tr("shop") + (state.getBoolean("carrier") ? "  /  "+tr("has_core") : "");
        else if (state.getBoolean("carrier")) hint = state.getInt("site") > 0
                ? Component.translatable("breach.plant", key(5)).getString() : Component.translatable("breach.carry",key(4)).getString();
        else if (phase() == Phase.LIVE && attack && state.contains("x")) hint = tr("pickup_core");
        else if (armed && !attack && state.getBoolean("near")) hint = Component.translatable("breach.disarm",key(5)).getString();
        if (state.contains("swapId")) hint = Component.translatable("breach.swap",key(4),weapon(state.getInt("swapGun"))).getString();
        if (SmokeAim.active()) SmokeAim.hud(g,x,y);
        else if (phase()!=Phase.END && !state.contains("prepareToken") && !hint.isEmpty()) {
            int hy = state.getInt("progress")>0 || state.contains("swapId") ? y+21 : 48;
            int pad = f.width(hint)/2+6;
            g.fill(x-pad,hy-7,x+pad,hy+7,DARK);
            label(g,hint,x,hy,1,GOLD);
        }
        if (state.getInt("progress") > 0) {
            g.fill(x-40,y+30,x+40,y+34,DARK);
            int duration = armed ? org.agmas.noellesroles.game.modes.breach.BreachNet.DEFUSE_TICKS
                    : org.agmas.noellesroles.game.modes.breach.BreachNet.PLANT_TICKS;
            g.fill(x-40,y+30,x-40+state.getInt("progress")*80/duration,y+34,MINT);
            if (armed) g.fill(x,y+30,x+1,y+34,GOLD);
        }
    }
    private static String weapon(int id) {
        return Component.translatable("item.noellesroles." + (id<0?"breach_blade":GUNS[id].model().itemId)).getString();
    }
    private static void label(GuiGraphics g, String text, int x, int y, float scale, int tint) {
        g.pose().pushPose();
        g.pose().translate(x,y,0);
        g.pose().scale(scale,scale,1);
        g.drawCenteredString(Minecraft.getInstance().font,text,0,-4,tint);
        g.pose().popPose();
    }

    private static void hudCard(GuiGraphics g, int x, int y, int w, int h, int accent) {
        g.fillGradient(x + 1, y, x + w - 1, y + h, 0xdc122b3d, 0xf507131f);
        g.fill(x, y + 1, x + w, y + h - 1, 0xf5091725);
        g.fill(x + 1, y, x + w - 1, y + 2, accent);
        g.fill(x + 1, y + h - 1, x + w - 1, y + h, 0x66547b95);
    }
    private static void drawLoadout(GuiGraphics g, int w, int h, int gun) {
        var f = Minecraft.getInstance().font;
        int hp = state.getInt("hp"), armor = state.getInt("armor"), id = state.getInt("agent");
        var agent = AGENTS[id];
        int tint = hp < 30 ? RED : MINT;
        float scale = Math.min(1.12f, w / 414f);
        int offset = Math.min(209, (int)(w / scale / 2) - 6);
        g.pose().pushPose();
        g.pose().translate(w / 2f, h - 6, 0);
        g.pose().scale(scale, scale, 1);
        int left = -offset, right = offset;
        // 左：角色、生命、护甲与金币。
        hudCard(g, left, -44, 112, 44, agent.color);
        g.fill(left + 1, -40, left + 3, -4, agent.color);
        BreachIcons.agent(g, id, left + 15, -27, 20, agent.color);
        label(g, "" + hp, left + 44, -26, 1.9f, tint);
        BreachIcons.icon(g, org.agmas.noellesroles.game.modes.breach.SkillStock.Skill.FORTIFY, left + 75, -29, 13, ICE);
        label(g, "" + armor, left + 95, -26, 1.16f, ICE);
        g.fill(left + 8, -16, left + 106, -13, 0xff253c50);
        int hpWidth = Math.max(2, Math.min(98, hp * 98 / 100));
        g.fill(left + 8, -16, left + 8 + hpWidth, -13, tint);
        if (armor > 0) g.fill(left + 8, -16, left + 8 + Math.min(98, armor * 2), -13, (ICE & 0x00ffffff) | 0x55000000);
        label(g, tr("agent." + id), left + 29, -4, .86f, agent.color);
        String cash = "$ " + state.getInt("cash");
        g.drawString(f, cash, left + 102 - f.width(cash), -9, GOLD);

        // 中：主/副技能卡，键帽、名称和充能格同位排版。
        int[] charges = state.getIntArray("charges");
        int[] cooldowns = state.getIntArray("cooldowns");
        int silence = state.getInt("silenced"), refill = state.getInt("smokeRefill");
        for (int i = 0; i < charges.length; i++) {
            int sx = (i - 1) * 56;
            var skill = agent.skills.get(i);
            int cd = i < cooldowns.length ? cooldowns[i] : 0;
            boolean selected = state.contains("prepareToken") && state.getInt("prepareSlot") == i;
            int c = silence > 0 ? RED : selected ? GOLD : cd > 0 || charges[i] == 0 ? MUTED : i == 0 ? agent.color : MINT;
            hudCard(g, sx - 26, -44, 52, 44, charges[i] > 0 ? c : 0xff3a5064);
            if (charges[i] > 0) g.fillGradient(sx - 25, -43, sx + 25, -4, 0x55ffffff & c, 0x00000000);
            BreachIcons.icon(g, skill, sx - 13, -37, 17, c);
            String keyText = key(i);
            int kw = f.width(keyText) + 5;
            g.fill(sx + 23 - kw, -40, sx + 23, -32, 0xff0a1725);
            g.drawString(f, keyText, sx + 25 - kw, -39, c);
            String text = Component.translatable(skill.key).getString();
            if (cd > 0) {
                int tenths = (cd + 1) / 2;
                text = tenths / 10 + "." + tenths % 10 + "s";
                g.fill(sx-24, -44, sx-24 + 48*(skill.cooldownTicks()-cd)/skill.cooldownTicks(), -42, ICE);
            }
            label(g, text, sx, -17, Math.min(.86f, 45f / Math.max(1, f.width(text))), charges[i] > 0 ? -1 : MUTED);
            for (int n = 0; n < skill.limit; n++) {
                int from = sx - 22 + n * 44 / skill.limit;
                int to = from + 44 / skill.limit - 2;
                g.fill(from, -7, to, -5, n < charges[i] ? c : 0xff344b61);
            }
            if (i == 0 && refill > 0) {
                int duration = org.agmas.noellesroles.game.modes.breach.SkillStock.REFILL_TICKS;
                g.fill(sx - 24, -47, sx + 24, -45, 0xff294255);
                g.fill(sx - 24, -47, sx - 24 + 48 * (duration - refill) / duration, -45, MINT);
                label(g, "+1  " + ((refill + 19) / 20) + "s", sx, -53, .8f, MINT);
            }
        }
        String status = silence > 0 ? "silenced" : state.getInt("guard") > 0 ? "guard" : state.getInt("concealed") > 0 ? "concealed" : "field";
        int seconds = (state.getInt(status) + 19) / 20;
        if (seconds > 0) label(g, tr(silence > 0 ? "silence" : status) + "  " + seconds + "s", 25, -53, .9f, silence > 0 ? RED : MINT);

        // 右：武器槽、当前弹量与换弹/拔枪进度。
        hudCard(g, right - 112, -44, 112, 44, MINT);
        g.fill(right - 3, -40, right - 1, -4, MINT);
        for (int i = 0; i < 3; i++) {
            int slot = i == 2 ? -1 : state.getInt(i == 0 ? "primary" : "secondary");
            if (i != 2 && slot < 0) continue;
            int py = -50 - 13 * (2 - i);
            boolean selected = state.getInt("slot") == i;
            g.fill(right - 88, py - 6, right - 3, py + 5, selected ? 0xee23495d : 0xb6112436);
            if (selected) g.fill(right - 88, py - 6, right - 86, py + 5, MINT);
            g.drawString(f, "" + (i + 1), right - 83, py - 4, selected ? MINT : MUTED);
            String name = f.plainSubstrByWidth(weapon(slot), 64);
            g.drawString(f, name, right - 7 - f.width(name), py - 4, selected ? -1 : MUTED);
        }
        if (gun >= 0) {
            int ammo = BreachRecoil.ammo(), reload = state.getInt("reload");
            int col = ammo <= Math.max(1, GUNS[gun].capacity / 5) ? RED : -1;
            label(g, "" + ammo, right - 84, -26, 1.9f, col);
            label(g, "/ " + state.getInt("reserve"), right - 47, -25, 1f, MUTED);
            String rkey = key(6);
            label(g, rkey, right - 14, -25, .8f, MINT);
            g.fill(right - 104, -13, right - 8, -10, 0xff253c50);
            int bar = reload > 0 ? 96 - 96 * reload / GUNS[gun].reloadTicks() : 96 * ammo / GUNS[gun].capacity;
            g.fill(right - 104, -13, right - 104 + Math.max(0, bar), -10, reload > 0 ? GOLD : col);
            if (reload > 0) label(g, tr("reload") + "  " + ((reload + 19) / 20) + "s", right - 55, -36, .8f, GOLD);
        } else if (state.getInt("slot") == 2) {
            label(g, weapon(-1), right - 55, -23, 1, MINT);
        }
        int draw = state.getInt("draw");
        if (draw > 0 && (gun >= 0 || state.getInt("slot") == 2)) {
            int duration = org.agmas.noellesroles.game.modes.breach.EquipDelay.TICKS;
            g.fill(right - 104, -8, right - 8, -4, 0xff253c50);
            g.fill(right - 104, -8, right - 8 - 96 * draw / duration, -4, GOLD);
            label(g, "0." + ((draw + 1) / 2) + "s", right - 55, -36, .8f, GOLD);
        }
        g.pose().popPose();
    }

    private static void reticle(GuiGraphics g, Arsenal gun, boolean scoped) {
        long now=System.nanoTime();
        double dt=frame==0?0:Math.min(.1,(now-frame)*1e-9);
        frame=now;
        var player = Minecraft.getInstance().player;
        boolean local = BreachFeedback.local();
        double spread = state.getFloat("spread");
        boolean ready = BreachRecoil.ammo() > 0 && state.getInt("reload") == 0 && state.getInt("draw") == 0;
        if (gun != null && local) {
            var motion = BreachMovement.of(player);
            var fire = BreachRecoil.fire;
            int tick = player.tickCount;
            spread = gun.spread(motion.speed(), player.onGround(), fire.bloom(tick),
                    fire.aimed(gun, tick), player.isShiftKeyDown(), motion.landing());
            ready &= !drawing(player) && (gun.automatic || fire.delay(gun,tick) == 0);
        }
        // 小误差仍有可读变化，腾空时限制外扩范围，避免遮住目标。
        float target = 1.65f + (float)Math.min(14, Math.sqrt(spread)*34) + kick*.64f;
        gap += (target-gap)*(float)-Math.expm1(-dt*(target>gap ? 50 : 36));
        var pose=g.pose();
        pose.pushPose();
        pose.translate(g.guiWidth()*.5f,g.guiHeight()*.5f,0);
        int tint = ready ? MINT : MUTED;
        if (scoped) {
            // 镜片中只有稳枪后才显示亮点。跑动、落地和拉栓时压暗中心。
            pose.pushPose();
            pose.scale(.5f,.5f,1);
            g.fill(-3,-3,3,3,0xff121820);
            if (ready && spread < .001) g.fill(-2,-2,2,2,MINT);
            pose.popPose();
        } else if (gun != null) {
            // 低界面倍率下至少保留一个物理像素，中心点不跟随移动或开火扩张。
            float halfWidth = Math.max(.3f, .55f/(float)Minecraft.getInstance().getWindow().getGuiScale());
            pose.pushPose();
            pose.scale(.56f,.56f,1);
            g.fill(-2,-2,2,2,0x99061520);
            g.fill(-1,-1,1,1,tint);
            pose.popPose();
            for (int i=0;i<4;i++) {
                pose.pushPose();
                pose.mulPose(com.mojang.math.Axis.ZP.rotationDegrees(90*i));
                pose.translate(gap,0,0);
                pose.scale(.46f,halfWidth,1);
                g.fill(-1,-2,9,2,0x99061520);
                g.fill(0,-1,8,1,tint);
                pose.popPose();
            }
        }
        if (hit>0 && BreachFeedback.local()) {
            float left = hit-Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(false);
            int color=head?GOLD:-1, len=head?6:3;
            float r=4+Math.max(0,left-3);
            for (int i=0;i<4;i++) {
                BreachIcons.line(g,r,r,r+len,r+len,color);
                pose.mulPose(com.mojang.math.Axis.ZP.rotationDegrees(90));
            }
            if (head) {
                BreachIcons.line(g,-5,-12,0,-16,GOLD);
                BreachIcons.line(g,0,-16,5,-12,GOLD);
            }
            var font=Minecraft.getInstance().font;
            pose.translate(0,left,0);
            g.drawString(font,(head?tr("headshot")+"  ":"")+damage,15,-22,color);
            if (broken) g.drawString(font,tr("broken"),15,-11,ICE);
        }
        pose.popPose();
    }

    static void drawMap(GuiGraphics g, int size, boolean expanded) {
        if (radar.length < 5) return;
        double scale = (double)size / Math.max(1, Math.max(radar[3]-radar[1]+1, radar[4]-radar[2]+1));
        int left = radar[1], top = radar[2];
        int width=(int)Math.ceil((radar[3]-left+1)*scale), height=(int)Math.ceil((radar[4]-top+1)*scale);
        g.fill(4,4,width+8,height+8,0x9b08121e);
        g.renderOutline(4,4,width+4,height+4,0x9c83bfce);
        int[] colors = {0xd50a1622, 0xff465e70, 0xff896735, 0xff896735, 0xff5b384a, 0xff245962, 0xff9aeaff};
        for (int i=0; i+4<radar.length; i+=5) {
            int type = radar[i];
            if (type == 6 && phase() != Phase.BUY) continue;
            int x=6+(int)((radar[i+1]-left)*scale), z=6+(int)((radar[i+2]-top)*scale);
            int x2=6+(int)Math.ceil((radar[i+3]+1-left)*scale), z2=6+(int)Math.ceil((radar[i+4]+1-top)*scale);
            g.fill(x,z,x2,z2,colors[type]);
            if (type == 2 || type == 3) g.drawCenteredString(Minecraft.getInstance().font,type==2?"A":"B",(x+x2)/2,(z+z2)/2-4,GOLD);
        }
        SmokeRenderer.radar(g, left, top, scale);
        var local = Minecraft.getInstance().getCameraEntity();
        if (local==null) return;
        String where = state.getInt("site") == 1 ? "A" : state.getInt("site") == 2 ? "B" : "";
        for (int i=0; i+4<lanes.length; i+=5) {
            String name = tr("lane."+lanes[i]);
            int mx = 6+(int)(((lanes[i+1]+lanes[i+3]+1)*.5-left)*scale);
            int mz = 6+(int)(((lanes[i+2]+lanes[i+4]+1)*.5-top)*scale);
            g.pose().pushPose();
            g.pose().translate(mx,mz,0);
            float shrink = Math.min(.74f, (float)size/145f);
            g.pose().scale(shrink,shrink,1);
            g.drawCenteredString(Minecraft.getInstance().font,name,0,-4,0xffe1efff);
            g.pose().popPose();
            if (where.isEmpty() && local.getBlockX() >= lanes[i+1] && local.getBlockX() <= lanes[i+3]
                    && local.getBlockZ() >= lanes[i+2] && local.getBlockZ() <= lanes[i+4]) where = name;
        }
        if (!expanded) {
            String mapKey = MAP.getTranslatedKeyMessage().getString().toUpperCase(java.util.Locale.ROOT);
            g.drawCenteredString(Minecraft.getInstance().font,"["+mapKey+"]  "+where,6+size/2,size+9,-1);
        }
        int[] dots = state.getIntArray("dots");
        for (int i=0; i+2<dots.length; i+=3) {
            int x=6+(int)((dots[i]-left)*scale), z=6+(int)((dots[i+1]-top)*scale);
            boolean hostile = dots[i+2]==2;
            g.fill(x-2,z-2,x+3,z+3,0xf2071420);
            g.fill(x-1,z-1,x+2,z+2,hostile?RED:dots[i+2]==1?GOLD:ICE);
            if (hostile) g.renderOutline(x-3,z-3,7,7,0xeaff5064);
        }
        if (state.contains("x")) {
            int x=6+(int)((state.getDouble("x")-left)*scale), z=6+(int)((state.getDouble("z")-top)*scale);
            g.renderOutline(x-3,z-3,7,7,ticks%12<6?GOLD:RED);
        }
        if (SmokeAim.active()) SmokeAim.radar(g,left,top,scale);
        TeamPings.radar(g,left,top,scale,expanded);
        if (state.getInt("hp")<=0) return;
        var p = local;
        int x=6+(int)((p.getX()-left)*scale), z=6+(int)((p.getZ()-top)*scale);
        g.fill(x-1,z-1,x+2,z+2,-1);
        int dx=(int)Math.round(-Math.sin(Math.toRadians(p.getYRot()))*4), dz=(int)Math.round(Math.cos(Math.toRadians(p.getYRot()))*4);
        g.fill(x+dx,z+dz,x+dx+1,z+dz+1,-1);
    }
}
