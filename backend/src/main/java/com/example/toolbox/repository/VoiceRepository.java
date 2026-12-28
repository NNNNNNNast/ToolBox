package com.example.toolbox.repository;

import com.example.toolbox.entity.VoiceMessage;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Repository;

import java.sql.PreparedStatement;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;

@Repository
public class VoiceRepository {

    public record Stored(long id, String fileName, String mimeType, String token) {
    }

    private static final RowMapper<VoiceMessage> MAPPER = (rs, rowNum) -> new VoiceMessage(
            rs.getLong("id"),
            rs.getString("nickname"),
            rs.getString("mime_type"),
            rs.getLong("size_bytes"),
            rs.getLong("duration_ms"),
            parsePeaks(rs.getString("peaks")),
            rs.getLong("created_at"),
            "/api/voice/" + rs.getLong("id") + "/audio"
    );

    private final JdbcTemplate jdbcTemplate;

    public VoiceRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    private static List<Integer> parsePeaks(String raw) {
        if (raw == null || raw.isBlank()) {
            return List.of();
        }
        List<Integer> result = new ArrayList<>();
        for (String part : raw.split(",")) {
            try {
                result.add(Math.max(0, Math.min(100, Integer.parseInt(part.trim()))));
            } catch (NumberFormatException ignored) {
                // 脏数据直接跳过
            }
        }
        return result;
    }

    public long insert(String nickname, String fileName, String mimeType, long sizeBytes,
                       long durationMs, String peaks, String token, long createdAt) {
        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbcTemplate.update(connection -> {
            PreparedStatement ps = connection.prepareStatement(
                    "INSERT INTO voice_message(nickname,file_name,mime_type,size_bytes,duration_ms,peaks,token,created_at)"
                            + " VALUES (?,?,?,?,?,?,?,?)",
                    Statement.RETURN_GENERATED_KEYS);
            ps.setString(1, nickname);
            ps.setString(2, fileName);
            ps.setString(3, mimeType);
            ps.setLong(4, sizeBytes);
            ps.setLong(5, durationMs);
            ps.setString(6, peaks);
            ps.setString(7, token);
            ps.setLong(8, createdAt);
            return ps;
        }, keyHolder);
        Number key = keyHolder.getKey();
        return key == null ? 0 : key.longValue();
    }

    public List<VoiceMessage> findPage(long beforeId, int limit) {
        if (beforeId > 0) {
            return jdbcTemplate.query(
                    "SELECT * FROM voice_message WHERE id < ? ORDER BY id DESC LIMIT ?",
                    MAPPER, beforeId, limit);
        }
        return jdbcTemplate.query(
                "SELECT * FROM voice_message ORDER BY id DESC LIMIT ?", MAPPER, limit);
    }

    public Optional<VoiceMessage> findById(long id) {
        return jdbcTemplate.query("SELECT * FROM voice_message WHERE id = ?", MAPPER, id)
                .stream().findFirst();
    }

    public Optional<Stored> findStored(long id) {
        return jdbcTemplate.query(
                "SELECT id, file_name, mime_type, token FROM voice_message WHERE id = ?",
                (rs, rowNum) -> new Stored(rs.getLong("id"), rs.getString("file_name"),
                        rs.getString("mime_type"), rs.getString("token")),
                id).stream().findFirst();
    }

    public int deleteByIdAndToken(long id, String token) {
        return jdbcTemplate.update("DELETE FROM voice_message WHERE id = ? AND token = ?", id, token);
    }

    public long count() {
        Long value = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM voice_message", Long.class);
        return value == null ? 0 : value;
    }

    public long totalBytes() {
        Long value = jdbcTemplate.queryForObject(
                "SELECT COALESCE(SUM(size_bytes),0) FROM voice_message", Long.class);
        return value == null ? 0 : value;
    }
}
