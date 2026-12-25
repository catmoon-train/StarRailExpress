package org.agmas.noellesroles.game.roles.shinjuku.client;

import com.mojang.blaze3d.systems.RenderSystem;
import io.wifi.starrailexpress.api.data.RoleData;
import org.agmas.noellesroles.game.roles.shinjuku.ShinjukuData;
import io.wifi.starrailexpress.SREClientConfig;
import io.wifi.starrailexpress.client.gui.OpeningPresentationCoordinator;
import io.wifi.starrailexpress.client.gui.RoundTextRenderer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.game.roles.shinjuku.DomainClashRules;
import org.agmas.noellesroles.game.roles.shinjuku.ShinjukuNet;
import org.agmas.noellesroles.game.roles.shinjuku.ShinjukuNet.*;

/** 漫画仅作转场；对决中部留给瞄准，伤害与压制时间全部读取裁判快照。 */
final class ShinjukuHud {
    private static final int PAPER = 0xfff5efdf, INK = 0xff100f18, RED = 0xfffb3856, BLUE = 0xff42dbff;
    private static final ResourceLocation EYES_R = image("red"), EYES_B = image("blue");
    private static final ResourceLocation VESSEL = image("vessel"), INCARNATE = image("incarnate");
    private static int intro, guide, rebirth, banner, cut, cutKind, form;
    private static int victory;
    private static boolean victorRed;
    private static int hit, hurt, chain, chainTicks, chainDamage, pending, guard, guardColor;
    private static float trailRed, trailBlue;
    private static Vec3 incoming;
    private static Vec3 body;
    private static int bodyEntity = -1;

    static Vec3 guidedBody() {
        var mc = Minecraft.getInstance();
        if (guide <= 0 || body == null || mc.level == null || mc.player == null || mc.player.isSpectator()
                || io.wifi.starrailexpress.client.SecurityCameraClientState.isInSecurityMode()) return null;
        var entity = mc.level.getEntity(bodyEntity);
        if (entity == null || entity.isRemoved()) return body;
        if (!(entity instanceof io.wifi.starrailexpress.content.entity.PlayerBodyEntity corpse)
                || corpse.getComponent().isFakeBody || corpse.isNonInteractable()) return null;
        // 刚退出观战时远端实体可能尚未卸载，不能让战场残留坐标覆盖服务端的列车坐标。
        return corpse.distanceToSqr(body) > 16 ? body : corpse.position();
    }

    static boolean guided(int id) { return guide > 0 && id == bodyEntity && guidedBody() != null; }
    private static boolean red, queued;
    private static final String[] SUKUNA = {"melee", "cut", "cleave", "fire", "world", "heal"};
    private static final String[] GOJO = {"melee", "blue", "red", "purple", "infinity", "heal"};
    private static ResourceLocation image(String name) { return Noellesroles.id("textures/shinjuku/" + name + ".png"); }
    private static String text(String key, Object... args) { return Component.translatable("shinjuku." + key, args).getString(); }
    private static void center(GuiGraphics g, String s, int x, int y, int color) {
        g.drawCenteredString(Minecraft.getInstance().font, s, x, y, color);
    }
    // 连击按服务器确认的命中次数累计，数值只取虚拟生命差值；缩圈、挥空和无下限不冒伤害字。
    static void track(State old, State next, int self) {
        if (old == null || old.round() != next.round()) {
            endFight();
            trailRed = next.red().hp(); trailBlue = next.blue().hp();
            return;
        }
        boolean redSide = self == next.red().id();
        int lost = redSide ? old.blue().hp()-next.blue().hp() : old.red().hp()-next.red().hp();
        boolean aftershock = !redSide && (next.red().flags() & ShinjukuNet.AFTERSHOCK_FLAG) != 0;
        if (lost > 0 && (pending > 0 || aftershock && chainTicks > 0)) {
            if (chainTicks <= 0) chain = chainDamage = 0;
            chain += pending;
            chainDamage += lost;
            chainTicks = 25; hit = 8;
        }
        pending = 0;
    }

    static void event(Fx fx) {
        switch (fx.kind()) {
            case ShinjukuNet.IMPACT, ShinjukuNet.HEAVY_HIT, ShinjukuNet.CUT_HIT, ShinjukuNet.BLOCKED -> {
                var player = Minecraft.getInstance().player;
                if (player == null) return;
                if (player.getId() == fx.actor()) {
                    hurt = fx.ticks(); incoming = fx.from();
                } else pending++;
                if (fx.kind() == ShinjukuNet.BLOCKED) { guard = 7; guardColor = PAPER; }
            }
            case 22, ShinjukuNet.DEFLECT -> {
                guard = 9; guardColor = fx.kind() == 22 ? 0xffffc443 : BLUE;
            }
            case ShinjukuNet.INTRO -> queued = true;
            case ShinjukuNet.WIN_RED, ShinjukuNet.WIN_BLUE -> {
                victory = fx.ticks();
                victorRed = fx.kind() == ShinjukuNet.WIN_RED;
                ShinjukuClient.sound("impact", victorRed ? .86f : 1.2f, .54f);
            }
            case ShinjukuNet.GUIDE -> { guide = fx.ticks(); body = fx.to(); bodyEntity = fx.actor(); }
            case ShinjukuNet.STOP_GUIDE -> { guide = 0; body = null; bodyEntity = -1; }
            case ShinjukuNet.REBIRTH -> rebirth = fx.ticks();
            case ShinjukuNet.INHERIT, ShinjukuNet.REBORN -> { rebirth = 0; form = fx.kind(); banner = fx.ticks(); }
            case ShinjukuNet.REMATCH -> { if (banner == 0) { form = fx.kind(); banner = 26; } }
            case 5, 14, 20, ShinjukuNet.BREAK -> {
                var actor = ShinjukuClient.actor(fx.actor());
                red = actor != null && actor.sukuna(); cutKind = fx.kind(); cut = cutKind == 20 ? 19 : 9;
            }
        }
    }
    static void tick(Minecraft mc) {
        if (hit > 0) hit--;
        if (hurt > 0) hurt--;
        if (guard > 0) guard--;
        if (chainTicks > 0) chainTicks--;
        State s = ShinjukuClient.scene();
        if (s != null) {
            trailRed = Math.max(s.red().hp(), trailRed - Math.max(.4f, .14f * (trailRed-s.red().hp())));
            trailBlue = Math.max(s.blue().hp(), trailBlue - Math.max(.4f, .14f * (trailBlue-s.blue().hp())));
        }
        if (guide > 0) guide--;
        if (rebirth > 0) rebirth--;
        if (cut > 0) cut--;
        if (banner > 0) banner--;
        if (victory > 0) victory--;
        if (queued && !OpeningPresentationCoordinator.shouldSuppressGameplayHud() && !RoundTextRenderer.isWelcomeActive()) {
            intro = 100; queued = false;
        }
        if (intro > 0) {
            if (intro == 99 || intro == 77 || intro == 50) ShinjukuClient.sound("leaf", intro == 77 ? .93f : 1.12f, .72f);
            if (intro == 33) ShinjukuClient.sound("impact", .8f, .75f);
            intro--;
        }
    }
    static void endFight() {
        cut = hit = hurt = guard = chainTicks = chainDamage = chain = pending = 0;
        incoming = null;
    }
    private static void incarnation(GuiGraphics g, int x, int h, float progress) {
        int height = Math.min(126, h/3), width = height*384/524;
        int y = h-height-64;
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        try {
            // 先从余烬中勾出轮廓，再从腰部向两端显出第二双手。
            float rise = (float)DomainMesh.smooth(progress/190);
            float reveal = (float)DomainMesh.smooth((progress-190)/220);
            float finish = (float)DomainMesh.smooth((progress-400)/195);
            RenderSystem.setShaderColor(.9f,.2f,.24f,rise*(1-reveal));
            g.blit(VESSEL,x-width/2,y,width,height,0,0,384,524,384,524);
            if (reveal > 0) {
                RenderSystem.setShaderColor(1,.32f+.68f*finish,.34f+.66f*finish,reveal);
                g.blit(INCARNATE,x-width/2,y,width,height,0,0,384,524,384,524);
            }
        } finally { RenderSystem.setShaderColor(1,1,1,1); RenderSystem.disableBlend(); }
        for (int i=0;i<24;i++) {
            double t = (progress/85 + DomainMesh.hash(i))%1;
            int px = x+(int)((DomainMesh.hash(i+71)-.5)*width*(1.3-t)), py = h-65-(int)(height*t);
            g.fill(px,py,px+1,py+2,DomainMesh.tint(0xff3d26,1-t));
        }
    }
    static void reset() { queued = false; victory = guide = rebirth = banner = cut = intro = 0; body = null; }
    static void render(GuiGraphics g, float pt) {
        var mc = Minecraft.getInstance();
        if (mc.options.hideGui || mc.player == null || mc.level == null || mc.screen != null) return;
        State s = ShinjukuClient.scene();
        boolean watching = ShinjukuClient.watching();
        int w = g.guiWidth(), h = g.guiHeight(), x = w / 2;
        if (s != null && (s.time() >= 0 || s.opening())) { intro = 0; queued = false; }
        if (intro > 0) { ShinjukuComic.render(g, 100 - intro + pt, w, h, text("title")); return; }
        if (!watching && s != null && (s.opening() || s.finishing())) {
            ShinjukuCinema.matte(g, s, pt);
            return;
        }
        if (victory > 0) victory(g, mc, w, h, pt);
        if (banner > 0) {
            g.fill(0, h/3 - 10, w, h/3 + 18, 0xee0c0b15);
            center(g, text(form == ShinjukuNet.INHERIT ? "inherit" : form == ShinjukuNet.REBORN ? "reborn" : "rematch"), x, h/3, PAPER);
        }
        Vec3 marker = guidedBody();
        if (marker != null) {
            Vec3 d = marker.subtract(mc.player.position());
            double angle = Math.atan2(-d.x, d.z) - Math.toRadians(mc.player.getYRot());
            String dir = new String[]{"↑", "↗", "→", "↘", "↓", "↙", "←", "↖"}[Math.floorMod((int)Math.round(angle * 4 / Math.PI), 8)];
            String hint = dir + "  " + text("guide", (int)Math.ceil(d.length())) + (d.y > 1.6 ? "  ▲" : d.y < -1.6 ? "  ▼" : "");
            int half = mc.font.width(hint) / 2 + 6;
            g.fill(x - half, h - 64, x + half, h - 47, 0xdf07162d);
            g.fill(x - half, h - 64, x + half, h - 63, BLUE);
            center(g, hint, x, h - 59, BLUE);
        }
        if (rebirth > 0) {
            int progress = ShinjukuNet.REBIRTH_TICKS - rebirth;
            incarnation(g, x, h, (progress + pt) * 600f / ShinjukuNet.REBIRTH_TICKS);
            g.fill(x - 86, h - 61, x + 86, h - 38, 0xe50d0911);
            g.fill(x - 84, h - 42, x - 84 + 168 * progress / ShinjukuNet.REBIRTH_TICKS, h - 40, RED);
            center(g, text("rebirth" + (progress * 3 / ShinjukuNet.REBIRTH_TICKS), (rebirth + 19) / 20), x, h - 55, PAPER);
            for (int i = 0; i < progress / 30; i++) {
                int size = 1 + i % 4, side = i % 2 == 0 ? 1 : -1;
                int px = x + side * (92 + i * 2), py = h - 51 - (int)(Math.sin(i * 2.4) * 7);
                g.fill(px, py - size, px + 2, py + size, RED);
            }
        }
        if (s == null && !mc.player.isSpectator() && !OpeningPresentationCoordinator.shouldSuppressGameplayHud()) {
            var data = RoleData.getNullable(ShinjukuData.class, mc.player);
            long left = data == null ? 0 : data.stepRemaining();
            if (left > 0) {
                String key = Component.keybind("key.noellesroles.ability").getString();
                String hint = text("step_cooldown", key, ((left + 1) / 2) / 10.0);
                int width = mc.font.width(hint) + 12;
                g.fill(7, h-81, 7+width, h-63, INK);
                g.fill(7, h-65, 7+(int)(width * Math.clamp(1 - left / (double)ShinjukuData.STEP_TICKS, 0, 1)), h-63, BLUE);
                g.drawString(mc.font, hint, 13, h-77, PAPER);
            }
        }
        if (s == null || OpeningPresentationCoordinator.shouldSuppressGameplayHud() || RoundTextRenderer.isWelcomeActive()) return;
        var me = ShinjukuClient.actor(mc.player.getId());
        if (!watching && me == null) return;
        int accent = !watching && me.sukuna() ? RED : BLUE;
        if (!watching) feedback(g, mc, w, h, pt, accent);
        if (!watching && s.phase() == 3 && s.owner() == 2 && me.sukuna()) {
            int inset = (int)(h * (ShinjukuClient.reduceFlash() ? .12 : .23) * Math.min(1, s.remaining()/12f));
            g.fillGradient(0, 0, w, inset, 0xf2010c23, 0x00144b88);
            g.fillGradient(0, h-inset, w, h, 0x00144b88, 0xf2010c23);
            for (int i = 0; i < 10; i++) {
                int y = (i * 13 + s.time()) % Math.max(1, inset);
                g.fill(0, y, w, y+1, 0x392abfff); g.fill(0, h-y, w, h-y+1, 0x392abfff);
            }
        }
        int bw = Math.min(170, x - 37);
        if (watching) {
            // 共用终端的退出提示在下方保留，顶部改为新宿实时计分板。
            g.pose().pushPose();
            g.pose().translate(0, 0, 250);
            int angle = ShinjukuClient.view().angle();
            g.fill(x-100, 4, x+100, 48, INK);
            center(g, text("viewer.live", angle+1), x, 8, PAPER);
            g.pose().translate(0, 14, 0);
        }
        bars(g, s.red(), x - 26 - bw, bw, RED, !watching && me.sukuna());
        bars(g, s.blue(), x + 26, bw, BLUE, !watching && !me.sukuna());
        if (s.phase() == 2) dial(g, s, x, 20);
        else center(g, s.time() < 0 ? "–" : "%02d:%02d".formatted(s.time()/1200, s.time()/20%60), x, 14, PAPER);
        if (s.phase() != 0) {
            String line = text("phase" + s.phase()) + "   " + ((s.remaining() + 1)/2) / 10.0 + "s";
            if (s.phase() == 2) line = Math.round(s.share()*100) + "%   " + line + "   " + Math.round((1-s.share())*100) + "%";
            center(g, line, x, 39, s.pressure()>0 ? 0xffffaf49 : PAPER);
            if (s.pressure() > 0) {
                g.fill(x-40,50,x+40,53,INK);
                g.fill(x-40,50,x-40+2*s.pressure(),53,s.share()>.5 ? RED : BLUE);
            }
        }
        if (watching) { g.pose().popPose(); return; }
        if (cut > 0) cutIn(g, w, h, pt);
        int cell = Math.min(56, (w - 14) / 6), left = x - 3 * cell;
        for (int i = 0; i < 6; i++) {
            boolean on = ShinjukuClient.selected() == i;
            int cd = me.cooldowns()[i];
            boolean sealed = i != 0 && (s.phase() == 4 || me.sukuna() && (i == 3 && (me.flags() & 3) != 3 || i == 4 && me.adaptation() < 3));
            int px = left + i*cell, y = h - (on ? 33 : 30);
            g.fill(px, y, px+cell-2, h-4, on ? 0xfa211f2a : 0xcc0a0a13);
            g.fill(px, y, px+cell-2, y+(on?2:1), on ? accent : 0xff685f6a);
            String key = mc.options.keyHotbarSlots[i].getTranslatedKeyMessage().getString();
            center(g, cd > 0 ? ((cd+1)/2)/10.0 + "s" : sealed ? "×" : key, px+cell/2-1, y+4, cd>0||sealed ? 0xffb7a6a6 : accent);
            center(g, mc.font.plainSubstrByWidth(text((me.sukuna() ? SUKUNA : GOJO)[i]), cell-3), px+cell/2-1, h-15, sealed ? 0xff827c88 : PAPER);
        }
        if (me.held() >= 0 && me.need() > 0) {
            g.fill(x-38,h-54,x+38,h-51,INK);
            g.fill(x-38,h-54,x-38+Math.min(76,76*me.charge()/me.need()),h-51,accent);
        }
        // 三段充能分开显示，精准格挡补回时即时点亮。
        for (int i=0; i<3; i++) {
            int px = x - 24 + 17*i;
            g.fill(px-1,h-38,px+15,h-34,INK);
            g.fill(px,h-37,px+14,h-35,i < me.dashes() ? accent : 0xff4b4554);
        }
        String hint = text("dash", mc.options.keyDrop.getTranslatedKeyMessage(), me.dashes());
        if (me.sukuna()) hint += "   " + text("wheel", me.adaptation());
        String prompt = Component.keybind("key.noellesroles.ability").getString() + "  " + text("domain") + "  " + me.energy() + "/200";
        if (me.counter()>0) prompt = text("black");
        center(g, hint + "     ·     " + prompt, x, h-46, me.counter()>0 ? 0xffffcf50 : PAPER);
    }
    private static void victory(GuiGraphics g, Minecraft mc, int w, int h, float pt) {
        String winner = Component.translatable("announcement.star.role." + (victorRed ? "sukuna" : "gojo")).getString();
        String label = text("victory", winner);
        int color = victorRed ? RED : BLUE;
        double enter = DomainMesh.smooth((68 - victory + pt) / 7) * DomainMesh.smooth((victory - pt) / 9);
        int y = (int)((h / 6.0 + 32) * enter) - 32;
        int x = w / 2, r = Math.min(w/2 - 4, Math.max(85, mc.font.width(label) / 2 + 22));
        g.fill(x-r, y-5, x+r, y+12, 0xed0c0913);
        g.fill(x-r-7, y-6, x+r, y-5, color);
        g.fill(x-r, y+12, x+r+7, y+13, color);
        for (int side : new int[]{-1, 1}) for (int i=0; i<3; i++) {
            int a = x + side*(r-5-i*4);
            g.fill(a, y-3, a+2, y+10, i==0 ? PAPER : color);
        }
        center(g, label, x, y, PAPER);
    }

    private static void bars(GuiGraphics g, Actor a, int x, int width, int color, boolean self) {
        var font = Minecraft.getInstance().font;
        g.fill(x,6,x+width,32,0xc6110c18);
        String title = Component.translatable("announcement.star.role." + (a.sukuna()?"sukuna":"gojo")).getString();
        if (font.width(title) + 60 > width) title = font.plainSubstrByWidth(title, width-60);
        g.drawString(font, (self ? "◆ " : "") + title, x+3,9,color);
        String hp = a.hp() + " / " + ShinjukuNet.HEALTH;
        g.drawString(font,hp,x+width-3-font.width(hp),9,PAPER);
        g.fill(x+2,20,x+width-2,25,0xff483a40);
        float trailing = a.sukuna() ? trailRed : trailBlue;
        if (trailing > a.hp()) g.fill(x+2,20,x+2+Math.round((width-4)*trailing/ShinjukuNet.HEALTH),25,PAPER);
        g.fill(x+2,20,x+2+(width-4)*a.hp()/ShinjukuNet.HEALTH,25,color);
        g.fill(x+2,27,x+2+(width-4)*a.energy()/300,29,0xffffd477);
        g.fill(x+2+(width-4)*2/3,26,x+3+(width-4)*2/3,30,PAPER);
    }
    private static void dial(GuiGraphics g, State s, int x, int y) {
        int split = (int)Math.round(15 * DomainClashRules.chord(s.share()));
        for (int i=-15;i<=15;i++) {
            int h = (int)Math.sqrt(225-i*i);
            g.fill(x+i,y-h-1,x+i+1,y+h+2,INK);
            g.fill(x+i,y-h,x+i+1,y+h+1,i==split?PAPER:i<split?RED:BLUE);
        }
        for (var a : new Actor[]{s.red(),s.blue()}) {
            var p = Minecraft.getInstance().level.getEntity(a.id());
            if (p==null) continue;
            Vec3 offset = p.position().subtract(s.center());
            int px = x+(int)Math.round(offset.dot(s.axis())), py = y+(int)Math.round(offset.z*s.axis().x-offset.x*s.axis().z);
            g.fill(px-2,py-2,px+2,py+2,INK); g.fill(px-1,py-1,px+1,py+1,PAPER);
        }
    }
    private static void cutIn(GuiGraphics g, int w, int h, float pt) {
        int width = Math.min(w * 2/5, 205), height = width * 280 / 1056;
        int shift = (int)(width * Math.pow(1-Math.min(1,(cut-pt)/5),2));
        int x = red ? -shift : w-width+shift, y = Math.max(52, h/3-height/2);
        if (!SREClientConfig.screenShakeDisabled()) y += (int)(Math.sin((cut-pt)*3.1)*1.5);
        g.fill(x,y-2,x+width,y+height+2,red?RED:BLUE);
        g.blit(red?EYES_R:EYES_B,x,y,width,height,0,0,1056,280,1056,280);
        if (cutKind==5 && !ShinjukuClient.reduceFlash() && cut>=8) g.fill(x,y,x+width,y+height,0x85ec163c);
        center(g,text(cutKind==5?"black":cutKind==14?"world":cutKind==20?red?"shrine":"void":"broken"),x+width/2,y+height+5,PAPER);
    }
    private static void feedback(GuiGraphics g, Minecraft mc, int w, int h, float pt, int accent) {
        int x=w/2, y=h/2;
        if (hit > 0) {
            int offset = 5 + (int)(hit*.45);
            for (int dx=-1;dx<=1;dx+=2) for (int dy=-1;dy<=1;dy+=2) {
                for (int j=0;j<4;j++) {
                    int ax=x+dx*(offset+j), ay=y+dy*(offset+j);
                    g.fill(ax-1,ay-1,ax+2,ay+2,0x96100917);
                    g.fill(ax,ay,ax+1,ay+1,j<2?PAPER:accent);
                }
            }
        }
        if (chainTicks > 0) {
            int top = y - 18 + Math.min(5, hit);
            String value = "−" + chainDamage + (chain > 1 ? "   ×" + chain : "");
            g.drawString(mc.font, value, x+18, top, chainDamage>=10 ? 0xffffcd62 : PAPER);
            g.fill(x+18,top+10,x+18+mc.font.width(value)*chainTicks/25,top+11,accent);
        }
        if (guard > 0) {
            int r=12 + guard/2;
            for(int i=0;i<7;i++) {
                g.fill(x-r+i,y-3+i,x-r+i+2,y-1+i,guardColor);
                g.fill(x+r-i-2,y-3+i,x+r-i,y-1+i,guardColor);
            }
        }
        if (hurt<=0 || incoming==null) return;
        Vec3 d=incoming.subtract(mc.player.position());
        double angle=Math.atan2(-d.x,d.z)-Math.toRadians(mc.player.getYRot());
        double alpha=Math.min(1,(hurt-pt)/6.0)*(ShinjukuClient.reduceFlash()?.32:.65);
        int color=DomainMesh.tint(accent==RED?0x38bcff:0xff2444,alpha);
        int px=(int)(x+Math.sin(angle)*(x-24)), py=(int)(y-Math.cos(angle)*(y-20));
        g.pose().pushPose();
        g.pose().translate(px,py,0);
        g.pose().mulPose(com.mojang.math.Axis.ZP.rotation((float)angle));
        g.fillGradient(-28,-6,28,9,color,0);
        g.fill(-17,-6,17,-4,color);
        g.pose().popPose();
    }
}
