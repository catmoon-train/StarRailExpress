package io.wifi.starrailexpress.game.modes.funny.nianshou;

import com.mojang.brigadier.CommandDispatcher;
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
    void stationIdFitsAndOnlyTheCurrentCanonicalRoundCanBeSubmitted() {
        for (Skin skin : Skin.values()) {
            String id = NianSkinCommand.screenId(ROUND, skin);
            assertEquals("nian_skin:" + ROUND + ":" + (skin == Skin.CLASSIC ? "classic" : "backvoice"), id);
            assertTrue(id.length() <= 64);
            String fromWindow = id.split(":")[1];
            assertTrue(NianSkinCommand.matchesRound(ROUND, fromWindow));
            assertFalse(NianSkinCommand.matchesRound(new UUID(0, 2), fromWindow));
        }
        assertFalse(NianSkinCommand.matchesRound(ROUND, "1-cafe-42ab-a123-123456789abc"));
        assertFalse(NianSkinCommand.matchesRound(ROUND, "not-a-uuid"));
        assertFalse(NianSkinCommand.matchesRound(ROUND, null));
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
