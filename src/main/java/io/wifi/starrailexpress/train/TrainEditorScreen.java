package io.wifi.starrailexpress.train;

import io.wifi.starrailexpress.client.gui.widget.SreButton;
import io.wifi.starrailexpress.train.TrainEditorPayload.*;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import java.util.List;
import static io.wifi.starrailexpress.train.TrainEditorClient.*;

final class TrainEditorScreen extends Screen {
    private final OpenEditorS2C source;
    private final boolean assembly;
    private int style,kind,left,top,scroll;
    private Direction direction=Direction.SOUTH;
    private String number,name;
    private Component info=Component.empty();
    private boolean confirm,overwrite;
    private List<String> names=List.of(),summaries=List.of();
    private EditBox nameBox;
    private SreButton place,save;
    private static Component tr(String id) { return Component.translatable("train.sre."+id); }
    TrainEditorScreen(OpenEditorS2C source) {
        super(tr(source.mode()==1 ? "assembly" : "structure"));
        this.source=source;
        assembly=source.mode()==1;
        style=source.style(); kind=source.kind(); number=Integer.toString(assembly ? source.cars() : source.length());
        direction=source.facing(); name=source.name();
        if (bounds!=null) info=bounds.summary();
    }
    private SreButton button(int x,int y,int w,Component label,Runnable click) {
        return addRenderableWidget(SreButton.create(label,b->click.run()).bounds(left+x,top+y,w,18).build());
    }
    private void dirty() { clear(); confirm=overwrite=false; message(Component.empty()); }
    @Override protected void init() {
        left=(width-294)/2; top=(height-212)/2;
        button(0,18,95,tr("style"+style),()->{style=(style+1)%3; dirty(); rebuildWidgets();});
        button(99,18,95,assembly ? Component.translatable("train.sre."+direction.getName()) : tr("kind"+kind),()->{
            if (assembly) direction=direction.getClockWise(); else kind=(kind+1)%3;
            dirty(); rebuildWidgets();
        });
        var size=addRenderableWidget(new EditBox(font,left+254,top+19,39,16,tr(assembly?"cars":"length")));
        size.setMaxLength(3); size.setFilter(s->s.matches("[0-9]*")); size.setValue(number);
        size.setResponder(s->{number=s;dirty();});
        if (!assembly) {
            button(0,41,22,Component.literal("<"),()->cycle(-1));
            button(272,41,22,Component.literal(">"),()->cycle(1));
            nameBox=addRenderableWidget(new EditBox(font,left+27,top+42,240,16,tr("name")));
            nameBox.setHint(tr("name")); nameBox.setMaxLength(48); nameBox.setValue(name);
            nameBox.setResponder(s->{name=s; dirty();});
            button(0,64,96,tr("box"),()->send(Action.PREVIEW_BOUNDS));
            button(99,64,96,tr("unbind"),()->send(Action.CLEAR_BINDINGS));
            save=button(198,64,96,tr("save"),()->{
                if (names.contains(name) && !overwrite) { overwrite=true; return; }
                send(Action.SAVE_STRUCTURE); overwrite=false;
            });
            send(Action.SYNC);
        }
        button(0,87,96,tr("preview"),()->send(assembly?Action.PREVIEW_ASSEMBLE:Action.PREVIEW_SAVED));
        button(99,87,96,tr("cancel"),()->send(Action.CLEAR_PREVIEW));
        place=button(198,87,96,tr("place"),()->{
            if (!ready || bounds==null) return;
            if (!confirm) { confirm=true; message(tr("warning")); return; }
            send(Action.PLACE); confirm=false; clear();
        });
    }
    private void cycle(int step) {
        if (names.isEmpty()) return;
        int i=names.indexOf(name);
        int next=Math.floorMod((i<0 && step<0 ? 0 : i)+step,names.size());
        nameBox.setValue(names.get(next)); message(Component.literal(summaries.get(next)));
    }
    void list(StructureListS2C a) {
        if (a.style()!=style || a.kind()!=kind) return;
        names=a.names(); summaries=a.summaries();
    }
    void message(Component text) { info=text; scroll=0; }
    private void send(Action action) {
        long token=bounds==null ? 0 : bounds.token();
        if (action!=Action.SYNC && action!=Action.PLACE && action!=Action.CLEAR_BINDINGS) dirty();
        int n=number.isEmpty()?0:Integer.parseInt(number);
        ClientPlayNetworking.send(new ActionC2S(action,source.pos(),style,kind,assembly?24:n,assembly?n:5,name,direction,token,action==Action.PLACE && confirm));
    }
    @Override public boolean mouseScrolled(double x,double y,double horizontal,double vertical) {
        scroll=Mth.clamp(scroll-(int)Math.signum(vertical),0,Math.max(0,font.split(info,288).size()-6)); return true;
    }
    @Override public void renderBackground(GuiGraphics g,int x,int y,float delta) {
        g.fill(left-6,top-5,left+300,top+216,0xe6152030);
    }
    @Override public void render(GuiGraphics g,int x,int y,float delta) {
        place.active=ready && bounds!=null;
        place.setMessage(tr(confirm?"confirm":"place"));
        if (save!=null) save.setMessage(tr(overwrite?"overwrite":"save"));
        super.render(g,x,y,delta);
        g.drawString(font,title,left,top+3,0xff8ee6ec);
        g.drawString(font,tr(assembly?"cars":"length"),left+200,top+23,0xffe0e7f2);
        if (assembly) g.drawWordWrap(font,tr("assemblyHint"),left,top+48,290,0xffbcd6e4);
        g.drawString(font,assembly ? tr("ghostHint") : Component.translatable("train.sre.count",names.size(),rooms.size()),left,top+113,0xff8ee6ec);
        var lines=font.split(info,288);
        for (int i=0;i<6 && i+scroll<lines.size();i++) g.drawString(font,lines.get(i+scroll),left,top+129+i*10,0xfff5f7fc);
        g.drawString(font,tr("close"),left,top+199,0xffbdc4cf);
    }
    @Override public boolean isPauseScreen() { return false; }
}
