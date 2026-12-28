package com.example.toolbox.service;

import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 黑白棋（翻转棋）公共房间，与五子棋同一套座位与心跳模型。
 *
 * <p>服务端持有权威棋盘：客户端只提交"想落在第几格"，是否有夹子、能翻哪几颗、轮到谁、是否要跳过，
 * 全部由这里算。棋盘坐标 index = row * 8 + col。
 */
@Component
public class OthelloRoom {

    public static final int SIZE = 8;
    private static final int CELLS = SIZE * SIZE;
    private static final long SEAT_TTL_MS = 8000L;
    private static final int[][] DIRECTIONS = {
            {-1, 0}, {1, 0}, {0, -1}, {0, 1}, {-1, -1}, {-1, 1}, {1, -1}, {1, 1}
    };

    private final int[] board = new int[CELLS];
    private final Seat[] seats = new Seat[3];
    private final List<Integer> lastFlips = new ArrayList<>();

    private int turn = 1;
    private int winner = 0;
    private int lastMove = -1;
    private int moves = 0;
    private int version = 0;
    private String notice = "";

    private static final class Seat {
        private String clientId;
        private String name;
        private long lastSeen;

        private Seat(String clientId, String name, long lastSeen) {
            this.clientId = clientId;
            this.name = name;
            this.lastSeen = lastSeen;
        }
    }

    public OthelloRoom() {
        resetBoard("");
        version = 0;
    }

    public synchronized Map<String, Object> enter(String clientId, String name) {
        long now = System.currentTimeMillis();
        sweep(now);

        int seat = seatOf(clientId);
        if (seat != 0) {
            seats[seat].name = name;
            seats[seat].lastSeen = now;
            return snapshot(seat, true);
        }

        seat = seats[1] == null ? 1 : (seats[2] == null ? 2 : 0);
        if (seat == 0) {
            return snapshot(0, true);
        }
        if (winner != 0) {
            resetBoard("");
        }
        seats[seat] = new Seat(clientId, name, now);
        notice = "";
        version++;
        return snapshot(seat, true);
    }

    public synchronized Map<String, Object> move(String clientId, int index) {
        long now = System.currentTimeMillis();
        sweep(now);

        int seat = seatOf(clientId);
        if (seat == 0) {
            return error("你不在牌桌上");
        }
        seats[seat].lastSeen = now;

        if (winner != 0) {
            return error("本局已结束");
        }
        if (seats[1] == null || seats[2] == null) {
            return error("还在等对手");
        }
        if (seat != turn) {
            return error("还没轮到你");
        }
        if (index < 0 || index >= CELLS) {
            return error("位置不合法");
        }
        if (board[index] != 0) {
            return error("这里已经有棋子了");
        }

        List<Integer> flips = flipsAt(index, seat);
        if (flips.isEmpty()) {
            return error("这一格夹不住对方的棋子");
        }

        board[index] = seat;
        for (int cell : flips) {
            board[cell] = seat;
        }
        lastFlips.clear();
        lastFlips.addAll(flips);
        lastMove = index;
        moves++;
        notice = "";
        advance();
        version++;
        return snapshot(seat, true);
    }

    public synchronized Map<String, Object> state(String clientId, int sinceVersion) {
        long now = System.currentTimeMillis();
        sweep(now);

        int seat = seatOf(clientId);
        if (seat != 0) {
            seats[seat].lastSeen = now;
        }
        return snapshot(seat, sinceVersion != version);
    }

    public synchronized Map<String, Object> leave(String clientId) {
        int seat = seatOf(clientId);
        if (seat != 0) {
            seats[seat] = null;
            version++;
            if (winner == 0 && moves > 0) {
                resetBoard("对手已离开，本局作废");
            }
        }
        return snapshot(0, true);
    }

    public synchronized Map<String, Object> restart(String clientId) {
        long now = System.currentTimeMillis();
        sweep(now);

        int seat = seatOf(clientId);
        if (seat == 0) {
            return error("你不在牌桌上");
        }
        seats[seat].lastSeen = now;
        if (winner == 0 && moves > 0) {
            return error("对局进行中，分出胜负后再开");
        }
        if (seats[1] != null && seats[2] != null) {
            Seat swap = seats[1];
            seats[1] = seats[2];
            seats[2] = swap;
        }
        resetBoard("新一局开始，黑白已交换");
        return snapshot(seatOf(clientId), true);
    }

    /** 落子后推进回合：对方无处可落则跳过，双方都无处可落则结算 */
    private void advance() {
        int other = turn == 1 ? 2 : 1;
        if (!legalMoves(other).isEmpty()) {
            turn = other;
            return;
        }
        if (!legalMoves(turn).isEmpty()) {
            notice = name(other) + "无处可落，跳过一手";
            return;
        }
        int black = count(1);
        int white = count(2);
        winner = black > white ? 1 : (white > black ? 2 : -1);
        notice = "双方都无处可落，本局结束";
    }

    /** 落在 index 能夹住并翻转的对方棋子，空表示这不是合法落点 */
    private List<Integer> flipsAt(int index, int color) {
        List<Integer> result = new ArrayList<>();
        if (board[index] != 0) {
            return result;
        }
        int row = index / SIZE;
        int col = index % SIZE;
        for (int[] dir : DIRECTIONS) {
            List<Integer> line = new ArrayList<>();
            int r = row + dir[0];
            int c = col + dir[1];
            while (inside(r, c) && board[r * SIZE + c] == 3 - color) {
                line.add(r * SIZE + c);
                r += dir[0];
                c += dir[1];
            }
            if (!line.isEmpty() && inside(r, c) && board[r * SIZE + c] == color) {
                result.addAll(line);
            }
        }
        return result;
    }

    private List<Integer> legalMoves(int color) {
        List<Integer> legal = new ArrayList<>();
        for (int i = 0; i < CELLS; i++) {
            if (board[i] == 0 && !flipsAt(i, color).isEmpty()) {
                legal.add(i);
            }
        }
        return legal;
    }

    private static boolean inside(int r, int c) {
        return r >= 0 && r < SIZE && c >= 0 && c < SIZE;
    }

    private int count(int color) {
        int total = 0;
        for (int cell : board) {
            if (cell == color) {
                total++;
            }
        }
        return total;
    }

    private static String name(int color) {
        return color == 1 ? "黑方" : "白方";
    }

    private void resetBoard(String message) {
        Arrays.fill(board, 0);
        // 标准开局：d4 白、e4 黑、d5 黑、e5 白，黑先手
        board[27] = 2;
        board[28] = 1;
        board[35] = 1;
        board[36] = 2;
        turn = 1;
        winner = 0;
        lastMove = -1;
        lastFlips.clear();
        moves = 0;
        notice = message;
        version++;
    }

    private void sweep(long now) {
        boolean dropped = false;
        for (int i = 1; i <= 2; i++) {
            if (seats[i] != null && now - seats[i].lastSeen > SEAT_TTL_MS) {
                seats[i] = null;
                dropped = true;
            }
        }
        if (!dropped) {
            return;
        }
        if (winner == 0 && moves > 0) {
            resetBoard("对手掉线，本局作废");
        } else {
            version++;
            notice = "对手已离开";
        }
    }

    private int seatOf(String clientId) {
        if (clientId == null || clientId.isEmpty()) {
            return 0;
        }
        for (int i = 1; i <= 2; i++) {
            if (seats[i] != null && clientId.equals(seats[i].clientId)) {
                return i;
            }
        }
        return 0;
    }

    private Map<String, Object> snapshot(int seat, boolean full) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("version", version);
        data.put("changed", full);
        if (full) {
            int[] copy = new int[CELLS];
            System.arraycopy(board, 0, copy, 0, CELLS);
            data.put("board", copy);
            data.put("legal", legalMoves(turn).stream().mapToInt(Integer::intValue).toArray());
        }
        data.put("turn", turn);
        data.put("winner", winner);
        data.put("lastMove", lastMove);
        data.put("lastFlips", lastFlips.stream().mapToInt(Integer::intValue).toArray());
        data.put("moves", moves);
        data.put("seat", seat);
        data.put("waiting", winner == 0 && (seats[1] == null || seats[2] == null));
        data.put("black", seats[1] == null ? null : seats[1].name);
        data.put("white", seats[2] == null ? null : seats[2].name);
        data.put("blackCount", count(1));
        data.put("whiteCount", count(2));
        data.put("notice", notice);
        return data;
    }

    private Map<String, Object> error(String message) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("error", message);
        return data;
    }
}
