package org.agmas.noellesroles.game.modes.biohazard;

import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import org.agmas.noellesroles.game.modes.biohazard.network.BiohazardPayloads.BioStateSyncS2CPayload;
import org.agmas.noellesroles.game.modes.biohazard.network.BiohazardPayloads.HumanContact;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class BiohazardContactTest {
    @Test
    void syncCivilianHeroAndClear() {
        var buf = new FriendlyByteBuf(Unpooled.buffer());
        try {
            for (HumanContact contact : new HumanContact[]{new HumanContact(301, new BlockPos(-180, 65, 90), false),
                    new HumanContact(12, new BlockPos(120, -30, -128), true), null}) {
                var state = new BioStateSyncS2CPayload(true, (byte) 3, 1, 1, 3, 0, 0, 0, new byte[]{2, 3},
                        (byte) 0, 0, false, 0, false, 100, (byte) 0, 3, (byte) 1, false, 0, 50, 0, (byte) -1, contact);
                BioStateSyncS2CPayload.CODEC.encode(buf, state);
                var decoded = BioStateSyncS2CPayload.CODEC.decode(buf);
                assertEquals(contact, decoded.nearestHuman());
                assertEquals(state.humanSkillId(), decoded.humanSkillId());
                assertEquals(0, buf.readableBytes());
            }
        } finally {
            buf.release();
        }
    }
}
