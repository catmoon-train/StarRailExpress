package org.agmas.noellesroles.wheelchair;

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import net.fabricmc.fabric.api.resource.SimpleSynchronousResourceReloadListener;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import org.agmas.noellesroles.Noellesroles;
import java.util.Map;
import java.util.TreeMap;
import static org.agmas.noellesroles.wheelchair.ChairData.*;

public final class ChairCatalog implements SimpleSynchronousResourceReloadListener {
    public static final ChairCatalog INSTANCE = new ChairCatalog();
    public Map<ResourceLocation, ModuleDefinition> definitions = Map.of();
    public WheelchairAssembly chassis;
    public WheelchairAssembly fourWheel;
    ChairGuide guide() {
        var mounts = new TreeMap<>(chassis.slots());
        for (var entry : new TreeMap<>(chassis.modules()).entrySet()) {
            var def = definitions.get(entry.getValue().type());
            var parent = mounts.get(entry.getKey());
            if (def == null || parent == null) continue;
            entry.getValue().layout(def).attachSlots(mounts,entry.getKey()+"/",
                child -> ModularWheelchairEntity.atMount(child,parent,def.inheritRules()));
        }
        return new ChairGuide(definitions,mounts,chassis.modules().size(),fourWheel.slots());
    }
    public ResourceLocation getFabricId() { return Noellesroles.id("wheelchair_catalog"); }
    public void onResourceManagerReload(ResourceManager manager) {
        var next = new TreeMap<ResourceLocation, ModuleDefinition>();
        var files = manager.listResources("wheelchair/modules", id -> id.getPath().endsWith(".json"));
        files.forEach((path, resource) -> {
            try (var reader = resource.openAsReader()) {
                String name = path.getPath();
                var id = path.withPath(name.substring("wheelchair/modules/".length(), name.length() - 5));
                next.put(id, ModuleDefinition.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseReader(reader)).getOrThrow());
            } catch (Exception ex) { throw new IllegalArgumentException(path.toString(), ex); }
        });
        try (var reader = manager.openAsReader(Noellesroles.id("wheelchair/chassis/default.json"))) {
            chassis = WheelchairAssembly.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseReader(reader)).getOrThrow();
        } catch (Exception ex) { throw new IllegalArgumentException("Invalid wheelchair chassis", ex); }
        try (var reader=manager.openAsReader(Noellesroles.id("wheelchair/chassis/four_wheel.json"))) {
            fourWheel=WheelchairAssembly.CODEC.parse(JsonOps.INSTANCE,JsonParser.parseReader(reader)).getOrThrow();
        } catch (Exception ex) { throw new IllegalArgumentException("Invalid four-wheel chassis",ex); }
        definitions = Map.copyOf(next);
    }
}
