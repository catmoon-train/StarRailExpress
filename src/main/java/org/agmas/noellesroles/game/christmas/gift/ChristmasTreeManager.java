package org.agmas.noellesroles.game.christmas.gift;

import io.wifi.starrailexpress.cca.AreasWorldComponent;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.game.christmas.ChristmasConfig;
import org.agmas.noellesroles.game.christmas.ChristmasRuntime;
import org.agmas.noellesroles.game.christmas.role.SantaHandler;
import org.agmas.noellesroles.init.ModBlocks;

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

        // 圣诞地图启用时，地图里放置的「圣诞树原木」就是圣诞树交互坐标。
        if (ChristmasRuntime.isChristmasMap(areas.mapName, areas.areasSettings)) {
            positions.addAll(findTreeLogs(playArea));
        }
        // 没有放置原木时回退到 christmas.json 中的坐标配置。
        if (positions.isEmpty()) {
            for (var p : config.trees(areas.mapName)) {
                if (positions.size() >= tier.activeTrees) break;
                BlockPos pos = new BlockPos(p.x(), p.y(), p.z());
                if (level.isOutsideBuildHeight(pos) || !level.getWorldBorder().isWithinBounds(pos)
                        || (playArea != null && !playArea.contains(Vec3.atCenterOf(pos)))) continue;
                positions.add(pos);
            }
        }
    }

    /** 扫描游玩区内所有圣诞树原木，作为圣诞树坐标。 */
    private List<BlockPos> findTreeLogs(AABB playArea) {
        if (playArea == null) return List.of();
        List<BlockPos> found = new ArrayList<>();
        int minX = Mth.floor(playArea.minX), maxX = Mth.floor(playArea.maxX);
        int minY = Mth.floor(playArea.minY), maxY = Mth.floor(playArea.maxY);
        int minZ = Mth.floor(playArea.minZ), maxZ = Mth.floor(playArea.maxZ);
        for (int x = minX; x <= maxX; x++) {
            for (int y = minY; y <= maxY; y++) {
                for (int z = minZ; z <= maxZ; z++) {
                    BlockPos pos = new BlockPos(x, y, z);
                    if (level.isOutsideBuildHeight(pos) || !level.getWorldBorder().isWithinBounds(pos)) continue;
                    if (level.getBlockState(pos).is(ModBlocks.CHRISTMAS_TREE_LOG)) found.add(pos);
                }
            }
        }
        return found;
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
