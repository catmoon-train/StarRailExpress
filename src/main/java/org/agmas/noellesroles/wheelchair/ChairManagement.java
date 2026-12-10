package org.agmas.noellesroles.wheelchair;

import com.google.gson.*;
import com.mojang.serialization.JsonOps;
import net.fabricmc.fabric.api.networking.v1.*;
import net.fabricmc.fabric.api.resource.ResourceManagerHelper;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.packs.PackType;
import org.agmas.noellesroles.Noellesroles;
import java.util.*;
import static org.agmas.noellesroles.wheelchair.ChairData.*;

public final class ChairManagement {
    public record Request(int entity, int revision, String action, String slot, String value) implements CustomPacketPayload {
        public static final Type<Request> ID = new Type<>(Noellesroles.id("chair_request"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Request> CODEC = StreamCodec.of(
            (b,p) -> { b.writeVarInt(p.entity); b.writeVarInt(p.revision); b.writeUtf(p.action,16); b.writeUtf(p.slot,48); b.writeUtf(p.value,4096); },
            b -> new Request(b.readVarInt(), b.readVarInt(), b.readUtf(16), b.readUtf(48), b.readUtf(4096)));
        public Type<Request> type() { return ID; }
    }
    public record View(int entity, int revision, boolean editable, String json) implements CustomPacketPayload {
        public static final Type<View> ID = new Type<>(Noellesroles.id("chair_view"));
        public static final StreamCodec<RegistryFriendlyByteBuf, View> CODEC = StreamCodec.of(
            (b,p) -> { b.writeVarInt(p.entity); b.writeVarInt(p.revision); b.writeBoolean(p.editable); b.writeUtf(p.json,262144); },
            b -> new View(b.readVarInt(), b.readVarInt(), b.readBoolean(), b.readUtf(262144)));
        public Type<View> type() { return ID; }
    }
    private static final Map<ServerPlayer, UUID> viewers = new WeakHashMap<>();
    public static void register() {
        ChairCannon.register();
        ChairToolAim.register();
        ChairGrapple.register();
        ChairShockGun.register();
        CreativeModuleDefaults.register();
        net.fabricmc.fabric.api.event.player.UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
            var stack = player.getItemInHand(hand);
            if (!player.getAbilities().mayBuild && !player.isSpectator() && (stack.getItem() instanceof ModularChairItem || stack.getItem() instanceof org.agmas.noellesroles.content.item.WheelchairItem))
                return stack.getItem().useOn(new net.minecraft.world.item.context.UseOnContext(player, hand, hit));
            return net.minecraft.world.InteractionResult.PASS;
        });
        net.fabricmc.fabric.api.event.player.UseEntityCallback.EVENT.register((player, level, hand, target, hit) -> {
            if (!player.getAbilities().mayBuild && !player.isSpectator() && player.isShiftKeyDown()
                    && hand == net.minecraft.world.InteractionHand.MAIN_HAND
                    && target instanceof org.agmas.noellesroles.content.entity.WheelchairEntity chair && chair.getPassengers().isEmpty())
                return chair.mobInteract(player, hand);
            return net.minecraft.world.InteractionResult.PASS;
        });
        ResourceManagerHelper.get(PackType.SERVER_DATA).registerReloadListener(ChairCatalog.INSTANCE);
        PayloadTypeRegistry.playS2C().register(ChairGuide.ID, ChairGuide.STREAM);
        net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents.SYNC_DATA_PACK_CONTENTS.register((player, joined) ->
            ServerPlayNetworking.send(player, ChairCatalog.INSTANCE.guide()));
        PayloadTypeRegistry.playC2S().register(Request.ID, Request.CODEC);
        PayloadTypeRegistry.playS2C().register(View.ID, View.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(Request.ID, (req, ctx) -> handle(ctx.player(), req));
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> viewers.remove(handler.player));
    }
    private static void handle(ServerPlayer p, Request req) {
        if ("bearing_hold".equals(req.action)) {
            if (p.getVehicle() instanceof ModularWheelchairEntity chair && chair.getId()==req.entity)
                chair.holdBearing(p,"1".equals(req.value));
            return;
        }
        if (req.action.equals("fire") || req.action.equals("leave_aim")) {
            boolean fire = req.action.equals("fire");
            var target = p.level().getEntity(req.entity);
            String behavior = "";
            if (target instanceof WheelchairModuleEntity part && part.chair() != null) {
                var module = part.chair().modules.get(part.slot());
                var def = module == null ? null : ChairCatalog.INSTANCE.definitions.get(module.type());
                behavior = def == null ? "" : def.behavior();
            }
            switch (behavior) {
                case "grapple" -> ChairGrapple.input(p, req.entity, fire);
                case "shock_gun" -> ChairShockGun.input(p, req.entity, fire);
                default -> ChairCannon.input(p, req.entity, fire);
            }
            return;
        }
        if ("catalog_default".equals(req.action)) {
            if (p.isCreative()) {
                try { CreativeModuleDefaults.edit(p,JsonParser.parseString(req.value).getAsJsonObject()); }
                catch (RuntimeException invalid) { ModularWheelchairEntity.tell(p,"invalid"); }
            }
            return;
        }
        var target = p.level().getEntity(req.entity);
        var chair = target instanceof WheelchairModuleEntity part ? part.chair() : target instanceof ModularWheelchairEntity c ? c : null;
        if ("rotate".equals(req.action)) {
            if (chair != null && chair.isAlive() && p.isAlive() && !p.isSpectator() && target instanceof WheelchairModuleEntity part && p.canInteractWithEntity(part,0)
                && p.hasLineOfSight(part) && chair.modules.containsKey(part.slot()) && chair.requireLockAccess(p)) {
                try {
                    float angle = Float.parseFloat(req.value);
                    if (Float.isFinite(angle)) chair.rotate(part.slot(),net.minecraft.util.Mth.wrapDegrees(angle));
                } catch (NumberFormatException ignored) {}
            }
            return;
        }
        if (chair == null || !chair.isAlive() || p.distanceToSqr(chair) > 64 || !(p.isCreative() || p.isSpectator())) {
            viewers.remove(p);
            ServerPlayNetworking.send(p, new View(req.entity, -1, false, ""));
            return;
        }
        if ("open".equals(req.action)) viewers.put(p, chair.getUUID());
        if (!chair.getUUID().equals(viewers.get(p))) return;
        if ("close".equals(req.action)) { viewers.remove(p); return; }
        if (!Set.of("open","refresh").contains(req.action)) {
            if (p.isCreative() && req.revision == chair.revision) {
                try { edit(chair, req); }
                catch (RuntimeException invalid) { ModularWheelchairEntity.tell(p, "invalid"); }
            } else ModularWheelchairEntity.tell(p, "stale");
        }
        JsonObject data = new JsonObject();
        JsonObject slots = new JsonObject();
        chair.slots.forEach((key, slot) -> {
            JsonObject entry = new JsonObject();
            entry.addProperty("weight",chair.weight(key));
            entry.add("spec", SlotSpec.CODEC.encodeStart(JsonOps.INSTANCE, slot).getOrThrow());
            var m = chair.modules.get(key);
            if (m != null) {
                entry.addProperty("rotation", m.rotation());
                entry.addProperty("module", m.type().toString()); entry.addProperty("charge", m.charge());
                entry.addProperty("cargo", m.cargo().size()); entry.addProperty("enabled", m.enabled());
                var definition = ChairCatalog.INSTANCE.definitions.get(m.type());
                if (definition != null) entry.add("properties",new Gson().toJsonTree(m.properties(definition)));
                if (definition != null && definition.behavior().equals("cargo")) entry.addProperty("capacity", m.capacity(definition));
            }
            slots.add(key, entry);
        });
        data.addProperty("slotLimit",chair.slotLimit());
        data.addProperty("fourWheel",chair.isFourWheel());
        data.add("slots", slots);
        if ("open".equals(req.action) && target instanceof WheelchairModuleEntity part && chair.modules.containsKey(part.slot()))
            data.addProperty("selectedModule",part.slot());
        JsonObject catalog = new JsonObject();
        ChairCatalog.INSTANCE.definitions.forEach((key, def) -> catalog.add(key.toString(), ModuleDefinition.CODEC.encodeStart(JsonOps.INSTANCE, def).getOrThrow()));
        data.add("catalog", catalog);
        ServerPlayNetworking.send(p, new View(chair.getId(), chair.revision, p.isCreative(), data.toString()));
    }
    private static void edit(ModularWheelchairEntity chair, Request req) {
        if ("slot_limit".equals(req.action)) {
            chair.setSlotLimit(Integer.parseInt(req.value));
            return;
        }
        String id = req.slot;
        if (!id.matches("[a-z0-9_-]+(/[a-z0-9_-]+)*")) throw new IllegalArgumentException();
        var slot = chair.slots.get(id);
        var module = chair.modules.get(id);
        switch (req.action) {
            case "child_mount" -> {
                if (module==null) throw new IllegalArgumentException();
                var change=JsonParser.parseString(req.value).getAsJsonObject();
                String key=change.get("key").getAsString();
                String path=id+"/"+key;
                if (!key.matches("[a-z0-9_-]+") || path.length()>48) throw new IllegalArgumentException();
                var local=SlotSpec.CODEC.parse(JsonOps.INSTANCE,change.get("spec")).getOrThrow();
                var world=ModularWheelchairEntity.atMount(local,chair.oriented(id),
                    ChairCatalog.INSTANCE.definitions.get(module.type()).inheritRules());
                edit(chair,new Request(req.entity,req.revision,"slot",path,SlotSpec.CODEC.encodeStart(JsonOps.INSTANCE,world).getOrThrow().toString()));
                return;
            }
            case "slot" -> {
                var spec = SlotSpec.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(req.value)).getOrThrow();
                if (slot == null && chair.slots.size() >= chair.slotLimit() || spec.name().length() > 64 || !(spec.position().lengthSqr() <= 16)
                    || ModuleInteractionCondition.Registry.find(spec.install().condition()) == null
                    || ModuleInteractionCondition.Registry.find(spec.remove().condition()) == null
                    || module != null && !spec.accepts(module.type(), ChairCatalog.INSTANCE.definitions.get(module.type()))) throw new IllegalArgumentException();
                chair.updateSlot(id, spec);
            }
            case "delete" -> {
                if (module != null || slot == null) throw new IllegalArgumentException();
                chair.slots.remove(id);
            }
            case "install" -> {
                var type = ResourceLocation.parse(req.value);
                var def = ChairCatalog.INSTANCE.definitions.get(type);
                if (slot == null || !chair.canInstall(id,type) || (module != null && module.type().equals(type))) throw new IllegalArgumentException();
                if (module != null) chair.spawnAtLocation(ChairModuleItem.stack(chair.detached(id)));
                int initialCharge = def.behavior().equals("battery") ? def.capacity()
                    : def.behavior().equals("shock_gun") ? 100 : 0;
                chair.replaceModule(id, new ModuleInstance(type, initialCharge, false, List.of()));
            }
            case "remove" -> {
                if (module == null) throw new IllegalArgumentException();
                chair.spawnAtLocation(chair.removeTree(id));
            }
            case "properties" -> {
                if (module == null) throw new IllegalArgumentException();
                var values = new LinkedHashMap<String,Float>();
                JsonParser.parseString(req.value).getAsJsonObject().entrySet().forEach(e -> values.put(e.getKey(),e.getValue().getAsFloat()));
                var edited=module.editProperties(ChairCatalog.INSTANCE.definitions.get(module.type()),values);
                if (module.rotation()!=edited.rotation()) chair.rotate(id,edited.rotation());
                chair.modules.put(id,edited);
            }
            default -> throw new IllegalArgumentException();
        }
        chair.changed(id);
    }
}
