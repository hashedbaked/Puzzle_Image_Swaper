package com.PuzzleImageSwaper;

import lombok.extern.slf4j.Slf4j;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Registry of known puzzle profiles.
 * Start with TREE + TROLL, add more as discovered.
 */
@Slf4j
public final class PuzzleProfileRegistry
{
    private PuzzleProfileRegistry() {}

    public static final int TILE_COUNT_NO_BLANK = 24;

    // Tree, Troll, Castle Puzzles
    private static final PuzzleProfile TREE = profileFromRange("TREE", 4156, 4179);
    private static final PuzzleProfile TROLL = profileFromRange("TROLL", 4180, 4203);
    private static final PuzzleProfile CASTLE = profileFromRange("CASTLE", 3413, 3436);
    // Cerberus, Gnome Child, Zulrah Puzzles
    private static final PuzzleProfile CERBERUS = profileFromIds("CERBERUS",
            31723, 31724, 31725, 31721, 31738,
            31715, 31716, 31732, 31730, 31734,
            31736, 31731, 31739, 31728, 31729,
            31720, 31722, 31733, 31718, 31735,
            31719, 31737, 31717, 31726
    );
    private static final PuzzleProfile GNOME = profileFromIds("GNOME",
            31692, 31693, 31698, 31690, 31708,
            31709, 31701, 31704, 31699, 31695,
            31705, 31696, 31710, 31712, 31694,
            31697, 31703, 31702, 31706, 31700,
            31711, 31691, 31714, 31713
    );
    private static final PuzzleProfile ZULRAH = profileFromIds("ZULRAH",
            31686, 31677, 31681, 31682, 31689,
            31670, 31683, 31671, 31679, 31665,
            31672, 31684, 31669, 31687, 31688,
            31680, 31678, 31668, 31676, 31675,
            31666, 31667, 31685, 31674
    );
    // Theatre of Blood Puzzle
    private static final PuzzleProfile THEATRE = profileFromIds("THEATRE",
            37000, 36990, 37003, 37007, 36991,
            36994, 29683, 37005, 37010, 37001,
            36995, 37009, 37002, 36997, 37004,
            37006, 37011, 36998, 36999, 37008,
            36993, 36996, 31559, 36992
    );

    private static final List<PuzzleProfile> PROFILES =
            Collections.unmodifiableList(Arrays.asList(
            TREE,
            TROLL,
            CASTLE,
            CERBERUS,
            GNOME,
            ZULRAH,
            THEATRE
    ));

    public static List<PuzzleProfile> all()
    {
        return PROFILES;
    }

    // Detect a profile only when all 24 visible pieces are distinct and belong
    // to exactly one registered profile. Partial or ambiguous boards are unknown.
    public static PuzzleProfile detectProfile(int[] modelIdAtCell)
    {
        if (modelIdAtCell == null)
        {
            return null;
        }

        int visibleCount = 0;
        Set<Integer> visibleModelIds = new HashSet<>();

        for (int modelId : modelIdAtCell)
        {
            if (modelId < 0)
            {
                continue;
            }

            visibleCount++;
            if (!visibleModelIds.add(modelId))
            {
                return null;
            }
        }

        if (visibleCount != TILE_COUNT_NO_BLANK)
        {
            return null;
        }

        PuzzleProfile match = null;

        for (PuzzleProfile profile : PROFILES)
        {
            int hits = 0;
            for (int modelId : visibleModelIds)
            {
                if (profile.containsModelId(modelId))
                {
                    hits++;
                }
            }

            if (hits == TILE_COUNT_NO_BLANK)
            {
                if (match != null)
                {
                    // More than one profile matches: do not choose arbitrarily.
                    return null;
                }
                match = profile;
            }
        }

        return match;
    }

    // Builds a profile for puzzles whose piece IDs form a contiguous range.
    // IDs are assigned tile indices in ascending order, so use this only when
    // that order matches the puzzle's solved tile order.
    private static PuzzleProfile profileFromRange(String name, int minInclusive, int maxInclusive)
    {
        long rangeSize = (long) maxInclusive - minInclusive + 1;
        if (rangeSize != TILE_COUNT_NO_BLANK)
        {
            String message = String.format(
                    "Range profile %s has %d IDs in range %d–%d; expected %d",
                    name,
                    rangeSize,
                    minInclusive,
                    maxInclusive,
                    TILE_COUNT_NO_BLANK
            );
            log.warn(message);
            throw new IllegalArgumentException(message);
        }

        Map<Integer, Integer> map = new HashMap<>();
        int tileIndex = 0;
        for (int modelId = minInclusive; modelId <= maxInclusive; modelId++)
        {
            map.put(modelId, tileIndex++);
        }

        return new PuzzleProfile(name, map);
    }

    // Builds a profile from explicit model IDs in solved tile order.
    // Use for puzzles with nonconsecutive IDs. Each ID's position in the arguments becomes its tile index.
    private static PuzzleProfile profileFromIds(String name, int... modelIds)
    {
        if (modelIds == null)
        {
            String message = "Explicit-ID profile " + name + " received a null ID array";
            log.warn(message);
            throw new IllegalArgumentException(message);
        }

        Map<Integer, Integer> map = new HashMap<>();
        Set<Integer> uniqueIds = new HashSet<>();

        for (int tileIndex = 0; tileIndex < modelIds.length; tileIndex++)
        {
            int modelId = modelIds[tileIndex];
            uniqueIds.add(modelId);
            map.put(modelId, tileIndex);
        }

        if (modelIds.length != TILE_COUNT_NO_BLANK
                || uniqueIds.size() != TILE_COUNT_NO_BLANK)
        {
            String message = String.format(
                    "Explicit-ID profile %s supplied %d IDs (%d unique); expected %d unique IDs",
                    name,
                    modelIds.length,
                    uniqueIds.size(),
                    TILE_COUNT_NO_BLANK
            );
            log.warn(message);
            throw new IllegalArgumentException(message);
        }

        return new PuzzleProfile(name, map);
    }
}