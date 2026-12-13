package org.agmas.noellesroles.game.modes.echo.rules;
import io.wifi.utils.SreI18n;

import com.google.gson.*;
import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonToken;
import java.io.*;
import java.math.BigDecimal;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;

/** 有界、拒绝重复/未知字段的规则覆盖；无文件才使用默认，坏文件绝不静默回退。 */
public final class EchoRuleRepository {
    public record Snapshot(EchoRuleConfig values,String hash,String sourceDigest) { }
    private static final int MAX_BYTES=65536;
    private static final Gson GSON=new GsonBuilder().setPrettyPrinting().create();
    private EchoRuleRepository() { }
    private static byte[] bytes(Path worldRoot) throws IOException {
        Path root=worldRoot.toRealPath(),dir=root.resolve("echo_freight"),path=dir.resolve("rules.json");
        if(Files.isSymbolicLink(dir) || Files.isSymbolicLink(path)) throw new IOException(SreI18n.tr("sre.auto.11faf470326f"));
        if(!Files.exists(path,LinkOption.NOFOLLOW_LINKS)) return null;
        if(!Files.isRegularFile(path,LinkOption.NOFOLLOW_LINKS)) throw new IOException(SreI18n.tr("sre.auto.9047a67a5a41"));
        try(var input=Files.newInputStream(path)) {
            byte[] bytes=input.readNBytes(MAX_BYTES+1);
            if(bytes.length>MAX_BYTES) throw new IOException(SreI18n.tr("sre.auto.f2ffa445c05b"));
            return bytes;
        }
    }
    public static String digest(Path worldRoot) throws IOException { var bytes=bytes(worldRoot); return bytes==null?"absent":hash(bytes); }
    public static Snapshot load(Path worldRoot) throws IOException {
        byte[] bytes=bytes(worldRoot);
        if(bytes==null) return snapshot(EchoRuleConfig.DEFAULT,"absent");
        String json=StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(bytes)).toString();
        return snapshot(parse(json),hash(bytes));
    }
    private static Snapshot snapshot(EchoRuleConfig config,String source) { return new Snapshot(config,hash(GSON.toJson(effective(config)).getBytes(StandardCharsets.UTF_8)),source); }
    public static String hash(EchoRuleConfig config) { return snapshot(config,"").hash(); }
    private static JsonObject effective(EchoRuleConfig config) {
        var root=external(config); var cards=new JsonObject();
        org.agmas.noellesroles.game.modes.echo.cards.EchoCardRegistry.all().stream().sorted(Comparator.comparing(org.agmas.noellesroles.game.modes.echo.cards.EchoCardDefinition::id)).forEach(base -> {
            var card=config.card(base.id()); var fields=new JsonObject(); fields.addProperty("weight",card.weight());
            new TreeMap<>(card.params()).forEach((name,value) -> fields.addProperty(name,BigDecimal.valueOf(value).stripTrailingZeros())); cards.add(card.shortId(),fields);
        }); root.add("cards",cards); return root;
    }
    private static String hash(byte[] bytes) {
        try { return HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(bytes)); }
        catch(java.security.NoSuchAlgorithmException impossible) { throw new IllegalStateException(impossible); }
    }
    public static EchoRuleConfig parse(String json) throws IOException {
        if(json==null || json.getBytes(StandardCharsets.UTF_8).length>MAX_BYTES || json.startsWith("\uFEFF")) throw new IOException(SreI18n.tr("sre.auto.7c379105e432"));
        try(var reader=new JsonReader(new StringReader(json))) {
            reader.setLenient(false);
            JsonObject object=read(reader,0);
            if(reader.peek()!=JsonToken.END_DOCUMENT) throw new IOException(SreI18n.tr("sre.auto.617ef4e9c103"));
            if(object.has("schemaVersion")) {
                var schema=object.remove("schemaVersion");
                if(!schema.isJsonPrimitive() || !schema.getAsJsonPrimitive().isNumber() || schema.getAsBigDecimal().compareTo(BigDecimal.ONE)!=0) throw new IOException(SreI18n.tr("sre.auto.5bcf36875734"));
            }
            return (EchoRuleConfig)merge(EchoRuleConfig.DEFAULT,object,"rules");
        } catch(ReflectiveOperationException | RuntimeException invalid) { throw new IOException(SreI18n.tr("sre.auto.bcef4a0a6fbe")+invalid.getMessage(),invalid); }
    }
    private static JsonObject read(JsonReader reader,int depth) throws IOException {
        if(depth>6 || reader.peek()!=JsonToken.BEGIN_OBJECT) throw new IOException(SreI18n.tr("sre.auto.a3f388961c0b"));
        reader.beginObject(); var object=new JsonObject();
        while(reader.hasNext()) {
            String key=reader.nextName();
            if(key.length()>64 || object.has(key)) throw new IOException(SreI18n.tr("sre.auto.33eb7da3c8fd")+key);
            if(reader.peek()==JsonToken.BEGIN_OBJECT) object.add(key,read(reader,depth+1));
            else if(reader.peek()==JsonToken.NUMBER) {
                String number=reader.nextString(); if(number.length()>64) throw new IOException(SreI18n.tr("sre.auto.91642d5d9eab"));
                object.add(key,new JsonPrimitive(new BigDecimal(number)));
            } else throw new IOException(SreI18n.tr("sre.auto.c89167f8f599")+key);
        }
        reader.endObject(); return object;
    }
    private static String key(String internal) { return internal.endsWith("Ticks")?internal.substring(0,internal.length()-5)+"Seconds":internal; }
    private static Object merge(Record defaults,JsonObject overrides,String path) throws ReflectiveOperationException,IOException {
        var components=defaults.getClass().getRecordComponents(); var names=new HashSet<String>();
        for(var c:components) names.add(key(c.getName()));
        for(String supplied:overrides.keySet()) if(!names.contains(supplied)) throw new IOException(SreI18n.tr("sre.auto.dd2b786c848a")+path+"."+supplied);
        Object[] values=new Object[components.length]; Class<?>[] types=new Class<?>[components.length];
        for(int n=0;n<components.length;n++) {
            var c=components[n]; types[n]=c.getType(); Object old=c.getAccessor().invoke(defaults); var supplied=overrides.get(key(c.getName()));
            if(supplied==null) { values[n]=old; continue; }
            String field=path+"."+key(c.getName());
            if(old instanceof EchoCardTuning) { values[n]=cardTuning(supplied); continue; }
            if(old instanceof Record record) {
                if(!supplied.isJsonObject()) throw new IOException(field+SreI18n.tr("sre.auto.a5ba21f15c2c"));
                values[n]=merge(record,supplied.getAsJsonObject(),field); continue;
            }
            if(!supplied.isJsonPrimitive() || !supplied.getAsJsonPrimitive().isNumber()) throw new IOException(field+SreI18n.tr("sre.auto.f245b5630029"));
            BigDecimal number=supplied.getAsBigDecimal();
            if(c.getName().endsWith("Ticks")) number=number.multiply(BigDecimal.valueOf(20));
            try {
                if(c.getType()==int.class) values[n]=number.intValueExact();
                else { double value=number.doubleValue(); if(!Double.isFinite(value)) throw new ArithmeticException(); values[n]=value; }
            } catch(ArithmeticException invalid) { throw new IOException(field+SreI18n.tr("sre.auto.9000c5316ff0"),invalid); }
        }
        try { return defaults.getClass().getDeclaredConstructor(types).newInstance(values); }
        catch(java.lang.reflect.InvocationTargetException invalid) { throw new IOException(path+": "+invalid.getCause().getMessage(),invalid.getCause()); }
    }
    private static EchoCardTuning cardTuning(JsonElement supplied) throws IOException {
        if(!supplied.isJsonObject()) throw new IOException(SreI18n.tr("sre.auto.9db669d87e03"));
        var result=new TreeMap<String,Map<String,Double>>();
        for(var entry:supplied.getAsJsonObject().entrySet()) {
            var card=org.agmas.noellesroles.game.modes.echo.cards.EchoCardRegistry.require("noellesroles:echo/"+entry.getKey());
            if(!entry.getValue().isJsonObject()) throw new IOException(SreI18n.tr("sre.auto.cad84b3b426d"));
            var values=new TreeMap<String,Double>();
            for(var field:entry.getValue().getAsJsonObject().entrySet()) {
                String internal=field.getKey().endsWith("Seconds")?field.getKey().substring(0,field.getKey().length()-7)+"Ticks":field.getKey();
                if(field.getKey().endsWith("Ticks") || !EchoCardTuning.allowed(card,internal)) throw new IOException(SreI18n.tr("sre.auto.b8ef06856c31")+entry.getKey()+"."+field.getKey());
                if(!field.getValue().isJsonPrimitive() || !field.getValue().getAsJsonPrimitive().isNumber()) throw new IOException(SreI18n.tr("sre.auto.59113c722970"));
                BigDecimal number=field.getValue().getAsBigDecimal();
                if(internal.endsWith("Ticks")) { number=number.multiply(BigDecimal.valueOf(20)); number.intValueExact(); }
                values.put(internal,number.doubleValue());
            }
            result.put(entry.getKey(),values);
        }
        return new EchoCardTuning(result);
    }
    public static String json(EchoRuleConfig config) { return GSON.toJson(external(config)); }
    /** 生成受支持字段的完整示例（外部时间全部是秒）；不写世界文件。 */
    public static String example() { var root=external(EchoRuleConfig.DEFAULT); root.addProperty("schemaVersion",1); return GSON.toJson(root)+"\n"; }
    private static JsonObject external(Record record) {
        var result=new JsonObject();
        try {
            for(var c:record.getClass().getRecordComponents()) {
                Object value=c.getAccessor().invoke(record);
                if(value instanceof EchoCardTuning tuning) {
                    var cards=new JsonObject();
                    tuning.overrides().forEach((id,fields) -> {
                        var card=new JsonObject(); fields.forEach((name,amount) -> {
                            BigDecimal number=BigDecimal.valueOf(amount);
                            if(name.endsWith("Ticks")) number=number.divide(BigDecimal.valueOf(20));
                            card.addProperty(key(name),number.stripTrailingZeros());
                        }); cards.add(id,card);
                    }); result.add(c.getName(),cards);
                }
                else if(value instanceof Record nested) result.add(key(c.getName()),external(nested));
                else {
                    BigDecimal number=new BigDecimal(value.toString());
                    if(c.getName().endsWith("Ticks")) number=number.divide(BigDecimal.valueOf(20));
                    result.addProperty(key(c.getName()),number.stripTrailingZeros());
                }
            }
        } catch(ReflectiveOperationException impossible) { throw new IllegalStateException(impossible); }
        return result;
    }
}
