package org.agmas.noellesroles.game.roles.shinjuku.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import io.wifi.starrailexpress.api.data.RoleData;
import org.agmas.noellesroles.game.roles.shinjuku.ShinjukuData;
import io.wifi.starrailexpress.SREClientConfig;
import io.wifi.starrailexpress.client.gui.OpeningPresentationCoordinator;
import io.wifi.starrailexpress.client.gui.RoundTextRenderer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.game.roles.shinjuku.DomainClashRules;
import org.agmas.noellesroles.game.roles.shinjuku.ShinjukuNet;
import org.agmas.noellesroles.game.roles.shinjuku.ShinjukuNet.*;
import org.joml.Matrix4f;

/** 漫画仅作转场；对决中部留给瞄准，伤害与压制时间全部读取裁判快照。 */
final class ShinjukuHud {
    private static final int PAPER = 0xfff5efdf, INK = 0xff100f18, RED = 0xfffb3856, BLUE = 0xff42dbff;
    private static final ResourceLocation LEFT = image("page0"), RIGHT = image("page1"), CITY = image("city"),
            EYES_R = image("red"), EYES_B = image("blue");
    private static final ResourceLocation VESSEL = image("vessel"), INCARNATE = image("incarnate");
    private static int intro, guide, rebirth, banner, cut, cutKind, form;
    private static Vec3 body;
    private static boolean red, queued;
    private static final String[] SUKUNA = {"melee", "cut", "cleave", "fire", "world", "heal"};
    private static final String[] GOJO = {"melee", "blue", "red", "purple", "infinity", "heal"};
    private static ResourceLocation image(String name) { return Noellesroles.id("textures/shinjuku/" + name + ".png"); }
    private static String text(String key, Object... args) { return Component.translatable("shinjuku." + key, args).getString(); }
    private static void center(GuiGraphics g, String s, int x, int y, int color) {
        g.drawCenteredString(Minecraft.getInstance().font, s, x, y, color);
    }
    static void event(Fx fx) {
        switch (fx.kind()) {
            case ShinjukuNet.INTRO -> queued = true;
            case ShinjukuNet.GUIDE -> { guide = fx.ticks(); body = fx.to(); }
            case ShinjukuNet.STOP_GUIDE -> guide = 0;
            case ShinjukuNet.REBIRTH -> rebirth = fx.ticks();
            case ShinjukuNet.INHERIT, ShinjukuNet.REBORN -> { rebirth = 0; form = fx.kind(); banner = 32; }
            case ShinjukuNet.REMATCH -> { if (banner == 0) { form = fx.kind(); banner = 26; } }
            case 5, 14, 20, ShinjukuNet.BREAK -> {
                var actor = ShinjukuClient.actor(fx.actor());
                red = actor != null && actor.sukuna(); cutKind = fx.kind(); cut = cutKind == 20 ? 19 : 9;
            }
        }
    }
    static void tick(Minecraft mc) {
        if (guide > 0) guide--;
        if (rebirth > 0) rebirth--;
        if (cut > 0) cut--;
        if (banner > 0) banner--;
        if (queued && !OpeningPresentationCoordinator.shouldSuppressGameplayHud() && !RoundTextRenderer.isWelcomeActive()) {
            intro = 100; queued = false;
        }
        if (intro > 0) {
            if (intro == 100 || intro == 79 || intro == 38) ShinjukuClient.sound("leaf", intro == 79 ? .93f : 1.12f, .72f);
            if (intro == 30) ShinjukuClient.sound("impact", .8f, .75f);
            intro--;
        }
    }
    static void endFight() { cut = 0; }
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
    static void reset() { queued = false; guide = rebirth = banner = cut = intro = 0; body = null; }
    static void render(GuiGraphics g, float pt) {
        var mc = Minecraft.getInstance();
        if (mc.options.hideGui || mc.player == null || mc.level == null || mc.screen != null) return;
        State s = ShinjukuClient.state();
        int w = g.guiWidth(), h = g.guiHeight(), x = w / 2;
        if (s != null && s.time() >= 0) { intro = 0; queued = false; }
        if (intro > 0) { comic(g, 100 - intro + pt, w, h); return; }
        if (banner > 0) {
            g.fill(0, h/3 - 10, w, h/3 + 18, 0xee0c0b15);
            center(g, text(form == ShinjukuNet.INHERIT ? "inherit" : form == ShinjukuNet.REBORN ? "reborn" : "rematch"), x, h/3, PAPER);
        }
        if (guide > 0 && body != null) {
            Vec3 d = body.subtract(mc.player.position());
            double angle = Math.atan2(-d.x, d.z) - Math.toRadians(mc.player.getYRot());
            String dir = new String[]{"↑", "↗", "→", "↘", "↓", "↙", "←", "↖"}[Math.floorMod((int)Math.round(angle * 4 / Math.PI), 8)];
            center(g, dir + "  " + text("guide", (int)Math.ceil(d.length())), x, h - 58, BLUE);
        }
        if (rebirth > 0) {
            incarnation(g, x, h, 600 - rebirth + pt);
            int progress = 600 - rebirth;
            g.fill(x - 86, h - 61, x + 86, h - 38, 0xe50d0911);
            g.fill(x - 84, h - 42, x - 84 + 168 * progress / 600, h - 40, RED);
            center(g, text("rebirth" + (progress / 200), (rebirth + 19) / 20), x, h - 55, PAPER);
            for (int i = 0; i < progress / 30; i++) {
                int size = 1 + i % 4, side = i % 2 == 0 ? 1 : -1;
                int px = x + side * (92 + i * 2), py = h - 51 - (int)(Math.sin(i * 2.4) * 7);
                g.fill(px, py - size, px + 2, py + size, RED);
            }
        }
        if (s == null && !mc.player.isSpectator() && !OpeningPresentationCoordinator.shouldSuppressGameplayHud()) {
            var data = RoleData.getNullable(ShinjukuData.class, mc.player);
            if (data != null && data.stepRemaining() > 0) {
                String key = Component.keybind("key.noellesroles.ability").getString();
                g.drawString(mc.font, "[" + key + "]  " + ((data.stepRemaining() + 19) / 20) + "s", 9, h-66, PAPER);
            }
        }
        if (s == null || OpeningPresentationCoordinator.shouldSuppressGameplayHud() || RoundTextRenderer.isWelcomeActive()) return;
        var me = ShinjukuClient.actor(mc.player.getId());
        if (me == null) return;
        int accent = me.sukuna() ? RED : BLUE;
        if (s.phase() == 3 && s.owner() == 2 && me.sukuna()) {
            int inset = (int)(h * (ShinjukuClient.reduceFlash() ? .12 : .23) * Math.min(1, s.remaining()/12f));
            g.fillGradient(0, 0, w, inset, 0xf2010c23, 0x00144b88);
            g.fillGradient(0, h-inset, w, h, 0x00144b88, 0xf2010c23);
            for (int i = 0; i < 10; i++) {
                int y = (i * 13 + s.time()) % Math.max(1, inset);
                g.fill(0, y, w, y+1, 0x392abfff); g.fill(0, h-y, w, h-y+1, 0x392abfff);
            }
        }
        int bw = Math.min(170, x - 37);
        bars(g, s.red(), x - 26 - bw, bw, RED, me.sukuna());
        bars(g, s.blue(), x + 26, bw, BLUE, !me.sukuna());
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
        String hint = me.sukuna() ? text("wheel", me.adaptation()) : text("dash", mc.options.keyDrop.getTranslatedKeyMessage(), me.dashes());
        String prompt = Component.keybind("key.noellesroles.ability").getString() + "  " + text("domain") + "  " + me.energy() + "/200";
        if (me.counter()>0) prompt = text("black");
        center(g, hint + "     ·     " + prompt, x, h-46, me.counter()>0 ? 0xffffcf50 : PAPER);
    }
    private static void bars(GuiGraphics g, Actor a, int x, int width, int color, boolean self) {
        var font = Minecraft.getInstance().font;
        g.fill(x,6,x+width,32,0xc6110c18);
        String title = Component.translatable("announcement.star.role." + (a.sukuna()?"sukuna":"gojo")).getString();
        if (font.width(title) + 60 > width) title = font.plainSubstrByWidth(title, width-60);
        g.drawString(font, (self ? "◆ " : "") + title, x+3,9,color);
        String hp = a.hp() + " / 180";
        g.drawString(font,hp,x+width-3-font.width(hp),9,PAPER);
        g.fill(x+2,20,x+width-2,25,0xff483a40);
        g.fill(x+2,20,x+2+(width-4)*a.hp()/180,25,color);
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
    private static void comic(GuiGraphics g, float t, int w, int h) {
        int mid = w/2;
        int close = (int)(h * .5 * DomainMesh.smooth(t/11));
        if (t < 12) {
            g.fill(0,0,w,close,INK); g.fill(0,h-close,w,h,INK);
            for (int i=1;i<5;i++) g.fill(w*i/5-2,0,w*i/5+2,h,INK);
            return;
        }
        double zoom = DomainMesh.smooth((t-64)/29);
        int split = (int)(mid * DomainMesh.smooth((t-88)/12));
        g.enableScissor(0,0,w,h);
        int pageH = (int)Math.min(h*.93, w*.59), pageW = pageH*800/992, top = (h-pageH)/2;
        if (t < 65) {
            g.fill(0,0,w,h,INK);
            int slide = (int)((1-DomainMesh.smooth((t-12)/12))*pageW);
            g.blit(LEFT,mid-pageW-slide,top,pageW,pageH,0,0,800,992,800,992);
            g.blit(RIGHT,mid+slide,top,pageW,pageH,0,0,800,992,800,992);
            for (int i=0;i<14;i++) g.fill(mid-i,top,mid+i+1,top+pageH,0x1305000b);
            if (t>20 && t<44) curl(g, mid,top,pageW,pageH,(t-20)/24);
        }
        if (t >= 60) {
            int pw = (int)(mid*(.56+.75*zoom)), ph = (int)(h*(.34+.87*zoom));
            for (int side : new int[]{-1,1}) {
                int start = mid+side*split;
                g.fill(side<0?0:start,0,side<0?start:w,h,INK);
                g.blit(CITY,side<0?start-pw:start,(h-ph)/2,pw,ph,side<0?0:528,0,528,448,1056,448);
                g.fill(start-1,0,start+1,h,side<0?RED:BLUE);
            }
            if (t < 89) {
                g.pose().pushPose(); g.pose().translate(mid, h*.52,0);
                float scale = (float)Math.min(2.6, w*.003+1.1+zoom*.4);
                g.pose().scale(scale,scale,1);
                String name = text("title"); int size = Minecraft.getInstance().font.width(name)/2+7;
                g.fill(-size,-8,size,8,INK); center(g,name,0,-4,PAPER); g.pose().popPose();
            }
        }
        g.disableScissor();
    }
    // 用弯曲的窄条连续采样纸背，折线扫过书脊时切换正反面。
    private static void curl(GuiGraphics g, int x, int y, int w, int h, float t) {
        g.flush();
        RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
        RenderSystem.setShaderTexture(0,t<.5f?RIGHT:LEFT);
        RenderSystem.disableCull();
        try {
            Matrix4f m = g.pose().last().pose();
            var b = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
            for (int i=0;i<40;i++) for (int corner=0;corner<4;corner++) {
                float u = (i+(corner>1?1:0))/40f, v = corner==1||corner==2 ? 1:0;
                double f = Math.sin(t*Math.PI), a = Math.PI*t + .72*f*(u-.5);
                float px = x+(float)(w*u*Math.cos(a));
                float py = (float)(y+h*v+(v-.5)*h*.16*Math.sin(a)*u - w*.13*Math.sin(u*Math.PI)*f);
                int c = (int)(250-95*Math.sin(a)*Math.sin(a));
                b.addVertex(m,px,py,2).setUv(t<.5f?u:1-u,v).setColor(c,c,c,255);
            }
            BufferUploader.drawWithShader(b.buildOrThrow());
        } finally { RenderSystem.enableCull(); }
    }
}
