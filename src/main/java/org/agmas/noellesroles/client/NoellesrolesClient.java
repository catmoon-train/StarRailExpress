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

package org.agmas.noellesroles.client;

import com.google.common.collect.Maps;
import com.mojang.blaze3d.platform.InputConstants;
import dev.doctor4t.ratatouille.util.TextUtils;
import io.wifi.ConfigCompact.ui.RoleManageConfigUI;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.SREClientConfig;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.api.data.RoleData;
import io.wifi.starrailexpress.cca.SREGameTimeComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerMoodComponent;
import io.wifi.starrailexpress.client.SREClient;
import io.wifi.starrailexpress.client.StaminaRenderer;
import io.wifi.starrailexpress.client.StatusInit;
import io.wifi.starrailexpress.client.data.ClientRoleRosterCache;
import io.wifi.starrailexpress.client.gui.screen.NewspaperScreen;
import io.wifi.starrailexpress.client.gui.screen.ingame.LimitedInventoryScreen;
import io.wifi.starrailexpress.client.util.ClientScheduler;
import io.wifi.starrailexpress.client.util.ClientSkinCache;
import io.wifi.starrailexpress.client.util.TMMItemTooltips;
import io.wifi.starrailexpress.client.util.TaskInstinctManager;
import io.wifi.starrailexpress.content.entity.PlayerBodyEntity;
import io.wifi.starrailexpress.content.vote.client.ClientVoteCache;
import io.wifi.starrailexpress.content.vote.client.RoleRotationCache;
import io.wifi.starrailexpress.content.vote.client.VolunteerCache;
import io.wifi.starrailexpress.customrole.CustomRoleLoader;
import io.wifi.starrailexpress.event.AllowNameRender;
import io.wifi.starrailexpress.event.OnRoundStartWelcomeTimmer;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.index.TMMItems;
import io.wifi.starrailexpress.index.TMMSounds;
import io.wifi.starrailexpress.network.BreakArmorPayload;
import io.wifi.starrailexpress.network.packet.EnableTaskHighlightPacket;
import io.wifi.starrailexpress.network.packet.ShowCustomNewspaperPacket;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.blockrenderlayer.v1.BlockRenderLayerMap;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.EntityModelLayerRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.LivingEntityFeatureRendererRegistrationCallback;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderers;
import net.minecraft.client.renderer.entity.MinecartRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustColorTransitionOptions;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.agmas.harpymodloader.component.WorldModifierComponent;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.client.blood.BloodMain;
import org.agmas.noellesroles.client.blood.particle.BloodParticle;
import org.agmas.noellesroles.client.commands.SREClientCommand;
import org.agmas.noellesroles.client.event.MutableComponentResult;
import org.agmas.noellesroles.client.event.OnMessageBelowMoneyRenderer;
import org.agmas.noellesroles.client.fx.OdmScoutClientFx;
import org.agmas.noellesroles.client.gunfx.*;
import org.agmas.noellesroles.client.hud.CommonClientHudRenderer;

import org.agmas.noellesroles.client.renderer.BreakingBridgeBlockEntityRenderer;
import org.agmas.noellesroles.client.renderer.SREPlushBlockEntityRenderer;
import org.agmas.noellesroles.client.renderer.VendingMachinesBlockEntityRenderer;
import org.agmas.noellesroles.client.rolescreen.RoleScreenRegister;
import org.agmas.noellesroles.client.screen.*;
import org.agmas.noellesroles.component.DeathPenaltyComponent;
import org.agmas.noellesroles.content.block_entity.LotteryMachineBlockEntity;
import org.agmas.noellesroles.content.block_entity.SupplyCrateBlockEntity;
import org.agmas.noellesroles.content.block_entity.VendingMachinesBlockEntity;
import org.agmas.noellesroles.content.effects.TimeStopEffect;
import org.agmas.noellesroles.content.entity.LockEntity;
import org.agmas.noellesroles.client.intro.IntroMarkup;
import org.agmas.noellesroles.content.entity.SREMinecart;
import org.agmas.noellesroles.content.entity.WheelchairEntityModel;
import org.agmas.noellesroles.content.entity.WheelchairEntityRenderer;
import org.agmas.noellesroles.content.entity.WheelchairFieldItemRenderer;
import org.agmas.noellesroles.content.item.*;
import org.agmas.noellesroles.handler.utils.client.BeeFamilyClientManager;
import org.agmas.noellesroles.role_data.killer.InsaneKillerRoleData;
import org.agmas.noellesroles.init.*;
import org.agmas.noellesroles.packet.*;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.role_data.killer.ManipulatorRoleData;
import org.agmas.noellesroles.role_data.neutral.MonokumaRoleData;
import org.joml.Vector3f;
import org.lwjgl.glfw.GLFW;
import org.slf4j.LoggerFactory;
import pro.fazeclan.river.stupid_express.constants.SEModifiers;

import java.awt.*;
import java.util.*;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.agmas.noellesroles.client.RicesRoleRhapsodyClient.*;
import static org.agmas.noellesroles.content.effects.TimeStopEffect.clientPositions;
import static org.agmas.noellesroles.role_data.killer.InsaneKillerRoleData.isPlayerBodyEntity;
import static org.agmas.noellesroles.role_data.killer.InsaneKillerRoleData.playerBodyEntities;

public class NoellesrolesClient implements ClientModInitializer {
    public static boolean hasInitStatusBar = false;
    public static int insanityTime = 0;
    private static AtomicBoolean hasTimeStop = new AtomicBoolean(false);
    public static KeyMapping roleIntroClientBind = KeyBindingHelper
            .registerKeyBinding(new KeyMapping("key.noellesroles.role_intro",
                    InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_U, "category.starrailexpress.keybinds"));
    public static KeyMapping mapIntroClientBind = KeyBindingHelper
            .registerKeyBinding(new KeyMapping("key.noellesroles.map_intro",
                    InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_COMMA, "category.starrailexpress.keybinds"));
    public static KeyMapping roleGuessNoteClientBind = KeyBindingHelper
            .registerKeyBinding(new KeyMapping("key.noellesroles.guess_role_note",
                    InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_I, "category.starrailexpress.keybinds"));
    public static KeyMapping abilityBind = KeyBindingHelper
            .registerKeyBinding(new KeyMapping("key.noellesroles.ability",
                    InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_G, "category.starrailexpress.keybinds"));
    public static KeyMapping skillWheelBind = KeyBindingHelper
            .registerKeyBinding(new KeyMapping("key.noellesroles.skill_wheel",
                    InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_GRAVE_ACCENT, "category.starrailexpress.keybinds"));

    public static KeyMapping taskInstinctOptionBind = KeyBindingHelper
            .registerKeyBinding(new KeyMapping("key.noellesroles.task_instinct_option",
                    InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_UNKNOWN, "category.starrailexpress.keybinds"));
    public static KeyMapping nextAbilityBind = KeyBindingHelper
            .registerKeyBinding(new KeyMapping("key.noellesroles.next_ability",
                    InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_Y, "category.starrailexpress.keybinds"));
    public static KeyMapping taskInstinctBind = KeyBindingHelper
            .registerKeyBinding(new KeyMapping("key.noellesroles.taskinstinct",
                    InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_B, "category.starrailexpress.keybinds"));
    public static KeyMapping showHelpDisplay = KeyBindingHelper
            .registerKeyBinding(new KeyMapping("key.noellesroles.show_help_display",
                    InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_H, "category.starrailexpress.keybinds"));
    public static KeyMapping foolPrayerBind = KeyBindingHelper
            .registerKeyBinding(new KeyMapping("key.noellesroles.fool_prayer",
                    InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_J, "category.starrailexpress.keybinds"));
    public static boolean isTaskInstinctEnabled = false;
    // 记录被触发启用透视的任务路标位置
    public static Set<BlockPos> enabledTaskMarkerPositions = new HashSet<>();
    /** 右上角信息行是否展开；默认折叠，只显示常驻行，按 H 展开完整信息（物品栏界面不受此状态影响）。 */
    public static boolean isShowHelpDisplay = false;
    private static boolean foolMeetingPauseHandled = false;
    /** 操纵师附身期间，本地相机是否已绑定到被操控目标 */
    public static boolean manipulatorCameraBound = false;
    public static Map<UUID, UUID> SHUFFLED_PLAYER_ENTRIES_CACHE = Maps.newHashMap();
    public static Map<UUID, UUID> JEB_SHUFFLED_PLAYER_ENTRIES_CACHE = Maps.newHashMap();
    public static int jebShuffleTime = 0;
    public static final int JEB_SHUFFLE_INTERVAL_TICKS = 20 * 5;
    public static ArrayList<BroadcastMessageInfo> currentBroadcastMessage = new ArrayList<>();
    public static BloodMain bloodMain = new BloodMain();
    public static Map<UUID, AbstractClientPlayer> lastTimeStopRenderPlayer = new HashMap<>();
    public static long lastClientTickTime = 0;
    public static final long CLIENT_TICK_INTERVAL_MS = 50; // 1000ms / 20 ticks per second = 50ms per tick

    private static void refreshJebShuffledCache(LocalPlayer localPlayer) {
        if (localPlayer == null || localPlayer.level() == null) {
            JEB_SHUFFLED_PLAYER_ENTRIES_CACHE.clear();
            return;
        }

        var worldModifiers = WorldModifierComponent.KEY.get(localPlayer.level());
        if (worldModifiers == null) {
            JEB_SHUFFLED_PLAYER_ENTRIES_CACHE.clear();
            return;
        }

        List<UUID> candidates = new ArrayList<>(ClientSkinCache.PLAYER_ENTRIES_CACHE.keySet());
        if (candidates.isEmpty()) {
            JEB_SHUFFLED_PLAYER_ENTRIES_CACHE.clear();
            return;
        }

        Set<UUID> activeJebPlayers = new HashSet<>();
        for (var player : localPlayer.level().players()) {
            if (!worldModifiers.isModifier(player, SEModifiers.JEB_)) {
                continue;
            }
            UUID playerId = player.getUUID();
            activeJebPlayers.add(playerId);
            UUID target = candidates.get(localPlayer.getRandom().nextInt(candidates.size()));
            JEB_SHUFFLED_PLAYER_ENTRIES_CACHE.put(playerId, target);
        }

        JEB_SHUFFLED_PLAYER_ENTRIES_CACHE.keySet().removeIf(id -> !activeJebPlayers.contains(id));
    }

    /**
     * 1: 食物
     * 2: 水
     * 3: 洗澡
     * 4: 床
     * 5: 跑步机
     * 6: 讲台
     * 7: 门
     * 8: 马桶
     * 9: 椅子（包括马桶）
     * 10: 音符盒
     */
    public static HashMap<BlockPos, Integer> taskBlocks = new HashMap<>();
    public static int scanTaskPointsCountDown = -1;
    public static String myRoomNumber = null;

    // ==================== 客户端状态 ====================
    // 当前选中的目标玩家（用于需要选择目标的技能）
    public static Player targetPlayer;
    public static PlayerBodyEntity targetBody;

    @Override
    public void onInitializeClient() {
        org.agmas.noellesroles.client.dragon.DragonClient.register();
        org.agmas.noellesroles.vehicle.client.VehicleClient.register();
        // 思索扩展：必须在 PondererLib 场景注册之前完成，供职业教程使用自定义步骤
        io.wifi.starrailexpress.client.ponder.PonderSreRegistration.register();
        org.agmas.noellesroles.client.roulette.RouletteClient.register();
        org.agmas.noellesroles.client.RouletteDevilClient.register();
        org.agmas.noellesroles.client.decree.DecreeClient.register();
        // Exposure（拾光定影）相机页面：开局 / 结算与远距离传送时强制关闭相机视角、界面与 GUI
        org.agmas.noellesroles.client.exposure.ExposureCameraCleaner.register();
        org.agmas.noellesroles.client.events.ClientRoleEventHandlers.register();
        org.agmas.noellesroles.game.command_block.SteveMiner.clientTaskBlock =
                pos -> taskBlocks.containsKey(pos) || TaskBlockOverlayRenderer.RoomDoorPositions.contains(pos);
        org.agmas.noellesroles.game.modes.echo.client.EchoInputClient.initialize();
        org.agmas.noellesroles.game.modes.echo.client.EchoEditorClient.initialize();
        org.agmas.noellesroles.game.modes.echo.client.EchoIntroClient.initialize();
        org.agmas.noellesroles.game.modes.biohazard.client.BiohazardClient.initialize();
        org.agmas.noellesroles.game.modes.breach.client.BreachClient.register();
        FakeSteveClient.register();
        PurpleMonsterClient.register();
        ZhangAngelLampClient.register();
        // ClientFakeSteveHuntState.register();
        TimeRewindClientEffect.initialize();
        DynamiclightsEntry.registerClientEvents();
        FlashlightLight.register();
        FlashlightBeamRenderer.register();
        // 注册各职业的背包界面扩展（旧版 ScreenMixin 的替代：SRERole 钩子，客户端注册）
        RoleScreenRegister.register();
        CloneDoctorClient.register();
        IdentityScannerClient.register();
        SackGhostClient.register();
        SackGhostRealmFx.register();
        NoellesrolesClientAmbientSounds.register();
        // 统一时刻音乐播放器（统一管理各时刻的循环 BGM 与优先级）
        org.agmas.noellesroles.client.MomentMusicClient.register();
        // Dream（Dream）：颤抖视角漂移 + 虚拟血量条（准星指向受伤玩家时显示）
        org.agmas.noellesroles.game.roles.killer.dream.client.DreamClientHandler.register();
        org.agmas.noellesroles.client.hud.VirtualHealthHud.register();
        // 破镜重圆：药水驱动的客户端坍缩/还原与坠落方块动画
        MirrorReunionSceneManager.register();
        // 真实梦境：迷糊入梦与客户端沉浸幻境
        org.agmas.noellesroles.client.dream.TrueDreamClient.register();
        // 区域地图物品：客户端扫描 playArea 生成地图纹理 + 手持时 HUD 小地图
        org.agmas.noellesroles.client.map.AreaMapManager.register();
        org.agmas.noellesroles.client.map.AreaMapHud.register();
        // 中控员：激光模块的客户端粒子形状（服务端只发一个自定义形状包）
        org.agmas.noellesroles.client.fx.CentralControlLaserClientFx.register();
        // 激光轰击中心：预警光圈 + 天降激光柱（服务端只发一个自定义形状包）
        org.agmas.noellesroles.client.fx.LaserStrikeClientFx.register();
        // 老鹰：锥形喷火的客户端形状（服务端只发一个自定义形状包）
        org.agmas.noellesroles.client.fx.EagleFlameClientFx.register();
        // 突击兵：钩索绳索的客户端外观（服务端只发一个自定义形状包）
        org.agmas.noellesroles.client.fx.GrappleRopeClientFx.register();
        org.agmas.noellesroles.client.fx.ScattererVoxelClientFx.register();
        org.agmas.noellesroles.client.fx.ScattererControls.register();
        // 中控员：红外线扫描仪让监控画面变亮（覆盖环境亮度，不改 io/wifi 的渲染代码）
        io.wifi.starrailexpress.event.RenderClientLightLevel.EVENT.register((instance, other, partialTick) -> {
            if (!io.wifi.starrailexpress.client.SecurityCameraClientState.isInSecurityMode()) {
                return -1.0F;
            }
            var minecraft = Minecraft.getInstance();
            if (minecraft.level == null) {
                return -1.0F;
            }
            var cameraPos = io.wifi.starrailexpress.client.SecurityCameraClientState.getCurrentCameraPos();
            if (cameraPos == null
                    || !org.agmas.noellesroles.game.roles.innocence.central_control.CentralControlRole
                            .hasNightVision(minecraft.level, cameraPos)) {
                return -1.0F;
            }
            return org.agmas.noellesroles.game.roles.innocence.central_control.CentralControlRole.INFRARED_GAMMA;
        });
        // 阿蒙终幕「阿蒙时刻」：全屏稍偏灰滤镜。
        org.agmas.noellesroles.client.event.CommonHudRenderCallback.EVENT.register((g, dt) -> {
            if (org.agmas.noellesroles.client.ClientAmonState.finaleActive) {
                g.fill(0, 0, g.guiWidth(), g.guiHeight(), 0x33707078);
            }
        });
        org.agmas.noellesroles.client.event.CommonHudRenderCallback.EVENT.register(PriestHeavenClient::renderHud);
        org.agmas.noellesroles.client.event.CommonHudRenderCallback.EVENT.register(HimClientFx::renderHud);
        // 注册游戏结束事件，清除建筑师客户端墙
        {
            NewspaperItem.runner = (stack, hand) -> {
                Minecraft minecraft = Minecraft.getInstance();
                if (!hand.equals(InteractionHand.MAIN_HAND))
                    return false;
                minecraft.setScreen(new NewspaperScreen(stack, hand));
                return true;
            };
        }
        // 信使信封 GUI 回调
        {
            CourierMailItem.openSendScreen = (player, hand) -> {
                Minecraft minecraft = Minecraft.getInstance();
                // 只有信使可以打开送信页面
                if (SREClient.gameComponent != null && minecraft.level != null
                        && !SREClient.gameComponent.isRole(player, ModRoles.COURIER)) {
                    return;
                }
                minecraft.setScreen(new CourierScreen(hand));
            };
            CourierMailItem.openReceiveScreen = (player, hand) -> {
                Minecraft minecraft = Minecraft.getInstance();
                minecraft.setScreen(new CourierMailReceiveScreen(hand));
            };
        }
        io.wifi.starrailexpress.event.client.OnGameFinishedClient.EVENT.register(() -> {
            ClientWallManager.clearAll();
            ClientChefTrayManager.clearAll();
            if (PriestHeavenClient.consumePendingEnding()) {
                PriestHeavenClient.playEnding();
            }
            PriestHeavenClient.reset();
            CommandBlockFinaleClient.clearFromGameFinish();
            // 关闭推理师罗盘界面
            Minecraft minecraft = Minecraft.getInstance();
            if (minecraft.screen instanceof ReasonerCompassScreen) {
                minecraft.screen.onClose();
            }
        });
        // 建筑师客户端墙：断线/退世界时也必须清掉记录。
        // 只挂游戏结束事件不够 —— 墙还在时退出（崩溃、被踢、主动退），activeWalls 会带着旧坐标
        // 活到下一次进服，进新世界后 restoreIfNeeded 又会按旧坐标把砖块画回来。
        ClientPlayConnectionEvents.DISCONNECT.register(
                (handler, client) -> client.execute(ClientWallManager::clearAll));
        // 神父「天堂制造」：退出世界 / 重新进服也要清掉客户端残留（顶视相机、移动锁、滤镜、时钟 HUD）。
        // 只挂游戏结束事件不够：玩家在加速 / 终章阶段退出再进，静态状态会跨存档、跨服务器带到下一局。
        ClientPlayConnectionEvents.DISCONNECT.register(
                (handler, client) -> client.execute(PriestHeavenClient::reset));
        ClientPlayConnectionEvents.JOIN.register(
                (handler, sender, client) -> client.execute(PriestHeavenClient::reset));
        // 注册HUD渲染
        org.agmas.noellesroles.client.RefugeeDesperadoClientFx.register();
        org.agmas.noellesroles.client.LegendRingClientFx.register();
        org.agmas.noellesroles.client.NullRiftClientFx.register();
        org.agmas.noellesroles.client.ReaperScytheClientFx.register();
        org.agmas.noellesroles.client.HamoonClientFx.register();
        org.agmas.noellesroles.client.RoadRollerClient.register();
        // 金属怪：钢卷输入上报、滚动角与第三人称
        org.agmas.noellesroles.client.SteelCoilClientHandler.register();
        org.agmas.noellesroles.client.CommandBlockProgressClient.register();
        org.agmas.noellesroles.client.CommandBlockImpactClient.register();
        org.agmas.noellesroles.client.CommandBlockFinaleClient.register();
        org.agmas.noellesroles.client.hud.roles.PaperDollHud.register();
        org.agmas.noellesroles.client.CommandBlockAmbientSound.register();
        org.agmas.noellesroles.content.item.LetterItem.clientReplacementOpener =
                org.agmas.noellesroles.client.CommandBlockLetter::tryOpen;
        LimitedInventoryScreen.NotAllowItemTakePredicates.add(stack -> stack.is(ModItems.BOMB));

        BlockEntityRenderers.register(
                ModSceneBlocks.BREAKING_BRIDGE_ENTITY,
                BreakingBridgeBlockEntityRenderer::new);
        BlockEntityRenderers.register(
                ModBlocks.VENDING_MACHINES_BLOCK_ENTITY,
                VendingMachinesBlockEntityRenderer::new);
        BlockEntityRenderers.register(SREFumoBlocks.PLUSH_BLOCK_ENTITY, SREPlushBlockEntityRenderer::new);

        // 厨师「客户端」食物盘 / 饮料盘：盘内物品居中渲染，参数与原版食物盘一致
        BlockEntityRenderers.register(
                ModBlocks.CHEF_TRAY_BLOCK_ENTITY,
                org.agmas.noellesroles.client.render.ChefPlateRenderer::new);
        // 列车场景：时刻表 3×2 大板 + 运行中的列车投影
        BlockEntityRenderers.register(ModSceneBlocks.TRAIN_TIMETABLE_ENTITY,
                org.agmas.noellesroles.client.render.TrainTimetableRenderer::new);
        org.agmas.noellesroles.client.render.TrainProjectionRenderer.register();
        // cutout 渲染层：剔除盘体贴图的透明像素（与原版食物盘 / 饮料盘同属 cutout 一致）
        BlockRenderLayerMap.INSTANCE.putBlocks(RenderType.cutout(),
                ModBlocks.CHEF_FOOD_TRAY, ModBlocks.CHEF_DRINK_TRAY);

        BlockRenderLayerMap.INSTANCE.putBlock(ModBlocks.VENDING_MACHINES_BLOCK, RenderType.translucent());
        BlockRenderLayerMap.INSTANCE.putBlock(ModBlocks.LOTTERY_MACHINE_BLOCK, RenderType.translucent());
        // 场景方块：有毒区域 / 迷雾区域 半透明
        BlockRenderLayerMap.INSTANCE.putBlock(
                org.agmas.noellesroles.init.ModSceneBlocks.POISON_ZONE, RenderType.translucent());
        BlockRenderLayerMap.INSTANCE.putBlock(
                org.agmas.noellesroles.init.ModSceneBlocks.FOG_ZONE, RenderType.translucent());
        // 反重力方块：半透明能量场
        BlockRenderLayerMap.INSTANCE.putBlock(
                org.agmas.noellesroles.init.ModSceneBlocks.ANTI_GRAVITY_BLOCK, RenderType.translucent());
        LoopingMirrorClientRenderer.register();
        // 灌木（树叶贴图）使用 cutout 渲染层
        BlockRenderLayerMap.INSTANCE.putBlock(
                org.agmas.noellesroles.init.ModSceneBlocks.BUSH, RenderType.cutoutMipped());
        // 水阀（镶板贴图，透明背景）与圣诞树（3D 模型）使用 cutout 渲染层
        BlockRenderLayerMap.INSTANCE.putBlock(
                org.agmas.noellesroles.init.ModSceneBlocks.WATER_VALVE, RenderType.cutout());
        BlockRenderLayerMap.INSTANCE.putBlock(
                ModBlocks.CHRISTMAS_TREE_LOG, RenderType.cutout());

        // 注册C4背部渲染以及手铐模型渲染
        LivingEntityFeatureRendererRegistrationCallback.EVENT.register(
                (entityType, entityRenderer, registrationHelper, context) -> {
                    if (entityRenderer instanceof net.minecraft.client.renderer.entity.player.PlayerRenderer pr) {
                        registrationHelper.register(new C4BackFeatureRenderer(pr));
                        registrationHelper.register(new HimEyesFeatureRenderer(pr));
                        registrationHelper.register(new HandCuffsFeatureRenderer(pr));
                        registrationHelper.register(new OraGoldArmFeatureRenderer(pr));
                        registrationHelper.register(new SpeakerShoulderFeatureRenderer(pr));
                        registrationHelper.register(
                                new io.wifi.starrailexpress.client.plush.PlushWearableFeatureRenderer(pr));
                        registrationHelper.register(
                                new org.agmas.noellesroles.game.roles.neutral.rival_blades.client.RivalBladeCloakFeatureRenderer(pr));
                    }
                });

        SpeakerItem.openScreenCallback = (stack, hand) -> {
            Minecraft client = Minecraft.getInstance();
            if (client.player == null)
                return;
            client.execute(() -> client.setScreen(new SpeakerScreen()));
        };
        MercenaryContractItem.openGuiRunner = () -> {
            Minecraft client = Minecraft.getInstance();
            if (client.player == null)
                return;
            client.execute(() -> {
                client.setScreen(new MercenaryContractScreen());
            });
        };
        ProblemSetItem.openScreenCallback = () -> {
            Minecraft client = Minecraft.getInstance();
            if (client.player == null)
                return;
            client.execute(() -> {
                client.setScreen(new MathSolverScreen());
            });
        };
        PanItem.openScreenCallback = () -> {
            Minecraft client = Minecraft.getInstance();
            if (client.player == null)
                return;
            client.setScreen(new ChefStartGameScreen());
        };
        org.agmas.noellesroles.content.item.StockItem.openScreenCallback = player -> {
            Minecraft client = Minecraft.getInstance();
            if (client.player == null || player != client.player) {
                return false;
            }
            client.execute(() -> {
                client.setScreen(new org.agmas.noellesroles.client.screen.StockScreen());
                net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking.send(
                        new org.agmas.noellesroles.packet.StockActionC2SPacket((byte) 0, (byte) 0));
            });
            return true;
        };
        // 场景方块客户端屏幕回调（避免服务端加载 Screen 类导致崩溃）
        org.agmas.noellesroles.content.block.scene.ReactorBlock.openReactorScreenCallback = (pos) -> {
            Minecraft mc = Minecraft.getInstance();
            if (mc.level == null)
                return;
            mc.setScreen(new io.wifi.starrailexpress.client.gui.screen.SimpleQuestMinigameScreen(pos,
                    () -> net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking.send(
                            new org.agmas.noellesroles.packet.ReactorMinigameCompleteC2SPacket(pos)),
                    io.wifi.starrailexpress.client.gui.screen.SimpleQuestMinigameScreen.Mode.REACTOR_TEMPERATURE));
        };
        org.agmas.noellesroles.content.block.scene.WaterValveBlock.openWaterValveScreenCallback = (pos) -> {
            Minecraft mc = Minecraft.getInstance();
            if (mc.level == null)
                return;
            mc.setScreen(new io.wifi.starrailexpress.client.gui.screen.SimpleQuestMinigameScreen(pos,
                    () -> net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking.send(
                            new org.agmas.noellesroles.packet.WaterValveMinigameCompleteC2SPacket(pos)),
                    io.wifi.starrailexpress.client.gui.screen.SimpleQuestMinigameScreen.Mode.WATER_VALVE));
        };
        org.agmas.noellesroles.content.block.scene.DebrisPileBlock.openDebrisPileScreenCallback = (pos) -> {
            Minecraft mc = Minecraft.getInstance();
            if (mc.level == null)
                return;
            mc.setScreen(new io.wifi.starrailexpress.client.gui.screen.PhysicalQuestMinigameScreen(pos,
                    () -> net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking.send(
                            new org.agmas.noellesroles.packet.DebrisPileMinigameCompleteC2SPacket(pos)),
                    io.wifi.starrailexpress.client.gui.screen.PhysicalQuestMinigameScreen.Kind.EXTINGUISH));
        };
        org.agmas.noellesroles.content.block.scene.MovingPlatformBlock.openMovingPlatformConfigCallback = (pos) -> {
            Minecraft mc = Minecraft.getInstance();
            if (mc.level == null)
                return;
            if (mc.level.getBlockEntity(
                    pos) instanceof org.agmas.noellesroles.content.block_entity.scene.MovingPlatformBlockEntity mbe) {
                mc.setScreen(new org.agmas.noellesroles.client.screen.MovingPlatformConfigScreen(
                        pos, mbe.getDistance(), mbe.getSpeed(), mbe.getCollisionSize()));
            }
        };
        org.agmas.noellesroles.content.block.scene.HurricaneDeviceBlock.openHurricaneDeviceConfigCallback = (pos) -> {
            Minecraft mc = Minecraft.getInstance();
            if (mc.level == null)
                return;
            if (mc.level.getBlockEntity(
                    pos) instanceof org.agmas.noellesroles.content.block_entity.scene.HurricaneDeviceBlockEntity hbe) {
                mc.setScreen(new org.agmas.noellesroles.client.screen.HurricaneDeviceConfigScreen(pos, hbe.getRadius(),
                        hbe.getHeight(), hbe.isPersistent(), hbe.getSpawnIntervalSeconds(), hbe.getDurationSeconds()));
            }
        };
        org.agmas.noellesroles.content.block.scene.TrashCanBlock.openTrashCanConfigCallback = (pos) -> {
            Minecraft mc = Minecraft.getInstance();
            if (mc.level == null)
                return;
            if (mc.level.getBlockEntity(
                    pos) instanceof org.agmas.noellesroles.content.block_entity.scene.TrashCanBlockEntity trashCan) {
                mc.setScreen(new org.agmas.noellesroles.client.screen.TrashCanConfigScreen(pos,
                        trashCan.isWhitelistEnabled(),
                        trashCan.getWhitelist(), trashCan.isBlacklistEnabled(), trashCan.getBlacklist()));
            }
        };
        // 激光轰击中心：创造模式右键打开配置界面
        org.agmas.noellesroles.content.block.scene.LaserStrikeCenterBlock.openConfigCallback = (pos) -> {
            Minecraft mc = Minecraft.getInstance();
            if (mc.level == null)
                return;
            if (mc.level.getBlockEntity(
                    pos) instanceof org.agmas.noellesroles.content.block_entity.scene.LaserStrikeCenterBlockEntity center) {
                mc.setScreen(new org.agmas.noellesroles.client.screen.LaserStrikeCenterConfigScreen(pos,
                        center.getIntervalSeconds(), center.getRadius(), center.getStrikeCount(),
                        center.isBreakBlocks(), center.getSequence()));
            }
        };
        // 列车出发点：创造模式右键打开模型 / 间隔 / 预览界面
        org.agmas.noellesroles.content.block.scene.TrainDepartureBlock.openConfigCallback = (pos) -> {
            Minecraft mc = Minecraft.getInstance();
            if (mc.level == null) {
                return;
            }
            if (mc.level.getBlockEntity(pos)
                    instanceof org.agmas.noellesroles.content.block_entity.scene.TrainDepartureBlockEntity be) {
                mc.setScreen(new org.agmas.noellesroles.client.screen.TrainDepartureConfigScreen(
                        pos, be.getModelFile(), be.getIntervalSeconds(), be.getDestination() != null,
                        be.isReversed(), be.getSpeedPerSecond()));
            }
        };
        EntityRendererRegistry.register(ModEntities.THREAD_BALL,
                net.minecraft.client.renderer.entity.ThrownItemRenderer::new);
        EntityRendererRegistry.register(ModEntities.MINUTE_NEEDLE,
                net.minecraft.client.renderer.entity.ThrownItemRenderer::new);
        FogGuestClient.register();
        EntityRendererRegistry.register(ModEntities.FOG_GUEST_ZONE,
                org.agmas.noellesroles.client.renderer.FogGuestZoneRenderer::new);
        org.agmas.noellesroles.wheelchair.client.ChairClient.register();
        net.minecraft.client.gui.screens.MenuScreens.register(
                org.agmas.noellesroles.game.roles.innocence.auto_mechanic.WheelchairWarrantyMenu.TYPE,
                org.agmas.noellesroles.client.screen.WheelchairWarrantyScreen::new);
        EntityRendererRegistry.register(ModEntities.MODULAR_CHAIR, ctx -> new WheelchairEntityRenderer(ctx, WheelchairEntityModel.SEAT));
        EntityRendererRegistry.register(ModEntities.CHAIR_MODULE, org.agmas.noellesroles.wheelchair.client.ChairModuleRenderer::new);
        EntityRendererRegistry.register(ModEntities.WHEELCHAIR, WheelchairEntityRenderer::new);
        EntityRendererRegistry.register(ModEntities.COMMAND_BLOCK_CRACK,
                org.agmas.noellesroles.client.renderer.CommandBlockCrackRenderer::new);
        EntityRendererRegistry.register(ModEntities.COMMAND_BLOCK_MARKER,
                org.agmas.noellesroles.client.renderer.CommandBlockMarkerRenderer::new);
        EntityRendererRegistry.register(org.agmas.noellesroles.init.ModEntities.COMMAND_BLOCK_THROWN,
                org.agmas.noellesroles.client.renderer.CommandBlockThrownRenderer::new);
        EntityRendererRegistry.register(ModEntities.MUSHROOM_ESSENCE,
                net.minecraft.client.renderer.entity.ThrownItemRenderer::new);
        // 康复试剂投掷物（护士体系）：与蘑菇素同样使用投掷物品渲染器
        EntityRendererRegistry.register(ModEntities.RECOVERY_REAGENT,
                net.minecraft.client.renderer.entity.ThrownItemRenderer::new);
        EntityRendererRegistry.register(ModEntities.MINECART,
                (c) -> new MinecartRenderer<SREMinecart>(c, ModelLayers.MINECART));
        EntityRendererRegistry.register(ModEntities.WHEELCHAIR_FIELD_ITEM, WheelchairFieldItemRenderer::new);
        EntityRendererRegistry.register(ModEntities.ROLLING_STONE,
                org.agmas.noellesroles.client.render.RollingStoneRenderer::new);
        EntityRendererRegistry.register(ModEntities.STEEL_COIL,
                org.agmas.noellesroles.client.render.SteelCoilRenderer::new);
        EntityRendererRegistry.register(ModEntities.ROLLING_LOG,
                org.agmas.noellesroles.client.render.RollingLogRenderer::new);
        EntityRendererRegistry.register(ModEntities.SNOWBALL_ROLL,
                org.agmas.noellesroles.client.render.SnowballRollRenderer::new);
        EntityRendererRegistry.register(ModEntities.PIGEON,
                org.agmas.noellesroles.client.render.PigeonRenderer::new);
        EntityRendererRegistry.register(ModEntities.MECHANICAL_BIRD,
                org.agmas.noellesroles.client.render.MechanicalBirdRenderer::new);
        EntityRendererRegistry.register(ModEntities.LARGE_OIL_CAN,
                context -> new net.minecraft.client.renderer.entity.ThrownItemRenderer<>(context, 1.5F, false));
        EntityRendererRegistry.register(ModEntities.MOVING_PLATFORM,
                org.agmas.noellesroles.client.render.MovingPlatformRenderer::new);
        EntityRendererRegistry.register(ModEntities.HURRICANE,
                org.agmas.noellesroles.client.render.EmptyEntityRenderer::new);
        EntityRendererRegistry.register(ModEntities.MUMMY,
                net.minecraft.client.renderer.entity.HuskRenderer::new);
        EntityRendererRegistry.register(ModEntities.UNDEAD,
                org.agmas.noellesroles.client.renderer.UndeadEntityRenderer::new);
        EntityRendererRegistry.register(ModEntities.ERROR_ANGLER,
                org.agmas.noellesroles.client.renderer.ErrorAnglerEntityRenderer::new);
        EntityRendererRegistry.register(ModEntities.ANGLER_ROD_MOUNT,
                org.agmas.noellesroles.client.renderer.AnglerRodMountRenderer::new);
        EntityRendererRegistry.register(ModEntities.MORPHLING_KNIFE_DUMMY,
                org.agmas.noellesroles.client.renderer.MorphlingKnifeDummyRenderer::new);
        EntityRendererRegistry.register(ModEntities.YOULU_ANCHOR,
                org.agmas.noellesroles.client.renderer.YouluAnchorRenderer::new);
        EntityRendererRegistry.register(ModEntities.YOULU_SMOKE_BALL,
                org.agmas.noellesroles.client.renderer.YouluSmokeBallRenderer::new);
        // 烟雾波：小型球烟（60% 大小）、穿墙推进 30 格后消散
        EntityRendererRegistry.register(ModEntities.YOULU_SMOKE_WAVE,
                org.agmas.noellesroles.client.renderer.YouluSmokeWaveRenderer::new);
        EntityRendererRegistry.register(ModEntities.DOOMED_SINNER_BODY,
                context -> new io.wifi.starrailexpress.client.render.entity.PlayerBodyEntityRenderer<>(context, false));
        EntityRendererRegistry.register(ModEntities.SALTED_FISH_BODY,
                context -> new io.wifi.starrailexpress.client.render.entity.PlayerBodyEntityRenderer<>(context, false));
        EntityRendererRegistry.register(ModEntities.RAINBOW_HORSE,
                org.agmas.noellesroles.client.renderer.RainbowHorseRenderer::new);
        EntityRendererRegistry.register(ModEntities.CANYUESA_HORSE,
                org.agmas.noellesroles.client.renderer.CanyuesaHorseRenderer::new);
        EntityRendererRegistry.register(ModEntities.SUPER_PIG_HORSE,
                org.agmas.noellesroles.client.renderer.SuperPigHorseRenderer::new);
        EntityRendererRegistry.register(ModEntities.STAR,
                org.agmas.noellesroles.client.renderer.StarProjectileRenderer::new);
        EntityRendererRegistry.register(ModEntities.NIAOSHOU_SHOU_MISSILE,
                org.agmas.noellesroles.vehicle.client.TankShellRenderer::new);
        org.agmas.noellesroles.client.renderer.LauncherAnimation.register();
        EntityRendererRegistry.register(ModEntities.PORTABLE_CAMERA,
                org.agmas.noellesroles.client.renderer.PortableCameraRenderer::new);

        EntityModelLayerRegistry.registerModelLayer(WheelchairEntityModel.SEAT, WheelchairEntityModel::seatLayer);
        EntityModelLayerRegistry.registerModelLayer(WheelchairEntityModel.LAYER_LOCATION,
                WheelchairEntityModel::createBodyLayer);
        AllowNameRender.EVENT.register((target) -> {
            SREGameWorldComponent gameWorldComponent = (SREGameWorldComponent) SREGameWorldComponent.KEY
                    .get(target.level());
            if (gameWorldComponent.isRole(target,
                    ModRoles.INSANE_KILLER)) {
                var insaneComponent = RoleData.getNullable(InsaneKillerRoleData.class, target);
                if (insaneComponent != null) {
                    if (insaneComponent.isActive || insaneComponent.inNearDeath()) {
                        // 伪装期间名字照旧隐藏；但旁观/创造模式看穿伪装，按正常玩家显示
                        return SREClient.isPlayerSpectatingOrCreative();
                    }
                }

            }
            return true;
        });
        ClientEmbalmerState.register();
        ClientEmbalmerPaletteState.register();
        ClientSkincrawlerState.register();
        SaltedFishClientHandle.register();
        NatureSpiritClientHandle.register();
        TomatoHeadClientHandle.register();
        DeathReactionClientHandle.register();
        PhantomSpiritClientHandle.register();
        ChinoHeadRideClientHandle.register();
        TwoDimensionalCameraClientHandle.register();
        PointerClientHandle.register();
        HakoniwaVisionClientHandle.register();
        IlliterateTextClientHandle.register();
        BlindnessVisionClientHandle.register();
        DeafnessClientHandle.register();
        HandTremorClientHandle.register();
        CognitiveBiasClientHandle.register();
        MuffledHearingClientHandle.register();
        org.agmas.noellesroles.client.ClientAmonState.register();
        ScoutClimbClient.register();
        FatFishSkinHandler.register();
        HimSkinHandler.register();
        org.agmas.noellesroles.client.motion.PlayerMotion.register();
        org.agmas.noellesroles.client.emote.EmoteClient.register();
        HimClientFx.register();
        HimItemRenderers.register();
        Error404Client.register();
        DreadlordSkinHandler.register();
        DreadlordDreadClient.register();
        DreadlordClientFx.register();
        OdmScoutClientFx.register();
        org.agmas.noellesroles.game.halloween.HalloweenClient.register();
        org.agmas.noellesroles.game.christmas.ChristmasClient.register();
        org.agmas.noellesroles.client.chalk.ChalkClientManager.register();
        org.agmas.noellesroles.client.chalk.ChalkMarkWorldRenderer.register();
        org.agmas.noellesroles.client.chalk.ChalkMarkAimHud.register();
        org.agmas.noellesroles.client.hud.HeldItemInspectionHud.register();
        CommonClientHudRenderer.registerRenderersEvent();
        WorldRenderEvents.AFTER_TRANSLUCENT.register((renderContext) -> {
            TaskBlockOverlayRenderer.render(renderContext);
            TwoDimensionalTaskArrowRenderer.render(renderContext);
            PointerGuidanceRenderer.render(renderContext);
            GunTracerRenderer.render(renderContext);
            StalkerDashTrailRenderer.render(renderContext);
            StalkerPierceFxRenderer.render(renderContext);
            DreadlordClientFx.renderSouls(renderContext);
            DreadlordClientFx.renderFloats(renderContext);
            OdmScoutClientFx.renderWorld(renderContext);
            HimClientFx.renderWorld(renderContext);
            DirectorClientScreens.renderWorld(renderContext);
            // 确定性地绘制所有透视线条（相机矩阵仍有效、地形已完成）
            TaskBlockOverlayRenderer.flushLines();
        });
        RoleInstinctRegister.registerInstinctEvents();
        GhostEyeFog.register();
        DistantInstinctClient.register();
        org.agmas.noellesroles.game.instinct.ExtendedSightClient.register();
        BeeFamilyClientManager.registerEvents();
        // 怨灵：接收附身状态同步，供屏幕中央下方 HUD 提示使用
        org.agmas.noellesroles.game.modifier.vengeful_spirit.client.VengefulSpiritClientState.register();

        ClientPlayNetworking.registerGlobalReceiver(org.agmas.noellesroles.packet.DirectorScreensSyncS2CPacket.ID,
                (payload, context) -> context.client().execute(() -> DirectorClientScreens.update(payload)));

        // 记者终端：接收摄像头盔佩戴者的第一人称视角 + 「是否被观察」通知
        ClientPlayNetworking.registerGlobalReceiver(
                org.agmas.noellesroles.packet.CameraHelmetLookS2CPacket.ID,
                (payload, context) -> context.client().execute(() ->
                        io.wifi.starrailexpress.client.ReporterTerminalClient.applyLook(
                                payload.wearerId(), payload.yaw(), payload.pitch())));
        ClientPlayNetworking.registerGlobalReceiver(
                org.agmas.noellesroles.packet.CameraHelmetWatchedS2CPacket.ID,
                (payload, context) -> context.client().execute(() ->
                        io.wifi.starrailexpress.client.CameraHelmetLookReporter.setWatched(payload.watched())));
        io.wifi.starrailexpress.client.CameraHelmetLookReporter.register();

        ClientPlayNetworking.registerGlobalReceiver(org.agmas.noellesroles.packet.SpeakerS2CPacket.ID,
                (payload, context) -> context.client().execute(() ->
                        org.agmas.noellesroles.client.sound.SpeakerClientSounds
                                .apply(payload.playerId(), payload.trackId(), payload.playing(), payload.volume())));
        // 列车场景 S2C：投影发车/到站、模型数据、框选边框、模型列表
        ClientPlayNetworking.registerGlobalReceiver(org.agmas.noellesroles.packet.TrainPackets.SpawnS2C.TYPE,
                (payload, context) -> context.client().execute(() ->
                        org.agmas.noellesroles.client.render.TrainProjectionRenderer.onSpawn(payload)));
        ClientPlayNetworking.registerGlobalReceiver(org.agmas.noellesroles.packet.TrainPackets.DespawnS2C.TYPE,
                (payload, context) -> context.client().execute(() ->
                        org.agmas.noellesroles.client.render.TrainProjectionRenderer.onDespawn(payload)));
        ClientPlayNetworking.registerGlobalReceiver(org.agmas.noellesroles.packet.TrainPackets.ModelDataS2C.TYPE,
                (payload, context) -> org.agmas.noellesroles.client.render.TrainProjectionRenderer
                        .onModelData(payload));
        ClientPlayNetworking.registerGlobalReceiver(org.agmas.noellesroles.packet.TrainPackets.SelectionS2C.TYPE,
                (payload, context) -> context.client().execute(() ->
                        org.agmas.noellesroles.client.render.TrainProjectionRenderer.onSelection(payload)));
        ClientPlayNetworking.registerGlobalReceiver(org.agmas.noellesroles.packet.TrainPackets.FileListS2C.TYPE,
                (payload, context) -> context.client().execute(() ->
                        org.agmas.noellesroles.client.screen.TrainDepartureConfigScreen
                                .applyFileList(payload.pos(), payload.files())));
        ClientPlayNetworking.registerGlobalReceiver(
                org.agmas.noellesroles.packet.RemoteControlHostSyncS2CPacket.ID,
                (payload, context) -> context.client().execute(() ->
                        pro.fazeclan.river.stupid_express.client.modifier.split_personality.SplitPersonalityControlClient
                                .applyHostMovementSync(payload)));
        ClientPlayNetworking.registerGlobalReceiver(org.agmas.noellesroles.packet.PostmanDeliveryStateS2CPacket.ID,
                (payload, context) -> context.client().execute(() ->
                        org.agmas.noellesroles.role_data.innocence.AyayayaRoleData.applyClientState(payload)));
        // 反重力方块状态同步（S2C）：维护客户端反重力集合，供本地物理预测 / 模型倒立 / 相机翻转读取
        ClientPlayNetworking.registerGlobalReceiver(GravityFlipS2CPacket.ID,
                (payload, context) -> context.client().execute(() ->
                        org.agmas.noellesroles.content.effects.GravityFlipManager
                                .setClientFlipped(payload.playerId(), payload.flipped())));
        ClientPlayNetworking.registerGlobalReceiver(RefreshDimensionsS2CPacket.ID, (payload, context) -> {
            ClientScheduler.schedule(() -> {
                if (context.client().player != null) {
                    context.client().player.refreshDimensions();
                }
            }, 10);
        });
        ClientPlayNetworking.registerGlobalReceiver(OpenScreenPayload.ID, (payload, context) -> {
            ClientOpenScreenManager.openScreen(payload, context);
        });
        ClientPlayNetworking.registerGlobalReceiver(org.agmas.noellesroles.packet.PriestHeavenStateS2CPacket.ID,
                (payload, context) -> context.client().execute(() -> PriestHeavenClient.apply(payload)));
        org.agmas.noellesroles.game.roles.neutral.rival_blades.client.RivalBladesClient.register();
        org.agmas.noellesroles.client.motion.fx.WorldFx.register();
        org.agmas.noellesroles.game.roles.shinjuku.client.ShinjukuClient.register();
        ClientPlayNetworking.registerGlobalReceiver(LoanContractOpenS2CPacket.ID, (payload, context) ->
                context.client().execute(() -> context.client().setScreen(new LoanContractScreen(payload))));
        ClientPlayNetworking.registerGlobalReceiver(InsuranceOpenS2CPacket.ID, (payload, context) ->
                context.client().execute(() -> context.client().setScreen(new InsuranceScreen(payload.hand()))));
        ClientPlayNetworking.registerGlobalReceiver(ReasonerOpenScreenS2CPacket.ID, (payload, context) -> {
            context.client().execute(() -> context.client().setScreen(new ReasonerCompassScreen(payload)));
        });
        ClientPlayNetworking.registerGlobalReceiver(org.agmas.noellesroles.packet.ChalkMarkSyncS2CPacket.ID,
                (payload, context) -> context.client().execute(() ->
                        org.agmas.noellesroles.client.chalk.ChalkClientManager.handleSync(payload)));

        ClientPlayNetworking.registerGlobalReceiver(DoomedSinnerFateRevealS2CPacket.ID, (payload, context) -> {
            context.client().execute(() -> context.client()
                    .setScreen(new DoomedSinnerFateScreen(payload)));
        });
        ClientPlayNetworking.registerGlobalReceiver(OpenWeightliftingMinigameS2CPacket.ID, (payload, context) -> {
            context.client().execute(() -> context.client()
                    .setScreen(new org.agmas.noellesroles.client.screen.WeightliftingMinigameScreen(
                            payload.benchPos(), payload.hasExerciseTask())));
        });
        ClientPlayNetworking.registerGlobalReceiver(WeightliftingPoseS2CPacket.ID, (payload, context) -> {
            context.client().execute(() -> {
                org.agmas.noellesroles.game.minigame.weightlifting.WeightliftingMinigameSessions
                        .setClientLying(payload.playerId(), payload.lying());
                if (context.client().level != null) {
                    var target = context.client().level.getPlayerByUUID(payload.playerId());
                    if (target != null) {
                        target.setPose(payload.lying()
                                ? net.minecraft.world.entity.Pose.SLEEPING
                                : net.minecraft.world.entity.Pose.STANDING);
                        target.refreshDimensions();
                    }
                }
            });
        });

        ClientPlayNetworking.registerGlobalReceiver(ShowCustomNewspaperPacket.ID, (payload, context) -> {
            context.client().setScreen(new NewspaperScreen(payload.pages(),
                    (payload.title().orElse(Component.literal(""))), (payload.author().orElse(Component.literal("")))));
        });
        ClientPlayNetworking.registerGlobalReceiver(CreateClientSmokeAreaPacket.ID, (payload, context) -> {
            ClientSmokeAreaManager.createSmokeArea(context.client().level, payload.position(), payload.radius(),
                    payload.durationTicks());
        });
        // 枪械射击轨迹
        ClientPlayNetworking.registerGlobalReceiver(
                GunTracerS2CPacket.ID, (payload, context) -> context.client()
                        .execute(() -> GunTracerRenderer.onPacket(payload)));
        ClientPlayNetworking.registerGlobalReceiver(
                StalkerDashTrailS2CPacket.ID, (payload, context) -> context.client()
                        .execute(() -> StalkerDashTrailRenderer.onPacket(payload)));
        ClientPlayNetworking.registerGlobalReceiver(
                StalkerPierceFxS2CPacket.ID, (payload, context) -> context.client()
                        .execute(() -> StalkerPierceFxRenderer.onPacket(payload)));

        // 建筑师墙数据S2C包
        ClientPlayNetworking.registerGlobalReceiver(org.agmas.noellesroles.packet.BuilderWallS2CPacket.ID,
                (payload, context) -> {
                    ClientWallManager.createWall(payload.wallId(), payload.brickPositions(), payload.cobwebPositions(),
                            payload.durationTicks());
                });
        ClientPlayNetworking.registerGlobalReceiver(org.agmas.noellesroles.packet.BuilderRemoveWallS2CPacket.ID,
                (payload, context) -> {
                    ClientWallManager.removeWall(payload.wallId());
                });
        // 厨师「客户端」食物盘 / 饮料盘
        ClientPlayNetworking.registerGlobalReceiver(org.agmas.noellesroles.packet.ChefTrayS2CPacket.ID,
                (payload, context) -> ClientChefTrayManager.handle(payload));
        ClientPlayNetworking.registerGlobalReceiver(CreateCreeperBombAreaPacket.ID, (payload, context) -> {
            final var p = context.player();
            final var level = context.client().level;
            Vec3 pos = payload.position();
            double dist = p.distanceToSqr(pos);
            if (dist > 4096)
                return; // 64格距离限制

            for (int i = 0; i < 300; i++) {
                // 随机偏移位置
                double offsetX = (level.random.nextDouble() - 0.5) * 2;
                double offsetY = level.random.nextDouble() * 2;
                double offsetZ = (level.random.nextDouble() - 0.5) * 2;
                double x = pos.x + offsetX;
                double y = pos.y + offsetY;
                double z = pos.z + offsetZ;

                // 随机速度
                double speed = 0.3;
                double vx = (level.random.nextDouble() - 0.5) * speed;
                double vy = level.random.nextDouble() * speed;
                double vz = (level.random.nextDouble() - 0.5) * speed;

                float startHue = level.random.nextFloat(); // 0-1
                float endHue = (startHue + 0.3f) % 1.0f;
                java.awt.Color startRgb = new java.awt.Color(java.awt.Color.HSBtoRGB(startHue, 1.0f, 1.0f));
                java.awt.Color endRgb = new java.awt.Color(java.awt.Color.HSBtoRGB(endHue, 1.0f, 1.0f));

                Vector3f startColor = new Vector3f(
                        (startRgb.getRed() * 1f) / 255.0f,
                        (startRgb.getGreen() * 1f) / 255.0f,
                        (startRgb.getBlue() * 1f) / 255.0f);
                Vector3f endColor = new Vector3f(
                        (endRgb.getRed() * 1f) / 255.0f,
                        (endRgb.getGreen() * 1f) / 255.0f,
                        (endRgb.getBlue() * 1f) / 255.0f);
                // 创建并添加粒子
                level.addParticle(
                        new DustColorTransitionOptions(startColor, endColor, 1.0f),
                        true, x, y, z, vx, vy, vz);
            }
        });
        ClientPlayNetworking.registerGlobalReceiver(
                org.agmas.noellesroles.game.roles.innocence.fool.FoolOpenTarotVoteS2CPacket.ID,
                (payload, context) -> {
                    final var client = context.client();
                    client.execute(() -> {
                        if (client.player == null) {
                            return;
                        }
                        client.setScreen(new org.agmas.noellesroles.client.screen.FoolTarotVoteScreen(
                                payload.candidates(), payload.durationSeconds()));
                    });
                });
        ClientPlayNetworking.registerGlobalReceiver(MediumSeanceOpenS2CPacket.ID, (payload, context) -> {
            context.client().execute(() -> context.client().setScreen(
                    new MediumAnswerScreen(payload.mediumName(), payload.sessionEndTick())));
        });
        ClientPlayNetworking.registerGlobalReceiver(MediumSeanceCloseS2CPacket.ID, (payload, context) -> {
            context.client().execute(() -> {
                if (context.client().screen instanceof MediumAnswerScreen) {
                    context.client().setScreen(null);
                }
            });
        });
        ClientTickEvents.END_WORLD_TICK.register((level) -> {
            if (level == null)
                return;

            // 建筑师墙的生命周期只跟客户端世界走：gameComponent 还没同步 / 已清空时也要照常到期，
            // 否则倒计时会被整段跳过，墙会一直挂在画面上清不掉。
            ClientWallManager.tick();

            if (SREClient.gameComponent == null)
                return;
            ClientSmokeAreaManager.tick();
            ClientChefTrayManager.tick();
        });
        // 幽露自由摄像机：每 tick 推进（相机移动/位置上报/ESC 取消/球烟内缓存）
        ClientTickEvents.END_CLIENT_TICK.register(YouluFreeCamClient::tick);
        // 灵界行者：灵魂离体期间关闭本地玩家碰撞（穿墙）
        ClientTickEvents.END_CLIENT_TICK.register(SpiritWalkerClient::tick);
        // 幽露自由摄像机进入/退出
        ClientPlayNetworking.registerGlobalReceiver(
                org.agmas.noellesroles.packet.YouluFreeCamS2CPacket.ID,
                (payload, context) -> context.client().execute(() -> {
                    if (payload.active()) {
                        YouluFreeCamClient.enter(context.client());
                    } else {
                        YouluFreeCamClient.exit();
                    }
                }));
        ClientPlayNetworking.registerGlobalReceiver(ConductorDoorListS2CPacket.ID, (payload, context) -> {
            var client = context.client();
            client.execute(() -> client.setScreen(new ConductorDoorSelectScreen(payload.doors())));
        });
        ClientPlayNetworking.registerGlobalReceiver(
                org.agmas.noellesroles.packet.ReturnVigilanteRoomListS2CPacket.ID, (payload, context) -> {
                    var client = context.client();
                    client.execute(() -> client.setScreen(
                            new org.agmas.noellesroles.client.screen.ReturnVigilanteRebirthScreen(payload.rooms())));
                });
        ClientPlayNetworking.registerGlobalReceiver(
                org.agmas.noellesroles.packet.ReturnVigilantePlayerListS2CPacket.ID, (payload, context) -> {
                    var client = context.client();
                    client.execute(() -> client.setScreen(
                            new org.agmas.noellesroles.client.screen.ReturnVigilantePossessScreen(payload.targets())));
                });
        ClientPlayNetworking.registerGlobalReceiver(ProblemScreenOpenC2SPacket.ID, (payload, context) -> {
            var client = context.client();
            client.execute(() -> {
                // 强制关闭当前打开的页面（如监控页面），再打开做题页面
                if (client.screen != null && !(client.screen instanceof MathSolverScreen)) {
                    client.screen.onClose();
                }
                client.setScreen(new MathSolverScreen(payload.forced(), payload.maxTrial()));
            });
        });
        ClientPlayNetworking.registerGlobalReceiver(ScanAllTaskPointsPayload.ID, (payload, context) -> {
            context.client().execute(() -> {
            Noellesroles.LOGGER.info("Recieved Tasks Points!");
            NoellesrolesClient.taskBlocks.clear();
            var tempArr = payload.taskBlocks();
            TaskBlockOverlayRenderer.RoomDoorPositions.clear();
            for (var set : tempArr.entrySet()) {
                if (set.getValue() == 7) {
                    TaskBlockOverlayRenderer.RoomDoorPositions.add(set.getKey());
                } else {
                    NoellesrolesClient.taskBlocks.put(set.getKey(), set.getValue());
                }
            }
            });
        });
        ClientPlayNetworking.registerGlobalReceiver(EnableTaskHighlightPacket.ID, (payload, context) -> {
            final var client = context.client();
            client.execute(() -> {
                if (payload.enable()) {
                    // 启用任务透视功能
                    if (!NoellesrolesClient.isTaskInstinctEnabled) {
                        NoellesrolesClient.isTaskInstinctEnabled = true;
                        if (client.player != null) {
                            client.player.displayClientMessage(
                                    net.minecraft.network.chat.Component
                                            .translatable("message.tip.taskpoint_instinct_enable")
                                            .withStyle(net.minecraft.ChatFormatting.GREEN),
                                    true);
                        }
                    }
                }
            });
        });
        ClientPlayNetworking.registerGlobalReceiver(BroadcastMessageS2CPacket.ID, (payload, context) -> {
            final var client = context.client();
            client.execute(() -> {
                if (client.player != null) {
                    // if (!isPlayerInAdventureMode(client.player))
                    // return;
                    showBroadcastMessage(payload.content(), payload.durationTicks());
                }
            });
        });
        ClientPlayNetworking.registerGlobalReceiver(VendingBuyMessageCallBackS2CPacket.ID, (payload, context) -> {
            final var client = context.client();
            client.execute(() -> {
                if (client.player != null) {
                    if (client.screen instanceof VendingMachinesGui vendingMachinesGui) {
                        vendingMachinesGui.addPurchaseMessage(payload.componentKey());
                    }
                }
            });
        });
        ClientPlayNetworking.registerGlobalReceiver(OpenIntroPayload.ID, (payload, context) -> {
            final var client = context.client();
            client.execute(() -> {
                if (client.player != null) {
                    boolean isIntroItem = client.player.getMainHandItem().getItem() == ModItems.LETTER_ITEM;
                    if (isIntroItem && SREClient.gameComponent != null) {
                        SRERole role = SREClient.gameComponent.getRole(client.player);
                        if (role != null) {
                            client.setScreen(new RoleIntroduceScreen(client.player, role));
                        } else {
                            client.setScreen(new RoleIntroduceScreen(client.player));
                        }
                    } else {
                        client.setScreen(new RoleIntroduceScreen(client.player));
                    }
                }
            });
        });
        ClientPlayNetworking.registerGlobalReceiver(io.wifi.starrailexpress.network.MapIntroSyncPayload.ID,
                (payload, context) -> context.client().execute(() -> {
                    var view = io.wifi.starrailexpress.client.gui.screen.mapui.MapIntroClientCache.accept(payload);
                    if (context
                            .client().screen instanceof io.wifi.starrailexpress.client.gui.screen.MapIntroduceScreen screen) {
                        screen.updateFromPacket(view);
                    } else if (context
                            .client().screen instanceof io.wifi.starrailexpress.client.gui.screen.maprotation.MapRotationScreen rotationScreen) {
                        // 地图轮换界面复用同一份地图介绍数据（Fabric 每个包 ID 只允许一个全局接收器）
                        rotationScreen.updateFromPacket(view);
                    } else if (context
                            .client().screen instanceof io.wifi.starrailexpress.client.gui.screen.MapVoteScreen voteScreen) {
                        voteScreen.updateIntroFromPacket(view);
                    } else if (context
                            .client().screen instanceof io.wifi.starrailexpress.client.gui.screen.map_dev.MapBuildHelperScreen helperScreen) {
                        helperScreen.onMapListUpdated();
                    }
                }));
        ClientPlayNetworking.registerGlobalReceiver(io.wifi.starrailexpress.network.NianRotationPayload.Sync.ID,
                (payload, context) -> context.client().execute(() -> {
                    if (context.client().screen instanceof io.wifi.starrailexpress.client.gui.screen.maprotation.MapRotationScreen screen) {
                        screen.applyNianRotation(payload.allowed());
                    }
                }));
        ClientPlayNetworking.registerGlobalReceiver(io.wifi.starrailexpress.network.MapRotationSyncPayload.ID,
                (payload, context) -> context.client().execute(() -> {
                    if (context
                            .client().screen instanceof io.wifi.starrailexpress.client.gui.screen.maprotation.MapRotationScreen rotationScreen) {
                        rotationScreen.applyRotationSync(payload);
                    }
                }));

        ClientPlayNetworking.registerGlobalReceiver(BreakArmorPayload.ID, (payload, context) -> {
            final var client = context.client();
            client.execute(() -> {
                if (client.player != null && client.level != null) {
                    // 屏幕效果
                    StaminaRenderer.triggerScreenEdgeEffect(Color.ORANGE.getRGB());

                    // 播放护盾破碎声音
                    client.player.displayClientMessage(
                            Component.translatable("message.bartender.armor_broke").withStyle(ChatFormatting.RED),
                            true);
                    client.level.playLocalSound(
                            payload.x(),
                            payload.y(),
                            payload.z(),
                            TMMSounds.ITEM_PSYCHO_ARMOUR,
                            SoundSource.MASTER,
                            1.0F,
                            1.0F,
                            false);
                    // // 处理准星效果
                    // CrosshairAddons.getStateManager().handleBreakPacket(payload.x(), payload.y(),
                    // payload.z());
                }
            });
        });
        ClientPlayNetworking.registerGlobalReceiver(PlayerResetS2CPacket.ID, (payload, context) -> {
            final var client = context.client();
            MirrorReunionSceneManager.INSTANCE.clearHideState();
            org.agmas.noellesroles.client.dream.TrueDreamClient.forceReset();
            client.player.getActiveEffects().clear();
            client.execute(() -> {
                MirrorReunionSceneManager.INSTANCE.abortForTransfer();
                if (client.player != null) {
                    // client.player.sendSystemMessage(Component.translatable("screen.noellesroles.guess_role.reset")
                    // .withColor(Color.ORANGE.getRGB()));
                    GuessRoleScreen.clearData();
                    org.agmas.noellesroles.client.sound.SpeakerClientSounds.clear();
                    client.player.containerMenu.setCarried(ItemStack.EMPTY);
                    // 清除窃皮者皮肤映射，确保游戏结束时皮肤能正确还原
                    ClientSkincrawlerState.clearAll();
                    // 清除阿蒙伪装与终幕表现状态
                    org.agmas.noellesroles.client.ClientAmonState.clearAll();
                }
            });
        });
        ClientPlayNetworking.registerGlobalReceiver(BloodConfigS2CPacket.ID, (payload, context) -> {
            bloodMain.enabled = payload.enabled();
            LoggerFactory.getLogger(this.getClass())
                    .info("Blood Particle status: " + (bloodMain.enabled ? "Enabled" : "Disabled"));
        });
        ClientPlayNetworking.registerGlobalReceiver(ClearBloodParticlesS2CPacket.ID, (payload, context) -> {
            context.client().execute(
                    () -> BloodParticle.clearParticlesInRange(payload.x(), payload.y(), payload.z(), payload.range()));
        });
        ClientPlayNetworking.registerGlobalReceiver(NameTagSyncPayload.ID, (payload, context) -> {
            ClientSkinCache.displayTags.clear();
            ClientSkinCache.displayTags.putAll(payload.nametags());
        });
        ClientPlayNetworking.registerGlobalReceiver(MapStatusBarSyncS2CPacket.ID, (payload, context) -> {
            context.client().execute(() -> org.agmas.noellesroles.client.hud.MapStatusBarClientState
                    .set(payload.barType(), payload.value(), payload.maxValue()));
        });
        ClientPlayNetworking.registerGlobalReceiver(OpenLockGuiS2CPacket.ID, (payload, context) -> {
            final var client = context.client();
            client.execute(() -> {
                if (client.player != null) {
                    if (!isPlayerInAdventureMode(client.player))
                        return;
                    BlockPos pos = payload.pos();
                    int x = pos.getX();
                    int lockLength = payload.lockLength();
                    int y = pos.getY();
                    int z = pos.getZ();
                    UUID entityId = payload.lockId();
                    AABB areas = new AABB(
                            x - 5, y - 5, z - 5,
                            x + 5, y + 5, z + 5);
                    var entities = Minecraft.getInstance().level.getEntities(client.player, areas, (entity) -> {
                        if (entity instanceof LockEntity) {
                            return true;
                        }
                        return false;
                    });
                    Entity lockEntity = null;
                    for (var entity : entities) {
                        if (entity.getUUID().equals(entityId)) {
                            lockEntity = entity;
                        }
                    }
                    if (lockEntity != null && lockEntity instanceof LockEntity lock) {
                        lock.setLength(lockLength);
                        Minecraft.getInstance()
                                .setScreen(new LockGameScreen(pos, lock));
                    }

                }
            });
        });
        ClientPlayNetworking.registerGlobalReceiver(OpenKeyForgeGuiS2CPacket.ID, (payload, context) -> {
            final var client = context.client();
            client.execute(() -> {
                if (client.player != null) {
                    if (!isPlayerInAdventureMode(client.player))
                        return;
                    client.setScreen(new KeyForgeGameScreen(payload.inspirationPoints()));
                }
            });
        });

        OnRoundStartWelcomeTimmer.EVENT.register((player, timer) -> {
            if (timer == 1) {
                if (SREClientConfig.HANDLER.instance().welcome_voice) {
                    player.level().playLocalSound(player, NRSounds.HARPY_WELCOME, SoundSource.AMBIENT, 1f, 1f);
                }
            }
        });
        ClientPlayNetworking.registerGlobalReceiver(OpenVendingMachinesScreenS2CPacket.ID, (payload, context) -> {
            context.client().execute(() -> {
                BlockEntity blockEntity = context.client().level.getBlockEntity(payload.blockPos());
                if (blockEntity instanceof VendingMachinesBlockEntity vendingMachinesBlockEntity) {
                    context.client().setScreen(new VendingMachinesGui(vendingMachinesBlockEntity.getShops())
                            .setBlockPos(payload.blockPos()));
                }
            });

        });

        ClientPlayNetworking.registerGlobalReceiver(OpenSupplyCrateScreenS2CPacket.ID, (payload, context) -> {
            context.client().execute(() -> {
                BlockEntity blockEntity = context.client().level.getBlockEntity(payload.blockPos());
                if (blockEntity instanceof SupplyCrateBlockEntity crate) {
                    context.client().setScreen(new SupplyCrateGui(payload.blockPos(), crate));
                }
            });
        });

        // 抽奖机：打开界面
        ClientPlayNetworking.registerGlobalReceiver(OpenLotteryMachineScreenS2CPacket.ID, (payload, context) -> {
            context.client().execute(() -> {
                BlockEntity blockEntity = context.client().level.getBlockEntity(payload.blockPos());
                if (blockEntity instanceof LotteryMachineBlockEntity lottery) {
                    context.client().setScreen(new LotteryMachineGui(
                            payload.blockPos(), lottery.getShops(), lottery.getDrawCost(), lottery.getDrawCurrency()));
                }
            });
        });
        // 抽奖机：接收抽奖结果
        ClientPlayNetworking.registerGlobalReceiver(LotteryMachineResultS2CPacket.ID, (payload, context) -> {
            context.client().execute(() -> {
                if (context.client().screen instanceof LotteryMachineGui gui) {
                    gui.handleResult(payload);
                }
            });
        });

        ClientPlayNetworking.registerGlobalReceiver(ToggleInsaneSkillC2SPacket.ID, (payload, context) -> {
            if (payload.toggle()) {
                Minecraft.getInstance().options.setCameraType(CameraType.THIRD_PERSON_BACK);
            } else {
                var abstractClientPlayer = Minecraft.getInstance().player;
                var clientLevel = Minecraft.getInstance().level;
                Minecraft.getInstance().options.setCameraType(CameraType.FIRST_PERSON);
                if (isPlayerBodyEntity.getOrDefault(abstractClientPlayer.getUUID(), false)) {
                    // if (abstractClientPlayer == Minecraft.getInstance().player) {
                    // Minecraft.getInstance().options.setCameraType(CameraType.FIRST_PERSON);
                    // }
                    isPlayerBodyEntity.put(abstractClientPlayer.getUUID(), false);
                    PlayerBodyEntity cached = playerBodyEntities.get(abstractClientPlayer.getUUID());
                    if (cached != null && clientLevel != null && cached.level() == clientLevel) {
                        clientLevel.removeEntity(cached.getId(), Entity.RemovalReason.DISCARDED);
                    }
                    playerBodyEntities.remove(abstractClientPlayer.getUUID());
                }
            }

        });
        ClientPlayNetworking.registerGlobalReceiver(CanMoveInTimeStopS2CPacket.ID, (payload, context) -> {
            clientPositions.clear();
            context.client().execute(() -> {
                LocalPlayer player = context.player();
                Level level = player.level();
                TimeStopEffect.freezeStatedTime = SREGameTimeComponent.KEY.get(level).time;
                TimeStopEffect.freezeMaxTime = payload.times();
                lastTimeStopRenderPlayer.clear();
                ClientLevel clientLevel = Minecraft.getInstance().level;
                if (clientLevel != null) {
                    clientLevel.players().forEach(p -> {
                        RemotePlayer value = new RemotePlayer(clientLevel, p.getGameProfile());
                        value.setPos(p.position());
                        value.setYRot(p.getYRot());
                        value.setXRot(p.getXRot());
                        value.setOldPosAndRot();
                        value.yBodyRot = p.yBodyRot;
                        value.yBodyRotO = p.yBodyRot;
                        value.yHeadRot = p.getYHeadRot();
                        value.yHeadRotO = p.getYHeadRot();

                        value.setItemInHand(InteractionHand.MAIN_HAND, p.getItemInHand(InteractionHand.MAIN_HAND).copy());
                        value.setItemInHand(InteractionHand.OFF_HAND, p.getItemInHand(InteractionHand.OFF_HAND).copy());
                        value.setItemSlot(EquipmentSlot.HEAD, p.getItemBySlot(EquipmentSlot.HEAD).copy());
                        value.setItemSlot(EquipmentSlot.CHEST, p.getItemBySlot(EquipmentSlot.CHEST).copy());
                        value.setItemSlot(EquipmentSlot.LEGS, p.getItemBySlot(EquipmentSlot.LEGS).copy());
                        value.setItemSlot(EquipmentSlot.FEET, p.getItemBySlot(EquipmentSlot.FEET).copy());
                        value.attackAnim = p.attackAnim;
                        value.oAttackAnim = p.attackAnim;
                        value.swinging = false;
                        value.tickCount = p.tickCount;
                        value.setPose(p.getPose());
                        value.setShiftKeyDown(p.isShiftKeyDown());
                        value.setInvisible(p.isInvisible());

                        lastTimeStopRenderPlayer.put(p.getUUID(), value);
                        clientPositions.put(p.getUUID(), p.position());
                    });
                }
                player.stopUsingItem();
                TimeStopEffect.effectStatedTime = payload.times();

                TimeStopEffect.clientCanMovePlayers.clear();
                TimeStopEffect.clientCanMovePlayers.addAll(payload.uuids());
            });
        });

        // 注册打开物品展示 ui网络包处理
        ClientPlayNetworking.registerGlobalReceiver(DisplayItemS2CPacket.ID, (payload, context) -> {
            final var client = context.client();
            client.execute(() -> {
                if (client.player != null && !payload.itemStack().isEmpty()) {
                    client.setScreen(new DisplayItemScreen(payload.itemStack()));
                }
            });
        });

        // 注册赌徒 1% 奇迹特效包：服务端发包，客户端本地渲染音效和粒子
        ClientPlayNetworking.registerGlobalReceiver(
                org.agmas.noellesroles.packet.GamblerMiracleS2CPacket.ID, (payload, context) -> {
                    final var client = context.client();
                    client.execute(() -> {
                        net.minecraft.client.multiplayer.ClientLevel level = client.level;
                        net.minecraft.client.player.LocalPlayer player = client.player;
                        if (level == null || player == null)
                            return;

                        net.minecraft.world.phys.Vec3 pos = payload.victimPos();
                        net.minecraft.util.RandomSource rng = level.getRandom();

                        // 1. 音效（客户端本地播放，不再由服务端逐个发包）
                        level.playLocalSound(pos.x(), pos.y(), pos.z(),
                                net.minecraft.sounds.SoundEvents.GENERIC_EXPLODE.value(),
                                SoundSource.PLAYERS, 2.0F, 1.4F, false);
                        level.playLocalSound(pos.x(), pos.y(), pos.z(),
                                net.minecraft.sounds.SoundEvents.ENDER_DRAGON_DEATH,
                                SoundSource.PLAYERS, 1.5F, 0.8F, false);
                        level.playLocalSound(pos.x(), pos.y(), pos.z(),
                                net.minecraft.sounds.SoundEvents.WITHER_DEATH,
                                SoundSource.PLAYERS, 1.5F, 0.9F, false);
                        level.playLocalSound(pos.x(), pos.y(), pos.z(),
                                net.minecraft.sounds.SoundEvents.WITHER_SPAWN,
                                SoundSource.PLAYERS, 1.5F, 0.7F, false);
                        level.playLocalSound(pos.x(), pos.y(), pos.z(),
                                org.agmas.noellesroles.init.NRSounds.GAMBER_DEATH,
                                SoundSource.PLAYERS, 1.0F, 0.5F, false);

                        // 2. 大规模粒子爆发 - 多种粒子混合
                        for (int i = 0; i < 100; i++) {
                            double ox = (rng.nextDouble() - 0.5) * 20;
                            double oy = rng.nextDouble() * 15;
                            double oz = (rng.nextDouble() - 0.5) * 20;
                            level.addParticle(net.minecraft.core.particles.ParticleTypes.FLAME,
                                    pos.x() + ox, pos.y() + oy, pos.z() + oz, 0.1, 0.1, 0.05);
                            level.addParticle(net.minecraft.core.particles.ParticleTypes.SOUL_FIRE_FLAME,
                                    pos.x() + ox, pos.y() + oy, pos.z() + oz, 0.1, 0.1, 0.05);
                            level.addParticle(net.minecraft.core.particles.ParticleTypes.END_ROD,
                                    pos.x() + ox, pos.y() + oy, pos.z() + oz, 0.05, 0.05, 0.03);
                            if (i % 3 == 0) {
                                level.addParticle(net.minecraft.core.particles.ParticleTypes.DRAGON_BREATH,
                                        pos.x() + ox, pos.y() + oy, pos.z() + oz, 0.05, 0.05, 0.02);
                            }
                            if (i % 2 == 0) {
                                level.addParticle(net.minecraft.core.particles.ParticleTypes.LARGE_SMOKE,
                                        pos.x() + ox, pos.y() + oy, pos.z() + oz, 0.1, 0.1, 0.08);
                            }
                            if (i % 4 == 0) {
                                level.addParticle(net.minecraft.core.particles.ParticleTypes.LAVA,
                                        pos.x() + ox, pos.y() + oy, pos.z() + oz, 0.05, 0.05, 0.03);
                            }
                            if (i % 5 == 0) {
                                level.addParticle(net.minecraft.core.particles.ParticleTypes.SOUL,
                                        pos.x() + ox, pos.y() + oy, pos.z() + oz, 0.05, 0.05, 0.02);
                            }
                            if (i % 6 == 0) {
                                level.addParticle(net.minecraft.core.particles.ParticleTypes.PORTAL,
                                        pos.x() + ox, pos.y() + oy, pos.z() + oz, 0.05, 0.05, 0.01);
                            }
                        }

                        // 3. 冲击波环状扩散效果（多层）
                        for (int ring = 0; ring < 5; ring++) {
                            double radius = 3.0 + ring * 3;
                            int count = 40 + ring * 15;
                            for (int i = 0; i < count; i++) {
                                double angle = (2 * Math.PI * i) / count;
                                double px = pos.x() + Math.cos(angle) * radius;
                                double pz = pos.z() + Math.sin(angle) * radius;
                                level.addParticle(net.minecraft.core.particles.ParticleTypes.CLOUD,
                                        px, pos.y() + 0.5, pz, 0, 0.05, 0);
                                level.addParticle(net.minecraft.core.particles.ParticleTypes.SWEEP_ATTACK,
                                        px, pos.y() + 0.3, pz, 0, 0, 0);
                                level.addParticle(net.minecraft.core.particles.ParticleTypes.EXPLOSION_EMITTER,
                                        px, pos.y() + 0.1, pz, 0, 0, 0);
                            }
                        }

                        // 4. 彩色光尘螺旋上升效果
                        for (int i = 0; i < 100; i++) {
                            double angle = (i / 100.0) * Math.PI * 8;
                            double height = (i / 100.0) * 15;
                            double r = 0.5 + (i / 100.0) * 5;
                            double px = pos.x() + Math.cos(angle) * r;
                            double pz = pos.z() + Math.sin(angle) * r;
                            level.addParticle(net.minecraft.core.particles.ParticleTypes.GLOW_SQUID_INK,
                                    px, pos.y() + height, pz, 0.05, 0.05, 0.01);
                            level.addParticle(net.minecraft.core.particles.ParticleTypes.ENCHANT,
                                    px, pos.y() + height, pz, 0.05, 0.05, 0.01);
                            level.addParticle(net.minecraft.core.particles.ParticleTypes.ENCHANTED_HIT,
                                    px, pos.y() + height, pz, 0.03, 0.03, 0.005);
                        }

                        // 5. 地面震动效果（方块粒子）
                        for (int dx = -3; dx <= 3; dx++) {
                            for (int dz = -3; dz <= 3; dz++) {
                                if (Math.abs(dx) + Math.abs(dz) <= 4) {
                                    net.minecraft.core.BlockPos bp = net.minecraft.core.BlockPos.containing(
                                            pos.x() + dx, pos.y() - 1, pos.z() + dz);
                                    net.minecraft.world.level.block.state.BlockState bs = level.getBlockState(bp);
                                    level.addParticle(
                                            new net.minecraft.core.particles.BlockParticleOption(
                                                    net.minecraft.core.particles.ParticleTypes.BLOCK, bs),
                                            pos.x() + dx + 0.5, pos.y() - 0.5, pos.z() + dz + 0.5,
                                            0.1, 0.05, 0.1);
                                }
                            }
                        }

                        // 6. 向上喷射流
                        for (int i = 0; i < 50; i++) {
                            double angle = (i / 50.0) * Math.PI * 2;
                            double r = 1.0 + (i / 50.0) * 2;
                            double px = pos.x() + Math.cos(angle) * r;
                            double pz = pos.z() + Math.sin(angle) * r;
                            for (int h = 0; h < 10; h++) {
                                level.addParticle(net.minecraft.core.particles.ParticleTypes.CAMPFIRE_COSY_SMOKE,
                                        px, pos.y() + h * 0.8, pz, 0.05, 0.05, 0.01);
                            }
                        }
                    });
                });

        AgentListenStepHandler.registerEvents();
        InvisbleHandItem.register();
        ClientPlayConnectionEvents.JOIN.register((a, b, c) -> {
            // 加入游戏清空信息
            currentBroadcastMessage.clear();
            ClientVoteCache.clear();
        });

        ClientPlayConnectionEvents.DISCONNECT.register((a, client) -> {
            // 加入游戏清空信息
            currentBroadcastMessage.clear();
            ClientVoteCache.clear();
            RoleManageConfigUI.RoleEnableStatus.clear();
            RoleManageConfigUI.ModifierEnableStatus.clear();
            ClientRoleRosterCache.clear();
            VolunteerCache.clear();
            RoleRotationCache.clear();
            ClientEmbalmerState.clear();
            ClientAmonState.clearAll();
            ClientSkincrawlerState.clearAll();
            CustomRoleLoader.removeClientCache();
            io.wifi.starrailexpress.custommodifier.CustomModifierLoader.removeClientCache();
            org.agmas.noellesroles.client.sound.SpeakerClientSounds.clear();
            DirectorClientScreens.clear();
            // 在断开连接时，强制清理所有玩家的渲染缓存

        });
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            org.agmas.noellesroles.client.sound.SpeakerClientSounds.tick();
            DirectorClientScreens.clientTick(client);
        });
        ClientTickEvents.END_WORLD_TICK.register((client) -> {
            ClientVoteCache.clientTick();

            if (SREClient.gameComponent == null)
                return;
            if (!hasInitStatusBar) {
                hasInitStatusBar = true;
                StatusInit.statusBars.put("AmonFinale", new StatusInit.StatusBar("AmonFinale",
                        Component.translatable("hud.noellesroles.amon.finale_bar").getString(),
                        () -> org.agmas.noellesroles.client.ClientAmonState.finaleProgress()));
                StatusInit.statusBars.put("Time_Stop", new StatusInit.StatusBar("Time_Stop",
                        Component.translatable("mob_effect.noellesroles.time_stop").getString(), () -> {
                            LocalPlayer player = Minecraft.getInstance().player;
                            if (player != null) {
                                if (player.getEffect(ModEffects.TIME_STOP) != null) {
                                    return 1f
                                            - (player.getEffect(ModEffects.TIME_STOP).getDuration()
                                                    / (float) TimeStopEffect.freezeMaxTime);

                                }
                            }
                            return 1f;
                        }));
            }
        });

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (client.player == null || SREClient.gameComponent == null)
                return;
            if (client.level != null) {
                boolean currentHasTimeStop = client.player.hasEffect(ModEffects.TIME_STOP); // 当前状态
                boolean previousHasTimeStop = hasTimeStop.get(); // 上 tick 状态
                if (currentHasTimeStop) {
                    if (!clientPositions.isEmpty()) {
                        for (final var player : client.level.players()) {
                            {
                                if (clientPositions.containsKey(player.getUUID())
                                        && !TimeStopEffect.clientCanMovePlayers.contains(player.getUUID())
                                        && !RoadRollerClient.isPressing(player.getUUID())) {
                                    Vec3 frozenPos = clientPositions.get(player.getUUID());
                                    player.setPos(frozenPos.x, frozenPos.y, frozenPos.z);
                                    player.xo = frozenPos.x;
                                    player.yo = frozenPos.y;
                                    player.zo = frozenPos.z;
                                    player.xOld = frozenPos.x;
                                    player.yOld = frozenPos.y;
                                    player.zOld = frozenPos.z;
                                    player.setDeltaMovement(Vec3.ZERO);
                                    player.fallDistance = 0.0F;
                                    if (lastTimeStopRenderPlayer.get(player.getUUID()) != null) {
                                        player.yRotO = player.getYRot();
                                        player.xRotO = player.getXRot();
                                        player.yHeadRotO = player.getYHeadRot();
                                        player.yBodyRotO = player.yBodyRot;
                                    }
                                }
                            }
                        }
                    }
                }

                // 检测状态切换：从有→无时清除缓存
                if (previousHasTimeStop && !currentHasTimeStop) {
                    clearTimeStopCache();
                }
                hasTimeStop.set(currentHasTimeStop);
            }
        });
        // 操纵师附身：相机绑定到目标 + 远程驱动目标移动
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (client.player == null || client.level == null || SREClient.gameComponent == null)
                return;
            ManipulatorRoleData manipulatorComp = RoleData.getNullable(ManipulatorRoleData.class, client.player);
            if (manipulatorComp != null && manipulatorComp.isControlling && manipulatorComp.target != null) {
                net.minecraft.world.entity.player.Player target = client.level.getPlayerByUUID(manipulatorComp.target);
                if (target != null) {
                    if (client.getCameraEntity() != target) {
                        client.setCameraEntity(target);
                        manipulatorCameraBound = true;
                    }
                    // 读取移动键（已经过 ModEffects 按键拦截）→ 发送驱动包
                    int bits = 0;
                    if (client.options.keyUp.isDown())
                        bits |= org.agmas.noellesroles.packet.ManipulatorControlInputC2SPacket.BIT_FORWARD;
                    if (client.options.keyDown.isDown())
                        bits |= org.agmas.noellesroles.packet.ManipulatorControlInputC2SPacket.BIT_BACK;
                    if (client.options.keyLeft.isDown())
                        bits |= org.agmas.noellesroles.packet.ManipulatorControlInputC2SPacket.BIT_LEFT;
                    if (client.options.keyRight.isDown())
                        bits |= org.agmas.noellesroles.packet.ManipulatorControlInputC2SPacket.BIT_RIGHT;
                    if (client.options.keyJump.isDown())
                        bits |= org.agmas.noellesroles.packet.ManipulatorControlInputC2SPacket.BIT_JUMP;
                    if (client.options.keySprint.isDown())
                        bits |= org.agmas.noellesroles.packet.ManipulatorControlInputC2SPacket.BIT_SPRINT;
                    if (client.options.keyUse.isDown())
                        bits |= org.agmas.noellesroles.packet.ManipulatorControlInputC2SPacket.BIT_USE;
                    ClientPlayNetworking.send(new org.agmas.noellesroles.packet.ManipulatorControlInputC2SPacket(
                            bits, client.player.getYRot(), client.player.getXRot(), false));
                }
            } else if (manipulatorCameraBound) {
                // 操控结束：解除相机绑定
                if (client.getCameraEntity() != client.player) {
                    client.setCameraEntity(client.player);
                }
                manipulatorCameraBound = false;
            }
        });
        // 鸟兽兽巡飞弹：相机绑定到弹体，弹体自动前进并跟随玩家视野方向。
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (client.player == null || client.level == null) {
                return;
            }
            if (client
                    .getCameraEntity() instanceof org.agmas.noellesroles.content.entity.NiaoshoushouMissileEntity missile) {
                // 导弹被移除、已从客户端世界消失（如飞出加载区块后实体冻结在原地，
                // isRemoved 不会置位），或超出 128 格控制距离时，都必须把相机还给玩家，
                // 否则视角会卡死在导弹最后停留的位置。
                if (missile.isRemoved()
                        || client.level.getEntity(missile.getId()) != missile
                        || client.player.distanceToSqr(missile) > 128.0D * 128.0D) {
                    client.setCameraEntity(client.player);
                    return;
                }
                int steering = 0;
                if (client.options.keyLeft.isDown()) {
                    steering--;
                }
                if (client.options.keyRight.isDown()) {
                    steering++;
                }
                ClientPlayNetworking.send(new org.agmas.noellesroles.packet.NiaoshoushouMissileControlC2SPacket(
                        missile.getId(), client.player.getYRot(), client.player.getXRot(), steering));
            }
            // 大油罐复用机械鸟的成熟操控链路：相机绑定到油罐后，按本地按键发送控制包。
            // 视角朝向由 Camera mixin 接管为玩家本地鼠标，不会被服务端回传强制调整。
            var remoteCamera = client.getCameraEntity();
            if (remoteCamera instanceof org.agmas.noellesroles.content.entity.MechanicalBirdEntity
                    || remoteCamera instanceof pro.fazeclan.river.stupid_express.role.arsonist.LargeOilCanEntity) {
                var bird = remoteCamera;
                if (bird.isRemoved()
                        || client.level.getEntity(bird.getId()) != bird
                        || client.player.distanceToSqr(bird) > 128.0D * 128.0D) {
                    client.setCameraEntity(client.player);
                    return;
                }
                if (bird instanceof org.agmas.noellesroles.content.entity.MechanicalBirdEntity mechanicalBird) {
                    org.agmas.noellesroles.client.sound.MechanicalBirdFlySound.ensurePlaying(mechanicalBird);
                }
                int bits = 0;
                if (client.options.keyUp.isDown()) {
                    bits |= org.agmas.noellesroles.packet.MechanicalBirdControlC2SPacket.BIT_FORWARD;
                }
                if (client.options.keyDown.isDown()) {
                    bits |= org.agmas.noellesroles.packet.MechanicalBirdControlC2SPacket.BIT_BACK;
                }
                if (client.options.keyLeft.isDown()) {
                    bits |= org.agmas.noellesroles.packet.MechanicalBirdControlC2SPacket.BIT_LEFT;
                }
                if (client.options.keyRight.isDown()) {
                    bits |= org.agmas.noellesroles.packet.MechanicalBirdControlC2SPacket.BIT_RIGHT;
                }
                if (client.options.keyJump.isDown()) {
                    bits |= org.agmas.noellesroles.packet.MechanicalBirdControlC2SPacket.BIT_JUMP;
                }
                if (client.options.keyShift.isDown()) {
                    bits |= org.agmas.noellesroles.packet.MechanicalBirdControlC2SPacket.BIT_SNEAK;
                }
                ClientPlayNetworking.send(new org.agmas.noellesroles.packet.MechanicalBirdControlC2SPacket(
                        bird.getId(), client.player.getYRot(), client.player.getXRot(), bits));
            }
        });
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (taskInstinctOptionBind.consumeClick()) {
                client.execute(() -> {
                    TaskInstinctManager.showTaskInstinctChoices(null);
                });
            }
            if (taskInstinctBind.consumeClick()) {
                isTaskInstinctEnabled = !isTaskInstinctEnabled;
                if (isTaskInstinctEnabled) {
                    client.player.displayClientMessage(Component.translatable("message.tip.taskpoint_instinct_enable")
                            .withStyle(ChatFormatting.GREEN), true);
                } else {
                    client.player.displayClientMessage(Component.translatable("message.tip.taskpoint_instinct_disable")
                            .withStyle(ChatFormatting.RED), true);
                }
            }
            if (showHelpDisplay.consumeClick()) {
                showHelpDisplayClicked(client);
            }
            if (client == null || client.player == null)
                return;

            // jeb_ modifier: refresh only jeb_ players' skin targets every 5 seconds.
            jebShuffleTime++;
            if (jebShuffleTime >= JEB_SHUFFLE_INTERVAL_TICKS || JEB_SHUFFLED_PLAYER_ENTRIES_CACHE.isEmpty()) {
                jebShuffleTime = 0;
                refreshJebShuffledCache(client.player);
            }

            if (roleGuessNoteClientBind.consumeClick()) {
                client.execute(() -> {
                    client.setScreen(new GuessRoleScreen());
                });
            }
            if (roleIntroClientBind.consumeClick()) {
                client.execute(() -> {
                    client.setScreen(new RoleIntroduceScreen(client.player));
                });
            }
            if (mapIntroClientBind.consumeClick()) {
                client.execute(() -> {
                    io.wifi.starrailexpress.client.gui.screen.MapIntroduceScreen screen = new io.wifi.starrailexpress.client.gui.screen.MapIntroduceScreen(
                            (Screen) null);
                    client.setScreen(screen);
                    ClientPlayNetworking.send(new io.wifi.starrailexpress.network.MapIntroRequestPayload());
                });
            }
            boolean abilityPressed = abilityBind.consumeClick();
            boolean nextPressed = nextAbilityBind.consumeClick();
            if (abilityPressed && org.agmas.noellesroles.client.hud.roles.CentralControlHud
                    .isMonitorHandlingAbilityKey(client)) {
                // 监控页面里技能键被激光模块接管：上报摄像头位置 + 画面当前朝向，射线检测交给服务端
                var viewCamera = client.gameRenderer.getMainCamera();
                ClientPlayNetworking.send(new org.agmas.noellesroles.packet.CentralControlLaserC2SPacket(
                        io.wifi.starrailexpress.client.SecurityCameraClientState.getCurrentCameraPos(),
                        viewCamera.getYRot(), viewCamera.getXRot()));
                abilityPressed = false;
            }
            ClientAbilityHandler.tickContinuousInput(client);
            if (client.player.isCreative()) {
                if (nextPressed) {
                    ClientAbilityHandler.selectNextSkill(client);
                }
                if (foolPrayerBind.consumeClick()) {
                    ClientPlayNetworking
                            .send(new org.agmas.noellesroles.game.roles.innocence.fool.FoolPrayerC2SPacket());
                }
                if (abilityPressed) {
                    if (SREClient.gameComponent.isRole(client.player, ModRoles.ATTENDANT)) {
                        ClientPlayNetworking.send(new AbilityC2SPacket());
                    }
                }
                return;
            }

            boolean inTarotAssembly = client.player.hasEffect(ModEffects.TAROT_ASSEMBLY);
            // if (client.screen instanceof
            // org.agmas.noellesroles.client.screen.FoolTarotVoteScreen
            // && (!foolComponent.inMeeting || !foolComponent.voteInProgress)) {
            // client.setScreen(null);
            // }

            if (foolPrayerBind.consumeClick()) {
                ClientPlayNetworking.send(new org.agmas.noellesroles.game.roles.innocence.fool.FoolPrayerC2SPacket());
            }

            ClientAbilityHandler.tickSkillKeys(client, abilityPressed, nextPressed);

            if (inTarotAssembly) {
                if (client.options.keyUse.consumeClick()) {
                    ClientPlayNetworking
                            .send(new org.agmas.noellesroles.game.roles.innocence.fool.FoolLeaveMeetingC2SPacket());
                }

                boolean pauseOpen = client.screen instanceof net.minecraft.client.gui.screens.PauseScreen;
                if (pauseOpen && !foolMeetingPauseHandled) {
                    if (SREClient.gameComponent.isRole(client.player, ModRoles.THE_FOOL)) {
                        foolMeetingPauseHandled = true;
                    } else {
                        ClientPlayNetworking
                                .send(new org.agmas.noellesroles.game.roles.innocence.fool.FoolLeaveMeetingC2SPacket());
                        client.setScreen(null);
                    }
                }
                if (!pauseOpen) {
                    foolMeetingPauseHandled = false;
                }
            } else {
                foolMeetingPauseHandled = false;
            }

            if (!isPlayerInAdventureMode(client.player))
                return;
            insanityTime++;
            if (insanityTime >= 20 * 6) {
                insanityTime = 0;
                List<UUID> keys = new ArrayList<UUID>(ClientSkinCache.PLAYER_ENTRIES_CACHE.keySet());
                List<UUID> originalkeys = new ArrayList<UUID>(ClientSkinCache.PLAYER_ENTRIES_CACHE.keySet());
                Collections.shuffle(keys);
                int i = 0;
                for (UUID o : originalkeys) {
                    SHUFFLED_PLAYER_ENTRIES_CACHE.put(o, keys.get(i));
                    i++;
                }
            }
            DreadlordDreadClient.lookAtSelf(client.player);

            handleStalkerContinuousInput(client);

        });


        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (client.player == null || client.level == null || SREClient.gameComponent == null) {
                MonokumaSceneManager.INSTANCE.forceRestore();
                return;
            }

            boolean monokumaActive = client.player.hasEffect(ModEffects.MONOKUMA_FRENZY);
            if (monokumaActive && !MonokumaSceneManager.INSTANCE.isActive()) {
                MonokumaSceneManager.INSTANCE.activate();
            } else if (!monokumaActive && MonokumaSceneManager.INSTANCE.isActive()) {
                MonokumaSceneManager.INSTANCE.deactivate();
            }

            MonokumaSceneManager.INSTANCE.tick();
        });

        ItemTooltipCallback.EVENT.register(((itemStack, tooltipContext, tooltipType, list) -> {
            if (itemStack.is(ModItems.ANGLER_ROD)) {
                list.removeIf(line -> line
                        .getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents contents
                        && "item.durability".equals(contents.getKey()));
            }
            tooltipHelper(TMMItems.DEFENSE_VIAL, itemStack, list);
            tooltipHelper(ModItems.DELUSION_VIAL, itemStack, list);
            tooltipHelper(ModItems.ONCE_REVOLVER, itemStack, list);
            tooltipHelper(FunnyItems.PROBLEM_SET, itemStack, list);
            tooltipHelper(FunnyItems.SHISIYE, itemStack, list);
            tooltipHelper(FunnyItems.BOWEN_BADGE, itemStack, list);
            tooltipHelper(ModItems.SIGNATURE_PAPER, itemStack, list);
            tooltipHelper(ModItems.REINFORCEMENT, itemStack, list);
            tooltipHelper(ModItems.SCREWDRIVER, itemStack, list);
            tooltipHelper(ModItems.LIFE_AND_DEATH_SHAPE, itemStack, list);
            tooltipHelper(ModItems.SIGNED_PAPER, itemStack, list);
            tooltipHelper(ModItems.MERCENARY_CONTRACT, itemStack, list);
            tooltipHelper(ModItems.THROWING_KNIFE, itemStack, list);
            tooltipHelper(ModItems.THROWING_AXE, itemStack, list);
            for (Item anglerItem : ANGLER_DESC_ITEMS) {
                tooltipHelper(anglerItem, itemStack, list);
            }
            if (itemStack.getItem() instanceof org.agmas.noellesroles.content.item.ChalkItem chalkItem) {
                org.agmas.noellesroles.content.item.ChalkItem.appendLocalUnlockStatus(
                        Minecraft.getInstance().player, chalkItem.getChalkType(), list);
            }
            TMMItemTooltips.appendFallbackTooltip(itemStack, list);
        }));
        // registerKeyBindings();

        // 2. 注册客户端事件
        registerClientEvents();

        // 3. 注册物品提示（如果有自定义物品）
        // registerItemTooltips();

        // 4. 设置物品回调
        setupItemCallbacks();

        net.minecraft.client.renderer.item.ItemProperties.register(ModItems.CHAIR_ENGINE_BAY, Noellesroles.id("hood_open"),
                (stack, world, entity, seed) -> {
                    var bay = stack.get(org.agmas.noellesroles.ModDataComponentTypes.CHAIR_MODULE);
                    return bay != null && bay.enabled() ? 1f : 0f;
                });
        net.minecraft.client.renderer.item.ItemProperties.register(ModItems.ANGLER_ROD,
                ResourceLocation.withDefaultNamespace("cast"), (stack, world, entity, seed) -> {
                    if (entity == null) {
                        return 0.0F;
                    }
                    boolean main = entity.getMainHandItem() == stack;
                    boolean off = entity.getOffhandItem() == stack;
                    if (entity.getMainHandItem().getItem() instanceof net.minecraft.world.item.FishingRodItem) {
                        off = false;
                    }
                    return (main || off) && entity instanceof Player player && player.fishing != null ? 1.0F : 0.0F;
                });
        net.minecraft.client.renderer.item.ItemProperties.register(ModItems.ERROR_ANGLER_ROD,
                ResourceLocation.withDefaultNamespace("cast"), (stack, world, entity, seed) -> {
                    if (entity == null) {
                        return 0.0F;
                    }
                    boolean main = entity.getMainHandItem() == stack;
                    boolean off = entity.getOffhandItem() == stack;
                    if (entity.getMainHandItem().getItem() instanceof net.minecraft.world.item.FishingRodItem) {
                        off = false;
                    }
                    return (main || off) && entity instanceof Player player && player.fishing != null ? 1.0F : 0.0F;
                });

        // 注册炸弹可见性属性
        net.minecraft.client.renderer.item.ItemProperties.register(ModItems.BOMB, Noellesroles.id("visible"),
                (stack, world, entity, seed) -> {
                    // 如果持有者是炸弹客，始终可见
                    if (entity instanceof Player player) {
                        SREGameWorldComponent gameWorldComponent = SREGameWorldComponent.KEY.get(player.level());
                        if (gameWorldComponent.isRole(player, ModRoles.BOMBER)) {
                            return 1.0F;
                        }
                    }

                    @SuppressWarnings("unused")
                    net.minecraft.world.item.component.CustomData customData = stack.getOrDefault(
                            net.minecraft.core.component.DataComponents.CUSTOM_DATA,
                            net.minecraft.world.item.component.CustomData.EMPTY);
                    // 非炸弹客始终不可见
                    return 0.0F;
                });
        net.minecraft.client.renderer.item.ItemProperties.register(ModItems.YINYANG_SWORD, Noellesroles.id("charging"),
                (stack, world, entity, seed) -> {
                    if (!(entity instanceof Player player)) {
                        return 0.0F;
                    }
                    var component = RoleData.getNullable(MonokumaRoleData.class, player);
                    if (component == null) {
                        return 0.0F;
                    }
                    return component.aoeChargeTimer > 0 ? 1.0F : 0.0F;
                });
        net.minecraft.client.renderer.item.ItemProperties.register(ModItems.YINYANG_SWORD, Noellesroles.id("charge"),
                (stack, world, entity, seed) -> {
                    if (!(entity instanceof Player player)) {
                        return 0.0F;
                    }
                    var component = RoleData.getNullable(MonokumaRoleData.class, player);
                    if (component == null || component.aoeChargeTimer <= 0) {
                        return 0.0F;
                    }
                    return 1.0F - ((float) component.aoeChargeTimer
                            / org.agmas.noellesroles.game.roles.neutral.monokuma.YinYangSwordItem.CHARGE_TIME);
                });
        net.minecraft.client.renderer.item.ItemProperties.register(ModItems.YINYANG_SWORD, Noellesroles.id("dash"),
                (stack, world, entity, seed) -> {
                    if (!(entity instanceof Player player)) {
                        return 0.0F;
                    }
                    var component = RoleData.getNullable(MonokumaRoleData.class, player);
                    if (component == null || component.dashAnimTimer <= 0) {
                        return 0.0F;
                    }
                    return 1.0F;
                });
        // 当前游戏模式
        OnMessageBelowMoneyRenderer.EVENT.register((minecraft, guiGraphics, deltaTracker) -> {
            if (SREClient.gameComponent != null && minecraft != null && minecraft.player != null) {
                if (SREClient.gameComponent.isRunning() && SREClient.gameComponent.gameMode != null) {

                    return new MutableComponentResult(
                            Component
                                    .translatable("message.tip.game_mode", SREClient.gameComponent.gameMode.getName())
                                    .withStyle(ChatFormatting.WHITE));
                }
            }
            return null;
        });
        // 当前地图
        OnMessageBelowMoneyRenderer.EVENT.register((minecraft, guiGraphics, deltaTracker) -> {
            if (SREClient.gameComponent != null && SREClient.areaComponent != null && minecraft != null
                    && minecraft.player != null) {
                if (SREClient.gameComponent.isRunning() && SREClient.areaComponent.mapDisplayName != null) {
                    if (SREClient.areaComponent.mapDisplayName.isBlank()) {
                        return null;
                    }
                    return new MutableComponentResult(
                            Component
                                    .translatable("message.tip.map_name", Component
                                            .translatable(SREClient.areaComponent.mapDisplayName))
                                    .withStyle(ChatFormatting.WHITE));
                }
            }
            return null;
        });
        // 当前死亡惩罚
        OnMessageBelowMoneyRenderer.EVENT.register((minecraft, guiGraphics, deltaTracker) -> {
            if (SREClient.gameComponent != null && minecraft != null && minecraft.player != null) {
                if (SREClient.gameComponent.isRunning()) {
                    if (minecraft.player.isSpectator()) {
                        DeathPenaltyComponent dpcca = DeathPenaltyComponent.KEY.get(minecraft.player);
                        if (dpcca.hasPenalty()) {
                            if (dpcca.penaltyExpiry > 0) {
                                return new MutableComponentResult(
                                        Component
                                                .translatable("message.tip.death_penalty_with_timeout",
                                                        (dpcca.penaltyExpiry - SREClient.getTicksFromGameStart()) / 20)
                                                .withStyle(ChatFormatting.YELLOW));
                            } else {
                                return new MutableComponentResult(
                                        Component
                                                .translatable("message.tip.death_penalty_inf")
                                                .withStyle(ChatFormatting.YELLOW));
                            }

                        }
                    }

                }
            }
            return null;
        });
        OnMessageBelowMoneyRenderer.EVENT.register((minecraft, guiGraphics, deltaTracker) -> {
            if (SREClient.gameComponent != null && minecraft != null && minecraft.player != null) {
                if (SREClient.gameComponent.isRunning()) {
                    if (GameUtils.isPlayerAliveAndSurvival(minecraft.player)) {
                        if (!SREClient.gameComponent.isSkillAvailable) {
                            //
                            return new MutableComponentResult(
                                    Component
                                            .translatable("message.tip.skill_disabled")
                                            .withStyle(ChatFormatting.RED));
                        }
                    }

                }
            }
            return null;
        });
        OnMessageBelowMoneyRenderer.EVENT.register((minecraft, guiGraphics, deltaTracker) -> {
            if (SREClient.gameComponent != null && !taskBlocks.isEmpty()) {
                if (SREClient.gameComponent.isRunning()) {
                    boolean canDisplay = false;
                    if (SREClient.isPlayerAliveAndInSurvival()) {
                        var playerMood = SREPlayerMoodComponent.KEY.get(Minecraft.getInstance().player);
                        if (playerMood != null) {
                            canDisplay = !playerMood.getTasks().isEmpty();
                        }
                    } else {
                        canDisplay = true;
                    }
                    if (canDisplay) {
                        return new MutableComponentResult(
                                Component
                                        .translatable("message.tip.for_taskpoint",
                                                Component.keybind("key.noellesroles.taskinstinct"))
                                        .withStyle(ChatFormatting.WHITE));
                    }
                    // is_taskpoint_able
                }
            }
            return null;
        });
        OnMessageBelowMoneyRenderer.EVENT.register((minecraft, guiGraphics, deltaTracker) -> {
            if (SREClient.gameComponent != null) {
                if (SREClient.gameComponent.isRunning()) {
                    var role = SREClient.gameComponent.getRole(minecraft.player);
                    if (role != null) {
                        if (role.canUseKiller()) {
                            return new MutableComponentResult(
                                    Component
                                            .translatable("message.tip.for_killer",
                                                    Component.keybind("key." + SRE.MOD_ID + ".instinct"))
                                            .withStyle(ChatFormatting.WHITE));
                        } else if (GameUtils.isPlayerEliminated(minecraft.player)) {
                            return new MutableComponentResult(
                                    Component
                                            .translatable("message.tip.for_killer",
                                                    Component.keybind("key." + SRE.MOD_ID + ".instinct"))
                                            .withStyle(ChatFormatting.WHITE));
                        }
                    }
                }
            }
            return null;
        });
        OnMessageBelowMoneyRenderer.EVENT.register((minecraft, guiGraphics, deltaTracker) -> {
            if (SREClient.gameComponent != null) {
                if (SREClient.gameComponent.isRunning()) {

                    return new MutableComponentResult(
                            Component
                                    .translatable("message.tip.voice_setting",
                                            Component.keybind("key.voice_chat"))
                                    .withStyle(ChatFormatting.WHITE));
                }
            }

            return null;
        });
        OnMessageBelowMoneyRenderer.EVENT.register((minecraft, guiGraphics, deltaTracker) -> {
            if (SREClient.gameComponent != null) {
                if (SREClient.gameComponent.isRunning()) {
                    if (minecraft.player != null && (minecraft.player.hasEffect(ModEffects.SKILL_BANED)
                            || minecraft.player.hasEffect(ModEffects.SKILL_FREEZED))) {

                        return new MutableComponentResult(
                                Component
                                        .translatable("message.tip.cant_use_skill")
                                        .withStyle(ChatFormatting.RED));
                    }
                }
            }

            return null;
        });

        OnMessageBelowMoneyRenderer.EVENT.register((minecraft, guiGraphics, deltaTracker) -> {
            if (SREClient.gameComponent != null && !taskBlocks.isEmpty()) {
                if (SREClient.gameComponent.isRunning()) {
                    boolean canDisplay = false;
                    canDisplay = NoellesrolesClient.isTaskInstinctEnabled;
                    if (canDisplay) {
                        return new MutableComponentResult(
                                Component
                                        .translatable("message.tip.is_taskpoint_able")
                                        .withStyle(ChatFormatting.AQUA));
                    }
                    //
                }
            }
            return null;
        });
        OnMessageBelowMoneyRenderer.EVENT.register((minecraft, guiGraphics, deltaTracker) -> {
            if (SREClient.gameComponent != null) {
                if (SREClient.gameComponent.isRunning()) {
                    if (!SREClient.isPlayerAliveAndInSurvival()) {
                        return new MutableComponentResult(
                                Component
                                        .translatable("message.tip.for_death_vt",
                                                Component.literal("/vt_mode").withStyle(ChatFormatting.GREEN))
                                        .withStyle(ChatFormatting.WHITE));
                    }
                    // is_taskpoint_able
                }
            }
            return null;
        });

        // 5. 注册实体渲染器
        registerEntityRenderers();

        // 6. 注册Screen
        registerScreens();

        // 7. 注册血粒子
        bloodMain.init();

        // 注册客户端命令
        registerCommands();
        pro.fazeclan.river.stupid_express.client.StupidExpressClient.init();
        org.agmas.harpymodloader.client.HarpymodloaderClient.init();
    }

    public static void showHelpDisplayClicked(Minecraft client) {
        isShowHelpDisplay = !isShowHelpDisplay;
        if (isShowHelpDisplay) {
            client.player.displayClientMessage(Component.translatable("message.tip.show_help_display_enable")
                    .withStyle(ChatFormatting.GREEN), true);
        } else {
            client.player.displayClientMessage(Component.translatable("message.tip.show_help_display_disable")
                    .withStyle(ChatFormatting.RED), true);
        }
    }

    private void registerCommands() {
        SREClientCommand.register();
    }

    public static void showBroadcastMessage(Component message) {
        showBroadcastMessage(message, 0);
    }

    /**
     * 顶部广播消息入队。
     *
     * @param durationTicks 显示时长（tick）。&lt;= 0 时用客户端配置的
     *                      {@code broadcasterMessageDuration}；&gt; 0 时以传入时长为准，
     *                      并且不会短于客户端配置（避免服务端给的时长把玩家自己的偏好压掉）。
     */
    public static void showBroadcastMessage(Component message, int durationTicks) {
        var client = Minecraft.getInstance();
        if (client == null || client.level == null)
            return;
        long timer = client.level.getGameTime();
        int configured = GameConstants.getInTicks(0, SREClientConfig.HANDLER.instance().broadcasterMessageDuration);
        int duration = durationTicks > 0 ? Math.max(durationTicks, configured) : configured;
        currentBroadcastMessage.add(new BroadcastMessageInfo(message, timer + duration));
    }

    private static final Item[] ANGLER_DESC_ITEMS = {
            ModItems.ANGLER_ROD,
            ModItems.ERROR_ANGLER_ROD,
            ModItems.ANGLER_LIVING_CARP,
            ModItems.ANGLER_DEAD_CARP,
            ModItems.ANGLER_RAGGED_BOOTS,
            ModItems.ANGLER_VANILLA_MILK,
            ModItems.ANGLER_FLOUNDER,
            ModItems.ANGLER_INVERTED_FISH,
            ModItems.ANGLER_ABYSS_SHIELD,
            ModItems.ANGLER_SOMEONE_KEY,
            ModItems.ANGLER_BLINKING_KELP,
            ModItems.ANGLER_WET_TICKET,
            ModItems.ANGLER_EMPTY_WALLET,
            ModItems.ANGLER_EMPTY_COFFIN,
            ModItems.ANGLER_EMPTY_HOLSTER,
            ModItems.ANGLER_JUMPING_HEART,
            ModItems.ANGLER_UNADDRESSED_LETTER,
            ModItems.ANGLER_ABYSS_BAIT,
            ModItems.ANGLER_GLOVES,
            ModItems.ANGLER_HAIR_REEL,
            ModItems.ANGLER_INK,
            ModItems.ANGLER_TASK_LIST,
            ModItems.ANGLER_DRIPPING_WATCH,
            ModItems.ANGLER_FALSE_TOOTH,
            ModItems.ANGLER_ERROR_AIR,
            ModItems.ANGLER_EMPTY_HOOK,
            ModItems.NEWSPAPER
    };

    public void tooltipHelper(Item item, ItemStack itemStack, List<Component> list) {
        if (itemStack.is(item)) {
            for (Component line : TextUtils.getTooltipForItem(item,
                    Style.EMPTY.withColor(TMMItemTooltips.REGULAR_TOOLTIP_COLOR))) {
                list.add(IntroMarkup.readable(line, item));
            }
        }
    }
    public static boolean isPlayerInAdventureMode(net.minecraft.world.entity.player.Player targetPlayer) {
        if (targetPlayer == null) {
            return false;
        }
        targetPlayer = pro.fazeclan.river.stupid_express.client.modifier.split_personality.SplitPersonalityControlClient
                .resolveBodyPlayer(targetPlayer);
        Minecraft client = Minecraft.getInstance();
        if (client.player != null) {
            PlayerInfo entry = client.player.connection.getPlayerInfo(targetPlayer.getUUID());
            return entry != null && entry.getGameMode() == GameType.ADVENTURE;
        }
        return false;
    }


    public static void clearTimeStopCache() {
        Minecraft.getInstance().execute(() -> {
            clientPositions.clear();
            lastTimeStopRenderPlayer.clear();
            TimeStopEffect.clientCanMovePlayers.clear();
            TimeStopEffect.freezeStatedTime = 0;
            TimeStopEffect.freezeMaxTime = 0;
        });
    }
}
