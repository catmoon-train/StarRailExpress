package net.exmo.sre.npc.patch;

import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.customitem.CustomItemData;
import io.wifi.starrailexpress.customitem.CustomItemLoader;
import io.wifi.starrailexpress.index.TMMItems;
import net.exmo.sre.npc.data.NpcConfigData;
import net.exmo.sre.npc.entity.SreNpcEntity;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

import org.jetbrains.annotations.Nullable;
import java.util.List;

/**
 * 逃跑拓展补丁：检测附近玩家、持械威胁或目击事件并导航逃离。
 */
public final class FleePatch {

    private FleePatch() {
    }

    public static void triggerFlee(SreNpcEntity npc, Vec3 threatPos, NpcConfigData cfg) {
        if (!cfg.flee.enabled) return;
        npc.startFleeing(threatPos, cfg.flee.calmDownSeconds * 20);
    }

    public static void tickFlee(SreNpcEntity npc) {
        NpcConfigData cfg = npc.getConfig();
        if (!cfg.flee.enabled) {
            npc.clearFleeState();
            return;
        }

        if (npc.tickCount % 8 == 0 && !"WITNESS_OR_HURT".equals(cfg.flee.triggerMode)) {
            ServerPlayer threat = findNearestThreat(npc, cfg);
            if (threat != null) {
                npc.startFleeing(threat.position(), cfg.flee.calmDownSeconds * 20);
            }
        }

        if (!npc.isFleeing()) {
            return;
        }

        npc.decrementFleeTicks();
        if (npc.tickCount % 10 == 0 || npc.getNavigation().isDone()) {
            Vec3 threat = npc.getFleeThreatPos();
            if (threat != null) {
                Vec3 away = npc.position().subtract(threat);
                if (away.lengthSqr() < 0.01) {
                    away = new Vec3(1, 0, 0);
                } else {
                    away = new Vec3(away.x, 0, away.z).normalize();
                }
                double targetDist = Math.max(4.0, cfg.flee.fleeDistance);
                Vec3 dest = npc.position().add(away.scale(targetDist));
                npc.getNavigation().moveTo(dest.x, npc.getY(), dest.z,
                        cfg.moveSpeed * cfg.flee.fleeSpeedMultiplier);
            }
        }
    }

    private static @Nullable ServerPlayer findNearestThreat(SreNpcEntity npc, NpcConfigData cfg) {
        double r = cfg.flee.triggerRadius;
        List<ServerPlayer> candidates = npc.level().getEntitiesOfClass(
                ServerPlayer.class,
                npc.getBoundingBox().inflate(r),
                p -> !p.isSpectator() && p.isAlive() && !p.isCreative());
        if (candidates.isEmpty()) return null;

        ServerPlayer best = null;
        double bestDistSq = Double.MAX_VALUE;
        for (ServerPlayer player : candidates) {
            if (!matchesThreat(player, cfg.flee.triggerMode)) continue;
            double d = npc.distanceToSqr(player);
            if (d < bestDistSq) {
                bestDistSq = d;
                best = player;
            }
        }
        return best;
    }

    private static boolean matchesThreat(ServerPlayer player, String mode) {
        return switch (mode) {
            case "ALWAYS_PLAYERS" -> true;
            case "ARMED_PLAYERS" -> isArmed(player.getMainHandItem()) || isArmed(player.getOffhandItem());
            case "KILLER_NEARBY" -> SREGameWorldComponent.KEY.get(player.level()).canUseKillerFeatures(player);
            default -> false;
        };
    }

    public static boolean isArmed(ItemStack stack) {
        if (stack.isEmpty()) return false;
        if (stack.is(TMMItems.KNIFE) || stack.is(TMMItems.REVOLVER) || stack.is(TMMItems.SNIPER_RIFLE)
                || stack.is(TMMItems.GRENADE) || stack.is(TMMItems.CROWBAR) || stack.is(TMMItems.BAT)) {
            return true;
        }
        CustomItemData data = CustomItemLoader.getData(stack);
        if (data != null) {
            return data.kind() == CustomItemData.Kind.GUN
                    || data.kind() == CustomItemData.Kind.VANILLA_WEAPON
                    || data.kind() == CustomItemData.Kind.THROWABLE;
        }
        return false;
    }
}
