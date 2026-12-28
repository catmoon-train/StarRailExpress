package io.wifi.starrailexpress.train;

import io.wifi.starrailexpress.mapsystem.BlockStateSerializer;
import io.wifi.starrailexpress.train.TrainEditorPayload.*;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import java.util.*;

/** 虚像仅在渲染阶段绘制，不往客户端世界写临时方块。 */
public final class TrainEditorClient {
    private TrainEditorClient() {}
    static BoundsS2C bounds;
    static boolean ready;
    static List<SpawnBinding> rooms = List.of();
    private static final Map<BlockPos,BlockState> ghosts = new LinkedHashMap<>();
    private static OpenEditorS2C session;
    private static Object level;
    private static long expires;
    private static final net.minecraft.client.renderer.MultiBufferSource.BufferSource BUFFER =
            net.minecraft.client.renderer.MultiBufferSource.immediate(new com.mojang.blaze3d.vertex.ByteBufferBuilder(65536));
    static void clear() { bounds=null; ghosts.clear(); ready=false; }
    public static void initialize() {
        ClientPlayConnectionEvents.DISCONNECT.register((handler,mc) -> { clear(); level=null; session=null; rooms=List.of(); });
        ClientPlayNetworking.registerGlobalReceiver(OpenEditorS2C.ID,(a,c) -> {
            if (session==null || level!=c.client().level || !session.pos().equals(a.pos()) || session.mode()!=a.mode()) clear();
            level=c.client().level;
            session=a;
            rooms=List.of();
            c.client().setScreen(new TrainEditorScreen(a));
        });
        ClientPlayNetworking.registerGlobalReceiver(StructureListS2C.ID,(a,c) -> {
            if (c.client().screen instanceof TrainEditorScreen screen) screen.list(a);
        });
        ClientPlayNetworking.registerGlobalReceiver(RoomInfoS2C.ID,(a,c) -> rooms=a.bindings());
        ClientPlayNetworking.registerGlobalReceiver(StatusS2C.ID,(a,c) -> {
            if (a.clearPreview()) clear();
            if (c.client().screen instanceof TrainEditorScreen screen) screen.message(a.message());
            else c.player().displayClientMessage(a.message(),true);
        });
        ClientPlayNetworking.registerGlobalReceiver(BoundsS2C.ID,(a,c) -> {
            clear(); bounds=a; expires=System.nanoTime()+600_000_000_000L;
            if (c.client().screen instanceof TrainEditorScreen screen) screen.message(a.summary());
        });
        ClientPlayNetworking.registerGlobalReceiver(GhostBatchS2C.ID,(a,c) -> {
            if (bounds==null || bounds.token()!=a.token()) return;
            var palette=a.palette().stream().map(BlockStateSerializer::decode).toList();
            for (int i=0;i<a.positions().size() && ghosts.size()<8192;i++) {
                int id=a.indices()[i];
                if (id>=0 && id<palette.size()) ghosts.put(a.positions().get(i),palette.get(id));
            }
            ready=a.done() && ghosts.size()==a.total();
        });
        WorldRenderEvents.AFTER_TRANSLUCENT.register(ctx -> {
            if (bounds==null) return;
            Minecraft mc=Minecraft.getInstance();
            if (mc.level!=level || System.nanoTime()>expires || mc.player==null || !mc.player.canUseGameMasterBlocks()) { clear(); return; }
            var matrices=ctx.matrixStack();
            var buffers=BUFFER;
            if (matrices==null) return;
            var eye=ctx.camera().getPosition();
            matrices.pushPose();
            matrices.translate(-eye.x,-eye.y,-eye.z);
            var box=AABB.encapsulatingFullBlocks(bounds.min(),bounds.max());
            var lines=buffers.getBuffer(RenderType.lines());
            LevelRenderer.renderLineBox(matrices,lines,box.inflate(.01),.12f,.95f,1f,1f);
            for (var binding:rooms) {
                LevelRenderer.renderLineBox(matrices,lines,new AABB(binding.spawn()),.4f,1f,.24f,1f);
                LevelRenderer.renderLineBox(matrices,lines,new AABB(binding.door()),1f,.72f,.15f,1f);
            }
            for (var entry:ghosts.entrySet()) {
                var pos=entry.getKey();
                if (!pos.closerToCenterThan(eye,48)) continue;
                matrices.pushPose();
                matrices.translate(pos.getX()+.08,pos.getY()+.08,pos.getZ()+.08);
                matrices.scale(.84f,.84f,.84f);
                mc.getBlockRenderer().renderSingleBlock(entry.getValue(),matrices,buffers,LightTexture.FULL_BRIGHT,OverlayTexture.NO_OVERLAY);
                matrices.popPose();
            }
            matrices.popPose();
            buffers.endBatch();
        });
    }
}
