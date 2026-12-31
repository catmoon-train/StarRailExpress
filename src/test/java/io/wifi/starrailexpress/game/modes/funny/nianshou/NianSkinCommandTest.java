package io.wifi.starrailexpress.game.modes.funny.nianshou;

import com.mojang.brigadier.CommandDispatcher;
import io.wifi.starrailexpress.cca.SREGameWorldComponent.GameStatus;
import io.wifi.starrailexpress.content.entity.NianBeastEntity.Skin;
import net.minecraft.commands.CommandSource;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class NianSkinCommandTest {
    private static final UUID ROUND = UUID.fromString("00000001-cafe-42ab-a123-123456789abc");
    private static final CommandSource OPERATOR = new CommandSource() {
        @Override public void sendSystemMessage(Component message) {}
        @Override public boolean acceptsSuccess() { return false; }
        @Override public boolean acceptsFailure() { return false; }
        @Override public boolean shouldInformAdmins() { return false; }
    };
    private final CommandSourceStack source = new CommandSourceStack(OPERATOR, Vec3.ZERO, Vec2.ZERO,
            null, 2, "admin", Component.empty(), null, null);

    @Test
    void bothStackAndCurrentOperatorMustHaveLevelTwoAndBeTheSameSender() {
        assertTrue(NianSkinCommand.directOperator(source, OPERATOR, 2));
        assertTrue(NianSkinCommand.directOperator(source.withPermission(4), OPERATOR, 4));
        assertFalse(NianSkinCommand.directOperator(source.withPermission(1), OPERATOR, 4));
        assertFalse(NianSkinCommand.directOperator(source.withPermission(4), OPERATOR, 1));
        assertFalse(NianSkinCommand.directOperator(source.withSource(CommandSource.NULL), OPERATOR, 4));
    }

    @Test
    void stationIdFitsAndOnlyTheIssuedWindowCanBeSubmittedOnceForItsRound() {
        var state = new NianSkinState<CommandSource>();
        for (Skin skin : Skin.values()) {
            UUID window = state.open(OPERATOR, ROUND, 10);
            String id = NianSkinCommand.screenId(window, skin);
            assertEquals("nian_skin:" + window + ":" + (skin == Skin.CLASSIC ? "classic" : "backvoice"), id);
            assertTrue(id.length() <= 64);
            String token = id.split(":")[1];
            assertFalse(state.submit(OPERATOR, ROUND, ROUND.toString(), skin, 11));
            assertFalse(state.submit(OPERATOR, ROUND, "1-cafe-42ab-a123-123456789abc", skin, 11));
            assertFalse(state.submit(OPERATOR, ROUND, "not-a-uuid", skin, 11));
            assertFalse(state.submit(OPERATOR, ROUND, null, skin, 11));
            assertFalse(state.submit(OPERATOR, new UUID(0, 2), token, skin, 11));
            assertFalse(state.submit(OPERATOR, null, token, skin, 11));
            assertTrue(state.submit(OPERATOR, ROUND, token, skin, 11));
            assertFalse(state.submit(OPERATOR, ROUND, token, skin, 11));
            assertEquals(Skin.CLASSIC, state.pending());
        }
    }

    @Test
    void preselectionRequiresInactiveWorldOutsideMapLoading() {
        for (GameStatus status : GameStatus.values()) {
            assertEquals(status == GameStatus.INACTIVE, NianSkinCommand.canPreselect(status, false));
            assertFalse(NianSkinCommand.canPreselect(status, true));
        }
    }

    @Test
    void preselectionBelongsToOneWorldAndWindowsBelongToOneLoginAndRevision() {
        record Login(UUID profile) {}
        var admin = new Login(UUID.randomUUID());
        var other = new Login(UUID.randomUUID());
        var world = new NianSkinState<Login>();
        var another = new NianSkinState<Login>();
        String old = world.open(admin, null, 0).toString();
        String current = world.open(admin, null, 1).toString();
        String concurrent = world.open(other, null, 1).toString();
        assertFalse(world.submit(admin, null, old, Skin.BACKVOICE, 2));
        assertFalse(world.submit(other, null, current, Skin.BACKVOICE, 2));
        assertFalse(world.submit(new Login(admin.profile()), null, current, Skin.BACKVOICE, 2));
        assertFalse(another.submit(admin, null, current, Skin.BACKVOICE, 2));
        assertFalse(world.submit(admin, ROUND, current, Skin.BACKVOICE, 2));
        assertEquals(Skin.CLASSIC, world.pending());
        assertTrue(world.submit(admin, null, current, Skin.BACKVOICE, 2));
        assertFalse(world.submit(other, null, concurrent, Skin.CLASSIC, 3));
        assertEquals(Skin.BACKVOICE, world.pending());
        assertEquals(Skin.CLASSIC, another.pending());
    }

    @Test
    void oldWindowsExpireEvenAfterReturningToTheSameLobby() {
        var state = new NianSkinState<CommandSource>();
        String token = state.open(OPERATOR, null, 10).toString();
        assertFalse(state.submit(OPERATOR, null, token, Skin.BACKVOICE, 10 + NianSkinState.WINDOW_TICKS));
        token = state.open(OPERATOR, null, 3000).toString();
        state.close(OPERATOR);
        assertFalse(state.submit(OPERATOR, null, token, Skin.BACKVOICE, 3001));
        token = state.open(OPERATOR, null, 3002).toString();
        state.resetRound();
        assertFalse(state.submit(OPERATOR, null, token, Skin.BACKVOICE, 3003));
        assertEquals(Skin.CLASSIC, state.pending());
    }

    @Test
    void onlySuccessfulDeploymentConsumesThePresetAndLiveEditsNeverOverwriteIt() {
        var state = new NianSkinState<CommandSource>();
        String lobby = state.open(OPERATOR, null, 1).toString();
        assertTrue(state.submit(OPERATOR, null, lobby, Skin.BACKVOICE, 2));
        state.resetRound(); // 其他模式或地图加载取消
        assertEquals(Skin.BACKVOICE, state.prepare(ROUND));
        String live = state.open(OPERATOR, ROUND, 10).toString();
        assertTrue(state.submit(OPERATOR, ROUND, live, Skin.CLASSIC, 11));
        assertEquals(Skin.BACKVOICE, state.pending());
        state.resetRound(); // 安全期中止或部署失败
        UUID retry = UUID.randomUUID();
        assertEquals(Skin.BACKVOICE, state.prepare(retry));
        state.deployed(ROUND);
        assertEquals(Skin.BACKVOICE, state.pending());
        String crossing = state.open(OPERATOR, retry, 20).toString();
        state.deployed(retry);
        assertTrue(state.submit(OPERATOR, retry, crossing, Skin.BACKVOICE, 21));
        state.resetRound();
        assertEquals(Skin.CLASSIC, state.prepare(UUID.randomUUID()));
    }

    @Test
    void safetyEditsAffectOnlyFirstDisguiseAndFailedDeploymentKeepsTheLobbyChoice() {
        var state = new NianSkinState<CommandSource>();
        String lobby = state.open(OPERATOR, null, 0).toString();
        assertTrue(state.submit(OPERATOR, null, lobby, Skin.BACKVOICE, 1));
        state.prepare(ROUND);
        assertEquals(Skin.BACKVOICE, state.prepared(ROUND));
        assertNull(state.prepared(UUID.randomUUID()));
        String window = state.open(OPERATOR, ROUND, 2).toString();
        assertEquals(NianSkinState.Submission.APPLIED, state.submit(OPERATOR, ROUND, window, Skin.CLASSIC, 3,
                () -> fail("等待期间不应创建或修改伪装")));
        assertEquals(Skin.CLASSIC, state.prepared(ROUND));
        assertEquals(Skin.BACKVOICE, state.pending());
        state.resetRound();
        assertNull(state.prepared(ROUND));
        assertEquals(Skin.BACKVOICE, state.prepare(UUID.randomUUID()));
    }

    @Test
    void windowCrossingDeploymentAppliesLiveOnlyOnceAndCanRetryARejectedChange() {
        var state = new NianSkinState<CommandSource>();
        state.prepare(ROUND);
        String window = state.open(OPERATOR, ROUND, 0).toString();
        state.deployed(ROUND);
        assertNull(state.prepared(ROUND));
        assertEquals(NianSkinState.Submission.EXPIRED, state.submit(OPERATOR, UUID.randomUUID(), window,
                Skin.BACKVOICE, 1, () -> fail("不能跨局改外观")));
        assertEquals(NianSkinState.Submission.FAILED, state.submit(OPERATOR, ROUND, window, Skin.BACKVOICE, 2, () -> false));
        assertEquals(NianSkinState.Submission.APPLIED, state.submit(OPERATOR, ROUND, window, Skin.BACKVOICE, 3, () -> true));
        assertEquals(NianSkinState.Submission.EXPIRED, state.submit(OPERATOR, ROUND, window, Skin.CLASSIC, 4,
                () -> fail("同一窗口不能重复提交")));
        assertEquals(Skin.CLASSIC, state.pending());
    }

    @Test
    void registeredCommandRejectsLowPermissionsUnknownSkinsAndExtraTargets() {
        var dispatcher = new CommandDispatcher<CommandSourceStack>();
        NianSkinCommand.register(dispatcher);
        String select = "sre:nianskin select " + ROUND + " ";
        for (String command : List.of("sre:nianskin", select + "classic", select + "backvoice")) {
            assertTrue(parses(dispatcher, source, command), command);
            assertFalse(parses(dispatcher, source.withPermission(1), command), command);
        }
        for (String input : List.of("", "BACKVOICE", "Classic", "unknown", "backvoice @a", "classic " + ROUND)) {
            assertFalse(parses(dispatcher, source, select + input), input);
        }
    }

    private static boolean parses(CommandDispatcher<CommandSourceStack> dispatcher, CommandSourceStack source, String input) {
        var result = dispatcher.parse(input, source);
        return !result.getReader().canRead() && result.getContext().getCommand() != null;
    }
}
