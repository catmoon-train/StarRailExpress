package org.agmas.noellesroles.wheelchair;

import com.google.gson.JsonObject;
import java.util.*;
import net.fabricmc.fabric.api.networking.v1.*;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.*;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.*;
import net.minecraft.world.level.saveddata.SavedData;
import org.agmas.noellesroles.ModDataComponentTypes;
import org.agmas.noellesroles.Noellesroles;

public final class CreativeModuleDefaults extends SavedData {
    private final Map<Item,ItemStack> templates = new HashMap<>();
    private static CreativeModuleDefaults get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(
            new Factory<>(CreativeModuleDefaults::new,CreativeModuleDefaults::load,null),"noellesroles_module_templates");
    }
    private static CreativeModuleDefaults load(CompoundTag tag,HolderLookup.Provider registries) {
        var data = new CreativeModuleDefaults();
        for (var entry : tag.getList("templates",Tag.TAG_COMPOUND))
            ItemStack.parse(registries,entry).filter(s -> s.has(ModDataComponentTypes.CHAIR_MODULE))
                .ifPresent(s -> data.templates.put(s.getItem(),s));
        return data;
    }
    @Override public CompoundTag save(CompoundTag tag,HolderLookup.Provider registries) {
        var list = new ListTag();
        templates.values().forEach(stack -> list.add(stack.save(registries)));
        tag.put("templates",list);
        return tag;
    }
    public record Update(ItemStack stack) implements CustomPacketPayload {
        public static final Type<Update> ID = new Type<>(Noellesroles.id("creative_module_default"));
        public Type<Update> type() { return ID; }
    }
    static void register() {
        StreamCodec<RegistryFriendlyByteBuf,Update> codec=ItemStack.STREAM_CODEC.map(Update::new,Update::stack);
        PayloadTypeRegistry.playS2C().register(Update.ID,codec);
        ServerPlayConnectionEvents.JOIN.register((handler,sender,server) ->
            get(server).templates.values().forEach(stack -> ServerPlayNetworking.send(handler.player,new Update(stack))));
    }
    private static Map<String,Float> values(JsonObject json) {
        var result=new HashMap<String,Float>();
        json.entrySet().forEach(e -> result.put(e.getKey(),e.getValue().getAsFloat()));
        return result;
    }
    static void edit(ServerPlayer player, JsonObject json) {
        var item=BuiltInRegistries.ITEM.get(ResourceLocation.parse(json.get("item").getAsString()));
        if (!(item instanceof ChairModuleItem)) throw new IllegalArgumentException();
        var data=get(player.server);
        var stack=data.templates.getOrDefault(item,item.getDefaultInstance()).copy();
        var component=ModDataComponentTypes.CHAIR_MODULE;
        var module=stack.get(component);
        var def=module==null ? null : ChairCatalog.INSTANCE.definitions.get(module.type());
        if (def==null) throw new IllegalArgumentException();
        if (json.has("mount")) {
            var change=json.getAsJsonObject("mount");
            String key=change.get("key").getAsString();
            if (!key.matches("[a-z0-9_-]{1,48}")) throw new IllegalArgumentException();
            var mounts=new TreeMap<>(module.layout(def).slots());
            var ops=com.mojang.serialization.JsonOps.INSTANCE;
            var codec=ChairData.SlotSpec.CODEC;
            var previous=mounts.get(key);
            var expected=change.get("before");
            if (previous==null ? !expected.isJsonNull() : !codec.encodeStart(ops,previous).getOrThrow().equals(expected)) {
                ModularWheelchairEntity.tell(player,"stale"); return;
            }
            if (change.has("spec")) {
                var spec=codec.parse(ops,change.get("spec")).getOrThrow();
                if (!(spec.position().lengthSqr()<=16) || spec.name().length()>64 ||
                    ModuleInteractionCondition.Registry.find(spec.install().condition())==null ||
                    ModuleInteractionCondition.Registry.find(spec.remove().condition())==null) throw new IllegalArgumentException();
                mounts.put(key,spec);
            } else mounts.remove(key);
            stack.set(component,module.withMounts(mounts));
        } else {
            if (!module.properties(def).equals(values(json.getAsJsonObject("original")))) {
                ModularWheelchairEntity.tell(player,"stale");
                return;
            }
            stack.set(component,module.editProperties(def,values(json.getAsJsonObject("properties"))));
        }
        data.templates.put(item,stack);
        data.setDirty();
        player.server.getPlayerList().getPlayers().forEach(p -> ServerPlayNetworking.send(p,new Update(stack)));
    }
}
