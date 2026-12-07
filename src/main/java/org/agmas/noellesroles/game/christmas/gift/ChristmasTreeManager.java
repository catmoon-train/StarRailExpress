package org.agmas.noellesroles.game.christmas.gift;

import io.wifi.starrailexpress.cca.AreasWorldComponent;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.game.christmas.ChristmasConfig;
import org.agmas.noellesroles.game.christmas.ChristmasRuntime;
import org.agmas.noellesroles.game.christmas.role.SantaHandler;

import java.util.*;

/** 地图预建圣诞树的交互点，不放置或替换地图方块。 */
public final class ChristmasTreeManager {
    private final ServerLevel level;
    private final ChristmasConfig.TierConfig tier;
    private final ChristmasConfig config;
    private final Set<BlockPos> positions = new LinkedHashSet<>();
    private final Map<UUID, Long> nextUse = new HashMap<>();
    private boolean initialized;
    private long ticks;
    private int ornaments;

    public ChristmasTreeManager(ServerLevel level, ChristmasConfig.TierConfig tier, ChristmasConfig config) {
        this.level = level; this.tier = tier; this.config = config;
    }
    public void initialize() {
        if (initialized) return;
        initialized = true;
        var areas = AreasWorldComponent.KEY.get(level);
        var playArea = areas.getPlayArea();
        for (var p : config.trees(areas.mapName)) {
            if (positions.size() >= tier.activeTrees) break;
            BlockPos pos = new BlockPos(p.x(), p.y(), p.z());
            if (level.isOutsideBuildHeight(pos) || !level.getWorldBorder().isWithinBounds(pos)
                    || (playArea != null && !playArea.contains(Vec3.atCenterOf(pos)))) continue;
            positions.add(pos);
        }
    }
    public InteractionResult interact(ServerPlayer player, BlockPos pos) {
        if (!positions.contains(pos)) return InteractionResult.PASS;
        if (player.serverLevel() != level || !ChristmasRuntime.eligible(player)
                || player.distanceToSqr(Vec3.atCenterOf(pos)) > 36
                || nextUse.getOrDefault(player.getUUID(), 0L) > ticks) return InteractionResult.FAIL;
        var stack = player.getMainHandItem();
        var session = ChristmasRuntime.session(level);
        if (stack.is(org.agmas.noellesroles.game.christmas.ChristmasItems.FESTIVE_ORNAMENT)) {
            stack.shrink(1);
            io.wifi.starrailexpress.cca.SREPlayerShopComponent.KEY.get(player).addToBalance(15);
            ChristmasRuntime.reward(player, 2);
            if (++ornaments >= tier.chimeOrnamentThreshold) {
                ornaments = 0;
                session.gifts.spawnBatch(tier.chimeGiftSpawnCount);
                for (ServerPlayer p : level.players()) p.playNotifySound(net.minecraft.sounds.SoundEvents.NOTE_BLOCK_CHIME.value(), net.minecraft.sounds.SoundSource.PLAYERS, 0.8f, 1f);
            }
            return InteractionResult.CONSUME;
        }
        if (!SantaHandler.pack(player, false)) return InteractionResult.PASS;
        nextUse.put(player.getUUID(), ticks + tier.santaPackCooldownTicks);
        return InteractionResult.CONSUME;
    }
    public void tick() {
        if (!ChristmasRuntime.isEnabled(level)) return;
        ticks++;
        nextUse.values().removeIf(time -> time <= ticks);
    }
    public void clear() { positions.clear(); nextUse.clear(); initialized = false; ticks = 0; ornaments = 0; }
}
