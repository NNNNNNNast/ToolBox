package com.example.toolbox.repository;

import com.example.toolbox.entity.GameScore;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Repository;

import java.sql.PreparedStatement;
import java.sql.Statement;
import java.util.List;

@Repository
public class GameScoreRepository {

    private static final RowMapper<GameScore> MAPPER = (rs, rowNum) -> new GameScore(
            rs.getLong("id"),
            rs.getString("game_code"),
            rs.getString("player"),
            rs.getLong("score"),
            rs.getLong("created_at")
    );

    private final JdbcTemplate jdbcTemplate;

    public GameScoreRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public List<GameScore> findTop(String gameCode, int limit) {
        return jdbcTemplate.query(
                "SELECT id, game_code, player, score, created_at FROM game_score " +
                        "WHERE game_code = ? ORDER BY score DESC, created_at ASC LIMIT ?",
                MAPPER, gameCode, limit);
    }

    public long insert(String gameCode, String player, long score, long createdAt) {
        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbcTemplate.update(connection -> {
            PreparedStatement ps = connection.prepareStatement(
                    "INSERT INTO game_score(game_code, player, score, created_at) VALUES (?,?,?,?)",
                    Statement.RETURN_GENERATED_KEYS);
            ps.setString(1, gameCode);
            ps.setString(2, player);
            ps.setLong(3, score);
            ps.setLong(4, createdAt);
            return ps;
        }, keyHolder);
        Number key = keyHolder.getKey();
        return key == null ? 0 : key.longValue();
    }

    public long countByGame(String gameCode) {
        Long value = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM game_score WHERE game_code = ?", Long.class, gameCode);
        return value == null ? 0 : value;
    }

    public long countAbove(String gameCode, long score) {
        Long value = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM game_score WHERE game_code = ? AND score > ?",
                Long.class, gameCode, score);
        return value == null ? 0 : value;
    }
}
