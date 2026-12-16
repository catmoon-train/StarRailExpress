package org.agmas.noellesroles.game.modes.breach.client;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.agmas.noellesroles.game.modes.breach.BreachNet;
import org.agmas.noellesroles.game.modes.breach.BreachNet.Agent;
import org.agmas.noellesroles.game.modes.breach.BreachNet.Action;
import org.lwjgl.glfw.GLFW;

import java.util.BitSet;
import static org.agmas.noellesroles.game.modes.breach.client.BreachClient.*;

/** 客户端只预览，队伍占用和锁定状态均以服务端名单为准。 */
final class DraftScreen extends Screen {
    private static final int W=520, H=280, MINT=0xff73f7da, MUTED=0xff9cacc2;
    private static final Agent[] AGENTS = Agent.values();
    private final BitSet taken = new BitSet();
    private int selected;
    private float yaw = -19;
    DraftScreen() {
        super(Component.translatable("breach.draft"));
        selected = state.getInt("agent");
    }
    @Override public boolean isPauseScreen() { return false; }
    @Override public boolean shouldCloseOnEsc() { return false; }
    private float scale() { return Math.min(2f, Math.min((width-8f)/W,(height-8f)/H)); }
    private double local(double x, int actual, int ref) { return (x-actual/2.0)/scale()+ref/2.0; }
    private int pick(double mx, double my) {
        double x=local(mx,width,W)-12, y=local(my,height,H)-43;
        if (x >= 330 && x < 492 && y >= 195 && y < 224) return AGENTS.length;
        if (x<0 || y<0 || x>=300 || y>=150 || x%60>=56 || y%75>=70) return -1;
        return (int)(x/60)+5*(int)(y/75);
    }
    private void choose(int id) {
        if (!active() || state.getBoolean("locked") || id<0 || taken.get(id)) return;
        if (id == AGENTS.length) {
            if (!taken.get(Agent.DRAFT.indexOf(AGENTS[selected]))) send(Action.LOCK,selected);
        } else {
            selected=Agent.DRAFT.get(id).ordinal();
            send(Action.SELECT,selected);
        }
    }
    @Override public boolean mouseClicked(double x,double y,int button) {
        if (button != 0) return false;
        choose(pick(x,y));
        return true;
    }
    @Override public boolean mouseDragged(double x,double y,int button,double dx,double dy) {
        if (button == 0 && local(x,width,W) > 320) { yaw += (float)dx / scale()*1.6f; return true; }
        return false;
    }
    @Override public boolean keyPressed(int key,int scan,int mods) {
        if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) { choose(AGENTS.length); return true; }
        if (key>=GLFW.GLFW_KEY_0 && key<=GLFW.GLFW_KEY_9) { choose((key-GLFW.GLFW_KEY_0+9)%10); return true; }
        return super.keyPressed(key,scan,mods);
    }
    private static Component text(String key) { return Component.translatable("breach."+key); }
    @Override public void render(GuiGraphics g,int mx,int my,float partial) {
        if (!active() || minecraft.player == null) return;
        String self = minecraft.player.getStringUUID();
        boolean locked = lineup.getCompound(self).getBoolean("locked");
        if (locked) selected = lineup.getCompound(self).getInt("agent");
        int hover=pick(mx,my), ticks=state.getInt("time");
        Agent current = AGENTS[selected];
        g.fillGradient(0,0,width,height,0xfa06101e,0xf2122637);
        g.pose().pushPose();
        g.pose().translate(width/2f,height/2f,0);
        g.pose().scale(scale(),scale(),1);
        g.pose().translate(-W/2f,-H/2f,0);
        g.fill(0,0,W,H,0xff0b1828);
        g.fill(0,0,W*ticks/600,2,ticks<100?0xffff655e:MINT);
        g.drawString(font,title,12,15,MINT);
        g.drawString(font,text(state.getBoolean("attack")?"attack":"defend"),180,15,MUTED);
        g.drawString(font,(ticks+19)/20+" s",267,15,-1);
        g.fillGradient(324,9,512,271,0xff243348,0xff111f30);
        g.drawCenteredString(font,text("agent."+selected).getString()+"  /  "+Component.translatable(current.role.key).getString()+"  /  HP "+BreachNet.MAX_HP,418,18,current.color);
        int detail = 0;
        double px = local(mx,width,W), py = local(my,height,H);
        if (px >= 332 && px < 504 && py >= 151 && py < 196) detail = (int)((py-151)/15);
        for (int slot=0; slot<current.skills.size(); slot++) {
            var skill = current.skills.get(slot);
            int y = 151 + 15*slot;
            g.fill(332,y,504,y+14,detail == slot ? 0xff314961 : 0xff162739);
            String label = "[" + key(slot) + "] " + Component.translatable(skill.key).getString();
            g.drawString(font,font.plainSubstrByWidth(label,105),336,y+3,detail == slot ? current.color : -1);
            String price = skill.smoke() ? "1 + $"+org.agmas.noellesroles.game.modes.breach.SkillStock.EXTRA_SMOKE_COST
                    : slot == 0 ? text("free").getString() : "$"+skill.cost+" x"+skill.limit;
            g.drawString(font,price,499-font.width(price),y+3,MUTED);
        }
        g.drawWordWrap(font,Component.translatable(current.skills.get(detail).key+".hint"),335,201,166,0xffd4e4ed);
        g.drawString(font,text("squad"),12,198,MINT);
        taken.clear();
        int[] assigned = new int[BreachNet.Role.values().length];
        int index = 0;
        for (String key : lineup.getAllKeys().stream().sorted().toList()) {
            var row=lineup.getCompound(key);
            int id=row.getInt("agent");
            boolean ready=row.getBoolean("locked");
            if (ready && row.getBoolean("online")) assigned[AGENTS[id].role.ordinal()]++;
            if (!key.equals(self) && ready) taken.set(Agent.DRAFT.indexOf(AGENTS[id]));
            if (index < 10) {
                int x=12+(index/5)*150,y=211+(index%5)*12;
                g.fill(x,y,x+3,y+8,AGENTS[id].color);
                String name=font.plainSubstrByWidth(row.getString("name"),64);
                g.drawString(font,name,x+6,y,row.getBoolean("online") ? key.equals(self)?MINT:-1 : MUTED);
                String member = text("agent."+id).getString()+" / "+Component.translatable(AGENTS[id].role.key).getString();
                g.drawString(font,font.plainSubstrByWidth(member,60),x+76,y,ready ? AGENTS[id].color : MUTED);
                if (ready) g.drawString(font,"+",x+137,y,MINT);
            }
            index++;
        }
        if (taken.cardinality()==AGENTS.length) taken.clear();
        for (var role : BreachNet.Role.values()) {
            int column = role.ordinal(), count = assigned[column];
            String status = Component.translatable(role.key).getString() + (count == 0 ? "  -" : "  +"+count);
            g.drawCenteredString(font,status,40+60*column,29,count == 0 ? 0xffffc576 : MINT);
        }
        for (int i=0;i<AGENTS.length;i++) {
            int x=12+i%5*60,y=43+i/5*75;
            Agent card = Agent.DRAFT.get(i);
            int color=card.color;
            boolean blocked=taken.get(i);
            g.fillGradient(x,y,x+56,y+70,(color&0xffffff)|0x49000000,0xff152539);
            g.fill(x,y,x+56,y+2,color);
            if (card==current || hover==i) g.renderOutline(x,y,56,70,card==current?color:-1);
            g.drawString(font,""+((i+1)%10),x+3,y+5,MUTED);
            BreachIcons.agent(g,card.ordinal(),x+47,y+10,12,color);
            g.drawCenteredString(font,text("agent."+card.ordinal()),x+28,y+54,blocked?MUTED:-1);
        }
        AgentRenderer.previews(g, () -> {
            for (int i=0;i<AGENTS.length;i++) AgentRenderer.preview(g,Agent.DRAFT.get(i),40+i%5*60,72+i/5*75,48,-15,true);
            AgentRenderer.preview(g,current,418,87,51,yaw,false);
        });
        g.pose().pushPose();
        g.pose().translate(0,0,200);
        for (int i=taken.nextSetBit(0);i>=0;i=taken.nextSetBit(i+1)) {
            int x=12+i%5*60,y=43+i/5*75;
            g.fill(x,y,x+56,y+70,0xb4060d17);
            g.drawCenteredString(font,text("taken"),x+28,y+31,-1);
        }
        g.pose().popPose();
        boolean blocked=taken.get(Agent.DRAFT.indexOf(current));
        g.fill(342,238,504,267,locked || blocked ? 0xff354657 : hover==AGENTS.length ? -1 : current.color);
        g.drawCenteredString(font,text(locked?"waiting":blocked?"taken":"lock"),423,248,locked || blocked?-1:0xff102233);
        g.pose().popPose();
    }
}
