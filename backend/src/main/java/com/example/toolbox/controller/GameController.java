package com.example.toolbox.controller;

import com.example.toolbox.dto.ApiResponse;
import com.example.toolbox.entity.GameScore;
import com.example.toolbox.repository.GameScoreRepository;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 小游戏公共排行榜。每个游戏一个榜单，分数上限按玩法分别限制，防止随手伪造天文数字。
 */
@RestController
@RequestMapping("/api/games")
public class GameController {

    private static final Map<String, Long> MAX_SCORE = Map.of(
            "2048", 10_000_000L,
            "whack", 300L,
            "game24", 1000L,
            "gomoku", 10_000L,
            "fighter", 100L,
            "othello", 64L,
            "xiangqi", 16L,
            "doudizhu", 128L,
            "chess", 16L
    );
    private static final long POST_INTERVAL_MS = 5000;

    private final GameScoreRepository repository;
    private final Map<String, Long> lastPostAt = new ConcurrentHashMap<>();

    public GameController(GameScoreRepository repository) {
        this.repository = repository;
    }

    @GetMapping("/scores")
    public ApiResponse<Map<String, Object>> scores(
            @RequestParam("game") String game,
            @RequestParam(defaultValue = "10") int limit) {
        Long cap = MAX_SCORE.get(game);
        if (cap == null) {
            return ApiResponse.fail("未知游戏");
        }
        int size = Math.max(1, Math.min(limit, 50));
        return ApiResponse.ok(Map.of(
                "scores", repository.findTop(game, size),
                "total", repository.countByGame(game),
                "maxScore", cap
        ));
    }

    @PostMapping("/scores")
    public ApiResponse<Object> submit(
            @RequestParam("game") String game,
            @RequestParam(value = "player", required = false) String player,
            @RequestParam("score") long score,
            HttpServletRequest request) {

        Long cap = MAX_SCORE.get(game);
        if (cap == null) {
            return ApiResponse.fail("未知游戏");
        }
        if (score < 1 || score > cap) {
            return ApiResponse.fail("分数不合法");
        }

        String ip = clientIp(request);
        String bucket = ip + "|" + game;
        long now = System.currentTimeMillis();
        Long previous = lastPostAt.get(bucket);
        if (previous != null && now - previous < POST_INTERVAL_MS) {
            return ApiResponse.fail("提交太频繁，几秒后再试");
        }

        String name = cleanPlayer(player);
        long id = repository.insert(game, name, score, now);
        if (id == 0) {
            return ApiResponse.fail("保存失败，请稍后重试");
        }
        lastPostAt.put(bucket, now);
        if (lastPostAt.size() > 5000) {
            lastPostAt.clear();
        }

        GameScore saved = new GameScore(id, game, name, score, now);
        long better = repository.countAbove(game, score);
        return ApiResponse.ok(Map.of("score", saved, "rank", better + 1));
    }

    private static String cleanPlayer(String raw) {
        if (raw == null) {
            return "匿名";
        }
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < raw.length() && sb.length() < 16; i++) {
            char c = raw.charAt(i);
            if (!Character.isISOControl(c)) {
                sb.append(c);
            }
        }
        String value = sb.toString().trim();
        return value.isEmpty() ? "匿名" : value;
    }

    private static String clientIp(HttpServletRequest request) {
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            return forwarded.split(",")[0].trim();
        }
        String real = request.getHeader("X-Real-IP");
        if (real != null && !real.isBlank()) {
            return real.trim();
        }
        return request.getRemoteAddr();
    }
}
