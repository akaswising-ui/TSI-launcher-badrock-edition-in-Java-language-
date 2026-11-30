package com.tsi.bedrock.sdk;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.Set;

/** Bounded A* ground navigation with one-block steps and deterministic tie breaking. */
public final class MobPathfinder {
    public interface NavigationWorld {
        boolean isWalkable(int x,int y,int z);
    }

    public static final class Node {
        public final int x,y,z;
        public Node(int x,int y,int z) { this.x=x; this.y=y; this.z=z; }
        @Override public boolean equals(Object value) {
            if(!(value instanceof Node)) return false;
            Node other=(Node)value;
            return x==other.x && y==other.y && z==other.z;
        }
        @Override public int hashCode() { return (x*7340033)^(y*19349663)^(z*83492791); }
        @Override public String toString() { return x+","+y+","+z; }
    }

    private static final int[][] DIRECTIONS={{1,0},{-1,0},{0,1},{0,-1}};
    private MobPathfinder() { }

    public static List<Node> findPath(NavigationWorld world,Node start,Node goal,
                                      int maximumNodes,int searchRadius) {
        if(world==null || start==null || goal==null || maximumNodes<1
                || maximumNodes>100_000 || searchRadius<1 || searchRadius>256) {
            throw new IllegalArgumentException("Invalid pathfinding request.");
        }
        if(start.equals(goal)) return Collections.singletonList(start);
        Comparator<SearchNode> order=Comparator.comparingInt((SearchNode n)->n.f)
                .thenComparingInt(n->n.h).thenComparingInt(n->n.position.x)
                .thenComparingInt(n->n.position.z).thenComparingInt(n->n.position.y);
        PriorityQueue<SearchNode> open=new PriorityQueue<>(order);
        Map<Node,Integer> bestCost=new HashMap<>();
        Map<Node,Node> parent=new HashMap<>();
        Set<Node> closed=new HashSet<>();
        int startH=heuristic(start,goal);
        open.add(new SearchNode(start,0,startH));
        bestCost.put(start,0);
        int visited=0;

        while(!open.isEmpty() && visited<maximumNodes) {
            SearchNode current=open.poll();
            if(!closed.add(current.position)) continue;
            visited++;
            if(current.position.equals(goal)) return reconstruct(parent,goal);

            for(int[] direction:DIRECTIONS) {
                int nextX=current.position.x+direction[0];
                int nextZ=current.position.z+direction[1];
                Node next=findStandable(world,nextX,current.position.y,nextZ);
                if(next==null || Math.abs(next.x-start.x)>searchRadius
                        || Math.abs(next.z-start.z)>searchRadius || closed.contains(next)) continue;
                int stepCost=10+Math.abs(next.y-current.position.y)*4;
                int tentative=current.g+stepCost;
                Integer previous=bestCost.get(next);
                if(previous!=null && tentative>=previous) continue;
                bestCost.put(next,tentative);
                parent.put(next,current.position);
                int h=heuristic(next,goal);
                open.add(new SearchNode(next,tentative,h));
            }
        }
        return Collections.emptyList();
    }

    private static Node findStandable(NavigationWorld world,int x,int currentY,int z) {
        for(int delta=0;delta>=-1;delta--) {
            int y=currentY+delta;
            if(world.isWalkable(x,y,z) && !world.isWalkable(x,y+1,z)) {
                return new Node(x,y,z);
            }
        }
        int up=currentY+1;
        if(world.isWalkable(x,up,z) && !world.isWalkable(x,up+1,z)) {
            return new Node(x,up,z);
        }
        return null;
    }

    private static int heuristic(Node a,Node b) {
        return 10*(Math.abs(a.x-b.x)+Math.abs(a.z-b.z))+4*Math.abs(a.y-b.y);
    }

    private static List<Node> reconstruct(Map<Node,Node> parent,Node goal) {
        List<Node> result=new ArrayList<>();
        Node current=goal;
        result.add(current);
        while(parent.containsKey(current)) {
            current=parent.get(current);
            result.add(current);
        }
        Collections.reverse(result);
        return Collections.unmodifiableList(result);
    }

    private static final class SearchNode {
        final Node position;
        final int g,h,f;
        SearchNode(Node position,int g,int h) {
            this.position=position; this.g=g; this.h=h; this.f=g+h;
        }
    }
}
