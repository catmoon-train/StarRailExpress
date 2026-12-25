package org.agmas.noellesroles.game.motion;

import io.netty.buffer.Unpooled;
import net.minecraft.network.FriendlyByteBuf;
import org.agmas.noellesroles.game.modes.biohazard.BioStrain;
import org.agmas.noellesroles.game.modes.biohazard.role.BioHumanSkill;
import org.junit.jupiter.api.Test;

import java.util.Locale;

import static org.junit.jupiter.api.Assertions.*;

class SkillGesturesTest {
    @Test void skillAndBorrowedVersionsUseTheSameBodyAction() {
        assertSame(Gesture.SHOUT, SkillGestures.skill("noisemaker_ability", false, false));
        assertSame(Gesture.SHOUT, SkillGestures.legacy("noisemaker"));
        assertSame(Gesture.FLYING_KICK, SkillGestures.skill("jade_general_kick", false, false));
        assertSame(Gesture.FRONT_KICK, SkillGestures.skill("leon_kick", false, true));
        for (var skill : BioHumanSkill.values()) {
            String key = skill.name().toLowerCase(Locale.ROOT);
            assertNotNull(SkillGestures.legacy(key),key);
            for (String prefix : new String[]{"bio_human_identity_", "bio_ghost_hunter_identity_"}) {
                assertSame(SkillGestures.legacy(key), SkillGestures.skill(prefix + key, false, false));
            }
        }
        for (var strain : BioStrain.values()) assertNotNull(SkillGestures.skill("bio_strain_" + strain.name().toLowerCase(Locale.ROOT),false,false));
    }

    @Test void switchesMenusAndAlreadyAnimatedActionsNeverGetACastOverlay() {
        for (String key : new String[]{"him_void_blink", "priest_open_chant", "mushroom_scholar_cultivate",
                "rival_blades_choose_faction", "imitator_ability", "bee_channel", "scout_pose_prone"}) {
            assertNull(SkillGestures.skill(key, false, true), key);
        }
        assertNull(SkillGestures.skill("custom_mode", true, false));
        assertEquals(Gesture.MARK, SkillGestures.skill("custom_cast", false, true));
        assertEquals(Gesture.PULSE, SkillGestures.skill("custom_cast", false, false));
    }

    @Test void oneCompactEventPerActorAndUnknownGesturesAreIgnored() {
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        try {
            for (Gesture g : Gesture.values()) {
                var packet = new SkillMotion(12345,g.ordinal());
                SkillMotion.CODEC.encode(buf,packet);
                assertEquals(3,buf.readableBytes());
                assertEquals(packet,SkillMotion.CODEC.decode(buf));
                assertSame(g,Gesture.decode(packet.gesture()));
            }
            assertNull(Gesture.decode(255));
            assertNull(Gesture.decode(-1));
        } finally { buf.release(); }
    }
}
