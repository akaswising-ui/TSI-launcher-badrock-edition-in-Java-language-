package com.tsi.bedrock.sdk;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Small deterministic redstone circuit simulator. Components connect through
 * six-axis adjacency, update in a fixed tick order and expose machine state
 * for block entities such as doors, pistons, dispensers and harvesters.
 */
public final class RedstoneSystems {
    private RedstoneSystems() { }

    public enum Component {
        SOURCE, WIRE, REPEATER, COMPARATOR, OBSERVER, PISTON, STICKY_PISTON,
        DISPENSER, DROPPER, HOPPER, LAMP, DOOR, TARGET, CROP_HARVESTER, ELEVATOR
    }
    public enum ComparatorMode { COMPARE, SUBTRACT }

    public static final class Position {
        public final int x,y,z;
        public Position(int x,int y,int z) { this.x=x; this.y=y; this.z=z; }
        @Override public boolean equals(Object value) {
            if (!(value instanceof Position)) return false;
            Position other=(Position)value;
            return x==other.x && y==other.y && z==other.z;
        }
        @Override public int hashCode() { return ((x*31)+y)*31+z; }
    }

    private static final class Node {
        final Component type;
        int sourcePower;
        int outputPower;
        int sideInput;
        int repeaterDelay=2;
        int pendingDelay;
        int pulseTicks;
        int analogInput;
        int lastInput;
        int activations;
        int harvestedCrops;
        int elevatorSteps;
        ComparatorMode comparatorMode=ComparatorMode.COMPARE;
        boolean extended;
        boolean enabled=true;
        boolean lit;
        boolean open;

        Node(Component type) { this.type=type; }
    }

    public static final class Network {
        private final Map<Position,Node> nodes=new LinkedHashMap<>();
        private boolean dirty=true;

        public void place(int x,int y,int z,Component component) {
            if (component==null) throw new IllegalArgumentException("Redstone component is required.");
            Position position=new Position(x,y,z);
            if (nodes.containsKey(position)) throw new IllegalArgumentException("A component already exists at this position.");
            nodes.put(position,new Node(component));
            dirty=true;
        }

        public boolean remove(int x,int y,int z) {
            boolean removed=nodes.remove(new Position(x,y,z))!=null;
            dirty|=removed;
            return removed;
        }

        public boolean contains(int x,int y,int z) { return nodes.containsKey(new Position(x,y,z)); }

        public void setSourcePower(int x,int y,int z,int power) {
            Node node=require(x,y,z,Component.SOURCE);
            node.sourcePower=clamp(power,0,15);
            dirty=true;
        }

        public void setAnalogInput(int x,int y,int z,int signal) {
            Node node=require(x,y,z,Component.COMPARATOR);
            node.analogInput=clamp(signal,0,15);
            dirty=true;
        }

        public void setComparatorSideInput(int x,int y,int z,int signal) {
            Node node=require(x,y,z,Component.COMPARATOR);
            node.sideInput=clamp(signal,0,15);
            dirty=true;
        }

        public void setComparatorMode(int x,int y,int z,ComparatorMode mode) {
            if (mode==null) throw new IllegalArgumentException("Comparator mode is required.");
            require(x,y,z,Component.COMPARATOR).comparatorMode=mode;
            dirty=true;
        }

        public void setRepeaterDelay(int x,int y,int z,int delayRedstoneTicks) {
            if(delayRedstoneTicks<1||delayRedstoneTicks>4) {
                throw new IllegalArgumentException("Repeater delay must be 1 to 4 redstone ticks.");
            }
            require(x,y,z,Component.REPEATER).repeaterDelay=delayRedstoneTicks*2;
        }

        /** Notify observers that the neighboring block state changed. */
        public void notifyBlockChanged(int x,int y,int z) {
            for(Node node:adjacent(x,y,z)) if(node.type==Component.OBSERVER) {
                node.pulseTicks=2;
                dirty=true;
            }
        }

        /** A target emits a short pulse whose power is based on hit accuracy. */
        public void hitTarget(int x,int y,int z,int strength) {
            Node target=require(x,y,z,Component.TARGET);
            target.outputPower=clamp(strength,1,15);
            target.pulseTicks=4;
            dirty=true;
        }

        public void tick(int gameTicks) {
            if(gameTicks<=0) return;
            for(int tick=0;tick<gameTicks;tick++) tickOne();
        }

        private void tickOne() {
            if(dirty) recalculate();
            for(Map.Entry<Position,Node> entry:nodes.entrySet()) {
                Position position=entry.getKey();
                Node node=entry.getValue();
                int input=maxAdjacentOutput(position);
                switch(node.type) {
                    case REPEATER:
                        if(input>0 && node.lastInput==0) node.pendingDelay=node.repeaterDelay;
                        if(input==0) { node.pendingDelay=0; node.outputPower=0; }
                        else if(node.pendingDelay>0) node.pendingDelay--;
                        else node.outputPower=15;
                        break;
                    case COMPARATOR:
                        node.outputPower=node.comparatorMode==ComparatorMode.COMPARE
                                ? (node.analogInput>=node.sideInput?node.analogInput:0)
                                : Math.max(0,node.analogInput-node.sideInput);
                        break;
                    case OBSERVER:
                        if(node.pulseTicks>0) {
                            node.outputPower=15;
                            node.pulseTicks--;
                        } else node.outputPower=0;
                        break;
                    case TARGET:
                        if(node.pulseTicks>0) node.pulseTicks--;
                        else node.outputPower=0;
                        break;
                    case DISPENSER:
                    case DROPPER:
                        if(input>0 && node.lastInput==0) node.activations++;
                        break;
                    case HOPPER:
                        node.enabled=input==0;
                        break;
                    case PISTON:
                    case STICKY_PISTON:
                        node.extended=input>0;
                        break;
                    case LAMP:
                        node.lit=input>0;
                        break;
                    case DOOR:
                        node.open=input>0;
                        break;
                    case CROP_HARVESTER:
                        if(input>0 && node.lastInput==0) node.harvestedCrops++;
                        break;
                    case ELEVATOR:
                        if(input>0 && node.lastInput==0) node.elevatorSteps++;
                        break;
                    default: break;
                }
                node.lastInput=input;
            }
            dirty=true;
            recalculate();
        }

        private void recalculate() {
            for(Node node:nodes.values()) {
                if(node.type==Component.SOURCE) node.outputPower=node.sourcePower;
                else if(node.type==Component.WIRE) node.outputPower=0;
                else if(node.type==Component.TARGET||node.type==Component.OBSERVER
                        ||node.type==Component.REPEATER||node.type==Component.COMPARATOR) {
                    // Stateful components retain the output computed by their update rule.
                } else node.outputPower=0;
            }
            boolean changed=true;
            for(int pass=0;pass<15&&changed;pass++) {
                changed=false;
                for(Map.Entry<Position,Node> entry:nodes.entrySet()) {
                    Node node=entry.getValue();
                    if(node.type!=Component.WIRE) continue;
                    int power=Math.max(0,maxAdjacentOutput(entry.getKey())-1);
                    if(power>node.outputPower) { node.outputPower=power; changed=true; }
                }
            }
            dirty=false;
        }

        private int maxAdjacentOutput(Position p) {
            int best=0;
            for(Node node:adjacent(p.x,p.y,p.z)) best=Math.max(best,node.outputPower);
            return best;
        }

        private java.util.List<Node> adjacent(int x,int y,int z) {
            java.util.List<Node> result=new java.util.ArrayList<>(6);
            Position[] positions={new Position(x-1,y,z),new Position(x+1,y,z),
                    new Position(x,y-1,z),new Position(x,y+1,z),
                    new Position(x,y,z-1),new Position(x,y,z+1)};
            for(Position position:positions) {
                Node node=nodes.get(position);
                if(node!=null) result.add(node);
            }
            return result;
        }

        public int getPower(int x,int y,int z) {
            Node node=nodes.get(new Position(x,y,z));
            return node==null?0:node.outputPower;
        }
        public int getActivationCount(int x,int y,int z) {
            return requireNode(x,y,z).activations;
        }
        public int getHarvestPulseCount(int x,int y,int z) {
            return requireNode(x,y,z).harvestedCrops;
        }
        public int getElevatorStepCount(int x,int y,int z) {
            return requireNode(x,y,z).elevatorSteps;
        }
        public boolean isExtended(int x,int y,int z) { return requireNode(x,y,z).extended; }
        public boolean isLit(int x,int y,int z) { return requireNode(x,y,z).lit; }
        public boolean isOpen(int x,int y,int z) { return requireNode(x,y,z).open; }
        public boolean isHopperEnabled(int x,int y,int z) { return requireNode(x,y,z).enabled; }

        private Node require(int x,int y,int z,Component type) {
            Node node=requireNode(x,y,z);
            if(node.type!=type) throw new IllegalArgumentException("Expected "+type+" at component position.");
            return node;
        }
        private Node requireNode(int x,int y,int z) {
            Node node=nodes.get(new Position(x,y,z));
            if(node==null) throw new IllegalArgumentException("No redstone component at requested position.");
            return node;
        }
        public int size() { return nodes.size(); }
    }

    private static int clamp(int value,int minimum,int maximum) {
        return Math.max(minimum,Math.min(maximum,value));
    }
}
