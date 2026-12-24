package org.agmas.noellesroles.game.roles.shinjuku.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.resources.ResourceLocation;
import org.agmas.noellesroles.Noellesroles;
import org.joml.Matrix4f;

import static org.agmas.noellesroles.game.roles.shinjuku.client.DomainMesh.hash;
import static org.agmas.noellesroles.game.roles.shinjuku.client.DomainMesh.smooth;

/** 五秒的开战跨页。只采样 SRELib 现有图，不加载视频，不转动玩家相机。 */
final class ShinjukuComic {
    private static final int INK=0xff0d0b14, PAPER=0xfff4edda, SCARLET=0xffec2547, ICE=0xff44cffa;
    private static final ResourceLocation LEFT=image("page0"), RIGHT=image("page1"),
            BLUE=image("blue"), CITY=image("city");
    private static final int CITY_PAGE = 448 * 800 / 992;

    private static ResourceLocation image(String name) {
        return Noellesroles.id("textures/shinjuku/" + name + ".png");
    }

    private static int ease(double t, int distance) { return (int)Math.round(smooth(t) * distance); }

    static void render(GuiGraphics g, float t, int w, int h, String title) {
        int mid=w/2;
        boolean quiet=ShinjukuClient.reduceFlash();
        g.enableScissor(0,0,w,h);
        try {
            if (t<7) {
                int close=ease(t/7, h/2+1);
                g.fill(0,0,w,close,INK); g.fill(0,h-close,w,h,INK);
                for (int i=1;i<=4;i++) g.fill(w*i/5-2,close,w*i/5+2,h-close,INK);
                return;
            }
            if (t<67) {
                g.fill(0,0,w,h,INK);
                int ph=(int)Math.min(h*.92, w*.58), pw=ph*800/992, top=(h-ph)/2;
                if (t>=20) {
                    // 书页下方叠纸和内侧压痕在翻动时仍留在原位。
                    for (int j=4;j>0;j--) g.fill(mid-pw-j,top+j,mid+pw+j,top+ph+j,(j&1)==1?0xff89796b:0xffd5c6a5);
                    // 底页必须是翻页前后的另一幅画，书脊两侧才不会同时出现重复的人物。
                    if (t<40) g.blit(CITY,mid-pw,top,pw,ph,528-CITY_PAGE,0,CITY_PAGE,448,1056,448);
                    else g.blit(LEFT,mid-pw,top,pw,ph,0,0,800,992,800,992);
                    if (t>=50) g.blit(CITY,mid,top,pw,ph,528,0,CITY_PAGE,448,1056,448);
                    else g.blit(RIGHT,mid,top,pw,ph,0,0,800,992,800,992);
                    for (int i=1;i<13;i++) g.fill(mid-i,top,mid+i,top+ph,0x1206000e);
                    if(t<40) turn(g,mid,top,pw,ph,(t-20)/20f,true,quiet);
                    if(t>=50) turn(g,mid,top,pw,ph,(t-50)/17f,false,quiet);
                }
                if (t<30) {
                    eye(g,w,h,t,true); eye(g,w,h,t,false);
                }
                if(t>40 && t<55) {
                    int reach=ease((t-40)/6, Math.min(mid-4, pw+9));
                    g.pose().pushPose();
                    g.pose().translate(mid,top+ph*.605,5);
                    g.fill(-reach,-2,reach,2,INK);
                    g.fill(-reach,-1,0,0,SCARLET); g.fill(0,0,reach,1,ICE);
                    if(reach>13) {
                        g.pose().mulPose(Axis.ZP.rotationDegrees(-7));
                        g.fill(-12,-9,12,9,INK); g.drawCenteredString(Minecraft.getInstance().font,"VS",0,-4,PAPER);
                    }
                    g.pose().popPose();
                }
                if (t<59) return;
            }
            int split=ease((t-87)/13,mid+2);
            int panelH=ease((t-59)/8,h/2+1);
            int halfWidth=Math.max(mid+1, (int)Math.ceil(h*528.0/448))+ease((t-67)/26,quiet?0:w/8);
            int height=halfWidth*448/528;
            g.enableScissor(0, Math.max(0,h/2-panelH), w, Math.min(h,h/2+panelH));
            g.pose().pushPose();
            try {
                g.pose().translate(0,0,3);
                for (int side=-1;side<=1;side+=2) {
                    int at=mid+side*split;
                    g.blit(CITY,side<0?at-halfWidth:at,(h-height)/2,halfWidth,height,side<0?0:528,0,528,448,1056,448);
                    g.fill(at-2,0,at+2,h,INK); g.fill(at-1,0,at+1,h,side<0?SCARLET:ICE);
                }
                if (t<90) {
                    if (!quiet) speedLines(g,w,h,t);
                    var font=Minecraft.getInstance().font;
                    float scale=(float)Math.min(w*.79/(font.width(title)+16),h*.012*(1+.21*(1-smooth((t-66)/6))));
                    g.pose().pushPose(); g.pose().translate(mid,h*.51,6);
                    g.pose().mulPose(Axis.ZP.rotationDegrees(-5)); g.pose().scale(scale,scale,1);
                    int r=font.width(title)/2+6;
                    g.fill(-r-4,-10,r,9,SCARLET); g.fill(-r,-8,r+5,11,ICE);
                    g.fill(-r-1,-9,r+1,9,INK); g.drawCenteredString(font,title,0,-4,PAPER);
                    g.pose().popPose();
                }
            } finally {
                g.pose().popPose();
                g.disableScissor();
            }
        } finally { g.disableScissor(); }
    }

    private static void eye(GuiGraphics g,int w,int h,float t,boolean red) {
        int side=red?-1:1;
        int height=(int)Math.min(h*.45,w*.235);
        int x=side*(ease((14-t+(red?0:3))/7,w+30) + ease((t-22)/8,w+30));
        int accent=red?SCARLET:ICE;
        g.pose().pushPose();
        g.pose().translate(w*.5+x,h*.5,4);
        g.pose().mulPose(Axis.ZP.rotationDegrees(-4));
        int y=red?-height-3:3, width=(int)(w*1.1);
        g.fill(-width/2,y-2,width/2,y+height+2,INK);
        // 直接从人物页取双眼，保留眉线和红瞳，不再让眉骨占满上半屏。
        if (red) {
            int crop=Math.max(88,Math.round(520f*height/width));
            g.blit(LEFT,-width/2,y,width,height,55,216-crop/2,520,crop,800,992);
        } else {
            int crop=Math.max(140,Math.round(1056f*height/width));
            g.blit(BLUE,-width/2,y,width,height,0,0,1056,crop,1056,280);
        }
        g.fill(-width/2,y-2,width/2,y,accent);
        g.fill(-width/2,y+height,width/2,y+height+2,accent);
        g.pose().popPose();
    }

    private static void speedLines(GuiGraphics g,int w,int h,float t) {
        g.flush();
        Matrix4f mat=g.pose().last().pose();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        RenderSystem.disableCull();
        try {
            var out=Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLES,DefaultVertexFormat.POSITION_COLOR);
            for (int i=0;i<88;i++) {
                double angle=i*2.399963, reach=.52+hash(i+31)*.41+.035*Math.sin(t*.34+i);
                float dx=(float)(w*.68*Math.cos(angle)),dy=(float)(h*.76*Math.sin(angle));
                int c=i%5==0?(dx<0?SCARLET:ICE):INK;
                out.addVertex(mat,w*.5f+dx,h*.5f+dy,4).setColor(c);
                out.addVertex(mat,w*.5f+dx-dy*.017f,h*.5f+dy+dx*.008f,4).setColor(c);
                out.addVertex(mat,(float)(w*.5+dx*reach),(float)(h*.5+dy*reach),4).setColor(c);
            }
            BufferUploader.drawWithShader(out.buildOrThrow());
        } finally { RenderSystem.enableCull(); }
    }

    private static void turn(GuiGraphics g,int x,int y,int w,int h,float progress,boolean first,boolean quiet) {
        double turn=smooth(progress), lift=Math.sin(turn*Math.PI);
        int shadow=(int)(w*Math.cos(turn*Math.PI));
        for (int i=0;i<8;i++) {
            int blur=(int)(lift*(3+i)*1.4);
            g.fill(x+Math.min(shadow,0)-blur,y+2,x+Math.max(shadow,0)+blur,y+h+3,0x1304010c);
        }
        g.flush();
        RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
        RenderSystem.setShaderTexture(0, first ? turn<.5?CITY:LEFT : turn<.5?RIGHT:CITY);
        RenderSystem.disableCull();
        try {
            Matrix4f m=g.pose().last().pose();
            var b=Tesselator.getInstance().begin(VertexFormat.Mode.QUADS,DefaultVertexFormat.POSITION_TEX_COLOR);
            for(int i=0;i<48;i++) for(int j=0;j<5;j++) for(int corner=0;corner<4;corner++) {
                float u=(i+(corner>1?1:0))/48f, v=(j+(corner==1||corner==2?1:0))/5f;
                double curl=lift*(quiet?.3:1),angle=turn*Math.PI+curl*(.82*(u-.5)+.25*(v-.5));
                double arch=Math.sin(angle)*u;
                float px=x+(float)(w*(u*Math.cos(angle)+.034*curl*Math.sin(Math.PI*u)));
                float py=y+(float)(h*(v+(v-.5)*.2*arch-.11*curl*Math.sin(u*Math.PI)));
                int shade=(int)(255-93*Math.sin(angle)*Math.sin(angle)-18*(1-u)*lift);
                float tex=turn<.5?u:1-u;
                if (!first && turn>=.5) tex=(528-CITY_PAGE+tex*CITY_PAGE)/1056f;
                if (first && turn<.5) tex=(528+tex*CITY_PAGE)/1056f;
                b.addVertex(m,px,py,2).setUv(tex,v).setColor(shade,shade,shade,255);
            }
            BufferUploader.drawWithShader(b.buildOrThrow());
        } finally { RenderSystem.enableCull(); }
    }
}
