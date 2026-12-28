package com.example.toolbox.service;

import org.springframework.stereotype.Component;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Random;

/**
 * 斗地主公共房间：3 个座位，服务端持有全部手牌，只把请求者自己的手牌下发。
 *
 * <p>流程：三人到齐自动发牌 → 依次叫地主（全不叫则重发）→ 其余两人可抢地主（每次抢翻倍）→
 * 地主先出牌 → 两人不出则上家重新领出。叫地主或首出前可明牌翻倍，炸弹与王炸翻倍，春天/反春再翻一倍。
 */
@Component
public class DoudizhuRoom {

    private static final int SEATS = 3;
    private static final int HAND_SIZE = 17;
    private static final long SEAT_TTL_MS = 8000L;

    private static final int PHASE_WAITING = 0;
    private static final int PHASE_BIDDING = 1;
    private static final int PHASE_PLAYING = 2;
    private static final int PHASE_OVER = 3;

    private final Seat[] seats = new Seat[SEATS + 1];
    private final int[][] hands = new int[SEATS + 1][HAND_SIZE];
    private final int[] handSizes = new int[SEATS + 1];
    private final int[] playedCount = new int[SEATS + 1];
    private final int[] bottom = new int[3];
    private final boolean[] revealed = new boolean[SEATS + 1];
    private final Random random = new Random();

    private int phase = PHASE_WAITING;
    private int turn = 1;
    private int landlord = 0;
    private int startSeat = 1;
    private int bidCount = 0;
    private int robCount = 0;
    private boolean calling = true;
    private int passCount = 0;
    private int lastPlayer = 0;
    private int[] lastCards = new int[0];
    private DoudizhuRules.Combo currentCombo = null;
    private int multiplier = 1;
    private int winner = 0;      // 0 未结束，1 地主胜，2 农民胜
    private int winningSeat = 0;
    private boolean bottomRevealed = false;
    private String notice = "";
    private int version = 0;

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

    public synchronized Map<String, Object> enter(String clientId, String name) {
        long now = System.currentTimeMillis();
        sweep(now);

        int seat = seatOf(clientId);
        if (seat != 0) {
            seats[seat].name = name;
            seats[seat].lastSeen = now;
            return snapshot(seat, true);
        }

        seat = 0;
        for (int i = 1; i <= SEATS; i++) {
            if (seats[i] == null) {
                seat = i;
                break;
            }
        }
        if (seat == 0) {
            return snapshot(0, true);
        }

        if (phase == PHASE_OVER) {
            resetToWaiting("有人加入，准备重新发牌");
        }
        seats[seat] = new Seat(clientId, name, now);
        version++;
        if (phase == PHASE_WAITING && allSeated()) {
            startBidding();
            notice = "三人到齐，开始叫地主";
        } else {
            notice = "已入座，等待其他人加入";
        }
        return snapshot(seat, true);
    }

    public synchronized Map<String, Object> bid(String clientId, int want) {
        long now = System.currentTimeMillis();
        sweep(now);

        int seat = seatOf(clientId);
        if (seat == 0) {
            return error("你不在牌桌上");
        }
        seats[seat].lastSeen = now;
        if (phase != PHASE_BIDDING) {
            return error("现在不是叫/抢地主阶段");
        }
        if (turn != seat) {
            return error(calling ? "还没轮到你叫地主" : "还没轮到你抢地主");
        }
        if (want != 0 && want != 1) {
            return error("出价参数不合法");
        }

        if (calling) {
            if (want == 1) {
                landlord = seat;
                calling = false;
                robCount = 0;
                turn = next(seat);
                notice = nameOf(seat) + "叫地主，等待其他人抢地主";
            } else {
                bidCount++;
                if (bidCount >= SEATS) {
                    startSeat = next(startSeat);
                    startBidding();
                    notice = "三人都不叫，重新发牌";
                } else {
                    turn = next(seat);
                    notice = nameOf(seat) + "不叫";
                }
            }
        } else {
            robCount++;
            if (want == 1) {
                landlord = seat;
                multiplier *= 2;
                notice = nameOf(seat) + "抢地主，倍数 ×2";
            } else {
                notice = nameOf(seat) + "不抢";
            }
            if (robCount >= SEATS - 1) {
                int[] withBottom = Arrays.copyOf(hands[landlord], HAND_SIZE + bottom.length);
                System.arraycopy(bottom, 0, withBottom, HAND_SIZE, bottom.length);
                hands[landlord] = DoudizhuRules.sorted(withBottom);
                handSizes[landlord] += bottom.length;
                bottomRevealed = true;
                phase = PHASE_PLAYING;
                turn = landlord;
                notice = nameOf(landlord) + "当了地主，底牌已亮出"
                        + (multiplier > 1 ? "，当前 " + multiplier + " 倍" : "");
            } else {
                turn = next(seat);
            }
        }
        version++;
        return snapshot(seat, true);
    }

    public synchronized Map<String, Object> reveal(String clientId) {
        long now = System.currentTimeMillis();
        sweep(now);

        int seat = seatOf(clientId);
        if (seat == 0) {
            return error("你不在牌桌上");
        }
        seats[seat].lastSeen = now;
        if (phase != PHASE_BIDDING && phase != PHASE_PLAYING) {
            return error("现在不能明牌");
        }
        if (turn != seat) {
            return error("还没轮到你明牌");
        }
        if (revealed[seat]) {
            return error("你已经明过牌了");
        }
        for (int i = 1; i <= SEATS; i++) {
            if (playedCount[i] > 0) {
                return error("已经出过牌，不能明牌");
            }
        }
        revealed[seat] = true;
        multiplier *= 2;
        version++;
        notice = nameOf(seat) + "明牌，倍数 ×2";
        return snapshot(seat, true);
    }

    public synchronized Map<String, Object> play(String clientId, int[] cards) {
        long now = System.currentTimeMillis();
        sweep(now);

        int seat = seatOf(clientId);
        if (seat == 0) {
            return error("你不在牌桌上");
        }
        seats[seat].lastSeen = now;
        if (phase != PHASE_PLAYING) {
            return error("现在不是出牌阶段");
        }
        if (turn != seat) {
            return error("还没轮到你出牌");
        }
        if (cards == null || cards.length == 0) {
            return error("请先选牌");
        }

        boolean[] picked = new boolean[DoudizhuRules.DECK_SIZE];
        for (int card : cards) {
            if (card < 0 || card >= DoudizhuRules.DECK_SIZE) {
                return error("有牌不存在");
            }
            if (picked[card]) {
                return error("同一张牌只能选一次");
            }
            picked[card] = true;
            boolean inHand = false;
            for (int i = 0; i < handSizes[seat]; i++) {
                if (hands[seat][i] == card) {
                    inHand = true;
                    break;
                }
            }
            if (!inHand) {
                return error("手里没有这张牌");
            }
        }

        DoudizhuRules.Combo combo = DoudizhuRules.parse(cards);
        if (combo == null) {
            return error("这不是合法的牌型");
        }
        if (!DoudizhuRules.beats(currentCombo, combo)) {
            return error("压不过上家的牌");
        }

        int remaining = 0;
        for (int i = 0; i < handSizes[seat]; i++) {
            int card = hands[seat][i];
            if (!picked[card]) {
                hands[seat][remaining++] = card;
            }
        }
        handSizes[seat] = remaining;
        playedCount[seat]++;
        if (combo.getType() == DoudizhuRules.BOMB || combo.getType() == DoudizhuRules.ROCKET) {
            multiplier *= 2;
        }

        lastCards = DoudizhuRules.sorted(cards);
        currentCombo = combo;
        lastPlayer = seat;
        passCount = 0;
        notice = "";
        if (remaining == 0) {
            finish(seat);
        } else {
            turn = next(seat);
        }
        version++;
        return snapshot(seat, true);
    }

    public synchronized Map<String, Object> pass(String clientId) {
        long now = System.currentTimeMillis();
        sweep(now);

        int seat = seatOf(clientId);
        if (seat == 0) {
            return error("你不在牌桌上");
        }
        seats[seat].lastSeen = now;
        if (phase != PHASE_PLAYING) {
            return error("现在不是出牌阶段");
        }
        if (turn != seat) {
            return error("还没轮到你");
        }
        if (currentCombo == null) {
            return error("你是这一轮首发，必须出牌");
        }

        passCount++;
        if (passCount >= 2) {
            currentCombo = null;
            lastCards = new int[0];
            passCount = 0;
            turn = lastPlayer;
            notice = nameOf(lastPlayer) + "重新出牌";
        } else {
            turn = next(seat);
            notice = nameOf(seat) + "不出";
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

    public synchronized Map<String, Object> restart(String clientId) {
        long now = System.currentTimeMillis();
        sweep(now);
        int seat = seatOf(clientId);
        if (seat == 0) {
            return error("你不在牌桌上");
        }
        seats[seat].lastSeen = now;
        if (phase == PHASE_PLAYING || phase == PHASE_BIDDING) {
            return error("对局进行中，打完这局再重开");
        }
        if (!allSeated()) {
            return error("三人到齐才能开局");
        }
        startSeat = next(startSeat);
        startBidding();
        notice = "新一局开始，由" + nameOf(startSeat) + "先叫地主";
        version++;
        return snapshot(seat, true);
    }

    public synchronized Map<String, Object> leave(String clientId) {
        int seat = seatOf(clientId);
        if (seat == 0) {
            return Map.of("left", false);
        }
        seats[seat] = null;
        if (phase != PHASE_WAITING) {
            resetToWaiting("有人离开，本局作废");
        } else {
            version++;
            notice = nameOf(seat) + "已离开";
        }
        return Map.of("left", true, "version", version);
    }

    private void startBidding() {
        int[] deck = new int[DoudizhuRules.DECK_SIZE];
        for (int i = 0; i < deck.length; i++) {
            deck[i] = i;
        }
        for (int i = deck.length - 1; i > 0; i--) {
            int j = random.nextInt(i + 1);
            int swap = deck[i];
            deck[i] = deck[j];
            deck[j] = swap;
        }
        for (int seat = 1; seat <= SEATS; seat++) {
            int[] dealt = Arrays.copyOfRange(deck, (seat - 1) * HAND_SIZE, seat * HAND_SIZE);
            hands[seat] = DoudizhuRules.sorted(dealt);
            handSizes[seat] = HAND_SIZE;
            playedCount[seat] = 0;
        }
        System.arraycopy(deck, 51, bottom, 0, 3);

        phase = PHASE_BIDDING;
        turn = startSeat;
        landlord = 0;
        bidCount = 0;
        robCount = 0;
        calling = true;
        passCount = 0;
        lastPlayer = 0;
        lastCards = new int[0];
        currentCombo = null;
        multiplier = 1;
        winner = 0;
        winningSeat = 0;
        bottomRevealed = false;
        Arrays.fill(revealed, false);
        notice = "发牌完成，依次叫地主";
    }

    private void finish(int seat) {
        winner = seat == landlord ? 1 : 2;
        winningSeat = seat;
        phase = PHASE_OVER;
        boolean spring = false;
        if (winner == 1) {
            spring = true;
            for (int other = 1; other <= SEATS; other++) {
                if (other != landlord && playedCount[other] > 0) {
                    spring = false;
                }
            }
        } else if (playedCount[landlord] == 1) {
            spring = true;
        }
        if (spring) {
            multiplier *= 2;
        }
        notice = (winner == 1 ? "地主" : "农民") + "获胜"
                + (spring ? (winner == 1 ? "，春天翻倍" : "，反春翻倍") : "");
    }

    private void resetToWaiting(String message) {
        phase = PHASE_WAITING;
        for (int seat = 1; seat <= SEATS; seat++) {
            handSizes[seat] = 0;
            playedCount[seat] = 0;
        }
        turn = 1;
        landlord = 0;
        bidCount = 0;
        robCount = 0;
        calling = true;
        passCount = 0;
        lastPlayer = 0;
        lastCards = new int[0];
        currentCombo = null;
        multiplier = 1;
        winner = 0;
        winningSeat = 0;
        bottomRevealed = false;
        Arrays.fill(revealed, false);
        notice = message;
        version++;
    }

    private void sweep(long now) {
        boolean dropped = false;
        for (int seat = 1; seat <= SEATS; seat++) {
            if (seats[seat] != null && now - seats[seat].lastSeen > SEAT_TTL_MS) {
                seats[seat] = null;
                dropped = true;
            }
        }
        if (!dropped) {
            return;
        }
        if (phase != PHASE_WAITING) {
            resetToWaiting("有人掉线，本局作废");
        } else {
            version++;
        }
    }

    private boolean allSeated() {
        return seats[1] != null && seats[2] != null && seats[3] != null;
    }

    private int seatOf(String clientId) {
        if (clientId == null || clientId.isEmpty()) {
            return 0;
        }
        for (int seat = 1; seat <= SEATS; seat++) {
            if (seats[seat] != null && clientId.equals(seats[seat].clientId)) {
                return seat;
            }
        }
        return 0;
    }

    private static int next(int seat) {
        return seat == SEATS ? 1 : seat + 1;
    }

    private String nameOf(int seat) {
        return seats[seat] == null ? "玩家" + seat : seats[seat].name;
    }

    private Map<String, Object> snapshot(int seat, boolean full) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("version", version);
        data.put("changed", full);
        data.put("phase", phase);
        data.put("waiting", phase == PHASE_WAITING);
        data.put("seat", seat);
        data.put("turn", turn);
        data.put("landlord", landlord);
        data.put("calling", calling);
        data.put("players", new String[]{nameOf(1), nameOf(2), nameOf(3)});
        data.put("handCount", new int[]{handSizes[1], handSizes[2], handSizes[3]});
        data.put("playedCount", Arrays.copyOf(playedCount, SEATS + 1));
        data.put("revealed", revealed.clone());
        data.put("bottomRevealed", bottomRevealed);
        data.put("passCount", passCount);
        data.put("lastPlayer", lastPlayer);
        data.put("multiplier", multiplier);
        data.put("winner", winner);
        data.put("winningSeat", winningSeat);
        data.put("notice", notice);
        if (full) {
            data.put("hand", seat >= 1 && seat <= SEATS
                    ? Arrays.copyOf(hands[seat], handSizes[seat]) : new int[0]);
            data.put("bottom", bottomRevealed ? bottom.clone() : new int[0]);
            data.put("lastCards", lastCards.clone());
            int[][] visibleHands = new int[SEATS + 1][];
            visibleHands[0] = new int[0];
            for (int i = 1; i <= SEATS; i++) {
                visibleHands[i] = revealed[i] ? Arrays.copyOf(hands[i], handSizes[i]) : new int[0];
            }
            data.put("revealedHands", visibleHands);
        }
        return data;
    }

    private static Map<String, Object> error(String message) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("error", message);
        return data;
    }
}
