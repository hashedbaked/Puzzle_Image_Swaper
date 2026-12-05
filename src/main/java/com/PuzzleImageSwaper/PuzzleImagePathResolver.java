package com.PuzzleImageSwaper;

import java.util.Locale;
import java.util.Map;

/**
 * Resolves the configured image path for a puzzle.
 *
 * Empty or whitespace-only paths are treated as unset. In per-profile mode,
 * an unset or unknown profile path falls back to the global image path.
 */
final class PuzzleImagePathResolver
{
    private PuzzleImagePathResolver()
    {
    }

    static String resolve(
            boolean useGlobalImage,
            String profileName,
            String globalImagePath,
            Map<String, String> profileImagePaths)
    {
        String globalPath = normalize(globalImagePath);
        if (useGlobalImage)
        {
            return globalPath;
        }

        if (profileName != null && profileImagePaths != null)
        {
            String profileKey = profileName.trim().toUpperCase(Locale.ROOT);
            String profilePath = normalize(profileImagePaths.get(profileKey));
            if (profilePath != null)
            {
                return profilePath;
            }
        }

        return globalPath;
    }

    private static String normalize(String path)
    {
        if (path == null)
        {
            return null;
        }

        String trimmed = path.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}