/*
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */

package io.wifi.starrailexpress;

import com.google.common.reflect.Reflection;
import io.wifi.ConfigCompact.ConfigEvents;
import io.wifi.StarRailExpressID;
import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.api.replay.EmptyGameReplayManager;
import io.wifi.starrailexpress.api.replay.GameReplayManager;
import io.wifi.starrailexpress.api.replay.ReplayApiInitializer;
import io.wifi.starrailexpress.cca.*;
import io.wifi.starrailexpress.client.SREClient;
import io.wifi.starrailexpress.content.block.DoorPartBlock;
import io.wifi.starrailexpress.data.PlayerSkinEconomyManager;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.game.modes.SREMurderGameMode;
import io.wifi.starrailexpress.game.roles.SpecialGameModeModifiers;
import io.wifi.starrailexpress.game.roles.SpecialGameModeRoles;
import io.wifi.starrailexpress.index.*;
import io.wifi.starrailexpress.network.NetworkStatistics;
import io.wifi.starrailexpress.network.PacketTracker;
import io.wifi.starrailexpress.network.packet.SyncRoomToPlayerPayload;
import io.wifi.starrailexpress.progression.ProgressionDataManager;
import io.wifi.starrailexpress.register.PayloadBootstrap;
import io.wifi.starrailexpress.register.SRECommandRegister;
import io.wifi.starrailexpress.register.SREEventRegister;
import io.wifi.starrailexpress.register.SREReceiverRegister;
import io.wifi.starrailexpress.stats.PlayerStatsManager;
import io.wifi.starrailexpress.util.CustomMotdManager;
import io.wifi.starrailexpress.util.Scheduler;
import io.wifi.utils.ServerLanguageManager;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.levelgen.Heightmap;
import org.agmas.harpymodloader.config.HarpyModLoaderConfig;
import org.agmas.noellesroles.config.NoellesRolesConfig;
import org.agmas.noellesroles.config.SpawnInfoConfig;
import org.agmas.noellesroles.utils.OpenScreenManager;
import org.jetbrains.annotations.NotNull;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import pro.fazeclan.river.stupid_express.StupidExpressConfig;

public class SRE extends StarRailExpressID implements ModInitializer {
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);
    public static MinecraftServer SERVER;
    public static SREMurderGameMode GAME;
    // 服务端会覆盖此项目，此项目用于客户端。
    public static GameReplayManager REPLAY_MANAGER = new EmptyGameReplayManager();
    public static final SRENetworking NETWORKING = new SRENetworking();
    public static boolean isLobby = false;
    // 各类"列表式"注册点已按类别归一化至 io.wifi.starrailexpress.rules 包：
    // ChatHudRules - canUseChatHud / canUseChatHudPlayer / cantUseChatHud
    // ReplayRules - canSendReplay / cantSendReplay
    // CollisionRules - canCollide / cantPushableBy / canCollideEntity
    // ArmorRules - canStickArmor
    // DropRules - canDropItem / canDrop
    // RoleVisibilityRules - canUseOtherPerson / canUseOtherPersonPlayer

    public static @NotNull ResourceLocation id(String name) {
        return ResourceLocation.fromNamespaceAndPath(MOD_ID, name);
    }

    public static void SendRoomInfoToPlayer(ServerPlayer player) {
        ServerPlayNetworking.send(player, new SyncRoomToPlayerPayload(GameUtils.roomToPlayer));
    }

    public static boolean canSeeBarrier() {
        if (FabricLoader.getInstance().getEnvironmentType().equals(EnvType.CLIENT)) {
            return SREClient.canSeeBarrier();
        }
        return false;
    }

    @Override
    public void onInitialize() {
        CustomMotdManager.init();
        OpenScreenManager.init();
        initConfig();
        ServerLanguageManager.applyFromConfig();
        initConstants();
        initWaypoints();
        initReplayApi();
        SREEventRegister.registerEventHandlers();
        PlayerJoinUtils.register();
        SREEventRegister.registerServerLifecycleEvents();
        initRegistries();
        io.wifi.starrailexpress.content.anniversary.AnniversaryCandyRegistry.register();
        io.wifi.starrailexpress.content.anniversary.AnniversaryCandyManager.register();
        initNetworkStatistics();
        SRECommandRegister.registerCommandArgumentTypes();
        SRECommandRegister.registerCommands();
        SREEventRegister.registerServerPlayConnectionEvents();
        PlayerStatsManager.registerEvents();
        PlayerSkinEconomyManager.registerEvents();
        io.wifi.starrailexpress.hat.HatEquipmentManager.registerEvents();
        io.wifi.starrailexpress.morph.MorphManager.registerEvents();
        io.wifi.starrailexpress.disguise.EntityDisguiseManager.registerEvents();
        io.wifi.starrailexpress.plush.PlushEquipmentManager.registerEvents();
        io.wifi.starrailexpress.plush.PlushPoseManager.registerEvents();
        io.wifi.starrailexpress.pet.PetEquipmentManager.registerEvents();
        net.exmo.sre.sync.EquippedSkinsDatabaseSync.registerEvents();
        ProgressionDataManager.registerEvents();
        io.wifi.starrailexpress.backpack.BackpackManager.registerEvents();
        io.wifi.starrailexpress.roster.RoleRosterManager.registerEvents();
        net.fabricmc.fabric.api.resource.ResourceManagerHelper.get(
                net.minecraft.server.packs.PackType.SERVER_DATA)
                .registerReloadListener(new io.wifi.starrailexpress.roster.pool.RolePoolReloadListener());
        io.wifi.starrailexpress.content.vote.RolePoolVote.registerEvents();
        io.wifi.starrailexpress.game.modes.funny.DarkPickMenu.register();
        PayloadBootstrap.registerAll();
        io.wifi.starrailexpress.train.TrainEditor.initialize();
        io.wifi.starrailexpress.unlock.RoleJourney.register();
        io.wifi.starrailexpress.api.LowChanceCompensation.register();
        SREReceiverRegister.registerGlobalReceivers();
        io.wifi.starrailexpress.network.ReporterTerminalServerState.register();
        SREEventRegister.registerPlayerCopyEvent();
        initScheduler();
        initCCAAuto();
        initSkinsNetworkSync();
        SpecialGameModeRoles.init();
        io.wifi.starrailexpress.game.modes.doors.killer.DoorKillerRoles.init();
        SpecialGameModeModifiers.init();
        io.wifi.starrailexpress.game.modes.funny.wheelchair_war.WheelchairWarStashManager.registerEvents();
        io.wifi.starrailexpress.game.modes.funny.wheelchair_war.WheelchairWarRuinManager.registerEvents();
        io.wifi.starrailexpress.game.modes.funny.nianshou.SRENianShouGameMode.registerEvents();
        io.wifi.starrailexpress.game.modes.funny.nianshou.NianSpawns.register();
        io.wifi.starrailexpress.game.modes.funny.nianshou.NianGun.register();
        io.wifi.starrailexpress.game.modes.funny.nianshou.NianConfigCommand.registerPackets();
        io.wifi.starrailexpress.game.modes.funny.wheelchair_war.SREWheelchairWarGameMode.registerEvents();
        io.wifi.starrailexpress.game.modes.doors.SREDoorGameMode.registerEvents();
        io.wifi.starrailexpress.jiangnan.JiangnanModule.registerEvents();

    }

    private void initCCAAuto() {
        TMMRoles.addRoleComponents(SREPlayerAFKComponent.KEY);
        TMMRoles.addRoleComponents(DynamicShopComponent.KEY);
        TMMRoles.addRoleComponents(SREPlayerPsychoComponent.KEY);
        TMMRoles.addRoleComponents(SREPlayerMoodComponent.KEY);
        TMMRoles.addRoleComponents(SREPlayerNoteComponent.KEY);
        TMMRoles.addRoleComponents(SREPlayerPoisonComponent.KEY);
        TMMRoles.addRoleComponents(SREPlayerShopComponent.KEY);
        TMMRoles.addRoleComponents(ExtraSlotComponent.KEY);
    }

    private void initConfig() {
        ConfigEvents.register();
        SREConfig.HANDLER.nothing();
        HarpyModLoaderConfig.HANDLER.nothing();
        NoellesRolesConfig.HANDLER.nothing();
        SpawnInfoConfig.HANDLER.nothing();
        StupidExpressConfig.HANDLER.nothing();
        // 流量优化的配置快照：配置加载完成后再读一次，之后热路径只读 volatile 字段。
        io.wifi.starrailexpress.network.traffic.TrafficOptimization.reload();
    }

    public static void initConstants() {
        GameConstants.init();
    }

    private void initWaypoints() {
        io.wifi.starrailexpress.util.WaypointInitUtil.initialize();
    }

    private void initReplayApi() {
        ReplayApiInitializer.init();
    }

    private void initRegistries() {
        Reflection.initialize(SREDataComponentTypes.class);
        TMMSounds.initialize();
        TMMEntities.initialize();
        SREFluids.initialize();
        TMMBlocks.initialize();
        SREDecorationBlocks.initialize();
        io.wifi.starrailexpress.ramfair.RamFairBlocks.initialize();
        TMMItems.initialize();
        TMMBlockEntities.initialize();
        SREDisplayBlocks.initialize();
        io.wifi.starrailexpress.station.StationBlocks.initialize();
        io.wifi.starrailexpress.jiangnan.JiangnanBlocks.initialize();
        io.wifi.starrailexpress.jiangnan.JiangnanEntities.initialize();
        TMMParticles.initialize();
        TMMDescItems.register();
    }

    private void initNetworkStatistics() {
        NetworkStatistics.getInstance().initialize();
    }

    private void initScheduler() {
        Scheduler.init();
    }

    /**
     * 初始化皮肤网络同步系统
     */
    private void initSkinsNetworkSync() {
        try {
            io.wifi.starrailexpress.cca.network.SkinsNetworkSyncInitializer.registerEvents();
            // 可以在此配置网络服务器地址
            // SkinsNetworkSyncInitializer.setNetworkServer("localhost", 8888);
            if (!SREConfig.instance().mysqlPlayerSyncEnabled) {
                return;
            }
            LOGGER.info("皮肤网络同步系统已初始化");
        } catch (Exception e) {
            LOGGER.error("初始化皮肤网络同步系统时出错", e);
        }
    }

    public static boolean isSkyVisible(@NotNull Entity player) {
        BlockPos eyePos = BlockPos.containing(player.getEyePosition());
        boolean canSeeSky = player.level().canSeeSky(eyePos);
        return canSeeSky;
    }

    public static boolean isSkyVisibleAdjacent(@NotNull Entity player) {
        BlockPos.MutableBlockPos mutable = new BlockPos.MutableBlockPos();
        BlockPos playerPos = BlockPos.containing(player.getEyePosition());
        for (int x = -1; x <= 1; x += 2) {
            for (int z = -1; z <= 1; z += 2) {
                mutable.set(playerPos.getX() + x, playerPos.getY(), playerPos.getZ() + z);
                final var chunkPos = player.chunkPosition();
                final var chunk = player.level().getChunk(chunkPos.x, chunkPos.z);
                final var i = chunk.getOrCreateHeightmapUnprimed(Heightmap.Types.MOTION_BLOCKING)
                        .getFirstAvailable(mutable.getX() & 15, mutable.getZ() & 15) - 1;
                if (i < player.getY() + 3) {
                    return !(player.level().getBlockState(playerPos).getBlock() instanceof DoorPartBlock);
                }
            }
        }
        return false;
    }

    public static boolean isExposedToWind(@NotNull Entity player) {
        BlockPos.MutableBlockPos mutable = new BlockPos.MutableBlockPos();
        BlockPos playerPos = BlockPos.containing(player.getEyePosition());
        for (int x = 0; x <= 10; x++) {
            mutable.set(playerPos.getX() - x, player.getEyePosition().y(), playerPos.getZ());
            if (!player.level().canSeeSky(mutable)) {
                return false;
            }
        }
        return true;
    }

    public static final ResourceLocation COMMAND_ACCESS = id("commandaccess");

    public static boolean isPlayerInGame(Player player) {
        return GameUtils.isPlayerAliveAndSurvivalIgnoreShitSplit(player);
    }

    public static class SRENetworking {
        public void sendToAllPlayers(CustomPacketPayload packet) {
            if (SERVER != null) {
                for (ServerPlayer player : SERVER.getPlayerList().getPlayers()) {
                    PacketTracker.sendToClient(player, packet);
                }
            }
        }
    }

    /**
     * 与
     * 
     * <pre>
     * level.getGameTime();
     * </pre>
     * 
     * 不同，本方法返回自游戏开始时的tick数量。在时间暂停时，本tick不会变动（可用于职业冷却判定等）。
     * 
     * @return
     */
    public static long getTicksFromGameStart() {
        if (FabricLoader.getInstance().getEnvironmentType().equals(EnvType.CLIENT)) {
            if (SREClient.timeComponent != null)
                return SREClient.getTicksFromGameStart();
        }
        if (SRE.SERVER == null) {
            return 0;
        }
        return SREGameTimeComponent.KEY.get(SRE.SERVER.overworld()).getTicksFromGameStart();
    }
}
