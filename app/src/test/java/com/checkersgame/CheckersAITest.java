package com.checkersgame;

import org.junit.Test;
import static org.junit.Assert.*;

public class CheckersAITest {
    @Test public void searchDepthIncreasesAcrossDifficultyLevels() {
        int[] expected = {0, 1, 2, 2, 3, 3, 4, 4, 5};
        for (int level = 1; level <= 9; level++) {
            assertEquals("Unexpected search depth at level " + level,
                    expected[level - 1],
                    CheckersAI.searchDepthForDifficulty(level));
        }
    }

    @Test public void lowerLevelsAllowMoreAlternativeMoves() {
        int previous = Integer.MAX_VALUE;
        for (int level = 1; level <= 9; level++) {
            int tolerance = CheckersAI.mistakeToleranceForDifficulty(level);
            assertTrue("Tolerance must not increase at level " + level,
                    tolerance < previous);
            previous = tolerance;
        }
        assertEquals(0, CheckersAI.mistakeToleranceForDifficulty(9));
    }

    @Test public void difficultyInputIsClampedToSupportedRange() {
        assertEquals(CheckersAI.searchDepthForDifficulty(1),
                CheckersAI.searchDepthForDifficulty(-10));
        assertEquals(CheckersAI.searchDepthForDifficulty(9),
                CheckersAI.searchDepthForDifficulty(100));
        assertEquals(0, CheckersAI.mistakeToleranceForDifficulty(100));
    }

    @Test public void strongestLevelSearchesDeeperThanBeginnerLevel() {
        assertTrue(CheckersAI.searchDepthForDifficulty(9)
                > CheckersAI.searchDepthForDifficulty(1));
        assertTrue(CheckersAI.searchDepthForDifficulty(9)
                > CheckersAI.searchDepthForDifficulty(8));
    }
}
