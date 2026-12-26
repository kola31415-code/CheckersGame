package com.checkersgame;

import org.junit.Test;
import static org.junit.Assert.*;

import java.util.ArrayList;

public class GameEngineTest {
    private int[][] emptyBoard() { return new int[8][8]; }

    @Test public void initialPositionHasSevenMovesAndWhiteStarts() {
        GameEngine game = new GameEngine();
        assertEquals(1, game.turn);
        assertEquals(7, game.legalMoves().size());
    }

    @Test public void captureIsMandatory() {
        int[][] b = emptyBoard();
        b[4][3] = 1;
        b[5][2] = -1;
        b[6][5] = 1;
        GameEngine game = new GameEngine(b, 1);
        ArrayList<GameEngine.Move> moves = game.legalMoves();
        assertFalse(moves.isEmpty());
        for (GameEngine.Move move : moves) assertTrue(move.isCapture());
    }

    @Test public void simpleCheckerCanCaptureBackwards() {
        int[][] b = emptyBoard();
        b[4][3] = 1;
        b[5][2] = -1;
        GameEngine game = new GameEngine(b, 1);
        boolean found = false;
        for (GameEngine.Move move : game.legalMoves()) {
            if (move.fromRow == 4 && move.fromCol == 3
                    && move.path.get(0).row == 6 && move.path.get(0).col == 1) found = true;
        }
        assertTrue("A white man must be able to capture backwards", found);
    }

    @Test public void flyingKingCanChooseAnyLandingSquareAfterCapture() {
        int[][] b = emptyBoard();
        b[5][0] = 2;
        b[4][1] = -1;
        GameEngine game = new GameEngine(b, 1);
        int landingSquares = 0;
        for (GameEngine.Move move : game.legalMoves()) {
            if (move.fromRow == 5 && move.fromCol == 0 && move.isCapture()) landingSquares++;
        }
        assertEquals(4, landingSquares);
    }

    @Test public void checkerBecomesKingMidCaptureAndContinues() {
        int[][] b = emptyBoard();
        b[2][1] = 1;
        b[1][2] = -1;
        b[2][5] = -1;
        GameEngine game = new GameEngine(b, 1);
        GameEngine.Move fullSequence = null;
        for (GameEngine.Move move : game.legalMoves()) {
            if (move.fromRow == 2 && move.fromCol == 1 && move.path.size() == 2) {
                fullSequence = move;
                break;
            }
        }
        assertNotNull("The man must continue as a king after promotion", fullSequence);
        game.apply(fullSequence);
        assertEquals(2, game.board[3][6]);
        assertEquals(0, game.board[1][2]);
        assertEquals(0, game.board[2][5]);
        assertEquals(-1, game.turn);
    }

    @Test public void capturedCheckerBlocksFlyingKingUntilMoveEnds() {
        int[][] b = emptyBoard();
        b[4][3] = 2;
        b[3][4] = -1; // first checker, immediately captured
        b[5][2] = -1; // lies behind the king's original square
        GameEngine game = new GameEngine(b, 1);
        boolean foundFirstCapture = false;
        for (GameEngine.Move move : game.legalMoves()) {
            if (move.fromRow == 4 && move.fromCol == 3 && move.isCapture()
                    && move.captured.get(0).row == 3 && move.captured.get(0).col == 4
                    && move.path.get(0).row == 2 && move.path.get(0).col == 5) {
                foundFirstCapture = true;
                assertEquals("The already-captured checker blocks the king's return ray", 1, move.path.size());
            }
        }
        assertTrue(foundFirstCapture);
    }

    @Test public void savedPositionRoundTripsBoardAndTurn() {
        GameEngine original = new GameEngine();
        original.apply(original.legalMoves().get(0));
        GameEngine restored = GameEngine.fromSaved(original.serialize(), original.turn);
        assertNotNull(restored);
        assertEquals(original.serialize(), restored.serialize());
        assertEquals(original.turn, restored.turn);
    }

    @Test public void invalidSavedPositionIsRejected() {
        assertNull(GameEngine.fromSaved("not-a-board", 1));
        assertNull(GameEngine.fromSaved(".".repeat(64), 0));
    }
    @Test public void optionalCaptureAllowsOrdinaryMovesToo() {
        int[][] b = emptyBoard();
        b[4][3] = 1;
        b[5][2] = -1;
        RulesConfig rules = new RulesConfig();
        rules.mandatoryCapture = false;
        GameEngine game = new GameEngine(b, 1, rules);
        boolean hasCapture = false, hasQuietMove = false;
        for (GameEngine.Move move : game.legalMoves()) {
            hasCapture |= move.isCapture();
            hasQuietMove |= !move.isCapture();
        }
        assertTrue(hasCapture);
        assertTrue(hasQuietMove);
    }

    @Test public void backwardCaptureCanBeDisabled() {
        int[][] b = emptyBoard();
        b[4][3] = 1;
        b[5][2] = -1;
        RulesConfig rules = new RulesConfig();
        rules.menCaptureBackward = false;
        GameEngine game = new GameEngine(b, 1, rules);
        for (GameEngine.Move move : game.legalMoves()) assertFalse(move.isCapture());
    }

    @Test public void majorityCaptureKeepsOnlyLongestCaptureSequences() {
        int[][] b = emptyBoard();
        b[5][0] = 1;
        b[4][1] = -1;
        b[2][3] = -1;
        b[5][4] = 1;
        b[4][5] = -1;
        RulesConfig rules = new RulesConfig();
        rules.majorityCapture = true;
        GameEngine game = new GameEngine(b, 1, rules);
        assertFalse(game.legalMoves().isEmpty());
        for (GameEngine.Move move : game.legalMoves()) assertEquals(2, move.captured.size());
    }

    @Test public void disablingTurkishStrikeAllowsKingToPassCapturedSquare() {
        int[][] b = emptyBoard();
        b[4][3] = 2;
        b[3][4] = -1;
        b[5][2] = -1;
        RulesConfig rules = new RulesConfig();
        rules.turkishStrike = false;
        GameEngine game = new GameEngine(b, 1, rules);
        boolean foundLongCapture = false;
        for (GameEngine.Move move : game.legalMoves()) {
            if (move.fromRow == 4 && move.fromCol == 3 && move.captured.size() == 2) {
                foundLongCapture = true;
                break;
            }
        }
        assertTrue(foundLongCapture);
    }

    @Test public void disablingPromotionContinuationEndsCaptureButStillCrowns() {
        int[][] b = emptyBoard();
        b[2][1] = 1;
        b[1][2] = -1;
        b[2][5] = -1;
        RulesConfig rules = new RulesConfig();
        rules.promotionContinuesAsKing = false;
        GameEngine game = new GameEngine(b, 1, rules);
        GameEngine.Move promotion = null;
        for (GameEngine.Move move : game.legalMoves()) {
            if (move.fromRow == 2 && move.fromCol == 1) {
                promotion = move;
                break;
            }
        }
        assertNotNull(promotion);
        assertEquals(1, promotion.path.size());
        game.apply(promotion);
        assertEquals(2, game.board[0][3]);
        assertEquals(-1, game.board[2][5]);
    }

}
