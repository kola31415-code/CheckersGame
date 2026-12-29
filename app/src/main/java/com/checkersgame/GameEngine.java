package com.checkersgame;

import java.util.ArrayList;
import java.util.Iterator;

public final class GameEngine {
    public int[][] board;
    public int turn;
    public final RulesConfig rules;
    private static final int[] DR = {-1, -1, 1, 1};
    private static final int[] DC = {-1, 1, -1, 1};

    public static final class Cell {
        public final int row, col;
        public Cell(int row, int col) { this.row = row; this.col = col; }
    }

    public static final class Move {
        public final int fromRow, fromCol;
        public final ArrayList<Cell> path;
        public final ArrayList<Cell> captured;
        Move(int fromRow, int fromCol, ArrayList<Cell> path, ArrayList<Cell> captured) {
            this.fromRow = fromRow;
            this.fromCol = fromCol;
            this.path = path;
            this.captured = captured;
        }
        public boolean isCapture() { return !captured.isEmpty(); }
    }

    private static final class Jump {
        final int row, col, victimRow, victimCol;
        Jump(int row, int col, int victimRow, int victimCol) {
            this.row = row; this.col = col;
            this.victimRow = victimRow; this.victimCol = victimCol;
        }
    }

    public GameEngine() { this(new RulesConfig()); }

    public GameEngine(RulesConfig rules) {
        this.rules = rules == null ? new RulesConfig() : rules.copy();
        board = new int[8][8];
        for (int r = 0; r < 8; r++) {
            for (int c = 0; c < 8; c++) {
                if ((r + c) % 2 == 1) board[r][c] = r < 3 ? -1 : (r > 4 ? 1 : 0);
            }
        }
        turn = 1;
    }

    public GameEngine(int[][] source, int nextTurn) {
        this(source, nextTurn, new RulesConfig());
    }

    public GameEngine(int[][] source, int nextTurn, RulesConfig rules) {
        this.rules = rules == null ? new RulesConfig() : rules.copy();
        board = copyBoard(source);
        turn = nextTurn == -1 ? -1 : 1;
    }

    public GameEngine copy() { return new GameEngine(board, turn, rules); }

    public ArrayList<Move> legalMoves() {
        int flags = (rules.mandatoryCapture ? 1 : 0)
                | (rules.menCaptureBackward ? 2 : 0)
                | (rules.turkishStrike ? 4 : 0)
                | (rules.promotionContinuesAsKing ? 8 : 0)
                | (rules.majorityCapture ? 16 : 0);
        ArrayList<Move> nativeMoves = RustCheckers.legalMoves(serialize(), turn, flags);
        if (nativeMoves != null) return nativeMoves;
        ArrayList<Move> captures = new ArrayList<>();
        for (int r = 0; r < 8; r++) {
            for (int c = 0; c < 8; c++) {
                if (board[r][c] * turn > 0) {
                    boolean[][] visited = new boolean[8][8];
                    boolean[][] captured = new boolean[8][8];
                    visited[r][c] = true;
                    searchCaptures(board, r, c, r, c, new ArrayList<Cell>(),
                            new ArrayList<Cell>(), visited, captured, captures);
                }
            }
        }

        if (!captures.isEmpty() && rules.majorityCapture) {
            int bestCount = 0;
            for (Move move : captures) bestCount = Math.max(bestCount, move.captured.size());
            final int required = bestCount;
            Iterator<Move> it = captures.iterator();
            while (it.hasNext()) {
                if (it.next().captured.size() != required) it.remove();
            }
        }
        if (!captures.isEmpty() && rules.mandatoryCapture) return captures;

        ArrayList<Move> normal = new ArrayList<>();
        for (int r = 0; r < 8; r++) {
            for (int c = 0; c < 8; c++) {
                int piece = board[r][c];
                if (piece * turn <= 0) continue;
                if (Math.abs(piece) == 1) {
                    int nr = r + (piece > 0 ? -1 : 1);
                    for (int dc : new int[]{-1, 1}) {
                        int nc = c + dc;
                        if (inside(nr, nc) && board[nr][nc] == 0) {
                            ArrayList<Cell> path = new ArrayList<>();
                            path.add(new Cell(nr, nc));
                            normal.add(new Move(r, c, path, new ArrayList<Cell>()));
                        }
                    }
                } else {
                    for (int k = 0; k < 4; k++) {
                        int nr = r + DR[k], nc = c + DC[k];
                        while (inside(nr, nc) && board[nr][nc] == 0) {
                            ArrayList<Cell> path = new ArrayList<>();
                            path.add(new Cell(nr, nc));
                            normal.add(new Move(r, c, path, new ArrayList<Cell>()));
                            nr += DR[k]; nc += DC[k];
                        }
                    }
                }
            }
        }
        if (!rules.mandatoryCapture) normal.addAll(captures);
        return normal;
    }

    private void searchCaptures(int[][] position, int row, int col, int startRow, int startCol,
                                ArrayList<Cell> path, ArrayList<Cell> capturedPath,
                                boolean[][] visited, boolean[][] captured,
                                ArrayList<Move> result) {
        int piece = position[row][col];
        ArrayList<Jump> jumps = getJumps(position, row, col, piece, visited, captured);
        if (jumps.isEmpty()) {
            if (!path.isEmpty()) result.add(new Move(startRow, startCol,
                    new ArrayList<>(path), new ArrayList<>(capturedPath)));
            return;
        }
        for (Jump jump : jumps) {
            int[][] next = copyBoard(position);
            next[row][col] = 0;
            if (!rules.turkishStrike) next[jump.victimRow][jump.victimCol] = 0;

            int moved = piece;
            boolean crownedNow = Math.abs(moved) == 1
                    && ((moved > 0 && jump.row == 0) || (moved < 0 && jump.row == 7));
            if (crownedNow && rules.promotionContinuesAsKing) moved *= 2;
            next[jump.row][jump.col] = moved;

            ArrayList<Cell> nextPath = new ArrayList<>(path);
            nextPath.add(new Cell(jump.row, jump.col));
            ArrayList<Cell> nextCapturedPath = new ArrayList<>(capturedPath);
            nextCapturedPath.add(new Cell(jump.victimRow, jump.victimCol));
            boolean[][] nextVisited = copyVisited(visited);
            boolean[][] nextCaptured = copyVisited(captured);
            nextVisited[jump.row][jump.col] = true;
            nextCaptured[jump.victimRow][jump.victimCol] = true;

            if (crownedNow && !rules.promotionContinuesAsKing) {
                result.add(new Move(startRow, startCol, nextPath, nextCapturedPath));
            } else {
                searchCaptures(next, jump.row, jump.col, startRow, startCol,
                        nextPath, nextCapturedPath, nextVisited, nextCaptured, result);
            }
        }
    }

    private ArrayList<Jump> getJumps(int[][] position, int row, int col, int piece,
                                     boolean[][] visited, boolean[][] captured) {
        ArrayList<Jump> result = new ArrayList<>();
        if (Math.abs(piece) == 1) {
            for (int k = 0; k < 4; k++) {
                if (!rules.menCaptureBackward && DR[k] != -Integer.signum(piece)) continue;
                int vr = row + DR[k], vc = col + DC[k];
                int tr = row + 2 * DR[k], tc = col + 2 * DC[k];
                if (inside(vr, vc) && inside(tr, tc)
                        && position[vr][vc] * piece < 0 && !captured[vr][vc]
                        && position[tr][tc] == 0 && !visited[tr][tc]) {
                    result.add(new Jump(tr, tc, vr, vc));
                }
            }
        } else {
            for (int k = 0; k < 4; k++) {
                int r = row + DR[k], c = col + DC[k];
                while (inside(r, c) && position[r][c] == 0) {
                    r += DR[k]; c += DC[k];
                }
                if (!inside(r, c) || position[r][c] * piece >= 0 || captured[r][c]) continue;
                int victimRow = r, victimCol = c;
                r += DR[k]; c += DC[k];
                while (inside(r, c) && position[r][c] == 0) {
                    if (!visited[r][c]) result.add(new Jump(r, c, victimRow, victimCol));
                    r += DR[k]; c += DC[k];
                }
            }
        }
        return result;
    }

    public void apply(Move move) {
        if (move == null || move.path.isEmpty()) throw new IllegalArgumentException("Пустой ход");
        int flags = (rules.mandatoryCapture ? 1 : 0)
                | (rules.menCaptureBackward ? 2 : 0)
                | (rules.turkishStrike ? 4 : 0)
                | (rules.promotionContinuesAsKing ? 8 : 0)
                | (rules.majorityCapture ? 16 : 0);
        String nativeBoard = RustCheckers.applyMove(serialize(), move, flags);
        if (nativeBoard != null && nativeBoard.length() == 64) {
            GameEngine updated = fromSaved(nativeBoard, -turn, rules);
            if (updated == null) throw new IllegalStateException("Rust core вернул некорректную позицию");
            board = updated.board;
            turn = updated.turn;
            return;
        }
        int moving = board[move.fromRow][move.fromCol];
        board[move.fromRow][move.fromCol] = 0;
        for (int i = 0; i < move.path.size(); i++) {
            if (i < move.captured.size() && !rules.turkishStrike) {
                Cell victim = move.captured.get(i);
                board[victim.row][victim.col] = 0;
            }
            Cell destination = move.path.get(i);
            if (Math.abs(moving) == 1 && rules.promotionContinuesAsKing
                    && ((moving > 0 && destination.row == 0)
                    || (moving < 0 && destination.row == 7))) moving *= 2;
            board[destination.row][destination.col] = moving;
            if (i < move.path.size() - 1) board[destination.row][destination.col] = 0;
        }
        if (rules.turkishStrike) {
            for (Cell victim : move.captured) board[victim.row][victim.col] = 0;
        }
        Cell last = move.path.get(move.path.size() - 1);
        if (Math.abs(moving) == 1 && ((moving > 0 && last.row == 0)
                || (moving < 0 && last.row == 7))) board[last.row][last.col] = moving * 2;
        turn = -turn;
    }

    public int evaluate(int perspective) {
        return RustCheckers.evaluate(serialize(), perspective);
    }

    public String serialize() {
        StringBuilder out = new StringBuilder(64);
        for (int r = 0; r < 8; r++) for (int c = 0; c < 8; c++) {
            int p = board[r][c];
            out.append(p == 0 ? '.' : p == 1 ? 'w' : p == -1 ? 'b' : p == 2 ? 'W' : 'B');
        }
        return out.toString();
    }

    public static GameEngine fromSaved(String encoded, int nextTurn) {
        return fromSaved(encoded, nextTurn, new RulesConfig());
    }

    public static GameEngine fromSaved(String encoded, int nextTurn, RulesConfig rules) {
        if (encoded == null || encoded.length() != 64 || (nextTurn != 1 && nextTurn != -1)) return null;
        Boolean nativeValid = RustCheckers.validateSavedState(encoded, nextTurn);
        if (Boolean.FALSE.equals(nativeValid)) return null;
        int[][] b = new int[8][8];
        for (int i = 0; i < 64; i++) {
            char ch = encoded.charAt(i);
            int value = ch == '.' ? 0 : ch == 'w' ? 1 : ch == 'b' ? -1 : ch == 'W' ? 2 : ch == 'B' ? -2 : 99;
            if (value == 99) return null;
            b[i / 8][i % 8] = value;
        }
        return new GameEngine(b, nextTurn, rules);
    }

    private static boolean inside(int r, int c) { return r >= 0 && r < 8 && c >= 0 && c < 8; }
    private static int[][] copyBoard(int[][] src) {
        int[][] dst = new int[8][8];
        for (int r = 0; r < 8; r++) System.arraycopy(src[r], 0, dst[r], 0, 8);
        return dst;
    }
    private static boolean[][] copyVisited(boolean[][] src) {
        boolean[][] dst = new boolean[8][8];
        for (int r = 0; r < 8; r++) System.arraycopy(src[r], 0, dst[r], 0, 8);
        return dst;
    }
}