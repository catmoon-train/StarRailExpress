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

package org.agmas.noellesroles.role_data.neutral;

import io.wifi.starrailexpress.api.data.RoleData;
import io.wifi.starrailexpress.api.data.RoleDataContext;
import io.wifi.starrailexpress.api.impl.SimpleRoleData;
import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.cca.PlayerBodyEntityComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.content.entity.PlayerBodyEntity;
import io.wifi.starrailexpress.content.item.CocktailItem;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.index.TMMEntities;
import io.wifi.starrailexpress.index.TMMItems;
import io.wifi.starrailexpress.index.tag.TMMItemTags;
import io.wifi.starrailexpress.content.item.KnifeItem;
import io.wifi.starrailexpress.content.item.NunchuckItem;
import io.wifi.starrailexpress.content.item.api.SREItemProperties.HeldLikeBat;
import io.wifi.starrailexpress.content.item.api.SREItemProperties.HeldLikeRevolver;
import io.wifi.starrailexpress.content.item.api.SREItemProperties.TrainWeapon;
import io.wifi.starrailexpress.network.TriggerStatusBarPayload;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import org.agmas.noellesroles.utils.ReplayEventLog;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.TagKey;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.HoneyBottleItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.AxeItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.MaceItem;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.TridentItem;
import net.minecraft.world.item.PotionItem;
import net.minecraft.world.item.component.BundleContents;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.init.ModItems;
import org.agmas.noellesroles.content.item.ApprenticeWandItem;
import org.agmas.noellesroles.content.item.BatonItem;
import org.agmas.noellesroles.content.item.RiotShieldItem;
import org.agmas.noellesroles.content.item.StarScepterItem;
import org.agmas.noellesroles.game.moment.MomentManager;
import org.agmas.noellesroles.game.moment.MomentType;
import org.agmas.noellesroles.packet.AmonFinaleS2CPacket;
import org.agmas.noellesroles.packet.AmonSkinS2CPacket;
import org.agmas.noellesroles.packet.BroadcastMessageS2CPacket;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.utils.RoleUtils;
import org.jetbrains.annotations.NotNull;
import pro.fazeclan.river.stupid_express.constants.SEItems;
import pro.fazeclan.river.stupid_express.modifier.refugee.cca.RefugeeComponent;
import java.util.*;

public class AmonRoleData extends SimpleRoleData {


    /** 时之虫潜伏成熟时间：75 秒。 */
    public static final int INCUBATION_TICKS = 75 * 20;
    private static final int POSSESSION_REQUIRED_TICKS = 60 * 20;
    /** 终幕「寻找阿蒙」持续时间：80 秒。 */
    public static final int FINALE_TICKS = 80 * 20;
    /** 种植（寄生）半径：10 格。 */
    private static final double PLANT_RADIUS_SQR = 10.0 * 10.0;
    /** 夺舍半径：15 格（玩家主动夺舍时，目标须在此范围内）。 */
    private static final double USURP_RADIUS_SQR = 15.0 * 15.0;
    /** 食物/饮料标签（noellesroles:food_drink），用于窃取豁免。 */
    private static final TagKey<net.minecraft.world.item.Item> FOOD_DRINK_TAG = TagKey.create(
            Registries.ITEM, ResourceLocation.fromNamespaceAndPath("noellesroles", "food_drink"));


    // ===== 服务端权威状态 =====
    /** 宿主 UUID -> 已潜伏 tick。 */
    private final Map<UUID, Integer> seeds = new HashMap<>();
    /** 已成熟（可夺舍）宿主 UUID。 */
    private final Set<UUID> maturedHosts = new HashSet<>();
    /** 当前伪装目标（夺舍后顶替其皮肤+名字）。 */
    private UUID disguiseTarget;
    /** 正在附身的目标（须为成熟宿主）；非空即处于附身中，按 G 完成夺舍。 */
    public UUID possessTarget;
    private int possessTicks;
    /** 附身开始时记录的「本体」位置（完成夺舍时在此生成阿蒙自己的尸体）。 */
    private Vec3 homePos;
    private float homeYRot;
    private double prePossessionScale = Double.NaN;

    public int usurpCount;
    public boolean hasUsurped;
    public int seedCap = 2;
    /**
     * 已夺舍（控制）过的宿主总数。
     *
     * <p>
     * 与 {@link #seedCap} 比较得出「宿主名额是否已用完」：<b>名额 = 种子上限</b>（同屏能存在的
     * 宿主数），例如上限 6 时阿蒙最多夺舍 6 名宿主；名额用完后<b>再成熟</b>的宿主不再进入夺舍
     * 流程，直接被寄生杀死（死因 {@code AMON_USURP}，阿蒙不会寄生过去）。
     *
     * <p>
     * 名前用完前就已经成熟的宿主仍然可以正常夺舍——它们早已在册，不受名额影响。
     */
    public int controlCount;

    // ===== 终幕状态 =====
    /** 是否处于「终幕·寻找阿蒙」阶段。 */
    public boolean finalePhase;
    /** 终幕剩余 tick。 */
    public int finaleTicks;
    /** 备用能力（续命/逃脱）剩余次数 = 回归的寄宿体数。 */
    public int reserveLives;
    /** 难民亡命徒时刻临时离场；不写入回溯节点。 */
    private boolean refugeeSuspended;

    // ===== 客户端镜像（仅用于 HUD 显示）=====
    public int clientSeeds;
    public int clientMatured;
    /** 客户端镜像：成熟宿主 UUID（仅同步给阿蒙本人，供背包选目标界面显示）。 */
    public final Set<UUID> clientMaturedHosts = new HashSet<>();
    /** 客户端镜像：潜伏中的时之虫宿主 UUID（仅同步给阿蒙本人，供直觉透视）。 */
    public final Set<UUID> clientSeedHosts = new HashSet<>();
    /** 客户端镜像：当前附身的目标。 */
    public UUID clientPossessTarget;

    public AmonRoleData(RoleDataContext context) {
        super(context);
    }


    /** 隐私：时之虫状态只对阿蒙本人可见。 */
    @Override
    public boolean shouldSyncWith(ServerPlayer target) {
        return this.player == target;
    }


    @Override
    public void init() {
        refugeeSuspended = false;
        seeds.clear();
        maturedHosts.clear();
        disguiseTarget = null;
        possessTarget = null;
        possessTicks = 0;
        homePos = null;
        prePossessionScale = Double.NaN;
        usurpCount = 0;
        hasUsurped = false;
        seedCap = 2;
        controlCount = 0;
        finalePhase = false;
        finaleTicks = 0;
        reserveLives = 0;
        clientSeeds = 0;
        clientMatured = 0;
        clientMaturedHosts.clear();
        clientSeedHosts.clear();
        clientPossessTarget = null;
        sync();
    }

    @Override
    public void clear() {
        refugeeSuspended = false;
        clearDisguise();
        // 若附身进行中被重置，清掉隐身/无敌表现。
        if (possessTarget != null && player instanceof ServerPlayer amon) {
            clearPossessionEffects(amon);
        }
        // 若终幕进行中被重置，关闭全服表现（音乐/滤镜/状态栏）、还原体型并结束统一时刻。
        releaseFinale();
        seeds.clear();
        maturedHosts.clear();
        disguiseTarget = null;
        possessTarget = null;
        possessTicks = 0;
        homePos = null;
        prePossessionScale = Double.NaN;
        usurpCount = 0;
        hasUsurped = false;
        seedCap = 2;
        controlCount = 0;
        finalePhase = false;
        finaleTicks = 0;
        reserveLives = 0;
        clientSeeds = 0;
        clientMatured = 0;
        clientMaturedHosts.clear();
        clientSeedHosts.clear();
        clientPossessTarget = null;
        sync();
    }

    /**
     * 撤下终幕的全服表现、还原体型并结束统一时刻（解除锁局）。
     *
     * <p>只用于「角色被撤换 / 数据被重置」这类异常退场：终幕自然结束走 {@link #declareWin}，
     * 阿蒙真正死亡走 {@link #endFinaleOnDeath}，两条正常收尾路径各自结束一次统一时刻。
     * 判据同样取统一时刻管理，避免与 {@code finalePhase} 分叉时漏关音乐/滤镜/状态栏。
     */
    private void releaseFinale() {
        if (!(player instanceof ServerPlayer amon) || !(amon.level() instanceof ServerLevel level))
            return;
        if (!finalePhase && !isMomentActive(level))
            return;
        if (amon.getAttribute(Attributes.SCALE) != null) {
            amon.getAttribute(Attributes.SCALE).setBaseValue(1.0D);
        }
        broadcastFinale(level, false);
        MomentManager.end(level, MomentType.AMON);
    }

    @Override
    public void serverTick() {
        if (!(player instanceof ServerPlayer amon))
            return;
        SREGameWorldComponent game = SREGameWorldComponent.KEY.get(amon.level());
        // 角色被中途更换：清理残留状态与伪装。
        if (!game.isRole(amon, ModRoles.AMON)) {
            if (!seeds.isEmpty() || !maturedHosts.isEmpty() || disguiseTarget != null || possessTarget != null
                    || finalePhase || isMomentActive(amon.serverLevel())) {
                clearDisguise();
                if (possessTarget != null)
                    clearPossessionEffects(amon);
                // 终幕中角色被撤换：关掉全服表现并结束统一时刻，避免「时刻还开着但没人锁局」。
                releaseFinale();
                seeds.clear();
                maturedHosts.clear();
                disguiseTarget = null;
                possessTarget = null;
                homePos = null;
                possessTicks = 0;
                prePossessionScale = Double.NaN;
                finalePhase = false;
                finaleTicks = 0;
                reserveLives = 0;
                sync();
            }
            return;
        }
        if (!game.isRunning())
            return;
        if (refugeeSuspended)
            return;
        boolean alive = GameUtils.isPlayerAliveAndSurvival(amon);

        // 终幕阶段：驱动倒计时、发光与胜利判定（结束不再潜伏新虫）。
        // 判据同时看 finalePhase 与统一时刻管理：两者分叉（回溯 / 数据还原）时仍由这里收口，
        // 既保证阿蒙能正常宣布胜利，也保证锁局不会永远卡住。
        if (finalePhase || isMomentActive(amon.serverLevel())) {
            if (alive) {
                tickFinale(amon, game);
            } else {
                // 阿蒙已不在场（真正死亡 / 被移出对局）：结束时刻，放行自然结算。
                endFinaleOnDeath();
            }
            return;
        }
        if (!alive)
            return;

        // 安全网：若游戏本应结束（平民或杀手胜利）但 handleGameEnd 未能触发终幕，
        // 由服务端 tick 兜底启动，确保持有成熟宿主的阿蒙不会因时序问题错过终幕。
        // 亡命徒时刻期间 startFinale() 会拒绝启动；临时离场由 refugeeSuspended 暂停。
        if (!maturedHosts.isEmpty() && isGameEnding(amon, game) && startFinale()) {
            return;
        }

        // 寄宿中：潜入宿主体内跟随，不操控宿主；目标失效则解除寄宿。
        if (possessTarget != null) {
            handlePossessionTick(amon);
        }

        seedCap = Math.max(1, (game.getPlayerCount()) / 6);

        boolean changed = false;

        // 潜伏与成熟
        // 快照迭代：寄生击杀会跑完整条死亡链，可能重入并改动 seeds（职业撤销/回溯都会 clear 本集合）。
        for (Map.Entry<UUID, Integer> entry : new ArrayList<>(seeds.entrySet())) {
            Player host = amon.level().getPlayerByUUID(entry.getKey());
            if (host == null || !GameUtils.isPlayerAliveAndSurvival(host)) {
                seeds.remove(entry.getKey(), entry.getValue());
                changed = true;
                continue;
            }
            int ticks = entry.getValue() + 1;
            if (ticks >= INCUBATION_TICKS) {
                seeds.remove(entry.getKey(), entry.getValue());
                // 宿主名额已用完（已夺舍数 >= 种子上限）：不再走附身流程，直接寄生杀死宿主
                if (isOutOfHostSlots()) {
                    Player hostPlayer = amon.level().getPlayerByUUID(entry.getKey());
                    if (hostPlayer instanceof ServerPlayer sh && GameUtils.isPlayerAliveAndSurvival(sh)) {
                        directParasiteKill(sh);
                        changed = true;
                    }
                } else {
                    maturedHosts.add(entry.getKey());
                    amon.displayClientMessage(Component.translatable("message.noellesroles.amon.seed_matured")
                            .withStyle(ChatFormatting.DARK_PURPLE), true);
                }
                changed = true;
            } else {
                entry.setValue(ticks);
            }
        }

        // 剪枝离线/死亡的成熟宿主
        if (maturedHosts.removeIf(uuid -> {
            Player host = amon.level().getPlayerByUUID(uuid);
            return host == null || !GameUtils.isPlayerAliveAndSurvival(host);
        })) {
            changed = true;
        }

        if (changed || amon.tickCount % 200 == 0)
            sync();
    }

    /**
     * 宿主名额是否已用完（已夺舍数 >= 种子上限）。
     *
     * <p>
     * 用完后新成熟的宿主直接被寄生杀死，不再进入夺舍流程；名额用完<b>前</b>就已成熟的宿主
     * 仍在册，可以照常夺舍。
     */
    public boolean isOutOfHostSlots() {
        return controlCount >= seedCap;
    }

    /** 种下时之虫（静默）。target 为准星指向的玩家。 */
    public boolean plantSeed(ServerPlayer target) {
        if (!(player instanceof ServerPlayer amon))
            return false;
        SREGameWorldComponent game = SREGameWorldComponent.KEY.get(amon.level());
        if (!game.isRunning() || !game.isRole(amon, ModRoles.AMON) || !GameUtils.isPlayerAliveAndSurvival(amon)) {
            return false;
        }
        if (seeds.size() + maturedHosts.size() >= seedCap) {
            // 上限提示：动作条 + 顶部字幕双发。
            // 阿蒙的角色 HUD 会覆盖动作条（seed_planted 就是因此改用顶部字幕），只靠动作条会「不提示」。
            amon.displayClientMessage(Component.translatable("message.noellesroles.amon.cap_reached", seedCap)
                    .withStyle(ChatFormatting.RED), true);
            io.wifi.starrailexpress.util.SRENetworkMessageUtils.sendCODSubtitleToPlayerTop(amon,
                    Component.translatable("message.noellesroles.amon.cap_reached", seedCap)
                            .withStyle(ChatFormatting.RED),
                    Component.empty(), 60);
            // 只提示、不消耗冷却与充能（返回 false = 本次技能未释放成功），更不会因此杀死任何玩家
            return false;
        }
        if (target == null || target == amon || !GameUtils.isPlayerAliveAndSurvival(target)
                || seeds.containsKey(target.getUUID()) || maturedHosts.contains(target.getUUID())
                || amon.distanceToSqr(target) > PLANT_RADIUS_SQR || !amon.hasLineOfSight(target)) {
            amon.displayClientMessage(Component.translatable("message.noellesroles.amon.no_target")
                    .withStyle(ChatFormatting.RED), true);
            return false;
        }
        seeds.put(target.getUUID(), 0);
        // 用 SubtitleHUD 报幕（原 actionbar 提示会被角色 HUD 覆盖导致「不提示」）。
        io.wifi.starrailexpress.util.SRENetworkMessageUtils.sendCODSubtitleToPlayerTop(amon,
                Component.translatable("message.noellesroles.amon.seed_planted")
                        .withStyle(ChatFormatting.DARK_PURPLE),
                Component.empty(), 60);
        sync();
        return true;
    }

    /**
     * 背包点选玩家：寄宿到该成熟宿主体内（阿蒙隐身+无敌并贴附跟随，不操控宿主），记录本体位置。
     * 由 {@code AmonSelectTargetC2SPacket} 服务端接收后调用。
     */
    public boolean setPossessTarget(UUID targetUuid) {
        if (!(player instanceof ServerPlayer amon) || !(amon.level() instanceof ServerLevel level))
            return false;
        SREGameWorldComponent game = SREGameWorldComponent.KEY.get(amon.level());
        if (!game.isRunning() || !game.isRole(amon, ModRoles.AMON) || !GameUtils.isPlayerAliveAndSurvival(amon)) {
            return false;
        }
        if (finalePhase || isMomentActive(level) || possessTarget != null)
            return false;
        // 宿主名额用完：不再允许附身，成熟宿主已在 serverTick 中自动直接寄生
        if (isOutOfHostSlots()) {
            amon.displayClientMessage(
                    Component.translatable("message.noellesroles.amon.control_limit_reached", seedCap)
                            .withStyle(ChatFormatting.RED), true);
            return false;
        }
        // 只能附身已成熟、仍存活的宿主。
        if (targetUuid == null || !maturedHosts.contains(targetUuid)) {
            return false;
        }
        Player hostPlayer = level.getPlayerByUUID(targetUuid);
        if (!(hostPlayer instanceof ServerPlayer host) || !GameUtils.isPlayerAliveAndSurvival(host)) {
            maturedHosts.remove(targetUuid);
            sync();
            return false;
        }
        // 夺舍距离限制：目标须在 15 格以内。
        if (amon.distanceToSqr(host) > USURP_RADIUS_SQR) {
            amon.displayClientMessage(Component.translatable("message.noellesroles.amon.usurp_too_far")
                    .withStyle(ChatFormatting.RED), true);
            return false;
        }
        // 记录本体位置（完成夺舍时在此生成阿蒙自己的尸体）。
        homePos = amon.position();
        homeYRot = amon.getYHeadRot();
        possessTarget = targetUuid;
        possessTicks = 0;
        refreshPossessionEffects(amon);
        shrinkForPossession(amon);
        // 立即贴附到目标身上。
        amon.teleportTo(level, host.getX(), host.getY(), host.getZ(), host.getYRot(), host.getXRot());
        amon.displayClientMessage(Component.translatable("message.noellesroles.amon.possess_start", host.getName())
                .withStyle(ChatFormatting.DARK_PURPLE), true);
        // 被夺舍宿主获得音效与提示。
        host.playNotifySound(SoundEvents.SCULK_SHRIEKER_SHRIEK, SoundSource.PLAYERS, 0.9f, 0.7f);

        host.displayClientMessage(Component.translatable("message.noellesroles.amon.possessed_victim")
                .withStyle(ChatFormatting.DARK_PURPLE), false);
        host.displayClientMessage(Component.translatable("message.noellesroles.amon.possessed_victim")
                .withStyle(ChatFormatting.DARK_PURPLE), true);
        sync();
        return true;
    }

    /** 是否正在寄宿（此时按 潜行+技能键 完成夺舍）。 */
    public boolean isPossessing() {
        return possessTarget != null;
    }

    /** 客户端：该玩家是否被时之虫标记（潜伏中或已成熟）。 */
    public boolean isClientMarked(UUID uuid) {
        return uuid != null && (clientSeedHosts.contains(uuid) || clientMaturedHosts.contains(uuid));
    }

    /** 服务端只允许向阿蒙同步自己的宿主位置。 */
    public boolean isServerMarked(UUID uuid) {
        return seeds.containsKey(uuid) || maturedHosts.contains(uuid);
    }

    /** 寄宿每 tick：阿蒙潜入目标体内跟随，不操控宿主；目标失效则解除寄宿。 */
    private void handlePossessionTick(ServerPlayer amon) {
        if (!(amon.level() instanceof ServerLevel level))
            return;
        Player t = level.getPlayerByUUID(possessTarget);
        if (!(t instanceof ServerPlayer target) || !GameUtils.isPlayerAliveAndSurvival(target)) {
            cancelPossession(amon, "message.noellesroles.amon.possession_lost");
            return;
        }
        possessTicks++;
        refreshPossessionEffects(amon);
        // 未终局只能寄宿：阿蒙贴附跟随宿主，宿主仍自主行动。
        amon.teleportTo(level, target.getX(), target.getY(), target.getZ(), amon.getYRot(), amon.getXRot());
        amon.setDeltaMovement(target.getDeltaMovement());
    }

    /**
     * 附身期间按 潜行+技能键：完成夺舍——变成目标（伪装其皮肤/名字）、令其死亡，并在本体处生成阿蒙自己的尸体。
     */
    public boolean finalizePossession() {
        if (!(player instanceof ServerPlayer amon) || !(amon.level() instanceof ServerLevel level))
            return false;
        if (possessTarget == null)
            return false;
        SREGameWorldComponent game = SREGameWorldComponent.KEY.get(amon.level());
        if (!game.isRunning() || !game.isRole(amon, ModRoles.AMON) || !GameUtils.isPlayerAliveAndSurvival(amon)) {
            return false;
        }
        UUID targetUuid = possessTarget;
        Player t = level.getPlayerByUUID(targetUuid);
        if (!(t instanceof ServerPlayer target) || !GameUtils.isPlayerAliveAndSurvival(target)) {
            cancelPossession(amon, "message.noellesroles.amon.possession_lost");
            return false;
        }
        if (possessTicks < POSSESSION_REQUIRED_TICKS) {
            int seconds = Math.max(1, (POSSESSION_REQUIRED_TICKS - possessTicks + 19) / 20);
            amon.displayClientMessage(Component.translatable("message.noellesroles.amon.possess_wait", seconds)
                    .withStyle(ChatFormatting.DARK_PURPLE), true);
            return false;
        }
        Vec3 targetPos = target.position();
        float targetYRot = target.getYRot();
        float targetXRot = target.getXRot();

        // 本体处生成阿蒙自己的尸体。
        Vec3 home = homePos != null ? homePos : amon.position();
        spawnOwnBody(amon, level, home, homeYRot);
        // 令目标死亡（不生成目标尸体——躯体被阿蒙鸠占）。
        GameUtils.forceKillPlayer(target, false, null, GameConstants.DeathReasons.AMON_USURP);

        // 解除附身表现，变成目标，停留在目标死亡处。
        clearPossessionEffects(amon);
        amon.teleportTo(level, targetPos.x, targetPos.y, targetPos.z, targetYRot, targetXRot);
        setDisguise(targetUuid);

        usurpCount++;
        hasUsurped = true;
        controlCount++;
        seeds.remove(targetUuid);
        maturedHosts.remove(targetUuid);
        possessTarget = null;
        possessTicks = 0;
        homePos = null;

        amon.displayClientMessage(Component.translatable("message.noellesroles.amon.usurp_done")
                .withStyle(ChatFormatting.DARK_PURPLE), true);
        sync();
        return true;
    }

    /** 解除附身（目标失效/重置）：清表现、传回本体、清状态。 */
    private void cancelPossession(ServerPlayer amon, String msgKey) {
        clearPossessionEffects(amon);
        if (homePos != null && amon.level() instanceof ServerLevel level) {
            amon.teleportTo(level, homePos.x, homePos.y, homePos.z, homeYRot, 0f);
        }
        possessTarget = null;
        possessTicks = 0;
        homePos = null;
        if (msgKey != null) {
            amon.displayClientMessage(Component.translatable(msgKey).withStyle(ChatFormatting.RED), true);
        }
        sync();
    }

    /** 维持附身表现：隐身 + 无敌 + 无碰撞（短时长，每 tick 续期，附身结束自然消失）。 */
    private void refreshPossessionEffects(ServerPlayer amon) {
        amon.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, 40, 0, false, false, false));
        amon.addEffect(new MobEffectInstance(ModEffects.INVINCIBLE, 40, 0, false, false, false));
        amon.addEffect(new MobEffectInstance(ModEffects.NO_COLLIDE, 40, 0, false, false, false));
    }

    private void clearPossessionEffects(ServerPlayer amon) {
        amon.removeEffect(MobEffects.INVISIBILITY);
        amon.removeEffect(ModEffects.INVINCIBLE);
        amon.removeEffect(ModEffects.NO_COLLIDE);
        restorePossessionScale(amon);
    }

    private void shrinkForPossession(ServerPlayer amon) {
        if (amon.getAttribute(Attributes.SCALE) == null || !Double.isNaN(prePossessionScale)) {
            return;
        }
        prePossessionScale = amon.getAttribute(Attributes.SCALE).getBaseValue();
        amon.getAttribute(Attributes.SCALE).setBaseValue(prePossessionScale * 0.45D);
    }

    private void restorePossessionScale(ServerPlayer amon) {
        if (amon.getAttribute(Attributes.SCALE) == null || Double.isNaN(prePossessionScale)) {
            return;
        }
        amon.getAttribute(Attributes.SCALE).setBaseValue(prePossessionScale);
        prePossessionScale = Double.NaN;
    }

    /**
     * 致命伤时的死亡转移：消耗一名成熟宿主续命。
     *
     * @return true 表示已夺舍（死亡应被取消）；false 表示无成熟宿主（真正死亡）。
     */
    public boolean tryDeathTransfer() {
        if (!(player instanceof ServerPlayer amon))
            return false;
        while (true) {
            UUID host = pickAliveMaturedHost(amon);
            if (host == null)
                return false;
            if (usurp(host)) {
                amon.displayClientMessage(Component.translatable("message.noellesroles.amon.death_transfer")
                        .withStyle(ChatFormatting.DARK_PURPLE), true);
                return true;
            }
            // usurp 失败已将该宿主移除，继续尝试下一个。
        }
    }

    private UUID pickAliveMaturedHost(ServerPlayer amon) {
        UUID best = null;
        double bestDist = Double.MAX_VALUE;
        for (UUID uuid : new ArrayList<>(maturedHosts)) {
            Player host = amon.level().getPlayerByUUID(uuid);
            if (host == null || !GameUtils.isPlayerAliveAndSurvival(host)) {
                maturedHosts.remove(uuid);
                continue;
            }
            double d = amon.distanceToSqr(host);
            if (d < bestDist) {
                bestDist = d;
                best = uuid;
            }
        }
        return best;
    }

    /** 夺舍指定宿主：杀死宿主、传送到其位置、顶替其皮肤与名字。 */
    private boolean usurp(UUID hostUuid) {
        if (!(player instanceof ServerPlayer amon))
            return false;
        if (!(amon.level() instanceof ServerLevel level))
            return false;
        Player hostPlayer = level.getPlayerByUUID(hostUuid);
        if (!(hostPlayer instanceof ServerPlayer host) || !GameUtils.isPlayerAliveAndSurvival(host)) {
            seeds.remove(hostUuid);
            maturedHosts.remove(hostUuid);
            return false;
        }

        // 阿蒙抛下的旧躯壳位置（用于生成阿蒙自己的尸体）。
        Vec3 amonOldPos = amon.position();
        float amonOldYRot = amon.getYHeadRot();

        // 宿主被夺舍：不生成宿主尸体（躯体被阿蒙鸠占）。
        GameUtils.forceKillPlayer(host, false, null, GameConstants.DeathReasons.AMON_USURP);
        // 阿蒙抛下原来的躯壳：在旧位置生成阿蒙自己的尸体。
        spawnOwnBody(amon, level, amonOldPos, amonOldYRot);

        // 阿蒙夺舍后传送到一个随机房间（而非自己的房间或宿主旁边），只顶替宿主外观。
        GameUtils.teleportToRandomRoom(amon);
        setDisguise(hostUuid);

        usurpCount++;
        hasUsurped = true;
        controlCount++;
        seeds.remove(hostUuid);
        maturedHosts.remove(hostUuid);

        amon.displayClientMessage(Component.translatable("message.noellesroles.amon.usurp_done")
                .withStyle(ChatFormatting.DARK_PURPLE), true);
        sync();
        return true;
    }

    /**
     * 控制名额已满时的直接寄生杀死：跳过附身/操控，直接令成熟宿主死亡（彻底寄生状态），
     * 不生成宿主尸体（被寄生占据），在宿主位置生成阿蒙的寄生躯壳。
     */
    private void directParasiteKill(ServerPlayer target) {
        if (!(player instanceof ServerPlayer amon) || !(amon.level() instanceof ServerLevel level))
            return;
        if (!GameUtils.isPlayerAliveAndSurvival(target))
            return;
        Vec3 targetPos = target.position();
        float targetYRot = target.getYRot();
        // 令宿主死亡，不生成宿主尸体（已被寄生占据）
        GameUtils.forceKillPlayer(target, false, null, GameConstants.DeathReasons.AMON_USURP);
        // 在宿主位置生成阿蒙的寄生躯壳
        spawnOwnBody(amon, level, targetPos, targetYRot);
        amon.displayClientMessage(Component.translatable("message.noellesroles.amon.direct_parasite")
                .withStyle(ChatFormatting.DARK_PURPLE), true);
        sync();
    }

    /** 在指定位置生成阿蒙自己的尸体（夺舍时抛下的旧躯壳，死因 AMON_USURP）。 */
    private void spawnOwnBody(ServerPlayer amon, ServerLevel level, Vec3 pos, float yRot) {
        PlayerBodyEntity body = TMMEntities.PLAYER_BODY.create(level);
        if (body == null)
            return;
        body.getAttribute(Attributes.SCALE).setBaseValue(amon.getAttributeValue(Attributes.SCALE));
        PlayerBodyEntityComponent bodycca = body.getComponent();
        bodycca.setDeathReason(GameConstants.DeathReasons.AMON_USURP.toString(), false);
        body.setPlayerUuid(amon.getUUID());
        bodycca.setOwnerName(amon.getScoreboardName(), false);

        body.moveTo(pos.x, pos.y, pos.z, yRot, 0f);
        body.setYRot(yRot);
        body.setYHeadRot(yRot);
        level.addFreshEntity(body);
        bodycca.playerRole = ModRoles.AMON.identifier();
        bodycca.sync();
    }

    private void setDisguise(UUID hostUuid) {
        disguiseTarget = hostUuid;
        if (!(player instanceof ServerPlayer amon) || !(amon.level() instanceof ServerLevel level))
            return;
        AmonSkinS2CPacket packet = new AmonSkinS2CPacket(amon.getUUID(), hostUuid);
        for (ServerPlayer p : level.players()) {
            ServerPlayNetworking.send(p, packet);
        }
    }

    /** 清除阿蒙伪装（向所有客户端广播）。在真正死亡 / 重置 / 角色变更时调用。 */
    public void clearDisguise() {
        if (disguiseTarget == null)
            return;
        disguiseTarget = null;
        if (!(player instanceof ServerPlayer amon) || !(amon.level() instanceof ServerLevel level))
            return;
        AmonSkinS2CPacket packet = new AmonSkinS2CPacket(amon.getUUID(), null);
        for (ServerPlayer p : level.players()) {
            ServerPlayNetworking.send(p, packet);
        }
    }

    /**
     * 游戏结算钩子（供 CustomWinnerClass 调用）。
     * 阿蒙时刻进行中（以统一时刻管理 {@link MomentManager#isActive} 为准）：一律锁局，返回 {@code NONE}
     * 阻止常规结算，直到时刻结束（自然结束由 {@link #declareWin} 宣布阿蒙独立胜利，
     * 或阿蒙真正死亡时由 {@link #endFinaleOnDeath} 解除锁局）后才恢复自然结算。
     * 否则：若存在持有 ≥1 寄宿体的存活阿蒙则开启终幕并阻止本次结算；
     * 都不成立时返回 {@code NOT_MODIFY} 让常规结算继续（阿蒙按常规失败）。
     */
    public static GameUtils.WinStatus handleGameEnd(ServerLevel level, GameUtils.WinStatus pendingStatus) {
        // 锁局：时刻还开着就不允许任何常规阵营结算（好人死绝 / 杀手全灭 / 时间耗尽都算）。
        // 这里直接问统一时刻管理，而不是只看某个 AmonRoleData 的 finalePhase——回溯、转职等
        // 会重建/还原职业数据，只有 MomentManager 的「本时刻仍活动」才是全局权威口径。
        if (isMomentActive(level)) {
            return GameUtils.WinStatus.NONE;
        }
        SREGameWorldComponent game = SREGameWorldComponent.KEY.get(level);
        boolean block = false;
        for (ServerPlayer p : level.players()) {
            if (!GameUtils.isPlayerAliveAndSurvival(p) || !game.isRole(p, ModRoles.AMON))
                continue;
            AmonRoleData comp = RoleData.getNullable(AmonRoleData.class, p);
            if (!RoleData.isAttached(comp))
                continue;
            if (comp.finalePhase) {
                block = true;
            } else if (pendingStatus != GameUtils.WinStatus.NONE && comp.maturedHosts.size() >= 1) {
                // 仅在常规游戏「本应结束」时（杀手/乘客/超时等结算）才进入终幕；
                // 若 pendingStatus 为 NONE（场上平民与杀手都还活着），不可提前触发阿蒙时刻。
                // 亡命徒（难民修饰符变来的）期间 startFinale() 会拒绝启动，此时不阻断结算。
                if (comp.startFinale()) {
                    block = true;
                }
            }
        }
        return block ? GameUtils.WinStatus.NONE : GameUtils.WinStatus.NOT_MODIFY;
    }

    /** 阿蒙时刻（终幕）是否正在进行；以统一时刻管理为权威口径。 */
    public static boolean isMomentActive(ServerLevel level) {
        return level != null && MomentManager.isActive(level, MomentType.AMON);
    }

    /**
     * 锁局要否决的是普通阵营结算：杀手胜利 / 平民胜利 / 时间耗尽。
     * 其它独立胜利职业（老鹰、纵火犯、布谷鸟等）已经直接执行的结算不在此列，不撤销它们。
     */
    public static boolean isOrdinaryEnding(GameUtils.WinStatus status) {
        return status == GameUtils.WinStatus.KILLERS || status == GameUtils.WinStatus.PASSENGERS
                || status == GameUtils.WinStatus.TIME;
    }

    /**
     * 检查游戏是否即将结束（杀手全灭或平民全灭），作为 handleGameEnd 的兜底安全网。
     * 确保持有时之虫的阿蒙不会因 AllowGameEnd.EVENT 时序/游戏模式差异而错过终幕。
     */
    private static boolean isGameEnding(ServerPlayer amon, SREGameWorldComponent game) {
        boolean killerAlive = false;
        boolean innocentAlive = false;
        for (ServerPlayer p : amon.serverLevel().players()) {
            if (!GameUtils.isPlayerAliveAndSurvival(p))
                continue;
            if (p == amon)
                continue; // 阿蒙自己是中立，不计入平民或杀手
            if (game.isKillerTeam(p))
                killerAlive = true;
            else if (game.isInnocent(p))
                innocentAlive = true;
        }
        // 平民全灭（杀手胜利）或杀手全灭（平民胜利）→ 游戏应结束
        return !innocentAlive || !killerAlive;
    }

    /**
     * 开启终幕（阿蒙时刻）：寄宿体回归为备用能力、窃取全场物品、发光、全服播报。
     *
     * <p>
     * <b>亡命徒时刻期间不允许触发</b>：难民修饰符复活成亡命徒后，{@code RefugeeComponent.isAnyRevivals}
     * 为 true 的整段时间里，全服处于亡命徒专属流程（技能禁用、时间冻结/回拨、结算由亡命徒接管）。
     * 此时若启动阿蒙时刻，会和亡命徒的「最后的挣扎」表现与胜负判定互相打架，故直接跳过本次触发；
     * 亡命徒流程结束后（{@code isAnyRevivals} 归位 false）下一个 tick / 下一次结算会重新尝试。
     * 另外由 {@link MomentManager#trigger} 保证一局只触发一次：终幕结束后即便条件再次满足，
     * 也不会重新开场。
     *
     * @return true 表示已进入终幕；false 表示未开启（条件不满足、处于亡命徒时刻或本局已触发过）。
     */
    public boolean forceStartMoment() {
        if (!(player instanceof ServerPlayer amon))
            return false;
        SREGameWorldComponent game = SREGameWorldComponent.KEY.get(amon.level());
        if (game.getGameStatus() != SREGameWorldComponent.GameStatus.ACTIVE
                || !game.isRole(amon, ModRoles.AMON) || !amon.isAlive()
                || !GameUtils.isPlayerAliveAndSurvival(amon) || refugeeSuspended || finalePhase)
            return false;
        return startFinale();
    }

    private boolean startFinale() {
        if (!(player instanceof ServerPlayer amon) || !(amon.level() instanceof ServerLevel level) || finalePhase)
            return false;
        // 亡命徒（难民修饰符变来的）期间禁止触发阿蒙时刻。
        if (isDesperadoMoment(level))
            return false;
        // 统一时刻入口：一局仅触发一次；已触发过则保持终幕结束后的状态，不重新开场。
        if (!MomentManager.trigger(level, MomentType.AMON))
            return false;
        finalePhase = true;
        finaleTicks = FINALE_TICKS;
        reserveLives = maturedHosts.size();
        // 若有附身残留状态（缩形等），先清理
        if (possessTarget != null) {
            clearPossessionEffects(amon);
            possessTarget = null;
            possessTicks = 0;
            homePos = null;
        }
        // 终幕形态：8 倍体型
        amon.getAttribute(Attributes.SCALE).setBaseValue(1.0D);
        prePossessionScale = Double.NaN;
        // 寄宿体回归阿蒙：清空潜伏/成熟状态。
        maturedHosts.clear();
        seeds.clear();
        applyGlow(amon);
        stealItems(amon, level);
        broadcastFinale(level, true);
        // 回放记录：阿蒙时刻触发
        ReplayEventLog.record("replay.event.moment.amon", ReplayEventLog.player(amon));
        sync();
        return true;
    }

    /**
     * 当前是否处于「亡命徒时刻」（难民修饰符复活成亡命徒后的整段时间）。
     *
     * <p>
     * 除了 {@link RefugeeComponent#isAnyRevivals}，还兜底检查场上是否存在存活的亡命徒
     * （{@code TMMRoles.LOOSE_END}）——若 {@code isAnyRevivals} 因时序问题已被复位但亡命徒仍在场上，
     * 同样不应让阿蒙时刻插进来。
     */
    private static boolean isDesperadoMoment(ServerLevel level) {
        if (RefugeeComponent.KEY.get(level).isAnyRevivals)
            return true;
        SREGameWorldComponent game = SREGameWorldComponent.KEY.get(level);
        for (ServerPlayer p : level.players()) {
            if (game.isRole(p, TMMRoles.LOOSE_END) && GameUtils.isPlayerAliveAndSurvival(p))
                return true;
        }
        return false;
    }

    /**
     * 全服「阿蒙时刻」表现层：
     * active=true → 播报「杀死阿蒙」、播放音效、触发全局状态栏与偏灰滤镜、播放小丑音乐；
     * active=false → 关闭上述表现（客户端据此停止音乐/滤镜/状态栏）。
     */
    private void broadcastFinale(ServerLevel level, boolean active) {
        AmonFinaleS2CPacket finalePacket = new AmonFinaleS2CPacket(active);
        for (ServerPlayer p : level.players()) {
            ServerPlayNetworking.send(p, finalePacket);
            if (active) {
                ServerPlayNetworking.send(p, new BroadcastMessageS2CPacket(
                        Component.translatable("message.noellesroles.amon.finale_start")
                                .withStyle(ChatFormatting.DARK_PURPLE, ChatFormatting.BOLD)));
                ServerPlayNetworking.send(p, new TriggerStatusBarPayload("AmonFinale"));
                // 登场音效：在每名玩家所在位置播放，确保全员可闻（音乐由客户端环境音循环播放）。
                level.playSound(null, p.getX(), p.getY(), p.getZ(),
                        SoundEvents.WITHER_SPAWN, SoundSource.MASTER, 1.0F, 0.8F);
            }
        }
    }

    private void tickFinale(ServerPlayer amon, SREGameWorldComponent game) {
        ServerLevel level = amon.serverLevel();
        // 统一时刻管理是终幕的权威口径：时刻已被结束（被外部关闭）时立刻解除终幕状态，避免状态分叉。
        if (!isMomentActive(level)) {
            finalePhase = false;
            finaleTicks = 0;
            broadcastFinale(level, false);
            sync();
            return;
        }
        if (!finalePhase) {
            // 时刻仍在但本地标志因回溯/数据还原丢失：把终幕状态补回来（倒计时按统一时刻进度换算）。
            finalePhase = true;
            sync();
        }
        applyGlow(amon);
        // 杀光其余所有人 → 立即获胜。
        if (countOtherAlive(amon) == 0) {
            declareWin(amon);
            return;
        }
        // 计时交给统一时刻管理推进（亡命徒插队期间自动暂停），这里只读进度换算剩余时间。
        finaleTicks = Math.max(0, FINALE_TICKS - MomentManager.progress(level, MomentType.AMON));
        if (finaleTicks <= 0) {
            declareWin(amon);
            return;
        }
        if (finaleTicks % 20 == 0)
            sync();
    }

    private void applyGlow(ServerPlayer amon) {
        if (!amon.hasEffect(MobEffects.GLOWING)) {
            amon.addEffect(new MobEffectInstance(MobEffects.GLOWING, FINALE_TICKS + 40, 0, false, false, false));
        }
    }

    private int countOtherAlive(ServerPlayer amon) {
        int n = 0;
        for (ServerPlayer p : amon.serverLevel().players()) {
            if (p != amon && GameUtils.isPlayerAliveAndSurvival(p))
                n++;
        }
        return n;
    }

    private void declareWin(ServerPlayer amon) {
        if (!(amon.level() instanceof ServerLevel level))
            return;
        finalePhase = false;
        broadcastFinale(level, false);
        MomentManager.end(level, MomentType.AMON);
        RoleUtils.customWinnerWin(level, GameUtils.WinStatus.CUSTOM,
                ModRoles.AMON_ID.getPath(), OptionalInt.of(ModRoles.AMON.color()));
    }

    /**
     * 阿蒙在终幕中真正死亡（无备用能力可逃脱）：关闭全服终幕表现，
     * 否则「杀死阿蒙」状态栏/音乐/滤镜会残留。
     */
    public void endFinaleOnDeath() {
        if (!(player instanceof ServerPlayer) || !(player.level() instanceof ServerLevel level))
            return;
        // 判据取统一时刻管理：即使 finalePhase 因回溯/数据还原与时刻状态分叉，也要把时刻关掉，
        // 否则锁局会一直卡住、对局永远等不到自然结算。
        if (!finalePhase && !isMomentActive(level))
            return;
        releaseFinale();
        finalePhase = false;
        finaleTicks = 0;
        sync();
    }

    /** 终幕续命/逃脱：消耗一个备用能力，瞬移逃脱并短暂无敌。无备用能力则真正死亡。 */
    public boolean tryFinaleEscape() {
        if (!(player instanceof ServerPlayer amon) || reserveLives <= 0)
            return false;
        reserveLives--;
        blinkAway(amon);
        amon.addEffect(new MobEffectInstance(ModEffects.INVINCIBLE, 40, 0, false, false, false));
        amon.addEffect(new MobEffectInstance(ModEffects.NO_COLLIDE, 40, 0, false, false, false));
        amon.displayClientMessage(Component.translatable("message.noellesroles.amon.finale_escape", reserveLives)
                .withStyle(ChatFormatting.DARK_PURPLE), true);
        sync();
        return true;
    }

    private void blinkAway(ServerPlayer amon) {
        // 终幕被击中时传送到随机房间，而非往旁边随机移动
        GameUtils.teleportToRandomRoom(amon);
    }

    /**
     * 窃取全场存活玩家的随机一件物品（钥匙/信件/食物饮料除外）。
     * 枪械、弓与警长阵营玩家身上的武器改为复制，目标保留原物品；其余物品夺走。
     */
    private void stealItems(ServerPlayer amon, ServerLevel level) {
        SREGameWorldComponent game = SREGameWorldComponent.KEY.get(level);
        for (ServerPlayer p : level.players()) {
            if (p == amon || !GameUtils.isPlayerAliveAndSurvival(p))
                continue;
            Inventory inv = p.getInventory();
            List<Integer> slots = new ArrayList<>();
            for (int i = 0; i < inv.getContainerSize(); i++) {
                ItemStack s = inv.getItem(i);
                if (s.isEmpty() || isProtectedItem(s))
                    continue;
                slots.add(i);
            }
            if (slots.isEmpty())
                continue;
            int slot = slots.get(amon.getRandom().nextInt(slots.size()));
            ItemStack stack = inv.getItem(slot);
            ItemStack stolen = stack.copy();
            // 枪械/弓，以及警长阵营玩家的武器：复制给阿蒙，目标保留；其他物品：夺走。
            boolean copied = stack.is(TMMItemTags.GUNS) || stack.is(TMMItemTags.BOWS)
                    || (game.isVigilanteTeam(p) && isWeapon(stack));
            if (!copied) {
                inv.setItem(slot, ItemStack.EMPTY);
            }
            insertStolenItem(amon, stolen);
        }
    }

    /** 判定警长阵营玩家的武器（含通用枪械、弓弩与职业专属近战/魔法武器）。 */
    private static boolean isWeapon(ItemStack stack) {
        if (stack.isEmpty())
            return false;
        Item item = stack.getItem();
        return stack.is(TMMItemTags.GUNS)
                || stack.is(TMMItemTags.HELD_LIKE_GUNS_ITEMS)
                || stack.is(TMMItemTags.HELD_LIKE_BAT_ITEMS)
                || stack.is(TMMItemTags.BOWS)
                || stack.is(Items.BOW) || stack.is(Items.CROSSBOW) || stack.is(Items.TRIDENT)
                || item instanceof TrainWeapon
                || item instanceof HeldLikeRevolver
                || item instanceof HeldLikeBat
                || item instanceof KnifeItem
                || item instanceof BatonItem
                || item instanceof NunchuckItem
                || item instanceof RiotShieldItem
                || item instanceof StarScepterItem
                || item instanceof ApprenticeWandItem
                || item instanceof SwordItem
                || item instanceof AxeItem
                || item instanceof MaceItem
                || item instanceof TridentItem;
    }

    private boolean insertStolenItem(ServerPlayer amon, ItemStack stolen) {
        if (RoleUtils.insertStackInFreeSlot(amon, stolen)) {
            return true;
        }
        return insertIntoBundle(amon, stolen);
    }

    private boolean insertIntoBundle(ServerPlayer amon, ItemStack stack) {
        for (int i = 0; i < amon.getInventory().getContainerSize(); i++) {
            ItemStack bundle = amon.getInventory().getItem(i);
            if (!bundle.is(Items.BUNDLE)) {
                continue;
            }
            BundleContents.Mutable contents = new BundleContents.Mutable(
                    bundle.getOrDefault(DataComponents.BUNDLE_CONTENTS, BundleContents.EMPTY));
            int inserted = contents.tryInsert(stack);
            if (inserted > 0) {
                bundle.set(DataComponents.BUNDLE_CONTENTS, contents.toImmutable());
                return stack.isEmpty();
            }
        }
        return false;
    }

    private boolean isProtectedItem(ItemStack s) {
        return s.is(TMMItems.KEY) || s.is(TMMItems.IRON_DOOR_KEY) || s.is(TMMItems.LETTER)
                || s.is(ModItems.LETTER_ITEM) || s.is(ModItems.COURIER_MAIL) || s.is(ModItems.RECEIVED_MAIL)
                || isFoodOrDrink(s);
    }

    /** 食物与饮料不予窃取（与 MapStatusBarRuntime 的判定保持一致）。 */
    private boolean isFoodOrDrink(ItemStack s) {
        return s.get(DataComponents.FOOD) != null
                || s.getItem() instanceof CocktailItem
                || s.getItem() instanceof PotionItem
                || s.getItem() instanceof HoneyBottleItem
                || s.is(FOOD_DRINK_TAG)
                || s.is(SEItems.DRINKS);
    }

    /** 保存节点后临时旁观，不走死亡链，也不消耗宿主或备用生命。 */
    public void suspendForRefugee() {
        if (!(player instanceof ServerPlayer amon) || refugeeSuspended)
            return;
        refugeeSuspended = true;
        if (possessTarget != null)
            clearPossessionEffects(amon);
        clearDisguise();
        if (finalePhase)
            broadcastFinale(amon.serverLevel(), false);
        amon.setCamera(amon);
        amon.setGameMode(net.minecraft.world.level.GameType.SPECTATOR);
        io.wifi.starrailexpress.compat.TrainVoicePlugin.resetPlayer(amon.getUUID());
        sync();
    }

    /** 全体玩家恢复后再恢复外观，避免先于宿主复活而误取消附身。 */
    public void resumeAfterRefugee(CompoundTag state) {
        readFromRewindNbt(state, player.registryAccess());
        refugeeSuspended = false;
        if (player instanceof ServerPlayer amon) {
            if (possessTarget != null) {
                refreshPossessionEffects(amon);
                // 完整节点已包含缩形属性；兼容旧版局部恢复时也恢复缩形。
                if (!Double.isNaN(prePossessionScale) && amon.getAttribute(Attributes.SCALE) != null)
                    amon.getAttribute(Attributes.SCALE).setBaseValue(prePossessionScale * 0.45D);
            }
            setDisguise(disguiseTarget);
            if (finalePhase)
                broadcastFinale(amon.serverLevel(), true);
        }
        sync();
    }

    /** 回溯必须保存服务端权威数据，不能仅保存供 HUD 使用的虫子计数。 */
    @Override
    public void writeToRewindNbt(CompoundTag tag, HolderLookup.Provider provider) {
        writeToSyncNbt(tag, provider);
        CompoundTag incubation = new CompoundTag();
        seeds.forEach((uuid, ticks) -> incubation.putInt(uuid.toString(), ticks));
        tag.put("Incubation", incubation);
        if (disguiseTarget != null)
            tag.putUUID("Disguise", disguiseTarget);
        tag.putInt("PossessTicks", possessTicks);
        if (homePos != null) {
            tag.putDouble("HomeX", homePos.x);
            tag.putDouble("HomeY", homePos.y);
            tag.putDouble("HomeZ", homePos.z);
        }
        tag.putFloat("HomeYRot", homeYRot);
        tag.putDouble("PrePossessionScale", prePossessionScale);
    }

    /** 恢复虫子进度、宿主、附身、伪装及终幕资源，不触发夺舍或重新窃取物品。 */
    @Override
    public void readFromRewindNbt(CompoundTag tag, HolderLookup.Provider provider) {
        readFromSyncNbt(tag, provider);
        seeds.clear();
        CompoundTag incubation = tag.getCompound("Incubation");
        for (String uuid : incubation.getAllKeys())
            seeds.put(UUID.fromString(uuid), incubation.getInt(uuid));
        maturedHosts.clear();
        maturedHosts.addAll(clientMaturedHosts);
        disguiseTarget = tag.hasUUID("Disguise") ? tag.getUUID("Disguise") : null;
        possessTarget = clientPossessTarget;
        possessTicks = tag.getInt("PossessTicks");
        homePos = tag.contains("HomeX")
                ? new Vec3(tag.getDouble("HomeX"), tag.getDouble("HomeY"), tag.getDouble("HomeZ")) : null;
        homeYRot = tag.getFloat("HomeYRot");
        prePossessionScale = tag.contains("PrePossessionScale")
                ? tag.getDouble("PrePossessionScale") : Double.NaN;
    }

    @Override
    public void writeToSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider provider) {
        // 仅同步给阿蒙本人（见 shouldSyncWith）：写计数避免对其他人泄露；
        // 成熟宿主 UUID 与锁定目标也仅发往阿蒙本人，供其背包选目标界面使用。
        tag.putInt("Seeds", seeds.size());
        tag.putInt("Matured", maturedHosts.size());
        net.minecraft.nbt.ListTag seedList = new net.minecraft.nbt.ListTag();
        for (UUID u : seeds.keySet()) {
            seedList.add(net.minecraft.nbt.StringTag.valueOf(u.toString()));
        }
        tag.put("SeedHosts", seedList);
        net.minecraft.nbt.ListTag maturedList = new net.minecraft.nbt.ListTag();
        for (UUID u : maturedHosts) {
            maturedList.add(net.minecraft.nbt.StringTag.valueOf(u.toString()));
        }
        tag.put("MaturedHosts", maturedList);
        if (possessTarget != null)
            tag.putUUID("Possess", possessTarget);
        tag.putInt("UsurpCount", usurpCount);
        tag.putBoolean("HasUsurped", hasUsurped);
        tag.putInt("SeedCap", seedCap);
        tag.putInt("ControlCount", controlCount);
        tag.putBoolean("Finale", finalePhase);
        tag.putInt("FinaleTicks", finaleTicks);
        tag.putInt("Reserve", reserveLives);
    }

    @Override
    public void readFromSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider provider) {
        clientSeeds = tag.getInt("Seeds");
        clientMatured = tag.getInt("Matured");
        clientSeedHosts.clear();
        net.minecraft.nbt.ListTag seedList = tag.getList("SeedHosts", net.minecraft.nbt.Tag.TAG_STRING);
        for (int i = 0; i < seedList.size(); i++) {
            try {
                clientSeedHosts.add(UUID.fromString(seedList.getString(i)));
            } catch (IllegalArgumentException ignored) {
            }
        }
        clientMaturedHosts.clear();
        net.minecraft.nbt.ListTag maturedList = tag.getList("MaturedHosts", net.minecraft.nbt.Tag.TAG_STRING);
        for (int i = 0; i < maturedList.size(); i++) {
            try {
                clientMaturedHosts.add(UUID.fromString(maturedList.getString(i)));
            } catch (IllegalArgumentException ignored) {
            }
        }
        clientPossessTarget = tag.hasUUID("Possess") ? tag.getUUID("Possess") : null;
        usurpCount = tag.getInt("UsurpCount");
        hasUsurped = tag.getBoolean("HasUsurped");
        seedCap = tag.getInt("SeedCap");
        controlCount = tag.getInt("ControlCount");
        finalePhase = tag.getBoolean("Finale");
        finaleTicks = tag.getInt("FinaleTicks");
        reserveLives = tag.getInt("Reserve");
    }


}
