package io.wifi.starrailexpress.train;

import com.google.gson.Gson;
import io.wifi.starrailexpress.content.block_entity.MinigameQuestBlockEntity;
import io.wifi.starrailexpress.content.block_entity.SmallDoorBlockEntity;
import io.wifi.starrailexpress.mapsystem.BlockStateSerializer;
import io.wifi.starrailexpress.mapsystem.MapTerrain;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.utils.MapScanner;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.regex.Pattern;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

/** 结构坐标：+Z 从车头向车尾，Y=3 为一层走道脚部。 */
public final class TrainParts {
    private static final Gson JSON = new Gson();
    private static final String[] DIRS = {"车头", "车厢", "车尾"};
    private static final int[] WIDTH = {11,12,9}, HEIGHT = {11,17,11};
    private static final Pattern KEY = Pattern.compile("Room (\\d{1,6})");
    private static final int MAX_BYTES = 8 * 1024 * 1024;
    private TrainParts() {}
    public static int width(int style) { return WIDTH[Objects.checkIndex(style, 3)]; }
    public static int height(int style) { return HEIGHT[Objects.checkIndex(style, 3)]; }

    record Room(int number, List<Integer> doors, double x, double y, double z) {}
    record Task(int index, int type, String minigame, boolean sabotage, String label, boolean custom) {}
    private record FileData(int version, int style, int kind, int length, List<String> palette, int[] blocks,
                            Map<Integer,String> entities, List<Room> rooms, List<Task> tasks) {}

    public static final class Part {
        final int style, length;
        final BlockState[] blocks;
        final Map<Integer,CompoundTag> entities = new HashMap<>();
        final List<Room> rooms = new ArrayList<>();
        final List<Task> tasks = new ArrayList<>();
        Part(int style, int length) {
            this.style = style;
            this.length = length;
            blocks = new BlockState[width()*height()*length];
        }
        public int width() { return TrainParts.width(style); }
        public int height() { return TrainParts.height(style); }
        public int length() { return length; }
        int index(int x, int y, int z) {
            return (Objects.checkIndex(z,length)*height()+Objects.checkIndex(y,height()))*width()+Objects.checkIndex(x,width());
        }
        int index(BlockPos pos) { return index(pos.getX(),pos.getY(),pos.getZ()); }
        BlockPos pos(int i) { return new BlockPos(i%width(), i/width()%height(), i/width()/height()); }
        public BlockState state(int x,int y,int z) { return blocks[index(x,y,z)]; }
        int ports(int z) {
            int mask = 0;
            for (int x = width()/2-2; x <= width()/2+2; x++) {
                if (!state(x,2,z).isAir() && state(x,3,z).isAir() && state(x,4,z).isAir()) mask |= 1 << x;
            }
            return mask;
        }
        Set<Integer> types() {
            var ids = new TreeSet<Integer>();
            for (var task : tasks) ids.add(task.type);
            return ids;
        }
        public String summary() {
            String[] labels = {"", "食物", "饮料", "洗澡", "睡觉", "锻炼", "读书", "房门", "厕所", "休息"};
            var text = new StringBuilder(width()+"×"+height()+"×"+length+" · 房间 "+rooms.size()+" · 任务: ");
            for (int id : types()) text.append(id>0 && id<labels.length ? labels[id] : "#"+id).append(' ');
            for (var r : rooms) text.append("\nRoom ").append(r.number).append(" · ").append(r.doors.size())
                    .append(" 门 · 出生 ").append(r.x).append(", ").append(r.y).append(", ").append(r.z);
            return text.toString();
        }
    }

    static Path root(ServerLevel level) throws IOException {
        Path path = level.getServer().getWorldPath(LevelResource.ROOT).resolve("train_parts");
        if (Files.isSymbolicLink(path)) throw new IOException("部件库不能为链接");
        return Files.createDirectories(path);
    }
    private static Path folder(ServerLevel level, int kind) throws IOException {
        Path dir = root(level).resolve(DIRS[Objects.checkIndex(kind,3)]);
        if (Files.isSymbolicLink(dir)) throw new IOException("部件目录不能为链接");
        return Files.createDirectories(dir);
    }
    private static Path file(ServerLevel level,int kind,String name) throws IOException {
        if (name == null || !name.matches("[\\p{L}0-9_\\- ]{1,64}") || !name.equals(name.strip())
                || name.matches("(?i)con|prn|aux|nul|com[0-9]|lpt[0-9]")) throw new IOException("无效的部件名");
        Path path = folder(level,kind).resolve(name+".train");
        if (Files.isSymbolicLink(path)) throw new IOException("部件不能为链接");
        return path;
    }
    private static FileData read(Path path) throws IOException {
        try (var in = new GZIPInputStream(Files.newInputStream(path))) {
            byte[] bytes = in.readNBytes(MAX_BYTES+1);
            if (bytes.length > MAX_BYTES) throw new IOException("部件过大");
            var data = JSON.fromJson(new String(bytes,StandardCharsets.UTF_8), FileData.class);
            if (data == null || data.version!=1 || data.length<1 || data.length>128 || data.blocks.length !=
                    width(data.style)*height(data.style)*data.length) throw new IOException("部件格式不符: "+path.getFileName());
            return data;
        }
    }
    private static Map<String,FileData> library(ServerLevel level,int style,int kind) throws IOException {
        var result = new TreeMap<String,FileData>();
        try (var files = Files.newDirectoryStream(folder(level,kind),"*.train")) {
            for (Path path : files) {
                if (!Files.isRegularFile(path,LinkOption.NOFOLLOW_LINKS)) continue;
                var data = read(path);
                String name = path.getFileName().toString();
                if (data.style==style && data.kind==kind) result.put(name.substring(0,name.length()-6),data);
            }
        }
        return result;
    }
    public static List<String> names(ServerLevel level,int style,int kind) throws IOException {
        return List.copyOf(library(level,style,kind).keySet());
    }

    public static Part load(ServerLevel level,int style,int kind,String name) throws IOException {
        FileData data = read(file(level,kind,name));
        if (style!=data.style || kind!=data.kind) throw new IOException("部件类型不匹配");
        return decode(data);
    }
    private static Part decode(FileData data) throws IOException {
        Part p = new Part(data.style,data.length);
        var palette = data.palette.stream().map(BlockStateSerializer::decode).toList();
        for (int i=0;i<p.blocks.length;i++) p.blocks[i]=palette.get(data.blocks[i]);
        for (var entry : data.entities.entrySet()) {
            int i = Objects.checkIndex(entry.getKey(),p.blocks.length);
            try (var input = new DataInputStream(new ByteArrayInputStream(Base64.getDecoder().decode(entry.getValue())))) {
                p.entities.put(i, Objects.requireNonNull(NbtIo.read(input,NbtAccounter.create(2097152))));
            }
        }
        var seen = new HashSet<Integer>();
        for (var r : data.rooms) {
            if (!seen.add(r.number) || r.number<1 || r.doors.isEmpty() || !(r.x>=0 && r.x<p.width() && r.y>=0
                    && r.y<p.height() && r.z>=0 && r.z<p.length)) throw new IOException("房间数据异常");
            for (int door : r.doors) {
                var nbt = p.entities.get(door);
                if (nbt==null || !nbt.getString("keyName").equals("Room "+r.number) || p.blocks[door].isAir())
                    throw new IOException("房门数据不匹配");
            }
            p.rooms.add(r);
        }
        for (var task : data.tasks) {
            if (p.blocks[Objects.checkIndex(task.index,p.blocks.length)].isAir()) continue;
            p.tasks.add(task);
        }
        return p;
    }
    private static void store(Path path,int kind,Part p) throws IOException {
        var palette = new LinkedHashMap<String,Integer>();
        var ids = new int[p.blocks.length];
        for (int i=0;i<ids.length;i++) ids[i]=palette.computeIfAbsent(BlockStateSerializer.encode(p.blocks[i]), k->palette.size());
        var tags = new TreeMap<Integer,String>();
        for (var entry : p.entities.entrySet()) {
            var bytes = new ByteArrayOutputStream();
            NbtIo.write(entry.getValue(),new DataOutputStream(bytes));
            tags.put(entry.getKey(),Base64.getEncoder().encodeToString(bytes.toByteArray()));
        }
        var data = new FileData(1,p.style,kind,p.length,List.copyOf(palette.keySet()),ids,tags,p.rooms,p.tasks);
        byte[] bytes = JSON.toJson(data).getBytes(StandardCharsets.UTF_8);
        if (bytes.length>MAX_BYTES) throw new IOException("部件过大");
        Path temp = Files.createTempFile(path.getParent(),"part-",".tmp");
        try {
            try (var out = new GZIPOutputStream(Files.newOutputStream(temp))) { out.write(bytes); }
            decode(read(temp));
            Files.move(temp,path,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
        } finally { Files.deleteIfExists(temp); }
    }
    public static boolean isDoor(ServerLevel level, BlockPos pos) {
        var state = level.getBlockState(pos);
        return state.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF)
                && state.getValue(BlockStateProperties.DOUBLE_BLOCK_HALF)==DoubleBlockHalf.LOWER
                && level.getBlockEntity(pos) instanceof SmallDoorBlockEntity;
    }
    public static Part save(ServerLevel level,BlockPos origin,int style,int kind,String name,int length,
                            Map<BlockPos,BlockPos> spawns) throws IOException {
        Path dest = file(level,kind,name);
        if (length<1 || length>128) throw new IOException("长度须为 1–128");
        Part part = new Part(style,length);
        MapTerrain.checkOutsideLobby(level,MapTerrain.bounds(origin,part.width(),part.height(),length));
        var points = new HashMap<BlockPos,Integer>();
        var normal = new HashSet<String>();
        var sabotage = new HashSet<String>();
        var doors = new TreeMap<Integer,List<Integer>>();
        var positions = new HashMap<Integer,Vec3>();
        for (int i=0;i<part.blocks.length;i++) {
            var local = part.pos(i);
            var pos = origin.offset(local);
            var state = part.blocks[i] = level.getBlockState(pos);
            if (state.isAir()) continue;
            MapScanner.collectTask(sabotage,normal,level,pos,local,points);
            var be = level.getBlockEntity(pos);
            if (be==null) continue;
            var tag = be.saveWithFullMetadata(level.registryAccess());
            tag.remove("x"); tag.remove("y"); tag.remove("z");
            part.entities.put(i,tag);
            if (isDoor(level,pos)) {
                var key = KEY.matcher(tag.getString("keyName"));
                if (key.matches()) doors.computeIfAbsent(Integer.parseInt(key.group(1)), k -> new ArrayList<>()).add(i);
            }
        }
        for (var entry : spawns.entrySet()) {
            if (!isDoor(level,entry.getKey())) throw new IOException("请选择房门下半部");
            int door = part.index(entry.getKey().subtract(origin));
            var local = entry.getValue().subtract(origin);
            part.index(local);
            var tag = part.entities.get(door);
            var key = KEY.matcher(tag.getString("keyName"));
            int number;
            if (key.matches()) number=Integer.parseInt(key.group(1));
            else {
                number=1;
                while (doors.containsKey(number)) number++;
                doors.put(number,List.of(door));
                tag.putString("keyName","Room "+number);
                points.put(part.pos(door),7);
            }
            var spawn = Vec3.atBottomCenterOf(local);
            if (positions.putIfAbsent(number,spawn)!=null && !positions.get(number).equals(spawn))
                throw new IOException("同一房间指定了多个出生点");
        }
        for (var group : doors.entrySet()) {
            Vec3 spawn = positions.get(group.getKey());
            if (spawn==null) throw new IOException("请先绑定 Room "+group.getKey()+" 的出生点");
            part.rooms.add(new Room(group.getKey(),group.getValue(),spawn.x,spawn.y,spawn.z));
        }
        points.forEach((pos,type) -> {
            var quest = level.getBlockEntity(origin.offset(pos)) instanceof MinigameQuestBlockEntity q ? q : null;
            part.tasks.add(new Task(part.index(pos),type,quest==null ? "" : quest.getMinigameId(),
                    quest!=null && quest.isSabotageTrigger(),"",false));
        });
        store(dest,kind,part);
        return part;
    }

    public static Part assemble(ServerLevel level,int style,int cars) throws IOException {
        List<TrainPlanner.Option<Part>> options = new ArrayList<>();
        for (int kind=0;kind<3;kind++) {
            for (var data : library(level,style,kind).values()) {
                Part p = decode(data);
                options.add(new TrainPlanner.Option<>(p,kind,TrainPlanner.coverage(p.types(),!p.rooms.isEmpty()),
                        p.ports(0),p.ports(p.length-1)));
            }
        }
        var chosen = TrainPlanner.choose(options,cars,new Random());
        var train = new Part(style,chosen.stream().mapToInt(Part::length).sum());
        int z = 0;
        for (var part : chosen) {
            int offset = z*train.width()*train.height();
            System.arraycopy(part.blocks,0,train.blocks,offset,part.blocks.length);
            Map<Integer,Integer> renumber = new HashMap<>();
            for (var room : part.rooms) {
                int number = train.rooms.size()+1;
                renumber.put(room.number,number);
                train.rooms.add(new Room(number,room.doors.stream().map(i->i+offset).toList(),room.x,room.y,room.z+z));
            }
            part.entities.forEach((i,original) -> {
                var tag = original.copy();
                var key = KEY.matcher(tag.getString("keyName"));
                if (key.matches()) {
                    Integer number = renumber.get(Integer.parseInt(key.group(1)));
                    if (number!=null) tag.putString("keyName","Room "+number);
                }
                for (String side : List.of("front_text","back_text")) {
                    var messages = tag.getCompound(side).getList("messages",Tag.TAG_STRING);
                    for (int line=0;line<messages.size();line++) {
                        String before = messages.getString(line);
                        String after = KEY.matcher(before).replaceAll(m -> {
                            int old = Integer.parseInt(m.group(1));
                            return "Room "+renumber.getOrDefault(old,old);
                        });
                        if (!before.equals(after)) messages.set(line,StringTag.valueOf(after));
                    }
                }
                train.entities.put(i+offset,tag);
            });
            for (var task : part.tasks) train.tasks.add(new Task(task.index+offset,task.type,task.minigame,
                    task.sabotage,task.label,task.custom));
            z += part.length;
        }
        return train;
    }

    static Rotation rotation(Direction direction) {
        return switch (direction) {
            case SOUTH -> Rotation.NONE;
            case WEST -> Rotation.CLOCKWISE_90;
            case NORTH -> Rotation.CLOCKWISE_180;
            case EAST -> Rotation.COUNTERCLOCKWISE_90;
            default -> throw new IllegalArgumentException("只允许水平方向");
        };
    }
    static BlockState rotate(BlockState state,Rotation turn) {
        BlockState next = state.rotate(turn);
        // 部分装饰方块未实现 rotate，补全水平朝向。
        if (state==next && state.hasProperty(BlockStateProperties.HORIZONTAL_FACING)) {
            return state.setValue(BlockStateProperties.HORIZONTAL_FACING,
                    turn.rotate(state.getValue(BlockStateProperties.HORIZONTAL_FACING)));
        }
        return next;
    }
    static final int FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS;
    public static void place(ServerLevel level,BlockPos origin,Direction direction,Part part) {
        Rotation turn = rotation(direction);
        BlockPos last = origin.offset(new BlockPos(part.width()-1,part.height()-1,part.length-1).rotate(turn));
        MapTerrain.checkOutsideLobby(level,net.minecraft.world.level.levelgen.structure.BoundingBox.fromCorners(origin,last));
        Map<BlockState,BlockState> rotated = new IdentityHashMap<>();
        for (int i=0;i<part.blocks.length;i++) {
            var pos = origin.offset(part.pos(i).rotate(turn));
            var state = rotated.computeIfAbsent(part.blocks[i],s->rotate(s,turn));
            if (level.getBlockState(pos)!=state && !level.setBlock(pos,state,FLAGS) && level.getBlockState(pos)!=state)
                throw new IllegalStateException("放置失败: "+pos.toShortString());
        }
        part.entities.forEach((i,source) -> {
            var pos = origin.offset(part.pos(i).rotate(turn));
            var be = level.getBlockEntity(pos);
            if (be==null) {
                if (part.blocks[i].hasBlockEntity()) throw new IllegalStateException("缺少方块实体: "+pos.toShortString());
                return;
            }
            var tag = source.copy();
            tag.putInt("x",pos.getX()); tag.putInt("y",pos.getY()); tag.putInt("z",pos.getZ());
            be.loadWithComponents(tag,level.registryAccess());
            be.setChanged();
            level.sendBlockUpdated(pos,be.getBlockState(),be.getBlockState(),Block.UPDATE_CLIENTS);
        });
    }
}
