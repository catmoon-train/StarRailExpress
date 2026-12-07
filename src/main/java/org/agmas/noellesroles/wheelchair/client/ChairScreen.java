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
    private int slotLimit;
    private int dragButton = -1;
    private String pendingSlot;
    private int left, top, pane, right, bottom;
    private Screen inventoryScreen;
    private ItemStack original;
    private boolean catalogDefault;
    private int inventorySlot;
    private boolean propertiesMode, mountEditor;
    private String mountOwner;
    private JsonObject vehicleSlots;
    private boolean editable() { return inventoryScreen!=null || view.editable(); }
    private JsonObject propertyValues;
    private ItemStack propertyIcon;
    private Component feedback = Component.empty();
    private List<String> choices = List.of();
    private static final String[] FIELDS = {"name","position","yaw","size","load","allow","deny","install","remove","size_range"};

    ChairScreen(ChairManagement.View view) {
        super(tr("title"));
        entity = view.entity();
        update(view);
    }
    ChairScreen(Screen parent,ItemStack stack,boolean catalogDefault,int inventorySlot) {
        super(stack.getHoverName());
        entity=-1;
        inventoryScreen=parent;
        original=stack.copy();
        this.catalogDefault=catalogDefault;
        this.inventorySlot=inventorySlot;
        var module=stack.get(org.agmas.noellesroles.ModDataComponentTypes.CHAIR_MODULE);
        var def=ChairGuide.client.modules().get(module.type());
        propertyIcon=original;
        propertyValues=new JsonObject();
        if (def!=null) module.properties(def).forEach(propertyValues::addProperty);
        propertiesMode=true;
    }
    private static Component tr(String key, Object... args) { return Component.translatable("chair." + key, args); }
    void update(ChairManagement.View next) {
        if (mountEditor) return;
        boolean reset = view == null || next.editable() != view.editable() || awaiting || (!advanced && next.revision() != base);
        var json = JsonParser.parseString(next.json()).getAsJsonObject();
        slotLimit = json.get("slotLimit").getAsInt();
        preview.fourWheel=json.has("fourWheel") && json.get("fourWheel").getAsBoolean();
        slots = json.getAsJsonObject("slots");
        catalog = json.getAsJsonObject("catalog");
        view = next;
        if (json.has("selectedModule")) {
            selected=json.get("selectedModule").getAsString();
            propertiesMode=next.editable();
        }
        if (propertiesMode && (!slots.has(selected) || !slots.getAsJsonObject(selected).has("properties"))) propertiesMode=false;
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
        if (view!=null) base = view.revision();
        draft = slots.has(selected) ? slots.getAsJsonObject(selected).getAsJsonObject("spec").deepCopy()
            : JsonParser.parseString("{\"name\":\"slot\",\"position\":[0,0.5,0.48],\"yaw\":0,\"size\":0.34,\"load\":3,\"allow\":[],\"install\":{\"ticks\":40},\"remove\":{\"ticks\":60}}").getAsJsonObject();
        if (!draft.has("size_range")) draft.add("size_range",new JsonObject());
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
        if (!editable() || awaiting || id.length()>48 || data.length()>4096) return;
        if (mountEditor) {
            try { changeMount(id,action.equals("delete") ? null : JsonParser.parseString(data).getAsJsonObject()); }
            catch (RuntimeException invalid) { minecraft.player.displayClientMessage(tr("invalid"),true); }
            return;
        }
        awaiting = true;
        ClientPlayNetworking.send(new ChairManagement.Request(entity,base,action,id,data));
    }
    private String installed() {
        var entry = slots.getAsJsonObject(selected);
        return entry != null && entry.has("module") ? entry.get("module").getAsString() : "";
    }
    private EditBox box(int x,int y,int w,String text,int max) {
        var widget = new EditBox(font,x,y,w,18,Component.empty());
        widget.setMaxLength(max); widget.setValue(text); widget.setEditable(inventoryScreen!=null || view.editable());
        return addRenderableWidget(widget);
    }
    private void button(int x,int y,int w,Component name,Runnable click) {
        addRenderableWidget(Button.builder(name,b->click.run()).bounds(x,y,w,18).build());
    }
    @Override protected void init() {
        int w = Math.min(520,width-12), h = Math.min(260,height-12);
        left=(width-w)/2; right=left+w; top=(height-h)/2; bottom=top+h; pane=left+w/2;
        int x=pane+8, inner=right-x-8;
        fields.clear();
        if (propertiesMode) {
            button(left+8,bottom-26,pane-left-16,tr("child_mounts"),this::openMountEditor);
            if (inventoryScreen==null) {
                propertyValues=slots.getAsJsonObject(selected).getAsJsonObject("properties");
                propertyIcon=new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse(catalog.getAsJsonObject(installed()).get("icon").getAsString())));
                button(x,top+6,inner,tr("modules"),()->{propertiesMode=false; rebuildWidgets();});
            }
            int y=top+54;
            for (var field : propertyValues.entrySet()) {
                fields.put(field.getKey(),box(x,y,inner,field.getValue().getAsString(),16));
                y+=32;
            }
            if (!fields.isEmpty()) button(x,bottom-24,inner,tr("apply_properties"),this::saveProperties);
            return;
        }
        button(x,top+6,inner,mountEditor?tr("module_properties"):advanced?tr("modules"):tr("layout"),()->{
            if (mountEditor) { leaveMountEditor(); rebuildWidgets(); return; }
            advanced=!advanced; loadDraft(); rebuildWidgets();
        });
        button(x,top+30,inner,ChairGuide.name(draft.get("name").getAsString()),()->{
            var ids=new ArrayList<>(slots.keySet());
            if (!ids.isEmpty()) select(ids.get((ids.indexOf(selected)+1)%ids.size()));
        });
        if (advanced) {
            if (!mountEditor) {
                int boxWidth=Math.min(74,(pane-left-20)/2);
                var limitBox=box(left+8,bottom-24,boxWidth,Integer.toString(slotLimit),10);
                if (view.editable()) button(left+12+boxWidth,bottom-24,pane-left-boxWidth-20,tr("apply_properties"),
                    () -> send("slot_limit","",limitBox.getValue()));
            }
            int col=(inner-4)/2;
            for(int i=0;i<FIELDS.length;i++){
                String f=FIELDS[i];
                EditBox widget=box(x+(i%2)*(col+4),top+63+(i/2)*27,col,
                        f.equals("name")?draft.get(f).getAsString():draft.get(f).toString(),2048);
                fields.put(f,widget);
            }
            if (!editable()) return;
            int third=inner/3;
            button(x,bottom-22,third,tr("new_mount"),()->{
                int n=1;
                String prefix = !mountEditor && hasShiftDown() && !installed().isEmpty() ? selected + "/" : "";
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
            button(x,bottom-24,inner,tr("module_properties"),()->{propertiesMode=true; rebuildWidgets();});
        }
    }
    private void openMountEditor() {
        mountOwner=selected;
        vehicleSlots=slots;
        slots=new JsonObject();
        if (inventoryScreen!=null) {
            catalog=new JsonObject();
            var module=original.get(org.agmas.noellesroles.ModDataComponentTypes.CHAIR_MODULE);
            var def=ChairGuide.client.modules().get(module.type());
            if (def!=null) module.layout(def).slots().forEach(this::addMount);
        } else {
            var owner=vehicleSlots.getAsJsonObject(mountOwner);
            SlotSpec base=SlotSpec.CODEC.parse(JsonOps.INSTANCE,owner.get("spec")).getOrThrow();
            float yaw=net.minecraft.util.Mth.wrapDegrees(base.yaw()+owner.get("rotation").getAsFloat());
            SlotSpec from=new SlotSpec("",base.position(),yaw,base.size(),base.load(),base.allow(),base.deny(),base.install(),base.remove());
            SlotSpec to=new SlotSpec("",net.minecraft.world.phys.Vec3.ZERO,0,base.size(),base.load(),base.allow(),base.deny(),base.install(),base.remove());
            String prefix=mountOwner+"/";
            for (String path : vehicleSlots.keySet()) {
                if (!path.startsWith(prefix)) continue;
                String key=path.substring(prefix.length());
                if (key.contains("/")) continue;
                var spec=SlotSpec.CODEC.parse(JsonOps.INSTANCE,vehicleSlots.getAsJsonObject(path).get("spec")).getOrThrow();
                addMount(key,org.agmas.noellesroles.wheelchair.ModularWheelchairEntity.transform(spec,from,to,false));
            }
        }
        preview.moduleRoot=propertyIcon;
        mountEditor=advanced=true; propertiesMode=false;
        select(slots.keySet().stream().findFirst().orElse(""));
    }
    private void addMount(String key,SlotSpec spec) {
        var entry=new JsonObject();
        entry.add("spec",SlotSpec.CODEC.encodeStart(JsonOps.INSTANCE,spec).getOrThrow());
        slots.add(key,entry);
    }
    private void leaveMountEditor() {
        mountEditor=advanced=false; propertiesMode=true;
        preview.moduleRoot=null; slots=vehicleSlots; selected=mountOwner;
        pendingSlot=null;
        if (view!=null) loadDraft();
    }
    private void changeMount(String key,JsonObject json) {
        if (!key.matches("[a-z0-9_-]{1,48}")) throw new IllegalArgumentException();
        var spec=json==null ? null : SlotSpec.CODEC.parse(JsonOps.INSTANCE,json).getOrThrow();
        var change=new JsonObject();
        change.addProperty("key",key);
        change.add("before",slots.has(key)?slots.getAsJsonObject(key).get("spec"):JsonNull.INSTANCE);
        if (spec!=null) {
            if (!(spec.position().lengthSqr()<=16) || spec.name().length()>64 ||
                org.agmas.noellesroles.wheelchair.ModuleInteractionCondition.Registry.find(spec.install().condition())==null ||
                org.agmas.noellesroles.wheelchair.ModuleInteractionCondition.Registry.find(spec.remove().condition())==null)
                throw new IllegalArgumentException();
            change.add("spec",SlotSpec.CODEC.encodeStart(JsonOps.INSTANCE,spec).getOrThrow());
        }
        if (inventoryScreen==null) {
            String path=mountOwner+"/"+key;
            if (path.length()>48 || change.toString().length()>4096) throw new IllegalArgumentException();
            leaveMountEditor(); rebuildWidgets();
            if (spec==null) send("delete",path,""); else send("child_mount",mountOwner,change.toString());
            return;
        }
        if (!minecraft.player.isCreative()) return;
        var component=org.agmas.noellesroles.ModDataComponentTypes.CHAIR_MODULE;
        var module=original.get(component);
        if (catalogDefault) {
            var request=new JsonObject();
            request.addProperty("item",BuiltInRegistries.ITEM.getKey(original.getItem()).toString());
            request.add("mount",change);
            if (request.toString().length()>4096) throw new IllegalArgumentException();
            ClientPlayNetworking.send(new ChairManagement.Request(-1,0,"catalog_default","",request.toString()));
            onClose(); return;
        }
        var slot=minecraft.player.inventoryMenu.getSlot(inventorySlot);
        if (!ItemStack.matches(original,slot.getItem())) { minecraft.player.displayClientMessage(tr("stale"),true); return; }
        var tree=original.get(org.agmas.noellesroles.ModDataComponentTypes.CHAIR_ASSEMBLY);
        if (tree!=null && tree.modules().containsKey(key)) {
            var child=tree.modules().get(key);
            long weight=tree.modules().entrySet().stream().filter(e->e.getKey().equals(key)||e.getKey().startsWith(key+"/"))
                .map(e->ChairGuide.client.modules().get(e.getValue().type())).mapToLong(def->def==null?Integer.MAX_VALUE:def.weight()).sum();
            if (spec==null || weight>spec.load() || !spec.accepts(child.type(),ChairGuide.client.modules().get(child.type())))
                throw new IllegalArgumentException();
        }
        var mounts=new TreeMap<>(module.layout(ChairGuide.client.modules().get(module.type())).slots());
        if (spec==null) mounts.remove(key); else mounts.put(key,spec);
        var stack=original.copy();
        stack.set(component,module.withMounts(mounts)); slot.set(stack);
        minecraft.gameMode.handleCreativeModeItemAdd(stack,inventorySlot);
        original=stack.copy();
        if (spec==null) slots.remove(key); else addMount(key,spec);
        select(spec==null?slots.keySet().stream().findFirst().orElse(""):key);
    }
    private void saveProperties() {
        try {
            var values=new LinkedHashMap<String,Float>();
            fields.forEach((key,widget)->values.put(key,Float.parseFloat(widget.getValue())));
            if (inventoryScreen==null) {
                send("properties",selected,new Gson().toJson(values));
                return;
            }
            if (!minecraft.player.isCreative()) return;
            var component=org.agmas.noellesroles.ModDataComponentTypes.CHAIR_MODULE;
            var module=original.get(component);
            var edited=module.editProperties(ChairGuide.client.modules().get(module.type()),values);
            if (catalogDefault) {
                var request=new JsonObject();
                request.addProperty("item",BuiltInRegistries.ITEM.getKey(original.getItem()).toString());
                request.add("original",propertyValues);
                request.add("properties",new Gson().toJsonTree(values));
                ClientPlayNetworking.send(new ChairManagement.Request(-1,0,"catalog_default","",request.toString()));
            } else {
                var slot=minecraft.player.inventoryMenu.getSlot(inventorySlot);
                if (!ItemStack.matches(original,slot.getItem())) { feedback=tr("stale"); return; }
                var stack=original.copy();
                stack.set(component,edited);
                slot.set(stack);
                minecraft.gameMode.handleCreativeModeItemAdd(stack,inventorySlot);
            }
            onClose();
        } catch (RuntimeException invalid) { feedback=tr("invalid"); }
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
        if (propertiesMode) return super.mouseClicked(x,y,b);
        if ((b==0 || b==1) && x>left && x<pane && y>top+24 && y<bottom-(advanced?40:18)) {
            String hit=preview.pick(x,y);
            if(hit!=null && !hit.equals(selected)) select(hit);
            dragButton=advanced && editable() && hit!=null ? b : -1;
            dragging=true; return true;
        }
        int i=hovered(x,y);
        if(b==0 && i>=0 && editable() && slots.has(selected)) {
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
        if(!propertiesMode && !advanced && x>=pane && y>=top+50 && y<bottom-34){
            scroll=net.minecraft.util.Mth.clamp(scroll-(int)Math.signum(vertical),0,Math.max(0,choices.size()-rows()));return true;
        }
        return super.mouseScrolled(x,y,horizontal,vertical);
    }
    @Override public boolean keyPressed(int code,int scan,int mods) {
        if(propertiesMode && (code==GLFW.GLFW_KEY_ENTER || code==GLFW.GLFW_KEY_KP_ENTER)) {
            saveProperties(); return true;
        }
        return super.keyPressed(code,scan,mods);
    }
    @Override public void tick() {
        if(inventoryScreen==null && !mountEditor && !propertiesMode && ++ticks%10==0 && !awaiting) ClientPlayNetworking.send(new ChairManagement.Request(entity,base,"refresh","",""));
    }
    @Override public void onClose(){if(inventoryScreen!=null){minecraft.setScreen(inventoryScreen);return;} ClientPlayNetworking.send(new ChairManagement.Request(entity,base,"close","",""));super.onClose();}
    @Override public boolean isPauseScreen(){return false;}
    @Override public void renderBackground(GuiGraphics g,int mx,int my,float delta){
        super.renderBackground(g,mx,my,delta);
        g.fillGradient(left,top,right,bottom,0xf0201914,0xf00e1216);
        g.renderOutline(left,top,right-left,bottom-top,0xff8b6914);
    }
    @Override public void render(GuiGraphics g,int mx,int my,float delta) {
        super.render(g,mx,my,delta);
        if (propertiesMode) {
            g.drawString(font,tr(catalogDefault?"catalog_properties":"module_properties"),left+8,top+10,0xfff5e8c8);
            g.drawString(font,propertyIcon.getHoverName(),left+8,top+30,0xffddd4bb);
            g.pose().pushPose();
            int scale=Math.max(1,Math.min(5,(pane-left-16)/16));
            g.pose().translate((left+pane)/2-8*scale,(top+bottom)/2-8*scale,0);
            g.pose().scale(scale,scale,1);
            g.renderItem(propertyIcon,0,0);
            g.pose().popPose();
            int y=top+42;
            for (String key : fields.keySet()) {
                g.drawString(font,tr("property."+key),pane+8,y,0xffddd4bb);
                y+=32;
            }
            g.drawString(font,feedback,left+8,bottom-18,0xffffaaaa);
            return;
        }
        g.drawString(font,mountEditor?tr("child_mounts"):editable()?title:tr("readonly"),left+8,top+10,0xfff5e8c8);
        int hover=hovered(mx,my);
        JsonObject geometry=draft;
        if(advanced) try { var valid=parsedDraft(); if(valid!=null)geometry=valid; }catch(RuntimeException ignored){}
        preview.render(g,left+2,top+22,pane-left-4,bottom-top-(advanced?76:42),slots,catalog,selected,geometry,
                editable() && hover>=0?choices.get(hover):null);
        if (advanced && !mountEditor) g.drawString(font,tr("slot_limit",slots.size()),left+8,bottom-36,0xffddd4bb);
        g.drawString(font,tr(advanced?"mount_gesture":"preview.gesture"),left+7,bottom-(advanced?50:15),0xffc6bba4);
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
            var status=tr("mount_weight",current.get("weight").getAsLong(),draft.get("load").getAsInt()).copy().append("  ").append(tr("state",current.get("module").getAsString(),current.get("charge").getAsInt(),current.get("cargo").getAsInt()));
            g.drawString(font,font.plainSubstrByWidth(status.getString(),pane-left-12),left+7,top+23,0xffd5cbb6);
        }
    }
}
