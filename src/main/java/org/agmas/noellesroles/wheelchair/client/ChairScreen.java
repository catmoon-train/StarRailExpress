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
    private String selected = "";
    private boolean advanced, awaiting, dragging;
    private int ticks, base, scroll;
    private final Map<String,EditBox> fields = new LinkedHashMap<>();
    private int dragButton = -1;
    private String pendingSlot;
    private int left, top, pane, right, bottom;
    private EditBox value;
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
        if (pendingSlot != null && slots.has(pendingSlot)) {
            selected=pendingSlot; pendingSlot=null; reset=true;
        }
        if (!slots.has(selected)) { selected = slots.keySet().stream().findFirst().orElse(""); reset = true; }
        if (reset) {
            awaiting = false;
            loadDraft();
            if (minecraft != null) rebuildWidgets();
        }
    }
    private void loadDraft() {
        base = view.revision();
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
        fields.clear(); value=null;
        button(x,top+6,inner,advanced?tr("modules"):tr("layout"),()->{
            advanced=!advanced; loadDraft(); rebuildWidgets();
        });
        button(x,top+30,inner,ChairGuide.name(draft.get("name").getAsString()),()->{
            var ids=new ArrayList<>(slots.keySet());
            if (!ids.isEmpty()) select(ids.get((ids.indexOf(selected)+1)%ids.size()));
        });
        if (advanced) {
            int col=(inner-4)/2;
            for(int i=0;i<FIELDS.length;i++){
                String f=FIELDS[i];
                EditBox widget=box(x+(i%2)*(col+4),top+63+(i/2)*27,col,
                        f.equals("name")?draft.get(f).getAsString():draft.get(f).toString(),2048);
                fields.put(f,widget);
            }
            if (!view.editable()) return;
            int third=inner/3;
            button(x,bottom-22,third,tr("new_mount"),()->{
                int n=1;
                String prefix = hasShiftDown() && !installed().isEmpty() ? selected + "/" : "";
                while(slots.has(prefix+"mount_"+n)) n++;
                pendingSlot=prefix+"mount_"+n;
                JsonObject fresh=draft.deepCopy(); fresh.addProperty("name",pendingSlot);
                var position=fresh.getAsJsonArray("position");
                double y=position.get(1).getAsDouble();
                position.set(1,new JsonPrimitive(y>2 ? y-.18 : y+.18));
                send("slot",pendingSlot,fresh.toString());
            });
            button(x+third,bottom-22,third,tr("apply_mount"),()->{if(remember())send("slot",selected,draft.toString());});
            button(x+2*third,bottom-22,inner-2*third,tr("delete"),()->send("delete",selected,""));
        } else if (view.editable() && catalog.has(installed())) {
            var current=slots.getAsJsonObject(selected);
            String kind=catalog.getAsJsonObject(installed()).get("behavior").getAsString();
            if (kind.equals("battery") || kind.equals("cargo")) {
                value=box(x,bottom-26,inner,current.get(kind.equals("cargo")?"capacity":"charge").getAsString(),6);
            }
        }
    }
    private JsonObject parsedDraft() {
        if (!advanced) return draft;
        JsonObject candidate=draft.deepCopy();
        for (var entry:fields.entrySet()) {
            String text=entry.getValue().getValue();
            if(entry.getKey().equals("name")) candidate.addProperty("name",text);
            else candidate.add(entry.getKey(),JsonParser.parseString(text));
        }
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
        if ((b==0 || b==1) && x>left && x<pane && y>top+24 && y<bottom-18) {
            String hit=preview.pick(x,y);
            if(hit!=null && !hit.equals(selected)) select(hit);
            dragButton=advanced && view.editable() && hit!=null ? b : -1;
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
        if(dragging && dragButton==b){
            try {
                if(b==1){
                    var box=fields.get("yaw");
                    box.setValue(String.valueOf(net.minecraft.util.Mth.wrapDegrees(Double.parseDouble(box.getValue())+dx)));
                } else {
                    var box=fields.get("position");
                    var pos=JsonParser.parseString(box.getValue()).getAsJsonArray();
                    var move=preview.displacement(dx,dy);
                    pos.set(0,new JsonPrimitive(pos.get(0).getAsDouble()+move.x));
                    pos.set(1,new JsonPrimitive(pos.get(1).getAsDouble()+move.y));
                    pos.set(2,new JsonPrimitive(pos.get(2).getAsDouble()+move.z));
                    box.setValue(pos.toString());
                }
            } catch (RuntimeException ignored) {}
            return true;
        }
        if(dragging && b==0){preview.yaw-=(float)dx; preview.pitch=net.minecraft.util.Mth.clamp(preview.pitch+(float)dy,-55,70); return true;}
        return super.mouseDragged(x,y,b,dx,dy);
    }
    @Override public boolean mouseReleased(double x,double y,int b) { dragging=false; dragButton=-1; return super.mouseReleased(x,y,b); }
    @Override public boolean mouseScrolled(double x,double y,double horizontal,double vertical) {
        if(!advanced && x>=pane && y>=top+50 && y<bottom-34){
            scroll=net.minecraft.util.Mth.clamp(scroll-(int)Math.signum(vertical),0,Math.max(0,choices.size()-rows()));return true;
        }
        return super.mouseScrolled(x,y,horizontal,vertical);
    }
    @Override public boolean keyPressed(int code,int scan,int mods) {
        if(value!=null && value.isFocused() && (code==GLFW.GLFW_KEY_ENTER || code==GLFW.GLFW_KEY_KP_ENTER)){
            if(advanced){if(remember())send("slot",selected,draft.toString());}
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
        g.drawString(font,tr(advanced?"mount_gesture":"preview.gesture"),left+7,bottom-15,0xffc6bba4);
        if(advanced){
            int col=(right-pane-20)/2;
            for(int i=0;i<FIELDS.length;i++)
                g.drawString(font,font.plainSubstrByWidth(tr("field."+FIELDS[i]).getString(),col),pane+8+(i%2)*(col+4),top+53+(i/2)*27,0xffddd4bb);
            return;
        }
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
            var status=tr("mount_weight",current.get("weight").getAsInt(),draft.get("load").getAsInt()).copy().append("  ").append(tr("state",current.get("module").getAsString(),current.get("charge").getAsInt(),current.get("cargo").getAsInt()));
            g.drawString(font,font.plainSubstrByWidth(status.getString(),pane-left-12),left+7,top+23,0xffd5cbb6);
        }
        if(value!=null)g.drawString(font,tr("preview.value"),pane+8,bottom-38,0xffddd4bb);
    }
}
