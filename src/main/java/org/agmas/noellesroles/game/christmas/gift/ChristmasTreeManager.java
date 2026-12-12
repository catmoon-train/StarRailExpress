package org.agmas.noellesroles.game.christmas.gift;

import io.wifi.starrailexpress.cca.AreasWorldComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerShopComponent;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.game.christmas.ChristmasConfig;
import org.agmas.noellesroles.game.christmas.ChristmasItems;
import org.agmas.noellesroles.game.christmas.ChristmasNetwork;
import org.agmas.noellesroles.game.christmas.ChristmasRuntime;
import org.agmas.noellesroles.game.christmas.ChristmasTreeLogBlock;
import org.agmas.noellesroles.game.christmas.role.SantaHandler;
import org.agmas.noellesroles.init.ModBlocks;

import java.util.*;

/**
 * 圣诞树交互管理器：支持 12 格多碰撞箱圣诞树动态收录、繁荣等级、树下祈愿、
 * 圣诞老人打包/点亮奇迹、地精暗藏陷阱与驯鹿净化。
 */
public final class ChristmasTreeManager {
    private static final int MAX_LEVEL = 3;
    private final ServerLevel level;
    private final ChristmasConfig.TierConfig tier;
    private final ChristmasConfig config;
    private final Set<BlockPos> positions = new LinkedHashSet<>();
    private final Set<BlockPos> configuredPositions = new LinkedHashSet<>();
    private final Map<UUID, Long> nextWish = new HashMap<>();
    private final Map<UUID, Long> nextTrap = new HashMap<>();
    private final Map<BlockPos, TreeTrap> trappedTrees = new HashMap<>();
    private boolean initialized;
    private long ticks;
    private int ornaments;
    private int treeLevel = 1;

    private record TreeTrap(UUID goblinId, boolean coal) {}

    public ChristmasTreeManager(ServerLevel level, ChristmasConfig.TierConfig tier, ChristmasConfig config) {
        this.level = level;
        this.tier = tier;
        this.config = config;
    }

    public void initialize() {
        if (initialized) return;
        initialized = true;
        var areas = AreasWorldComponent.KEY.get(level);
        var playArea = areas.getPlayArea();

        if (ChristmasRuntime.isChristmasMap(areas.mapName, areas.areasSettings)) {
            for (BlockPos anchor : findTreeLogs(playArea)) {
                ChristmasTreeLogBlock.ensureStructure(level, anchor);
                positions.add(anchor);
            }
        }
        for (var p : config.trees(areas.mapName)) {
            BlockPos pos = new BlockPos(p.x(), p.y(), p.z());
            if (level.isOutsideBuildHeight(pos) || !level.getWorldBorder().isWithinBounds(pos)
                    || (playArea != null && !playArea.contains(Vec3.atCenterOf(pos)))) continue;
            configuredPositions.add(pos);
            if (positions.size() < tier.activeTrees || positions.isEmpty()) {
                positions.add(pos);
            }
        }
    }

    public boolean hasConfiguredTree(BlockPos pos) {
        return configuredPositions.contains(pos) || positions.contains(pos);
    }

    private List<BlockPos> findTreeLogs(AABB playArea) {
        if (playArea == null) return List.of();
        LinkedHashSet<BlockPos> found = new LinkedHashSet<>();
        int minX = Mth.floor(playArea.minX), maxX = Mth.floor(playArea.maxX);
        int minY = Mth.floor(playArea.minY), maxY = Mth.floor(playArea.maxY);
        int minZ = Mth.floor(playArea.minZ), maxZ = Mth.floor(playArea.maxZ);
        for (int x = minX; x <= maxX; x++) {
            for (int y = minY; y <= maxY; y++) {
                for (int z = minZ; z <= maxZ; z++) {
                    BlockPos pos = new BlockPos(x, y, z);
                    if (level.isOutsideBuildHeight(pos) || !level.getWorldBorder().isWithinBounds(pos)) continue;
                    BlockState state = level.getBlockState(pos);
                    if (state.is(ModBlocks.CHRISTMAS_TREE_LOG)) {
                        found.add(ChristmasTreeLogBlock.anchorPos(pos, state));
                    }
                }
            }
        }
        return List.copyOf(found);
    }

    public InteractionResult interact(ServerPlayer player, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        BlockPos anchor = state.is(ModBlocks.CHRISTMAS_TREE_LOG)
                ? ChristmasTreeLogBlock.anchorPos(pos, state)
                : pos;
        if (state.is(ModBlocks.CHRISTMAS_TREE_LOG) && !positions.contains(anchor)) {
            ChristmasTreeLogBlock.ensureStructure(level, anchor);
            positions.add(anchor);
        }
        if (!positions.contains(anchor)) return InteractionResult.PASS;
        if (player.serverLevel() != level || !ChristmasRuntime.eligible(player)
                || player.distanceToSqr(Vec3.atCenterOf(anchor)) > 64) {
            return InteractionResult.FAIL;
        }

        var session = ChristmasRuntime.session(level);
        if (session == null) return InteractionResult.PASS;

        // 1. 圣诞爷爷欢愉满值：点亮圣诞主星
        if (isRole(player, "christmas_santa") && SantaHandler.canLightMiracle(player)) {
            if (SantaHandler.lightMiracle(player, anchor)) {
                return InteractionResult.CONSUME;
            }
        }

        // 2. 驯鹿信使净化圣诞树下陷阱
        if (isRole(player, "christmas_reindeer") && trappedTrees.containsKey(anchor)) {
            trappedTrees.remove(anchor);
            SREPlayerShopComponent.KEY.get(player).addToBalance(35);
            ChristmasRuntime.reward(player, 6);
            level.playSound(null, anchor, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 1.0f, 1.4f);
            level.sendParticles(ParticleTypes.HAPPY_VILLAGER, anchor.getX() + 0.5, anchor.getY() + 1.5, anchor.getZ() + 0.5, 16, 0.7, 0.7, 0.7, 0.05);
            player.displayClientMessage(Component.translatable("message.noellesroles.christmas.tree_purified"), true);
            ChristmasNetwork.sync(level);
            return InteractionResult.CONSUME;
        }

        // 3. 捣蛋地精潜行右键暗藏树下陷阱
        if (isRole(player, "christmas_goblin") && player.isShiftKeyDown()) {
            return plantTrap(player, anchor);
        }

        ItemStack stack = player.getMainHandItem();
        // 4. 挂饰升级圣诞树
        if (stack.is(ChristmasItems.FESTIVE_ORNAMENT)) {
            stack.shrink(1);
            SREPlayerShopComponent.KEY.get(player).addToBalance(20);
            ChristmasRuntime.reward(player, 2);
            advanceProgress(anchor, 1);
            SantaHandler.addCheerFromTree(level, 5);
            level.playSound(null, anchor, SoundEvents.NOTE_BLOCK_CHIME.value(), SoundSource.PLAYERS, 0.9f, 1.25f);
            level.sendParticles(ParticleTypes.WAX_ON, anchor.getX() + 0.5, anchor.getY() + 1.8, anchor.getZ() + 0.5, 12, 0.6, 0.8, 0.6, 0.04);
            player.displayClientMessage(Component.translatable("message.noellesroles.christmas.ornament_hung", ornaments, ornamentTarget()), true);
            ChristmasNetwork.sync(level);
            return InteractionResult.CONSUME;
        }

        // 5. 圣诞爷爷优先打包心愿/惊喜礼盒；若满包或冷却中仍允许参与树下祈愿
        if (isRole(player, "christmas_santa")) {
            if (SantaHandler.packFromTree(player)) {
                return InteractionResult.CONSUME;
            }
            if (nextWish.getOrDefault(player.getUUID(), 0L) <= ticks) {
                wishAtTree(player, anchor, session);
                return InteractionResult.CONSUME;
            }
            return InteractionResult.FAIL;
        }

        // 6. 普通玩家/驯鹿/地精（非潜行）树下祈愿获取圣诞道具
        return wishAtTree(player, anchor, session);
    }

    private InteractionResult plantTrap(ServerPlayer goblin, BlockPos anchor) {
        if (trappedTrees.containsKey(anchor)) {
            goblin.displayClientMessage(Component.translatable("message.noellesroles.christmas.tree_already_trapped"), true);
            return InteractionResult.FAIL;
        }
        long cd = nextTrap.getOrDefault(goblin.getUUID(), 0L);
        if (cd > ticks) {
            goblin.displayClientMessage(Component.translatable("message.noellesroles.christmas.trap_cooldown", (cd - ticks + 19) / 20), true);
            return InteractionResult.FAIL;
        }
        ItemStack stack = goblin.getMainHandItem();
        boolean coal = stack.is(ChristmasItems.COAL_BOMB_GIFT_BOX);
        boolean prankItem = stack.is(ChristmasItems.PRANK_GIFT_BOX);
        if (coal || prankItem) {
            stack.shrink(1);
        }
        trappedTrees.put(anchor, new TreeTrap(goblin.getUUID(), coal));
        nextTrap.put(goblin.getUUID(), ticks + config.goblinTreeTrapCooldownTicks);
        goblin.playNotifySound(SoundEvents.CREEPER_PRIMED, SoundSource.PLAYERS, 0.6f, 1.5f);
        goblin.displayClientMessage(Component.translatable(coal
                ? "message.noellesroles.christmas.tree_trap_coal"
                : "message.noellesroles.christmas.tree_trap_prank"), true);
        ChristmasNetwork.sync(level);
        return InteractionResult.CONSUME;
    }

    private InteractionResult wishAtTree(ServerPlayer player, BlockPos anchor, ChristmasRuntime.Session session) {
        TreeTrap trap = trappedTrees.remove(anchor);
        if (trap != null) {
            ChristmasFx.playTrickPop(level, Vec3.atCenterOf(anchor).add(0, 1.2, 0));
            if (trap.coal) {
                session.bombs.arm(player, trap.goblinId);
            } else {
                GiftLootRules.prank(player);
                player.displayClientMessage(Component.translatable("message.noellesroles.christmas.tree_trap_triggered"), true);
            }
            ServerPlayer goblin = trap.goblinId == null ? null : level.getServer().getPlayerList().getPlayer(trap.goblinId);
            if (goblin != null) ChristmasRuntime.reward(goblin, 3);
            ChristmasNetwork.sync(level);
            return InteractionResult.CONSUME;
        }

        long readyAt = nextWish.getOrDefault(player.getUUID(), 0L);
        if (readyAt > ticks) {
            int sec = (int) ((readyAt - ticks + 19) / 20);
            player.displayClientMessage(Component.translatable("message.noellesroles.christmas.tree_wish_cooldown", sec), true);
            return InteractionResult.FAIL;
        }

        ItemStack gift = GiftLootRules.giveTreeWishLoot(player, treeLevel);
        nextWish.put(player.getUUID(), ticks + config.treeWishCooldownTicks);
        Vec3 burstPos = Vec3.atCenterOf(anchor).add(0, 1.3, 0);
        Vec3 dir = player.getEyePosition().subtract(burstPos);
        ChristmasFx.playConfettiGun(level, burstPos, dir, ChristmasFx.STYLE_BELL_POP, 1);
        player.displayClientMessage(Component.translatable("message.noellesroles.christmas.tree_wish_success",
                gift.getHoverName(), treeLevel), true);
        return InteractionResult.CONSUME;
    }

    public void onGiftDelivered() {
        if (positions.isEmpty()) return;
        BlockPos anchor = positions.iterator().next();
        advanceProgress(anchor, 2);
    }

    private void advanceProgress(BlockPos anchor, int amount) {
        ornaments += amount;
        int threshold = ornamentTarget();
        if (ornaments >= threshold) {
            ornaments -= threshold;
            boolean leveledUp = treeLevel < MAX_LEVEL;
            if (leveledUp) {
                treeLevel++;
                if (treeLevel == MAX_LEVEL) {
                    SantaHandler.addCheerFromTree(level, 20);
                }
            }
            var session = ChristmasRuntime.session(level);
            if (session != null) {
                session.gifts.spawnBatch(tier.chimeGiftSpawnCount);
            }
            Vec3 origin = Vec3.atCenterOf(anchor).add(0, 2.0, 0);
            ChristmasFx.playConfettiGun(level, origin, new Vec3(0, 1, 0), ChristmasFx.STYLE_TREE_MIRACLE, 2);
            for (ServerPlayer p : level.players()) {
                p.displayClientMessage(Component.translatable(leveledUp
                        ? "message.noellesroles.christmas.tree_level_up"
                        : "message.noellesroles.christmas.tree_chime_carnival", treeLevel), false);
            }
        }
    }

    public int level() { return treeLevel; }
    public int ornaments() { return ornaments; }
    public int ornamentTarget() { return Math.max(1, tier.chimeOrnamentThreshold); }

    public List<BlockPos> trappedPositions(ServerPlayer player) {
        if (player.serverLevel() != level || !ChristmasRuntime.eligible(player) || !isRole(player, "christmas_reindeer")) {
            return List.of();
        }
        double rSq = tier.reindeerSenseRadius * tier.reindeerSenseRadius;
        return trappedTrees.keySet().stream()
                .filter(pos -> player.distanceToSqr(Vec3.atCenterOf(pos)) <= rSq)
                .toList();
    }

    private boolean isRole(ServerPlayer player, String id) {
        var role = SREGameWorldComponent.KEY.get(level).getRole(player);
        return role != null && role.identifier().getPath().equals(id);
    }

    public void tick() {
        if (!ChristmasRuntime.isEnabled(level)) return;
        ticks++;
        nextWish.values().removeIf(time -> time <= ticks);
        nextTrap.values().removeIf(time -> time <= ticks);
        if (ticks % 12 == 0) {
            for (BlockPos anchor : positions) {
                double x = anchor.getX() + 0.5;
                double y = anchor.getY() + 2.2;
                double z = anchor.getZ() + 0.5;
                level.sendParticles(ParticleTypes.SNOWFLAKE, x, y, z, 2, 0.9, 1.1, 0.9, 0.01);
                if (treeLevel >= 2) {
                    level.sendParticles(ParticleTypes.END_ROD, x, anchor.getY() + 3.6, z, treeLevel, 0.45, 0.45, 0.45, 0.01);
                }
            }
        }
    }

    public void clear() {
        positions.clear();
        configuredPositions.clear();
        nextWish.clear();
        nextTrap.clear();
        trappedTrees.clear();
        initialized = false;
        ticks = 0;
        ornaments = 0;
        treeLevel = 1;
    }
}
