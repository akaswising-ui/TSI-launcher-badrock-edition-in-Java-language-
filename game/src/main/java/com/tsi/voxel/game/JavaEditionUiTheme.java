package com.tsi.voxel.game;

import com.badlogic.gdx.graphics.Color;

/**
 * Java Edition-inspired UI palette for TSI Voxel.
 *
 * This controls presentation only. Gameplay, world simulation, persistence and
 * networking remain in the Bedrock-oriented engine/core layers.
 */
public final class JavaEditionUiTheme {
    private JavaEditionUiTheme() { }

    public static final int PANEL = 0xFFC6C6C6;
    public static final int BUTTON = 0xFF777777;
    public static final int BUTTON_PRIMARY = 0xFF8A8A8A;
    public static final int BUTTON_SELECTED = 0xFF555555;
    public static final int HUD_PANEL = 0xCC202020;
    public static final int SLOT = 0xFF777777;
    public static final int SLOT_SELECTED = 0xFFB0A06A;
    public static final int OFFHAND_SLOT = 0xFF666666;
    public static final int CONTROL = 0xFF777777;

    public static final Color BUTTON_TEXT = new Color(0xFF202020);
    public static final Color PANEL_TEXT = new Color(0xFF202020);
}
