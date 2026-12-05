package com.PuzzleImageSwaper;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.Objects;
import java.util.OptionalInt;

/**
 * Immutable profile describing one puzzle's model-id -> tile-index mapping.
 */
public final class PuzzleProfile
{
    private static final int TILE_COUNT = 24;

    private final String name;
    private final Map<Integer, Integer> modelIdToTileIndex;

    public PuzzleProfile(String name, Map<Integer, Integer> modelIdToTileIndex)
    {
        if (name == null || name.trim().isEmpty())
        {
            throw new IllegalArgumentException("Profile name must not be blank");
        }

        Objects.requireNonNull(modelIdToTileIndex, "modelIdToTileIndex must not be null");

        Map<Integer, Integer> mappingCopy = new HashMap<>(modelIdToTileIndex);
        if (mappingCopy.size() != TILE_COUNT)
        {
            throw new IllegalArgumentException(
                    "Profile must map exactly " + TILE_COUNT + " model IDs"
            );
        }

        boolean[] usedTileIndices = new boolean[TILE_COUNT];
        for (Map.Entry<Integer, Integer> entry : mappingCopy.entrySet())
        {
            Objects.requireNonNull(entry.getKey(), "Model ID must not be null");
            Integer tileIndex = Objects.requireNonNull(
                    entry.getValue(),
                    "Tile index must not be null"
            );

            if (tileIndex < 0 || tileIndex >= TILE_COUNT)
            {
                throw new IllegalArgumentException(
                        "Tile index must be between 0 and " + (TILE_COUNT - 1)
                );
            }

            if (usedTileIndices[tileIndex])
            {
                throw new IllegalArgumentException("Tile indices must be unique");
            }

            usedTileIndices[tileIndex] = true;
        }

        this.name = name;
        this.modelIdToTileIndex = Collections.unmodifiableMap(mappingCopy);
    }

    public String getName()
    {
        return name;
    }

    public OptionalInt mapModelIdToTileIndex(int modelId)
    {
        Integer tileIndex = modelIdToTileIndex.get(modelId);
        return tileIndex == null ? OptionalInt.empty() : OptionalInt.of(tileIndex);
    }

    public boolean containsModelId(int modelId)
    {
        return modelIdToTileIndex.containsKey(modelId);
    }

    public int size()
    {
        return modelIdToTileIndex.size();
    }
}