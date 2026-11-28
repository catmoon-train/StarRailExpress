package io.wifi.starrailexpress.mapsystem;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

class MapPackageCodecTest {
    @TempDir
    Path tempDir;

    @Test
    void roundTripUniformRleBitPackedAndBlockEntitiesWithHighCompression() throws Exception {
        // 构造 48x32x48 地图体积：涵盖全空气段、单值 Uniform 段、RLE 规则段、高熵 Bit-Packed 段与方块实体 NBT
        MapBlockPayload.Builder builder = new MapBlockPayload.Builder(48, 32, 48);

        // Section (0,0,0): Uniform 单值段
        for (int y = 0; y < 16; y++) {
            for (int x = 0; x < 16; x++) {
                for (int z = 0; z < 16; z++) {
                    builder.setBlock(x, y, z, "minecraft:stone");
                }
            }
        }

        // Section (1,0,0): RLE 规则条纹段
        for (int y = 0; y < 16; y++) {
            String spec = (y % 2 == 0) ? "minecraft:oak_planks" : "minecraft:glass";
            for (int x = 16; x < 32; x++) {
                for (int z = 0; z < 16; z++) {
                    builder.setBlock(x, y, z, spec);
                }
            }
        }

        // Section (2,1,2): 高熵伪随机段（触发 Bit-Packed 编码）
        Random rng = new Random(42L);
        String[] specs = {
                "minecraft:stone", "minecraft:oak_planks", "minecraft:deepslate_bricks",
                "minecraft:iron_block", "minecraft:gold_block", "minecraft:glass",
                "minecraft:oak_stairs[facing=north,half=bottom]", "minecraft:redstone_lamp[lit=true]"
        };
        for (int y = 16; y < 32; y++) {
            for (int x = 32; x < 48; x++) {
                for (int z = 32; z < 48; z++) {
                    builder.setBlock(x, y, z, specs[rng.nextInt(specs.length)]);
                }
            }
        }

        CompoundTag beTag = new CompoundTag();
        beTag.putString("id", "starrailexpress:small_door");
        beTag.putString("keyName", "Room 1");
        beTag.putInt("x", 999);
        builder.addBlockEntity(17, 2, 5, beTag);

        MapBlockPayload originalPayload = builder.build();

        MapPackageManifest manifest = new MapPackageManifest().ensureDefaults();
        manifest.id = "season1/express_test";
        manifest.defaultOrigin = new MapPackageManifest.IntPos(100, 64, -200);
        manifest.blockSize = new MapPackageManifest.IntPos(48, 32, 48);
        manifest.vote.displayName = "星穹测试列车";
        manifest.vote.minCount = 4;
        manifest.vote.maxCount = 24;
        manifest.roomCount = 2;
        manifest.roomPositions.put(1, new MapPackageManifest.Vec3Data(5.5, 2.0, 6.5));
        manifest.roomPositions.put(2, new MapPackageManifest.Vec3Data(12.5, 2.0, 6.5));
        manifest.taskPoints.add(new MapPackageManifest.TaskPointEntry(10, 2, 10, 1, "餐桌任务", true));
        manifest.waypoints.add(new MapPackageManifest.WaypointEntry("驾驶室", 2, 3, 4, 0xFFD4AF37));

        byte[] encoded = MapPackageCodec.encode(manifest, originalPayload);
        // 73,728 方块体积压缩后应极小（远小于 16 KB）
        assertTrue(encoded.length < 16 * 1024, "Expected compact .sremap size, got " + encoded.length);

        Path file = tempDir.resolve("express_test.sremap");
        Files.write(file, encoded);

        // 验证 Manifest-only 极速窥探不解压方块即可读取元数据
        MapPackageCodec.PeekResult peek = MapPackageCodec.readManifestOnly(file);
        assertTrue(peek.hasBlocks());
        assertEquals("season1/express_test", peek.manifest().id);
        assertEquals("星穹测试列车", peek.manifest().vote.displayName);
        assertEquals(1, peek.manifest().taskPoints.size());

        // 验证完整解码 + SHA-256 校验
        MapPackageCodec.MapPackage decoded = MapPackageCodec.readFile(file);
        assertEquals(peek.sha256(), decoded.sha256());
        assertNotNull(decoded.blocks());
        assertEquals(48, decoded.blocks().sizeX);
        assertEquals(32, decoded.blocks().sizeY);
        assertEquals(48, decoded.blocks().sizeZ);
        assertEquals(3, decoded.blocks().sections.size());
        assertEquals(1, decoded.blocks().blockEntities.size());
        assertEquals("Room 1", decoded.blocks().blockEntities.getFirst().nbt().getString("keyName"));
        // 确认方块实体已剥离绝对坐标，保证跨世界可平移
        assertFalse(decoded.blocks().blockEntities.getFirst().nbt().contains("x"));

        // 验证自定义目标坐标平移（投放至新世界 (500, 100, -800)）
        MapPackageManifest placed = decoded.manifest().resolveToWorld(new BlockPos(500, 100, -800));
        assertEquals(MapPackageManifest.CoordinateSpace.WORLD, placed.coordinateSpace);
        assertEquals(505.5, placed.roomPositions.get(1).x, 1e-6);
        assertEquals(102.0, placed.roomPositions.get(1).y, 1e-6);
        assertEquals(-793.5, placed.roomPositions.get(1).z, 1e-6);
        assertEquals(510, placed.taskPoints.getFirst().x);
        assertEquals(102, placed.taskPoints.getFirst().y);
        assertEquals(-790, placed.taskPoints.getFirst().z);
        assertEquals(502, placed.waypoints.getFirst().x);

        // 验证篡改字节后 SHA-256 校验报错
        byte[] corrupted = encoded.clone();
        corrupted[corrupted.length - 1] ^= 0x55;
        assertThrows(Exception.class, () -> MapPackageCodec.decode(corrupted));
    }
}
