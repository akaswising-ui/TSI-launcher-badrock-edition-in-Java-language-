package com.tsi.bedrock.sdk;

import org.junit.Test;
import java.util.List;
import static org.junit.Assert.*;

public class MobPathfinderTest {
    @Test public void findsFlatRouteToGoal() {
        List<MobPathfinder.Node> path=MobPathfinder.findPath(
                (x,y,z)->y==1,0,1,0,5,1,1024,12);
        assertFalse(path.isEmpty());
        MobPathfinder.Node last=path.get(path.size()-1);
        assertEquals(5,last.x);
        assertEquals(0,last.z);
        assertEquals(1,last.y);
    }
    @Test public void routesAroundAnObstacle() {
        List<MobPathfinder.Node> path=MobPathfinder.findPath(
                (x,y,z)->y==1 && !(x==2 && z==0),0,1,0,4,1,2048,12);
        assertFalse(path.isEmpty());
        boolean usedDetour=false;
        for(MobPathfinder.Node node:path) {
            assertFalse(node.x==2 && node.z==0);
            if(node.z!=0) usedDetour=true;
        }
        assertTrue(usedDetour);
    }
    @Test public void allowsOneBlockStepAndThreeBlockDrop() {
        List<MobPathfinder.Node> up=MobPathfinder.findPath(
                (x,y,z)->y==(x>=1?2:1),0,1,0,2,2,1,100,8);
        assertFalse(up.isEmpty());
        assertEquals(2,up.get(0).y);
        List<MobPathfinder.Node> down=MobPathfinder.findPath(
                (x,y,z)->y==(x>=1?-2:1),0,1,0,2,-2,1,100,8);
        assertFalse(down.isEmpty());
        assertEquals(-2,down.get(0).y);
    }
    @Test public void rejectsTargetOutsideBoundedRange() {
        assertTrue(MobPathfinder.findPath((x,y,z)->y==1,0,1,0,100,1,500,8).isEmpty());
    }
    @Test(expected=IllegalArgumentException.class)
    public void rejectsUnboundedSearchBudget() {
        MobPathfinder.findPath((x,y,z)->true,0,0,0,2,0,0,100000,10);
    }
}
