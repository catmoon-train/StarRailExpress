package org.agmas.noellesroles.game.modes.breach.client;

import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.game.modes.breach.TacticalPing;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/** 仅接收服务端转发的同队标点，不绑定实体，也不跟踪目标移动。 */
final class TeamPings {
    private record Mark(TacticalPing type, Vec3 pos, String name, int expires) {}
    private static final Map<UUID, Mark> marks = new LinkedHashMap<>();
    private static int ticks;

    static void clear() { marks.clear(); ticks = 0; }
    static void tick() {
        ticks++;
        if (!marks.isEmpty()) marks.values().removeIf(m -> ticks >= m.expires);
    }
    static void receive(CompoundTag data) {
        if (!BreachClient.active() || !data.hasUUID("owner")) return;
        UUID owner = data.getUUID("owner");
        if (!data.contains("type")) {
            marks.remove(owner);
            return;
        }
        int id = data.getInt("type");
        if (id < 0 || id >= TacticalPing.values().length) return;
        var type = TacticalPing.values()[id];
        var pos = new Vec3(data.getDouble("x"), data.getDouble("y"), data.getDouble("z"));
        marks.put(owner, new Mark(type,pos,data.getString("name"),ticks+TacticalPing.LIFE));
        float pitch = type == TacticalPing.DANGER ? .72f : 1.42f;
        var event = BreachClient.sound(type == TacticalPing.DANGER ? "danger" : "ping");
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(event, pitch, .55f));
    }

    static void radar(GuiGraphics g, int left, int top, double scale, boolean expanded) {
        var font = Minecraft.getInstance().font;
        for (var m : marks.values()) {
            int x = 6+(int)((m.pos.x-left)*scale), y = 6+(int)((m.pos.z-top)*scale);
            int r = expanded ? 6 : 3;
            int pulse = r+1+(m.expires-ticks)%12/4;
            g.renderOutline(x-pulse,y-pulse,2*pulse+1,2*pulse+1,0x8f000000 | (m.type.color&0xffffff));
            g.fill(x-r,y-r,x+r+1,y+r+1,0xff07131e);
            g.renderOutline(x-r,y-r,2*r+1,2*r+1,m.type.color);
            if (expanded) g.drawCenteredString(font,m.type.symbol,x,y-4,m.type.color);
            else g.fill(x-1,y-1,x+2,y+2,m.type.color);
        }
    }

    static void render(WorldRenderContext ctx) {
        var mc = Minecraft.getInstance();
        var pose = ctx.matrixStack();
        if (!BreachClient.active() || marks.isEmpty() || pose == null || ctx.consumers() == null
                || mc.options.hideGui || mc.screen != null || SmokeAim.active()) return;
        var eye = ctx.camera().getPosition();
        for (var m : marks.values()) {
            double distance = eye.distanceTo(m.pos);
            Vec3 offset = m.pos.add(0,1.35,0).subtract(eye);
            if (offset.lengthSqr() < .25) continue;
            String label = m.type.symbol+"  "+Component.translatable(m.type.key).getString()+"  "+Math.round(distance)+"m";
            float scale = (float)Math.clamp(offset.length()*.0023,.009,.5);
            pose.pushPose();
            pose.translate(offset.x,offset.y,offset.z);
            pose.mulPose(ctx.camera().rotation());
            pose.scale(-scale,-scale,scale);
            mc.font.drawInBatch(label,-mc.font.width(label)/2f,-10,m.type.color,false,pose.last().pose(),ctx.consumers(),
                    Font.DisplayMode.SEE_THROUGH,0xb0081624,LightTexture.FULL_BRIGHT);
            mc.font.drawInBatch(m.name,-mc.font.width(m.name)/2f,1,0xffc0d9ea,false,pose.last().pose(),ctx.consumers(),
                    Font.DisplayMode.SEE_THROUGH,0x99081624,LightTexture.FULL_BRIGHT);
            pose.popPose();
        }
    }
}
