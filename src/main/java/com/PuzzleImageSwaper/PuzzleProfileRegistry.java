package com.PuzzleImageSwaper;

import lombok.extern.slf4j.Slf4j;

import java.util.*;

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

    private static final List<PuzzleProfile> PROFILES = Arrays.asList(
            TREE,
            TROLL,
            CASTLE,
            CERBERUS,
            GNOME,
            ZULRAH,
            THEATRE
    );

    public static List<PuzzleProfile> all()
    {
        return PROFILES;
    }

    public static PuzzleProfile detectProfile(int[] modelIdAtCell)
    {
        if (modelIdAtCell == null || modelIdAtCell.length == 0)
        {
            return null;
        }

        Map<PuzzleProfile, Integer> hits = new HashMap<>();

        for (int modelId : modelIdAtCell)
        {
            if (modelId < 0) continue; // blank

            for (PuzzleProfile p : PROFILES)
            {
                if (p.containsModelId(modelId))
                {
                    hits.merge(p, 1, Integer::sum);
                }
            }
        }

        PuzzleProfile best = null;
        int bestHits = 0;
        for (Map.Entry<PuzzleProfile, Integer> e : hits.entrySet())
        {
            if (e.getValue() > bestHits)
            {
                best = e.getKey();
                bestHits = e.getValue();
            }
        }

        // Require all visible pieces to belong to one known profile.
        // Typical solved/active board has 24 visible model widgets.
        if (best != null && bestHits >= TILE_COUNT_NO_BLANK)
        {
            return best;
        }

        return null;
    }

    // Builds a profile for puzzles whose piece IDs form a contiguous range.
    // IDs are assigned tile indices in ascending order, so use this only when
    // that order matches the puzzle's solved tile order.
    private static PuzzleProfile profileFromRange(String name, int minInclusive, int maxInclusive)
    {
        Map<Integer, Integer> map = new HashMap<>();
        int idx = 0;
        for (int modelId = minInclusive; modelId <= maxInclusive; modelId++)
        {
            map.put(modelId, idx++);
        }

        if (map.size() != TILE_COUNT_NO_BLANK)
        {
            log.warn(
                    "Range profile {} generated {} ids from {}–{}, expected {}",
                    name,
                    map.size(),
                    minInclusive,
                    maxInclusive,
                    TILE_COUNT_NO_BLANK
            );
        }

        return new PuzzleProfile(name, map);
    }

    // Builds a profile from explicit model IDs in solved tile order.
    // Use for puzzles with nonconsecutive IDs. Each ID's position in the arguments becomes its tile index.
    private static PuzzleProfile profileFromIds(String name, int... modelIds)
    {
        Map<Integer, Integer> map = new HashMap<>();
        for (int tileIndex = 0; tileIndex < modelIds.length; tileIndex++)
        {
            map.put(modelIds[tileIndex], tileIndex);
        }

        log.warn(
                "Explicit-ID profile {} supplied {} ids; {} are unique, expected {}",
                name,
                modelIds.length,
                map.size(),
                TILE_COUNT_NO_BLANK
        );

        return new PuzzleProfile(name, map);
    }
}