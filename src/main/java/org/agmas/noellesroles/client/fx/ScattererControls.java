package org.agmas.noellesroles.client.fx;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.core.Direction;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.client.hud.ScattererHudRenderer;
import org.agmas.noellesroles.game.roles.killer.scatterer.ScattererInput;
import org.agmas.noellesroles.game.roles.killer.scatterer.ScattererMotion;
import org.agmas.noellesroles.game.roles.killer.scatterer.ScattererPhysics;
import org.agmas.noellesroles.packet.ScattererFormC2SPayload;
import org.agmas.noellesroles.packet.ScattererSyncS2CPayload;
import org.agmas.noellesroles.role_data.killer.ScattererRoleData;
import org.jetbrains.annotations.Nullable;

import java.util.*;

/** 客户端输入发送、确定性移动预测重放、残响计数递减与假尸体破壳快捷键。 */
public final class ScattererControls {
    private static final int MAX_HISTORY = 32;

    public record FormOption(int form, @Nullable UUID face, String label) {}

    private record PendingFrame(
            int seq, float side, float forward, byte buttons, float yaw, float pitch,
            int form, boolean shadow, boolean immobile
    ) {}

    private static final ArrayDeque<PendingFrame> HISTORY = new ArrayDeque<>(MAX_HISTORY);
    private static int nextSeq = 1;
    private static boolean wasMoving;
    private static ScattererMotion.State predictedState;
    private static Vec3 smoothVisualOffset = Vec3.ZERO;
    private static Vec3 prevStepVel = Vec3.ZERO;
    private static Vec3 curStepVel = Vec3.ZERO;
    private static Vec3 cachedFrameShift = Vec3.ZERO;
    private static long lastRenderNanos;
    private static int remainingTicks;
    private static int prevRemainingTicks;
    private static int totalTicks = 1;
    private static boolean shadowArmour = true;
    private static boolean possessing;
    private static float possessProgress;
    private static float prevPossessProgress;
    private static int corpseExitThrottle;

    private ScattererControls() {}

    public static void register() {
        var standard = io.wifi.starrailexpress.client.StatusInit.getStatusBar("Psycho");
        io.wifi.starrailexpress.client.StatusInit.statusBars.put("Psycho",
                new io.wifi.starrailexpress.client.StatusInit.StatusBar(standard.id(), standard.name(), () -> {
                    var player = Minecraft.getInstance().player;
                    if (player == null) return 0F;
                    var data = ScattererRoleData.get(player);
                    if (data == null || !data.shadow()) return standard.progressSupplier().get();
                    var psycho = io.wifi.starrailexpress.cca.SREPlayerPsychoComponent.KEY.get(player);
                    return Math.clamp(psycho.getPsychoTicks() / (float) ScattererRoleData.SHADOW_TICKS, 0F, 1F);
                }));

        ClientPlayNetworking.registerGlobalReceiver(ScattererSyncS2CPayload.ID,
                (payload, ctx) -> ctx.client().execute(() -> handleSync(ctx.client(), payload)));
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> resetState());
        ScattererHudRenderer.register();

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            var p = client.player;
            if (p == null) {
                resetState();
                return;
            }
            var data = ScattererRoleData.get(p);
            if (data != null && !client.isPaused()) {
                data.tickClientCounters();
            }
            if (corpseExitThrottle > 0) corpseExitThrottle--;
            if (data != null && data.isCorpseInHuman() && client.screen == null && client.options.keyJump.isDown()
                    && corpseExitThrottle == 0 && ClientPlayNetworking.canSend(ScattererFormC2SPayload.ID)) {
                corpseExitThrottle = 6;
                ClientPlayNetworking.send(new ScattererFormC2SPayload(0, null));
                p.playSound(SoundEvents.AMETHYST_CLUSTER_STEP, 0.4F, 1.35F);
            }

            if (data == null || !data.moving() || ScattererRoleData.possessed(p)
                    || !ClientPlayNetworking.canSend(ScattererInput.TYPE)) {
                resetState();
                return;
            }

            if (!wasMoving) {
                wasMoving = true;
                predictedState = ScattererMotion.State.at(p.position());
                smoothVisualOffset = prevStepVel = curStepVel = cachedFrameShift = Vec3.ZERO;
                lastRenderNanos = 0L;
                HISTORY.clear();
            }

            prevRemainingTicks = remainingTicks;
            if (remainingTicks > 0) remainingTicks--;
            prevPossessProgress = possessProgress;

            float side = 0, forward = 0;
            int buttons = 0;
            if (client.screen == null) {
                var opts = client.options;
                side = (opts.keyLeft.isDown() ? 1 : 0) - (opts.keyRight.isDown() ? 1 : 0);
                forward = (opts.keyUp.isDown() ? 1 : 0) - (opts.keyDown.isDown() ? 1 : 0);
                if (opts.keyJump.isDown()) buttons |= ScattererMotion.BUTTON_JUMP;
                if (opts.keyShift.isDown()) buttons |= ScattererMotion.BUTTON_SNEAK;
            }

            int seq = nextSeq++;
            var phase = data.phase();
            boolean movable = !possessing && (phase == ScattererRoleData.Phase.SCATTER
                    || phase == ScattererRoleData.Phase.COLLAPSED || phase == ScattererRoleData.Phase.SHADOW);

            if (movable) {
                if (predictedState == null) predictedState = ScattererMotion.State.at(p.position());
                boolean shadow = data.shadow();
                boolean immobile = phase == ScattererRoleData.Phase.COLLAPSED;

                predictedState = ScattererMotion.step(p, 0, shadow, immobile,
                        side, forward, buttons, p.getYRot(), p.getXRot(), predictedState);
                applyPredictedPos(p, predictedState.pos());

                if (HISTORY.size() >= MAX_HISTORY) HISTORY.pollFirst();
                HISTORY.addLast(new PendingFrame(seq, side, forward, (byte) buttons,
                        p.getYRot(), p.getXRot(), 0, shadow, immobile));
            } else {
                predictedState = ScattererMotion.State.at(p.position());
                HISTORY.clear();
            }

            ClientPlayNetworking.send(new ScattererInput(seq, side, forward, (byte) buttons, p.getYRot(), p.getXRot()));
        });
    }

    private static void resetState() {
        wasMoving = false;
        predictedState = null;
        HISTORY.clear();
        smoothVisualOffset = prevStepVel = curStepVel = cachedFrameShift = Vec3.ZERO;
        lastRenderNanos = 0L;
        remainingTicks = prevRemainingTicks = 0;
        totalTicks = 1;
        shadowArmour = true;
        possessing = false;
        possessProgress = prevPossessProgress = 0;
    }

    private static void applyPredictedPos(Player p, Vec3 nextPos) {
        prevStepVel = curStepVel;
        curStepVel = nextPos.subtract(p.position());
        p.xo = p.xOld = p.getX();
        p.yo = p.yOld = p.getY();
        p.zo = p.zOld = p.getZ();
        p.setPos(nextPos);
        p.setDeltaMovement(Vec3.ZERO);
    }

    private static void handleSync(Minecraft mc, ScattererSyncS2CPayload msg) {
        remainingTicks = Math.max(0, msg.remainingTicks());
        if (Math.abs(prevRemainingTicks - remainingTicks) > 2) prevRemainingTicks = remainingTicks;
        totalTicks = Math.max(1, msg.totalTicks());
        shadowArmour = (msg.flags() & 1) != 0;
        possessing = (msg.flags() & 2) != 0;
        possessProgress = Mth.clamp(((msg.flags() >>> 2) & 63) / 60F, 0F, 1F);
        if (!possessing) prevPossessProgress = 0;

        var p = mc.player;
        if (p == null) return;
        var data = ScattererRoleData.get(p);
        if (data == null || !data.moving() || ScattererRoleData.possessed(p)) return;

        while (!HISTORY.isEmpty() && HISTORY.peekFirst().seq() <= msg.ackSeq()) {
            HISTORY.pollFirst();
        }

        Direction[] dirs = Direction.values();
        Direction surf = msg.surface() >= 0 && msg.surface() < dirs.length ? dirs[msg.surface()] : null;
        ScattererMotion.State reconciled = new ScattererMotion.State(
                new Vec3(msg.x(), msg.y(), msg.z()),
                new Vec3(msg.vx(), msg.vy(), msg.vz()),
                surf, 0);

        var phase = data.phase();
        boolean movable = !possessing && (phase == ScattererRoleData.Phase.SCATTER
                || phase == ScattererRoleData.Phase.COLLAPSED || phase == ScattererRoleData.Phase.SHADOW);

        if (!movable) {
            predictedState = reconciled;
            smoothVisualOffset = prevStepVel = curStepVel = cachedFrameShift = Vec3.ZERO;
            lastRenderNanos = 0L;
            return;
        }

        for (PendingFrame frame : HISTORY) {
            reconciled = ScattererMotion.step(p, frame.form(), frame.shadow(), frame.immobile(),
                    frame.side(), frame.forward(), frame.buttons(), frame.yaw(), frame.pitch(), reconciled);
        }

        Vec3 diff = p.position().subtract(reconciled.pos());
        double errSqr = diff.lengthSqr();
        if (errSqr < 0.0004) {
            predictedState = new ScattererMotion.State(p.position(), reconciled.vel(),
                    reconciled.surface(), reconciled.detachTicks());
        } else if (errSqr <= 2.25) {
            Vec3 combined = smoothVisualOffset.add(diff);
            if (combined.lengthSqr() > 0.64) {
                combined = combined.normalize().scale(0.8);
            }
            smoothVisualOffset = combined;
            Vec3 shift = reconciled.pos().subtract(p.position());
            p.xo += shift.x; p.xOld = p.xo;
            p.yo += shift.y; p.yOld = p.yo;
            p.zo += shift.z; p.zOld = p.zo;
            p.setPos(reconciled.pos());
            predictedState = reconciled;
        } else {
            p.setPos(reconciled.pos());
            p.xo = p.xOld = reconciled.pos().x;
            p.yo = p.yOld = reconciled.pos().y;
            p.zo = p.zOld = reconciled.pos().z;
            smoothVisualOffset = prevStepVel = curStepVel = cachedFrameShift = Vec3.ZERO;
            lastRenderNanos = 0L;
            predictedState = reconciled;
        }
    }

    public static void onAuthoritativeTeleport(double x, double y, double z) {
        HISTORY.clear();
        predictedState = ScattererMotion.State.at(new Vec3(x, y, z));
        smoothVisualOffset = prevStepVel = curStepVel = cachedFrameShift = Vec3.ZERO;
        lastRenderNanos = 0L;
    }

    public static @Nullable Direction predictedSurface() {
        return predictedState == null ? null : predictedState.surface();
    }

    public static boolean isSmoothingActive() {
        return wasMoving;
    }

    public static Vec3 sampleRenderShift(float partial) {
        if (!wasMoving) return Vec3.ZERO;
        long now = System.nanoTime();
        if (lastRenderNanos != 0L && now - lastRenderNanos < 500_000L) {
            return cachedFrameShift;
        }
        double dt = lastRenderNanos == 0L ? 0.0 : Mth.clamp((now - lastRenderNanos) / 1.0e9, 0.0, 0.05);
        lastRenderNanos = now;
        if (dt > 0.0 && smoothVisualOffset.lengthSqr() > 1e-10) {
            smoothVisualOffset = smoothVisualOffset.scale(Math.exp(-16.0 * dt));
            if (smoothVisualOffset.lengthSqr() < 1e-10) smoothVisualOffset = Vec3.ZERO;
        }
        cachedFrameShift = ScattererPhysics.hermiteRenderDelta(prevStepVel, curStepVel, partial).add(smoothVisualOffset);
        return cachedFrameShift;
    }

    public static Vec3 interpolatedVisualOffset(float partial) {
        return sampleRenderShift(partial);
    }

    public static int remainingTicks() { return remainingTicks; }
    public static float interpolatedRemainingTicks(float partial) {
        return Mth.lerp(partial, prevRemainingTicks, remainingTicks);
    }
    public static int totalTicks() { return totalTicks; }
    public static boolean hasShadowArmour() { return shadowArmour; }
    public static boolean isPossessing() { return possessing; }
    public static float possessProgress() { return possessProgress; }
    public static float interpolatedPossessProgress(float partial) {
        return Mth.lerp(partial, prevPossessProgress, possessProgress);
    }

    public static List<FormOption> buildFormOptions(ScattererRoleData data) {
        List<FormOption> list = new ArrayList<>();
        list.add(new FormOption(ScattererRoleData.FORM_SELF, null, "self"));
        list.add(new FormOption(ScattererRoleData.FORM_SILVERFISH, null, "silverfish"));
        list.add(new FormOption(ScattererRoleData.FORM_PIG, null, "pig"));
        list.add(new FormOption(ScattererRoleData.FORM_RABBIT, null, "rabbit"));
        list.add(new FormOption(ScattererRoleData.FORM_CORPSE, null, "corpse"));
        Map<UUID, String> unlocked = data.getUnlocked();
        unlocked.keySet().stream()
                .sorted((a, b) -> {
                    int cmp = unlocked.get(a).compareToIgnoreCase(unlocked.get(b));
                    return cmp != 0 ? cmp : a.compareTo(b);
                })
                .forEach(uuid -> list.add(new FormOption(ScattererRoleData.FORM_PLAYER, uuid, unlocked.get(uuid))));
        return list;
    }

    public static int currentOptionIndex(List<FormOption> options, int displayedForm, @Nullable UUID displayedFace) {
        for (int i = 0; i < options.size(); i++) {
            FormOption opt = options.get(i);
            if (opt.form() == displayedForm && (displayedForm != ScattererRoleData.FORM_PLAYER || Objects.equals(opt.face(), displayedFace))) {
                return i;
            }
        }
        return 0;
    }

    public static int cycleIndex(int current, int size, int step) {
        if (size <= 0) return 0;
        return Math.floorMod(current + step, size);
    }
}
