package io.wifi.starrailexpress.train;

import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

class TrainPlannerTest {
    @Test void sleepingRoomsDoNotSupplyPublicTasks() {
        assertEquals(264,TrainPlanner.coverage(List.of(1,2,3,4,5,6,7,8,9),true));
        assertEquals(247,TrainPlanner.coverage(List.of(1,2,3,5,6,7,8,9,1145),false));
        assertEquals(0,TrainPlanner.coverage(List.of(7,10,11,14,19,24,1145),false));
    }
    @Test void followsConnectorsAndCountsOnlyMiddleCars() {
        var library = List.of(new TrainPlanner.Option<>("head",0,264,0,1),
                new TrainPlanner.Option<>("closed",1,247,2,0),new TrainPlanner.Option<>("car",1,7,1,1),
                new TrainPlanner.Option<>("tail",2,240,1,1));
        var counts = new HashSet<Integer>();
        for (int i=0;i<1000;i++) {
            var plan = TrainPlanner.choose(library,5,new Random(i));
            assertEquals("head",plan.getFirst());
            assertEquals(Collections.nCopies(5,"car"),plan.subList(1,6));
            assertTrue(plan.subList(6,plan.size()).stream().allMatch("tail"::equals));
            counts.add(plan.size()-6);
        }
        assertEquals(Set.of(1,2,3),counts);
        assertThrows(IllegalArgumentException.class,()->TrainPlanner.choose(library,4,new Random()));
        assertThrows(IllegalStateException.class,()->TrainPlanner.choose(library.subList(0,3),5,new Random()));
    }
}
