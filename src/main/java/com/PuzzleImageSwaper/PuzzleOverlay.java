package com.PuzzleImageSwaper;

import net.runelite.client.ui.overlay.Overlay;
import net.runelite.client.ui.overlay.OverlayLayer;
import net.runelite.client.ui.overlay.OverlayPosition;

import javax.inject.Inject;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.util.Map;
import java.util.OptionalInt;

/**
 * PuzzleOverlay
 * Draws the user-selected image tiles on top of the clue scroll sliding puzzle.
 * - Uses cell bounds from the interactive layer (type=4) so drawing position is stable.
 * - Uses model IDs from the visual layer (type=6) for deterministic tile identity.
 * - Reserves custom image tileIndex 24 as the blank. i.e:
 *   - Do not draw it anywhere.
 *   - The blank cell is painted with a solid color background for consistent visuals.
 */
public class PuzzleOverlay extends Overlay
{
    private static final int PUZZLE_SIZE = 5;
    private static final int TILE_COUNT = PUZZLE_SIZE * PUZZLE_SIZE; // 25

    // Tile index reserved as blank (bottom-right in a 5x5 image).
    private static final int BLANK_TILE_INDEX = 24;

    // Color overlay for empty tile
    // Simple blank fill color (wood-ish).
    private static final Color BLANK_COLOR = new Color(44, 30, 16);

    private final PuzzleImageSwaperConfig config;
    private final PuzzleImageSwaperPlugin plugin;

    // Current 25 tiles (static image or current GIF frame).
    private BufferedImage[] tiles;

    @Inject
    public PuzzleOverlay(PuzzleImageSwaperConfig config, PuzzleImageSwaperPlugin plugin)
    {
        this.config = config;
        this.plugin = plugin;

        setPosition(OverlayPosition.DYNAMIC);
        setLayer(OverlayLayer.ABOVE_WIDGETS);
    }

    public void setTiles(BufferedImage[] tiles)
    {
        this.tiles = tiles;
    }

    @Override
    public Dimension render(Graphics2D graphics)
    {
        // Do not render unless the plugin is enabled and a complete 5x5 tile set
        // is available. The 25th tile is reserved as the blank tile.
        if (!config.pluginEnabled() || tiles == null || tiles.length < TILE_COUNT)
        {
            return null;
        }

        // The plugin derives these bounds from the puzzle's interactive widget
        // layer. If the board is not visible or has not been mapped yet, there
        // is no valid screen region into which custom tiles can be drawn.
        Map<Integer, Rectangle> cellBounds = plugin.getCellBounds();
        if (cellBounds == null || cellBounds.isEmpty())
        {
            return null;
        }

        // Snapshot the current frame because GIF state may replace the tile array
        // between client ticks. Drawing the frame snapshot keeps this render call
        // consistent until it finishes.
        BufferedImage[] currentTiles = tiles;

        // Use a separate graphics context so interpolation/color settings changed
        // by this overlay do not affect later RuneLite overlays or widgets.
        Graphics2D drawGraphics = (Graphics2D) graphics.create();
        try
        {
            drawGraphics.setRenderingHint(
                    RenderingHints.KEY_INTERPOLATION,
                    RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR
            );

            for (int cellIndex = 0; cellIndex < TILE_COUNT; cellIndex++)
            {
                Rectangle b = cellBounds.get(cellIndex);
                if (b == null || b.width <= 0 || b.height <= 0)
                {
                    continue;
                }

                // Model IDs identify the logical puzzle piece currently occupying
                // this screen cell. Negative IDs indicate the board's blank cell.
                int modelId = plugin.getModelIdAtCell(cellIndex);

                if (modelId < 0)
                {
                    // Draw a consistent background beneath the missing piece instead
                    // of showing a tile from the custom image.
                    drawGraphics.setColor(BLANK_COLOR);
                    drawGraphics.fillRect(b.x, b.y, b.width, b.height);
                    continue;
                }

                // Convert the visual model ID into this puzzle profile's stable
                // custom-image tile index.
                OptionalInt mappedTileIndex = plugin.mapModelIdToTileIndex(modelId);
                if (!mappedTileIndex.isPresent())
                {
                    continue;
                }

                int tileIndex = mappedTileIndex.getAsInt();

                // Ignore unknown mappings and missing tiles. Tile 24 is reserved
                // for the blank and must never be displayed on a piece.
                if (tileIndex < 0
                        || tileIndex >= currentTiles.length
                        || tileIndex == BLANK_TILE_INDEX
                        || currentTiles[tileIndex] == null)
                {
                    continue;
                }

                // The destination bounds handle scaling and screen placement.
                // If a cell is partially off-screen, Graphics2D clipping
                // draws only the visible portion.
                drawGraphics.drawImage(
                        currentTiles[tileIndex],
                        b.x,
                        b.y,
                        b.width,
                        b.height,
                        null
                );
            }
        }
        finally
        {
            // Always release the child graphics context, including if drawing
            // throws or an unexpected image error occurs.
            drawGraphics.dispose();
        }

        return null;
    }
}