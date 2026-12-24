package org.agmas.noellesroles.game.roles.shinjuku;

import io.netty.buffer.Unpooled;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.game.roles.shinjuku.ShinjukuNet.*;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class ShinjukuNetTest {
    @Test void preservesRoundIdentityChargeAndClashGeometry() {
        var b = new RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.EMPTY);
        try {
            var red = new Actor(123,true,true,3,14,9,80,209,-1,0,0,0,2,3,new int[]{1,2,10,20,300,0});
            var blue = new Actor(206,false,true,0,19,4,20,151,3,4,30,0,1,0,new int[6]);
            Vec3 center = new Vec3(203.5,289, -681.5), axis = new Vec3(.6, 0, -.8);
            State.CODEC.encode(b,new State(136,-26,2,0,180,39,.8,center,axis,15,34,red,blue));
            var key = new Input(136, ShinjukuNet.RELEASE,3);
            var fx = new Fx(14,123,center,center.add(axis),12);
            Input.CODEC.encode(b,key); Fx.CODEC.encode(b,fx);
            State copy=State.CODEC.decode(b);
            assertEquals(136,copy.round()); assertEquals(-26,copy.time());
            assertEquals(axis,copy.axis()); assertEquals(center,copy.center());
            assertEquals(.8,copy.share()); assertEquals(39,copy.pressure());
            assertEquals(-1,copy.red().held()); assertEquals(3,copy.blue().held());
            assertTrue(copy.blue().evolved()); assertEquals(30,copy.blue().need());
            assertArrayEquals(red.cooldowns(),copy.red().cooldowns());
            assertEquals(key,Input.CODEC.decode(b)); assertEquals(fx,Fx.CODEC.decode(b));
            assertEquals(0,b.readableBytes());
        } finally { b.release(); }
    }

    @Test void viewerReceivesFullHealthAndExactBodyMarkerWithoutByteTruncation() {
        var b = new RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.EMPTY);
        try {
            var red = new Actor(271,true,false,0,0,0,ShinjukuCombat.HEALTH,120,-1,0,0,0,2,0,new int[6]);
            var blue = new Actor(307,false,false,0,0,0,ShinjukuDuel.HEALTH,120,-1,0,0,0,2,0,new int[6]);
            UUID a = UUID.randomUUID(), c = UUID.randomUUID();
            var state = new State(413,0,0,0,0,0,.5,Vec3.ZERO,new Vec3(1,0,0),15,34,red,blue);
            var stop = new Fx(ShinjukuNet.STOP_WATCH, 413, Vec3.ZERO, Vec3.ZERO, 0);
            var guide = new Fx(ShinjukuNet.GUIDE, 3541, Vec3.ZERO, new Vec3(16.5,71.25,-214.5),45);
            View.CODEC.encode(b, new View(3, a, c, state));
            View.CODEC.encode(b, new View(1, a, c, state));
            Fx.CODEC.encode(b,guide);
            Fx.CODEC.encode(b,stop);
            View first = View.CODEC.decode(b), second = View.CODEC.decode(b);
            assertEquals(3, first.angle());
            assertEquals(1, second.angle());
            assertEquals(a, first.redPlayer());
            assertEquals(c, second.bluePlayer());
            State received = first.state();
            assertSame(received.red(), first.actor(a));
            assertSame(received.blue(), first.actor(c));
            assertNull(first.actor(UUID.randomUUID()));
            assertEquals(stop.actor(), received.round());
            assertEquals(270, received.red().hp());
            assertEquals(270, received.blue().hp());
            assertEquals(guide, Fx.CODEC.decode(b));
            assertEquals(stop, Fx.CODEC.decode(b));
            assertEquals(0, b.readableBytes());
        } finally { b.release(); }
    }

    @Test void reconnectKeepsTheActorButAnHeirReplacesTheOldIdentity() {
        UUID red = UUID.randomUUID(), blue = UUID.randomUUID(), heir = UUID.randomUUID();
        Actor redActor = new Actor(10,true,true,0,0,0,270,120,-1,0,0,0,2,0,new int[6]);
        Actor blueActor = new Actor(11,false,false,0,0,0,270,120,-1,0,0,0,2,0,new int[6]);
        Actor newBlue = new Actor(400,false,true,0,0,0,270,120,-1,0,0,0,2,0,new int[6]);
        var old = new View(1, red, blue, new State(1,0,0,0,0,0,.5,Vec3.ZERO,Vec3.ZERO,15,34,redActor,blueActor));
        var updated = new State(2,0,0,0,0,0,.5,Vec3.ZERO,Vec3.ZERO,15,34,redActor,newBlue);
        assertEquals(11, old.actor(blue).id());
        assertEquals(400, new View(2, red, blue, updated).actor(blue).id());
        var rematch = new View(0, red, heir, updated);
        assertNull(rematch.actor(blue));
        assertNull(rematch.state().actor(11));
        assertTrue(rematch.actor(heir).evolved());
        assertTrue(rematch.actor(red).sukuna());
    }
}
