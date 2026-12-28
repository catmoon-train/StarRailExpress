package io.wifi.starrailexpress.train;

import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.cca.AreasWorldComponent;
import io.wifi.starrailexpress.game.modes.ProceduralMapPlacement;
import io.wifi.starrailexpress.mapsystem.MapTerrain;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.io.IOException;
import java.nio.file.*;
import java.util.HashMap;

/** 只在登记的生成带内清理上次记录的尺寸。不接受配置、客户端或磁盘提供的任意原点。 */
public final class TrainRound {
    private static final BlockPos START = ProceduralMapPlacement.RANDOM_TRAIN_ORIGIN;
    private TrainRound() {}

    private static void notify(ServerLevel world,String key) {
        for (var player : world.players()) player.displayClientMessage(Component.translatable("train.sre."+key),true);
    }
    private record Footprint(int style, int length) {
        BlockPos end() {
            return START.offset(TrainParts.width(style)-1,TrainParts.height(style)-1,length-1);
        }
        void check(ServerLevel level) {
            if (length<1 || length>68*128) throw new IllegalArgumentException("列车记录长度异常");
            int w = TrainParts.width(style);
            ProceduralMapPlacement.requireValidBox(START,w,length,"随机列车");
            MapTerrain.checkOutsideLobby(level,MapTerrain.bounds(START,w,TrainParts.height(style),length));
        }
        boolean contains(BlockPos p) {
            return p.getX()-START.getX()<TrainParts.width(style) && p.getY()-START.getY()<TrainParts.height(style)
                    && p.getZ()-START.getZ()<length;
        }
        void record(Path path) throws IOException {
            Path tmp=Files.createTempFile(path.getParent(),"round-",".tmp");
            try {
                Files.writeString(tmp,style+":"+length);
                Files.move(tmp,path,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
            } finally { Files.deleteIfExists(tmp); }
        }
    }
    public static boolean prepare(ServerLevel world, AreasWorldComponent areas) {
        try {
            var settings = areas.areasSettings;
            notify(world,"planning");
            var train = TrainParts.assemble(world,settings.trainStyle.ordinal(),settings.trainCars);
            var next = new Footprint(train.style, train.length());
            next.check(world);
            Path journal = TrainParts.root(world).resolve(".last-"+world.dimension().location().toString().replace(':','_').replace('/','_'));
            Footprint old = null;
            if (Files.exists(journal,LinkOption.NOFOLLOW_LINKS)) {
                if (Files.isSymbolicLink(journal) || Files.size(journal)>32) throw new IOException("无效的列车记录");
                String[] fields=Files.readString(journal).split(":");
                old=new Footprint(Integer.parseInt(fields[0]),Integer.parseInt(fields[1]));
                old.check(world);
            }
            for (var pos : BlockPos.betweenClosed(START,next.end())) {
                if ((old==null || !old.contains(pos)) && !world.getBlockState(pos).isAir())
                    throw new IOException("随机列车生成带已被占用: "+pos.toShortString());
            }
            if (old!=null) {
                notify(world,"clearing");
                for (var pos : BlockPos.betweenClosed(START,old.end())) {
                    if (!world.getBlockState(pos).isAir()) world.setBlock(pos,Blocks.AIR.defaultBlockState(),TrainParts.FLAGS);
                }
            }
            // 写在放置之前，异常中止的半列车也能在下一轮清掉。
            next.record(journal);
            notify(world,"placing");
            TrainParts.place(world,START,Direction.SOUTH,train);
            var rooms = new HashMap<Integer,Vec3>();
            var bounds=new AABB(START.getX(),START.getY(),START.getZ(),next.end().getX()+1,
                    next.end().getY()+1,next.end().getZ()+1);
            for (var room : train.rooms) {
                var anchor = Vec3.atLowerCornerOf(START).add(room.x(),room.y(),room.z());
                var spawn = io.wifi.starrailexpress.game.GameStartSpawnScatter.nearestRoomSpawn(world,anchor,bounds);
                if (spawn==null) throw new IOException("房间没有安全出生点: "+anchor);
                rooms.put(room.number(),spawn);
            }
            areas.setPlayAreaOffset(Vec3.ZERO);
            areas.setPlayArea(bounds);
            areas.setResetTemplateArea(new AABB(0,0,0,0,0,0));
            areas.setResetPasteArea(new AABB(START.getX(),START.getY(),START.getZ(),next.end().getX(),
                    next.end().getY(),next.end().getZ()));
            areas.setRoomCount(rooms.size());
            areas.setRoomPositions(rooms);
            areas.setSpectatorSpawnPos(new AreasWorldComponent.PosWithOrientation(rooms.get(1),0,0));
            areas.sync();
            notify(world,"scanning");
            io.wifi.starrailexpress.game.MapResetManager.scanArea(world,areas);
            org.agmas.noellesroles.utils.MapScanner.scanAllTaskBlocks(world);
            org.agmas.noellesroles.utils.MapScannerManager.saveArea(world);
            return true;
        } catch (Exception e) {
            SRE.LOGGER.error("随机列车生成失败，已取消开局",e);
            notify(world,"failed");
            return false;
        }
    }
}
