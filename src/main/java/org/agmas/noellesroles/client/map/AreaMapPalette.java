package org.agmas.noellesroles.client.map;

import com.mojang.blaze3d.platform.NativeImage;
import net.fabricmc.fabric.api.client.render.fluid.v1.FluidRenderHandlerRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.MapColor;
import org.agmas.noellesroles.mixin.client.map.AreaMapSpriteContentsAccessor;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.OptionalInt;
import java.util.stream.IntStream;

/** 从当前资源包的烘焙顶面取色；只缓存材质，位置相关的群系染色仍逐列计算。 */
final class AreaMapPalette {
    private record Layer(int color, int tint) { }
    private final Map<BlockState, List<Layer>> blocks = new IdentityHashMap<>();
    private final Map<SpriteContents, OptionalInt> sprites = new IdentityHashMap<>();
    private final RandomSource random = RandomSource.create(0);

    void clear() {
        blocks.clear();
        sprites.clear();
    }

    int color(Minecraft mc, ClientLevel level, BlockPos pos, BlockState state) {
        var fluid = state.getFluidState();
        if (!fluid.isEmpty() && state.getRenderShape() != RenderShape.MODEL) {
            var handler = FluidRenderHandlerRegistry.INSTANCE.get(fluid.getType());
            if (handler != null) {
                var textures = handler.getFluidSprites(level, pos, fluid);
                if (textures != null && textures.length > 0 && textures[0] != null) {
                    OptionalInt sample = average(textures[0]);
                    int tint = handler.getFluidColor(level, pos, fluid);
                    if (sample.isEmpty() && tint == -1) return mapColor(state, level, pos);
                    int color = AreaMapColor.tint(sample.orElse(0xFFFFFFFF), tint);
                    // 水保留底部材质；岩浆保持不透明，不让深水的每一层重复叠色。
                    return fluid.is(FluidTags.WATER) ? (color & 0xFFFFFF) | 0xB8000000 : color | 0xFF000000;
                }
            }
        }
        if (state.getRenderShape() == RenderShape.INVISIBLE) return 0;
        var layers = blocks.computeIfAbsent(state, key -> describe(mc, key));
        int color = 0;
        for (Layer layer : layers) {
            int pixel = layer.color();
            if (layer.tint() >= 0) pixel = AreaMapColor.tint(pixel, mc.getBlockColors().getColor(state, level, pos, layer.tint()));
            color = AreaMapColor.over(pixel, color);
        }
        return layers.isEmpty() ? mapColor(state, level, pos) : color;
    }

    private static int mapColor(BlockState state, ClientLevel level, BlockPos pos) {
        MapColor fallback = state.getMapColor(level, pos);
        return fallback == MapColor.NONE ? 0 : fallback.calculateRGBColor(MapColor.Brightness.HIGH);
    }

    private List<Layer> describe(Minecraft mc, BlockState state) {
        var model = mc.getBlockRenderer().getBlockModel(state);
        List<Layer> result = new ArrayList<>();
        random.setSeed(42);
        for (BakedQuad quad : model.getQuads(state, Direction.UP, random)) add(result, quad);
        random.setSeed(42);
        for (BakedQuad quad : model.getQuads(state, null, random)) {
            if (quad.getDirection() == Direction.UP) add(result, quad);
        }
        if (result.isEmpty()) {
            var sprite = model.getParticleIcon();
            if (!sprite.contents().name().getPath().equals("missingno")) {
                average(sprite).ifPresent(color -> result.add(new Layer(color, 0)));
            }
        }
        return List.copyOf(result);
    }

    private void add(List<Layer> result, BakedQuad quad) {
        average(quad.getSprite()).ifPresent(color ->
                result.add(new Layer(color, quad.isTinted() ? quad.getTintIndex() : -1)));
    }

    private OptionalInt average(TextureAtlasSprite sprite) {
        SpriteContents contents = sprite.contents();
        return sprites.computeIfAbsent(contents, key -> {
            NativeImage image = ((AreaMapSpriteContentsAccessor) key).noellesroles$originalImage();
            return sample(image, key.width(), key.height(), key.getUniqueFrames());
        });
    }

    static OptionalInt sample(NativeImage image, int frameWidth, int frameHeight, IntStream frames) {
        if (image == null || image.format() != NativeImage.Format.RGBA) return OptionalInt.empty();
        SampleFrame sample = sampleFrame(image.getWidth(), image.getHeight(), frameWidth, frameHeight, frames);
        int width = sample.width(), height = sample.height();
        int ox = sample.x(), oy = sample.y();
        AreaMapColor.Average average = new AreaMapColor.Average();
        int nx = Math.min(16, width), nz = Math.min(16, height);
        try {
            for (int z = 0; z < nz; z++) {
                for (int x = 0; x < nx; x++) {
                    average.add(image.getPixelRGBA(ox + x * width / nx, oy + z * height / nz));
                }
            }
        } catch (IllegalStateException released) {
            // 关闭后的图片仍有尺寸，但已没有像素；按贴图缓存不可用状态，避免每列重复读取。
            return OptionalInt.empty();
        }
        return OptionalInt.of(average.color());
    }

    record SampleFrame(int x, int y, int width, int height) { }

    /** 以实际 CPU 图片为边界选帧，兼容图片已被优化模组裁成单帧的情况。 */
    static SampleFrame sampleFrame(int imageWidth, int imageHeight, int frameWidth, int frameHeight,
                                   IntStream frames) {
        int width = Math.min(imageWidth, Math.max(1, frameWidth));
        int height = Math.min(imageHeight, Math.max(1, frameHeight));
        int columns = imageWidth / width;
        int rows = imageHeight / height;
        int frame = frames.filter(index -> index >= 0 && (long) index < (long) columns * rows)
                .findFirst().orElse(0);
        return new SampleFrame(frame % columns * width, frame / columns * height, width, height);
    }
}
