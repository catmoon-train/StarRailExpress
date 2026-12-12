/*
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */

package io.wifi.starrailexpress.mapsystem;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.zip.Deflater;
import java.util.zip.DeflaterOutputStream;
import java.util.zip.InflaterInputStream;

/**
 * {@code .sremap} 压缩地图包二进制编解码器。
 *
 * <p>
 * 两帧独立压缩设计：
 * <ol>
 *   <li><b>Manifest Frame</b>：独立 DEFLATE 压缩的 UTF-8 JSON，支持毫秒级 {@link #readManifestOnly(Path)}，
 *       列表、投票页、地图介绍页完全无需解压方块数据。</li>
 *   <li><b>Block Volume Frame</b>：自适应段编码（Uniform 单值 / RLE 游程 / Bit-Packed 位压缩）+ 调色板字符串 +
 *       方块实体 NBT，再经 DEFLATE 压缩，典型地图压缩率极高且解压速度极快。</li>
 * </ol>
 */
public final class MapPackageCodec {
    public static final int MAGIC = 0x5352454D; // "SREM"
    public static final int FORMAT_VERSION = 1;
    public static final int FLAG_HAS_BLOCKS = 1;

    private static final int MODE_UNIFORM = 0;
    private static final int MODE_RLE = 1;
    private static final int MODE_BITPACKED = 2;

    private static final int MAX_MANIFEST_BYTES = 16 * 1024 * 1024;
    private static final int MAX_BLOCKS_BYTES = 256 * 1024 * 1024;
    private static final int MAX_PALETTE_SIZE = 1_000_000;
    private static final int MAX_SECTIONS = 1_000_000;
    private static final int MAX_BLOCK_ENTITIES = 500_000;
    private static final long MAX_BE_NBT_BYTES = 2L * 1024L * 1024L;

    public record MapPackage(MapPackageManifest manifest, MapBlockPayload blocks, String sha256) {
        public boolean hasBlocks() {
            return blocks != null && !blocks.isEmpty();
        }
    }

    public record PeekResult(MapPackageManifest manifest, boolean hasBlocks, String sha256, long fileSize) {
    }

    private MapPackageCodec() {
    }

    record Encoded(byte[] bytes, String sha256) {}

    public static byte[] encode(MapPackageManifest manifest, MapBlockPayload blocks) throws IOException {
        return encodeWithHash(manifest, blocks).bytes();
    }

    static Encoded encodeWithHash(MapPackageManifest manifest, MapBlockPayload blocks) throws IOException {
        byte[] raw = blocks != null && !blocks.isEmpty() ? encodeBlockPayload(blocks) : null;
        if (raw != null && raw.length > MAX_BLOCKS_BYTES) throw new IOException("Block volume too large: " + raw.length);
        return encodeFrames(manifest, raw == null ? 0 : raw.length, raw == null ? null : deflate(raw, 6));
    }

    private static Encoded encodeFrames(MapPackageManifest manifest, int rawBlockLength, byte[] blocksCompressed) throws IOException {
        if (manifest == null) throw new IOException("Map manifest cannot be null");
        boolean hasBlocks = blocksCompressed != null;
        int flags = hasBlocks ? FLAG_HAS_BLOCKS : 0;
        byte[] manifestRaw = MapPackageManifest.toJson(manifest.ensureDefaults()).getBytes(StandardCharsets.UTF_8);
        if (manifestRaw.length > MAX_MANIFEST_BYTES) throw new IOException("Manifest too large: " + manifestRaw.length);
        byte[] manifestCompressed = deflate(manifestRaw, 6);
        if (manifestCompressed.length > MAX_MANIFEST_BYTES || hasBlocks && blocksCompressed.length > MAX_BLOCKS_BYTES)
            throw new IOException("Compressed map frame too large");

        // SHA-256 over the compressed payload frames (deterministic integrity check)
        MessageDigest md = sha256Digest();
        md.update(manifestCompressed);
        if (blocksCompressed != null) {
            md.update(blocksCompressed);
        }
        byte[] hashBytes = md.digest();

        ByteArrayOutputStream out = new ByteArrayOutputStream(64 + manifestCompressed.length
                + (blocksCompressed == null ? 0 : blocksCompressed.length));
        try (DataOutputStream data = new DataOutputStream(out)) {
            data.writeInt(MAGIC);
            data.writeShort(FORMAT_VERSION);
            data.writeShort(flags);
            data.write(hashBytes); // 32 bytes

            data.writeInt(manifestRaw.length);
            data.writeInt(manifestCompressed.length);
            data.write(manifestCompressed);

            if (hasBlocks) {
                data.writeInt(rawBlockLength);
                data.writeInt(blocksCompressed.length);
                data.write(blocksCompressed);
            }
        }
        return new Encoded(out.toByteArray(), HexFormat.of().formatHex(hashBytes));
    }

    public static MapPackage decode(byte[] bytes) throws IOException {
        try (DataInputStream data = new DataInputStream(new ByteArrayInputStream(bytes))) {
            return decodeStream(data, true);
        }
    }

    public static MapPackage readFile(Path file) throws IOException {
        try (DataInputStream data = new DataInputStream(new BufferedInputStream(Files.newInputStream(file), 32768))) {
            return decodeStream(data, true);
        }
    }

    /** 仅读取并解压 Manifest 帧，跳过方块体，耗时通常 < 1ms。 */
    public static PeekResult readManifestOnly(Path file) throws IOException {
        long size = Files.size(file);
        try (DataInputStream data = new DataInputStream(new BufferedInputStream(Files.newInputStream(file), 8192))) {
            Header header = readHeader(data);
            byte[] manifestCompressed = readExact(data, header.manifestCompressedLen, MAX_MANIFEST_BYTES);
            byte[] manifestRaw = inflate(manifestCompressed, header.manifestRawLen);
            MapPackageManifest manifest = MapPackageManifest.fromJson(new String(manifestRaw, StandardCharsets.UTF_8));
            return new PeekResult(manifest, (header.flags & FLAG_HAS_BLOCKS) != 0,
                    HexFormat.of().formatHex(header.hash), size);
        }
    }

    public static boolean isSremapFile(Path file) {
        if (file == null || !Files.isRegularFile(file)) return false;
        try (DataInputStream data = new DataInputStream(Files.newInputStream(file))) {
            return data.readInt() == MAGIC;
        } catch (IOException ignored) {
            return false;
        }
    }

    private record Header(int version, int flags, byte[] hash, int manifestRawLen, int manifestCompressedLen) {
    }

    private static Header readHeader(DataInputStream data) throws IOException {
        int magic = data.readInt();
        if (magic != MAGIC) {
            throw new IOException("Not a valid .sremap file (bad magic)");
        }
        int version = data.readUnsignedShort();
        if (version != FORMAT_VERSION) {
            throw new IOException("Unsupported .sremap format version: " + version);
        }
        int flags = data.readUnsignedShort();
        byte[] hash = readExact(data, 32, 32);
        int manifestRawLen = data.readInt();
        int manifestCompressedLen = data.readInt();
        if (manifestRawLen < 0 || manifestRawLen > MAX_MANIFEST_BYTES
                || manifestCompressedLen < 0 || manifestCompressedLen > MAX_MANIFEST_BYTES) {
            throw new IOException("Invalid manifest frame length");
        }
        return new Header(version, flags, hash, manifestRawLen, manifestCompressedLen);
    }

    record ImportFrames(MapPackage pkg, int blockLength, byte[] compressedBlocks) {
        Encoded encodeManifest(MapPackageManifest manifest) throws IOException {
            return encodeFrames(manifest, blockLength, compressedBlocks);
        }
    }

    static ImportFrames readImportFrames(Path file) throws IOException {
        try (var data = new DataInputStream(new BufferedInputStream(Files.newInputStream(file), 32768))) {
            return readFrames(data, true);
        }
    }

    private static MapPackage decodeStream(DataInputStream data, boolean verifyHash) throws IOException {
        return readFrames(data, verifyHash).pkg();
    }

    private static ImportFrames readFrames(DataInputStream data, boolean verifyHash) throws IOException {
        Header header = readHeader(data);
        byte[] manifestCompressed = readExact(data, header.manifestCompressedLen, MAX_MANIFEST_BYTES);
        int blocksRawLen = 0;
        byte[] blocksCompressed = null;
        if ((header.flags & FLAG_HAS_BLOCKS) != 0) {
            blocksRawLen = data.readInt();
            int blocksCompressedLen = data.readInt();
            if (blocksRawLen <= 0 || blocksRawLen > MAX_BLOCKS_BYTES || blocksCompressedLen <= 0)
                throw new IOException("Invalid block frame length");
            blocksCompressed = readExact(data, blocksCompressedLen, MAX_BLOCKS_BYTES);
        }
        if (data.read() != -1) throw new IOException("Unexpected bytes after map package");

        if (verifyHash) {
            MessageDigest md = sha256Digest();
            md.update(manifestCompressed);
            if (blocksCompressed != null) {
                md.update(blocksCompressed);
            }
            byte[] actual = md.digest();
            if (!java.util.Arrays.equals(actual, header.hash)) {
                throw new IOException("Map package integrity check failed (SHA-256 mismatch)");
            }
        }
        var manifest = MapPackageManifest.fromJson(new String(inflate(manifestCompressed, header.manifestRawLen), StandardCharsets.UTF_8));
        var blocks = blocksCompressed == null ? null : decodeBlockPayload(inflate(blocksCompressed, blocksRawLen));
        if (blocks != null) manifest.blockSize = new MapPackageManifest.IntPos(blocks.sizeX, blocks.sizeY, blocks.sizeZ);
        return new ImportFrames(new MapPackage(manifest, blocks, HexFormat.of().formatHex(header.hash)), blocksRawLen, blocksCompressed);
    }

    // ======================== Block Payload Encoding ========================

    private static byte[] encodeBlockPayload(MapBlockPayload payload) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream(65536);
        try (DataOutputStream data = new DataOutputStream(out)) {
            data.writeInt(payload.sizeX);
            data.writeInt(payload.sizeY);
            data.writeInt(payload.sizeZ);

            data.writeInt(payload.palette.size());
            for (String spec : payload.palette) {
                data.writeUTF(spec);
            }

            int bitsPerEntry = bitsForPalette(payload.palette.size());
            data.writeInt(payload.sections.size());
            for (MapBlockPayload.Section sec : payload.sections) {
                data.writeShort(sec.sx);
                data.writeShort(sec.sy);
                data.writeShort(sec.sz);
                if (sec.isUniform()) {
                    data.writeByte(MODE_UNIFORM);
                    writeVarInt(data, sec.uniformPaletteIndex);
                } else {
                    encodeAdaptiveSection(data, sec.indices, bitsPerEntry);
                }
            }

            data.writeInt(payload.blockEntities.size());
            for (MapBlockPayload.BlockEntityEntry be : payload.blockEntities) {
                data.writeInt(be.lx());
                data.writeInt(be.ly());
                data.writeInt(be.lz());
                ByteArrayOutputStream nbtBuf = new ByteArrayOutputStream();
                try (DataOutputStream nbtOut = new DataOutputStream(nbtBuf)) {
                    NbtIo.write(be.nbt(), nbtOut);
                }
                byte[] nbtBytes = nbtBuf.toByteArray();
                data.writeInt(nbtBytes.length);
                data.write(nbtBytes);
            }
        }
        return out.toByteArray();
    }

    /** 为每个 16×16×16 段自适应选择 RLE 与 Bit-Packed 中体积更小的方案。 */
    private static void encodeAdaptiveSection(DataOutputStream data, int[] indices, int bitsPerEntry) throws IOException {
        int runs = countRuns(indices);
        int estimatedRleBytes = runs * 3;
        int bitPackedLongs = (MapBlockPayload.SECTION_VOLUME * bitsPerEntry + 63) / 64;
        int estimatedBitPackedBytes = 5 + bitPackedLongs * 8;

        if (estimatedRleBytes <= estimatedBitPackedBytes) {
            data.writeByte(MODE_RLE);
            writeVarInt(data, runs);
            int current = indices[0];
            int count = 1;
            for (int i = 1; i < indices.length; i++) {
                if (indices[i] == current) {
                    count++;
                } else {
                    writeVarInt(data, current);
                    writeVarInt(data, count);
                    current = indices[i];
                    count = 1;
                }
            }
            writeVarInt(data, current);
            writeVarInt(data, count);
        } else {
            data.writeByte(MODE_BITPACKED);
            data.writeByte(bitsPerEntry);
            long[] packed = packBits(indices, bitsPerEntry);
            data.writeInt(packed.length);
            for (long v : packed) {
                data.writeLong(v);
            }
        }
    }

    private static MapBlockPayload decodeBlockPayload(byte[] raw) throws IOException {
        try (DataInputStream data = new DataInputStream(new ByteArrayInputStream(raw))) {
            int sizeX = data.readInt();
            int sizeY = data.readInt();
            int sizeZ = data.readInt();
            try { MapTerrain.bounds(net.minecraft.core.BlockPos.ZERO, sizeX, sizeY, sizeZ); }
            catch (RuntimeException e) { throw new IOException("Invalid block dimensions", e); }

            int paletteSize = data.readInt();
            if (paletteSize < 1 || paletteSize > MAX_PALETTE_SIZE) {
                throw new IOException("Invalid palette size: " + paletteSize);
            }
            List<String> palette = new ArrayList<>(paletteSize);
            for (int i = 0; i < paletteSize; i++) {
                palette.add(data.readUTF());
            }

            int sectionCount = data.readInt();
            if (sectionCount < 0 || sectionCount > MAX_SECTIONS) {
                throw new IOException("Invalid section count: " + sectionCount);
            }
            List<MapBlockPayload.Section> sections = new ArrayList<>(sectionCount);
            var sectionKeys = new java.util.HashSet<Long>();
            for (int i = 0; i < sectionCount; i++) {
                int sx = data.readShort();
                int sy = data.readShort();
                int sz = data.readShort();
                if (sx < 0 || sy < 0 || sz < 0 || sx * 16 >= sizeX || sy * 16 >= sizeY || sz * 16 >= sizeZ
                        || !sectionKeys.add(((long) sx << 32) | ((long) sy << 16) | sz))
                    throw new IOException("Invalid or duplicated block section");
                int mode = data.readUnsignedByte();
                if (mode == MODE_UNIFORM) {
                    int idx = readVarInt(data);
                    if (idx < 0 || idx >= paletteSize) {
                        throw new IOException("Palette index out of bounds: " + idx);
                    }
                    sections.add(new MapBlockPayload.Section(sx, sy, sz, idx));
                } else if (mode == MODE_RLE) {
                    int runCount = readVarInt(data);
                    int[] indices = new int[MapBlockPayload.SECTION_VOLUME];
                    int cursor = 0;
                    for (int r = 0; r < runCount; r++) {
                        int val = readVarInt(data);
                        int len = readVarInt(data);
                        if (val < 0 || val >= paletteSize || len <= 0 || cursor + len > MapBlockPayload.SECTION_VOLUME) {
                            throw new IOException("Corrupt RLE section data");
                        }
                        java.util.Arrays.fill(indices, cursor, cursor + len, val);
                        cursor += len;
                    }
                    if (cursor != MapBlockPayload.SECTION_VOLUME) {
                        throw new IOException("Incomplete RLE section: " + cursor);
                    }
                    sections.add(new MapBlockPayload.Section(sx, sy, sz, indices));
                } else if (mode == MODE_BITPACKED) {
                    int bitsPerEntry = data.readUnsignedByte();
                    if (bitsPerEntry < 1 || bitsPerEntry > 24) {
                        throw new IOException("Invalid bitsPerEntry: " + bitsPerEntry);
                    }
                    int longCount = data.readInt();
                    int expectedLongs = (MapBlockPayload.SECTION_VOLUME * bitsPerEntry + 63) / 64;
                    if (longCount != expectedLongs) {
                        throw new IOException("Bit-packed long count mismatch: " + longCount + " vs " + expectedLongs);
                    }
                    long[] packed = new long[longCount];
                    for (int l = 0; l < longCount; l++) {
                        packed[l] = data.readLong();
                    }
                    int[] indices = unpackBits(packed, bitsPerEntry, paletteSize);
                    sections.add(new MapBlockPayload.Section(sx, sy, sz, indices));
                } else {
                    throw new IOException("Unknown section encoding mode: " + mode);
                }
            }

            int beCount = data.readInt();
            if (beCount < 0 || beCount > MAX_BLOCK_ENTITIES) {
                throw new IOException("Invalid block entity count: " + beCount);
            }
            List<MapBlockPayload.BlockEntityEntry> blockEntities = new ArrayList<>(beCount);
            var entityPositions = new java.util.HashSet<Long>();
            for (int i = 0; i < beCount; i++) {
                int lx = data.readInt();
                int ly = data.readInt();
                int lz = data.readInt();
                if (lx < 0 || ly < 0 || lz < 0 || lx >= sizeX || ly >= sizeY || lz >= sizeZ
                        || !entityPositions.add(net.minecraft.core.BlockPos.asLong(lx, ly, lz)))
                    throw new IOException("Invalid or duplicated block entity position");
                int nbtLen = data.readInt();
                if (nbtLen < 0 || nbtLen > MAX_BE_NBT_BYTES) {
                    throw new IOException("Invalid block entity NBT length: " + nbtLen);
                }
                byte[] nbtBytes = readExact(data, nbtLen, (int) MAX_BE_NBT_BYTES);
                try (DataInputStream nbtIn = new DataInputStream(new ByteArrayInputStream(nbtBytes))) {
                    CompoundTag compound = NbtIo.read(nbtIn, NbtAccounter.create(MAX_BE_NBT_BYTES));
                    if (compound != null) {
                        blockEntities.add(new MapBlockPayload.BlockEntityEntry(lx, ly, lz, compound));
                    }
                }
            }
            if (data.read() != -1 || !MapBlockPayload.AIR_SPEC.equals(palette.getFirst()))
                throw new IOException("Invalid block frame or missing air palette index");
            return new MapBlockPayload(sizeX, sizeY, sizeZ, palette, sections, blockEntities);
        }
    }

    private static int countRuns(int[] indices) {
        int runs = 1;
        int prev = indices[0];
        for (int i = 1; i < indices.length; i++) {
            if (indices[i] != prev) {
                runs++;
                prev = indices[i];
            }
        }
        return runs;
    }

    private static int bitsForPalette(int paletteSize) {
        if (paletteSize <= 2) return 1;
        return 32 - Integer.numberOfLeadingZeros(paletteSize - 1);
    }

    private static long[] packBits(int[] values, int bitsPerEntry) {
        int totalBits = values.length * bitsPerEntry;
        long[] out = new long[(totalBits + 63) / 64];
        long mask = (1L << bitsPerEntry) - 1L;
        int bitPos = 0;
        for (int val : values) {
            int wordIdx = bitPos >>> 6;
            int offset = bitPos & 63;
            long masked = val & mask;
            out[wordIdx] |= (masked << offset);
            if (offset + bitsPerEntry > 64) {
                out[wordIdx + 1] |= (masked >>> (64 - offset));
            }
            bitPos += bitsPerEntry;
        }
        return out;
    }

    private static int[] unpackBits(long[] packed, int bitsPerEntry, int paletteSize) throws IOException {
        int[] out = new int[MapBlockPayload.SECTION_VOLUME];
        long mask = (1L << bitsPerEntry) - 1L;
        int bitPos = 0;
        for (int i = 0; i < out.length; i++) {
            int wordIdx = bitPos >>> 6;
            int offset = bitPos & 63;
            long val = (packed[wordIdx] >>> offset) & mask;
            if (offset + bitsPerEntry > 64) {
                val |= (packed[wordIdx + 1] << (64 - offset)) & mask;
            }
            int idx = (int) val;
            if (idx < 0 || idx >= paletteSize) {
                throw new IOException("Unpacked palette index out of bounds: " + idx);
            }
            out[i] = idx;
            bitPos += bitsPerEntry;
        }
        return out;
    }

    private static void writeVarInt(DataOutputStream out, int value) throws IOException {
        int v = value;
        while ((v & ~0x7F) != 0) {
            out.writeByte((v & 0x7F) | 0x80);
            v >>>= 7;
        }
        out.writeByte(v);
    }

    private static int readVarInt(DataInputStream in) throws IOException {
        int value = 0;
        int shift = 0;
        while (true) {
            int b = in.readUnsignedByte();
            value |= (b & 0x7F) << shift;
            if ((b & 0x80) == 0) {
                return value;
            }
            shift += 7;
            if (shift > 35) {
                throw new IOException("VarInt too long");
            }
        }
    }

    private static byte[] deflate(byte[] input, int level) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream(Math.min(input.length, 32768));
        Deflater deflater = new Deflater(level, false);
        try (DeflaterOutputStream dos = new DeflaterOutputStream(out, deflater, 8192)) {
            dos.write(input);
        } finally {
            deflater.end();
        }
        return out.toByteArray();
    }

    private static byte[] inflate(byte[] compressed, int expectedLen) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream(Math.min(expectedLen, 65536));
        try (InflaterInputStream iis = new InflaterInputStream(new ByteArrayInputStream(compressed))) {
            byte[] buf = new byte[8192];
            int total = 0;
            int read;
            while ((read = iis.read(buf)) >= 0) {
                total += read;
                if (total > expectedLen) {
                    throw new IOException("Inflated stream exceeds expected size " + expectedLen);
                }
                out.write(buf, 0, read);
            }
        }
        byte[] result = out.toByteArray();
        if (result.length != expectedLen) {
            throw new IOException("Inflated length mismatch: " + result.length + " vs " + expectedLen);
        }
        return result;
    }

    private static byte[] readExact(DataInputStream data, int len, int max) throws IOException {
        if (len < 0 || len > max) {
            throw new IOException("Invalid byte length: " + len);
        }
        byte[] bytes = data.readNBytes(len);
        if (bytes.length != len) {
            throw new IOException("Unexpected EOF while reading .sremap");
        }
        return bytes;
    }

    private static MessageDigest sha256Digest() {
        try {
            return MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }
}
