package com.tsi.voxel.game;

import com.badlogic.gdx.graphics.glutils.ShapeRenderer;

/**
 * Original TSI Voxel desktop-style GUI palette.
 *
 * The renderer deliberately uses original colours and geometry rather than
 * Minecraft textures, fonts, logos, or other proprietary assets.
 */
public final class JavaUiTheme {
    private JavaUiTheme() { }

    /** Draws the light-grey inset background used by inventory and menu windows. */
    public static void drawWindow(ShapeRenderer shapes,
                                  float x, float y, float width, float height) {
        if (shapes == null || width <= 0f || height <= 0f) return;

        shapes.setColor(0.015f, 0.015f, 0.015f, 0.58f);
        shapes.rect(x - 5f, y - 5f, width + 10f, height + 10f);

        shapes.setColor(0.18f, 0.18f, 0.18f, 1f);
        shapes.rect(x, y, width, height);

        shapes.setColor(0.78f, 0.78f, 0.78f, 1f);
        shapes.rect(x + 2f, y + 2f, width - 4f, height - 4f);

        shapes.setColor(0.91f, 0.91f, 0.91f, 1f);
        shapes.rect(x + 3f, y + height - 5f, width - 6f, 2f);
        shapes.rect(x + 3f, y + 3f, 2f, height - 6f);

        shapes.setColor(0.42f, 0.42f, 0.42f, 1f);
        shapes.rect(x + 3f, y + 3f, width - 6f, 2f);
        shapes.rect(x + width - 5f, y + 3f, 2f, height - 6f);
    }

    /** Compatibility panel; selected controls use a cooler inset fill. */
    public static void drawPanel(ShapeRenderer shapes,
                                 float x, float y, float width, float height,
                                 int styleHint) {
        drawWindow(shapes, x, y, width, height);
        if (styleHint == 0xFF9A8D48 || styleHint == 0xFF526E42) {
            shapes.setColor(0.64f, 0.70f, 0.78f, 0.42f);
            shapes.rect(x + 4f, y + 4f, Math.max(0f, width - 8f), Math.max(0f, height - 8f));
        }
    }

    /** Draws a raised or pressed grey button with the classic two-pixel bevel. */
    public static void drawButton(ShapeRenderer shapes,
                                  float x, float y, float width, float height,
                                  boolean pressed) {
        if (shapes == null || width <= 0f || height <= 0f) return;

        shapes.setColor(0.10f, 0.10f, 0.10f, 0.72f);
        shapes.rect(x - 2f, y - 2f, width + 4f, height + 4f);

        shapes.setColor(0.31f, 0.31f, 0.31f, 1f);
        shapes.rect(x, y, width, height);

        shapes.setColor(pressed ? 0.62f : 0.78f,
                pressed ? 0.66f : 0.78f,
                pressed ? 0.72f : 0.78f, 1f);
        shapes.rect(x + 2f, y + 2f, width - 4f, height - 4f);

        if (!pressed) {
            shapes.setColor(0.94f, 0.94f, 0.94f, 1f);
            shapes.rect(x + 2f, y + height - 4f, width - 4f, 2f);
            shapes.rect(x + 2f, y + 2f, 2f, height - 4f);

            shapes.setColor(0.36f, 0.36f, 0.36f, 1f);
            shapes.rect(x + 2f, y + 2f, width - 4f, 2f);
            shapes.rect(x + width - 4f, y + 2f, 2f, height - 4f);
        } else {
            shapes.setColor(0.32f, 0.32f, 0.32f, 1f);
            shapes.rect(x + 2f, y + height - 4f, width - 4f, 2f);
            shapes.rect(x + 2f, y + 2f, 2f, height - 4f);
        }
    }

    /** Draws a recessed inventory slot, with a blue-grey selection outline. */
    public static void drawSlot(ShapeRenderer shapes,
                                float x, float y, float size,
                                boolean selected) {
        if (shapes == null || size <= 0f) return;

        shapes.setColor(selected ? 0.78f : 0.28f,
                selected ? 0.84f : 0.28f,
                selected ? 0.92f : 0.28f, 1f);
        shapes.rect(x, y, size, size);

        shapes.setColor(0.13f, 0.13f, 0.13f, 1f);
        shapes.rect(x + 2f, y + 2f, size - 4f, size - 4f);

        shapes.setColor(0.37f, 0.37f, 0.37f, 1f);
        shapes.rect(x + 4f, y + 4f, size - 8f, size - 8f);

        shapes.setColor(0.45f, 0.45f, 0.45f, 1f);
        shapes.rect(x + 5f, y + 5f, size - 10f, size - 10f);

        if (selected) {
            shapes.setColor(0.90f, 0.94f, 1f, 1f);
            shapes.rect(x, y + size - 2f, size, 2f);
            shapes.rect(x, y, 2f, size);
            shapes.rect(x + size - 2f, y, 2f, size);
            shapes.rect(x, y, size, 2f);
        }
    }

    /** Draws a category tab using the same button geometry as the main menu. */
    public static void drawTab(ShapeRenderer shapes,
                               float x, float y, float width, float height,
                               boolean selected) {
        drawButton(shapes, x, y, width, height, selected);
        if (selected) {
            shapes.setColor(0.22f, 0.35f, 0.50f, 0.22f);
            shapes.rect(x + 4f, y + 4f, Math.max(0f, width - 8f), Math.max(0f, height - 8f));
        }
    }

    /** Draws a thin inset separator between GUI sections. */
    public static void drawSeparator(ShapeRenderer shapes,
                                     float x, float y, float width) {
        if (shapes == null || width <= 0f) return;
        shapes.setColor(0.38f, 0.38f, 0.38f, 1f);
        shapes.rect(x, y, width, 1f);
        shapes.setColor(0.92f, 0.92f, 0.92f, 1f);
        shapes.rect(x, y - 1f, width, 1f);
    }
}
