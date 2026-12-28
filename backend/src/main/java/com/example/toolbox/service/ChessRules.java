package com.example.toolbox.service;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

/**
 * 国际象棋规则内核（纯静态，无 Spring 依赖，便于脱离容器做 perft）。
 *
 * <p>棋盘 int[64]，index = row * 8 + col；row 0 是黑方底线（FEN 第 8 横线），col 0 是 a 列。
 * 棋子 0 空、1..6 白兵马象车后王、9..14 黑兵马象车后王（低 3 位类型，第 4 位颜色）。
 * 走法 int[]{from, to, promo}，promo 为升变类型，0 表示不升变。
 *
 * <p>与前端 chessRules.js 严格镜像，靠 perft 与局面逐条对拍防止两侧跑偏。
 */
public final class ChessRules {

    public static final int WHITE = 1;
    public static final int BLACK = 2;

    public static final int PAWN = 1;
    public static final int KNIGHT = 2;
    public static final int BISHOP = 3;
    public static final int ROOK = 4;
    public static final int QUEEN = 5;
    public static final int KING = 6;

    public static final int CASTLE_WK = 1;
    public static final int CASTLE_WQ = 2;
    public static final int CASTLE_BK = 4;
    public static final int CASTLE_BQ = 8;

    private static final int[][] KNIGHT_STEPS = {
            {-2, -1}, {-2, 1}, {-1, -2}, {-1, 2}, {1, -2}, {1, 2}, {2, -1}, {2, 1}
    };
    private static final int[][] KING_STEPS = {
            {-1, -1}, {-1, 0}, {-1, 1}, {0, -1}, {0, 1}, {1, -1}, {1, 0}, {1, 1}
    };
    private static final int[][] DIAGONALS = {{-1, -1}, {-1, 1}, {1, -1}, {1, 1}};
    private static final int[][] ORTHOGONALS = {{-1, 0}, {1, 0}, {0, -1}, {0, 1}};
    private static final char[] PIECE_CHARS = {'?', 'P', 'N', 'B', 'R', 'Q', 'K'};

    private ChessRules() {
    }

    public static final class State {
        public int[] board;
        public int turn;
        public int castling;
        public int ep;
        public int halfmove;
        public int fullmove;
        public int winner;

        public State(int[] board, int turn, int castling, int ep, int halfmove, int fullmove, int winner) {
            this.board = board;
            this.turn = turn;
            this.castling = castling;
            this.ep = ep;
            this.halfmove = halfmove;
            this.fullmove = fullmove;
            this.winner = winner;
        }
    }

    public static int colorOf(int piece) {
        if (piece == 0) return 0;
        return piece >= 9 ? BLACK : WHITE;
    }

    public static int typeOf(int piece) {
        return piece & 7;
    }

    public static String squareName(int index) {
        return String.valueOf((char) ('a' + index % 8)) + (8 - index / 8);
    }

    public static State cloneState(State state) {
        return new State(state.board.clone(), state.turn, state.castling,
                state.ep, state.halfmove, state.fullmove, state.winner);
    }

    public static State initialState() {
        State state = parseFen("rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1");
        state.winner = 0;
        return state;
    }

    public static State parseFen(String fen) {
        String[] parts = fen.trim().split("\\s+");
        int[] board = new int[64];
        String[] rows = parts[0].split("/");
        for (int r = 0; r < 8; r++) {
            int c = 0;
            for (char ch : rows[r].toCharArray()) {
                if (ch >= '1' && ch <= '8') {
                    c += ch - '0';
                    continue;
                }
                int type = "PNBRQK".indexOf(Character.toUpperCase(ch)) + 1;
                board[r * 8 + c] = Character.isLowerCase(ch) ? type | 8 : type;
                c++;
            }
        }
        int castling = 0;
        String rights = parts.length > 2 ? parts[2] : "-";
        if (rights.contains("K")) castling |= CASTLE_WK;
        if (rights.contains("Q")) castling |= CASTLE_WQ;
        if (rights.contains("k")) castling |= CASTLE_BK;
        if (rights.contains("q")) castling |= CASTLE_BQ;
        int ep = -1;
        if (parts.length > 3 && !"-".equals(parts[3])) {
            int file = "abcdefgh".indexOf(parts[3].charAt(0));
            int rank = parts[3].charAt(1) - '0';
            ep = (8 - rank) * 8 + file;
        }
        int halfmove = parts.length > 4 ? Integer.parseInt(parts[4]) : 0;
        int fullmove = parts.length > 5 ? Integer.parseInt(parts[5]) : 1;
        return new State(board, "b".equals(parts[1]) ? BLACK : WHITE, castling, ep, halfmove, fullmove, 0);
    }

    public static String toFen(State state) {
        StringBuilder sb = new StringBuilder();
        for (int r = 0; r < 8; r++) {
            int empty = 0;
            for (int c = 0; c < 8; c++) {
                int piece = state.board[r * 8 + c];
                if (piece == 0) {
                    empty++;
                    continue;
                }
                if (empty > 0) {
                    sb.append(empty);
                    empty = 0;
                }
                char ch = PIECE_CHARS[typeOf(piece)];
                sb.append(piece >= 9 ? Character.toLowerCase(ch) : ch);
            }
            if (empty > 0) sb.append(empty);
            if (r < 7) sb.append('/');
        }
        sb.append(state.turn == WHITE ? " w " : " b ");
        StringBuilder rights = new StringBuilder();
        if ((state.castling & CASTLE_WK) != 0) rights.append('K');
        if ((state.castling & CASTLE_WQ) != 0) rights.append('Q');
        if ((state.castling & CASTLE_BK) != 0) rights.append('k');
        if ((state.castling & CASTLE_BQ) != 0) rights.append('q');
        sb.append(rights.length() == 0 ? "-" : rights.toString());
        sb.append(state.ep >= 0 ? " " + squareName(state.ep) : " -");
        sb.append(' ').append(state.halfmove).append(' ').append(state.fullmove);
        return sb.toString();
    }

    private static boolean inside(int r, int c) {
        return r >= 0 && r < 8 && c >= 0 && c < 8;
    }

    /** square 是否被 byColor 攻击；兵的攻击方向反推自被攻击格 */
    public static boolean isAttacked(int[] board, int square, int byColor) {
        if (square < 0 || square >= 64) return false;
        int row = square / 8;
        int col = square % 8;

        int pawnRow = byColor == WHITE ? row + 1 : row - 1;
        int pawn = byColor == WHITE ? PAWN : PAWN | 8;
        if (pawnRow >= 0 && pawnRow < 8) {
            if (col > 0 && board[pawnRow * 8 + col - 1] == pawn) return true;
            if (col < 7 && board[pawnRow * 8 + col + 1] == pawn) return true;
        }

        int knight = byColor == WHITE ? KNIGHT : KNIGHT | 8;
        for (int[] step : KNIGHT_STEPS) {
            if (inside(row + step[0], col + step[1]) && board[(row + step[0]) * 8 + col + step[1]] == knight) {
                return true;
            }
        }

        int king = byColor == WHITE ? KING : KING | 8;
        for (int[] step : KING_STEPS) {
            if (inside(row + step[0], col + step[1]) && board[(row + step[0]) * 8 + col + step[1]] == king) {
                return true;
            }
        }

        int rook = byColor == WHITE ? ROOK : ROOK | 8;
        int bishop = byColor == WHITE ? BISHOP : BISHOP | 8;
        int queen = byColor == WHITE ? QUEEN : QUEEN | 8;
        for (int[] dir : ORTHOGONALS) {
            int r = row + dir[0];
            int c = col + dir[1];
            while (inside(r, c)) {
                int piece = board[r * 8 + c];
                if (piece != 0) {
                    if (piece == rook || piece == queen) return true;
                    break;
                }
                r += dir[0];
                c += dir[1];
            }
        }
        for (int[] dir : DIAGONALS) {
            int r = row + dir[0];
            int c = col + dir[1];
            while (inside(r, c)) {
                int piece = board[r * 8 + c];
                if (piece != 0) {
                    if (piece == bishop || piece == queen) return true;
                    break;
                }
                r += dir[0];
                c += dir[1];
            }
        }
        return false;
    }

    public static int findKing(int[] board, int color) {
        int king = color == WHITE ? KING : KING | 8;
        for (int i = 0; i < 64; i++) {
            if (board[i] == king) return i;
        }
        return -1;
    }

    public static boolean inCheck(State state, int color) {
        int king = findKing(state.board, color);
        return king >= 0 && isAttacked(state.board, king, color == WHITE ? BLACK : WHITE);
    }

    private static void pushMove(List<int[]> out, int from, int to, int promo) {
        out.add(new int[]{from, to, promo});
    }

    private static void addPawnMoves(List<int[]> out, State state, int from, int color) {
        int[] board = state.board;
        int row = from / 8;
        int col = from % 8;
        int dir = color == WHITE ? -1 : 1;
        int startRow = color == WHITE ? 6 : 1;
        int lastRow = color == WHITE ? 0 : 7;
        int[] promotions = color == WHITE
                ? new int[]{QUEEN, ROOK, BISHOP, KNIGHT}
                : new int[]{QUEEN | 8, ROOK | 8, BISHOP | 8, KNIGHT | 8};

        int one = (row + dir) * 8 + col;
        if (one >= 0 && one < 64 && board[one] == 0) {
            if (row + dir == lastRow) {
                for (int promo : promotions) pushMove(out, from, one, promo);
            } else {
                pushMove(out, from, one, 0);
                int two = (row + 2 * dir) * 8 + col;
                if (row == startRow && board[two] == 0) pushMove(out, from, two, 0);
            }
        }

        for (int dc : new int[]{-1, 1}) {
            if (!inside(row + dir, col + dc)) continue;
            int to = (row + dir) * 8 + col + dc;
            int target = board[to];
            boolean capture = target != 0 && colorOf(target) != color;
            boolean enPassant = to == state.ep && target == 0;
            if (!capture && !enPassant) continue;
            if (row + dir == lastRow) {
                for (int promo : promotions) pushMove(out, from, to, promo);
            } else {
                pushMove(out, from, to, 0);
            }
        }
    }

    private static void addCastling(List<int[]> out, State state, int color) {
        int[] board = state.board;
        int king = color == WHITE ? KING : KING | 8;
        int rook = color == WHITE ? ROOK : ROOK | 8;
        int enemy = color == WHITE ? BLACK : WHITE;
        int home = color == WHITE ? 7 : 0;
        int kingFrom = home * 8 + 4;
        if (board[kingFrom] != king || isAttacked(board, kingFrom, enemy)) return;

        int shortRight = color == WHITE ? CASTLE_WK : CASTLE_BK;
        int longRight = color == WHITE ? CASTLE_WQ : CASTLE_BQ;
        int rookShort = home * 8 + 7;
        int rookLong = home * 8;
        if ((state.castling & shortRight) != 0 && board[rookShort] == rook
                && board[home * 8 + 5] == 0 && board[home * 8 + 6] == 0
                && !isAttacked(board, home * 8 + 5, enemy)
                && !isAttacked(board, home * 8 + 6, enemy)) {
            pushMove(out, kingFrom, home * 8 + 6, 0);
        }
        if ((state.castling & longRight) != 0 && board[rookLong] == rook
                && board[home * 8 + 1] == 0 && board[home * 8 + 2] == 0 && board[home * 8 + 3] == 0
                && !isAttacked(board, home * 8 + 3, enemy)
                && !isAttacked(board, home * 8 + 2, enemy)) {
            pushMove(out, kingFrom, home * 8 + 2, 0);
        }
    }

    public static List<int[]> pseudoMoves(State state) {
        List<int[]> out = new ArrayList<>();
        int[] board = state.board;
        int color = state.turn;
        for (int from = 0; from < 64; from++) {
            int piece = board[from];
            if (piece == 0 || colorOf(piece) != color) continue;
            int type = typeOf(piece);
            int row = from / 8;
            int col = from % 8;

            if (type == PAWN) {
                addPawnMoves(out, state, from, color);
                continue;
            }

            if (type == KNIGHT || type == KING) {
                int[][] steps = type == KNIGHT ? KNIGHT_STEPS : KING_STEPS;
                for (int[] step : steps) {
                    if (!inside(row + step[0], col + step[1])) continue;
                    int to = (row + step[0]) * 8 + col + step[1];
                    if (board[to] == 0 || colorOf(board[to]) != color) pushMove(out, from, to, 0);
                }
                if (type == KING) addCastling(out, state, color);
                continue;
            }

            int[][] dirs;
            if (type == BISHOP) dirs = DIAGONALS;
            else if (type == ROOK) dirs = ORTHOGONALS;
            else {
                dirs = new int[8][];
                System.arraycopy(DIAGONALS, 0, dirs, 0, 4);
                System.arraycopy(ORTHOGONALS, 0, dirs, 4, 4);
            }
            for (int[] dir : dirs) {
                int r = row + dir[0];
                int c = col + dir[1];
                while (inside(r, c)) {
                    int to = r * 8 + c;
                    if (board[to] == 0) {
                        pushMove(out, from, to, 0);
                    } else {
                        if (colorOf(board[to]) != color) pushMove(out, from, to, 0);
                        break;
                    }
                    r += dir[0];
                    c += dir[1];
                }
            }
        }
        return out;
    }

    public static List<int[]> legalMoves(State state) {
        if (state.winner != 0) return new ArrayList<>();
        int color = state.turn;
        List<int[]> result = new ArrayList<>();
        for (int[] move : pseudoMoves(state)) {
            if (!inCheck(makeMove(state, move), color)) result.add(move);
        }
        return result;
    }

    /** 执行一步，返回新 State（不修改入参） */
    public static State makeMove(State state, int[] move) {
        State next = cloneState(state);
        int[] board = next.board;
        int from = move[0];
        int to = move[1];
        int promo = move.length > 2 ? move[2] : 0;
        int piece = board[from];
        int type = typeOf(piece);
        int color = colorOf(piece);
        int captured = board[to];

        int castling = next.castling;
        if (type == KING) {
            castling &= color == WHITE ? ~(CASTLE_WK | CASTLE_WQ) : ~(CASTLE_BK | CASTLE_BQ);
        }
        if (from == 63) castling &= ~CASTLE_WK;
        if (from == 56) castling &= ~CASTLE_WQ;
        if (from == 7) castling &= ~CASTLE_BK;
        if (from == 0) castling &= ~CASTLE_BQ;
        if (to == 63) castling &= ~CASTLE_WK;
        if (to == 56) castling &= ~CASTLE_WQ;
        if (to == 7) castling &= ~CASTLE_BK;
        if (to == 0) castling &= ~CASTLE_BQ;
        next.castling = castling;

        board[from] = 0;
        board[to] = promo != 0 ? promo : piece;

        if (type == KING && Math.abs(to - from) == 2) {
            int home = from >= 56 ? 7 : 0;
            if (to > from) {
                board[home * 8 + 5] = board[home * 8 + 7];
                board[home * 8 + 7] = 0;
            } else {
                board[home * 8 + 3] = board[home * 8];
                board[home * 8] = 0;
            }
        }

        if (type == PAWN && to == state.ep && captured == 0) {
            int victim = to + (color == WHITE ? 8 : -8);
            if (victim >= 0 && victim < 64 && colorOf(board[victim]) != color) board[victim] = 0;
        }

        next.ep = -1;
        if (type == PAWN && Math.abs(to - from) == 16) next.ep = (from + to) / 2;

        next.halfmove = (type == PAWN || captured != 0) ? 0 : state.halfmove + 1;
        next.turn = color == WHITE ? BLACK : WHITE;
        if (next.turn == WHITE) next.fullmove++;
        next.winner = 0;
        return next;
    }

    /** 1 白胜、2 黑胜、3 和棋、0 进行中 */
    public static int gameResult(State state) {
        if (state.winner != 0) return state.winner;
        if (state.halfmove >= 100) return 3;
        if (!legalMoves(state).isEmpty()) return 0;
        return inCheck(state, state.turn) ? 3 - state.turn : 3;
    }

    public static State advanceState(State state, int[] move) {
        State next = makeMove(state, move);
        int result = gameResult(next);
        if (result != 0) next.winner = result;
        return next;
    }

    public static long perft(State state, int depth) {
        if (depth == 0) return 1;
        List<int[]> moves = pseudoMoves(state);
        if (depth == 1) {
            long count = 0;
            for (int[] move : moves) {
                if (!inCheck(makeMove(state, move), state.turn)) count++;
            }
            return count;
        }
        long total = 0;
        for (int[] move : moves) {
            State next = makeMove(state, move);
            if (inCheck(next, state.turn)) continue;
            total += perft(next, depth - 1);
        }
        return total;
    }

    public static String moveText(int[] move) {
        return squareName(move[0]) + squareName(move[1])
                + (move.length > 2 && move[2] != 0 ? String.valueOf(PIECE_CHARS[typeOf(move[2])]).toLowerCase() : "");
    }
}
