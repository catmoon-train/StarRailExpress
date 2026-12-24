package org.agmas.noellesroles.client.map;

import com.mojang.blaze3d.platform.NativeImage;
import org.junit.jupiter.api.Test;

import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.*;

/** 贴图释放、透明像素与动画帧取色边界回归测试。 */
class AreaMapPaletteTest {
    @Test void releasedImageIsUnavailableButTransparentPixelsAreValid() {
        NativeImage image = new NativeImage(1, 1, true);
        try (image) {
            assertEquals(0, AreaMapPalette.sample(image, 1, 1, IntStream.of(0)).orElseThrow());
            image.setPixelRGBA(0, 0, 0xFF123456);
            assertEquals(0xFF123456, AreaMapPalette.sample(image, 1, 1, IntStream.of(0)).orElseThrow());
        }
        assertTrue(AreaMapPalette.sample(image, 1, 1, IntStream.of(0)).isEmpty());
    }

    @Test void missingOrNonRgbaImagesAreUnavailable() {
        assertTrue(AreaMapPalette.sample(null, 1, 1, IntStream.of(0)).isEmpty());
        try (var image = new NativeImage(NativeImage.Format.RGB, 1, 1, true)) {
            assertTrue(AreaMapPalette.sample(image, 1, 1, IntStream.of(0)).isEmpty());
        }
    }

    @Test void singleFrameImageIgnoresStaleAnimationIndices() {
        assertFrame(16, 16, 16, 16, IntStream.of(1, 2, 3), 0, 0, 16, 16);
    }

    @Test void selectsFirstValidFrameRatherThanFirstMetadataEntry() {
        assertFrame(32, 32, 16, 16, IntStream.of(-1, Integer.MAX_VALUE, 3, 0), 16, 16, 16, 16);
    }

    @Test void preservesHorizontalAndVerticalAnimationFrames() {
        assertFrame(16, 64, 16, 16, IntStream.of(2, 0), 0, 32, 16, 16);
        assertFrame(64, 16, 16, 16, IntStream.of(3, 0), 48, 0, 16, 16);
    }

    @Test void oversizedFrameDimensionsAreClippedToActualImage() {
        assertFrame(8, 4, 16, 16, IntStream.of(1), 0, 0, 8, 4);
    }

    @Test void emptyMetadataFallsBackToFirstFrameAndIgnoresPartialEdgeFrames() {
        assertFrame(35, 19, 16, 16, IntStream.empty(), 0, 0, 16, 16);
        assertFrame(35, 19, 16, 16, IntStream.of(2, 1), 16, 0, 16, 16);
    }

    private static void assertFrame(int imageWidth, int imageHeight, int frameWidth, int frameHeight,
                                    IntStream frames, int x, int y, int width, int height) {
        var frame = AreaMapPalette.sampleFrame(imageWidth, imageHeight, frameWidth, frameHeight, frames);
        assertEquals(new AreaMapPalette.SampleFrame(x, y, width, height), frame);
        int nx = Math.min(16, frame.width()), nz = Math.min(16, frame.height());
        for (int z = 0; z < nz; z++) {
            for (int sx = 0; sx < nx; sx++) {
                int px = frame.x() + sx * frame.width() / nx;
                int py = frame.y() + z * frame.height() / nz;
                assertTrue(px >= 0 && px < imageWidth, "采样列必须在实际图片内");
                assertTrue(py >= 0 && py < imageHeight, "采样行必须在实际图片内");
            }
        }
    }
}
