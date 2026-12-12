package io.wifi.starrailexpress.content.vote.client;

import io.wifi.starrailexpress.client.gui.screen.gamemode.draft.SpecialDraftScreen;
import io.wifi.starrailexpress.network.packet.BanPickSyncS2CPacket;
import io.wifi.starrailexpress.network.packet.BlindAuctionSyncS2CPacket;
import io.wifi.starrailexpress.network.packet.PassThePackSyncS2CPacket;
import io.wifi.starrailexpress.network.packet.WhiteElephantSyncS2CPacket;
import net.minecraft.client.Minecraft;

public final class SpecialDraftClientCache {

    public enum DraftType {
        NONE,
        BAN_PICK,
        PASS_THE_PACK,
        WHITE_ELEPHANT,
        BLIND_AUCTION
    }

    private static BanPickSyncS2CPacket banPick;
    private static PassThePackSyncS2CPacket passThePack;
    private static WhiteElephantSyncS2CPacket whiteElephant;
    private static BlindAuctionSyncS2CPacket blindAuction;

    private SpecialDraftClientCache() {
    }

    public static void updateBanPick(BanPickSyncS2CPacket packet) {
        banPick = packet.active() ? packet : null;
    }

    public static void updatePassThePack(PassThePackSyncS2CPacket packet) {
        passThePack = packet.active() ? packet : null;
    }

    public static void updateWhiteElephant(WhiteElephantSyncS2CPacket packet) {
        whiteElephant = packet.active() ? packet : null;
    }

    public static void updateBlindAuction(BlindAuctionSyncS2CPacket packet) {
        blindAuction = packet.active() ? packet : null;
    }

    public static BanPickSyncS2CPacket getBanPick() {
        return banPick;
    }

    public static PassThePackSyncS2CPacket getPassThePack() {
        return passThePack;
    }

    public static WhiteElephantSyncS2CPacket getWhiteElephant() {
        return whiteElephant;
    }

    public static BlindAuctionSyncS2CPacket getBlindAuction() {
        return blindAuction;
    }

    public static DraftType activeType() {
        if (banPick != null && banPick.active())
            return DraftType.BAN_PICK;
        if (passThePack != null && passThePack.active())
            return DraftType.PASS_THE_PACK;
        if (whiteElephant != null && whiteElephant.active())
            return DraftType.WHITE_ELEPHANT;
        if (blindAuction != null && blindAuction.active())
            return DraftType.BLIND_AUCTION;
        return DraftType.NONE;
    }

    public static boolean isActive() {
        return activeType() != DraftType.NONE;
    }

    public static void tickTimers() {
        if (banPick != null && banPick.remainingTicks() > 0) {
            banPick = new BanPickSyncS2CPacket(
                    banPick.active(), banPick.remainingTicks() - 1, banPick.totalTimeLimit(),
                    banPick.candidateRoleIds(), banPick.voteCounts(), banPick.myBanRoleId(),
                    banPick.votedPlayerCount(), banPick.totalPlayerCount(),
                    banPick.resultShown(), banPick.bannedRoleIds());
        }
        if (passThePack != null && passThePack.remainingTicks() > 0) {
            passThePack = new PassThePackSyncS2CPacket(
                    passThePack.active(), passThePack.stepIndex(), passThePack.totalSteps(),
                    passThePack.remainingTicks() - 1, passThePack.timeLimit(),
                    passThePack.currentPackRoleIds(), passThePack.myLockedRoleId(),
                    passThePack.completedCount(), passThePack.totalPlayerCount(),
                    passThePack.groupMemberNames());
        }
        if (whiteElephant != null && whiteElephant.remainingTicks() > 0) {
            whiteElephant = new WhiteElephantSyncS2CPacket(
                    whiteElephant.active(), whiteElephant.remainingTicks() - 1, whiteElephant.turnTimeLimit(),
                    whiteElephant.activePlayerUuid(), whiteElephant.activePlayerName(),
                    whiteElephant.forbiddenSlot(), whiteElephant.maxSteals(),
                    whiteElephant.slots(), whiteElephant.turnQueueNames());
        }
        if (blindAuction != null && blindAuction.remainingTicks() > 0) {
            blindAuction = new BlindAuctionSyncS2CPacket(
                    blindAuction.active(), blindAuction.resultShown(), blindAuction.batchIndex(),
                    blindAuction.totalBatches(), blindAuction.remainingTicks() - 1, blindAuction.timeLimit(),
                    blindAuction.myChips(), blindAuction.mySelectedLot(), blindAuction.myBidAmount(),
                    blindAuction.currentLots(), blindAuction.wonRoles());
        }
    }

    public static void clear() {
        banPick = null;
        passThePack = null;
        whiteElephant = null;
        blindAuction = null;
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen instanceof SpecialDraftScreen) {
            mc.setScreen(null);
        }
    }
}
