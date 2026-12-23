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

package org.agmas.noellesroles.init;

import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.api.RoleComponent;
import io.wifi.starrailexpress.api.RoleSkill;
import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.api.data.RoleData;
import io.wifi.starrailexpress.cca.SREAbilityPlayerComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerPsychoComponent;
import io.wifi.starrailexpress.cca.SREPlayerShopComponent;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.game.modes.funny.SREEvilWarGameMode;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.game.roles.SpecialGameModeRoles;
import io.wifi.starrailexpress.event.OnPlayerDeathWithBody;
import org.agmas.noellesroles.game.roles.innocence.nurse.NurseRole;
import org.agmas.noellesroles.game.roles.innocence.central_control.CentralControlRole;
import org.agmas.noellesroles.game.roles.killer.boom_maniac.BoomManiacRole;
import io.wifi.starrailexpress.index.TMMItems;
import io.wifi.starrailexpress.util.SREItemUtils;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.agmas.harpymodloader.events.ModdedRoleAssigned;
import org.agmas.harpymodloader.events.ModdedRoleRemoved;
import org.agmas.noellesroles.ConfigWorldComponent;
import org.agmas.noellesroles.RicesRoleRhapsody;
import org.agmas.noellesroles.component.FoodDrinkGlowComponent;
import org.agmas.noellesroles.component.InfectedPlayerComponent;
import org.agmas.noellesroles.component.ModComponents;
import org.agmas.noellesroles.component.PlayerVolumeComponent;
import org.agmas.noellesroles.config.NoellesRolesConfig;
import org.agmas.noellesroles.content.effects.TimeStopEffect;
import org.agmas.noellesroles.role_data.innocence.AccountantRoleData;
import org.agmas.noellesroles.role_data.innocence.AlchemistRoleData;
import org.agmas.noellesroles.game.roles.innocence.attendant.AttendantHandler;
import org.agmas.noellesroles.role_data.innocence.GhostRoleData;
import org.agmas.noellesroles.game.roles.neutral.priest.PriestRole;
import org.agmas.noellesroles.game.roles.neutral.mushroom_scholar.MushroomScholarRole;
import org.agmas.noellesroles.role_data.innocence.ClockmakerRoleData;
import org.agmas.noellesroles.role_data.innocence.ConductorRoleData;
import org.agmas.noellesroles.role_data.innocence.NoiseMakerRoleData;
import org.agmas.noellesroles.role_data.innocence.ReturnTravelerRoleData;
import org.agmas.noellesroles.role_data.innocence.RiftWalkerRoleData;
import org.agmas.noellesroles.role_data.innocence.SaltedFishRoleData;
import org.agmas.noellesroles.role_data.killer.BloodFeudistRoleData;
import org.agmas.noellesroles.role_data.killer.ScattererRoleData;
import org.agmas.noellesroles.role_data.killer.DIORoleData;
import org.agmas.noellesroles.role_data.killer.DelayerRoleData;
import org.agmas.noellesroles.role_data.killer.EmbalmerRoleData;
import org.agmas.noellesroles.role_data.killer.MaChenXuRoleData;
import org.agmas.noellesroles.game.roles.killer.manipulator.InControlCCA;
import org.agmas.noellesroles.role_data.innocence.BuilderRoleData;
import org.agmas.noellesroles.role_data.innocence.BarbarianRoleData;
import org.agmas.noellesroles.content.item.ora.OraPunchManager;
import org.agmas.noellesroles.role_data.vigilante.MagicApprenticeRoleData;
import org.agmas.noellesroles.role_data.innocence.FortunetellerRoleData;
import org.agmas.noellesroles.role_data.neutral.AmonRoleData;
import org.agmas.noellesroles.role_data.innocence.StarGathererRoleData;
import org.agmas.noellesroles.role_data.killer.PoolerRoleData;
import org.agmas.noellesroles.role_data.neutral.CandleBearerRoleData;
import org.agmas.noellesroles.role_data.neutral.DaywalkerRoleData;
import org.agmas.noellesroles.role_data.neutral.CuckooRoleData;
import org.agmas.noellesroles.role_data.neutral.EchoListenerRoleData;
import org.agmas.noellesroles.role_data.neutral.RecorderRoleData;
import org.agmas.noellesroles.role_data.neutral.MorticianBodyMakerRoleData;
import org.agmas.noellesroles.role_data.innocence.LeatherPigRoleData;
import org.agmas.noellesroles.role_data.innocence.TomatoHeadRoleData;
import org.agmas.noellesroles.role_data.innocence.WatchmanRoleData;
import org.agmas.noellesroles.role_data.neutral.PhantomSpiritRoleData;
import org.agmas.noellesroles.role_data.neutral.ZhangAngelRoleData;
import org.agmas.noellesroles.role_data.innocence.MagicianRoleData;
import org.agmas.noellesroles.role_data.innocence.MediumRoleData;
import org.agmas.noellesroles.role_data.killer.StalkerRoleData;
import org.agmas.noellesroles.role_data.killer.TrapperRoleData;
import org.agmas.noellesroles.role_data.killer.WraithAssassinRoleData;
import org.agmas.noellesroles.game.roles.neutral.commander.CommanderHandler;
import org.agmas.noellesroles.role_data.killer.BomberRoleData;
import org.agmas.noellesroles.role_data.killer.WarlockRoleData;
import org.agmas.noellesroles.role_data.killer.PartyRoleData;
import org.agmas.noellesroles.role_data.killer.SpellbreakerRoleData;
import org.agmas.noellesroles.role_data.killer.WatcherRoleData;
import org.agmas.noellesroles.role_data.killer.YouluRoleData;
import org.agmas.noellesroles.game.roles.killer.nature_spirit.NatureSpiritRole;
import org.agmas.noellesroles.role_data.neutral.NianShouRoleData;
import org.agmas.noellesroles.role_data.neutral.PelicanRoleData;
import org.agmas.noellesroles.game.roles.neutral.puppeteer.PuppeteerPlayerComponent;
import org.agmas.noellesroles.game.roles.vigilante.genshin.TartagliaRole;
import org.agmas.noellesroles.role_data.neutral.ThiefRoleData;
import org.agmas.noellesroles.role_data.neutral.VultureRoleData;
import org.agmas.noellesroles.role_data.neutral.VoiceChangerRoleData;
import org.agmas.noellesroles.role_data.neutral.PhantomMusicianRoleData;
import org.agmas.noellesroles.role_data.killer.ImitatorRoleData;
import org.agmas.noellesroles.role_data.killer.NiaoshoushouRoleData;
import org.agmas.noellesroles.role_data.special.SuperLooseEndRoleData;
import org.agmas.noellesroles.game.roles.innocence.magician.MagicianDisguiseHelper;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.role.touhou.THRedHouseRoles;
import org.agmas.noellesroles.role.touhou.THLostForestRoles;
import org.agmas.noellesroles.role.touhou.THMiscRoles;
import org.agmas.noellesroles.utils.MCItemsUtils;
import org.agmas.noellesroles.utils.MoneyUtils;
import org.agmas.noellesroles.utils.RoleUtils;

import java.util.List;
import java.util.UUID;

public class ModRolesInitialEventRegister {

    public static void register() {
        org.agmas.noellesroles.game.dragon.DragonBond.register();

        // 初始化亡灵之主事件（亡者复苏 / 角色初始化）
        org.agmas.noellesroles.game.roles.killer.undead_lord.UndeadLordHandler.init();

        // 初始化仇杀客事件
        BloodFeudistRoleData.registerEvents();
        // 初始化皮革噶的事件（疯魔推开致死→平民则小脑归因）
        LeatherPigRoleData.registerEvents();
        TomatoHeadRoleData.registerEvents();
        PhantomSpiritRoleData.registerEvents();
        ZhangAngelRoleData.registerEvents();
        BarbarianRoleData.registerEvents();
        // 欧拉一拳（不限职业，按玩家 UUID 维护连打状态）
        OraPunchManager.registerEvents();
        // 初始化操纵师操控限制（被拖入水/岩浆/虚空/摔落致死时否决并弹回）
        InControlCCA.registerEvents();
        // Spark 联动职业：连环杀手（目标更换 / 击杀奖励）与规划大师（预知任务写入 / 推荐奖励）
        org.agmas.noellesroles.role_data.killer.SerialKillerRoleData.registerEvents();
        org.agmas.noellesroles.role_data.innocence.PlannerRoleData.registerEvents();
        // 灵界行者：灵魂离体期间免疫环境杀（禁泳水域 / 岩浆 / 掉出列车等）
        org.agmas.noellesroles.role_data.innocence.SpiritWalkerRoleData.registerEvents();
        ModdedRoleAssigned.EVENT.register((player, role) -> {
            TaskWeaponRewards.onAssigned(player, role);
            SREAbilityPlayerComponent abilityPlayerComponent = (SREAbilityPlayerComponent) SREAbilityPlayerComponent.KEY
                    .get(player);
            // 通用：设置职业的初始金币数（未配置则不改变，默认 -1）；自定义职业已在 CustomNormalRole.onInit 中应用，避免覆盖开局指令对余额的调整
            int initialCoin = role.getInitialCoinCount();
            if (initialCoin >= 0 && !(role instanceof io.wifi.starrailexpress.customrole.CustomNormalRole)) {
                SREPlayerShopComponent.KEY.get(player).setBalance(initialCoin);
            }
            if (role.identifier().equals(ModRoles.BARTENDER.identifier())) {
                FoodDrinkGlowComponent.KEY.get(player).init();
            }

            if (role.identifier().equals(ModRoles.SILENT_KILLER.identifier())) {
                SREAbilityPlayerComponent.KEY.get(player).setSkillCooldown(SRE.id("silent_killer"), 60 * 20);
            }
            // 魔术师角色初始化
            if (role.identifier().equals(ModRoles.CHEF.identifier())) {
                FoodDrinkGlowComponent.KEY.get(player).init();
            }
            if (RoleUtils.compareRole(role, THLostForestRoles.KAGUYA)
                    || RoleUtils.compareRole(role, ModRoles.MAGICIAN)) {
                var magicianComponent = RoleData.getNullable(MagicianRoleData.class, player);
                {
                    // 停止疯狂模式（如果之前存在）
                    var psychoComponent = SREPlayerPsychoComponent.KEY.get(player);
                    if (psychoComponent != null) {
                        psychoComponent.clear();
                    }
                    // 随机分配一个杀手身份给魔术师（原版杀手、毒师和清道夫除外）
                    if (magicianComponent != null) {
                        magicianComponent.startDisguiseRandomRole();
                        // 被动——伪装大师：开局获得伪装职业的初始物品与初始药水效果（无敌效果除外）。
                        // 只对魔术师生效，共用同一份 RoleData 的辉夜不受影响。
                        if (RoleUtils.compareRole(role, ModRoles.MAGICIAN)) {
                            MagicianDisguiseHelper.grantDisguiseKit(player,
                                    MagicianDisguiseHelper.resolveDisguisedRole(player));
                        }
                    }
                }
                // 检查是否有指挥官，如果有则加入指挥官频道
                boolean hasCommander = player.getServer().getPlayerList().getPlayers().stream()
                        .anyMatch(p -> {
                            SREGameWorldComponent gw = SREGameWorldComponent.KEY.get(p.level());
                            var ro = gw.getRole(p);
                            if (ro != null) {
                                return ro.identifier().equals(ModRoles.COMMANDER_ID);
                            }
                            return false;
                        });
                if (hasCommander) {
                    // 魔术师加入指挥官频道
                    player.sendSystemMessage(Component.translatable("message.magician.commander_present_joined_channel")
                            .withStyle(ChatFormatting.GOLD));
                }
            }

            if (role.identifier().equals(ModRoles.DIO.identifier())) {
                // 初始化由 RoleData 在职业赋予时自动处理
            }
            if (role.identifier().equals(THRedHouseRoles.FURANDORU.identifier())) {
                // 初始化由 RoleData 在职业赋予时自动处理
            }
            if (role.identifier().equals(THRedHouseRoles.MAID_SAKUYA.identifier())) {
                SREPlayerShopComponent.KEY.get(player).setBalance(100);
            }
            if (role.identifier().equals(ModRoles.JOJO.identifier())) {
                SREPlayerShopComponent.KEY.get(player).setBalance(100);
            }
            // 初始化记录员
            if (role.identifier().equals(ModRoles.RECORDER.identifier())) {
                var recorderData = RoleData.getNullable(RecorderRoleData.class, player);
                if (recorderData != null) {
                    recorderData.initRecorder();
                }
            }
            if (role.identifier().equals(ModRoles.EXAMPLER.identifier())) {
                var tpc = SREAbilityPlayerComponent.KEY.get(player);
                tpc.init(false);
                tpc.status = 0;
                tpc.sync();
                return;
            }
            if (role.identifier().equals(ModRoles.THIEF.identifier())) {
                int totalPlayers = SREGameWorldComponent.KEY.get(player.level()).getPlayerCount();
                var tpc = RoleData.getNullable(ThiefRoleData.class, player);
                if (tpc != null) {
                    tpc.updateHonorCost(totalPlayers);
                }
            }
            if (role.identifier().equals(ModRoles.MERCENARY.identifier())) {
                // 佣兵数据在职业赋予时由 RoleData.init() 自动初始化
            }
            if (role.identifier().equals(ModRoles.WAYFARER.identifier())) {
                MCItemsUtils.clearItem(player);
                RoleUtils.insertStackInFreeSlot(player, ModItems.FAKE_REVOLVER.getDefaultInstance());
                RoleUtils.insertStackInFreeSlot(player, ModItems.FAKE_KNIFE.getDefaultInstance());
                // (WayfarerPlayerComponent.KEY.get(player)).reset();
                return;
            }
            if (role.identifier().equals(ModRoles.WIND_YAOSE.identifier())) {
                // 现在在NoellesRolesAbilityPlayerComponent serverTick中处理。
                return;
            }
            if (role.identifier().equals(ModRoles.ACCOUNTANT.identifier())) {
                // 会计角色初始化（init 由 RoleData 在职业赋予时自动调用）
                return;
            }
            if (role.identifier().equals(ModRoles.ALCHEMIST.identifier())) {
                // 药剂师角色初始化（init 由 RoleData 在职业赋予时自动调用）
                return;
            }
            // 派对狂角色初始化 - 基于开局玩家数设置threshold
            if (role.identifier().equals(ModRoles.PARTY_KILLER.identifier())) {
                int totalPlayers = SREGameWorldComponent.KEY.get(player.level()).getPlayerCount();
                RoleData.getOptional(PartyRoleData.class, player).ifPresent(pc -> pc.initThreshold(totalPlayers));
                return;
            }
            if (role.identifier().equals(TMMRoles.KILLER.identifier())) {
                player.addItem(TMMItems.KNIFE.getDefaultInstance().copy());
                return;
            }
            if (role.identifier().equals(TMMRoles.VIGILANTE.identifier())) {
                if (!SREItemUtils.hasItem(player, TMMItems.REVOLVER)) {
                    player.addItem(TMMItems.REVOLVER.getDefaultInstance().copy());
                }
                return;
            }
            if (role.identifier().equals(ModRoles.SHERIFF_ID)) {
                // 警卫角色初始化：重置任务计数
                return;
            }
            if (role.identifier().equals(ModRoles.ATTENDANT.identifier())) {
                if (player instanceof ServerPlayer sp)
                    SRE.SendRoomInfoToPlayer(sp);
                return;
            }
            if (role.identifier().equals(ModRoles.GUEST_GHOST.identifier())) {
                SREPlayerShopComponent.KEY.get(player).setBalance(100);
                SREPlayerShopComponent.KEY.get(player).sync();
                if (player instanceof ServerPlayer sp) org.agmas.noellesroles.game.roles.killer.ma_chen_xu.SackGhostItems.giveRelic(sp);
            }

            if (role.equals(ModRoles.BROADCASTER)) {
                abilityPlayerComponent.cooldown = 0;
                SREPlayerShopComponent playerShopComponent = SREPlayerShopComponent.KEY.get(player);
                playerShopComponent.setBalance(200);
                playerShopComponent.sync();
            }
            if (role.equals(ModRoles.EXECUTIONER)) {
                SREPlayerShopComponent playerShopComponent = (SREPlayerShopComponent) SREPlayerShopComponent.KEY
                        .get(player);
                playerShopComponent.setBalance(100);
            }
            if (role.equals(ModRoles.VULTURE)) {
                VultureRoleData vulturePlayerComponent = RoleData.getNullable(VultureRoleData.class, player);
                if (vulturePlayerComponent != null) {
                    vulturePlayerComponent.bodiesRequired = Math.max(1, (int) ((player.level().players().size() / 3f)
                            - Math.floor(player.level().players().size() / 6f)));
                    vulturePlayerComponent.sync();
                }
            }
            if (role.equals(ModRoles.PELICAN)) {
                var pelicanComponent = RoleData.getNullable(PelicanRoleData.class, player);
                if (pelicanComponent != null) {
                    int totalPlayers = SREGameWorldComponent.KEY.get(player.level()).getPlayerCount();
                    double percent = NoellesRolesConfig.HANDLER.instance().pelicanEatPercentage;
                    pelicanComponent.requiredEaten = Math.max(1,
                            (int) Math.ceil(totalPlayers * (percent / 100.0D)) - 1);
                    pelicanComponent.sync();
                }
            }
            if (role.equals(ModRoles.INSANE_KILLER)) {
                // 疯狂杀手数据在职业赋予时由 RoleData.init() 自动初始化
            }
            if (role.equals(ModRoles.RECORDER)) {
                final var recorderPlayerComponent = RoleData.getNullable(RecorderRoleData.class, player);
                if (recorderPlayerComponent != null) {
                    recorderPlayerComponent.initializeRoles();
                }
            }

            // 更新所有记录员的可用角色列表
            for (ServerPlayer p : player.getServer().getPlayerList().getPlayers()) {
                if (SREGameWorldComponent.KEY.get(p.level()).isRole(p, ModRoles.RECORDER)) {
                    var recorderData = RoleData.getNullable(RecorderRoleData.class, p);
                    if (recorderData != null) {
                        recorderData.updateAvailableRoles();
                    }
                }
            }
            // 记录员数据在职业赋予时由 RoleData.init() 自动初始化

            if (role.equals(ModRoles.GAMBLER)) {
                // 赌徒数据在职业赋予时由 RoleData.init() 自动初始化
            }

            if (role.equals(ModRoles.NOISEMAKER)) {
                // init 由 RoleData 在职业赋予时自动调用
            }
            if (role.equals(ModRoles.CANDLE_BEARER)) {
                // 烛台数据在职业赋予时由 RoleData.init() 自动初始化
                RoleUtils.insertStackInFreeSlot(player, Items.CANDLE.getDefaultInstance());
            }
            if (role.equals(ModRoles.CAKE_MAKER)) {
                // 蛋糕师数据在职业赋予时由 RoleData.init() 自动初始化
            }
            if (role.equals(ModRoles.AMON)) {
                // 阿蒙数据在职业赋予时由 RoleData.init() 自动初始化
            }
            // 操纵师角色初始化（init 由 RoleData 在职业赋予时自动调用）
            // 巫毒师角色初始化 - 开局75秒冷却
            if (role.equals(ModRoles.VOODOO)) {
                abilityPlayerComponent.cooldown = 100 * 20;
                abilityPlayerComponent.sync();
                return;
            }
            // if (role.equals(SHERIFF)) {
            // player.giveItemStack(TMMItems.REVOLVER.getDefaultStack());
            // org.agmas.noellesroles.game.roles.sheriff.SheriffPlayerComponent
            // sheriffPlayerComponent =
            // org.agmas.noellesroles.game.roles.sheriff.SheriffPlayerComponent.KEY.get(player);
            // sheriffPlayerComponent.reset();
            // sheriffPlayerComponent.sync();
            // }
            // 在角色分配时清除之前的跟踪者状态（如果有）
            // 但是如果跟踪者正在进化（切换角色），不清除状态
            StalkerRoleData stalkerComp = RoleData.getNullable(StalkerRoleData.class, player);
            if (stalkerComp != null && !stalkerComp.isActiveStalker()) {
                stalkerComp.clearAll();
            }

            // // 在角色分配时清除之前的傀儡师状态（如果有）
            // // 但是如果傀儡师正在操控假人（临时切换角色），不清除状态
            // PuppeteerPlayerComponent puppeteerComp = ModComponents.PUPPETEER.get(player);
            // if (!puppeteerComp.isPuppeteerMarked) {
            // puppeteerComp.clearAll();
            // }
            RicesRoleRhapsody.onRoleAssigned(player, role);
            if (role.identifier().equals(ModRoles.ELF.identifier())) {
                SREPlayerShopComponent shopComponent = SREPlayerShopComponent.KEY.get(player);
                shopComponent.setBalance(45);
                return;
            }

            // 所有 setAutoReset(false) 的职业都延续自身职业数据：
            // 只有确实处于中途换职业状态的组件才保留，其余按新一局分配重置。
            if (!role.isAutoReset()) {
                var componentKey = role.getComponentKey();
                RoleComponent component = componentKey != null ? componentKey.maybeGet(player).orElse(null) : null;
                if (component != null) {
                    boolean keepData = false;
                    if (component instanceof PuppeteerPlayerComponent puppeteer) {
                        keepData = puppeteer.isActivePuppeteer();
                    } else if (component instanceof org.agmas.noellesroles.game.roles.vigilante.returnvigilante.ReturnVigilantePlayerComponent returnVigilante) {
                        keepData = returnVigilante.isRebornTransition();
                    }
                    if (!keepData) {
                        component.init();
                    }
                }
            }
            // 画家角色初始化（init 由 RoleData 在职业赋予时自动调用）
            // 葬仪角色初始化（数据由 RoleData 在职业赋予时自动初始化）
            // 幻音师角色初始化（init 由 RoleData 在职业赋予时自动调用）
            // 教父入场音效统一由 NRGameStateEvents 在 OnGameTrueStarted 后播放，避免与开局播报重复。
            // 如果不拦截就同步
        });

        // 四季映姬离开职业时，清除德林加手枪
        // (哪来的刀)
        ModdedRoleRemoved.EVENT.register((player, role) -> {
            if (RoleUtils.compareRole(role, THMiscRoles.SHIKIEIKI)) {
                SREItemUtils.clearItem(player, (stack) -> stack.is(TMMItems.DERRINGER));
            }
        });
    }

    static {
        // 宿命的罪人技能注册：
        // 技能 1「命运的启示」(G)：近距离查看准星目标最近 3 次杀人方式
        // 技能 2「重启」(潜行+技能键)：随机死因死亡脱离，回房间 + 短暂无敌
        // 网警技能：将主手物品收进副手；副手原有物品必须放入快捷栏才能完成交换。
        // 嬉命人：两个技能（G 键发动当前技能，V 键在技能间切换）
        // 技能一「变身派对」：全场玩家互相交换皮肤并随机改变音调（冷却由统一技能系统管理，HUD 统一展示）
        // 技能二「调色盘」：8 格球形范围内所有玩家与玩家尸体各染一层随机 RGB，持续 3 分钟
        RoleSkill.register(ModRoles.EMBALMER,
                RoleSkill.skill(SRE.id("embalmer_masquerade"),
                        "skill.noellesroles.embalmer.masquerade",
                        context -> {
                            ServerPlayer player = context.player();
                            if (player.isSpectator() || !GameUtils.isPlayerAliveAndSurvival(player)) {
                                return false;
                            }
                            return EmbalmerRoleData.triggerMasquerade(player);
                        }).cooldownTicks(EmbalmerRoleData.MASQUERADE_COOLDOWN).showOnHud(true).announceToSelf(false).build(),
                RoleSkill.skill(SRE.id("embalmer_palette"),
                        "skill.noellesroles.embalmer.palette",
                        context -> {
                            ServerPlayer player = context.player();
                            if (player.isSpectator() || !GameUtils.isPlayerAliveAndSurvival(player)) {
                                return false;
                            }
                            return org.agmas.noellesroles.game.roles.killer.embalmer.EmbalmerPaletteManager
                                    .activate(player);
                        }).cooldownSeconds(60).showOnHud(true).announceToSelf(false).build());

        // 嬉命人两个功能的服务端管理器（语音互换 / 调色盘）
        org.agmas.noellesroles.game.roles.killer.embalmer.EmbalmerVoiceSwapManager.register();
        org.agmas.noellesroles.game.roles.killer.embalmer.EmbalmerPaletteManager.register();

        // 反重力方块：接触翻转重力方向（服务端权威 + 客户端同步）
        org.agmas.noellesroles.content.effects.GravityFlipManager.register();

        // 民警：两个并列可切换技能（Y 键切换），HUD 用默认统一技能栏
        // 技能一「逮捕」（冷却 75 秒）：把准心指向的被铐玩家送进 10 格内警车后座并施加「无法下车」
        // 技能二「释放」（无冷却）：对着后座里被铐住的玩家或对着警车使用，放人并摘下手铐
        RoleSkill.register(ModRoles.CIVIL_POLICE,
                RoleSkill.skill(SRE.id("civil_police_arrest"),
                        "skill.noellesroles.civil_police.arrest",
                        org.agmas.noellesroles.role.vigilante.CivilPoliceRole::arrest)
                        .cooldownSeconds(
                                org.agmas.noellesroles.role.vigilante.CivilPoliceRole.ARREST_COOLDOWN_SECONDS)
                        .showOnHud(true).announceToSelf(false).build(),
                RoleSkill.skill(SRE.id("civil_police_release"),
                        "skill.noellesroles.civil_police.release",
                        org.agmas.noellesroles.role.vigilante.CivilPoliceRole::release)
                        .targetType(entity -> entity instanceof net.minecraft.world.entity.player.Player
                                || entity instanceof org.agmas.noellesroles.vehicle.VehicleEntity)
                        .showOnHud(true).announceToSelf(false).build());

        RoleSkill.register(ModRoles.NET_COP,
                RoleSkill.skill(SRE.id("net_cop_swap_hands"),
                        "skill.noellesroles.net_cop.swap_hands",
                        context -> {
                            ServerPlayer player = context.player();
                            if (player.isSpectator() || !GameUtils.isPlayerAliveAndSurvival(player)) {
                                return false;
                            }

                            int selectedHotbarSlot = player.getInventory().selected;
                            ItemStack mainHand = player.getInventory().getItem(selectedHotbarSlot).copy();
                            ItemStack offHand = player.getOffhandItem().copy();
                            if (mainHand.isEmpty() && offHand.isEmpty()) {
                                return false;
                            }

                            if (!offHand.isEmpty()) {
                                // 与故障机器人技能相同：先清空当前手上的物品，再把副手物品插入快捷栏。
                                // 这样即使两者是同一种物品，也不会先合并到主手后再被清空。
                                if (!RoleUtils.isPlayerHasFreeSlot(player)) {
                                    return false;
                                }
                                player.getInventory().setItem(selectedHotbarSlot, ItemStack.EMPTY);
                                if (!RoleUtils.insertStackInFreeSlot(player, offHand)) {
                                    player.getInventory().setItem(selectedHotbarSlot, mainHand);
                                    return false;
                                }
                            } else {
                                player.getInventory().setItem(selectedHotbarSlot, ItemStack.EMPTY);
                            }

                            player.getInventory().offhand.set(0, mainHand);
                            player.getInventory().setChanged();
                            player.inventoryMenu.slotsChanged(player.getInventory());
                            player.inventoryMenu.broadcastChanges();
                            player.containerMenu.broadcastChanges();
                            return true;
                        }).cooldownTicks(0).showOnHud(true).announceToSelf(false).build());

        // 爆炸狂技能：将主手物品切换至副手（参考网警）
        RoleSkill.register(ModRoles.BOOM_MANIAC,
                RoleSkill.skill(SRE.id("boom_maniac_swap_hands"),
                        "skill.noellesroles.boom_maniac.swap_hands",
                        context -> BoomManiacRole.swapHeldItem(context.player()))
                        .cooldownTicks(0).showOnHud(true).announceToSelf(false).build());

        // 护士：因虚拟血量归零（dream_axe）死亡的尸体，自生成起 30 秒内可被护士透视
        OnPlayerDeathWithBody.EVENT.register((victim, killer, deathReason, body) ->
                NurseRole.onBodySpawn(victim, killer, deathReason, body));

        RoleSkill.register(ModRoles.DOOMED_SINNER,
                RoleSkill.skill(SRE.id("doomed_sinner_revelation"),
                        "skill.noellesroles.doomed_sinner.revelation",
                        context -> {
                            ServerPlayer player = context.player();
                            if (player.isSpectator()) {
                                return false;
                            }
                            ServerPlayer target = context.target() != null
                                    && player.level().getPlayerByUUID(context.target()) instanceof ServerPlayer sp
                                            ? sp
                                            : null;
                            return org.agmas.noellesroles.role_data.neutral.DoomedSinnerRoleData
                                    .revealFate(player, target);
                        }).cooldownSeconds(40).showOnHud(true).announceToSelf(false).build(),
                RoleSkill.skill(SRE.id("doomed_sinner_reboot"),
                        "skill.noellesroles.doomed_sinner.reboot",
                        context -> {
                            ServerPlayer player = context.player();
                            if (player.isSpectator()) {
                                return false;
                            }
                            return org.agmas.noellesroles.role_data.neutral.DoomedSinnerRoleData
                                    .reboot(player);
                        }).cooldownSeconds(75).shifted(true).showOnHud(true).announceToSelf(true).build());

        RoleSkill.register(ModRoles.SWORDSMAN,
                RoleSkill.skill(SRE.id("swordsman_quxue"),
                        "skill.noellesroles.swordsman.quxue",
                        context -> org.agmas.noellesroles.role.vigilante.SwordsmanRole.useQuXue(context))
                        .cooldownTicks(org.agmas.noellesroles.role.vigilante.SwordsmanRole.QUXUE_COOLDOWN_TICKS)
                        .showOnHud(true)
                        .recordReplay()
                        .announceToSelf(false)
                        .build());

        // 突击兵【蓄能】：第一次按键排空体力，再次按键恢复第一次按键扣除的体力并获得 5 秒速度 I，随后进入 60 秒冷却。
        RoleSkill.register(ModRoles.ASSAULT_TROOPER,
                RoleSkill.skill(SRE.id("assault_trooper_charge"),
                        "skill.noellesroles.assault_trooper.charge",
                        context -> org.agmas.noellesroles.game.roles.innocence.assault.AssaultTrooperRole
                                .triggerCharge(context))
                        .cooldownSeconds(org.agmas.noellesroles.game.roles.innocence.assault.AssaultTrooperRole.CHARGE_COOLDOWN_SECONDS)
                        .showOnHud(true)
                        .announceToSelf(false)
                        .build());

        // 雪傀儡【推出雪球】：把正在推的雪球猛地推出去。
        // 冷却 30 秒，由默认技能 HUD（showOnHud）在客户端显示冷却；
        // handler 返回 false（没有雪球可推）时不消耗冷却，见 RoleSkill 的 used 判定。
        RoleSkill.register(ModRoles.SNOW_GOLEM,
                RoleSkill.skill(SRE.id("snow_golem_push_snowball"),
                        "skill.noellesroles.snow_golem.push_snowball",
                        context -> org.agmas.noellesroles.game.roles.neutral.snow_golem.SnowGolemRole
                                .launchSnowball(context.player()))
                        .cooldownSeconds(30)
                        .showOnHud(true)
                        .announceToSelf(false)
                        .build());

        // 金属怪：两个非 shifted 技能，按 V 键在「钢卷形态」与「致命强化」之间切换。
        // 一技能可 toggle（钢卷形态中再按一次变回人形并进入 30 秒冷却）；二技能开局 120 秒冷却。
        RoleSkill.register(ModRoles.METAL_MONSTER,
                RoleSkill.skill(SRE.id("metal_monster_roll"),
                        "skill.noellesroles.metal_monster.roll",
                        context -> org.agmas.noellesroles.game.roles.neutral.metal_monster.MetalMonsterRole
                                .toggleRoll(context, context.skillReady()))
                        .cooldownSeconds(30).toggleable(true)
                        .showOnHud(true).announceToSelf(false).build(),
                RoleSkill.skill(SRE.id("metal_monster_lethal"),
                        "skill.noellesroles.metal_monster.lethal",
                        context -> org.agmas.noellesroles.game.roles.neutral.metal_monster.MetalMonsterRole
                                .activateLethal(context.player()))
                        .cooldownSeconds(120).initialCooldownSeconds(120)
                        .showOnHud(true).announceToSelf(false).build());

        RoleSkill.register(ModRoles.LIN_FAMILY,
                RoleSkill.skill(SRE.id("lin_family_generosity"),
                        "skill.noellesroles.lin_family.generosity",
                        context -> {
                            ServerPlayer player = context.player();
                            if (player.isSpectator()) {
                                return false;
                            }
                            ServerPlayer target = context.getTargetAsPlayer();
                            return org.agmas.noellesroles.role_data.neutral.LinFamilyRoleData
                                    .useGenerosity(player, target);
                        }).cooldownSeconds(45).withTarget().showOnHud(true).announceToSelf(false).build(),
                RoleSkill.skill(SRE.id("lin_family_collector"),
                        "skill.noellesroles.lin_family.collector",
                        context -> {
                            ServerPlayer player = context.player();
                            if (player.isSpectator()) {
                                return false;
                            }
                            return org.agmas.noellesroles.role_data.neutral.LinFamilyRoleData
                                    .useCollector(player);
                        }).cooldownSeconds(90).shifted(true).showOnHud(true).announceToSelf(false).build(),
                RoleSkill.skill(org.agmas.noellesroles.role_data.neutral.LinFamilyRoleData.MACHINE_SKILL_ID,
                        "skill.noellesroles.lin_family.machine",
                        context -> false)
                        .cooldownSeconds(60).shifted(true).noCastCCA(true)
                        .showOnHud(true).announceToSelf(false).build());

        // 无我技能注册：为他（传送无妄回其房间）/舍己（自尽）/还魂（150金币复活无妄，冷却140秒）
        // 均为非shifted技能，可用切换技能键循环选择，HUD显示冷却倒计时
        RoleSkill.register(ModRoles.ANATMAN,
                RoleSkill.skill(org.agmas.noellesroles.role_data.neutral.AnatmanRoleData.FOR_HIM_SKILL_ID,
                        "skill.noellesroles.anatman.for_him",
                        context -> {
                            ServerPlayer player = context.player();
                            if (player.isSpectator()) {
                                return false;
                            }
                            return org.agmas.noellesroles.role_data.neutral.AnatmanRoleData.useForHim(player);
                        }).cooldownSeconds(80).showOnHud(true).announceToSelf(false).build(),
                RoleSkill.skill(org.agmas.noellesroles.role_data.neutral.AnatmanRoleData.SELF_SACRIFICE_SKILL_ID,
                        "skill.noellesroles.anatman.self_sacrifice",
                        context -> {
                            ServerPlayer player = context.player();
                            if (player.isSpectator()) {
                                return false;
                            }
                            return org.agmas.noellesroles.role_data.neutral.AnatmanRoleData.useSelfSacrifice(player);
                        }).cooldownSeconds(150).showOnHud(true).announceToSelf(false).build(),
                RoleSkill.skill(org.agmas.noellesroles.role_data.neutral.AnatmanRoleData.SOUL_RETURN_SKILL_ID,
                        "skill.noellesroles.anatman.soul_return",
                        context -> {
                            ServerPlayer player = context.player();
                            if (player.isSpectator()) {
                                return false;
                            }
                            return org.agmas.noellesroles.role_data.neutral.AnatmanRoleData.useSoulReturn(player);
                        }).cooldownSeconds(140).showOnHud(true).announceToSelf(false).build());

        // 无妄技能注册：为他（传送无我至身边）/舍己（自尽）/还魂（150金币复活无我，冷却140秒）
        RoleSkill.register(ModRoles.ASATYA,
                RoleSkill.skill(org.agmas.noellesroles.role_data.neutral.AsatyaRoleData.FOR_HIM_SKILL_ID,
                        "skill.noellesroles.asatya.for_him",
                        context -> {
                            ServerPlayer player = context.player();
                            if (player.isSpectator()) {
                                return false;
                            }
                            return org.agmas.noellesroles.role_data.neutral.AsatyaRoleData.useForHim(player);
                        }).cooldownSeconds(80).showOnHud(true).announceToSelf(false).build(),
                RoleSkill.skill(org.agmas.noellesroles.role_data.neutral.AsatyaRoleData.SELF_SACRIFICE_SKILL_ID,
                        "skill.noellesroles.asatya.self_sacrifice",
                        context -> {
                            ServerPlayer player = context.player();
                            if (player.isSpectator()) {
                                return false;
                            }
                            return org.agmas.noellesroles.role_data.neutral.AsatyaRoleData.useSelfSacrifice(player);
                        }).cooldownSeconds(150).showOnHud(true).announceToSelf(false).build(),
                RoleSkill.skill(org.agmas.noellesroles.role_data.neutral.AsatyaRoleData.SOUL_RETURN_SKILL_ID,
                        "skill.noellesroles.asatya.soul_return",
                        context -> {
                            ServerPlayer player = context.player();
                            if (player.isSpectator()) {
                                return false;
                            }
                            return org.agmas.noellesroles.role_data.neutral.AsatyaRoleData.useSoulReturn(player);
                        }).cooldownSeconds(140).showOnHud(true).announceToSelf(false).build());

        // 疫使技能注册：按技能键感染目标玩家
        RoleSkill.register(ModRoles.INFECTED, RoleSkill.skill(
                SRE.id("infected_infect"),
                "skill.noellesroles.infected.infect",
                context -> {
                    ServerPlayer player = context.player();
                    UUID targetUuid = context.target();

                    if (targetUuid == null) {
                        return false;
                    }

                    Player target = player.level().getPlayerByUUID(targetUuid);
                    if (target == null) {
                        return false;
                    }

                    if (!GameUtils.isPlayerAliveAndSurvival(target)) {
                        return false;
                    }

                    InfectedPlayerComponent targetComponent = ModComponents.INFECTED.get(target);
                    if (targetComponent.infectedTicks > 0) {
                        return false;
                    }

                    targetComponent.infect(player);

                    if (NRSounds.INFECTED_INFECT != null) {
                        player.serverLevel().playSound(null, player.getX(), player.getY(), player.getZ(),
                                NRSounds.SYRINGE_STAB, SoundSource.MASTER, 0.5f, 0.5f);
                    }
                    if (context.abilityCCA().status == 2) {
                        context.setSkillCooldown(20 * 10);
                        return false;
                    }
                    return true;
                }).cooldownSeconds(80).build());

        // 鹈鹕技能注册：按技能键吞噬鼠标准星对准的玩家，蹲下按技能键释放最后吞噬的玩家
        RoleSkill.register(ModRoles.PELICAN,
                RoleSkill.skill(SRE.id("pelican_eat"), "skill.noellesroles.pelican.eat", context -> {
                    ServerPlayer player = context.player();
                    if (player.isSpectator())
                        return false;
                    PelicanRoleData comp = RoleData.getNullable(PelicanRoleData.class, player);
                    if (comp == null || context.target() == null)
                        return false;
                    Player candidate = player.level().getPlayerByUUID(context.target());
                    if (!(candidate instanceof ServerPlayer target)
                            || !GameUtils.isPlayerAliveAndSurvival(target)
                            || player.distanceToSqr(target) > 2.15D * 2.15D
                            || !player.hasLineOfSight(target)) {
                        player.displayClientMessage(
                                Component.translatable("message.noellesroles.pelican.no_target")
                                        .withStyle(ChatFormatting.RED),
                                true);
                        return false;
                    }
                    return comp.tryEat(target);
                    // 不在此处设统一技能冷却：统一技能系统无论 handler 是否成功都会进入冷却
                    // （见 RoleSkill.useUnified），会导致"没吃到人也进CD"。鹈鹕冷却由
                    // PelicanRoleData.eatCooldownUntil 管理，仅在成功吞噬后生效（并由 PelicanHud 显示）。
                }).announceToSelf(false).build(),
                RoleSkill.skill(SRE.id("pelican_release"), "skill.noellesroles.pelican.release", context -> {
                    PelicanRoleData comp = RoleData.getNullable(PelicanRoleData.class, context.player());
                    return comp != null && comp.releaseLast();
                }).shifted(true).announceToSelf(false).build());

        // 静默杀手（观者投稿）
        RoleSkill.register(ModRoles.SILENT_KILLER,
                RoleSkill.skill(SRE.id("silent_killer/kill"), "skill.noellesroles.silent_killer", (ctx) -> {
                    final var player = ctx.player();
                    SREGameWorldComponent gwc = SREGameWorldComponent.KEY.get(player.level());
                    boolean evilWar = gwc != null && gwc.gameMode instanceof SREEvilWarGameMode;
                    if (!evilWar && MoneyUtils.getBalance(player) > 5) {
                        player.displayClientMessage(Component.translatable("skill.noellesroles.silent_killer.failed")
                                .withStyle(ChatFormatting.RED), true);
                        return false;
                    }
                    List<Player> victims = RoleUtils.getNearestPlayers(player, 5, 2.5);
                    for (var p : victims) {
                        GameUtils.killPlayer(p, true, player, GameConstants.DeathReasons.GRAND_FINISH);
                    }
                    player.level().playSound(null, player.blockPosition(), SoundEvents.PLAYER_LEVELUP,
                            SoundSource.MASTER, 0.8f, 1f);
                    player.serverLevel().sendParticles(ParticleTypes.TOTEM_OF_UNDYING, player.getX(), player.getY(),
                            player.getZ(),
                            50, 1, 1, 1, 0);
                    return true;
                })
                        .showOnHud(true)
                        .cooldownSeconds(120)
                        .recordReplay()
                        .announceToSelf()
                        .build(),
                RoleSkill.skill(SRE.id("silent_killer/all_money"), "skill.noellesroles.silent_killer.consume_all",
                        (ctx) -> {
                            final var player = ctx.player();
                            MoneyUtils.setBalance(player, 0);
                            return true;
                        })
                        .showOnHud(true)
                        .cooldownSeconds(120)
                        .recordReplay()
                        .announceToSelf()
                        .build());
        // 阿蒙技能：
        // - G 键：对准星玩家静默种下时之虫（寄宿期间也可为其他人种虫）
        // - 潜行+技能键：寄宿期间完成夺舍（变成目标、令其死亡、本体处生成尸体）
        RoleSkill.register(ModRoles.AMON,
                RoleSkill.skill(SRE.id("amon_plant_seed"), "skill.noellesroles.amon.plant_seed", context -> {
                    ServerPlayer player = context.player();
                    if (player.isSpectator())
                        return false;
                    var comp = RoleData.getNullable(AmonRoleData.class, player);
                    if (comp == null)
                        return false;
                    // G 键始终执行种时之虫（寄宿期间不夺舍，夺舍改用 潜行+技能键）
                    if (!context.skillReady())
                        return false;
                    ServerPlayer target = context.target() == null ? null
                            : (player.level().getPlayerByUUID(context.target()) instanceof ServerPlayer sp ? sp : null);
                    return comp.plantSeed(target);
                }).cooldownSeconds(20).toggleable(true).announceToSelf(false).build(),

                // 潜行+技能键：附身期间完成夺舍
                RoleSkill.skill(SRE.id("amon_usurp"), "skill.noellesroles.amon.usurp", context -> {
                    ServerPlayer player = context.player();
                    if (player.isSpectator())
                        return false;
                    var comp = RoleData.getNullable(AmonRoleData.class, player);
                    if (comp == null)
                        return false;
                    if (!comp.isPossessing())
                        return false;
                    return comp.finalizePossession();
                }).shifted(true).announceToSelf(false).build());

        // 葬仪技能注册：使用当前模式的技能
        RoleSkill.register(ModRoles.MORTICIAN_BODYMAKER, context -> {
            ServerPlayer player = context.player();
            MorticianBodyMakerRoleData morticianComponent = RoleData.getNullable(MorticianBodyMakerRoleData.class,
                    player);
            if (morticianComponent != null) {
                morticianComponent.useAbility();
            }
        });

        // 咒术师技能注册（重做版）：窃取发肤（G）/ 蚀骨之咒（V 切换）/ 领域展开（潜行+技能键）
        org.agmas.noellesroles.game.roles.killer.warlock.WarlockDomainManager.register();
        RoleSkill.register(ModRoles.WARLOCK,
                RoleSkill.skill(SRE.id("warlock_steal"), "skill.noellesroles.warlock.steal", context -> {
                    ServerPlayer player = context.player();
                    if (player.isSpectator())
                        return false;
                    var comp = RoleData.getNullable(WarlockRoleData.class, player);
                    if (comp == null)
                        return false;
                    ServerPlayer target = context.target() != null
                            && player.level().getPlayerByUUID(context.target()) instanceof ServerPlayer sp ? sp : null;
                    return comp.trySteal(target);
                }).cooldownSeconds(18).showOnHud(true).build(),
                RoleSkill.skill(SRE.id("warlock_curse"), "skill.noellesroles.warlock.curse", context -> {
                    ServerPlayer player = context.player();
                    if (player.isSpectator())
                        return false;
                    var comp = RoleData.getNullable(WarlockRoleData.class, player);
                    if (comp == null)
                        return false;
                    ServerPlayer target = context.target() != null
                            && player.level().getPlayerByUUID(context.target()) instanceof ServerPlayer sp ? sp : null;
                    return comp.tryCurse(target);
                }).cooldownSeconds(45).showOnHud(true).build());
        // 领域展开（技能三）改为在背包 LimitedInventoryScreen 点选已被诅咒且存活的目标触发，
        // 见 WarlockRoleScreenExtension / WarlockDomainWidget /
        // WarlockDomainC2SPacket（冷却记在组件里，60s）。

        // Dream（Dream）技能注册：制酒 —— 酿一瓶酒，喝下隐身10s（期间无法攻击/无法受伤）
        RoleSkill.register(ModRoles.DREAM,
                RoleSkill.skill(SRE.id("dream_brew"), "skill.noellesroles.dream.brew", context -> {
                    ServerPlayer player = context.player();
                    if (player.isSpectator())
                        return false;
                    if (!io.wifi.starrailexpress.game.GameUtils.isPlayerAliveAndSurvival(player))
                        return false;
                    // 已持有酒时不能再酿新的
                    if (io.wifi.starrailexpress.util.SREItemUtils.hasItem(player, ModItems.DREAM_WINE)) {
                        player.displayClientMessage(net.minecraft.network.chat.Component
                                .translatable("message.noellesroles.dream.brew_already_has")
                                .withStyle(net.minecraft.ChatFormatting.RED), true);
                        return false;
                    }
                    if (!io.wifi.starrailexpress.util.SREItemUtils.insertStackInFreeSlot(player,
                            ModItems.DREAM_WINE.getDefaultInstance())) {
                        player.displayClientMessage(net.minecraft.network.chat.Component
                                .translatable("message.noellesroles.dream.brew_no_space")
                                .withStyle(net.minecraft.ChatFormatting.RED), true);
                        return false;
                    }
                    player.level().playSound(null, player.blockPosition(),
                            net.minecraft.sounds.SoundEvents.BREWING_STAND_BREW,
                            net.minecraft.sounds.SoundSource.PLAYERS, 1.0f, 1.0f);
                    player.displayClientMessage(net.minecraft.network.chat.Component
                            .translatable("message.noellesroles.dream.brew_done")
                            .withStyle(net.minecraft.ChatFormatting.GREEN), true);
                    return true;
                }).cooldownSeconds(NoellesRolesConfig.instance().dreamBrewCooldownSeconds)
                        .showOnHud(true).announceToSelf(true).build());

        // 幽露（Youlu）G 键技能：【魂游】—— 第一次按 G 进入自由摄像机（返回 false 不进冷却），
        // 再按 G 在摄像机位置生成球烟并进入 60s 冷却；ESC 取消由 YouluFreeCamCancelC2SPacket 处理。
        RoleSkill.register(ModRoles.YOULU,
                RoleSkill.skill(SRE.id("youlu_freecam"), "skill.noellesroles.youlu.freecam", context -> {
                    ServerPlayer player = context.player();
                    if (player.isSpectator())
                        return false;
                    return RoleData.getOptional(YouluRoleData.class, player)
                            .map(rd -> rd.useCamSkill(player)).orElse(false);
                }).cooldownSeconds(60).showOnHud(true).announceToSelf(true).build());

        RoleSkill.register(ModRoles.BARBARIAN,
                RoleSkill
                        .skill(BarbarianRoleData.SKILL_ID, "skill.noellesroles.barbarian.smoke_breath",
                                context -> RoleData.getOptional(BarbarianRoleData.class, context.player())
                                        .map(data -> data.useSmokeBreath(context.player())).orElse(false))
                        .cooldownSeconds(NoellesRolesConfig.HANDLER.instance().barbarianSmokeCooldownSeconds)
                        .showOnHud(true).announceToSelf(true).build());

        // 鸟兽兽技能：生成 3x2 临时掩体。技能本身有两个初始充能，状态数据负责 60 秒后的逐个补充。
        RoleSkill.register(ModRoles.NIAOSHOU_SHOU,
                RoleSkill
                        .skill(NiaoshoushouRoleData.COVER_SKILL_ID, "skill.noellesroles.niaoshoushou.cover",
                                context -> RoleData.getOptional(NiaoshoushouRoleData.class, context.player())
                                        .map(data -> data.useCoverAbility(context.player())).orElse(false))
                        .cooldownSeconds(60).charges(2).showOnHud(true).announceToSelf(true).build());

        // 滞时鬼（Delayer）技能注册：【时间锚点】——消耗金币锚定当前状态，
        // delayerRewindDelaySeconds 秒后自动沿原路平滑回溯（详见 DelayerRoleData）。
        RoleSkill.register(ModRoles.DELAYER,
                RoleSkill.skill(SRE.id("delayer_anchor"), "skill.noellesroles.delayer.anchor", context -> {
                    ServerPlayer player = context.player();
                    if (player.isSpectator())
                        return false;
                    if (!GameUtils.isPlayerAliveAndSurvival(player))
                        return false;
                    var delayer = RoleData.getNullable(DelayerRoleData.class, player);
                    if (delayer == null || delayer.isAnchored())
                        return false; // 已锚定，等待回溯
                    SREPlayerShopComponent shop = SREPlayerShopComponent.KEY.get(player);
                    int cost = 75;
                    if (shop.balance < cost) {
                        player.displayClientMessage(
                                Component.translatable("message.noellesroles.delayer.no_money", cost)
                                        .withStyle(ChatFormatting.RED),
                                true);
                        return false;
                    }
                    shop.balance -= cost;
                    shop.sync();
                    delayer.anchor();
                    return true; // 进入冷却
                }).cooldownSeconds(120)
                        .showOnHud(true).build());

        // ==================== 中控员技能注册 ====================
        // 多技能：按技能切换键（V/Y）循环选择，按技能键（G）释放当前选中的技能。
        // 每个技能的冷却 / 次数都由统一技能系统按 skillId 单独记录，因此这里各写各的冷却。
        // - 一技能 动态模块：冷却 20 秒，不花钱
        // - 二技能 红外线扫描仪：花 150 金币，冷却 90 秒
        // - 三技能 激光模块：花 200 金币，一局仅 1 次（charges(1)）
        // 注意：RoleSkill.register 是整体覆盖，所以三个技能必须在同一次调用里注册完。
        // 中控员有自己的 HUD（CentralControlHud），所以这里一律 showOnHud(false)，
        // 不占用统一技能 HUD 的位置。
        RoleSkill.register(ModRoles.CENTRAL_CONTROL,
                RoleSkill.skill(SRE.id("central_control_dynamic_module"),
                        "skill.noellesroles.central_control.dynamic_module",
                        context -> CentralControlRole.installDynamicModule(context.player()))
                        .cooldownSeconds(CentralControlRole.DYNAMIC_MODULE_COOLDOWN_SECONDS)
                        .announceToSelf(false).showOnHud(false).build(),
                RoleSkill.skill(SRE.id("central_control_infrared_scanner"),
                        "skill.noellesroles.central_control.infrared_scanner",
                        context -> CentralControlRole.installInfraredScanner(context.player()))
                        .cooldownSeconds(CentralControlRole.INFRARED_SCANNER_COOLDOWN_SECONDS)
                        .announceToSelf(false).showOnHud(false).build(),
                RoleSkill.skill(SRE.id("central_control_laser_module"),
                        "skill.noellesroles.central_control.laser_module",
                        context -> CentralControlRole.installLaserModule(context.player()))
                        .charges(1)
                        .announceToSelf(false).showOnHud(false).build());

        // 灵界行者：灵魂离体 / 返回本体（持续 15 秒，冷却 40 秒）。
        // 灵界行者：灵魂离体 / 返回本体（持续 15 秒，冷却 40 秒）。
        // 冷却只在「真正回到本体」时由 SpiritWalkerRoleData 写入统一技能组件，所以这里
        // 既不设 toggleable（冷却中会被管线直接拦下，不能逃过冷却再次离体），
        // 也不依赖管线自动扣冷却（handler 恒返回 false）。
        RoleSkill.register(ModRoles.SPIRIT_WALKER,
                RoleSkill.skill(org.agmas.noellesroles.game.roles.innocence.spirit_walker.SpiritWalkerRole.SKILL_ID,
                        "skill.noellesroles.spirit_walker.soul_out",
                        org.agmas.noellesroles.game.roles.innocence.spirit_walker.SpiritWalkerRole::toggleSoul)
                        .showOnHud(true)
                        .announceToSelf(false).build());

        // 规划大师：推荐任务（花费 25 金币，冷却 35 秒）。
        RoleSkill.register(ModRoles.PLANNER,
                RoleSkill.skill(SRE.id("planner_recommend"),
                        "skill.noellesroles.planner.recommend",
                        org.agmas.noellesroles.game.roles.innocence.planner.PlannerRole::recommendTask)
                        .cooldownSeconds(org.agmas.noellesroles.role_data.innocence.PlannerRoleData.RECOMMEND_COOLDOWN_SECONDS)
                        .showOnHud(true)
                        .recordReplay()
                        .announceToSelf(false).build());

        // 导演：构想（100秒冷却）、预演（无冷却，潜行删除最后胶片）、开幕（一局一次）；由 DirectorHud 自绘。
        RoleSkill.register(ModRoles.DIRECTOR,
                RoleSkill.skill(SRE.id("director_conceive"),
                        "skill.noellesroles.director.conceive",
                        org.agmas.noellesroles.game.roles.neutral.director.DirectorRole::useConceive)
                        .cooldownSeconds(org.agmas.noellesroles.game.roles.neutral.director.DirectorRole.CONCEIVE_COOLDOWN_SECONDS)
                        .announceToSelf(false).showOnHud(false).build(),
                RoleSkill.skill(SRE.id("director_rehearse"),
                        "skill.noellesroles.director.rehearse",
                        org.agmas.noellesroles.game.roles.neutral.director.DirectorRole::useRehearse)
                        .announceToSelf(false).showOnHud(false).build(),
                RoleSkill.skill(SRE.id("director_opening"),
                        "skill.noellesroles.director.opening",
                        org.agmas.noellesroles.game.roles.neutral.director.DirectorRole::useOpening)
                        .announceToSelf(false).showOnHud(false).build());

        // 主演：相遇（传送到导演身边，30秒冷却）。
        RoleSkill.register(ModRoles.LEAD_ACTOR,
                RoleSkill.skill(SRE.id("lead_actor_meet"),
                        "skill.noellesroles.lead_actor.meet",
                        org.agmas.noellesroles.game.roles.neutral.director.LeadActorRole::useMeetDirector)
                        .cooldownSeconds(org.agmas.noellesroles.game.roles.neutral.director.LeadActorRole.MEET_COOLDOWN_SECONDS)
                        .announceToSelf(true).showOnHud(true).build());

        // 幻音师技能注册：花费100金币传送到30格外随机一人的身边
        RoleSkill.register(ModRoles.PHANTOM_MUSICIAN, context -> {
            ServerPlayer player = context.player();
            var comp = RoleData.getNullable(PhantomMusicianRoleData.class, player);
            if (comp == null)
                return;
            comp.useTeleport();
        });

        // 海王技能注册：20格外水下玩家施加禁锢效果5秒，冷却60秒
        RoleSkill.register(ModRoles.SEA_KING, RoleSkill.skill(
                SRE.id("sea_king_aoe"),
                "skill.noellesroles.sea_king.aoe",
                context -> {
                    ServerPlayer player = context.player();
                    final double radius = 20.0D;
                    final int duration = 5 * 20;
                    int affected = 0;

                    for (var target : player.serverLevel().getEntitiesOfClass(
                            ServerPlayer.class,
                            player.getBoundingBox().inflate(radius),
                            p -> !p.getUUID().equals(player.getUUID()) && GameUtils.isPlayerAliveAndSurvival(p))) {
                        if (player.distanceToSqr(target) > radius * radius) {
                            continue;
                        }
                        if (!(target.isInWater() || target.isUnderWater())) {
                            continue;
                        }

                        target.addEffect(new MobEffectInstance(ModEffects.MOVE_BANED, duration, 0, false, true, false));
                        target.addEffect(new MobEffectInstance(MobEffects.GLOWING, duration, 0, false, true, false));
                        target.addEffect(new MobEffectInstance(ModEffects.USED_BANED, duration, 0, false, true, false));
                        target.addEffect(new MobEffectInstance(ModEffects.TURN_BANED, duration, 0, false, true, false));
                        affected++;
                    }

                    player.level().playSound(null, player.blockPosition(),
                            SoundEvents.TRIDENT_RETURN, SoundSource.MASTER, 5.0F, 1.0F);

                    if (affected > 0) {
                        player.displayClientMessage(
                                Component.translatable("message.noellesroles.sea_king.skill_used", affected)
                                        .withStyle(ChatFormatting.AQUA),
                                true);
                    } else {
                        player.displayClientMessage(
                                Component.translatable("message.noellesroles.sea_king.skill_no_target")
                                        .withStyle(ChatFormatting.RED),
                                true);
                    }

                    return true; // 始终进入冷却
                }).cooldownSeconds(60).build());

        // 清洁工技能注册：清除附近5格外掉落物，冷却90秒
        RoleSkill.register(ModRoles.CLEANER, RoleSkill.skill(
                SRE.id("cleaner_cleanup"),
                "skill.noellesroles.cleaner.cleanup",
                context -> {
                    ServerPlayer player = context.player();
                    var items = player.level().getEntitiesOfClass(ItemEntity.class,
                            player.getBoundingBox().inflate(5.0), (p) -> true);
                    int count = 0;
                    for (var it : items) {
                        it.discard();
                        count++;
                    }
                    player.level().playSound(null, player.getX(), player.getY(), player.getZ(),
                            SoundEvents.FIRE_EXTINGUISH, SoundSource.PLAYERS, 0.5F,
                            1.0F + player.level().random.nextFloat() * 0.1F - 0.05F);
                    player.displayClientMessage(Component.translatable(
                            "message.noellesroles.cleaner.cleanned", count)
                            .withStyle(ChatFormatting.GOLD), true);
                    return true;
                }).cooldownSeconds(90).build());

        // 布谷鸟技能注册：在脚下放置蛋，冷却20秒
        RoleSkill.register(ModRoles.CUCKOO, RoleSkill.skill(
                SRE.id("cuckoo_place_egg"),
                "skill.noellesroles.cuckoo.place_egg",
                context -> {
                    ServerPlayer player = context.player();
                    if (!(player instanceof ServerPlayer sp))
                        return false;
                    var comp = RoleData.getNullable(CuckooRoleData.class, player);
                    if (comp == null)
                        return false;
                    return comp.placeEgg(sp);
                }).cooldownSeconds(20).build());

        // 风妖精技能注册：30格外玩家降低音量10秒，冷却120秒
        RoleSkill.register(ModRoles.WIND_YAOSE, RoleSkill.skill(
                SRE.id("wind_yaose_volume"),
                "skill.noellesroles.wind_yaose.volume",
                context -> {
                    ServerPlayer player = context.player();
                    for (var p : player.level().players()) {
                        if (p.distanceTo(player) <= 30.0) {
                            PlayerVolumeComponent.KEY.get(p).setVolume(600, 0.05f);
                        }
                    }
                    return true;
                }).cooldownSeconds(120).build());

        // 噪音制造者技能注册：制造噪音，冷却60秒
        RoleSkill.register(ModRoles.NOISEMAKER, RoleSkill.skill(
                SRE.id("noisemaker_ability"),
                "skill.noellesroles.noisemaker.ability",
                context -> {
                    ServerPlayer player = context.player();
                    var comp = RoleData.getNullable(NoiseMakerRoleData.class, player);
                    if (comp == null)
                        return false;
                    comp.useAbility(); // 组件内部已管理效果逻辑
                    return true;
                }).cooldownSeconds(60).build());

        RoleSkill.register(ModRoles.ECHO_LISTENER, RoleSkill.skill(
                SRE.id("echo_listener_sonic_wave"),
                "skill.noellesroles.echo_listener.sonic_wave",
                context -> {
                    EchoListenerRoleData data = RoleData.getNullable(EchoListenerRoleData.class, context.player());
                    // 准星直接选中的目标走客户端 target，远程/被遮挡兜底在组件内的视线射线判定
                    return data != null && data.useSonicWave(context.getTargetAsPlayer());
                }).showOnHud(true).recordReplay().withTarget().cooldownSeconds(30).build());

        // 小透明技能注册：隐身，冷却20秒，消耗150金币
        RoleSkill.register(ModRoles.GHOST, RoleSkill.skill(
                SRE.id("ghost_invisibility"),
                "skill.noellesroles.ghost.invisibility",
                context -> {
                    ServerPlayer player = context.player();
                    var comp = RoleData.getNullable(GhostRoleData.class, player);
                    if (comp == null)
                        return false;
                    if (!comp.abilityUnlocked) {
                        player.displayClientMessage(
                                Component.translatable("message.noellesroles.ghost.not_unlocked")
                                        .withStyle(ChatFormatting.RED),
                                true);
                        return false;
                    }
                    return comp.useAbility();
                }).cooldownSeconds(20).build());

        // 通灵师：对着尸体花费 150 金币，20 秒内询问死者
        RoleSkill.register(ModRoles.MEDIUM, RoleSkill.skill(
                SRE.id("medium_seance"),
                "skill.noellesroles.medium.seance",
                context -> {
                    MediumRoleData data = RoleData.getNullable(MediumRoleData.class, context.player());
                    if (data == null) {
                        return false;
                    }
                    var body = context.getTargetAs(io.wifi.starrailexpress.content.entity.PlayerBodyEntity.class);
                    if (body == null) {
                        context.displayNoTargetMessage();
                        return false;
                    }
                    return data.tryStartSeance(body);
                }).cooldownSeconds(MediumRoleData.SEANCE_SECONDS)
                .showOnHud(true)
                .withTarget()
                .targetType(t -> t instanceof io.wifi.starrailexpress.content.entity.PlayerBodyEntity)
                .announceToSelf(false)
                .build());

        // 点灯人技能注册：隐身（无统一充数限制，次数由组件内部管理）
        RoleSkill.register(ModRoles.CANDLE_BEARER, RoleSkill.skill(
                SRE.id("candlebearer_invisibility"),
                "skill.noellesroles.candlebearer.invisibility",
                context -> {
                    ServerPlayer player = context.player();
                    var comp = RoleData.getNullable(CandleBearerRoleData.class, player);
                    if (comp == null)
                        return false;
                    return comp.useAbility();
                }).build());

        // 逐日者技能注册：释放逐日时刻（消耗所有逐日时刻使局内时间快进对应数值）
        // 冷却（150秒）与逐日时刻数值由 DaywalkerRoleData 内部管理，HUD 由 DaywalkerHud 自绘
        RoleSkill.register(ModRoles.DAYWALKER, RoleSkill.skill(
                SRE.id("daywalker_release_moments"),
                "skill.noellesroles.daywalker.release_moments",
                context -> {
                    ServerPlayer player = context.player();
                    var comp = RoleData.getNullable(DaywalkerRoleData.class, player);
                    if (comp == null)
                        return false;
                    return comp.useSkill();
                }).announceToSelf(false).build());

        RoleSkill.register(ModRoles.SPELLBREAKER,
                RoleSkill.skill(SRE.id("spellbreaker_silence"), "skill.noellesroles.spellbreaker.silence",
                        context -> RoleData.getOptional(SpellbreakerRoleData.class, context.player())
                                .map(SpellbreakerRoleData::useAbility).orElse(false))
                        .cooldownTicks(SpellbreakerRoleData.ABILITY_COOLDOWN).showOnHud(true).build(),
                RoleSkill.skill(SRE.id("spellbreaker_totem"), "skill.noellesroles.spellbreaker.totem",
                        context -> RoleData.getOptional(SpellbreakerRoleData.class, context.player())
                                .map(SpellbreakerRoleData::giveTotem).orElse(false))
                        .cooldownSeconds(90).showOnHud(true).build());

        // 更夫技能注册：敲钟，使附近玩家短暂透视游戏时间15秒，冷却90秒
        RoleSkill.register(ModRoles.WATCHMAN, RoleSkill.skill(
                SRE.id("watchman_ring_bell"),
                "skill.noellesroles.watchman.ring_bell",
                context -> {
                    ServerPlayer player = context.player();
                    var data = RoleData.getNullable(WatchmanRoleData.class, player);
                    if (data == null)
                        return false;
                    return data.ringBell();
                }).cooldownSeconds(90).showOnHud(true).announceToSelf(false).build());

        // 侍者技能注册：开启灯光，冷却60秒
        RoleSkill.register(ModRoles.ATTENDANT, RoleSkill.skill(
                SRE.id("attendant_light"),
                "skill.noellesroles.attendant.light",
                context -> {
                    ServerPlayer player = context.player();
                    AttendantHandler.openLight(player);
                    return true;
                }).cooldownSeconds(60).build());

        // 守望者技能注册：切换姿态
        RoleSkill.register(ModRoles.WATCHER, RoleSkill.skill(
                SRE.id("watcher_stance"),
                "skill.noellesroles.watcher.stance",
                context -> {
                    ServerPlayer player = context.player();
                    RoleData.getOptional(WatcherRoleData.class, player).ifPresent(WatcherRoleData::toggleStance);
                    return true;
                }).cooldownTicks(WatcherRoleData.STANCE_SWITCH_COOLDOWN_TICKS).build());

        // 方名美铃技能注册：可切换飘浮效果，冷却60秒
        // RoleSkill.register(RedHouseRoles.HOAN_MEIRIN, RoleSkill.skill(
        // SRE.id("hoan_meirin_levitation"),
        // "skill.hoan_meirin.levitation",
        // context -> {

        // return true;
        // }).cooldownSeconds(60).toggleable(true).build());

        // 窃贼技能注册：普通按 G 使用技能，按技能切换键(Y) 切换模式
        RoleSkill.register(ModRoles.THIEF,
                RoleSkill.skill(SRE.id("thief_ability"),
                        "skill.noellesroles.thief.ability",
                        context -> {
                            ThiefRoleData thiefData = RoleData.getNullable(ThiefRoleData.class, context.player());
                            return thiefData != null && thiefData.useAbility();
                        }).build(),
                RoleSkill.skill(SRE.id("thief_toggle_mode"),
                        "skill.noellesroles.thief.toggle_mode",
                        context -> {
                            ThiefRoleData thiefData = RoleData.getNullable(ThiefRoleData.class, context.player());
                            if (thiefData != null) {
                                thiefData.toggleMode();
                            }
                            return true;
                        }).shifted(true).modeSwitch(true).announceToSelf(false).showOnHud(false).build());

        RoleSkill.register(ModRoles.MUSHROOM_SCHOLAR,
                RoleSkill.skill(SRE.id("mushroom_scholar_cultivate"),
                        "skill.noellesroles.mushroom_scholar.cultivate",
                        context -> MushroomScholarRole.tryOpenCultivation(context.player())).build(),
                RoleSkill.skill(SRE.id("mushroom_scholar_essence"),
                        "skill.noellesroles.mushroom_scholar.essence",
                        context -> MushroomScholarRole.convertHeldMushroom(context.player()))
                        .shifted(true).cooldownSeconds(90).build());

        RoleSkill.register(ModRoles.MAGIC_APPRENTICE,
                RoleSkill.skill(SRE.id("magic_apprentice_switch"),
                        "skill.noellesroles.magic_apprentice.switch", context -> {
                            MagicApprenticeRoleData data = RoleData.getNullable(MagicApprenticeRoleData.class,
                                    context.player());
                            if (data == null) return false;
                            data.cycleSpell();
                            return true;
                        }).shifted(true).modeSwitch(true).announceToSelf(false).showOnHud(false).build());

        // 变声怪杰技能注册：
        // - 蹲下+技能键(G)：标记准星玩家（冷却20秒）
        // - 技能键(G)：对全部被标记目标施加当前选择的变声效果（持续60秒，冷却60秒）
        // - 技能切换键(Y)：切换变声种类
        // - 蹲下+技能切换键(Y)：切换变声等级
        RoleSkill.register(ModRoles.VOICE_CHANGER,
                RoleSkill.skill(SRE.id("voice_changer_apply"),
                        "skill.noellesroles.voice_changer.apply",
                        context -> {
                            return RoleData.getOptional(VoiceChangerRoleData.class, context.player())
                                    .map(vc -> vc.applyVoice()).orElse(false);
                        }).cooldownSeconds(60).showOnHud(true).announceToSelf(false).build(),
                RoleSkill.skill(SRE.id("voice_changer_mark"),
                        "skill.noellesroles.voice_changer.mark",
                        context -> {
                            return RoleData.getOptional(VoiceChangerRoleData.class, context.player())
                                    .map(vc -> vc.markTarget(context.target())).orElse(false);
                        }).shifted(true).cooldownSeconds(20).showOnHud(true).announceToSelf(false).build(),
                RoleSkill.skill(SRE.id("voice_changer_switch"),
                        "skill.noellesroles.voice_changer.switch",
                        context -> {
                            if (context.player().isShiftKeyDown()) {
                                RoleData.getOptional(VoiceChangerRoleData.class, context.player())
                                        .ifPresent(VoiceChangerRoleData::switchVoiceLevel);
                            } else {
                                RoleData.getOptional(VoiceChangerRoleData.class, context.player())
                                        .ifPresent(VoiceChangerRoleData::switchVoiceType);
                            }
                            return true;
                        }).shifted(true).modeSwitch(true).announceToSelf(false).build());

        // 会计技能注册：普通按 G 使用技能，按技能切换键(Y) 切换模式
        RoleSkill.register(ModRoles.ACCOUNTANT,
                RoleSkill.skill(SRE.id("accountant_ability"),
                        "skill.noellesroles.accountant.ability",
                        context -> {
                            return RoleData.getOptional(AccountantRoleData.class, context.player())
                                    .map(AccountantRoleData::useAbility).orElse(false);
                        }).announceToSelf(false).showOnHud(false).build(),
                RoleSkill.skill(SRE.id("accountant_toggle_mode"),
                        "skill.noellesroles.accountant.toggle_mode",
                        context -> {
                            RoleData.getOptional(AccountantRoleData.class, context.player())
                                    .ifPresent(AccountantRoleData::toggleMode);
                            return true;
                        }).shifted(true).modeSwitch(true).announceToSelf(false).build());

        // 炼金术师技能注册：普通按 G 调制药剂，蹲下+ G 切换药剂
        RoleSkill.register(ModRoles.ALCHEMIST,
                RoleSkill.skill(SRE.id("alchemist_craft"),
                        "skill.noellesroles.alchemist.craft",
                        context -> {
                            RoleData.getOptional(AlchemistRoleData.class, context.player())
                                    .ifPresent(AlchemistRoleData::craftPotion);
                            return true;
                        }).build(),
                RoleSkill.skill(SRE.id("alchemist_switch_potion"),
                        "skill.noellesroles.alchemist.switch_potion",
                        context -> {
                            RoleData.getOptional(AlchemistRoleData.class, context.player())
                                    .ifPresent(AlchemistRoleData::switchPotion);
                            return true;
                        }).shifted(true).modeSwitch(true).announceToSelf(false).showOnHud(false).build());

        // ==================== 建筑师技能注册：普通按 G 使用技能，按技能切换键(Y) 切换模式 ====================
        RoleSkill.register(ModRoles.BUILDER,
                RoleSkill.skill(SRE.id("builder_ability"),
                        "skill.noellesroles.builder.ability",
                        context -> {
                            var comp = RoleData.getNullable(BuilderRoleData.class, context.player());
                            if (comp == null)
                                return false;
                            if (comp.isBuildMode()) {
                                return comp.useBuildAbility();
                            } else {
                                return comp.useDemolishAbility();
                            }
                        }).build(),
                RoleSkill.skill(SRE.id("builder_toggle_mode"),
                        "skill.noellesroles.builder.toggle_mode",
                        context -> {
                            BuilderRoleData builder = RoleData.getNullable(BuilderRoleData.class, context.player());
                            if (builder != null) {
                                builder.switchMode();
                                return true;
                            }
                            return false;
                        }).shifted(true).modeSwitch(true).announceToSelf(false).showOnHud(false).build());

        // ==================== 厨师技能注册：按 G 放盘子，直接按技能切换键切换盘子类型（无需潜行） ====================
        RoleSkill.register(ModRoles.CHEF,
                RoleSkill.skill(SRE.id("chef_place_tray"),
                        "skill.noellesroles.chef.place_tray",
                        context -> org.agmas.noellesroles.game.roles.neutral.chef.ChefRole.useTrayAbility(context))
                        .charges(2).cooldownSeconds(30).showOnHud(true).announceToSelf(false).build(),
                RoleSkill.skill(SRE.id("chef_switch_tray_mode"),
                        "skill.noellesroles.chef.switch_tray_mode",
                        context -> org.agmas.noellesroles.game.roles.neutral.chef.ChefRole.switchTrayMode(context))
                        .modeSwitch(true).announceToSelf(false).showOnHud(false).build());

        RoleSkill.register(ModRoles.CHALK_MASTER,
                RoleSkill.skill(SRE.id("chalk_master_unlock"),
                        "skill.noellesroles.chalk_master.unlock_color",
                        org.agmas.noellesroles.game.roles.innocence.chalk_master.ChalkMasterRole::unlockColorSkill)
                        .cooldownSeconds(org.agmas.noellesroles.config.NoellesRolesConfig.HANDLER.instance().chalkMasterColorCooldownSeconds)
                        .showOnHud(true)
                        .recordReplay()
                        .build(),
                RoleSkill.skill(SRE.id("chalk_master_switch_color"),
                        "skill.noellesroles.chalk_master.switch_color",
                        context -> org.agmas.noellesroles.game.roles.innocence.chalk_master.ChalkMasterRole
                                .switchColorSkill(context.player()))
                        .shifted(true).modeSwitch(true).announceToSelf(false).showOnHud(false).build());

        // ==================== 葬仪技能注册：普通按 G 使用技能，按技能切换键(Y) 切换模式 ====================
        RoleSkill.register(ModRoles.MORTICIAN_BODYMAKER,
                RoleSkill.skill(SRE.id("mortician_bodymaker_ability"),
                        "skill.noellesroles.mortician_bodymaker.ability",
                        context -> {
                            var mb = RoleData.getNullable(MorticianBodyMakerRoleData.class, context.player());
                            return mb != null && mb.useAbility();
                        }).build(),
                RoleSkill.skill(SRE.id("mortician_bodymaker_toggle_mode"),
                        "skill.noellesroles.mortician_bodymaker.toggle_mode",
                        context -> {
                            MorticianBodyMakerRoleData mb = RoleData.getNullable(MorticianBodyMakerRoleData.class,
                                    context.player());
                            if (mb != null) {
                                mb.toggleMode();
                                return true;
                            }
                            return false;
                        }).shifted(true).modeSwitch(true).announceToSelf(false).showOnHud(false).build());

        // ==================== 设陷者技能注册：普通按 G 使用技能，按技能切换键(Y) 切换陷阱类型 ====================
        RoleSkill.register(ModRoles.TRAPPER,
                RoleSkill.skill(SRE.id("trapper_ability"),
                        "skill.noellesroles.trapper.ability",
                        context -> {
                            TrapperRoleData trapper = RoleData.getNullable(TrapperRoleData.class, context.player());
                            if (trapper == null) {
                                return false;
                            }
                            // 蹲下并对准自己的陷阱时按技能键拆除它，否则正常布设陷阱
                            if (trapper.tryRemoveAimedTrap()) {
                                return true;
                            }
                            return trapper.tryPlaceTrap();
                        }).build(),
                RoleSkill.skill(SRE.id("trapper_toggle_mode"),
                        "skill.noellesroles.trapper.toggle_mode",
                        context -> {
                            TrapperRoleData trapper = RoleData.getNullable(TrapperRoleData.class, context.player());
                            if (trapper == null) {
                                return false;
                            }
                            // 蹲下并对准自己的陷阱时（潜行技能键路由到这里）改为拆除该陷阱，而不是切换类型
                            if (trapper.tryRemoveAimedTrap()) {
                                return true;
                            }
                            trapper.switchTrapType();
                            return true;
                        }).shifted(true).modeSwitch(true).announceToSelf(false).showOnHud(false).build());

        // ==================== 模仿者技能注册：普通按 G 使用技能，按技能切换键(Y) 切换槽位 ====================
        RoleSkill.register(ModRoles.IMITATOR,
                RoleSkill.skill(SRE.id("imitator_ability"),
                        "skill.noellesroles.imitator.ability",
                        context -> {
                            var comp = RoleData.getNullable(ImitatorRoleData.class, context.player());
                            if (comp == null) {
                                return false;
                            }
                            if (context.target() != null) {
                                comp.tryCopyAbility(context.player(), context.target());
                                return false;
                            }
                            return comp.useActiveAbility(context.player(), null);
                        }).build(),
                RoleSkill.skill(SRE.id("imitator_toggle_slot"),
                        "skill.noellesroles.imitator.toggle_slot",
                        context -> {
                            RoleData.getOptional(ImitatorRoleData.class, context.player())
                                    .ifPresent(ImitatorRoleData::switchSlot);
                            return true;
                        }).shifted(true).modeSwitch(true).announceToSelf(false).showOnHud(false).build());

        // 幽灵技能注册：可切换隐身效果
        RoleSkill.register(ModRoles.PHANTOM, RoleSkill.skill(
                SRE.id("phantom_invisibility"),
                "skill.noellesroles.phantom.invisibility",
                context -> {
                    ServerPlayer player = context.player();
                    if (context.skillReady()) {
                        player.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY,
                                NoellesRolesConfig.HANDLER.instance().phantomInvisibilityDuration * 20,
                                0, true, false, true));
                        return true;
                    } else {
                        var effect = player.getEffect(MobEffects.INVISIBILITY);
                        if (effect != null && effect.getDuration() > 0) {
                            player.removeEffect(MobEffects.INVISIBILITY);
                            player.displayClientMessage(
                                    Component.translatable("tip.phantom.exited").withStyle(ChatFormatting.YELLOW),
                                    true);
                            return true;
                        }
                        return false;
                    }
                }).cooldownSeconds(NoellesRolesConfig.instance().phantomInvisibilityCooldown).toggleable(true).build());

        // 指挥官技能注册：切换杀手/普通广播频道
        RoleSkill.register(ModRoles.COMMANDER, RoleSkill.skill(
                SRE.id("commander_switch_channel"),
                "skill.noellesroles.commander.switch_channel",
                context -> {
                    CommanderHandler.tryActiveAbility(context.player());
                    return true;
                }).build());

        // 炸弹人技能注册：购买炸弹
        RoleSkill.register(ModRoles.BOMBER, RoleSkill.skill(
                SRE.id("bomber_buy_bomb"),
                "skill.noellesroles.bomber.buy_bomb",
                context -> {
                    RoleData.getOptional(BomberRoleData.class, context.player())
                            .ifPresent(BomberRoleData::buyBomb);
                    return true;
                }).build());

        // 仇杀客技能注册：切换效果开关
        RoleSkill.register(ModRoles.BLOOD_FEUDIST, RoleSkill.skill(
                SRE.id("blood_feudist_toggle"),
                "skill.noellesroles.blood_feudist.toggle",
                context -> {
                    RoleData.getOptional(BloodFeudistRoleData.class, context.player())
                            .ifPresent(BloodFeudistRoleData::toggleEffects);
                    return true;
                }).toggleable(true).build());

        // 散相客的残响是独立的第二技能，借相选择走背包控件。
        RoleSkill.register(ModRoles.SCATTERER,
                RoleSkill.skill(ScattererRoleData.SKILL, "skill.noellesroles.scatterer.reform",
                        context -> {
                            var data = ScattererRoleData.get(context.player());
                            if (data == null) return false;
                            if (!context.skillReady() && !data.escapeOnly()) {
                                context.abilityCCA().showUnavailableMessage(context.skillId());
                                return false;
                            }
                            boolean exiting = data.escapeOnly();
                            if (!data.useSkill(context.player())) return false;
                            // 开关型技能不走框架的自动回放记录。
                            if (!exiting && SRE.REPLAY_MANAGER != null) {
                                SRE.REPLAY_MANAGER.recordSkillUsedId(context.player(), context.definition().nameKey(), null);
                            }
                            return true;
                        }).toggleable(true).showOnHud(true).initialCooldownSeconds(20).build(),
                RoleSkill.skill(SRE.id("scatterer_echo"), "skill.noellesroles.scatterer.echo",
                        context -> RoleData.getOptional(ScattererRoleData.class, context.player())
                                .map(data -> data.useEcho(context.player())).orElse(false))
                        .showOnHud(true).cooldownSeconds(35).recordReplay().build());

        // 钟表匠技能注册：削减他人回合时间
        RoleSkill.register(ModRoles.CLOCKMAKER, RoleSkill.skill(
                SRE.id("clockmaker_use_skill"),
                "skill.noellesroles.clockmaker.use_skill",
                context -> {
                    RoleData.getOptional(ClockmakerRoleData.class, context.player())
                            .ifPresent(ClockmakerRoleData::useSkill);
                    return true;
                }).build());

        RoleSkill.register(ModRoles.PRIEST, RoleSkill.skill(
                SRE.id("priest_open_chant"),
                "skill.noellesroles.priest.open_chant",
                context -> PriestRole.openChant(context.player())
        ).showOnHud(true).cooldownTicks(0).build());

        // 超级亡命徒技能注册：使用技能，蹲下+ G 为特殊模式
        RoleSkill.register(SpecialGameModeRoles.SUPER_LOOSE_END,
                RoleSkill.skill(SRE.id("super_loose_end_ability"),
                        "skill.noellesroles.super_loose_end.ability",
                        context -> {
                            RoleData.getOptional(SuperLooseEndRoleData.class, context.player())
                                    .ifPresent(sle -> sle.useAbility(false));
                            return true;
                        }).build(),
                RoleSkill.skill(SRE.id("super_loose_end_shift"),
                        "skill.noellesroles.super_loose_end.shift",
                        context -> {
                            RoleData.getOptional(SuperLooseEndRoleData.class, context.player())
                                    .ifPresent(sle -> sle.useAbility(true));
                            return true;
                        }).shifted(true).build());

        // 两个固定技能：普通技能键抽取诡物，潜行技能键展开里世界，物品右键自行施法。
        RoleSkill.register(ModRoles.MA_CHEN_XU,
                RoleSkill.skill(SRE.id("sack_ghost_draw"), "skill.noellesroles.sack.draw", context -> {
                    var data = RoleData.getNullable(MaChenXuRoleData.class, context.player());
                    return data != null && data.drawArt();
                }).announceToSelf(false).build(),
                RoleSkill.skill(SRE.id("sack_ghost_realm"), "skill.noellesroles.sack.realm", context -> {
                    var data = RoleData.getNullable(MaChenXuRoleData.class, context.player());
                    return data != null && (data.otherworldActive ? data.drawArt() : data.usePrayerRain());
                }).shifted(true).announceToSelf(false).build());

        RoleSkill.register(ModRoles.WRAITH_ASSASSIN,
                RoleSkill.skill(SRE.id("wraith_assault"), "skill.noellesroles.wraith_assassin.assault",
                        context -> {
                            var d = RoleData.getNullable(WraithAssassinRoleData.class, context.player());
                            return d != null && d.useAssault(context.player());
                        }).cooldownSeconds(4).showOnHud(true).announceToSelf(false).build(),
                RoleSkill.skill(SRE.id("wraith_wail"), "skill.noellesroles.wraith_assassin.wail",
                        context -> {
                            var d = RoleData.getNullable(WraithAssassinRoleData.class, context.player());
                            return d != null && d.useWail(context.player());
                        }).cooldownSeconds(50).showOnHud(true).announceToSelf(false).build(),
                RoleSkill.skill(SRE.id("wraith_manifest"), "skill.noellesroles.wraith_assassin.manifest",
                        context -> {
                            var d = RoleData.getNullable(WraithAssassinRoleData.class, context.player());
                            return d != null && d.useManifest(context.player());
                        }).cooldownSeconds(110).showOnHud(true).announceToSelf(false).build());

        RoleSkill.register(ModRoles.SALTED_FISH,
                RoleSkill.skill(SaltedFishRoleData.SKILL_ID, "skill.noellesroles.salted_fish.sunbathe",
                        context -> {
                            SaltedFishRoleData saltedFishData = RoleData.getNullable(SaltedFishRoleData.class,
                                    context.player());
                            return saltedFishData != null && saltedFishData.useSkill(context.player());
                        })
                        .cooldownTicks(SaltedFishRoleData.COOLDOWN_TICKS)
                        .toggleable(true).showOnHud(true).announceToSelf(false).build());

        // 归途旅人技能注册：普通按 G 释放当前技能，按技能切换键(Y) 直接切换技能
        RoleSkill.register(ModRoles.RETURN_TRAVELER,
                RoleSkill.skill(ReturnTravelerRoleData.SKILL_ID,
                        "skill.noellesroles.return_traveler.ability",
                        context -> {
                            ReturnTravelerRoleData rt = RoleData.getNullable(ReturnTravelerRoleData.class,
                                    context.player());
                            return rt != null && rt.useAbility();
                        })
                        .showOnHud(true).announceToSelf(false).build(),
                RoleSkill.skill(SRE.id("return_traveler_toggle_mode"),
                        "skill.noellesroles.return_traveler.toggle_mode",
                        context -> {
                            ReturnTravelerRoleData rt = RoleData.getNullable(ReturnTravelerRoleData.class,
                                    context.player());
                            if (rt != null) {
                                rt.toggleMode();
                                return true;
                            }
                            return false;
                        }).shifted(true).modeSwitch(true).announceToSelf(false).build());

        RoleSkill.register(ModRoles.CONDUCTOR,
                RoleSkill.skill(ConductorRoleData.SKILL_ID, "skill.noellesroles.conductor.door_warp",
                        context -> {
                            ConductorRoleData data = RoleData.getNullable(ConductorRoleData.class,
                                    context.player());
                            return data != null && data.useSkill(context.player());
                        })
                        .cooldownSeconds(ConductorRoleData.COOLDOWN_SECONDS)
                        .showOnHud(true).announceToSelf(false).build());

        RoleSkill.register(ModRoles.RIFT_WALKER,
                RoleSkill.skill(RiftWalkerRoleData.SKILL_ID, "skill.noellesroles.rift_walker.enter",
                        context -> {
                            RiftWalkerRoleData data = RoleData.getNullable(RiftWalkerRoleData.class,
                                    context.player());
                            return data != null && data.useSkill(context.player());
                        })
                        .cooldownSeconds(RiftWalkerRoleData.COOLDOWN_SECONDS)
                        .showOnHud(true).announceToSelf(false).build());

        // 皮革噶的技能注册：消耗 150 金币进入疯魔模式（直觉 + 速度 III + 追杀音效）
        RoleSkill.register(ModRoles.LEATHER_PIG,
                RoleSkill.skill(LeatherPigRoleData.SKILL_ID, "skill.noellesroles.leather_pig.frenzy",
                        context -> {
                            var lp = RoleData.getNullable(LeatherPigRoleData.class, context.player());
                            return lp != null && lp.useSkill(context.player());
                        })
                        .cooldownSeconds(LeatherPigRoleData.COOLDOWN_SECONDS)
                        .showOnHud(true).announceToSelf(false).build());

        RoleSkill.register(ModRoles.PHANTOM_SPIRIT,
                RoleSkill.skill(PhantomSpiritRoleData.SKILL_ID, "skill.noellesroles.phantom_spirit.possess",
                        context -> {
                            var data = RoleData.getNullable(PhantomSpiritRoleData.class, context.player());
                            return data != null && data.useSkill(context);
                        })
                        .cooldownSeconds(PhantomSpiritRoleData.COOLDOWN_SECONDS)
                        .withTarget()
                        .toggleable(true)
                        .showOnHud(true).announceToSelf(false).build());

        RoleSkill.register(ModRoles.ZHANG_ANGEL,
                RoleSkill.skill(ZhangAngelRoleData.SKILL_ID, "skill.noellesroles.zhang_angel.lightning",
                        context -> {
                            var data = RoleData.getNullable(ZhangAngelRoleData.class, context.player());
                            return data != null && data.useLightning(context);
                        })
                        .cooldownSeconds(1)
                        .withTarget()
                        .showOnHud(true).announceToSelf(false).build(),
                RoleSkill.skill(ZhangAngelRoleData.MERGE_SKILL_ID, "skill.noellesroles.zhang_angel.merge_electricity",
                        context -> {
                            var data = RoleData.getNullable(ZhangAngelRoleData.class, context.player());
                            return data != null && data.useMergeElectricity(context);
                        })
                        .cooldownSeconds(ZhangAngelRoleData.MERGE_COOLDOWN_SECONDS)
                        .toggleable(true)
                        .showOnHud(true).announceToSelf(false).build());

        // 出题人不适用于统一的技能注册：其需要不同的触发方式但这个api不兼容。
        // 年兽技能注册：发送红包给目标玩家（客户端选目标）
        RoleSkill.register(ModRoles.NIAN_SHOU, RoleSkill.skill(
                SRE.id("nian_shou_red_packet"),
                "skill.noellesroles.nian_shou.red_packet",
                context -> {
                    ServerPlayer player = context.player();
                    UUID targetUuid = context.target();
                    if (targetUuid == null) {
                        player.displayClientMessage(
                                Component.translatable("message.noellesroles.nianshou.no_target")
                                        .withStyle(ChatFormatting.RED),
                                true);
                        return false;
                    }
                    Player target = player.level().getPlayerByUUID(targetUuid);
                    if (!(target instanceof ServerPlayer targetPlayer))
                        return false;
                    var comp = RoleData.getOptional(NianShouRoleData.class, player);
                    if (comp.map(NianShouRoleData::getRedPacketCount).orElse(0) <= 0) {
                        player.displayClientMessage(
                                Component.translatable("message.noellesroles.nianshou.no_red_packet")
                                        .withStyle(ChatFormatting.RED),
                                true);
                        return false;
                    }
                    comp.ifPresent(NianShouRoleData::useRedPacket);
                    ConfigWorldComponent configWorld = ConfigWorldComponent.KEY.get(targetPlayer.level());
                    configWorld.addRedPacketTimer(targetPlayer.getUUID());
                    player.displayClientMessage(
                            Component.translatable("message.noellesroles.nianshou.red_packet_sent", target.getName())
                                    .withStyle(ChatFormatting.GOLD),
                            true);
                    return true;
                }).build());

        // 幸运使者技能注册：保护目标玩家，冷却120秒，消耗200金币
        RoleSkill.register(ModRoles.FORTUNETELLER, RoleSkill.skill(
                SRE.id("fortuneteller_protect"),
                "skill.noellesroles.fortuneteller.protect",
                context -> {
                    ServerPlayer player = context.player();
                    UUID targetUuid = context.target();
                    if (targetUuid == null)
                        return false;
                    Player target = player.level().getPlayerByUUID(targetUuid);
                    if (target == null)
                        return false;
                    SREPlayerShopComponent shop = SREPlayerShopComponent.KEY.get(player);
                    if (shop.balance < 200) {
                        player.displayClientMessage(
                                Component.translatable("message.noellesroles.insufficient_funds")
                                        .withStyle(ChatFormatting.RED),
                                true);
                        return false;
                    }
                    shop.addToBalance(-200);
                    var fortuneData = RoleData.getNullable(FortunetellerRoleData.class, player);
                    if (fortuneData != null) {
                        fortuneData.protectPlayer(target);
                    }
                    return true;
                }).cooldownSeconds(120).build());

        // 十六夜咲夜技能注册：时间停止5秒，冷却240秒
        RoleSkill.register(THRedHouseRoles.MAID_SAKUYA, RoleSkill.skill(
                SRE.id("maid_sakuya_timestop"),
                "skill.maid_sakuya.timestop",
                context -> {
                    ServerPlayer player = context.player();
                    if (player.getCooldowns().isOnCooldown(Items.CLOCK))
                        return false;
                    return TimeStopEffect.tryTriggerStart(player, 20 * 5,
                            Component.translatable("title.maid_sakuya.timestopper")
                                    .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));
                }).cooldownSeconds(240).build());

        // JOJO技能注册：时间停止3秒，冷却240秒
        RoleSkill.register(ModRoles.JOJO, RoleSkill.skill(
                SRE.id("jojo_timestop"),
                "skill.noellesroles.jojo.timestop",
                context -> {
                    ServerPlayer player = context.player();
                    if (player.getCooldowns().isOnCooldown(Items.CLOCK))
                        return false;
                    return TimeStopEffect.tryTriggerStart(player, 20 * 5,
                            Component.translatable("hud.noellesroles.jojo.the_world")
                                    .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));
                }).cooldownSeconds(240).build());

        RoleSkill.register(ModRoles.TARTAGLIA, RoleSkill.skill(
                SRE.id("tartaglia"),
                "skill.noellesroles.tartaglia",
                context -> {
                    return TartagliaRole.onSkillUsed(context.player(), context);
                }).cooldownSeconds(90).announceToSelf().showOnHud(true).build());
        // DIO技能注册：时间停止，委托组件
        RoleSkill.register(ModRoles.DIO, RoleSkill.skill(
                SRE.id("dio_timestop"),
                "skill.noellesroles.dio.timestop",
                context -> {
                    RoleData.getOptional(DIORoleData.class, context.player()).ifPresent(d -> d.tryActivateTimeStop());
                    return true;
                }).build());

        RoleSkill.register(ModRoles.SILVER_WING, RoleSkill.skill(
                org.agmas.noellesroles.game.roles.neutral.silver_wing.SilverWingEffects.EMP_SKILL_ID,
                "skill.noellesroles.silver_wing.emp",
                context -> {
                    ServerPlayer player = context.player();
                    if (player.isSpectator() || !GameUtils.isPlayerAliveAndSurvival(player)) {
                        return false;
                    }
                    if (org.agmas.noellesroles.game.roles.neutral.silver_wing.SilverWingRules.alreadyHasEmpBomb(
                            SREItemUtils.countItem(player, ModItems.EMP_BOMB))) {
                        player.displayClientMessage(Component.translatable("message.noellesroles.silver_wing.emp_owned")
                                .withStyle(ChatFormatting.RED), true);
                        return false;
                    }
                    net.minecraft.world.item.ItemStack bomb = ModItems.EMP_BOMB.getDefaultInstance();
                    if (!player.addItem(bomb)) {
                        player.drop(bomb, false);
                    }
                    return true;
                })
                .cooldownSeconds(
                        org.agmas.noellesroles.game.roles.neutral.silver_wing.SilverWingRules.EMP_SKILL_COOLDOWN_SECONDS)
                .showOnHud(true).announceToSelf(true).build());

        RoleSkill.register(ModRoles.TOMATO_HEAD,
                RoleSkill.skill(TomatoHeadRoleData.SKILL_ID, "skill.noellesroles.tomato_head.transform", context -> {
                    ServerPlayer player = context.player();
                    if (player.isSpectator()) {
                        return false;
                    }
                    return RoleData.getOptional(TomatoHeadRoleData.class, player)
                            .map(data -> data.useTransform(player)).orElse(false);
                }).cooldownSeconds(90).showOnHud(true).announceToSelf(true).build());

        RoleSkill.register(ModRoles.NATURE_SPIRIT,
                RoleSkill.skill(SRE.id("nature_spirit_camouflage"), "skill.noellesroles.nature_spirit.camouflage",
                        context -> {
                            ServerPlayer player = context.player();
                            if (player.isSpectator()) {
                                return false;
                            }
                            return NatureSpiritRole.triggerSkill(player);
                        }).cooldownSeconds(NatureSpiritRole.SKILL_COOLDOWN_SECONDS).showOnHud(true)
                        .announceToSelf(true).build());

        // 祈月者技能注册：四个技能必须**一次性**注册。
        // RoleSkill.register 内部是 UNIFIED_SKILLS.put（整体覆盖，不会合并），
        // 拆成多次调用只会留下最后一个技能，技能切换键就永远切不动。
        // 实际冷却由 PoolerRoleData 自己记账（这样商店的「减少技能冷却」才能真正
        // 缩短剩余时间），所以这里的 cooldownSeconds 为 0。
        // 领域管理器必须在注册技能时一起挂上全局 tick 与「对局结束清理」钩子。
        // 漏掉这行会导致领域永不结束：ACTIVE 残留 → 之后再放领域直接返回 false，
        // 而且 ACTIVE 是静态表，连下一局也放不出来（玩家还会被 limitPlayerToBox 永远关在领域里）。
        org.agmas.noellesroles.game.roles.killer.pooler.PoolerDomainManager.register();
        RoleSkill.register(ModRoles.POOLER,
                RoleSkill.skill(
                        SRE.id("pooler_tide"),
                        "skill.noellesroles.pooler.tide",
                        context -> RoleData.getOptional(PoolerRoleData.class, context.player())
                                .map(data -> data.tryUseSkill(context.player(), PoolerRoleData.PoolerSkill.TIDE))
                                .orElse(false))
                        .cooldownSeconds(0).showOnHud(false).announceToSelf(true).build(),
                RoleSkill.skill(
                        SRE.id("pooler_moon"),
                        "skill.noellesroles.pooler.moon",
                        context -> RoleData.getOptional(PoolerRoleData.class, context.player())
                                .map(data -> data.tryUseSkill(context.player(), PoolerRoleData.PoolerSkill.MOON))
                                .orElse(false))
                        .cooldownSeconds(0).showOnHud(false).announceToSelf(true).build(),
                RoleSkill.skill(
                        SRE.id("pooler_aquarium"),
                        "skill.noellesroles.pooler.aquarium",
                        context -> RoleData.getOptional(PoolerRoleData.class, context.player())
                                .map(data -> data.tryUseSkill(context.player(), PoolerRoleData.PoolerSkill.AQUARIUM))
                                .orElse(false))
                        .cooldownSeconds(0).showOnHud(false).announceToSelf(true).build(),
                RoleSkill.skill(
                        SRE.id("pooler_praise"),
                        "skill.noellesroles.pooler.praise",
                        context -> RoleData.getOptional(PoolerRoleData.class, context.player())
                                .map(data -> data.tryUseSkill(context.player(), PoolerRoleData.PoolerSkill.PRAISE))
                                .orElse(false))
                        .cooldownSeconds(0).showOnHud(false).announceToSelf(true).build());

        // 摘星者技能注册：同样必须一次性注册（原因同上）。
        RoleSkill.register(ModRoles.STAR_GATHERER,
                // 庇护强化（无目标）
                RoleSkill.skill(
                        SRE.id("star_gatherer_enhance"),
                        "skill.noellesroles.star_gatherer.enhance",
                        context -> RoleData.getOptional(StarGathererRoleData.class, context.player())
                                .map(data -> data.tryUseSkill(context.player(),
                                        StarGathererRoleData.StarGathererSkill.ENHANCE, null))
                                .orElse(false))
                        .cooldownSeconds(0).showOnHud(false).announceToSelf(true).build(),
                // 星之引力（无目标）
                RoleSkill.skill(
                        SRE.id("star_gatherer_gravity"),
                        "skill.noellesroles.star_gatherer.gravity",
                        context -> RoleData.getOptional(StarGathererRoleData.class, context.player())
                                .map(data -> data.tryUseSkill(context.player(),
                                        StarGathererRoleData.StarGathererSkill.GRAVITY, null))
                                .orElse(false))
                        .cooldownSeconds(0).showOnHud(false).announceToSelf(true).build(),
                // 施舍（需要选目标）
                RoleSkill.skill(
                        SRE.id("star_gatherer_alms"),
                        "skill.noellesroles.star_gatherer.alms",
                        context -> {
                            UUID targetUuid = context.target();
                            Player target = targetUuid == null ? null
                                    : context.player().level().getPlayerByUUID(targetUuid);
                            ServerPlayer targetPlayer = target instanceof ServerPlayer tsp ? tsp : null;
                            return RoleData.getOptional(StarGathererRoleData.class, context.player())
                                    .map(data -> data.tryUseSkill(context.player(),
                                            StarGathererRoleData.StarGathererSkill.ALMS, targetPlayer))
                                    .orElse(false);
                        })
                        .cooldownSeconds(0).withTarget().showOnHud(false).announceToSelf(true).build());

        // 摘星者相关事件：死亡时权杖变左轮 + 撤销全场庇护；对局结束时清掉星星实体
        StarGathererRoleData.registerEvents();
        // 星之权杖不绑定职业：待降落的星星由全局 tick 推进，任何持有者释放都能正常落下
        org.agmas.noellesroles.content.item.StarScepterItem.registerTick();

        // 黑白熊技能：吃竹子（仅真黑白熊可用，小黑白熊不能触发）。
        // 5 秒内体型×2、周围 6 格存活玩家缓慢 I、黑白熊无法移动；冷却 60 秒。
        RoleSkill.register(ModRoles.MONOKUMA,
                RoleSkill.skill(SRE.id("monokuma_eat_bamboo"),
                        "skill.noellesroles.monokuma.eat_bamboo",
                        context -> {
                            ServerPlayer player = context.player();
                            if (player.isSpectator())
                                return false;
                            var data = RoleData.getNullable(
                                    org.agmas.noellesroles.role_data.neutral.MonokumaRoleData.class,
                                    player);
                            return data != null && data.startEatBamboo(player);
                        })
                        .cooldownSeconds(org.agmas.noellesroles.role_data.neutral.MonokumaRoleData.EAT_BAMBOO_COOLDOWN_SECONDS)
                        .showOnHud(true)
                        .announceToSelf(true)
                        .build());

        // ==================== 统一技能迁移：斗士、召回者等职业 ====================
        // 斗士：钢筋铁骨
        RoleSkill.register(ModRoles.FIGHTER,
                RoleSkill.skill(SRE.id("fighter_iron_body"),
                        "skill.noellesroles.fighter.iron_body",
                        context -> {
                            ServerPlayer player = context.player();
                            if (!GameUtils.isPlayerAliveAndSurvival(player))
                                return false;
                            var data = RoleData.getNullable(
                                    org.agmas.noellesroles.role_data.innocence.BoxerRoleData.class, player);
                            if (data == null || !data.useAbility())
                                return false;
                            ConfigWorldComponent.onPlayerUsedSkill(player);
                            return true;
                        })
                        .initialCooldownTicks(org.agmas.noellesroles.role_data.innocence.BoxerRoleData.INITIAL_COOLDOWN)
                        .cooldownTicks(org.agmas.noellesroles.role_data.innocence.BoxerRoleData.ABILITY_COOLDOWN)
                        .showOnHud(true)
                        .recordReplay()
                        .build());

        // 召回者：标记位置 / 传送回标记点
        RoleSkill.register(ModRoles.RECALLER,
                RoleSkill.skill(SRE.id("recaller_recall"),
                        "skill.noellesroles.recaller.recall",
                        context -> {
                            ServerPlayer player = context.player();
                            if (!GameUtils.isPlayerAliveAndSurvival(player))
                                return false;
                            var data = RoleData.getNullable(
                                    org.agmas.noellesroles.role_data.innocence.RecallerRoleData.class, player);
                            if (data == null)
                                return false;
                            NoellesRolesConfig cfg = NoellesRolesConfig.HANDLER.instance();
                            if (!data.placed) {
                                if (!data.setPosition())
                                    return false;
                                context.setSkillCooldown(GameConstants.getInTicks(0, cfg.recallerMarkCooldown));
                                return true;
                            }
                            SREPlayerShopComponent shop = SREPlayerShopComponent.KEY.get(player);
                            if (shop.balance < 100) {
                                player.displayClientMessage(
                                        Component.translatable("tip.recaller.not_enough_money",
                                                io.wifi.starrailexpress.util.ShopEntry.Currency.MONEY.amountText(100))
                                                .withStyle(ChatFormatting.RED),
                                        true);
                                return false;
                            }
                            shop.balance -= 100;
                            shop.sync();
                            data.teleport();
                            context.setSkillCooldown(GameConstants.getInTicks(0, cfg.recallerTeleportCooldown));
                            return true;
                        })
                        .cooldownTicks(0)
                        .noCastCCA(true)
                        .showOnHud(true)
                        .recordReplay()
                        .build());

        // 运动员：疾跑
        RoleSkill.register(ModRoles.ATHLETE,
                RoleSkill.skill(SRE.id("athlete_sprint"),
                        "skill.noellesroles.athlete.sprint",
                        context -> {
                            ServerPlayer player = context.player();
                            if (!GameUtils.isPlayerAliveAndSurvival(player))
                                return false;
                            var data = RoleData.getNullable(
                                    org.agmas.noellesroles.role_data.innocence.AthleteRoleData.class, player);
                            if (data == null || !data.useAbility())
                                return false;
                            ConfigWorldComponent.onPlayerUsedSkill(player);
                            return true;
                        })
                        .initialCooldownTicks(1200)
                        .cooldownTicks(org.agmas.noellesroles.role_data.innocence.AthleteRoleData.ABILITY_COOLDOWN)
                        .showOnHud(true)
                        .recordReplay()
                        .build());

        // 忍者：格挡（冷却在护盾消耗/结束后开始）
        RoleSkill.register(ModRoles.NINJA,
                RoleSkill.skill(org.agmas.noellesroles.role_data.killer.NinjaRoleData.SKILL_ID,
                        "skill.noellesroles.ninja.block",
                        context -> {
                            ServerPlayer player = context.player();
                            var data = RoleData.getNullable(
                                    org.agmas.noellesroles.role_data.killer.NinjaRoleData.class, player);
                            if (data == null || !data.useAbility())
                                return false;
                            ConfigWorldComponent.onPlayerUsedSkill(player);
                            return true;
                        })
                        .cooldownTicks(0)
                        .showOnHud(true)
                        .recordReplay()
                        .build());

        // 明星：聚光灯
        RoleSkill.register(ModRoles.SUPERSTAR,
                RoleSkill.skill(SRE.id("superstar_spotlight"),
                        "skill.noellesroles.superstar.spotlight",
                        context -> {
                            ServerPlayer player = context.player();
                            if (!GameUtils.isPlayerAliveAndSurvival(player))
                                return false;
                            var data = RoleData.getNullable(
                                    org.agmas.noellesroles.role_data.innocence.SuperStarRoleData.class, player);
                            if (data == null || !data.useAbility())
                                return false;
                            ConfigWorldComponent.onPlayerUsedSkill(player);
                            return true;
                        })
                        .cooldownTicks(org.agmas.noellesroles.role_data.innocence.SuperStarRoleData.ABILITY_COOLDOWN)
                        .showOnHud(true)
                        .recordReplay()
                        .build());

        // 影隼：掠食 + 潜行脱下喷气背包
        RoleSkill.register(ModRoles.SHADOW_FALCON,
                RoleSkill.skill(SRE.id("shadow_falcon_predation"),
                        "skill.noellesroles.shadow_falcon.predation",
                        context -> {
                            ServerPlayer player = context.player();
                            if (!GameUtils.isPlayerAliveAndSurvival(player))
                                return false;
                            var data = RoleData.getNullable(
                                    org.agmas.noellesroles.role_data.killer.ShadowFalconRoleData.class, player);
                            if (data == null || !data.useAbility())
                                return false;
                            ConfigWorldComponent.onPlayerUsedSkill(player);
                            return true;
                        })
                        .initialCooldownTicks(org.agmas.noellesroles.role_data.killer.ShadowFalconRoleData.INITIAL_COOLDOWN)
                        .cooldownTicks(org.agmas.noellesroles.role_data.killer.ShadowFalconRoleData.SKILL_COOLDOWN)
                        .showOnHud(true)
                        .recordReplay()
                        .build(),
                RoleSkill.skill(SRE.id("shadow_falcon_remove_jetpack"),
                        "skill.noellesroles.shadow_falcon.remove_jetpack",
                        context -> {
                            ServerPlayer player = context.player();
                            if (!GameUtils.isPlayerAliveAndSurvival(player))
                                return false;
                            var data = RoleData.getNullable(
                                    org.agmas.noellesroles.role_data.killer.ShadowFalconRoleData.class, player);
                            if (data == null)
                                return false;
                            data.removeJetpack();
                            return true;
                        })
                        .shifted(true)
                        .showOnHud(true)
                        .build());

        // 玉将军：飞踢
        RoleSkill.register(ModRoles.JADE_GENERAL,
                RoleSkill.skill(SRE.id("jade_general_kick"),
                        "skill.noellesroles.jade_general.kick",
                        context -> {
                            ServerPlayer player = context.player();
                            if (!GameUtils.isPlayerAliveAndSurvival(player))
                                return false;
                            boolean used = RoleData.getOptional(
                                    org.agmas.noellesroles.role_data.innocence.JadeGeneralRoleData.class, player)
                                    .map(org.agmas.noellesroles.role_data.innocence.JadeGeneralRoleData::useSkill)
                                    .orElse(false);
                            if (used) {
                                ConfigWorldComponent.onPlayerUsedSkill(player);
                            }
                            return used;
                        })
                        .cooldownSeconds(35)
                        .showOnHud(true)
                        .recordReplay()
                        .build());

        // 里昂：格斗体术（命中才进冷却）
        RoleSkill.register(ModRoles.LEON,
                RoleSkill.skill(SRE.id("leon_kick"),
                        "skill.noellesroles.leon.kick",
                        context -> {
                            ServerPlayer player = context.player();
                            NoellesRolesConfig cfg = NoellesRolesConfig.HANDLER.instance();
                            player.swing(net.minecraft.world.InteractionHand.MAIN_HAND, true);
                            ServerPlayer victim = org.agmas.noellesroles.AbilityHandler.findKickTarget(player, cfg.leonKickRange);
                            if (victim != null) {
                                net.minecraft.world.phys.Vec3 dir = org.agmas.noellesroles.AbilityHandler
                                        .horizontalLookDirection(player, victim);
                                victim.knockback(cfg.leonKickKnockback, -dir.x, -dir.z);
                                net.minecraft.world.phys.Vec3 kickVel = victim.getDeltaMovement();
                                victim.setDeltaMovement(kickVel.x, kickVel.y * 0.4D, kickVel.z);
                                victim.setLastHurtByMob(player);
                                victim.hurtMarked = true;
                                victim.connection.send(
                                        new net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket(victim));
                                int slowTicks = (int) (cfg.leonKickSlowSeconds * 20);
                                victim.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, slowTicks, 2));
                                player.level().playSound(null, victim.blockPosition(),
                                        SoundEvents.PLAYER_ATTACK_KNOCKBACK, SoundSource.PLAYERS, 1.0f, 1.0f);
                                context.setSkillCooldown(GameConstants.getInTicks(0, cfg.leonKickCooldown));
                                player.displayClientMessage(
                                        Component.translatable("message.noellesroles.leon.kick_hit")
                                                .withStyle(ChatFormatting.AQUA),
                                        true);
                                ConfigWorldComponent.onPlayerUsedSkill(player);
                                return true;
                            }
                            player.displayClientMessage(
                                    Component.translatable("message.noellesroles.leon.kick_miss")
                                            .withStyle(ChatFormatting.GRAY),
                                    true);
                            return false;
                        })
                        .cooldownTicks(0)
                        .showOnHud(true)
                        .recordReplay()
                        .build());

        // 变形者：召唤举刀假人
        RoleSkill.register(ModRoles.MORPHLING,
                RoleSkill.skill(SRE.id("morphling_dummy"),
                        "skill.noellesroles.morphling.dummy",
                        context -> {
                            ServerPlayer player = context.player();
                            if (!GameUtils.isPlayerAliveAndSurvival(player))
                                return false;
                            NoellesRolesConfig cfg = NoellesRolesConfig.HANDLER.instance();
                            var level = player.serverLevel();
                            var morphComp = RoleData.getNullable(
                                    org.agmas.noellesroles.role_data.killer.MorphlingRoleData.class, player);
                            var aliveOthers = level.players().stream()
                                    .filter(p -> GameUtils.isPlayerAliveAndSurvival(p)
                                            && !p.getUUID().equals(player.getUUID()))
                                    .toList();
                            UUID skin;
                            if (!aliveOthers.isEmpty()) {
                                skin = aliveOthers.get(level.random.nextInt(aliveOthers.size())).getUUID();
                            } else {
                                skin = (morphComp != null && morphComp.morphTicks > 0 && morphComp.disguise != null)
                                        ? morphComp.disguise
                                        : player.getUUID();
                            }
                            float yaw = player.getYRot();
                            double rad = Math.toRadians(yaw);
                            double dx = -Math.sin(rad);
                            double dz = Math.cos(rad);
                            var dummy = new org.agmas.noellesroles.content.entity.MorphlingKnifeDummyEntity(
                                    org.agmas.noellesroles.init.ModEntities.MORPHLING_KNIFE_DUMMY, level);
                            dummy.setPos(player.getX() + dx * 1.5D, player.getY(), player.getZ() + dz * 1.5D);
                            dummy.setup(player, skin, GameConstants.getInTicks(0, cfg.morphlingDummyLifetime), yaw);
                            level.addFreshEntity(dummy);
                            level.playSound(null, player.blockPosition(),
                                    SoundEvents.PLAYER_ATTACK_STRONG, SoundSource.PLAYERS, 0.8f, 1.2f);
                            player.displayClientMessage(
                                    Component.translatable("message.noellesroles.morphling.dummy_spawned")
                                            .withStyle(ChatFormatting.GREEN),
                                    true);
                            ConfigWorldComponent.onPlayerUsedSkill(player);
                            return true;
                        })
                        .cooldownTicks(GameConstants.getInTicks(0, NoellesRolesConfig.HANDLER.instance().morphlingDummyCooldown))
                        .showOnHud(true)
                        .recordReplay()
                        .build());

        // 故障机器人：摘下夜视仪
        RoleSkill.register(ModRoles.GLITCH_ROBOT,
                RoleSkill.skill(SRE.id("glitch_robot_glasses"),
                        "skill.noellesroles.glitch_robot.glasses",
                        context -> {
                            ServerPlayer player = context.player();
                            if (!GameUtils.isPlayerAliveAndSurvival(player))
                                return false;
                            if (!org.agmas.noellesroles.utils.RoleUtils.isPlayerHasFreeSlot(player)) {
                                player.displayClientMessage(
                                        Component.translatable("message.hotbar.full").withStyle(ChatFormatting.RED),
                                        true);
                                return false;
                            }
                            if (!player.getSlot(103).get().is(ModItems.NIGHT_VISION_GLASSES)) {
                                player.displayClientMessage(
                                        Component.translatable("info.glitch_robot.noglasses_on_head")
                                                .withStyle(ChatFormatting.RED),
                                        true);
                                return false;
                            }
                            org.agmas.noellesroles.utils.RoleUtils.insertStackInFreeSlot(player,
                                    player.getSlot(103).get().copy());
                            player.getInventory().armor.set(3, ItemStack.EMPTY);
                            player.displayClientMessage(
                                    Component.translatable("info.glitch_robot.take_off_glasses.success")
                                            .withStyle(ChatFormatting.GREEN),
                                    true);
                            player.removeEffect(MobEffects.NIGHT_VISION);
                            return true;
                        })
                        .showOnHud(true)
                        .build());

        // 潜水员：脱下潜水装备
        RoleSkill.register(ModRoles.DIVER,
                RoleSkill.skill(SRE.id("diver_remove_gear"),
                        "skill.noellesroles.diver.remove_gear",
                        context -> {
                            ServerPlayer player = context.player();
                            if (!org.agmas.noellesroles.utils.RoleUtils.isPlayerHasFreeSlot(player)) {
                                player.displayClientMessage(
                                        Component.translatable("message.hotbar.full").withStyle(ChatFormatting.RED),
                                        true);
                                return false;
                            }
                            boolean removedAny = false;
                            ItemStack headItem = player.getSlot(103).get();
                            if (!headItem.isEmpty()) {
                                org.agmas.noellesroles.utils.RoleUtils.insertStackInFreeSlot(player, headItem.copy());
                                player.getInventory().armor.set(3, ItemStack.EMPTY);
                                removedAny = true;
                            }
                            ItemStack feetItem = player.getSlot(100).get();
                            if (!feetItem.isEmpty()) {
                                org.agmas.noellesroles.utils.RoleUtils.insertStackInFreeSlot(player, feetItem.copy());
                                player.getInventory().armor.set(0, ItemStack.EMPTY);
                                removedAny = true;
                            }
                            if (removedAny) {
                                player.displayClientMessage(
                                        Component.translatable("info.diver.remove_equipment.success")
                                                .withStyle(ChatFormatting.GREEN),
                                        true);
                                player.removeEffect(MobEffects.WATER_BREATHING);
                                player.removeEffect(MobEffects.DOLPHINS_GRACE);
                                return true;
                            }
                            player.displayClientMessage(
                                    Component.translatable("info.diver.no_equipment").withStyle(ChatFormatting.RED),
                                    true);
                            return false;
                        })
                        .showOnHud(true)
                        .build());

        // 退伍军人：持刀冲刺
        RoleSkill.register(ModRoles.VETERAN,
                RoleSkill.skill(SRE.id("veteran_dash"),
                        "skill.noellesroles.veteran.dash",
                        context -> {
                            ServerPlayer player = context.player();
                            if (!GameUtils.isPlayerAliveAndSurvival(player))
                                return false;
                            if (!org.agmas.noellesroles.game.roles.innocence.veteran.VeteranKnifeHandler
                                    .isVeteranKnife(player.getMainHandItem())
                                    && !org.agmas.noellesroles.game.roles.innocence.veteran.VeteranKnifeHandler
                                            .isVeteranKnife(player.getOffhandItem())) {
                                player.displayClientMessage(
                                        Component.translatable("message.noellesroles.veteran_dash.no_knife")
                                                .withStyle(ChatFormatting.RED),
                                        true);
                                return false;
                            }
                            net.minecraft.world.phys.Vec3 movement = player.getDeltaMovement();
                            net.minecraft.world.phys.Vec3 horizontal = new net.minecraft.world.phys.Vec3(movement.x, 0.0D, movement.z);
                            if (horizontal.lengthSqr() < 0.0025D) {
                                net.minecraft.world.phys.Vec3 look = player.getLookAngle();
                                horizontal = new net.minecraft.world.phys.Vec3(look.x, 0.0D, look.z);
                            }
                            if (horizontal.lengthSqr() < 1.0E-4D)
                                return false;
                            net.minecraft.world.phys.Vec3 dir = horizontal.normalize();
                            net.minecraft.world.phys.Vec3 current = player.getDeltaMovement();
                            net.minecraft.world.phys.Vec3 dashMotion = new net.minecraft.world.phys.Vec3(
                                    dir.x * 1.25D, current.y, dir.z * 1.25D);
                            player.setDeltaMovement(dashMotion);
                            player.hurtMarked = true;
                            player.connection.send(
                                    new net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket(player.getId(), dashMotion));
                            player.level().playSound(null, player.blockPosition(),
                                    SoundEvents.TRIDENT_THROW.value(), SoundSource.PLAYERS, 0.7F, 1.4F);
                            ConfigWorldComponent.onPlayerUsedSkill(player);
                            return true;
                        })
                        .cooldownSeconds(60)
                        .showOnHud(true)
                        .recordReplay()
                        .build());

        // 交换者：正前方瞬移交换
        RoleSkill.register(ModRoles.SWAPPER,
                RoleSkill.skill(SRE.id("swapper_front_swap"),
                        "skill.noellesroles.swapper.front_swap",
                        context -> {
                            ServerPlayer player = context.player();
                            SREGameWorldComponent gw = SREGameWorldComponent.KEY.get(player.level());
                            if (!gw.isSkillAvailable) {
                                player.displayClientMessage(
                                        Component.translatable("message.tip.skill_disabled")
                                                .withStyle(ChatFormatting.RED),
                                        true);
                                return false;
                            }
                            var opt = RoleData.getOptional(
                                    org.agmas.noellesroles.role_data.killer.SwapperRoleData.class, player);
                            if (opt.isEmpty())
                                return false;
                            opt.get().frontSwap(player);
                            return true;
                        })
                        .cooldownTicks(0)
                        // G 键冷却在释放成功时写入本技能状态（见 SwapperRoleData#frontSwap），
                        // 统一技能 HUD 因此能正常显示冷却倒计时。
                        // 背包交换技能沿用旧的 SREAbilityPlayerComponent.cooldown，
                        // 若让本技能回写旧字段，mirrorSelectedSkill 每 tick 会把背包冷却覆盖成 0。
                        .noCastCCA(true)
                        .showOnHud(true)
                        .build());

        // 苦力怕：引爆
        RoleSkill.register(org.agmas.noellesroles.role.bouns.BounsRoles.CREEPER,
                RoleSkill.skill(SRE.id("creeper_ignite"),
                        "skill.noellesroles.creeper.ignite",
                        context -> {
                            ServerPlayer player = context.player();
                            SREGameWorldComponent gw = SREGameWorldComponent.KEY.get(player.level());
                            if (!gw.isSkillAvailable) {
                                player.displayClientMessage(
                                        Component.translatable("message.tip.skill_disabled")
                                                .withStyle(ChatFormatting.RED),
                                        true);
                                return false;
                            }
                            boolean ignited = RoleData.getOptional(
                                    org.agmas.noellesroles.role_data.killer.CreeperRoleData.class, player)
                                    .map(org.agmas.noellesroles.role_data.killer.CreeperRoleData::ignite)
                                    .orElse(false);
                            if (ignited) {
                                ConfigWorldComponent.onPlayerUsedSkill(player);
                            }
                            return ignited;
                        })
                        .cooldownTicks(0)
                        .showOnHud(true)
                        .recordReplay()
                        .build());

        // 微型调查兵：全局击杀冷却与碰撞事件 + 瓦斯突袭技能（回旋刃舞改为 Shift+左键）
        org.agmas.noellesroles.role.vigilante.OdmScoutRole.registerEvents();
        RoleSkill.register(ModRoles.ODM_SCOUT,
                RoleSkill.skill(SRE.id("odm_scout_gas_surge"),
                        "skill.noellesroles.odm_scout.gas_surge",
                        org.agmas.noellesroles.role.vigilante.OdmScoutRole::triggerGasSurge)
                        .cooldownSeconds(8)
                        .showOnHud(true)
                        .recordReplay()
                        .announceToSelf(false)
                        .build());
    }

}
