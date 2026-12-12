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

package io.wifi.starrailexpress.synccontent;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 同步握手（服务端 → 客户端）：携带整通道哈希 + 可差分通道的每条目 32 位指纹清单，不发全文。
 */
public record ContentHandshakeS2CPayload(
        int protocolVersion,
        Map<String, String> hashes,
        Map<String, Map<String, String>> entryFingerprints)
        implements CustomPacketPayload {

    private static final int MAX_CHANNELS = 16;
    private static final int MAX_ENTRIES_PER_CHANNEL = 16384;

    public static final Type<ContentHandshakeS2CPayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath("starrailexpress", "content_handshake"));
    public static final StreamCodec<FriendlyByteBuf, ContentHandshakeS2CPayload> CODEC = StreamCodec
            .ofMember(ContentHandshakeS2CPayload::write, ContentHandshakeS2CPayload::read);

    public ContentHandshakeS2CPayload(int protocolVersion, Map<String, String> hashes) {
        this(protocolVersion, hashes, Map.of());
    }

    public ContentHandshakeS2CPayload(
            int protocolVersion,
            Map<String, String> hashes,
            Map<String, Map<String, String>> entryFingerprints) {
        this.protocolVersion = protocolVersion;
        Map<String, String> ordered = new LinkedHashMap<>();
        if (hashes != null) {
            for (Map.Entry<String, String> entry : hashes.entrySet()) {
                if (entry.getKey() == null || entry.getValue() == null) continue;
                ordered.put(entry.getKey(), entry.getValue());
            }
        }
        this.hashes = Collections.unmodifiableMap(ordered);

        Map<String, Map<String, String>> orderedManifests = new LinkedHashMap<>();
        if (entryFingerprints != null) {
            for (Map.Entry<String, Map<String, String>> e : entryFingerprints.entrySet()) {
                if (e.getKey() == null || e.getValue() == null || e.getValue().isEmpty()) continue;
                Map<String, String> entries = new LinkedHashMap<>();
                for (Map.Entry<String, String> inner : e.getValue().entrySet()) {
                    if (inner.getKey() != null && inner.getValue() != null) {
                        entries.put(inner.getKey(), inner.getValue());
                    }
                }
                if (!entries.isEmpty()) {
                    orderedManifests.put(e.getKey(), Collections.unmodifiableMap(entries));
                }
            }
        }
        this.entryFingerprints = Collections.unmodifiableMap(orderedManifests);
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public void write(FriendlyByteBuf buf) {
        buf.writeVarInt(protocolVersion);
        buf.writeVarInt(hashes.size());
        for (Map.Entry<String, String> entry : hashes.entrySet()) {
            buf.writeUtf(entry.getKey(), 64);
            buf.writeUtf(entry.getValue(), 128);
        }
        buf.writeVarInt(entryFingerprints.size());
        for (Map.Entry<String, Map<String, String>> ch : entryFingerprints.entrySet()) {
            buf.writeUtf(ch.getKey(), 64);
            Map<String, String> items = ch.getValue();
            buf.writeVarInt(items.size());
            for (Map.Entry<String, String> item : items.entrySet()) {
                buf.writeUtf(item.getKey(), 128);
                buf.writeUtf(item.getValue(), 64);
            }
        }
    }

    public static ContentHandshakeS2CPayload read(FriendlyByteBuf buf) {
        int protocolVersion = buf.readVarInt();
        int size = Math.max(0, Math.min(MAX_CHANNELS, buf.readVarInt()));
        Map<String, String> hashes = new LinkedHashMap<>();
        for (int i = 0; i < size; i++) {
            hashes.put(buf.readUtf(64), buf.readUtf(128));
        }
        int manifestCount = Math.max(0, Math.min(MAX_CHANNELS, buf.readVarInt()));
        Map<String, Map<String, String>> manifests = new LinkedHashMap<>();
        for (int i = 0; i < manifestCount; i++) {
            String chId = buf.readUtf(64);
            int entryCount = Math.max(0, Math.min(MAX_ENTRIES_PER_CHANNEL, buf.readVarInt()));
            Map<String, String> entries = new LinkedHashMap<>(entryCount);
            for (int j = 0; j < entryCount; j++) {
                entries.put(buf.readUtf(128), buf.readUtf(64));
            }
            manifests.put(chId, entries);
        }
        return new ContentHandshakeS2CPayload(protocolVersion, hashes, manifests);
    }
}
