package com.PuzzleImageSwaper;

import org.junit.Test;

import java.util.HashMap;
import java.util.Map;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

public class PuzzleImagePathResolverTest
{
    @Test
    public void globalModeUsesGlobalPath()
    {
        Map<String, String> profilePaths = new HashMap<>();
        profilePaths.put("TREE", "/profiles/tree.gif");

        assertEquals(
                "/global/image.gif",
                PuzzleImagePathResolver.resolve(
                        true,
                        "TREE",
                        "  /global/image.gif  ",
                        profilePaths
                )
        );
    }

    @Test
    public void profileModeUsesMatchingProfilePath()
    {
        Map<String, String> profilePaths = new HashMap<>();
        profilePaths.put("TREE", "  /profiles/tree.gif  ");

        assertEquals(
                "/profiles/tree.gif",
                PuzzleImagePathResolver.resolve(
                        false,
                        "tree",
                        "/global/image.gif",
                        profilePaths
                )
        );
    }

    @Test
    public void profileModeFallsBackToGlobalWhenProfilePathIsBlank()
    {
        Map<String, String> profilePaths = new HashMap<>();
        profilePaths.put("TREE", "   ");

        assertEquals(
                "/global/image.gif",
                PuzzleImagePathResolver.resolve(
                        false,
                        "TREE",
                        "/global/image.gif",
                        profilePaths
                )
        );
    }

    @Test
    public void unknownProfileFallsBackToGlobal()
    {
        assertEquals(
                "/global/image.gif",
                PuzzleImagePathResolver.resolve(
                        false,
                        "UNKNOWN",
                        "/global/image.gif",
                        new HashMap<>()
                )
        );
    }

    @Test
    public void blankGlobalPathResolvesToNull()
    {
        assertNull(
                PuzzleImagePathResolver.resolve(
                        true,
                        null,
                        "   ",
                        null
                )
        );
    }
}