package org.agmas.noellesroles.wheelchair.client;

import com.google.gson.*;
import com.mojang.serialization.JsonOps;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import org.agmas.noellesroles.wheelchair.ChairData.*;
import org.agmas.noellesroles.wheelchair.ChairGuide;
import org.agmas.noellesroles.wheelchair.ChairManagement;
import org.lwjgl.glfw.GLFW;
import java.util.*;

final class ChairScreen extends Screen {
    final int entity;
    private final ChairPreview preview = new ChairPreview();
    private ChairManagement.View view;
    private JsonObject slots, catalog, draft;
    private String selected = "", draftId = "";
    private boolean advanced, awaiting, dragging;
    private int ticks, base, field, scroll;
    private int left, top, pane, right, bottom;
    private EditBox key, value;
    private List<String> choices = List.of();
    private static final String[] FIELDS = {"name","position","yaw","size","load","allow","deny","install","remove"};

    ChairScreen(ChairManagement.View view) {
        super(tr("title"));
        entity = view.entity();
        update(view);
    }
    private static Component tr(String key, Object... args) { return Component.translatable("chair." + key, args); }
    void update(ChairManagement.View next) {
        boolean reset = view == null || next.editable() != view.editable() || awaiting || (!advanced && next.revision() != base);
        var json = JsonParser.parseString(next.json()).getAsJsonObject();
        slots = json.getAsJsonObject("slots");
        catalog = json.getAsJsonObject("catalog");
        view = next;
        if (!slots.has(selected)) { selected = slots.keySet().stream().findFirst().orElse(""); reset = true; }
        if (reset) {
            awaiting = false;
            loadDraft();
            if (minecraft != null) rebuildWidgets();
        }
    }
    private void loadDraft() {
        base = view.revision();
        draftId = selected;
        draft = slots.has(selected) ? slots.getAsJsonObject(selected).getAsJsonObject("spec").deepCopy()
            : JsonParser.parseString("{\"name\":\"slot\",\"position\":[0,0.5,0.48],\"yaw\":0,\"size\":0.34,\"load\":3,\"allow\":[],\"install\":{\"ticks\":40},\"remove\":{\"ticks\":60}}").getAsJsonObject();
        if (!draft.has("deny")) draft.add("deny",new JsonArray());
        var spec = SlotSpec.CODEC.parse(JsonOps.INSTANCE,draft).getOrThrow();
        var allowed = new ArrayList<String>();
        allowed.add("");
        catalog.keySet().stream().filter(id -> spec.accepts(ResourceLocation.parse(id),
                ModuleDefinition.CODEC.parse(JsonOps.INSTANCE,catalog.get(id)).getOrThrow())).sorted().forEach(allowed::add);
        choices = List.copyOf(allowed);
        scroll = 0;
    }
    private void select(String id) { selected = id; loadDraft(); rebuildWidgets(); }
    private void send(String action, String id, String data) {
        if (!view.editable() || awaiting || id.length()>48 || data.length()>4096) return;
        awaiting = true;
        ClientPlayNetworking.send(new ChairManagement.Request(entity,base,action,id,data));
    }
    private String installed() {
        var entry = slots.getAsJsonObject(selected);
        return entry != null && entry.has("module") ? entry.get("module").getAsString() : "";
    }
    private EditBox box(int x,int y,int w,String text,int max) {
        var widget = new EditBox(font,x,y,w,18,Component.empty());
        widget.setMaxLength(max); widget.setValue(text); widget.setEditable(view.editable());
        return addRenderableWidget(widget);
    }
    private void button(int x,int y,int w,Component name,Runnable click) {
        addRenderableWidget(Button.builder(name,b->click.run()).bounds(x,y,w,18).build());
    }
    @Override protected void init() {
        int w = Math.min(520,width-12), h = Math.min(260,height-12);
        left=(width-w)/2; right=left+w; top=(height-h)/2; bottom=top+h; pane=left+w/2;
        int x=pane+8, inner=right-x-8;
        key=null; value=null;
        if (view.editable()) button(x,top+6,inner,advanced?tr("modules"):tr("layout"),()->{
            advanced=!advanced; loadDraft(); rebuildWidgets();
        });
        button(x,top+30,inner,ChairGuide.name(draft.get("name").getAsString()),()->{
            var ids=new ArrayList<>(slots.keySet());
            if (!ids.isEmpty()) select(ids.get((ids.indexOf(selected)+1)%ids.size()));
        });
        if (advanced && view.editable()) {
            key=box(x,top+64,inner,draftId,48);
            key.setResponder(text->draftId=text);
            button(x,top+86,inner,tr("field."+FIELDS[field]),()->{
                if (remember()) { field=(field+1)%FIELDS.length; rebuildWidgets(); }
            });
            value=box(x,top+108,inner,field==0?draft.get("name").getAsString():draft.get(FIELDS[field]).toString(),2048);
            button(x,top+132,inner/2,tr("save"),()->{if(remember()) send("slot",draftId,draft.toString());});
            button(x+inner/2,top+132,inner-inner/2,tr("delete"),()->send("delete",selected,""));
        } else if (view.editable() && catalog.has(installed())) {
            var current=slots.getAsJsonObject(selected);
            String kind=catalog.getAsJsonObject(installed()).get("behavior").getAsString();
            if (kind.equals("battery") || kind.equals("cargo")) {
                value=box(x,bottom-26,inner,current.get(kind.equals("cargo")?"capacity":"charge").getAsString(),6);
            }
        }
    }
    private JsonObject parsedDraft() {
        if (value==null || !advanced) return draft;
        JsonObject candidate=draft.deepCopy();
        if(field==0) candidate.addProperty("name",value.getValue());
        else candidate.add(FIELDS[field],JsonParser.parseString(value.getValue()));
        return SlotSpec.CODEC.parse(JsonOps.INSTANCE,candidate).result().isPresent()?candidate:null;
    }
    private boolean remember() {
        try { var valid=parsedDraft(); if(valid!=null){ draft=valid; return true; } }
        catch(RuntimeException ignored) {}
        minecraft.player.displayClientMessage(tr("invalid"),true); return false;
    }
    private int rows() { return Math.max(1,(bottom-top-116)/20); }
    private int hovered(double mx,double my) {
        if(advanced || mx<pane+8 || mx>=right-8 || my<top+56 || my>=top+56+20*rows()) return -1;
        int i=scroll+(int)((my-top-56)/20);
        return i<choices.size()?i:-1;
    }
    @Override public boolean mouseClicked(double x,double y,int b) {
        if (b==0 && x>left && x<pane && y>top+24 && y<bottom-18) {
            String hit=preview.pick(x,y);
            if(hit!=null) select(hit);
            dragging=true; return true;
        }
        int i=hovered(x,y);
        if(b==0 && i>=0 && view.editable() && slots.has(selected)) {
            String id=choices.get(i);
            if(!id.equals(installed())) send(id.isEmpty()?"remove":"install",selected,id);
            return true;
        }
        return super.mouseClicked(x,y,b);
    }
    @Override public boolean mouseDragged(double x,double y,int b,double dx,double dy) {
        if(dragging && b==0){preview.yaw-=(float)dx; preview.pitch=net.minecraft.util.Mth.clamp(preview.pitch+(float)dy,-55,70); return true;}
        return super.mouseDragged(x,y,b,dx,dy);
    }
    @Override public boolean mouseReleased(double x,double y,int b) { dragging=false; return super.mouseReleased(x,y,b); }
    @Override public boolean mouseScrolled(double x,double y,double horizontal,double vertical) {
        if(!advanced && x>=pane && y>=top+50 && y<bottom-34){
            scroll=net.minecraft.util.Mth.clamp(scroll-(int)Math.signum(vertical),0,Math.max(0,choices.size()-rows()));return true;
        }
        return super.mouseScrolled(x,y,horizontal,vertical);
    }
    @Override public boolean keyPressed(int code,int scan,int mods) {
        if(value!=null && value.isFocused() && (code==GLFW.GLFW_KEY_ENTER || code==GLFW.GLFW_KEY_KP_ENTER)){
            if(advanced){if(remember())send("slot",draftId,draft.toString());}
            else send("charge",selected,value.getValue());
            return true;
        }
        return super.keyPressed(code,scan,mods);
    }
    @Override public void tick() {
        if(++ticks%10==0 && !awaiting) ClientPlayNetworking.send(new ChairManagement.Request(entity,base,"refresh","",""));
    }
    @Override public void onClose(){ClientPlayNetworking.send(new ChairManagement.Request(entity,base,"close","",""));super.onClose();}
    @Override public boolean isPauseScreen(){return false;}
    @Override public void renderBackground(GuiGraphics g,int mx,int my,float delta){
        super.renderBackground(g,mx,my,delta);
        g.fillGradient(left,top,right,bottom,0xf0201914,0xf00e1216);
        g.renderOutline(left,top,right-left,bottom-top,0xff8b6914);
    }
    @Override public void render(GuiGraphics g,int mx,int my,float delta) {
        super.render(g,mx,my,delta);
        g.drawString(font,view.editable()?title:tr("readonly"),left+8,top+10,0xfff5e8c8);
        int hover=hovered(mx,my);
        JsonObject geometry=draft;
        if(advanced) try { var valid=parsedDraft(); if(valid!=null)geometry=valid; }catch(RuntimeException ignored){}
        preview.render(g,left+2,top+22,pane-left-4,bottom-top-42,slots,catalog,selected,geometry,
                view.editable() && hover>=0?choices.get(hover):null);
        g.drawString(font,tr("preview.gesture"),left+7,bottom-15,0xffc6bba4);
        if(advanced){g.drawString(font,tr("slot_id"),pane+8,top+52,0xffddd4bb);return;}
        for(int row=0;row<rows() && row+scroll<choices.size();row++){
            int i=row+scroll, y=top+56+row*20;
            String id=choices.get(i);
            boolean active=id.equals(installed());
            g.fill(pane+8,y,right-8,y+19,active?0xff594a30:i==hover?0xff403c34:0xff252525);
            Component label=tr("empty");
            if(!id.isEmpty()){
                var icon=new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse(catalog.getAsJsonObject(id).get("icon").getAsString())));
                g.renderItem(icon,pane+10,y+1);
                label=Component.translatableWithFallback("chair.module."+id.replace(':','.'),id);
            }
            g.drawString(font,font.plainSubstrByWidth(label.getString(),right-pane-38),pane+31,y+5,active?0xffffd47c:0xffeee7d7);
        }
        var current=slots.getAsJsonObject(selected);
        if(current!=null && current.has("module")){
            var status=tr("state",current.get("module").getAsString(),current.get("charge").getAsInt(),current.get("cargo").getAsInt());
            g.drawString(font,font.plainSubstrByWidth(status.getString(),pane-left-12),left+7,top+23,0xffd5cbb6);
        }
        if(value!=null)g.drawString(font,tr("preview.value"),pane+8,bottom-38,0xffddd4bb);
    }
}
