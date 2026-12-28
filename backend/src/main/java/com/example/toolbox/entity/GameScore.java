package com.example.toolbox.entity;

/**
 * 游戏排行榜对外视图。只暴露必要字段，不含任何内部信息。
 */
public record GameScore(
        long id,
        String gameCode,
        String player,
        long score,
        long createdAt
) {
}
