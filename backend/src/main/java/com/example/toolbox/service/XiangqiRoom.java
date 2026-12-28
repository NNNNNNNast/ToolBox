package com.example.toolbox.service;

import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 中国象棋公共房间，与五子棋、黑白棋同一套座位与心跳模型。
 *
 * <p>服务端持有权威棋盘：客户端只提交"从第几格走到第几格"，
 * 走法是否合法、是否会被将军、是否绝杀，全部由 {@link XiangqiRules} 计算。
 * 座位 1 执红先手，座位 2 执黑。
 */
@Component
public class XiangqiRoom {

    private static final int CELLS = XiangqiRules.CELLS;
    private static final long SEAT_TTL_MS = 8000L;

    private final int[] board = new int[CELLS];
    private final Seat[] seats = new Seat[3];

    private int turn = XiangqiRules.RED;
    private int winner = 0;
    private int lastFrom = -1;
    private int lastTo = -1;
    private int moves = 0;
    private int capturedRed = 0;
    private int capturedBlack = 0;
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

    public XiangqiRoom() {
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

    public synchronized Map<String, Object> move(String clientId, int from, int to) {
        long now = System.currentTimeMillis();
        sweep(now);

        int seat = seatOf(clientId);
        if (seat == 0) {
            return error("你不在棋盘前");
        }
        seats[seat].lastSeen = now;

        if (winner != 0) {
            return error("本局已结束，重开一局再走");
        }
        if (seats[1] == null || seats[2] == null) {
            return error("还在等对手");
        }
        if (seat != turn) {
            return error("还没轮到你");
        }
        if (from < 0 || from >= CELLS || to < 0 || to >= CELLS) {
            return error("位置不合法");
        }
        int piece = board[from];
        if (piece == 0) {
            return error("这一格没有棋子");
        }
        if (XiangqiRules.colorOf(piece) != seat) {
            return error("那是对方的棋子");
        }
        List<Integer> legal = XiangqiRules.legalTargetsOf(board, from);
        if (!legal.contains(to)) {
            return error(illegalReason(from, to));
        }

        int captured = board[to];
        board[to] = piece;
        board[from] = 0;
        if (captured != 0) {
            if (seat == XiangqiRules.RED) {
                capturedRed++;
            } else {
                capturedBlack++;
            }
        }
        lastFrom = from;
        lastTo = to;
        moves++;

        int opponent = 3 - seat;
        if (!XiangqiRules.hasLegalMove(board, opponent)) {
            winner = seat;
            boolean checked = XiangqiRules.inCheck(board, opponent);
            notice = checked
                    ? name(seat) + "绝杀，本局结束"
                    : name(opponent) + "无子可动（困毙），本局结束";
        } else {
            turn = opponent;
            notice = XiangqiRules.inCheck(board, opponent) ? name(opponent) + "被将军" : "";
        }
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
            return error("你不在棋盘前");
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
        resetBoard("新一局开始，红黑已交换");
        return snapshot(seatOf(clientId), true);
    }

    /** 给用户看的具体原因，比笼统的"非法走法"更好排查 */
    private String illegalReason(int from, int to) {
        int piece = board[from];
        if (!XiangqiRules.targetsOf(board, from).contains(to)) {
            return "这枚棋子不能这样走";
        }
        if (XiangqiRules.inCheck(board, XiangqiRules.colorOf(piece))) {
            return "正在被将军，这一手解不掉";
        }
        return "这步会让自己被将军";
    }

    private static String name(int color) {
        return color == XiangqiRules.RED ? "红方" : "黑方";
    }

    private void resetBoard(String message) {
        System.arraycopy(XiangqiRules.initialBoard(), 0, board, 0, CELLS);
        turn = XiangqiRules.RED;
        winner = 0;
        lastFrom = -1;
        lastTo = -1;
        moves = 0;
        capturedRed = 0;
        capturedBlack = 0;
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
            List<int[]> legalMoves = XiangqiRules.legalMoves(board, turn);
            int[][] packed = new int[legalMoves.size()][];
            for (int i = 0; i < legalMoves.size(); i++) {
                packed[i] = legalMoves.get(i);
            }
            data.put("legal", packed);
        }
        data.put("turn", turn);
        data.put("winner", winner);
        data.put("lastFrom", lastFrom);
        data.put("lastTo", lastTo);
        data.put("moves", moves);
        data.put("seat", seat);
        data.put("waiting", winner == 0 && (seats[1] == null || seats[2] == null));
        data.put("red", seats[1] == null ? null : seats[1].name);
        data.put("black", seats[2] == null ? null : seats[2].name);
        data.put("capturedRed", capturedRed);
        data.put("capturedBlack", capturedBlack);
        // 终局后 turn 仍停在胜方，被将的是败方，所以这里要按 winner 反推
        int sideToCheck = winner == 0 ? turn : 3 - winner;
        data.put("check", XiangqiRules.inCheck(board, sideToCheck));
        data.put("notice", notice);
        return data;
    }

    private Map<String, Object> error(String message) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("error", message);
        return data;
    }
}
