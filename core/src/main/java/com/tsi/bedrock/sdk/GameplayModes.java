package com.tsi.bedrock.sdk;

/** Rules and persistent death state for the five standard sandbox play styles. */
public final class GameplayModes {
    private GameplayModes() { }

    public enum Mode {
        SURVIVAL, CREATIVE, HARDCORE, ADVENTURE, SPECTATOR
    }

    public static final class Session {
        private Mode mode;
        private boolean hardcoreWorldLocked;

        public Session() { this(Mode.SURVIVAL, false); }
        public Session(Mode mode) { this(mode, false); }
        public Session(Mode mode, boolean hardcoreWorldLocked) {
            if (mode == null) throw new IllegalArgumentException("Game mode is required.");
            this.mode = mode;
            this.hardcoreWorldLocked = mode == Mode.HARDCORE && hardcoreWorldLocked;
        }

        public Mode getMode() { return mode; }
        public boolean isHardcoreWorldLocked() { return hardcoreWorldLocked; }
        public boolean canEnterWorld() { return !hardcoreWorldLocked; }
        public boolean isCreative() { return mode == Mode.CREATIVE; }
        public boolean isSpectator() { return mode == Mode.SPECTATOR; }
        public boolean canFly() { return isCreative() || isSpectator(); }
        public boolean isInvulnerable() { return isCreative() || isSpectator(); }
        public boolean usesHunger() {
            return mode == Mode.SURVIVAL || mode == Mode.HARDCORE || mode == Mode.ADVENTURE;
        }
        public boolean spawnsHostileMobs() {
            return mode == Mode.SURVIVAL || mode == Mode.HARDCORE || mode == Mode.ADVENTURE;
        }
        public boolean keepsInventoryOnDeath() { return isCreative() || isSpectator(); }
        public boolean allowsRespawn() {
            return mode != Mode.HARDCORE || !hardcoreWorldLocked;
        }
        public boolean consumesPlacedBlocks() { return !isCreative(); }

        public boolean canBreakBlock(boolean hasRequiredTool) {
            if (isSpectator()) return false;
            return mode != Mode.ADVENTURE || hasRequiredTool;
        }

        public boolean canPlaceBlock(boolean hasRequiredPermission) {
            if (isSpectator()) return false;
            return mode != Mode.ADVENTURE || hasRequiredPermission;
        }

        public boolean recordPlayerDeath() {
            if (mode == Mode.HARDCORE) {
                hardcoreWorldLocked = true;
                return false;
            }
            return true;
        }

        public void changeMode(Mode next) {
            if (next == null) throw new IllegalArgumentException("Game mode is required.");
            if (hardcoreWorldLocked) {
                throw new IllegalStateException("A locked hardcore world cannot be reopened or changed.");
            }
            mode = next;
        }

        public void restore(Mode savedMode, boolean savedHardcoreLock) {
            if (savedMode == null) throw new IllegalArgumentException("Saved game mode is missing.");
            mode = savedMode;
            hardcoreWorldLocked = savedMode == Mode.HARDCORE && savedHardcoreLock;
        }
    }
}
