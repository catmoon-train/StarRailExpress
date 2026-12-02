package pro.fazeclan.river.stupid_express.modifier.split_personality;

import io.netty.buffer.Unpooled;
import net.minecraft.network.FriendlyByteBuf;
import org.agmas.noellesroles.packet.ManipulatorControlInputC2SPacket;
import org.agmas.noellesroles.packet.RemoteControlActionC2SPacket;
import org.agmas.noellesroles.packet.RemoteControlActionC2SPacket.Action;
import org.agmas.noellesroles.packet.RemoteControlHostSyncS2CPacket;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class SplitPersonalityControlStateTest {

    @Test
    void packetCodecsRoundTripAccurately() {
        ManipulatorControlInputC2SPacket inputPacket = new ManipulatorControlInputC2SPacket(
                ManipulatorControlInputC2SPacket.BIT_FORWARD
                        | ManipulatorControlInputC2SPacket.BIT_SPRINT
                        | ManipulatorControlInputC2SPacket.BIT_SNEAK
                        | ManipulatorControlInputC2SPacket.BIT_ATTACK,
                135.5f,
                -22.25f,
                4,
                false);
        FriendlyByteBuf buf1 = new FriendlyByteBuf(Unpooled.buffer());
        inputPacket.write(buf1);
        ManipulatorControlInputC2SPacket decodedInput = ManipulatorControlInputC2SPacket.read(buf1);
        assertEquals(inputPacket, decodedInput);

        ManipulatorControlInputC2SPacket legacyCtor = new ManipulatorControlInputC2SPacket(
                ManipulatorControlInputC2SPacket.BIT_JUMP, 0.0f, 0.0f, true);
        assertEquals(-1, legacyCtor.selectedSlot());
        assertTrue(legacyCtor.stop());

        RemoteControlActionC2SPacket actionPacket = new RemoteControlActionC2SPacket(
                Action.GUN_SHOOT, 42, -90.0f, 15.0f, 3);
        FriendlyByteBuf buf2 = new FriendlyByteBuf(Unpooled.buffer());
        actionPacket.write(buf2);
        RemoteControlActionC2SPacket decodedAction = RemoteControlActionC2SPacket.read(buf2);
        assertEquals(actionPacket, decodedAction);
        assertEquals(Action.GUN_SHOOT, decodedAction.action());

        RemoteControlHostSyncS2CPacket hostSyncPacket = new RemoteControlHostSyncS2CPacket(
                10.5, 64.0, -23.75, 0.12, -0.08, -0.21, 180.25f, 12.5f, true, false, 7);
        FriendlyByteBuf buf3 = new FriendlyByteBuf(Unpooled.buffer());
        hostSyncPacket.write(buf3);
        RemoteControlHostSyncS2CPacket decodedHostSync = RemoteControlHostSyncS2CPacket.read(buf3);
        assertEquals(hostSyncPacket, decodedHostSync);
    }

    @Test
    void splitPersonalityKeepsMainBodyPermanentAndUsesRemoteControlOnlyForSecond() throws Exception {
        String compSrc = Files.readString(Path.of(
                "src/main/java/pro/fazeclan/river/stupid_express/modifier/split_personality/cca/SplitPersonalityComponent.java"));
        // 切换控制权时只通过 InControlCCA 交接，不把第一人格切去 SPECTATOR
        int applyStart = compSrc.indexOf("private void applyControlOwnership");
        assertTrue(applyStart >= 0);
        String applyMethod = compSrc.substring(applyStart, compSrc.indexOf("\n    }", applyStart));
        assertTrue(applyMethod.contains("startSplitPersonalityControl"));
        assertTrue(applyMethod.contains("stopSplitPersonalityControl"));
        assertFalse(applyMethod.contains("mainPlayer.setGameMode(GameType.SPECTATOR)"));

        // 计时器只由第一人格推进，避免双方叠加
        assertTrue(compSrc.contains("if (isMainPersonality())"));

        String inControlSrc = Files.readString(Path.of(
                "src/main/java/org/agmas/noellesroles/game/roles/killer/manipulator/InControlCCA.java"));
        assertTrue(inControlSrc.contains("public enum ControlMode"));
        assertTrue(inControlSrc.contains("public boolean isHazardProtected()"));
        assertTrue(inControlSrc.contains("return isControlling && mode == ControlMode.MANIPULATOR;"));
        // 确保 SPLIT_PERSONALITY 分支不施加失明/黑屏/禁令，也不走 bounceBackIfControlled 免死
        assertTrue(inControlSrc.contains("if (cca == null || !cca.isHazardProtected())"));

        String deathEventsSrc = Files.readString(Path.of(
                "src/main/java/org/agmas/noellesroles/init/events/NRDeathEvents.java"));
        assertTrue(deathEventsSrc.contains("if (cca.isHazardProtected())"));
    }

    @Test
    void mixinConfigsWireServerPacketLockAndDropLegacyPlayerHideMixin() throws Exception {
        String nrMixins = Files.readString(Path.of("src/main/resources/noellesroles.mixins.json"));
        assertTrue(nrMixins.contains("roles.manipulator.ServerGamePacketListenerRemoteControlMixin"));
        assertTrue(nrMixins.contains("client.roles.manipulator.RemoteControlLerpMixin"));

        String seMixins = Files.readString(Path.of("src/main/resources/stupid_express.mixins.json"));
        assertFalse(seMixins.contains("SplitPersonalityPlayerHideMixin"));
        assertFalse(seMixins.contains("SplitPersonalityPositionSyncMixin"));
        assertFalse(seMixins.contains("SplitPersonalityInputBlockMixin"));
        assertTrue(seMixins.contains("client.modifier.split_personality.BanSpectatorGuiMove"));
        assertTrue(seMixins.contains("client.modifier.split_personality.KeyBindingMixin"));
    }

    @Test
    void splitPersonalitySpawnConfiguredToOnePerRoundAtTwoPercentChance() throws Exception {
        String seModifiers = Files.readString(Path.of(
                "src/main/java/pro/fazeclan/river/stupid_express/constants/SEModifiers.java"));
        assertTrue(seModifiers.contains(".setDefaultEnableChance(200)"));
        assertTrue(seModifiers.contains(".setDefaultMax(1)"));
        assertTrue(seModifiers.contains("SPLIT_PERSONALITY.setDefaultMax(1);"));

        String sreConfig = Files.readString(Path.of(
                "src/main/java/io/wifi/starrailexpress/SREConfig.java"));
        assertTrue(sreConfig.contains("public int splitPersonalityMax = 1;"));
    }
}
