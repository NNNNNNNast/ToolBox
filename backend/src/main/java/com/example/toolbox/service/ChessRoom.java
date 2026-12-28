package com.example.toolbox.service;

import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static com.example.toolbox.service.ChessRules.WHITE;
import static com.example.toolbox.service.ChessRules.BLACK;

/**
 * 国际象棋公共房间：座位 1 执白先手，座位 2 执黑。
 *
 * <p>服务端持有权威棋盘、易位权限与过路兵目标格；客户端只提交 from/to/promo，
 * 走法是否在合法集合内、是否将军、是否终局全部由 {@link ChessRules} 判定。
 * 快照按 version 区分全量与增量：版本未变时不下发棋盘与合法着法。
 */
@Component
public class ChessRoom {

    private static final long SEAT_TTL_MS = 8000L;

    private final Seat[] seats = new Seat[3];
    private ChessRules.State game = ChessRules.initialState();
    private int[] lastMove = null;
    private String lastMoveText = "";
    private int moves = 0;
    private int version = 0;
    private String notice = "";

    private static final class Seat {
        private final String clientId;
        private String name;
        private long lastSeen;

        private Seat(String clientId, String name, long lastSeen) {
            this.clientId = clientId;
            this.name = name;
            this.lastSeen = lastSeen;
        }
    }

    public ChessRoom() {
        resetBoard("");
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
        if (game.winner != 0 || moves > 0) {
            resetBoard("");
        }
        seats[seat] = new Seat(clientId, name, now);
        notice = "";
        version++;
        return snapshot(seat, true);
    }

    public synchronized Map<String, Object> move(String clientId, int from, int to, int promo) {
        long now = System.currentTimeMillis();
        sweep(now);

        int seat = seatOf(clientId);
        if (seat == 0) return error("你不在棋桌旁");
        seats[seat].lastSeen = now;

        if (game.winner != 0) return error("本局已结束");
        if (seats[1] == null || seats[2] == null) return error("还在等对手");
        if (seat != game.turn) return error("还没轮到你");
        if (from < 0 || from >= 64 || to < 0 || to >= 64) return error("格子位置不合法");

        int[] wanted = new int[]{from, to, promo};
        boolean found = false;
        for (int[] legal : ChessRules.legalMoves(game)) {
            if (legal[0] == wanted[0] && legal[1] == wanted[1] && legal[2] == wanted[2]) {
                found = true;
                break;
            }
        }
        if (!found) {
            if (promo == 0) {
                for (int[] legal : ChessRules.legalMoves(game)) {
                    if (legal[0] == from && legal[1] == to && legal[2] != 0) {
                        return error("兵到底线必须选择升变的棋子");
                    }
                }
            }
            return error("这一步不合法");
        }

        lastMoveText = ChessRules.moveText(wanted);
        ChessRules.State next = ChessRules.advanceState(game, wanted);
        game = next;
        lastMove = wanted.clone();
        moves++;
        notice = describeResult();
        version++;
        return snapshot(seat, true);
    }

    public synchronized Map<String, Object> state(String clientId, int sinceVersion) {
        long now = System.currentTimeMillis();
        sweep(now);

        int seat = seatOf(clientId);
        if (seat != 0) seats[seat].lastSeen = now;
        return snapshot(seat, sinceVersion != version);
    }

    public synchronized Map<String, Object> restart(String clientId) {
        long now = System.currentTimeMillis();
        sweep(now);

        int seat = seatOf(clientId);
        if (seat == 0) return error("你不在棋桌旁");
        seats[seat].lastSeen = now;
        if (game.winner == 0 && moves > 0) return error("对局进行中，分出胜负后再开");

        if (seats[1] != null && seats[2] != null) {
            Seat swap = seats[1];
            seats[1] = seats[2];
            seats[2] = swap;
        }
        resetBoard("新一局开始，黑白已交换");
        return snapshot(seatOf(clientId), true);
    }

    public synchronized Map<String, Object> leave(String clientId) {
        int seat = seatOf(clientId);
        if (seat != 0) {
            seats[seat] = null;
            version++;
            if (game.winner == 0 && moves > 0) {
                resetBoard("对手已离开，本局作废");
            }
        }
        return snapshot(0, true);
    }

    private String describeResult() {
        if (game.winner == 0) return "";
        if (game.winner == 3) return "本局和棋";
        return game.winner == WHITE ? "白方胜" : "黑方胜";
    }

    private void resetBoard(String message) {
        game = ChessRules.initialState();
        lastMove = null;
        lastMoveText = "";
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
        if (!dropped) return;
        if (game.winner == 0 && moves > 0) {
            resetBoard("对手掉线，本局作废");
        } else {
            version++;
            notice = "对手已离开";
        }
    }

    private int seatOf(String clientId) {
        if (clientId == null || clientId.isEmpty()) return 0;
        for (int i = 1; i <= 2; i++) {
            if (seats[i] != null && clientId.equals(seats[i].clientId)) return i;
        }
        return 0;
    }

    private Map<String, Object> snapshot(int seat, boolean full) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("version", version);
        data.put("changed", full);
        if (full) {
            data.put("board", game.board.clone());
            List<int[]> moves = ChessRules.legalMoves(game);
            int[][] packed = new int[moves.size()][];
            for (int i = 0; i < moves.size(); i++) packed[i] = moves.get(i);
            data.put("legal", packed);
            data.put("lastMove", lastMove == null ? null : lastMove.clone());
        }
        data.put("turn", game.turn);
        data.put("winner", game.winner);
        data.put("castling", game.castling);
        data.put("ep", game.ep);
        data.put("halfmove", game.halfmove);
        data.put("fullmove", game.fullmove);
        data.put("lastMoveText", lastMoveText);
        data.put("moves", moves);
        data.put("seat", seat);
        data.put("waiting", game.winner == 0 && (seats[1] == null || seats[2] == null));
        data.put("white", seats[1] == null ? null : seats[1].name);
        data.put("black", seats[2] == null ? null : seats[2].name);
        data.put("check", game.winner == 0
                && ChessRules.inCheck(game, game.turn));
        data.put("notice", notice);
        return data;
    }

    private static Map<String, Object> error(String message) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("error", message);
        return data;
    }
}
