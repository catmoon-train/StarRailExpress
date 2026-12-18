package org.agmas.noellesroles.game.modes.breach;

import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.game.modes.breach.client.BreachAimInput;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class BreachHandlingTest {
    @Test void defuseAndCheckpointUseTheSameRate() {
        assertEquals(140, BreachNet.DEFUSE_TICKS*1.25);
        assertEquals(56, BreachNet.DEFUSE_CHECKPOINT);
        assertEquals(80, BreachNet.PLANT_TICKS);
    }

    @Test void quickClickDuringDrawSurvivesUntilReady() {
        var aim = new BreachAimInput();
        aim.click();
        assertFalse(aim.update(1,true,false,true));
        assertTrue(aim.update(1,true,false,false));
        aim.click();
        assertFalse(aim.update(1,true,true,false));
        aim.click();
        assertFalse(aim.update(1,true,true,false));
        assertFalse(aim.update(1,true,false,false));
        assertTrue(aim.update(1,true,true,false));
        assertFalse(aim.update(2,true,true,false));
        aim.reset();
        assertFalse(aim.update(2,true,false,false));
    }

    @Test void holdModeDoesNotLatchOrLoseHeldKeyDuringDraw() {
        var aim = new BreachAimInput();
        assertFalse(aim.update(0,false,true,true));
        assertTrue(aim.update(0,false,true,false));
        assertFalse(aim.update(0,false,false,false));
    }

    private static HitRig rig(double x, double z) {
        return new HitRig(null,new Vec3(x,0,z),0,.42,1.26);
    }

    @Test void nearContactAtEyeHeightDoesNotSlipBetweenModelAndCollisionBox() {
        Vec3 start = new Vec3(0,1.134,0);
        Vec3 end = start.add(0,0,8);
        var graze = rig(.16,.45).nearer(start,end,null);
        assertNotNull(graze);
        assertEquals(Arsenal.Bone.CHEST,graze.bone());
        assertEquals(Arsenal.Bone.HEAD,rig(0,.45).nearer(start,end,null).bone());
        assertNull(rig(.16,5).nearer(start,end,null));
        assertNull(rig(.16,.45).nearer(start,start.add(0,0,.15),null));
        assertNull(rig(.16,-.45).nearer(start,end,null));
        assertNull(rig(.28,.45).nearer(start,end,null));
    }

    @Test void lateralRewindUsesOneBoundedPoseAndNeverExtendsPastCover() {
        var history = new HitRig.History();
        for (int i=0;i<5;i++) history.record(rig(.27*i, 20));
        HitRig current = rig(1.08,20);
        HitRig pose = history.sample(current, 50);
        Vec3 eye = new Vec3(.54,1.08,0);
        assertEquals(Arsenal.Bone.HEAD, pose.nearer(eye,eye.add(0,0,30),null).bone());
        assertNull(pose.nearer(eye,eye.add(0,0,18),null));
        assertNull(pose.nearer(eye.add(.54,0,0),eye.add(.54,0,30),null));
        assertEquals(.27, history.sample(current,900).base().x,1e-6);
        assertEquals(.675,history.sample(current,25).base().x,1e-6);
        var teleported = rig(25,20);
        assertSame(teleported,history.sample(teleported,50));
        history.record(teleported);
        assertEquals(25,history.sample(teleported,50).base().x);
        history.reset();
        assertSame(current,history.sample(current,50));
    }

    @Test void nearestContactWinsWithoutTurningBodyIntoHeadshot() {
        Vec3 start = new Vec3(0,.75,0), end = start.add(0,0,12);
        var far = rig(0,4).nearer(start,end,null);
        var hit = rig(0,.42).nearer(start,end,far);
        assertNotNull(hit);
        assertEquals(Arsenal.Bone.CHEST,hit.bone());
        assertTrue(hit.distance()<.42);
        assertSame(hit,rig(0,3).nearer(start,end,hit));
        assertEquals(0,rig(0,0).nearer(start,end,null).distance());
    }
}
