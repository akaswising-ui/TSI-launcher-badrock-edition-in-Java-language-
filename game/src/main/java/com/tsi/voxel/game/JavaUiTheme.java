package com.tsi.voxel.game;

import com.badlogic.gdx.graphics.glutils.ShapeRenderer;

/**
 * Pixel-oriented Java-style desktop UI palette for TSI Voxel.
 *
 * This class is presentation-only: it draws panels and slots and has no access
 * to world, inventory, crafting, movement, or network state.
 */
public final class JavaUiTheme {
    private JavaUiTheme() { }

    /**
     * Draws a beveled grey panel. The legacy hint is only used to distinguish
     * selected controls from ordinary panels; it never changes game state.
     */
    public static void drawPanel(ShapeRenderer renderer,
                                 float x, float y, float width, float height,
                                 int legacyHint) {
        if (renderer == null || width <= 0f || height <= 0f) return;

        boolean selected = legacyHint == 0xFF9A8D48 || legacyHint == 0xFF526E42;
        renderer.setColor(0.02f, 0.02f, 0.02f, 0.78f);
        renderer.rect(x - 3f, y - 3f, width + 6f, height + 6f);

        renderer.setColor(0.16f, 0.16f, 0.16f, 1f);
        renderer.rect(x - 1f, y - 1f, width + 2f, height + 2f);

        renderer.setColor(0.34f, 0.34f, 0.34f, 1f);
        renderer.rect(x, y, width, height);

        if (selected) {
            renderer.setColor(0.56f, 0.66f, 0.76f, 1f);
        } else {
            renderer.setColor(0.76f, 0.76f, 0.76f, 1f);
        }
        renderer.rect(x + 2f, y + 2f, Math.max(0f, width - 4f), Math.max(0f, height - 4f));

        renderer.setColor(0.94f, 0.94f, 0.94f, 1f);
        renderer.rect(x + 2f, y + height - 4f, Math.max(0f, width - 4f), 2f);
        renderer.rect(x + 2f, y + 2f, 2f, Math.max(0f, height - 4f));

        renderer.setColor(0.38f, 0.38f, 0.38f, 1f);
        renderer.rect(x + 2f, y + 2f, Math.max(0f, width - 4f), 2f);
        renderer.rect(x + width - 4f, y + 2f, 2f, Math.max(0f, height - 4f));
    }

    /** Draws one classic square item slot with an optional selection highlight. */
    public static void drawSlot(ShapeRenderer renderer,
                                float x, float y, float size,
                                boolean selected) {
        if (renderer == null || size <= 0f) return;
        drawPanel(renderer, x, y, size, size,
                selected ? 0xFF9A8D48 : 0xFF26382D);

        renderer.setColor(0.22f, 0.22f, 0.22f, 0.58f);
        renderer.rect(x + 5f, y + 5f, Math.max(0f, size - 10f), Math.max(0f, size - 10f));
        renderer.setColor(0.82f, 0.82f, 0.82f, 0.82f);
        renderer.rect(x + 6f, y + size - 8f, Math.max(0f, size - 12f), 2f);
        renderer.rect(x + 6f, y + 6f, 2f, Math.max(0f, size - 12f));
    }

    /** Draws a short rectangular button using the same raised desktop bevel. */
    public static void drawButton(ShapeRenderer renderer,
                                  float x, float y, float width, float height,
                                  boolean selected) {
        drawPanel(renderer, x, y, width, height,
                selected ? 0xFF526E42 : 0xFF26382D);
    }
}
