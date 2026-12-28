package com.example.toolbox.service;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * 斗地主牌型判定与比较。
 *
 * <p>纯静态、无状态，便于脱离 Spring 容器做用例比对；前端 {@code doudizhuRules.js}
 * 是与本类一一对应的镜像实现，两侧必须保持同一套判定结果。
 *
 * <p>牌编码：
 * <ul>
 *   <li>0..51 普通牌：suit = card / 13（0 黑桃、1 红心、2 梅花、3 方块），点数值 = card % 13 + 3</li>
 *   <li>52 小王、53 大王，点数值分别记 16、17</li>
 * </ul>
 * 点数值 3..15 对应 3..K、A、2，因此 2 比 A 大、王最大，与斗地主的大小顺序一致。
 */
public final class DoudizhuRules {

    public static final int DECK_SIZE = 54;

    public static final int INVALID = 0;
    public static final int SINGLE = 1;
    public static final int PAIR = 2;
    public static final int TRIPLE = 3;
    public static final int TRIPLE_ONE = 4;
    public static final int TRIPLE_PAIR = 5;
    public static final int STRAIGHT = 6;
    public static final int PAIR_STRAIGHT = 7;
    public static final int PLANE = 8;
    public static final int FOUR_TWO = 9;
    public static final int BOMB = 10;
    public static final int ROCKET = 11;
    public static final int PLANE_ONE = 12;
    public static final int PLANE_PAIR = 13;
    public static final int FOUR_TWO_PAIR = 14;

    /** 顺子、连对、飞机能取到的最大点数值（A），2 与王不能连 */
    private static final int MAX_CHAIN_VALUE = 14;

    private DoudizhuRules() {
    }

    /** 一张牌的点数值：3..15 为 3..2，16 小王，17 大王 */
    public static int value(int card) {
        if (card == 52) {
            return 16;
        }
        if (card == 53) {
            return 17;
        }
        return card % 13 + 3;
    }

    /** 花色下标：0..3，王牌返回 4 */
    public static int suit(int card) {
        return card >= 52 ? 4 : card / 13;
    }

    /** 按点数从大到小、同点数按花色排序，返回新数组 */
    public static int[] sorted(int[] cards) {
        Integer[] boxed = new Integer[cards.length];
        for (int i = 0; i < cards.length; i++) {
            boxed[i] = cards[i];
        }
        Arrays.sort(boxed, (a, b) -> {
            int cmp = Integer.compare(value(b), value(a));
            return cmp != 0 ? cmp : Integer.compare(suit(a), suit(b));
        });
        int[] result = new int[cards.length];
        for (int i = 0; i < cards.length; i++) {
            result[i] = boxed[i];
        }
        return result;
    }

    /** 判定的结果：类型 + 比较主值 + 连张数 */
    public static final class Combo {
        private final int type;
        private final int mainValue;
        private final int chain;

        public Combo(int type, int mainValue, int chain) {
            this.type = type;
            this.mainValue = mainValue;
            this.chain = chain;
        }

        public int getType() {
            return type;
        }

        public int getMainValue() {
            return mainValue;
        }

        public int getChain() {
            return chain;
        }

        public boolean isValid() {
            return type != INVALID;
        }
    }

    /**
     * 识别一手牌。返回 null 表示不是合法牌型。
     *
     * <p>已支持：单张、对子、三张、三带一、三带二、顺子（≥5）、连对（≥3 对）、
     * 飞机（连续三张）、飞机带单、飞机带对、四带二、四带两对、炸弹、王炸。
     */
    public static Combo parse(int[] cards) {
        if (cards == null || cards.length == 0) {
            return null;
        }
        int[] count = new int[18];
        for (int card : cards) {
            if (card < 0 || card >= DECK_SIZE) {
                return null;
            }
            count[value(card)]++;
        }
        int n = cards.length;

        // 王炸：两张王，且不是同一张
        if (n == 2 && count[16] == 1 && count[17] == 1) {
            return new Combo(ROCKET, 17, 1);
        }

        List<Integer> singles = new ArrayList<>();
        List<Integer> pairs = new ArrayList<>();
        List<Integer> triples = new ArrayList<>();
        List<Integer> quads = new ArrayList<>();
        for (int v = 3; v <= 17; v++) {
            switch (count[v]) {
                case 1 -> singles.add(v);
                case 2 -> pairs.add(v);
                case 3 -> triples.add(v);
                case 4 -> quads.add(v);
                default -> {
                    // 0 或超过 4 张（后者只可能是同点数值重复的非法输入）都不参与分类
                }
            }
        }

        if (n == 1) {
            return new Combo(SINGLE, singles.get(0), 1);
        }
        if (n == 2 && pairs.size() == 1) {
            return new Combo(PAIR, pairs.get(0), 1);
        }
        if (n == 3 && triples.size() == 1) {
            return new Combo(TRIPLE, triples.get(0), 1);
        }
        if (n == 4 && quads.size() == 1) {
            return new Combo(BOMB, quads.get(0), 1);
        }
        if (n == 4 && triples.size() == 1 && singles.size() == 1) {
            return new Combo(TRIPLE_ONE, triples.get(0), 1);
        }
        if (n == 5 && triples.size() == 1 && pairs.size() == 1) {
            return new Combo(TRIPLE_PAIR, triples.get(0), 1);
        }
        // 四带二：四张 + 任意两张单牌（两张不能是同一点数的对子，否则应写成四带两对）
        if (n == 6 && quads.size() == 1 && singles.size() == 2) {
            return new Combo(FOUR_TWO, quads.get(0), 1);
        }
        if (n == 8 && quads.size() == 1 && pairs.size() == 2 && singles.isEmpty()) {
            return new Combo(FOUR_TWO_PAIR, quads.get(0), 1);
        }

        // 飞机带翅膀：k 组连续三张 + k 张单牌或 k 对
        for (int k = Math.min(5, n / 4); k >= 2; k--) {
            for (int start = 0; start + k <= triples.size(); start++) {
                List<Integer> window = triples.subList(start, start + k);
                if (!isChain(window) || maxOf(window) > MAX_CHAIN_VALUE) {
                    continue;
                }
                boolean[] used = new boolean[18];
                for (int value : window) {
                    used[value] = true;
                }
                int[] restCount = new int[18];
                int restKinds = 0;
                for (int value = 3; value <= 17; value++) {
                    if (!used[value] && count[value] > 0) {
                        restCount[value] = count[value];
                        restKinds++;
                    }
                }
                int wingCount = n - 3 * k;
                if (wingCount == k) {
                    boolean valid = true;
                    for (int value = 3; value <= 17; value++) {
                        if (restCount[value] > 2) {
                            valid = false;
                        }
                    }
                    if (valid && restKinds == k) {
                        return new Combo(PLANE_ONE, maxOf(window), k);
                    }
                } else if (wingCount == 2 * k) {
                    boolean valid = true;
                    for (int value = 3; value <= 17; value++) {
                        if (restCount[value] != 0 && restCount[value] != 2) {
                            valid = false;
                        }
                    }
                    if (valid && restKinds == k) {
                        return new Combo(PLANE_PAIR, maxOf(window), k);
                    }
                }
            }
        }

        // 顺子：≥5 张、单张、连续、不含 2 与王
        if (n >= 5 && singles.size() == n && isChain(singles) && maxOf(singles) <= MAX_CHAIN_VALUE) {
            return new Combo(STRAIGHT, maxOf(singles), n);
        }
        // 连对：≥3 对、连续、不含 2 与王
        if (n >= 6 && n % 2 == 0 && pairs.size() == n / 2 && isChain(pairs) && maxOf(pairs) <= MAX_CHAIN_VALUE) {
            return new Combo(PAIR_STRAIGHT, maxOf(pairs), n / 2);
        }
        // 飞机：≥2 组连续三张、不带翅膀
        if (n >= 6 && n % 3 == 0 && triples.size() == n / 3 && isChain(triples) && maxOf(triples) <= MAX_CHAIN_VALUE) {
            return new Combo(PLANE, maxOf(triples), n / 3);
        }
        return null;
    }

    /** next 能否压过 prev；prev 为 null 表示本轮领出，任何合法牌型都可出 */
    public static boolean beats(Combo prev, Combo next) {
        if (next == null || !next.isValid()) {
            return false;
        }
        if (prev == null || !prev.isValid()) {
            return true;
        }
        if (prev.type == ROCKET) {
            return false;
        }
        if (next.type == ROCKET) {
            return true;
        }
        if (next.type == BOMB) {
            return prev.type != BOMB || next.mainValue > prev.mainValue;
        }
        if (prev.type == BOMB) {
            return false;
        }
        return next.type == prev.type && next.chain == prev.chain && next.mainValue > prev.mainValue;
    }

    private static boolean isChain(List<Integer> values) {
        for (int i = 1; i < values.size(); i++) {
            if (values.get(i) != values.get(i - 1) + 1) {
                return false;
            }
        }
        return true;
    }

    private static int maxOf(List<Integer> values) {
        return values.get(values.size() - 1);
    }
}
