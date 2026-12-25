package io.wifi.starrailexpress.client.post;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class ShaderRegistryTest {
    private static final Path ASSETS = Path.of("src/main/resources/assets");
    private static final Path PROGRAMS = ASSETS.resolve("minecraft/shaders/program");

    @Test
    void registryCoversBundledProgramsAndChains() throws IOException {
        Set<String> programs = new HashSet<>();
        for (var program : ShaderRegistry.Program.values()) assertTrue(programs.add(program.path + ".json"));
        try (var files = Files.list(PROGRAMS)) {
            assertEquals(programs, new HashSet<>(files.map(p -> p.getFileName().toString())
                    .filter(name -> name.endsWith(".json")).toList()));
        }
        for (var chain : ShaderRegistry.Chain.values()) {
            assertTrue(Files.isRegularFile(ASSETS.resolve(chain.id.getNamespace()).resolve(chain.id.getPath())), chain.id::toString);
        }
        for (var core : ShaderRegistry.Core.values()) {
            assertTrue(Files.isRegularFile(ASSETS.resolve(core.id.getNamespace()).resolve("shaders/core/" + core.id.getPath() + ".json")), core.id::toString);
        }
    }

    @Test
    void stylesExposeDepthAndFrameParameters() throws IOException {
        for (String name : List.of("cartoon_world", "ink_wash", "guofeng_landscape", "lantern_noir")) {
            JsonObject spec = JsonParser.parseString(Files.readString(PROGRAMS.resolve(name + ".json"))).getAsJsonObject();
            assertEquals(name, spec.get("fragment").getAsString());
            String source = Files.readString(PROGRAMS.resolve(name + ".fsh"));
            Set<String> fields = new HashSet<>();
            for (String section : List.of("uniforms", "samplers")) {
                spec.getAsJsonArray(section).forEach(item -> fields.add(item.getAsJsonObject().get("name").getAsString()));
            }
            for (String field : List.of("DepthSampler", "DiffuseSampler", "Strength", "ProjectionInv", "Time", "HandPass")) {
                assertTrue(fields.contains(field) && source.contains(field), name + ": " + field);
            }
        }
    }

    @Test
    void registrationDuringDispatchAffectsOnlyNextFrame() {
        var pipeline = new PostProcessPipeline();
        var stage = PostProcessStage.WORLD_DEPTH;
        pipeline.register(stage, 1, ResourceLocation.parse("test:first"), () -> {
            pipeline.register(stage, 2, ResourceLocation.parse("test:next"), () -> true);
            return false;
        });
        assertFalse(pipeline.dispatch(stage, PostProcessPipeline.EffectRunner::run, null));
        assertTrue(pipeline.dispatch(stage, PostProcessPipeline.EffectRunner::run, null));
    }
}
