package com.example.toolbox.service;

import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 五子棋公共房间：只有一张桌子，状态全部在内存里。
 *
 * <p>第一个进入的人自动坐黑位，第二个坐白位，第三个人起只能旁观。棋盘与胜负判定都由服务端持有，
 * 客户端只提交"我想落在第几格"，不接受客户端上报的棋盘或结果。
 *
 * <p>线程安全：所有公开方法都用 synchronized 串行化，房间状态量很小（225 个格 + 两个座位），
 * 锁竞争可以忽略。
 */
@Component
public class GomokuRoom {

    /** 棋盘边长，与前端一致 */
    public static final int SIZE = 15;
    private static final int CELLS = SIZE * SIZE;
    /** 座位多久没心跳就视为离开。前端 1 秒轮询一次，容错 8 次请求 */
    private static final long SEAT_TTL_MS = 8000L;
    private static final int[][] DIRECTIONS = {{1, 0}, {0, 1}, {1, 1}, {1, -1}};

    private final int[] board = new int[CELLS];
    /** 下标 1 为黑位、2 为白位，null 表示空座 */
    private final Seat[] seats = new Seat[3];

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

    /**
     * 进入房间：已在座的人保留原座位（刷新页面能接着下），否则分配空位，满员则旁观。
     */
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

        // 上一局已经结束，新的人坐下即开新局
        if (winner != 0) {
            resetBoard("");
        }
        seats[seat] = new Seat(clientId, name, now);
        notice = "";
        version++;
        return snapshot(seat, true);
    }

    /**
     * 落子。所有合法性判断都在这里做：是否在座、是否轮到你、格子是否为空、本局是否已结束。
     */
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

        board[index] = seat;
        lastMove = index;
        moves++;
        notice = "";

        if (isWin(index, seat)) {
            winner = seat;
        } else if (moves == CELLS) {
            winner = -1;
        } else {
            turn = seat == 1 ? 2 : 1;
        }
        version++;
        return snapshot(seat, true);
    }

    /**
     * 轮询。客户端带上自己看过的版本号，没变化时只回轻量元数据，省掉 225 个数字。
     */
    public synchronized Map<String, Object> state(String clientId, int sinceVersion) {
        long now = System.currentTimeMillis();
        sweep(now);

        int seat = seatOf(clientId);
        if (seat != 0) {
            seats[seat].lastSeen = now;
        }
        return snapshot(seat, sinceVersion != version);
    }

    /**
     * 主动离座。正常关页面不依赖这个，靠心跳超时兜底。
     */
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

    /**
     * 再来一局。只在双方都同意的前提下有意义，这里按"对局已结束才允许"处理，
     * 避免有人在中途点按钮破坏棋局。重开时黑白交换，连下两局才公平。
     */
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
        // 交换座位后原来的 seat 号已经指向对手，按 clientId 重新定位
        return snapshot(seatOf(clientId), true);
    }

    /** 清理超时座位；对局中有人掉线就把本局作废，避免棋局卡死 */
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

    private void resetBoard(String message) {
        for (int i = 0; i < CELLS; i++) {
            board[i] = 0;
        }
        turn = 1;
        winner = 0;
        lastMove = -1;
        moves = 0;
        notice = message;
        version++;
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

    private boolean isWin(int index, int color) {
        int row = index / SIZE;
        int col = index % SIZE;
        for (int[] dir : DIRECTIONS) {
            int total = 1;
            for (int sign = 1; sign >= -1; sign -= 2) {
                int r = row + dir[0] * sign;
                int c = col + dir[1] * sign;
                while (r >= 0 && r < SIZE && c >= 0 && c < SIZE && board[r * SIZE + c] == color) {
                    total++;
                    r += dir[0] * sign;
                    c += dir[1] * sign;
                }
            }
            if (total >= 5) {
                return true;
            }
        }
        return false;
    }

    private Map<String, Object> snapshot(int seat, boolean full) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("version", version);
        data.put("changed", full);
        if (full) {
            int[] copy = new int[CELLS];
            System.arraycopy(board, 0, copy, 0, CELLS);
            data.put("board", copy);
        }
        data.put("turn", turn);
        data.put("winner", winner);
        data.put("lastMove", lastMove);
        data.put("moves", moves);
        data.put("seat", seat);
        data.put("waiting", winner == 0 && (seats[1] == null || seats[2] == null));
        data.put("black", seats[1] == null ? null : seats[1].name);
        data.put("white", seats[2] == null ? null : seats[2].name);
        data.put("notice", notice);
        return data;
    }

    private Map<String, Object> error(String message) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("error", message);
        return data;
    }
}
