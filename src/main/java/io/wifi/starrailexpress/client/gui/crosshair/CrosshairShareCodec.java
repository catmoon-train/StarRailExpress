package io.wifi.starrailexpress.client.gui.crosshair;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.Base64;
import java.util.Optional;
import java.util.zip.DataFormatException;
import java.util.zip.Deflater;
import java.util.zip.DeflaterOutputStream;
import java.util.zip.Inflater;

/**
 * 准星画布紧凑编码器与剪贴板分享码（SREX1:）编解码器，含严格长度/解压上限防护。
 */
public final class CrosshairShareCodec {
    public static final String SHARE_PREFIX = "SREX1:";
    private static final int SHARE_MAGIC = 0x5352;
    private static final int SHARE_VERSION = 1;
    private static final int MAX_SHARE_TEXT_LEN = 8192;
    private static final int MAX_INFLATE_BYTES = 16384;

    public record DecodedShare(String name, int size, int[] pixels, boolean autoOutline, float scale) {
    }

    private CrosshairShareCodec() {
    }

    public static String encodePixels(int size, int[] pixels) {
        int s = CrosshairPixelCanvas.normalizeSize(size);
        ByteArrayOutputStream raw = new ByteArrayOutputStream(2 + s * s * 4);
        try (DataOutputStream out = new DataOutputStream(raw)) {
            out.writeShort(s);
            for (int i = 0; i < s * s; i++) {
                int argb = pixels != null && i < pixels.length ? pixels[i] : 0;
                out.writeInt((argb >>> 24) == 0 ? 0 : argb);
            }
        } catch (IOException e) {
            return "";
        }
        byte[] compressed = deflate(raw.toByteArray());
        return Base64.getUrlEncoder().withoutPadding().encodeToString(compressed);
    }

    public static int[] decodePixels(String encoded, int expectedSize) {
        int targetSize = CrosshairPixelCanvas.normalizeSize(expectedSize);
        if (encoded == null || encoded.isBlank()) {
            return new int[targetSize * targetSize];
        }
        try {
            byte[] compressed = Base64.getUrlDecoder().decode(encoded.trim());
            byte[] raw = inflateBounded(compressed);
            if (raw == null) {
                return new int[targetSize * targetSize];
            }
            try (DataInputStream in = new DataInputStream(new ByteArrayInputStream(raw))) {
                int srcSize = in.readUnsignedShort();
                if (!isSupportedSize(srcSize) || raw.length < 2 + srcSize * srcSize * 4) {
                    return new int[targetSize * targetSize];
                }
                int[] srcPixels = new int[srcSize * srcSize];
                for (int i = 0; i < srcPixels.length; i++) {
                    srcPixels[i] = in.readInt();
                }
                if (srcSize == targetSize) {
                    return srcPixels;
                }
                CrosshairPixelCanvas canvas = new CrosshairPixelCanvas(srcSize, srcPixels);
                canvas.resizePreservingCenter(targetSize);
                return canvas.copyPixels();
            }
        } catch (IllegalArgumentException | IOException e) {
            return new int[targetSize * targetSize];
        }
    }

    public static String encodeShareCode(String name, int size, int[] pixels, boolean autoOutline, float scale) {
        int s = CrosshairPixelCanvas.normalizeSize(size);
        String safeName = name == null ? CrosshairI18n.get("gui.crosshair.default_name") : name.trim();
        if (safeName.length() > 32) {
            safeName = safeName.substring(0, 32);
        }
        ByteArrayOutputStream raw = new ByteArrayOutputStream(64 + s * s * 4);
        try (DataOutputStream out = new DataOutputStream(raw)) {
            out.writeShort(SHARE_MAGIC);
            out.writeByte(SHARE_VERSION);
            out.writeByte(s);
            out.writeBoolean(autoOutline);
            out.writeFloat(Math.max(0.5f, Math.min(3.0f, scale)));
            out.writeUTF(safeName);
            for (int i = 0; i < s * s; i++) {
                int argb = pixels != null && i < pixels.length ? pixels[i] : 0;
                out.writeInt((argb >>> 24) == 0 ? 0 : argb);
            }
        } catch (IOException e) {
            return "";
        }
        byte[] compressed = deflate(raw.toByteArray());
        return SHARE_PREFIX + Base64.getUrlEncoder().withoutPadding().encodeToString(compressed);
    }

    public static Optional<DecodedShare> decodeShareCode(String text) {
        if (text == null) {
            return Optional.empty();
        }
        String trimmed = text.trim();
        if (!trimmed.startsWith(SHARE_PREFIX) || trimmed.length() > MAX_SHARE_TEXT_LEN) {
            return Optional.empty();
        }
        String body = trimmed.substring(SHARE_PREFIX.length()).trim();
        if (body.isEmpty()) {
            return Optional.empty();
        }
        try {
            byte[] compressed = Base64.getUrlDecoder().decode(body);
            byte[] raw = inflateBounded(compressed);
            if (raw == null) {
                return Optional.empty();
            }
            try (DataInputStream in = new DataInputStream(new ByteArrayInputStream(raw))) {
                int magic = in.readUnsignedShort();
                int version = in.readUnsignedByte();
                int size = in.readUnsignedByte();
                if (magic != SHARE_MAGIC || version != SHARE_VERSION || !isSupportedSize(size)) {
                    return Optional.empty();
                }
                boolean autoOutline = in.readBoolean();
                float scale = in.readFloat();
                if (!Float.isFinite(scale)) {
                    scale = 1.0f;
                }
                scale = Math.max(0.5f, Math.min(3.0f, scale));
                String name = in.readUTF();
                if (name.length() > 32) {
                    name = name.substring(0, 32);
                }
                int expectedCount = size * size;
                if (in.available() < expectedCount * 4) {
                    return Optional.empty();
                }
                int[] pixels = new int[expectedCount];
                for (int i = 0; i < expectedCount; i++) {
                    pixels[i] = in.readInt();
                }
                return Optional.of(new DecodedShare(name, size, pixels, autoOutline, scale));
            }
        } catch (IllegalArgumentException | IOException e) {
            return Optional.empty();
        }
    }

    private static boolean isSupportedSize(int size) {
        for (int candidate : CrosshairPixelCanvas.VALID_SIZES) {
            if (candidate == size) {
                return true;
            }
        }
        return false;
    }

    private static byte[] deflate(byte[] input) {
        Deflater deflater = new Deflater(Deflater.BEST_COMPRESSION);
        ByteArrayOutputStream baos = new ByteArrayOutputStream(Math.max(32, input.length / 2));
        try (DeflaterOutputStream dos = new DeflaterOutputStream(baos, deflater)) {
            dos.write(input);
        } catch (IOException ignored) {
        } finally {
            deflater.end();
        }
        return baos.toByteArray();
    }

    private static byte[] inflateBounded(byte[] compressed) {
        Inflater inflater = new Inflater();
        ByteArrayOutputStream baos = new ByteArrayOutputStream(Math.min(MAX_INFLATE_BYTES, Math.max(64, compressed.length * 4)));
        byte[] buf = new byte[1024];
        try {
            inflater.setInput(compressed);
            while (!inflater.finished()) {
                int count = inflater.inflate(buf);
                if (count == 0) {
                    if (inflater.needsInput() || inflater.needsDictionary()) {
                        break;
                    }
                    continue;
                }
                if (baos.size() + count > MAX_INFLATE_BYTES) {
                    return null;
                }
                baos.write(buf, 0, count);
            }
            if (!inflater.finished()) {
                return null;
            }
            return baos.toByteArray();
        } catch (DataFormatException e) {
            return null;
        } finally {
            inflater.end();
        }
    }
}
