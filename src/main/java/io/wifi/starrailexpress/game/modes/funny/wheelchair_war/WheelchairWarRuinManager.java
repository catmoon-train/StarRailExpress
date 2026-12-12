package io.wifi.starrailexpress.game.modes.funny.wheelchair_war;

import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.index.TMMItems;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.init.ModItems;

import java.util.*;

/**
 * 遗迹容器管理：
 * - 普通箱子：右键触发搜索读条，完成后解锁，后续右键直接查看战利品容器
 * - 保险箱：默认上锁，通过手榴弹（或预留的其他爆破/解锁方式）炸开后才可查看
 */
public final class WheelchairWarRuinManager {
    public static final int CHEST_SEARCH_TICKS = 60; // 3 秒搜索时间
    private static final double MAX_SEARCH_DISTANCE_SQ = 4.0D * 4.0D;

    public enum ContainerType {
        NORMAL_CHEST,
        VAULT
    }

    public enum UnlockCause {
        GRENADE,
        STICKY_GRENADE
    }

    private static final class RuinContainer {
        final ContainerType type;
        final SimpleContainer inventory = new SimpleContainer(27);
        boolean unlocked;

        RuinContainer(ContainerType type) {
            this.type = type;
        }
    }

    private record SearchSession(BlockPos pos, int elapsedTicks) {
    }

    private static final Map<BlockPos, RuinContainer> CONTAINERS = new HashMap<>();
    private static final Map<UUID, SearchSession> SEARCHES = new HashMap<>();

    private WheelchairWarRuinManager() {
    }

    public static void registerEvents() {
        UseBlockCallback.EVENT.register((player, world, hand, hitResult) -> {
            if (hand != InteractionHand.MAIN_HAND) return InteractionResult.PASS;
            if (!isWheelchairWarActive(world)) return InteractionResult.PASS;

            BlockPos pos = hitResult.getBlockPos();
            RuinContainer container = CONTAINERS.get(pos);
            if (container == null) {
                return InteractionResult.PASS;
            }
            if (world.isClientSide) {
                return InteractionResult.SUCCESS;
            }
            if (!(player instanceof ServerPlayer serverPlayer)) {
                return InteractionResult.PASS;
            }
            if (container.unlocked) {
                openContainerMenu(serverPlayer, container);
                return InteractionResult.SUCCESS;
            }
            if (container.type == ContainerType.VAULT) {
                serverPlayer.displayClientMessage(
                        Component.translatable("message.sre.wheelchair_war.vault_locked")
                                .withStyle(ChatFormatting.RED),
                        true);
                return InteractionResult.SUCCESS;
            }
            // 普通箱子：开启或继续搜索读条
            SearchSession current = SEARCHES.get(serverPlayer.getUUID());
            if (current == null || !current.pos().equals(pos)) {
                SEARCHES.put(serverPlayer.getUUID(), new SearchSession(pos, 0));
                serverPlayer.displayClientMessage(
                        Component.translatable("message.sre.wheelchair_war.chest_searching", 0)
                                .withStyle(ChatFormatting.YELLOW),
                        true);
            }
            return InteractionResult.SUCCESS;
        });
    }

    private static boolean isWheelchairWarActive(net.minecraft.world.level.Level world) {
        SREGameWorldComponent game = SREGameWorldComponent.KEY.maybeGet(world).orElse(null);
        return game != null && game.isRunning() && game.getGameMode() instanceof SREWheelchairWarGameMode;
    }

    public static void initRound(ServerLevel level, List<BlockPos> normalChests, List<BlockPos> vaults) {
        clear();
        RandomSource random = level.random;
        for (BlockPos pos : normalChests) {
            RuinContainer rc = new RuinContainer(ContainerType.NORMAL_CHEST);
            populateNormalLoot(rc.inventory, random);
            CONTAINERS.put(pos.immutable(), rc);
        }
        for (BlockPos pos : vaults) {
            RuinContainer rc = new RuinContainer(ContainerType.VAULT);
            populateVaultLoot(rc.inventory, random);
            CONTAINERS.put(pos.immutable(), rc);
        }
    }

    public static void clear() {
        CONTAINERS.clear();
        SEARCHES.clear();
    }

    public static void tick(ServerLevel level) {
        if (SEARCHES.isEmpty()) return;
        var it = SEARCHES.entrySet().iterator();
        while (it.hasNext()) {
            var entry = it.next();
            ServerPlayer player = level.getServer().getPlayerList().getPlayer(entry.getKey());
            SearchSession session = entry.getValue();
            if (player == null || player.level() != level || !GameUtils.isPlayerAliveAndSurvival(player)) {
                it.remove();
                continue;
            }
            RuinContainer container = CONTAINERS.get(session.pos());
            if (container == null || container.type != ContainerType.NORMAL_CHEST) {
                it.remove();
                continue;
            }
            if (container.unlocked) {
                it.remove();
                openContainerMenu(player, container);
                continue;
            }
            if (player.position().distanceToSqr(Vec3.atCenterOf(session.pos())) > MAX_SEARCH_DISTANCE_SQ) {
                it.remove();
                player.displayClientMessage(
                        Component.translatable("message.sre.wheelchair_war.chest_search_cancelled")
                                .withStyle(ChatFormatting.GRAY),
                        true);
                continue;
            }
            int nextTicks = session.elapsedTicks() + 1;
            if (nextTicks >= CHEST_SEARCH_TICKS) {
                it.remove();
                container.unlocked = true;
                level.playSound(null, session.pos(), SoundEvents.BARREL_OPEN, SoundSource.BLOCKS, 1.0F, 1.0F);
                openContainerMenu(player, container);
            } else {
                entry.setValue(new SearchSession(session.pos(), nextTicks));
                if (nextTicks % 5 == 0) {
                    int pct = Math.min(99, nextTicks * 100 / CHEST_SEARCH_TICKS);
                    player.displayClientMessage(
                            Component.translatable("message.sre.wheelchair_war.chest_searching", pct)
                                    .withStyle(ChatFormatting.YELLOW),
                            true);
                }
            }
        }
    }

    /**
     * 爆炸解锁接口：当前由手榴弹/粘性雷调用，后续可扩展其他解锁方式。
     */
    public static int onExplosion(ServerLevel level, Vec3 explosionPos, double radius, UnlockCause cause) {
        if (!isWheelchairWarActive(level) || CONTAINERS.isEmpty()) {
            return 0;
        }
        double radiusSq = radius * radius;
        int opened = 0;
        for (var entry : CONTAINERS.entrySet()) {
            RuinContainer container = entry.getValue();
            if (container.type != ContainerType.VAULT || container.unlocked) {
                continue;
            }
            BlockPos pos = entry.getKey();
            if (Vec3.atCenterOf(pos).distanceToSqr(explosionPos) <= radiusSq) {
                container.unlocked = true;
                opened++;
                level.playSound(null, pos, SoundEvents.ANVIL_USE, SoundSource.BLOCKS, 1.0F, 1.2F);
                level.sendParticles(ParticleTypes.FLAME, pos.getX() + 0.5, pos.getY() + 1.1, pos.getZ() + 0.5,
                        24, 0.35, 0.35, 0.35, 0.05);
                level.setBlockAndUpdate(pos, Blocks.CHEST.defaultBlockState());
            }
        }
        if (opened > 0) {
            for (ServerPlayer player : level.players()) {
                if (player.position().distanceToSqr(explosionPos) <= 16.0 * 16.0) {
                    player.displayClientMessage(
                            Component.translatable("message.sre.wheelchair_war.vault_breached")
                                    .withStyle(ChatFormatting.GREEN, ChatFormatting.BOLD),
                            true);
                }
            }
        }
        return opened;
    }

    private static void openContainerMenu(ServerPlayer player, RuinContainer container) {
        Component title = Component.translatable(container.type == ContainerType.VAULT
                ? "container.sre.wheelchair_war.vault"
                : "container.sre.wheelchair_war.chest");
        player.openMenu(new SimpleMenuProvider(
                (syncId, inv, p) -> ChestMenu.threeRows(syncId, inv, container.inventory),
                title
        ));
    }

    private static void populateNormalLoot(SimpleContainer inv, RandomSource random) {
        Item[] pool = {
                ModItems.MODULAR_CHAIR,
                ModItems.CHAIR_BUDGET_WHEEL,
                ModItems.CHAIR_WHEEL,
                ModItems.CHAIR_BUDGET_SEAT,
                ModItems.CHAIR_SEAT,
                ModItems.CHAIR_BATTERY,
                ModItems.CHAIR_MOTOR,
                ModItems.CHAIR_LAMP,
                ModItems.CHAIR_DOCK,
                ModItems.CHAIR_HUB_BEARING,
                ModItems.CHAIR_RIGID_BEARING,
                ModItems.CHAIR_DIFFERENTIAL_BEARING,
                ModItems.CHAIR_LEAD_SHOT,
                TMMItems.GRENADE
        };
        int count = 3 + random.nextInt(3);
        for (int i = 0; i < count; i++) {
            Item item = pool[random.nextInt(pool.length)];
            int slot = random.nextInt(inv.getContainerSize());
            int stackCount = item == ModItems.CHAIR_LEAD_SHOT ? 2 + random.nextInt(3) : 1;
            inv.setItem(slot, new ItemStack(item, stackCount));
        }
    }

    private static void populateVaultLoot(SimpleContainer inv, RandomSource random) {
        Item[] highTierPool = {
                ModItems.CHAIR_GRAPPLE,
                ModItems.CHAIR_SHOCK_GUN,
                ModItems.CHAIR_CANNON,
                ModItems.CHAIR_ADVANCED_WHEEL,
                ModItems.CHAIR_TRACK,
                ModItems.CHAIR_SLEW_BEARING,
                ModItems.CHAIR_DOCK_EXTENDED,
                ModItems.CHAIR_CARGO,
                ModItems.FOUR_WHEEL_CHASSIS,
                ModItems.CHAIR_CANNON_SHELL,
                TMMItems.STICKY_GRENADE,
                TMMItems.GRENADE
        };
        int count = 4 + random.nextInt(3);
        for (int i = 0; i < count; i++) {
            Item item = highTierPool[random.nextInt(highTierPool.length)];
            int slot = random.nextInt(inv.getContainerSize());
            int stackCount = item == ModItems.CHAIR_CANNON_SHELL ? 2 + random.nextInt(3) : 1;
            inv.setItem(slot, new ItemStack(item, stackCount));
        }
    }
}
