package com.example.toolbox.service;

import java.util.ArrayList;
import java.util.List;

/**
 * 中国象棋规则内核（后端副本）。
 *
 * <p>与前端 {@code src/games/xiangqiRules.js} 一一对应，两边共用同一套 perft 基准校验：
 * 初始局面 depth1 = 44、depth2 = 1920、depth3 = 79666。改这里任何一条走法都要同步改前端那份，
 * 否则联机时会出现「本地看着能走、服务端判非法」。
 *
 * <p>棋盘 9 列 × 10 行，index = row * 9 + col，row 0 在黑方底线，row 9 在红方底线。
 * 棋子编码 = 颜色 * 10 + 类型：红 11..17、黑 21..27，0 表示空位。
 *
 * <p>纯静态工具类，不依赖 Spring，便于脱离容器直接做节点数校验。
 */
public final class XiangqiRules {

    public static final int COLS = 9;
    public static final int ROWS = 10;
    public static final int CELLS = COLS * ROWS;

    public static final int RED = 1;
    public static final int BLACK = 2;

    public static final int KING = 1;
    public static final int ADVISOR = 2;
    public static final int BISHOP = 3;
    public static final int KNIGHT = 4;
    public static final int ROOK = 5;
    public static final int CANNON = 6;
    public static final int PAWN = 7;

    private static final int[][] ORTHO = {{-1, 0}, {1, 0}, {0, -1}, {0, 1}};
    private static final int[][] DIAG = {{-1, -1}, {-1, 1}, {1, -1}, {1, 1}};
    private static final int[][] KNIGHT_MOVES = {
            {-2, -1}, {-2, 1}, {2, -1}, {2, 1}, {-1, -2}, {-1, 2}, {1, -2}, {1, 2}
    };

    private XiangqiRules() {
    }

    public static int colorOf(int piece) {
        return piece == 0 ? 0 : piece / 10;
    }

    public static int typeOf(int piece) {
        return piece == 0 ? 0 : piece % 10;
    }

    public static boolean inBoard(int row, int col) {
        return row >= 0 && row < ROWS && col >= 0 && col < COLS;
    }

    public static int indexOf(int row, int col) {
        return row * COLS + col;
    }

    public static int rowOf(int index) {
        return index / COLS;
    }

    public static int colOf(int index) {
        return index % COLS;
    }

    public static int[] initialBoard() {
        int[] board = new int[CELLS];
        int[] back = {ROOK, KNIGHT, BISHOP, ADVISOR, KING, ADVISOR, BISHOP, KNIGHT, ROOK};
        for (int col = 0; col < COLS; col++) {
            board[indexOf(0, col)] = BLACK * 10 + back[col];
            board[indexOf(9, col)] = RED * 10 + back[col];
        }
        board[indexOf(2, 1)] = BLACK * 10 + CANNON;
        board[indexOf(2, 7)] = BLACK * 10 + CANNON;
        board[indexOf(7, 1)] = RED * 10 + CANNON;
        board[indexOf(7, 7)] = RED * 10 + CANNON;
        int[] pawnCols = {0, 2, 4, 6, 8};
        for (int col : pawnCols) {
            board[indexOf(3, col)] = BLACK * 10 + PAWN;
            board[indexOf(6, col)] = RED * 10 + PAWN;
        }
        return board;
    }

    private static boolean inPalace(int color, int row, int col) {
        if (col < 3 || col > 5) {
            return false;
        }
        return color == RED ? (row >= 7 && row <= 9) : (row >= 0 && row <= 2);
    }

    /** 己方是否正被攻击（含将帅照面） */
    public static boolean inCheck(int[] board, int color) {
        int king = findKing(board, color);
        if (king < 0) {
            return true;
        }
        int kingRow = rowOf(king);
        int kingCol = colOf(king);
        int enemy = 3 - color;

        // 车、炮、将帅照面：沿四条直线找第一个子，再找第二个子
        for (int[] dir : ORTHO) {
            int row = kingRow + dir[0];
            int col = kingCol + dir[1];
            boolean screened = false;
            while (inBoard(row, col)) {
                int piece = board[indexOf(row, col)];
                if (piece != 0) {
                    int type = typeOf(piece);
                    if (!screened) {
                        if (colorOf(piece) == enemy) {
                            if (type == ROOK) {
                                return true;
                            }
                            if (type == KING && (dir[1] == 0
                                    || Math.abs(row - kingRow) + Math.abs(col - kingCol) == 1)) {
                                return true;
                            }
                        }
                        screened = true;
                    } else {
                        if (colorOf(piece) == enemy && type == CANNON) {
                            return true;
                        }
                        break;
                    }
                }
                row += dir[0];
                col += dir[1];
            }
        }

        // 马：反向找马脚
        for (int[] move : KNIGHT_MOVES) {
            int row = kingRow + move[0];
            int col = kingCol + move[1];
            if (!inBoard(row, col)) {
                continue;
            }
            int piece = board[indexOf(row, col)];
            if (colorOf(piece) != enemy || typeOf(piece) != KNIGHT) {
                continue;
            }
            int legRow = Math.abs(move[0]) == 2 ? row - move[0] / 2 : row;
            int legCol = Math.abs(move[1]) == 2 ? col - move[1] / 2 : col;
            if (board[indexOf(legRow, legCol)] == 0) {
                return true;
            }
        }

        // 兵/卒：正面一步，过河后可以横吃
        int frontRow = enemy == RED ? kingRow + 1 : kingRow - 1;
        if (inBoard(frontRow, kingCol)) {
            int piece = board[indexOf(frontRow, kingCol)];
            if (colorOf(piece) == enemy && typeOf(piece) == PAWN) {
                return true;
            }
        }
        boolean crossed = enemy == RED ? kingRow <= 4 : kingRow >= 5;
        if (crossed) {
            for (int dc : new int[]{-1, 1}) {
                if (!inBoard(kingRow, kingCol + dc)) {
                    continue;
                }
                int piece = board[indexOf(kingRow, kingCol + dc)];
                if (colorOf(piece) == enemy && typeOf(piece) == PAWN) {
                    return true;
                }
            }
        }
        return false;
    }

    public static int findKing(int[] board, int color) {
        int target = color * 10 + KING;
        for (int i = 0; i < CELLS; i++) {
            if (board[i] == target) {
                return i;
            }
        }
        return -1;
    }

    /** 伪合法走法：只管走子规则，不管走完之后自己会不会被将 */
    public static List<Integer> targetsOf(int[] board, int from) {
        List<Integer> out = new ArrayList<>();
        int piece = board[from];
        if (piece == 0) {
            return out;
        }
        int color = colorOf(piece);
        int type = typeOf(piece);
        int row = rowOf(from);
        int col = colOf(from);

        if (type == KING) {
            for (int[] dir : ORTHO) {
                if (inPalace(color, row + dir[0], col + dir[1])) {
                    push(board, out, row + dir[0], col + dir[1], color);
                }
            }
        } else if (type == ADVISOR) {
            for (int[] dir : DIAG) {
                if (inPalace(color, row + dir[0], col + dir[1])) {
                    push(board, out, row + dir[0], col + dir[1], color);
                }
            }
        } else if (type == BISHOP) {
            for (int[] dir : DIAG) {
                int tr = row + dir[0] * 2;
                int tc = col + dir[1] * 2;
                if (!inBoard(tr, tc)) {
                    continue;
                }
                boolean ownSide = color == RED ? tr >= 5 : tr <= 4;
                if (!ownSide) {
                    continue;
                }
                if (board[indexOf(row + dir[0], col + dir[1])] != 0) {
                    continue; // 塞象眼
                }
                push(board, out, tr, tc, color);
            }
        } else if (type == KNIGHT) {
            for (int[] move : KNIGHT_MOVES) {
                int legRow = Math.abs(move[0]) == 2 ? row + move[0] / 2 : row;
                int legCol = Math.abs(move[1]) == 2 ? col + move[1] / 2 : col;
                if (!inBoard(legRow, legCol)) {
                    continue;
                }
                if (board[indexOf(legRow, legCol)] != 0) {
                    continue; // 蹩马腿
                }
                push(board, out, row + move[0], col + move[1], color);
            }
        } else if (type == ROOK) {
            for (int[] dir : ORTHO) {
                int r = row + dir[0];
                int c = col + dir[1];
                while (inBoard(r, c)) {
                    int target = board[indexOf(r, c)];
                    if (target == 0) {
                        out.add(indexOf(r, c));
                    } else {
                        if (colorOf(target) != color) {
                            out.add(indexOf(r, c));
                        }
                        break;
                    }
                    r += dir[0];
                    c += dir[1];
                }
            }
        } else if (type == CANNON) {
            for (int[] dir : ORTHO) {
                int r = row + dir[0];
                int c = col + dir[1];
                boolean screened = false;
                while (inBoard(r, c)) {
                    int target = board[indexOf(r, c)];
                    if (!screened) {
                        if (target == 0) {
                            out.add(indexOf(r, c));
                        } else {
                            screened = true; // 这个子当炮架
                        }
                    } else if (target != 0) {
                        if (colorOf(target) != color) {
                            out.add(indexOf(r, c));
                        }
                        break;
                    }
                    r += dir[0];
                    c += dir[1];
                }
            }
        } else if (type == PAWN) {
            int forward = color == RED ? -1 : 1;
            push(board, out, row + forward, col, color);
            boolean crossed = color == RED ? row <= 4 : row >= 5;
            if (crossed) {
                push(board, out, row, col - 1, color);
                push(board, out, row, col + 1, color);
            }
        }
        return out;
    }

    private static void push(int[] board, List<Integer> out, int row, int col, int color) {
        if (!inBoard(row, col)) {
            return;
        }
        int target = board[indexOf(row, col)];
        if (target == 0 || colorOf(target) != color) {
            out.add(indexOf(row, col));
        }
    }

    /** 完整合法走法，元素为 {from, to}，已过滤「走完自己被将」 */
    public static List<int[]> legalMoves(int[] board, int color) {
        List<int[]> out = new ArrayList<>();
        for (int from = 0; from < CELLS; from++) {
            int piece = board[from];
            if (piece == 0 || colorOf(piece) != color) {
                continue;
            }
            for (int to : targetsOf(board, from)) {
                int captured = board[to];
                board[to] = piece;
                board[from] = 0;
                boolean safe = !inCheck(board, color);
                board[from] = piece;
                board[to] = captured;
                if (safe) {
                    out.add(new int[]{from, to});
                }
            }
        }
        return out;
    }

    public static List<Integer> legalTargetsOf(int[] board, int from) {
        List<Integer> out = new ArrayList<>();
        int piece = board[from];
        if (piece == 0) {
            return out;
        }
        int color = colorOf(piece);
        for (int to : targetsOf(board, from)) {
            int captured = board[to];
            board[to] = piece;
            board[from] = 0;
            boolean safe = !inCheck(board, color);
            board[from] = piece;
            board[to] = captured;
            if (safe) {
                out.add(to);
            }
        }
        return out;
    }

    public static boolean hasLegalMove(int[] board, int color) {
        for (int from = 0; from < CELLS; from++) {
            int piece = board[from];
            if (piece == 0 || colorOf(piece) != color) {
                continue;
            }
            for (int to : targetsOf(board, from)) {
                int captured = board[to];
                board[to] = piece;
                board[from] = 0;
                boolean safe = !inCheck(board, color);
                board[from] = piece;
                board[to] = captured;
                if (safe) {
                    return true;
                }
            }
        }
        return false;
    }

    /** 只用于校验：节点数基准 */
    public static long perft(int[] board, int color, int depth) {
        List<int[]> moves = legalMoves(board, color);
        if (depth <= 1) {
            return moves.size();
        }
        long total = 0;
        for (int[] move : moves) {
            int captured = board[move[1]];
            board[move[1]] = board[move[0]];
            board[move[0]] = 0;
            total += perft(board, 3 - color, depth - 1);
            board[move[0]] = board[move[1]];
            board[move[1]] = captured;
        }
        return total;
    }
}
