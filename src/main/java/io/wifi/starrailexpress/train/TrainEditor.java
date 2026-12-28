package io.wifi.starrailexpress.train;

import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.index.TMMBlocks;
import io.wifi.starrailexpress.mapsystem.BlockStateSerializer;
import io.wifi.starrailexpress.mapsystem.MapTerrain;
import io.wifi.starrailexpress.train.TrainEditorPayload.*;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import java.util.*;

/** 每个管理员只持有一个编辑会话。客户端不提供要写入的方块或原点。 */
public final class TrainEditor {
    private TrainEditor() {}
    private static final Map<UUID, Session> sessions = new HashMap<>();
    private static final class Session {
        final ServerLevel level;
        final BlockPos pos;
        final boolean assembly;
        final Map<BlockPos,BlockPos> bindings = new LinkedHashMap<>();
        int style, kind = 1, length = 24;
        String name = "";
        int cars = 5;
        long expires, token, nextPreview;
        BlockPos pendingDoor, origin;
        BoundingBox box;
        TrainParts.Part preview;
        Direction facing = Direction.SOUTH;
        Session(ServerPlayer p, BlockPos pos, boolean assembly) {
            this.pos = pos.immutable();
            this.level = p.serverLevel();
            this.assembly = assembly;
        }
        void clear() { preview = null; token = 0; pendingDoor = null; box = null; }
        boolean valid(ServerPlayer p) {
            return p.canUseGameMasterBlocks() && level == p.serverLevel() && level.getGameTime() < expires
                    && level.hasChunkAt(pos) && level.getBlockState(pos).is(assembly ? TMMBlocks.TRAIN_ASSEMBLER : TMMBlocks.TRAIN_STRUCTURE);
        }
        void select(ActionC2S a) {
            if (a.style()!=style || a.kind()!=kind || a.length()!=length) {
                clear();
                bindings.clear();
            }
            style = a.style(); kind = a.kind(); length = a.length(); name = a.name();
        }
    }
    public static void initialize() {
        TrainEditorPayload.registerPayloadTypes();
        ServerPlayNetworking.registerGlobalReceiver(ActionC2S.ID, (a,ctx) -> handle(ctx.player(),a));
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> sessions.remove(handler.player.getUUID()));
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (server.getTickCount()%200 == 0) sessions.values().removeIf(s -> s.expires <= s.level.getGameTime());
        });
    }
    private static void send(ServerPlayer p, CustomPacketPayload packet) { ServerPlayNetworking.send(p,packet); }
    private static Component tr(String key) { return Component.translatable("train.sre."+key); }
    private static void status(ServerPlayer p,String key,boolean error,boolean clear) {
        send(p,new StatusS2C(error ? 2 : 0,tr(key),clear));
    }
    public static void open(ServerPlayer p,BlockPos pos) {
        if (!p.canUseGameMasterBlocks() || !pos.closerToCenterThan(p.position(),9)) return;
        var s = sessions.get(p.getUUID());
        if (s == null || !pos.equals(s.pos) || !s.valid(p)) {
            s = new Session(p,pos,p.serverLevel().getBlockState(pos).is(TMMBlocks.TRAIN_ASSEMBLER));
            sessions.put(p.getUUID(),s);
        }
        s.expires = s.level.getGameTime()+12000;
        send(p,new OpenEditorS2C(pos,s.assembly ? 1 : 0,s.style,s.kind,s.length,s.name,s.cars,s.facing));
        rooms(p,s);
    }
    public static void bind(ServerPlayer p,BlockPos hit) {
        var s = sessions.get(p.getUUID());
        if (s==null || s.assembly || !s.valid(p) || s.box==null || !s.box.isInside(hit)
                || !hit.closerToCenterThan(p.position(),9)) {
            p.displayClientMessage(tr("range"),true); return;
        }
        if (s.pendingDoor==null) {
            var door = TrainParts.isDoor(s.level,hit) ? hit : hit.below();
            if (!s.box.isInside(door) || !TrainParts.isDoor(s.level,door)) {
                p.displayClientMessage(tr("door"),true); return;
            }
            s.pendingDoor = door.immutable();
            p.displayClientMessage(tr("floor"),true);
        } else {
            var feet = hit.above();
            if (!s.box.isInside(feet.above()) || !s.level.getBlockState(feet).getCollisionShape(s.level,feet).isEmpty()
                    || !s.level.getBlockState(feet.above()).getCollisionShape(s.level,feet.above()).isEmpty()
                    || s.level.getBlockState(hit).getCollisionShape(s.level,hit).isEmpty()
                    || (!s.bindings.containsKey(s.pendingDoor) && s.bindings.size()>=256)) {
                p.displayClientMessage(tr("range"),true); return;
            }
            s.bindings.put(s.pendingDoor,feet);
            s.pendingDoor = null;
            rooms(p,s);
            p.displayClientMessage(tr("bound"),true);
        }
    }
    private static void rooms(ServerPlayer p,Session s) {
        send(p,new RoomInfoS2C(s.bindings.entrySet().stream().map(e -> new SpawnBinding(e.getKey(),e.getValue(),
                TrainParts.isDoor(s.level,e.getKey()))).toList()));
    }
    private static void list(ServerPlayer p,Session s) throws java.io.IOException {
        var names = TrainParts.names(s.level,s.style,s.kind).stream().filter(n -> n.length()<=48).limit(512).toList();
        var summaries = new ArrayList<String>();
        for (String name : names) {
            String info = TrainParts.load(s.level,s.style,s.kind,name).summary();
            summaries.add(info.substring(0,Math.min(info.length(),TrainEditorPayload.MAX_SUMMARY)));
        }
        send(p,new StructureListS2C(s.style,s.kind,names,summaries));
        rooms(p,s);
    }
    private static void handle(ServerPlayer p,ActionC2S a) {
        var s = sessions.get(p.getUUID());
        if (s==null || !s.pos.equals(a.pos()) || !s.valid(p) || !s.pos.closerToCenterThan(p.position(),9)) {
            status(p,"expired",true,true); return;
        }
        try {
            if (a.action()==Action.CLEAR_PREVIEW) { s.clear(); status(p,"clear",false,true); return; }
            if (a.action()==Action.CLEAR_BINDINGS) { s.bindings.clear(); s.pendingDoor=null; rooms(p,s); return; }
            if (a.action()==Action.PLACE) {
                if (!a.confirmed() || s.preview==null || s.token!=a.token() || s.token==0 || GameUtils.isStartingGame || GameUtils.isGameRunning(s.level)) {
                    status(p,"expired",true,true); return;
                }
                var part = s.preview;
                s.token = 0; s.preview = null;
                TrainParts.place(s.level,s.origin,s.facing,part);
                if (!s.assembly) {
                    s.bindings.clear();
                    s.length = part.length();
                    for (var room : part.rooms) {
                        var door = s.origin.offset(part.pos(room.doors().getFirst()));
                        s.bindings.put(door,s.origin.offset(BlockPos.containing(room.x(),room.y(),room.z())));
                    }
                    rooms(p,s);
                }
                status(p,"placed",false,true); return;
            }
            if (a.style()<0 || a.style()>2 || a.kind()<0 || a.kind()>2 || !a.facing().getAxis().isHorizontal()) return;
            if (a.action()==Action.SYNC) {
                if (!s.assembly) {
                    if (s.style!=a.style() || s.kind!=a.kind()) { s.clear(); s.bindings.clear(); }
                    s.style=a.style(); s.kind=a.kind(); list(p,s);
                }
                return;
            }
            if (s.assembly != (a.action()==Action.PREVIEW_ASSEMBLE)) return;
            if (s.assembly ? a.cars()<5 || a.cars()>64 : a.length()<1 || a.length()>128) {
                status(p,"range",true,false); return;
            }
            if (a.action()!=Action.PREVIEW_BOUNDS && s.nextPreview>s.level.getGameTime()) {
                status(p,"slow",true,false); return;
            }
            if (a.action()!=Action.PREVIEW_BOUNDS) s.nextPreview=s.level.getGameTime()+5;
            s.select(a);
            s.clear();
            s.facing = s.assembly ? a.facing() : Direction.SOUTH;
            var turn = TrainParts.rotation(s.facing);
            s.origin = s.pos.offset(new BlockPos(1,0,1).rotate(turn));
            if (a.action()==Action.PREVIEW_SAVED) s.preview = TrainParts.load(s.level,s.style,s.kind,s.name);
            if (s.assembly) {
                s.cars = a.cars();
                s.preview = TrainParts.assemble(s.level,s.style,s.cars);
            }
            int length = s.preview==null ? s.length : s.preview.length();
            int w = TrainParts.width(s.style), h = TrainParts.height(s.style);
            var end = s.origin.offset(new BlockPos(w-1,h-1,length-1).rotate(turn));
            s.box = BoundingBox.fromCorners(s.origin,end);
            MapTerrain.checkOutsideLobby(s.level,s.box);
            if (a.action()==Action.SAVE_STRUCTURE) {
                TrainParts.save(s.level,s.origin,s.style,s.kind,s.name,s.length,s.bindings);
                status(p,"saved",false,true); list(p,s); return;
            }
            if (s.preview!=null) s.token = UUID.randomUUID().getLeastSignificantBits() | 1L;
            String details = s.preview==null ? w+" × "+h+" × "+length : s.preview.summary();
            send(p,new BoundsS2C(s.token,new BlockPos(s.box.minX(),s.box.minY(),s.box.minZ()),
                    new BlockPos(s.box.maxX(),s.box.maxY(),s.box.maxZ()),w,h,length,
                    tr(s.assembly ? "assembly" : "structure"),Component.literal(details.substring(0,Math.min(4096,details.length())))));
            if (s.preview!=null) ghosts(p,s);
        } catch (Exception e) {
            s.clear();
            SRE.LOGGER.warn("列车编辑操作失败: {}",a.action(),e);
            status(p,"failed",true,true);
        }
    }
    /** 对长列车沿全长等距抽取表面，限制渲染及单包开销。 */
    private static void ghosts(ServerPlayer p,Session s) {
        var part = s.preview;
        var turn = TrainParts.rotation(s.facing);
        var surface = new ArrayList<Integer>();
        int w = part.width(), h = part.height(), layer = w*h;
        var states = part.blocks;
        for (int i=0;i<states.length;i++) {
            if (states[i].isAir()) continue;
            int x = i%w, y = i/w%h;
            if (x==0 || x==w-1 || y==0 || y==h-1 || i<layer || i>=states.length-layer
                    || states[i-1].isAir() || states[i+1].isAir() || states[i-w].isAir() || states[i+w].isAir()
                    || states[i-layer].isAir() || states[i+layer].isAir()) surface.add(i);
        }
        int total = Math.min(surface.size(),8192);
        for (int start=0;start<total;start+=256) {
            int[] ids = new int[Math.min(total-start,256)];
            var palette = new LinkedHashMap<String,Integer>();
            var positions = new ArrayList<BlockPos>();
            for (int j=0;j<ids.length;j++) {
                int i = surface.get((int)((long)(start+j)*surface.size()/total));
                String spec = BlockStateSerializer.encode(TrainParts.rotate(states[i],turn));
                ids[j] = palette.computeIfAbsent(spec,k -> palette.size());
                positions.add(s.origin.offset(part.pos(i).rotate(turn)));
            }
            send(p,new GhostBatchS2C(s.token,List.copyOf(palette.keySet()),positions,ids,total,start+ids.length==total));
        }
    }
}
