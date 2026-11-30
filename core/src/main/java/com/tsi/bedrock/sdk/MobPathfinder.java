package com.tsi.bedrock.sdk;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.Set;

/** Bounded four-direction A* pathfinder with one-block step-up and three-block drops. */
public final class MobPathfinder {
    private MobPathfinder() { }

    public interface Terrain {
        boolean canStandAt(int x,int feetY,int z);
    }

    public static final class Node {
        public final int x;
        public final int y;
        public final int z;
        private final int cost;
        private final int estimate;
        private final Node parent;

        private Node(int x,int y,int z,int cost,int estimate,Node parent) {
            this.x=x; this.y=y; this.z=z;
            this.cost=cost; this.estimate=estimate; this.parent=parent;
        }
        private int score() { return cost+estimate; }
    }

    private static final class Key {
        final int x,y,z;
        Key(int x,int y,int z) { this.x=x; this.y=y; this.z=z; }
        @Override public boolean equals(Object other) {
            if(this==other) return true;
            if(!(other instanceof Key)) return false;
            Key value=(Key)other;
            return x==value.x && y==value.y && z==value.z;
        }
        @Override public int hashCode() {
            int result=x; result=31*result+y; return 31*result+z;
        }
    }

    /**
     * Returns the route excluding the start and including a reachable goal.
     * maxVisited and maxRange bound CPU work and spatial exploration.
     */
    public static List<Node> findPath(Terrain terrain,int startX,int startY,int startZ,
                                      int goalX,int goalY,int goalZ,int maxVisited,int maxRange) {
        if(terrain==null || maxVisited<1 || maxVisited>8192
                || maxRange<1 || maxRange>128) {
            throw new IllegalArgumentException("Pathfinding terrain or safety limits are invalid.");
        }
        if(Math.abs((long)goalX-startX)>maxRange || Math.abs((long)goalZ-startZ)>maxRange) {
            return Collections.emptyList();
        }
        if(startX==goalX && startZ==goalZ) return Collections.emptyList();

        PriorityQueue<Node> open=new PriorityQueue<>((a,b)->{
            int score=Integer.compare(a.score(),b.score());
            return score!=0?score:Integer.compare(a.estimate,b.estimate);
        });
        Map<Key,Integer> bestCosts=new HashMap<>();
        Set<Key> closed=new HashSet<>();
        Node start=new Node(startX,startY,startZ,0,heuristic(startX,startZ,goalX,goalZ),null);
        open.add(start);
        bestCosts.put(new Key(startX,startY,startZ),0);
        int[][] directions={{1,0},{-1,0},{0,1},{0,-1}};
        int visited=0;

        while(!open.isEmpty() && visited<maxVisited) {
            Node current=open.poll();
            Key currentKey=new Key(current.x,current.y,current.z);
            Integer known=bestCosts.get(currentKey);
            if(known==null || known.intValue()!=current.cost || !closed.add(currentKey)) continue;
            visited++;
            if(current.x==goalX && current.z==goalZ) return reconstruct(current);

            for(int[] direction:directions) {
                int nextX=current.x+direction[0], nextZ=current.z+direction[1];
                if(Math.abs((long)nextX-startX)>maxRange
                        || Math.abs((long)nextZ-startZ)>maxRange) continue;
                int nextY=findStandableY(terrain,nextX,current.y,nextZ);
                if(nextY==Integer.MIN_VALUE) continue;
                Key key=new Key(nextX,nextY,nextZ);
                if(closed.contains(key)) continue;
                int vertical=Math.abs(nextY-current.y);
                int nextCost=current.cost+10+vertical*6;
                Integer previous=bestCosts.get(key);
                if(previous!=null && previous<=nextCost) continue;
                bestCosts.put(key,nextCost);
                open.add(new Node(nextX,nextY,nextZ,nextCost,
                        heuristic(nextX,nextZ,goalX,goalZ),current));
            }
        }
        return Collections.emptyList();
    }

    private static int findStandableY(Terrain terrain,int x,int currentY,int z) {
        for(int rise=1;rise>=-3;rise--) {
            int feetY=currentY+rise;
            if(feetY<ChunkSystems.MIN_Y+1 || feetY>ChunkSystems.MAX_Y-1) continue;
            if(terrain.canStandAt(x,feetY,z)) return feetY;
        }
        return Integer.MIN_VALUE;
    }

    private static int heuristic(int x,int z,int goalX,int goalZ) {
        long distance=Math.abs((long)x-goalX)+Math.abs((long)z-goalZ);
        return distance>Integer.MAX_VALUE/10?Integer.MAX_VALUE/10:(int)distance*10;
    }

    private static List<Node> reconstruct(Node goal) {
        List<Node> route=new ArrayList<>();
        Node current=goal;
        while(current!=null && current.parent!=null) {
            route.add(current);
            current=current.parent;
        }
        Collections.reverse(route);
        return Collections.unmodifiableList(route);
    }
}
