package io.wifi.starrailexpress.synccontent;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import io.netty.buffer.Unpooled;
import io.wifi.starrailexpress.customrole.CustomRoleData;
import net.minecraft.SharedConstants;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.Bootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class ContentEntryDiffSyncTest {

    @BeforeAll
    static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void storyFieldAndCanonicalFingerprintStability() {
        CustomRoleData role = new CustomRoleData();
        role.englishId = "train_chronicler";
        role.displayName = "列车记录者";
        role.story = "第一幕：登上星穹列车\\n第二幕：寻找失落的真相。";
        role.sanitize();
        assertEquals("第一幕：登上星穹列车\\n第二幕：寻找失落的真相。", role.story);

        String orderA = "{\"roles\":[{\"englishId\":\"train_chronicler\",\"story\":\"Line1\\nLine2\",\"colorR\":120}]}";
        String orderB = "{\"roles\":[{\"colorR\":120,\"story\":\"Line1\\nLine2\",\"englishId\":\"train_chronicler\"}]}";

        ContentEntryManifest.Snapshot snapA = ContentEntryManifest.buildSnapshot(ContentChannel.CUSTOM_ROLE, orderA);
        ContentEntryManifest.Snapshot snapB = ContentEntryManifest.buildSnapshot(ContentChannel.CUSTOM_ROLE, orderB);

        assertEquals(snapA.fingerprints(), snapB.fingerprints());
        assertEquals(snapA.channelHash(), snapB.channelHash());
        assertTrue(SyncCodec.isValidEntryFingerprint(snapA.fingerprints().get("train_chronicler")));
    }

    @Test
    void incrementalDiffSyncTransfersOnlyChangedEntriesAndPersistsAcrossRestart(@TempDir Path cacheDir) throws Exception {
        String rolesV1 = buildRolesJson(List.of(
                roleObj("role_a", "Role A", "Story A v1"),
                roleObj("detective_x", "Detective X", "Story X v1"),
                roleObj("role_b", "Role B", "Story B v1"),
                roleObj("role_c", "Role C", "Story C v1"),
                roleObj("role_old", "Old Role", "Old Story")
        ));
        ContentEntryManifest.Snapshot snapV1 = ContentEntryManifest.buildSnapshot(ContentChannel.CUSTOM_ROLE, rolesV1);

        // 客户端首次同步写入持久化条目缓存
        ContentEntryCache cacheRun1 = new ContentEntryCache(cacheDir);
        cacheRun1.ingestChannelJson(ContentChannel.CUSTOM_ROLE, snapV1.canonicalChannelJson());

        // 模拟客户端重启后重新挂载同一缓存目录
        ContentEntryCache cacheRun2 = new ContentEntryCache(cacheDir);
        String hitV1 = cacheRun2.assembleIfComplete(ContentChannel.CUSTOM_ROLE, snapV1.fingerprints());
        assertNotNull(hitV1);
        assertEquals(snapV1.channelHash(), SyncCodec.hash(ContentChannel.CUSTOM_ROLE, hitV1));

        // 服务端更新：detective_x 修改故事，新增 phantom_y，删除 role_old，其余 3 个职业完全不变
        String rolesV2 = buildRolesJson(List.of(
                roleObj("role_a", "Role A", "Story A v1"),
                roleObj("detective_x", "Detective X", "Story X v2 - updated!"),
                roleObj("role_b", "Role B", "Story B v1"),
                roleObj("role_c", "Role C", "Story C v1"),
                roleObj("phantom_y", "Phantom Y", "Brand new story")
        ));
        ContentEntryManifest.Snapshot snapV2 = ContentEntryManifest.buildSnapshot(ContentChannel.CUSTOM_ROLE, rolesV2);

        List<String> missing = cacheRun2.findMissingIds(ContentChannel.CUSTOM_ROLE, snapV2.fingerprints());
        assertEquals(List.of("detective_x", "phantom_y"), missing);

        // 服务端只打包缺失的 2 条，经 deflate + ContentDiffDataS2CPayload 传输到客户端
        Map<String, String> subset = new LinkedHashMap<>();
        for (String id : missing) {
            subset.put(id, snapV2.entryJsonById().get(id));
        }
        byte[] compressedDiff = SyncCodec.deflate(ContentEntryManifest.encodeDiffEntries(subset));
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        new ContentDiffDataS2CPayload(ContentChannel.CUSTOM_ROLE.id(), snapV2.channelHash(), 0, 1, compressedDiff).write(buf);
        ContentDiffDataS2CPayload decodedPkt = ContentDiffDataS2CPayload.read(buf);

        String inflatedDiff = SyncCodec.inflateToString(decodedPkt.data());
        Map<String, String> decodedEntries = ContentEntryManifest.decodeDiffEntries(ContentChannel.CUSTOM_ROLE, inflatedDiff);
        assertEquals(2, decodedEntries.size());
        cacheRun2.putEntries(ContentChannel.CUSTOM_ROLE, decodedEntries);

        String assembledV2 = cacheRun2.assembleIfComplete(ContentChannel.CUSTOM_ROLE, snapV2.fingerprints());
        assertNotNull(assembledV2);
        assertEquals(snapV2.channelHash(), SyncCodec.hash(ContentChannel.CUSTOM_ROLE, assembledV2));

        // 若服务端将 detective_x 回滚回 v1 故事，本地条目缓存中仍保留 v1 指纹 -> 零请求完全命中
        String rolesV3 = buildRolesJson(List.of(
                roleObj("role_a", "Role A", "Story A v1"),
                roleObj("detective_x", "Detective X", "Story X v1"),
                roleObj("role_b", "Role B", "Story B v1"),
                roleObj("role_c", "Role C", "Story C v1"),
                roleObj("phantom_y", "Phantom Y", "Brand new story")
        ));
        ContentEntryManifest.Snapshot snapV3 = ContentEntryManifest.buildSnapshot(ContentChannel.CUSTOM_ROLE, rolesV3);
        assertTrue(cacheRun2.findMissingIds(ContentChannel.CUSTOM_ROLE, snapV3.fingerprints()).isEmpty());
        assertEquals(snapV3.channelHash(),
                SyncCodec.hash(ContentChannel.CUSTOM_ROLE,
                        cacheRun2.assembleIfComplete(ContentChannel.CUSTOM_ROLE, snapV3.fingerprints())));

        // 自定义物品也走同一套按条目指纹差分缓存
        String itemsJson = "{\"items\":[{\"id\":\"dagger_a\",\"displayName\":\"Dagger A\"},{\"id\":\"potion_b\",\"displayName\":\"Potion B\"}]}";
        ContentEntryManifest.Snapshot itemSnap = ContentEntryManifest.buildSnapshot(ContentChannel.CUSTOM_ITEM, itemsJson);
        cacheRun2.ingestChannelJson(ContentChannel.CUSTOM_ITEM, itemSnap.canonicalChannelJson());
        assertTrue(cacheRun2.findMissingIds(ContentChannel.CUSTOM_ITEM, itemSnap.fingerprints()).isEmpty());
    }

    @Test
    void handshakeAndDiffPayloadsCodecRoundTrip() {
        Map<String, String> hashes = Map.of("custom_item", "abc", "custom_role", "def");
        Map<String, String> roleManifest = new LinkedHashMap<>();
        roleManifest.put("alpha", "0123456789abcdef0123456789abcdef");
        roleManifest.put("beta", "fedcba9876543210fedcba9876543210");
        ContentHandshakeS2CPayload hs = new ContentHandshakeS2CPayload(
                ContentChannel.PROTOCOL_VERSION,
                hashes,
                Map.of("custom_role", roleManifest));

        FriendlyByteBuf hsBuf = new FriendlyByteBuf(Unpooled.buffer());
        hs.write(hsBuf);
        ContentHandshakeS2CPayload hsRead = ContentHandshakeS2CPayload.read(hsBuf);
        assertEquals(ContentChannel.PROTOCOL_VERSION, hsRead.protocolVersion());
        assertEquals("def", hsRead.hashes().get("custom_role"));
        assertEquals(roleManifest, hsRead.entryFingerprints().get("custom_role"));

        ContentDiffRequestC2SPayload req = new ContentDiffRequestC2SPayload(
                "custom_role", "def", List.of("alpha", "beta"));
        FriendlyByteBuf reqBuf = new FriendlyByteBuf(Unpooled.buffer());
        req.write(reqBuf);
        ContentDiffRequestC2SPayload reqRead = ContentDiffRequestC2SPayload.read(reqBuf);
        assertEquals("custom_role", reqRead.channel());
        assertEquals("def", reqRead.manifestHash());
        assertEquals(List.of("alpha", "beta"), reqRead.missingIds());
    }

    private static JsonObject roleObj(String id, String name, String story) {
        JsonObject o = new JsonObject();
        o.addProperty("englishId", id);
        o.addProperty("displayName", name);
        o.addProperty("story", story);
        return o;
    }

    private static String buildRolesJson(List<JsonObject> list) {
        JsonArray arr = new JsonArray();
        list.forEach(arr::add);
        JsonObject root = new JsonObject();
        root.add("roles", arr);
        return root.toString();
    }
}
