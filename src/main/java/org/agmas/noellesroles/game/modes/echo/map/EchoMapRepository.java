package org.agmas.noellesroles.game.modes.echo.map;
import io.wifi.utils.SreI18n;

import org.agmas.noellesroles.game.modes.echo.rules.EchoRosterPolicy;
import com.google.gson.*;
import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonToken;

import java.io.*;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Set;

/** 有界、严格的地图侧文件读取；不接受绝对路径、缺失字段或符号链接越界。 */
public final class EchoMapRepository {
    private static final int MAX_BYTES = 1024 * 1024;
    private static final Gson GSON = new Gson();
    private EchoMapRepository() { }

    public static EchoMapConfig load(Path worldRoot, String mapId) throws IOException {
        if (mapId == null || mapId.length() > 128 || !mapId.matches("[a-z0-9_-]+(?:/[a-z0-9_-]+)*")) {
            throw new IOException(SreI18n.tr("sre.auto.a2e8eb875b56"));
        }
        Path world = worldRoot.toRealPath();
        Path root = world.resolve("echo_freight/maps").normalize();
        Path file = root.resolve(mapId + ".json").normalize();
        if (!file.startsWith(root) || !file.toRealPath().startsWith(root.toRealPath()) || !root.toRealPath().startsWith(world)) {
            throw new IOException(SreI18n.tr("sre.auto.dffd4593f3c1"));
        }
        byte[] bytes;
        try (InputStream input = Files.newInputStream(file)) { bytes = input.readNBytes(MAX_BYTES + 1); }
        if (bytes.length > MAX_BYTES) throw new IOException(SreI18n.tr("sre.auto.38b86d4d2657"));
        EchoMapConfig config = parse(new String(bytes, StandardCharsets.UTF_8));
        if (!config.mapId().equals(mapId)) throw new IOException(SreI18n.tr("sre.auto.083180989193"));
        return config;
    }

    public static void requireMapId(String mapId) throws IOException {
        if(mapId==null || mapId.length()>128 || !mapId.matches("[a-z0-9_-]+(?:/[a-z0-9_-]+)*")) throw new IOException(SreI18n.tr("sre.auto.a2e8eb875b56"));
    }
    private static Path destination(Path worldRoot,String mapId,boolean create) throws IOException {
        requireMapId(mapId); Path world=worldRoot.toRealPath(); Path file=world.resolve("echo_freight/maps").resolve(mapId+".json").normalize();
        if(!file.startsWith(world.resolve("echo_freight/maps"))) throw new IOException(SreI18n.tr("sre.auto.dffd4593f3c1"));
        Path part=world;
        for(Path segment:world.relativize(file)) {
            part=part.resolve(segment);
            if(Files.isSymbolicLink(part) || Files.exists(part) && !part.toRealPath().startsWith(world)) throw new IOException(SreI18n.tr("sre.auto.d254ac512956"));
        }
        if(create) Files.createDirectories(file.getParent());
        return file;
    }
    public static String digest(Path worldRoot,String mapId) throws IOException {
        Path file=destination(worldRoot,mapId,false);
        if(!Files.exists(file)) return "";
        if(!Files.isRegularFile(file)) throw new IOException(SreI18n.tr("sre.auto.000bbc71dc0d"));
        byte[] bytes;
        try(InputStream input=Files.newInputStream(file)) { bytes=input.readNBytes(MAX_BYTES+1); }
        if(bytes.length>MAX_BYTES) throw new IOException(SreI18n.tr("sre.auto.38b86d4d2657"));
        try { return java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(bytes)); }
        catch(java.security.NoSuchAlgorithmException impossible) { throw new IllegalStateException(impossible); }
    }
    /** expectedDigest为空只允许新建；覆盖必须持有管理员确认时的原文件摘要。 */
    public static Path save(Path worldRoot,EchoMapConfig map,String expectedDigest) throws IOException {
        requireMapId(map.mapId());
        if(!map.coordinateSpace().equals("template")) throw new IOException(SreI18n.tr("sre.auto.0abb7b484072"));
        for(int count=EchoRosterPolicy.MIN_PLAYERS;count<=EchoMapValidator.validationPlayerLimit(map);count++) {
            var errors=EchoMapValidator.validate(map,count);
            if(!errors.isEmpty()) throw new IOException("N="+count+": "+String.join("; ",errors.stream().limit(8).toList()));
        }
        String json=new GsonBuilder().setPrettyPrinting().create().toJson(map)+"\n";
        byte[] bytes=json.getBytes(StandardCharsets.UTF_8);
        if(bytes.length>MAX_BYTES) throw new IOException(SreI18n.tr("sre.auto.38b86d4d2657"));
        parse(json);
        if(expectedDigest==null || !expectedDigest.equals(digest(worldRoot,map.mapId()))) throw new IOException(SreI18n.tr("sre.auto.326fdfc0aa50"));
        Path file=destination(worldRoot,map.mapId(),true),temporary=Files.createTempFile(file.getParent(),".echo-map-",".tmp");
        try {
            Files.write(temporary,bytes);
            if(!expectedDigest.equals(digest(worldRoot,map.mapId()))) throw new IOException(SreI18n.tr("sre.auto.326fdfc0aa50"));
            if(expectedDigest.isEmpty()) Files.move(temporary,file,java.nio.file.StandardCopyOption.ATOMIC_MOVE);
            else Files.move(temporary,file,java.nio.file.StandardCopyOption.ATOMIC_MOVE,java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        } finally { Files.deleteIfExists(temporary); }
        return file;
    }

    public static EchoMapConfig parse(String json) throws IOException {
        if (json == null || json.length() > MAX_BYTES) throw new IOException(SreI18n.tr("sre.auto.d81251c7440e"));
        try (JsonReader reader = new JsonReader(new StringReader(json))) {
            reader.setLenient(false);
            JsonElement tree = read(reader, 0);
            if (reader.peek() != JsonToken.END_DOCUMENT) throw new IOException(SreI18n.tr("sre.auto.d7d79023539a"));
            // 旧独立中立出生点可省略；存在时仍严格解析并原样保存，运行时不使用。
            if(tree.isJsonObject() && !tree.getAsJsonObject().has("brokerSpawns"))
                tree.getAsJsonObject().add("brokerSpawns",new JsonArray());
            requireFields(tree, EchoMapConfig.class, "map");
            EchoMapConfig map = GSON.fromJson(tree, EchoMapConfig.class);
            if (!map.coordinateSpace().equals("template")) throw new IOException(SreI18n.tr("sre.auto.196d32515b95"));
            return map;
        } catch (RuntimeException exception) {
            throw new IOException(SreI18n.tr("sre.auto.bcfd5909c826") + exception.getMessage(), exception);
        }
    }

    private static JsonElement read(JsonReader reader, int depth) throws IOException {
        if (depth > 16) throw new IOException(SreI18n.tr("sre.auto.301bce0a78b6"));
        return switch (reader.peek()) {
            case BEGIN_OBJECT -> {
                JsonObject object = new JsonObject();
                Set<String> keys = new HashSet<>();
                reader.beginObject();
                while (reader.hasNext()) {
                    String key = reader.nextName();
                    if (key.length() > 128 || !keys.add(key)) throw new IOException(SreI18n.tr("sre.auto.222724402b24") + key);
                    object.add(key, read(reader, depth + 1));
                    if (keys.size() > 128) throw new IOException(SreI18n.tr("sre.auto.83a7a5c1a9c3"));
                }
                reader.endObject();
                yield object;
            }
            case BEGIN_ARRAY -> {
                JsonArray array = new JsonArray();
                reader.beginArray();
                while (reader.hasNext()) {
                    if (array.size() >= 128) throw new IOException(SreI18n.tr("sre.auto.aab197592811"));
                    array.add(read(reader, depth + 1));
                }
                reader.endArray();
                yield array;
            }
            case STRING -> {
                String value = reader.nextString();
                if (value.length() > 256) throw new IOException(SreI18n.tr("sre.auto.d9186a84e4be"));
                yield new JsonPrimitive(value);
            }
            case NUMBER -> {
                String value = reader.nextString();
                double number = Double.parseDouble(value);
                if (!Double.isFinite(number)) throw new IOException(SreI18n.tr("sre.auto.8fc4b16680cc"));
                yield new JsonPrimitive(new java.math.BigDecimal(value));
            }
            case BOOLEAN -> new JsonPrimitive(reader.nextBoolean());
            default -> throw new IOException(SreI18n.tr("sre.auto.e67f32d92f8f"));
        };
    }

    private static void requireFields(JsonElement element, Type type, String path) throws IOException {
        if (type instanceof ParameterizedType parameterized) {
            if (!element.isJsonArray()) throw new IOException(path + SreI18n.tr("sre.auto.56b478be362c"));
            for (JsonElement child : element.getAsJsonArray()) requireFields(child, parameterized.getActualTypeArguments()[0], path + "[]");
            return;
        }
        Class<?> clazz = (Class<?>) type;
        if (clazz.isRecord()) {
            if (!element.isJsonObject()) throw new IOException(path + SreI18n.tr("sre.auto.a5ba21f15c2c"));
            JsonObject object = element.getAsJsonObject();
            Set<String> expected = new HashSet<>();
            for (var component : clazz.getRecordComponents()) {
                expected.add(component.getName());
                if (!object.has(component.getName()) || object.get(component.getName()).isJsonNull()) {
                    throw new IOException(path + "." + component.getName() + SreI18n.tr("sre.auto.d56b7e3c4269"));
                }
                requireFields(object.get(component.getName()), component.getGenericType(), path + "." + component.getName());
            }
            if (!expected.containsAll(object.keySet())) throw new IOException(path + SreI18n.tr("sre.auto.848757d74a7f"));
        } else {
            if (!element.isJsonPrimitive()) throw new IOException(path + SreI18n.tr("sre.auto.7ac77ce20448"));
            JsonPrimitive value = element.getAsJsonPrimitive();
            if (clazz == String.class && !value.isString() || clazz == boolean.class && !value.isBoolean()
                    || clazz != String.class && clazz != boolean.class && !value.isNumber()) throw new IOException(path + SreI18n.tr("sre.auto.b70e4a520407"));
            if (clazz == int.class) {
                double number = value.getAsDouble();
                if (number != Math.rint(number) || number < Integer.MIN_VALUE || number > Integer.MAX_VALUE) {
                    throw new IOException(path + SreI18n.tr("sre.auto.b02183982488"));
                }
            }
        }
    }
}
