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

import io.wifi.starrailexpress.network.packet.EditNewspaperPacket;
import io.wifi.starrailexpress.network.packet.EnableTaskHighlightPacket;
import io.wifi.starrailexpress.network.packet.ShowCustomNewspaperPacket;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import org.agmas.noellesroles.client.gunfx.GunTracerS2CPacket;
import org.agmas.noellesroles.client.gunfx.StalkerDashTrailS2CPacket;
import org.agmas.noellesroles.client.gunfx.StalkerPierceFxS2CPacket;
import org.agmas.noellesroles.content.item.ZeroOneFiveShootPayload;
import org.agmas.noellesroles.content.item.spear.SpearCombat;
import org.agmas.noellesroles.packet.*;

public class ModPackets {
    // ==================== 网络包ID定义 ====================
    public static final CustomPacketPayload.Type<MorphC2SPacket> MORPH_PACKET = MorphC2SPacket.ID;
    public static final CustomPacketPayload.Type<SwapperC2SPacket> SWAP_PACKET = SwapperC2SPacket.ID;
    public static final CustomPacketPayload.Type<AbilityC2SPacket> ABILITY_PACKET = AbilityC2SPacket.ID;
    public static final CustomPacketPayload.Type<OpenIntroPayload> OPEN_INTRO_PACKET = OpenIntroPayload.ID;
    public static final CustomPacketPayload.Type<VultureEatC2SPacket> VULTURE_PACKET = VultureEatC2SPacket.ID;
    public static final CustomPacketPayload.Type<ThiefStealC2SPacket> THIEF_PACKET = ThiefStealC2SPacket.ID;
    public static final CustomPacketPayload.Type<ManipulatorC2SPacket> MANIPULATOR_PACKET = ManipulatorC2SPacket.ID;
    public static final CustomPacketPayload.Type<AmonSelectTargetC2SPacket> AMON_SELECT_TARGET_PACKET = AmonSelectTargetC2SPacket.ID;

    public static final CustomPacketPayload.Type<ExecutionerSelectTargetC2SPacket> EXECUTIONER_SELECT_TARGET_PACKET = ExecutionerSelectTargetC2SPacket.ID;
    public static final CustomPacketPayload.Type<InsaneKillerAbilityC2SPacket> INSANE_KILLER_ABILITY_PACKET = InsaneKillerAbilityC2SPacket.ID;
    public static final CustomPacketPayload.Type<RecorderC2SPacket> RECORDER_PACKET = RecorderC2SPacket.TYPE;
    public static final CustomPacketPayload.Type<MercenaryContractSignC2SPacket> MERCENARY_CONTRACT_SIGN_PACKET = MercenaryContractSignC2SPacket.TYPE;
    public static final CustomPacketPayload.Type<MonitorMarkC2SPacket> MONITOR_MARK_PACKET = MonitorMarkC2SPacket.ID;
    public static final CustomPacketPayload.Type<WaterGhostUseSkillC2SPacket> WATER_GHOST_SKILL_PACKET = WaterGhostUseSkillC2SPacket.TYPE;

    public static final CustomPacketPayload.Type<MorticianToggleModeC2SPacket> MORTICIAN_TOGGLE_MODE_PACKET = MorticianToggleModeC2SPacket.TYPE;

    public static final CustomPacketPayload.Type<MorticianCreateBodyC2SPacket> MORTICIAN_CREATE_BODY_PACKET = MorticianCreateBodyC2SPacket.TYPE;

    public static final CustomPacketPayload.Type<ImitatorSwitchSlotC2SPacket> IMITATOR_SWITCH_SLOT_PACKET = ImitatorSwitchSlotC2SPacket.TYPE;

    public static void registerPackets() {
        org.agmas.noellesroles.game.instinct.DistantInstinctSync.register();
        org.agmas.noellesroles.game.motion.SkillMotion.register();
        PayloadTypeRegistry.playS2C().register(GhostEyeCenterS2CPacket.ID, GhostEyeCenterS2CPacket.CODEC);
        PayloadTypeRegistry.playC2S().register(RivalWeaponSelectC2SPacket.ID, RivalWeaponSelectC2SPacket.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(RivalWeaponSelectC2SPacket.ID,
                (payload, context) -> context.server().execute(() ->
                        org.agmas.noellesroles.game.roles.neutral.rival_blades.RivalBladesRole
                                .selectWeapon(context.player(), payload.kind())));
        ScattererFormC2SPayload.register();
        org.agmas.noellesroles.game.roles.killer.scatterer.ScattererInput.register();
        PayloadTypeRegistry.playS2C().register(
                org.agmas.noellesroles.packet.ScattererSyncS2CPayload.ID,
                org.agmas.noellesroles.packet.ScattererSyncS2CPayload.CODEC);
        PayloadTypeRegistry.playC2S().register(
                org.agmas.noellesroles.packet.StringerLinkC2SPayload.ID,
                org.agmas.noellesroles.packet.StringerLinkC2SPayload.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(
                org.agmas.noellesroles.packet.StringerLinkC2SPayload.ID,
                org.agmas.noellesroles.packet.StringerLinkC2SPayload::receive);
        org.agmas.noellesroles.game.minigame.roulette.RouletteNetworking.register();
        org.agmas.noellesroles.game.minigame.roulette.RouletteSupply.register();
        PayloadTypeRegistry.playC2S().register(RouletteDevilC2SPacket.ID, RouletteDevilC2SPacket.CODEC);
        PayloadTypeRegistry.playS2C().register(RouletteDevilStateS2CPacket.ID, RouletteDevilStateS2CPacket.CODEC);
        org.agmas.noellesroles.game.roles.neutral.roulette_devil.RouletteDevilSessions.registerNetworking();
        PayloadTypeRegistry.playC2S().register(DecreeC2SPacket.ID, DecreeC2SPacket.CODEC);
        PayloadTypeRegistry.playS2C().register(DecreeS2CPacket.ID, DecreeS2CPacket.CODEC);
        PayloadTypeRegistry.playC2S().register(CloneDoctorActionC2SPacket.ID, CloneDoctorActionC2SPacket.CODEC);
        PayloadTypeRegistry.playS2C().register(CloneDoctorStateS2CPacket.ID, CloneDoctorStateS2CPacket.CODEC);
        PayloadTypeRegistry.playC2S().register(IdentityScannerRequestC2SPacket.ID, IdentityScannerRequestC2SPacket.CODEC);
        PayloadTypeRegistry.playS2C().register(IdentityScannerStateS2CPacket.ID, IdentityScannerStateS2CPacket.CODEC);
        PayloadTypeRegistry.playC2S().register(DirectorSelectActorC2SPacket.ID, DirectorSelectActorC2SPacket.CODEC);
        PayloadTypeRegistry.playS2C().register(DirectorScreensSyncS2CPacket.ID, DirectorScreensSyncS2CPacket.CODEC);
        PayloadTypeRegistry.playS2C().register(
                org.agmas.noellesroles.game.modes.echo.visual.EchoVisualPayload.ID,
                org.agmas.noellesroles.game.modes.echo.visual.EchoVisualPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(
                org.agmas.noellesroles.game.modes.echo.objective.EchoSoundPayload.ID,
                org.agmas.noellesroles.game.modes.echo.objective.EchoSoundPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(
                org.agmas.noellesroles.game.modes.echo.specialization.EchoSpecializationPayload.ID,
                org.agmas.noellesroles.game.modes.echo.specialization.EchoSpecializationPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(
                org.agmas.noellesroles.game.modes.echo.rules.EchoRulesPayload.ID,
                org.agmas.noellesroles.game.modes.echo.rules.EchoRulesPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(
                org.agmas.noellesroles.game.modes.echo.objective.EchoPublicPayload.ID,
                org.agmas.noellesroles.game.modes.echo.objective.EchoPublicPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(
                org.agmas.noellesroles.game.modes.echo.objective.EchoMachinePayload.ID,
                org.agmas.noellesroles.game.modes.echo.objective.EchoMachinePayload.CODEC);
        PayloadTypeRegistry.playS2C().register(
                org.agmas.noellesroles.game.modes.echo.map.EchoFacilityMapPayload.ID,
                org.agmas.noellesroles.game.modes.echo.map.EchoFacilityMapPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(
                org.agmas.noellesroles.game.modes.echo.map.EchoMapPreviewPayload.ID,
                org.agmas.noellesroles.game.modes.echo.map.EchoMapPreviewPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(
                org.agmas.noellesroles.game.modes.echo.runtime.EchoIntroPayload.ID,
                org.agmas.noellesroles.game.modes.echo.runtime.EchoIntroPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(
                org.agmas.noellesroles.game.modes.echo.anim.EchoHuntPayload.ID,
                org.agmas.noellesroles.game.modes.echo.anim.EchoHuntPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(
                org.agmas.noellesroles.game.modes.echo.anim.EchoRollPayload.ID,
                org.agmas.noellesroles.game.modes.echo.anim.EchoRollPayload.CODEC);
        PayloadTypeRegistry.playC2S().register(
                org.agmas.noellesroles.game.modes.echo.action.EchoRollRequest.ID,
                org.agmas.noellesroles.game.modes.echo.action.EchoRollRequest.CODEC);
        PayloadTypeRegistry.playS2C().register(
                org.agmas.noellesroles.game.modes.echo.editor.EchoEditorStatePayload.ID,
                org.agmas.noellesroles.game.modes.echo.editor.EchoEditorStatePayload.CODEC);
        PayloadTypeRegistry.playC2S().register(
                org.agmas.noellesroles.game.modes.echo.editor.EchoEditorActionPayload.ID,
                org.agmas.noellesroles.game.modes.echo.editor.EchoEditorActionPayload.CODEC);
        PayloadTypeRegistry.playC2S().register(
                org.agmas.noellesroles.game.modes.echo.action.EchoCancelActionPayload.ID,
                org.agmas.noellesroles.game.modes.echo.action.EchoCancelActionPayload.CODEC);
        PayloadTypeRegistry.playC2S().register(
                org.agmas.noellesroles.game.modes.echo.inventory.EchoInventoryPayload.ID,
                org.agmas.noellesroles.game.modes.echo.inventory.EchoInventoryPayload.CODEC);
        PayloadTypeRegistry.playC2S().register(
                org.agmas.noellesroles.game.modes.echo.specialization.EchoSpecializationSelectPayload.ID,
                org.agmas.noellesroles.game.modes.echo.specialization.EchoSpecializationSelectPayload.CODEC);
        // 商店：客户端只发「买哪一个 / 哪台售货机」，价格与余额由服务端判定。
        PayloadTypeRegistry.playC2S().register(
                org.agmas.noellesroles.game.modes.echo.economy.EchoShopPayload.ID,
                org.agmas.noellesroles.game.modes.echo.economy.EchoShopPayload.CODEC);
        // 股票页：客户端只发快照请求或买卖动作，行情与余额由服务端判定。
        PayloadTypeRegistry.playC2S().register(
                org.agmas.noellesroles.packet.StockActionC2SPacket.ID,
                org.agmas.noellesroles.packet.StockActionC2SPacket.CODEC);
        // 售货机打开：服务端 → 本人，只带机器坐标。
        PayloadTypeRegistry.playS2C().register(
                org.agmas.noellesroles.game.modes.echo.economy.EchoVendingOpenPayload.ID,
                org.agmas.noellesroles.game.modes.echo.economy.EchoVendingOpenPayload.CODEC);
        // 修机小游戏：服务端下发本轮判定，客户端只回传按钮位置。
        PayloadTypeRegistry.playS2C().register(
                org.agmas.noellesroles.game.modes.echo.repair.EchoRepairPayload.ID,
                org.agmas.noellesroles.game.modes.echo.repair.EchoRepairPayload.CODEC);
        PayloadTypeRegistry.playC2S().register(
                org.agmas.noellesroles.game.modes.echo.repair.EchoRepairSubmitPayload.ID,
                org.agmas.noellesroles.game.modes.echo.repair.EchoRepairSubmitPayload.CODEC);
        org.agmas.noellesroles.game.dio.RoadRollerAttack.register();
        PayloadTypeRegistry.playS2C().register(Error404StateS2CPacket.ID, Error404StateS2CPacket.CODEC);
        PayloadTypeRegistry.playS2C().register(Error404FeedbackS2CPacket.ID, Error404FeedbackS2CPacket.CODEC);
        PayloadTypeRegistry.playC2S().register(Error404ActionC2SPacket.ID, Error404ActionC2SPacket.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(Error404ActionC2SPacket.ID,
                (payload, context) -> context.server().execute(() ->
                        org.agmas.noellesroles.game.command_block.Error404Role.handleAction(context.player(), payload)));
        PayloadTypeRegistry.playS2C().register(RefreshDimensionsS2CPacket.ID,
                RefreshDimensionsS2CPacket.CODEC);
        PayloadTypeRegistry.playS2C().register(FakeSteveControlS2CPacket.ID,
                FakeSteveControlS2CPacket.CODEC);
        PayloadTypeRegistry.playS2C().register(FakeSteveApparitionS2CPacket.ID,
                FakeSteveApparitionS2CPacket.CODEC);
        PayloadTypeRegistry.playS2C().register(PurpleMonsterEventS2CPacket.ID,
                PurpleMonsterEventS2CPacket.CODEC);
        PayloadTypeRegistry.playS2C().register(PurpleMonsterProgressS2CPacket.ID,
                PurpleMonsterProgressS2CPacket.CODEC);
        PayloadTypeRegistry.playS2C().register(org.agmas.noellesroles.packet.CommandBlockProgressS2CPacket.ID,
                org.agmas.noellesroles.packet.CommandBlockProgressS2CPacket.CODEC);
        PayloadTypeRegistry.playS2C().register(
                org.agmas.noellesroles.packet.CommandBlockImpactS2CPacket.ID,
                org.agmas.noellesroles.packet.CommandBlockImpactS2CPacket.CODEC);
        PayloadTypeRegistry.playS2C().register(
                org.agmas.noellesroles.packet.HimFxS2CPacket.ID,
                org.agmas.noellesroles.packet.HimFxS2CPacket.CODEC);
        PayloadTypeRegistry.playS2C().register(
                org.agmas.noellesroles.packet.CommandBlockFinaleS2CPacket.ID,
                org.agmas.noellesroles.packet.CommandBlockFinaleS2CPacket.CODEC);
        PayloadTypeRegistry.playC2S().register(PurpleMonsterEventC2SPacket.ID,
                PurpleMonsterEventC2SPacket.CODEC);
        // PayloadTypeRegistry.playS2C().register(FakeSteveHuntS2CPacket.ID,
        //         FakeSteveHuntS2CPacket.CODEC);
        PayloadTypeRegistry.playC2S().register(FakeSteveApparitionObservationC2SPacket.ID,
                FakeSteveApparitionObservationC2SPacket.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(FakeSteveApparitionObservationC2SPacket.ID,
                (payload, context) -> context.server().execute(() ->
                        org.agmas.noellesroles.game.fake_steve.FakeSteveApparitions
                                .onObservation(context.player(), payload.apparitionId(), payload.stage())));
        // 时间回溯的客户端镜头/后处理触发包。
        PayloadTypeRegistry.playS2C().register(TimeRewindVisualS2CPacket.ID,
                TimeRewindVisualS2CPacket.CODEC);
        PayloadTypeRegistry.playS2C().register(TrueDreamStateS2CPacket.ID,
                TrueDreamStateS2CPacket.CODEC);
        PayloadTypeRegistry.playC2S().register(TrueDreamActionC2SPacket.ID,
                TrueDreamActionC2SPacket.CODEC);
        org.agmas.noellesroles.packet.TrueDreamChunkRepairC2SPacket.register();
        PayloadTypeRegistry.playS2C().register(ProblemScreenOpenC2SPacket.ID,
                ProblemScreenOpenC2SPacket.CODEC);
        PayloadTypeRegistry.playC2S().register(ExecutionerSelectTargetC2SPacket.ID,
                ExecutionerSelectTargetC2SPacket.CODEC);
        PayloadTypeRegistry.playC2S().register(ProblemSetEventC2SPacket.ID,
                ProblemSetEventC2SPacket.CODEC);
                
        PayloadTypeRegistry.playC2S().register(RhythmGameResultC2SPacket.ID,
                RhythmGameResultC2SPacket.CODEC);
        PayloadTypeRegistry.playC2S().register(BroadcasterC2SPacket.ID, BroadcasterC2SPacket.CODEC);
        PayloadTypeRegistry.playC2S().register(TerminalCommandC2SPacket.ID, TerminalCommandC2SPacket.CODEC);
        PayloadTypeRegistry.playC2S().register(NinjaAbilityC2SPacket.ID, NinjaAbilityC2SPacket.CODEC);
        // 怨灵：附身状态同步（S2C，客户端接收器在 VengefulSpiritClientState）
        PayloadTypeRegistry.playS2C().register(VengefulSpiritStateS2CPacket.ID,
                VengefulSpiritStateS2CPacket.CODEC);
        // 下界合金矛：客户端左键直刺
        PayloadTypeRegistry.playC2S().register(
                org.agmas.noellesroles.packet.SpearStabC2SPacket.ID,
                org.agmas.noellesroles.packet.SpearStabC2SPacket.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(
                org.agmas.noellesroles.packet.SpearStabC2SPacket.ID,
                (payload, context) -> context.server().execute(() -> SpearCombat
                        .handleStab(context.player(), payload.entityId())));

        // 幽露：自由摄像机进入/退出（S2C）、摄像机位置上报与 ESC 取消（C2S）
        PayloadTypeRegistry.playS2C().register(YouluFreeCamS2CPacket.ID, YouluFreeCamS2CPacket.CODEC);
        PayloadTypeRegistry.playC2S().register(YouluCamPosC2SPacket.ID, YouluCamPosC2SPacket.CODEC);
        PayloadTypeRegistry.playC2S().register(YouluFreeCamCancelC2SPacket.ID,
                YouluFreeCamCancelC2SPacket.CODEC);

        PayloadTypeRegistry.playC2S().register(AbilityWithTargetC2SPacket.ID, AbilityWithTargetC2SPacket.CODEC);

        PayloadTypeRegistry.playC2S().register(VendingMachinesBuyC2SPacket.TYPE,
                VendingMachinesBuyC2SPacket.CODEC);
        PayloadTypeRegistry.playC2S().register(LotteryMachineDrawC2SPacket.TYPE,
                LotteryMachineDrawC2SPacket.CODEC);

        PayloadTypeRegistry.playS2C().register(VendingBuyMessageCallBackS2CPacket.ID,
                VendingBuyMessageCallBackS2CPacket.CODEC);
        PayloadTypeRegistry.playS2C().register(OpenLotteryMachineScreenS2CPacket.ID,
                OpenLotteryMachineScreenS2CPacket.CODEC);
        PayloadTypeRegistry.playS2C().register(LotteryMachineResultS2CPacket.ID,
                LotteryMachineResultS2CPacket.CODEC);
        PayloadTypeRegistry.playC2S().register(WheelchairMoveC2SPacket.ID, WheelchairMoveC2SPacket.CODEC);
        PayloadTypeRegistry.playS2C().register(BroadcastMessageS2CPacket.ID, BroadcastMessageS2CPacket.CODEC);
        PayloadTypeRegistry.playS2C().register(CanMoveInTimeStopS2CPacket.ID, CanMoveInTimeStopS2CPacket.CODEC);
        PayloadTypeRegistry.playC2S().register(ScanAllTaskPointsPayload.ID, ScanAllTaskPointsPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(ScanAllTaskPointsPayload.ID, ScanAllTaskPointsPayload.CODEC);

        PayloadTypeRegistry.playS2C().register(OpenScreenPayload.ID, OpenScreenPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(LoanContractOpenS2CPacket.ID, LoanContractOpenS2CPacket.CODEC);
        PayloadTypeRegistry.playC2S().register(LoanContractSubmitC2SPacket.ID, LoanContractSubmitC2SPacket.CODEC);
        PayloadTypeRegistry.playS2C().register(InsuranceOpenS2CPacket.ID, InsuranceOpenS2CPacket.CODEC);
        PayloadTypeRegistry.playC2S().register(InsuranceSubmitC2SPacket.ID, InsuranceSubmitC2SPacket.CODEC);

        PayloadTypeRegistry.playS2C().register(ShowCustomNewspaperPacket.ID,
                ShowCustomNewspaperPacket.STREAM_CODEC);
        PayloadTypeRegistry.playC2S().register(EditNewspaperPacket.ID, EditNewspaperPacket.STREAM_CODEC);

        PayloadTypeRegistry.playC2S().register(PlayerResetS2CPacket.ID, PlayerResetS2CPacket.CODEC);
        PayloadTypeRegistry.playC2S().register(ChefCookC2SPacket.ID, ChefCookC2SPacket.CODEC);
        PayloadTypeRegistry.playC2S().register(MushroomCultivationC2SPacket.ID,
                MushroomCultivationC2SPacket.CODEC);
        PayloadTypeRegistry.playC2S().register(MushroomScholarSkillC2SPacket.ID,
                MushroomScholarSkillC2SPacket.CODEC);
        PayloadTypeRegistry.playS2C().register(PlayerResetS2CPacket.ID, PlayerResetS2CPacket.CODEC);

        PayloadTypeRegistry.playC2S().register(GamblerSelectRoleC2SPacket.ID, GamblerSelectRoleC2SPacket.CODEC);
        PayloadTypeRegistry.playS2C().register(GamblerSelectRoleC2SPacket.ID, GamblerSelectRoleC2SPacket.CODEC);

        PayloadTypeRegistry.playC2S().register(MorphC2SPacket.ID, MorphC2SPacket.CODEC);
        PayloadTypeRegistry.playC2S().register(MissionaryConvertC2SPacket.ID, MissionaryConvertC2SPacket.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(MissionaryConvertC2SPacket.ID,
                MissionaryConvertC2SPacket::handle);
        PayloadTypeRegistry.playC2S().register(SilencerC2SPacket.ID, SilencerC2SPacket.CODEC);
        PayloadTypeRegistry.playC2S().register(SilencerHelpC2SPacket.ID, SilencerHelpC2SPacket.CODEC);
        PayloadTypeRegistry.playS2C().register(OpenIntroPayload.ID, OpenIntroPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(NameTagSyncPayload.ID, NameTagSyncPayload.CODEC);

        PayloadTypeRegistry.playC2S().register(OpenIntroPayload.ID, OpenIntroPayload.CODEC);
        PayloadTypeRegistry.playC2S().register(AbilityC2SPacket.ID, AbilityC2SPacket.CODEC);
        PayloadTypeRegistry.playC2S().register(UnifiedSkillInputC2SPacket.ID, UnifiedSkillInputC2SPacket.CODEC);
        PayloadTypeRegistry.playC2S().register(UnifiedSkillSelectC2SPacket.ID,
                UnifiedSkillSelectC2SPacket.CODEC);
        PayloadTypeRegistry.playS2C().register(ToggleInsaneSkillC2SPacket.ID, ToggleInsaneSkillC2SPacket.CODEC);
        PayloadTypeRegistry.playC2S().register(SwapperC2SPacket.ID, SwapperC2SPacket.CODEC);
        PayloadTypeRegistry.playC2S().register(VultureEatC2SPacket.ID, VultureEatC2SPacket.CODEC);
        PayloadTypeRegistry.playC2S().register(TryThrowItemPacket.ID, TryThrowItemPacket.CODEC);
        PayloadTypeRegistry.playC2S().register(org.agmas.noellesroles.packet.WizardShieldC2SPacket.ID,
                org.agmas.noellesroles.packet.WizardShieldC2SPacket.CODEC);
        PayloadTypeRegistry.playC2S().register(WizardSwitchSpellC2SPacket.ID, WizardSwitchSpellC2SPacket.CODEC);
        PayloadTypeRegistry.playC2S().register(ManipulatorC2SPacket.ID, ManipulatorC2SPacket.CODEC);
        PayloadTypeRegistry.playC2S().register(WarlockDomainC2SPacket.ID, WarlockDomainC2SPacket.CODEC);
        PayloadTypeRegistry.playC2S().register(AmonSelectTargetC2SPacket.ID, AmonSelectTargetC2SPacket.CODEC);
        PayloadTypeRegistry.playC2S().register(ManipulatorControlInputC2SPacket.ID,
                ManipulatorControlInputC2SPacket.CODEC);
        PayloadTypeRegistry.playC2S().register(RemoteControlActionC2SPacket.ID,
                RemoteControlActionC2SPacket.CODEC);
        PayloadTypeRegistry.playS2C().register(RemoteControlHostSyncS2CPacket.ID,
                RemoteControlHostSyncS2CPacket.CODEC);
        // 金属怪钢卷形态：每 tick 上报移动键与朝向
        PayloadTypeRegistry.playC2S().register(
                org.agmas.noellesroles.packet.SteelCoilInputC2SPacket.ID,
                org.agmas.noellesroles.packet.SteelCoilInputC2SPacket.CODEC);
        // 童子军：空手右键紧贴的墙壁 → 开始攀爬；松手 → 结束攀爬
        PayloadTypeRegistry.playC2S().register(ScoutClimbC2SPacket.ID, ScoutClimbC2SPacket.CODEC);
        PayloadTypeRegistry.playC2S().register(ManipulatorAbilityC2SPacket.ID,
                ManipulatorAbilityC2SPacket.CODEC);
        PayloadTypeRegistry.playC2S().register(OpenLockGuiS2CPacket.ID, OpenLockGuiS2CPacket.CODEC);
        PayloadTypeRegistry.playS2C().register(OpenLockGuiS2CPacket.ID, OpenLockGuiS2CPacket.CODEC);
        PayloadTypeRegistry.playS2C().register(OpenKeyForgeGuiS2CPacket.ID, OpenKeyForgeGuiS2CPacket.CODEC);
        PayloadTypeRegistry.playS2C().register(OpenVendingMachinesScreenS2CPacket.ID,
                OpenVendingMachinesScreenS2CPacket.CODEC);
        PayloadTypeRegistry.playS2C().register(OpenSupplyCrateScreenS2CPacket.ID,
                OpenSupplyCrateScreenS2CPacket.CODEC);

        PayloadTypeRegistry.playS2C().register(ReasonerOpenScreenS2CPacket.ID,
                ReasonerOpenScreenS2CPacket.CODEC);
        PayloadTypeRegistry.playC2S().register(ReasonerSubmitC2SPacket.ID, ReasonerSubmitC2SPacket.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(ReasonerSubmitC2SPacket.ID,
                ReasonerSubmitC2SPacket::handle);

        // 独裁者：裁决之剑（死因+凶手）与独裁之书（猜职业）
        PayloadTypeRegistry.playC2S().register(DictatorJudgeC2SPacket.ID, DictatorJudgeC2SPacket.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(DictatorJudgeC2SPacket.ID, DictatorJudgeC2SPacket::handle);
        PayloadTypeRegistry.playC2S().register(DictatorGuessC2SPacket.ID, DictatorGuessC2SPacket.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(DictatorGuessC2SPacket.ID, DictatorGuessC2SPacket::handle);

        PayloadTypeRegistry.playS2C().register(DoomedSinnerFateRevealS2CPacket.ID,
                DoomedSinnerFateRevealS2CPacket.CODEC);

        PayloadTypeRegistry.playS2C().register(BloodConfigS2CPacket.ID, BloodConfigS2CPacket.CODEC);
        PayloadTypeRegistry.playC2S().register(BloodConfigS2CPacket.ID, BloodConfigS2CPacket.CODEC);
        PayloadTypeRegistry.playS2C().register(CreateClientSmokeAreaPacket.ID,
                CreateClientSmokeAreaPacket.CODEC);
        PayloadTypeRegistry.playS2C().register(CreateCreeperBombAreaPacket.ID,
                CreateCreeperBombAreaPacket.CODEC);
        PayloadTypeRegistry.playC2S().register(BanditRevolverShootPayload.ID,
                BanditRevolverShootPayload.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(BanditRevolverShootPayload.ID,
                new BanditRevolverShootPayload.Receiver());
        PayloadTypeRegistry.playC2S().register(SilencedRevolverShootPayload.ID,
                SilencedRevolverShootPayload.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(SilencedRevolverShootPayload.ID,
                new SilencedRevolverShootPayload.Receiver());

        // 注册消防斧攻击网络包
        PayloadTypeRegistry.playC2S().register(FireAxeStabPayload.ID,
                FireAxeStabPayload.CODEC);

        PayloadTypeRegistry.playC2S().register(InsaneKillerAbilityC2SPacket.ID,
                InsaneKillerAbilityC2SPacket.CODEC);
        PayloadTypeRegistry.playC2S().register(RecorderC2SPacket.TYPE, RecorderC2SPacket.CODEC);
        PayloadTypeRegistry.playC2S().register(MercenaryContractSignC2SPacket.TYPE,
                MercenaryContractSignC2SPacket.CODEC);
        PayloadTypeRegistry.playC2S().register(MonitorMarkC2SPacket.ID, MonitorMarkC2SPacket.CODEC);
        PayloadTypeRegistry.playC2S().register(WaterGhostUseSkillC2SPacket.TYPE,
                WaterGhostUseSkillC2SPacket.CODEC);

        // 葬仪模式切换网络包
        PayloadTypeRegistry.playC2S().register(MorticianToggleModeC2SPacket.TYPE,
                MorticianToggleModeC2SPacket.CODEC);

        // 葬仪造尸网络包
        PayloadTypeRegistry.playC2S().register(MorticianCreateBodyC2SPacket.TYPE,
                MorticianCreateBodyC2SPacket.CODEC);

        // 模仿者切换槽位网络包
        PayloadTypeRegistry.playC2S().register(ImitatorSwitchSlotC2SPacket.TYPE,
                ImitatorSwitchSlotC2SPacket.CODEC);

        // 派对狂网络包
        PayloadTypeRegistry.playC2S().register(PartyKillerC2SPacket.TYPE, PartyKillerC2SPacket.CODEC);

        // 注册短管霰弹枪装备音效网络包
        PayloadTypeRegistry.playC2S().register(ShortShotgunEquipPayload.ID, ShortShotgunEquipPayload.CODEC);

        // 注册零一五枪射击网络包
        PayloadTypeRegistry.playC2S().register(ZeroOneFiveShootPayload.ID, ZeroOneFiveShootPayload.CODEC);
        // 注册枪械射击轨迹网络包
        PayloadTypeRegistry.playS2C().register(GunTracerS2CPacket.ID,
                GunTracerS2CPacket.CODEC);
        PayloadTypeRegistry.playS2C().register(StalkerDashTrailS2CPacket.ID,
                StalkerDashTrailS2CPacket.CODEC);
        PayloadTypeRegistry.playS2C().register(StalkerPierceFxS2CPacket.ID,
                StalkerPierceFxS2CPacket.CODEC);

        // 注册鹈鹕网络包
        PayloadTypeRegistry.playC2S().register(PelicanEatC2SPacket.ID, PelicanEatC2SPacket.CODEC);
        PayloadTypeRegistry.playC2S().register(PelicanReleaseC2SPacket.ID, PelicanReleaseC2SPacket.CODEC);
        PayloadTypeRegistry.playS2C().register(PelicanStateS2CPacket.ID, PelicanStateS2CPacket.CODEC);
        PayloadTypeRegistry.playS2C().register(PelicanProgressS2CPacket.ID, PelicanProgressS2CPacket.CODEC);

        // 自定义内容同步（职业 / 修饰符 / 列车物品 / 方块共用一套握手 + 压缩下发协议）
        PayloadTypeRegistry.playS2C().register(
                io.wifi.starrailexpress.synccontent.ContentHandshakeS2CPayload.TYPE,
                io.wifi.starrailexpress.synccontent.ContentHandshakeS2CPayload.CODEC);
        PayloadTypeRegistry.playC2S().register(
                io.wifi.starrailexpress.synccontent.ContentRequestC2SPayload.TYPE,
                io.wifi.starrailexpress.synccontent.ContentRequestC2SPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(
                io.wifi.starrailexpress.synccontent.ContentDataS2CPayload.TYPE,
                io.wifi.starrailexpress.synccontent.ContentDataS2CPayload.CODEC);
        PayloadTypeRegistry.playC2S().register(
                io.wifi.starrailexpress.synccontent.ContentEditC2SPayload.TYPE,
                io.wifi.starrailexpress.synccontent.ContentEditC2SPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(
                io.wifi.starrailexpress.synccontent.ContentEditAckS2CPayload.TYPE,
                io.wifi.starrailexpress.synccontent.ContentEditAckS2CPayload.CODEC);
        PayloadTypeRegistry.playC2S().register(
                io.wifi.starrailexpress.synccontent.ContentDiffRequestC2SPayload.TYPE,
                io.wifi.starrailexpress.synccontent.ContentDiffRequestC2SPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(
                io.wifi.starrailexpress.synccontent.ContentDiffDataS2CPayload.TYPE,
                io.wifi.starrailexpress.synccontent.ContentDiffDataS2CPayload.CODEC);

        // 注册物品展示 ui网络包
        PayloadTypeRegistry.playS2C().register(DisplayItemS2CPacket.ID, DisplayItemS2CPacket.CODEC);

        // 注册赌徒 1% 奇迹特效包（客户端渲染）
        PayloadTypeRegistry.playS2C().register(GamblerMiracleS2CPacket.ID, GamblerMiracleS2CPacket.CODEC);

        // 注册愚者网络包
        PayloadTypeRegistry.playC2S().register(
                org.agmas.noellesroles.game.roles.innocence.fool.FoolPrayerC2SPacket.ID,
                org.agmas.noellesroles.game.roles.innocence.fool.FoolPrayerC2SPacket.CODEC);
        PayloadTypeRegistry.playC2S().register(
                org.agmas.noellesroles.game.roles.innocence.fool.FoolLeaveMeetingC2SPacket.ID,
                org.agmas.noellesroles.game.roles.innocence.fool.FoolLeaveMeetingC2SPacket.CODEC);
        PayloadTypeRegistry.playC2S().register(
                org.agmas.noellesroles.game.roles.innocence.fool.FoolTarotVoteC2SPacket.ID,
                org.agmas.noellesroles.game.roles.innocence.fool.FoolTarotVoteC2SPacket.CODEC);
        PayloadTypeRegistry.playC2S().register(
                org.agmas.noellesroles.game.roles.innocence.fool.FoolExecutionerGunShootC2SPacket.ID,
                org.agmas.noellesroles.game.roles.innocence.fool.FoolExecutionerGunShootC2SPacket.CODEC);
        PayloadTypeRegistry.playS2C().register(
                org.agmas.noellesroles.game.roles.innocence.fool.FoolOpenTarotVoteS2CPacket.ID,
                org.agmas.noellesroles.game.roles.innocence.fool.FoolOpenTarotVoteS2CPacket.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(
                org.agmas.noellesroles.game.roles.innocence.fool.FoolExecutionerGunShootC2SPacket.ID,
                new org.agmas.noellesroles.game.roles.innocence.fool.FoolExecutionerGunShootC2SPacket.Receiver());

        // 注册清除血液粒子网络包
        PayloadTypeRegistry.playS2C().register(ClearBloodParticlesS2CPacket.ID,
                ClearBloodParticlesS2CPacket.CODEC);

        // 注册启用任务透视网络包
        PayloadTypeRegistry.playS2C().register(EnableTaskHighlightPacket.ID, EnableTaskHighlightPacket.CODEC);

        // 注册嬉命人网络包
        PayloadTypeRegistry.playC2S().register(EmbalmerC2SPacket.ID, EmbalmerC2SPacket.CODEC);
        PayloadTypeRegistry.playS2C().register(EmbalmerSkinSwapS2CPacket.ID, EmbalmerSkinSwapS2CPacket.CODEC);
        PayloadTypeRegistry.playC2S().register(org.agmas.noellesroles.packet.EmbalmerVoiceSwapC2SPacket.ID,
                org.agmas.noellesroles.packet.EmbalmerVoiceSwapC2SPacket.CODEC);
        PayloadTypeRegistry.playS2C().register(org.agmas.noellesroles.packet.EmbalmerPaletteS2CPacket.ID,
                org.agmas.noellesroles.packet.EmbalmerPaletteS2CPacket.CODEC);

        // 注册窃皮者网络包
        PayloadTypeRegistry.playC2S().register(SkincrawlerC2SPacket.ID, SkincrawlerC2SPacket.CODEC);
        PayloadTypeRegistry.playS2C().register(SkincrawlerSkinS2CPacket.ID, SkincrawlerSkinS2CPacket.CODEC);

        // 注册反重力方块状态同步网络包（S2C，客户端接收器在 NoellesrolesClient）
        PayloadTypeRegistry.playS2C().register(GravityFlipS2CPacket.ID, GravityFlipS2CPacket.CODEC);

        // 注册阿蒙夺舍皮肤顶替网络包
        PayloadTypeRegistry.playS2C().register(org.agmas.noellesroles.packet.AmonSkinS2CPacket.ID,
                org.agmas.noellesroles.packet.AmonSkinS2CPacket.CODEC);

        // 注册阿蒙终幕状态网络包
        PayloadTypeRegistry.playS2C().register(org.agmas.noellesroles.packet.AmonFinaleS2CPacket.ID,
                org.agmas.noellesroles.packet.AmonFinaleS2CPacket.CODEC);

        // 注册统一时刻音乐网络包（客户端接收器在 MomentMusicClient）
        PayloadTypeRegistry.playS2C().register(org.agmas.noellesroles.packet.MomentMusicS2CPacket.ID,
                org.agmas.noellesroles.packet.MomentMusicS2CPacket.CODEC);

        // 注册物资箱网络包
        PayloadTypeRegistry.playC2S().register(SupplyCrateSaveConfigC2SPacket.ID,
                SupplyCrateSaveConfigC2SPacket.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(SupplyCrateSaveConfigC2SPacket.ID,
                SupplyCrateSaveConfigC2SPacket::handle);

        // 注册移动平台配置网络包
        PayloadTypeRegistry.playC2S().register(MovingPlatformConfigC2SPacket.TYPE,
                MovingPlatformConfigC2SPacket.STREAM_CODEC);
        ServerPlayNetworking.registerGlobalReceiver(MovingPlatformConfigC2SPacket.TYPE,
                MovingPlatformConfigC2SPacket::handle);
        PayloadTypeRegistry.playC2S().register(HurricaneDeviceConfigC2SPacket.TYPE,
                HurricaneDeviceConfigC2SPacket.STREAM_CODEC);
        ServerPlayNetworking.registerGlobalReceiver(HurricaneDeviceConfigC2SPacket.TYPE,
                HurricaneDeviceConfigC2SPacket::handle);
        PayloadTypeRegistry.playC2S().register(TrashCanConfigC2SPacket.TYPE,
                TrashCanConfigC2SPacket.STREAM_CODEC);
        ServerPlayNetworking.registerGlobalReceiver(TrashCanConfigC2SPacket.TYPE,
                TrashCanConfigC2SPacket::handle);
        // 激光轰击中心配置网络包
        PayloadTypeRegistry.playC2S().register(LaserStrikeCenterConfigC2SPacket.TYPE,
                LaserStrikeCenterConfigC2SPacket.STREAM_CODEC);
        ServerPlayNetworking.registerGlobalReceiver(LaserStrikeCenterConfigC2SPacket.TYPE,
                LaserStrikeCenterConfigC2SPacket::handle);

        // 注册反应堆小游戏完成网络包
        PayloadTypeRegistry.playC2S().register(ReactorMinigameCompleteC2SPacket.TYPE,
                ReactorMinigameCompleteC2SPacket.STREAM_CODEC);
        ServerPlayNetworking.registerGlobalReceiver(ReactorMinigameCompleteC2SPacket.TYPE,
                ReactorMinigameCompleteC2SPacket::handle);

        // 注册水阀小游戏完成网络包
        PayloadTypeRegistry.playC2S().register(WaterValveMinigameCompleteC2SPacket.TYPE,
                WaterValveMinigameCompleteC2SPacket.STREAM_CODEC);
        ServerPlayNetworking.registerGlobalReceiver(WaterValveMinigameCompleteC2SPacket.TYPE,
                WaterValveMinigameCompleteC2SPacket::handle);
        PayloadTypeRegistry.playC2S().register(DebrisPileMinigameCompleteC2SPacket.TYPE,
                DebrisPileMinigameCompleteC2SPacket.STREAM_CODEC);
        ServerPlayNetworking.registerGlobalReceiver(DebrisPileMinigameCompleteC2SPacket.TYPE,
                DebrisPileMinigameCompleteC2SPacket::handle);

        PayloadTypeRegistry.playS2C().register(ConductorDoorListS2CPacket.ID, ConductorDoorListS2CPacket.CODEC);
        PayloadTypeRegistry.playC2S().register(ConductorSelectDoorC2SPacket.ID, ConductorSelectDoorC2SPacket.CODEC);

        PayloadTypeRegistry.playS2C().register(
                org.agmas.noellesroles.packet.ReturnVigilanteRoomListS2CPacket.ID,
                org.agmas.noellesroles.packet.ReturnVigilanteRoomListS2CPacket.CODEC);
        PayloadTypeRegistry.playC2S().register(
                org.agmas.noellesroles.packet.ReturnVigilanteRebirthC2SPacket.ID,
                org.agmas.noellesroles.packet.ReturnVigilanteRebirthC2SPacket.CODEC);
        PayloadTypeRegistry.playS2C().register(
                org.agmas.noellesroles.packet.ReturnVigilantePlayerListS2CPacket.ID,
                org.agmas.noellesroles.packet.ReturnVigilantePlayerListS2CPacket.CODEC);
        PayloadTypeRegistry.playC2S().register(
                org.agmas.noellesroles.packet.ReturnVigilantePossessC2SPacket.ID,
                org.agmas.noellesroles.packet.ReturnVigilantePossessC2SPacket.CODEC);

        PayloadTypeRegistry.playS2C().register(MediumSeanceOpenS2CPacket.ID, MediumSeanceOpenS2CPacket.CODEC);
        PayloadTypeRegistry.playS2C().register(MediumSeanceCloseS2CPacket.ID, MediumSeanceCloseS2CPacket.CODEC);
        PayloadTypeRegistry.playC2S().register(MediumAnswerC2SPacket.ID, MediumAnswerC2SPacket.CODEC);

        // 信使邮件包
        PayloadTypeRegistry.playC2S().register(org.agmas.noellesroles.packet.CourierMailSendC2SPacket.TYPE,
                org.agmas.noellesroles.packet.CourierMailSendC2SPacket.STREAM_CODEC);
        ServerPlayNetworking.registerGlobalReceiver(org.agmas.noellesroles.packet.CourierMailSendC2SPacket.TYPE,
                org.agmas.noellesroles.packet.CourierMailSendC2SPacket::handle);
        PayloadTypeRegistry.playC2S().register(org.agmas.noellesroles.packet.CourierMailReceiveC2SPacket.TYPE,
                org.agmas.noellesroles.packet.CourierMailReceiveC2SPacket.STREAM_CODEC);
        ServerPlayNetworking.registerGlobalReceiver(
                org.agmas.noellesroles.packet.CourierMailReceiveC2SPacket.TYPE,
                org.agmas.noellesroles.packet.CourierMailReceiveC2SPacket::handle);
        PayloadTypeRegistry.playC2S().register(org.agmas.noellesroles.packet.CourierMailReplyC2SPacket.TYPE,
                org.agmas.noellesroles.packet.CourierMailReplyC2SPacket.STREAM_CODEC);
        ServerPlayNetworking.registerGlobalReceiver(
                org.agmas.noellesroles.packet.CourierMailReplyC2SPacket.TYPE,
                org.agmas.noellesroles.packet.CourierMailReplyC2SPacket::handle);

        PayloadTypeRegistry.playC2S().register(PriestChantC2SPacket.ID, PriestChantC2SPacket.CODEC);
        PayloadTypeRegistry.playS2C().register(PriestHeavenStateS2CPacket.ID, PriestHeavenStateS2CPacket.CODEC);

        // 注册地图状态栏同步网络包（S2C，客户端接收器在 NoellesrolesClient）
        PayloadTypeRegistry.playS2C().register(MapStatusBarSyncS2CPacket.ID, MapStatusBarSyncS2CPacket.CODEC);

        // 中控员：监控页面按技能键发射激光（C2S）
        PayloadTypeRegistry.playC2S().register(
                org.agmas.noellesroles.packet.CentralControlLaserC2SPacket.ID,
                org.agmas.noellesroles.packet.CentralControlLaserC2SPacket.CODEC);

        // 中控员：监控画面拖动鼠标时同步镜头方向（C2S，用于红外线扫描仪跟着视角照亮）
        PayloadTypeRegistry.playC2S().register(
                org.agmas.noellesroles.packet.CameraViewLookC2SPacket.ID,
                org.agmas.noellesroles.packet.CameraViewLookC2SPacket.CODEC);

        // 记者终端：观察关系 + 摄像头盔佩戴者的第一人称视角同步
        PayloadTypeRegistry.playC2S().register(
                org.agmas.noellesroles.packet.ReporterTerminalWatchC2SPacket.ID,
                org.agmas.noellesroles.packet.ReporterTerminalWatchC2SPacket.CODEC);
        PayloadTypeRegistry.playC2S().register(
                org.agmas.noellesroles.packet.CameraHelmetLookC2SPacket.ID,
                org.agmas.noellesroles.packet.CameraHelmetLookC2SPacket.CODEC);
        PayloadTypeRegistry.playS2C().register(
                org.agmas.noellesroles.packet.CameraHelmetLookS2CPacket.ID,
                org.agmas.noellesroles.packet.CameraHelmetLookS2CPacket.CODEC);
        PayloadTypeRegistry.playS2C().register(
                org.agmas.noellesroles.packet.CameraHelmetWatchedS2CPacket.ID,
                org.agmas.noellesroles.packet.CameraHelmetWatchedS2CPacket.CODEC);

        // 传递盒：非果果快递 / 文文新闻玩家的通用会话状态同步
        // （这类玩家没有 AyayayaRoleData，走不了 CCA 的 RoleData 同步）
        PayloadTypeRegistry.playS2C().register(PostmanDeliveryStateS2CPacket.ID,
                PostmanDeliveryStateS2CPacket.CODEC);

        // 举重器材小游戏：S2C 打开界面 & 躺姿同步 / C2S 完成与退出上报
        PayloadTypeRegistry.playS2C().register(OpenWeightliftingMinigameS2CPacket.ID,
                OpenWeightliftingMinigameS2CPacket.CODEC);
        PayloadTypeRegistry.playS2C().register(WeightliftingPoseS2CPacket.ID,
                WeightliftingPoseS2CPacket.CODEC);
        PayloadTypeRegistry.playC2S().register(WeightliftingCompleteC2SPacket.ID,
                WeightliftingCompleteC2SPacket.CODEC);
        PayloadTypeRegistry.playC2S().register(WeightliftingExitC2SPacket.ID,
                WeightliftingExitC2SPacket.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(WeightliftingCompleteC2SPacket.ID,
                (payload, context) -> context.server().execute(() ->
                        org.agmas.noellesroles.game.minigame.weightlifting.WeightliftingMinigameSessions
                                .handleComplete(context.player(), payload.benchPos())));
        ServerPlayNetworking.registerGlobalReceiver(WeightliftingExitC2SPacket.ID,
                (payload, context) -> context.server().execute(() ->
                        org.agmas.noellesroles.game.minigame.weightlifting.WeightliftingMinigameSessions
                                .handleExit(context.player(), payload.benchPos())));
        org.agmas.noellesroles.game.minigame.weightlifting.WeightliftingMinigameSessions.registerEvents();

        // 万圣节活动网络包：统一在此注册，功能类只保留接收器与业务逻辑。
        PayloadTypeRegistry.playS2C().register(
                org.agmas.noellesroles.game.halloween.HalloweenNetwork.Snapshot.ID,
                org.agmas.noellesroles.game.halloween.HalloweenNetwork.Snapshot.CODEC);
        PayloadTypeRegistry.playS2C().register(
                org.agmas.noellesroles.game.halloween.PumpkinHideoutS2CPayload.ID,
                org.agmas.noellesroles.game.halloween.PumpkinHideoutS2CPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(
                org.agmas.noellesroles.game.halloween.HalloweenSawS2CPayload.ID,
                org.agmas.noellesroles.game.halloween.HalloweenSawS2CPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(
                org.agmas.noellesroles.game.halloween.village.VillagePackets.Open.ID,
                org.agmas.noellesroles.game.halloween.village.VillagePackets.Open.CODEC);
        PayloadTypeRegistry.playS2C().register(
                org.agmas.noellesroles.game.halloween.village.VillagePackets.Night.ID,
                org.agmas.noellesroles.game.halloween.village.VillagePackets.Night.CODEC);
        PayloadTypeRegistry.playC2S().register(
                org.agmas.noellesroles.game.halloween.village.VillagePackets.Buy.ID,
                org.agmas.noellesroles.game.halloween.village.VillagePackets.Buy.CODEC);
        // 对立双刀：状态同步、战斗特效、AB 拼刀角力、阵营抉择界面
        PayloadTypeRegistry.playS2C().register(
                org.agmas.noellesroles.packet.RivalBladesSyncS2CPacket.ID,
                org.agmas.noellesroles.packet.RivalBladesSyncS2CPacket.CODEC);
        PayloadTypeRegistry.playS2C().register(
                org.agmas.noellesroles.packet.RivalBladeCombatFxS2CPacket.ID,
                org.agmas.noellesroles.packet.RivalBladeCombatFxS2CPacket.CODEC);
        // 对决演出与战斗反馈（开局注视运镜、命中/受击/振刀反馈、胜负定格与礼花胜利演出）
        PayloadTypeRegistry.playS2C().register(
                org.agmas.noellesroles.packet.RivalBladeFxS2CPacket.ID,
                org.agmas.noellesroles.packet.RivalBladeFxS2CPacket.CODEC);
        PayloadTypeRegistry.playS2C().register(
                org.agmas.noellesroles.packet.RivalBladeClashStateS2CPacket.ID,
                org.agmas.noellesroles.packet.RivalBladeClashStateS2CPacket.CODEC);
        PayloadTypeRegistry.playC2S().register(
                org.agmas.noellesroles.packet.RivalBladeClashInputC2SPacket.ID,
                org.agmas.noellesroles.packet.RivalBladeClashInputC2SPacket.CODEC);
        PayloadTypeRegistry.playC2S().register(
                org.agmas.noellesroles.packet.RivalBladeSwapC2SPacket.ID,
                org.agmas.noellesroles.packet.RivalBladeSwapC2SPacket.CODEC);
        PayloadTypeRegistry.playS2C().register(
                org.agmas.noellesroles.packet.RivalBladesOpenFactionS2CPacket.ID,
                org.agmas.noellesroles.packet.RivalBladesOpenFactionS2CPacket.CODEC);
        PayloadTypeRegistry.playS2C().register(
                org.agmas.noellesroles.packet.RivalBladesJiaoZhengGlowS2CPacket.ID,
                org.agmas.noellesroles.packet.RivalBladesJiaoZhengGlowS2CPacket.CODEC);
        PayloadTypeRegistry.playC2S().register(
                org.agmas.noellesroles.packet.RivalBladesChooseFactionC2SPacket.ID,
                org.agmas.noellesroles.packet.RivalBladesChooseFactionC2SPacket.CODEC);

        // 列车场景：发车 / 模型按需下发 / 配置界面 / 框选同步
        org.agmas.noellesroles.packet.TrainPackets.register();

        // 微型调查兵：立体机动挂索移动与脱索输入
        PayloadTypeRegistry.playC2S().register(OdmScoutInputC2SPacket.ID, OdmScoutInputC2SPacket.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(OdmScoutInputC2SPacket.ID,
                (payload, context) -> context.server().execute(() ->
                        org.agmas.noellesroles.role.vigilante.OdmScoutRole.handleInput(context.player(), payload)));

        // 张天使：融入电中（附身灯操作与状态广播）
        PayloadTypeRegistry.playC2S().register(ZhangAngelLampActionC2SPacket.ID, ZhangAngelLampActionC2SPacket.CODEC);
        PayloadTypeRegistry.playS2C().register(ZhangAngelLampStateS2CPacket.ID, ZhangAngelLampStateS2CPacket.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(ZhangAngelLampActionC2SPacket.ID,
                (payload, context) -> context.server().execute(() ->
                        org.agmas.noellesroles.role_data.neutral.ZhangAngelRoleData
                                .handleLampActionPacket(context.player(), payload.action())));

        PayloadTypeRegistry.playC2S().register(ChalkDrawC2SPacket.ID, ChalkDrawC2SPacket.CODEC);
        PayloadTypeRegistry.playS2C().register(ChalkMarkSyncS2CPacket.ID, ChalkMarkSyncS2CPacket.CODEC);
    }
}
