package com.example.toolbox.repository;

import com.example.toolbox.entity.Category;
import com.example.toolbox.entity.Tool;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

@Repository
public class ToolRepository {

    private static final String TOOL_COLUMNS =
            "id, code, name, category, description, icon, route, tags, enabled, sort_order, use_count";

    private static final RowMapper<Tool> TOOL_MAPPER = (rs, rowNum) -> new Tool(
            rs.getLong("id"),
            rs.getString("code"),
            rs.getString("name"),
            rs.getString("category"),
            rs.getString("description"),
            rs.getString("icon"),
            rs.getString("route"),
            rs.getString("tags"),
            rs.getBoolean("enabled"),
            rs.getInt("sort_order"),
            rs.getInt("use_count")
    );

    private static final RowMapper<Category> CATEGORY_MAPPER = (rs, rowNum) -> new Category(
            rs.getString("code"),
            rs.getString("name"),
            rs.getString("description"),
            rs.getInt("sort_order")
    );

    private final JdbcTemplate jdbcTemplate;

    public ToolRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public List<Tool> findAll(String category, String keyword) {
        StringBuilder sql = new StringBuilder("SELECT ").append(TOOL_COLUMNS)
                .append(" FROM tool WHERE enabled = 1");
        List<Object> args = new ArrayList<>();

        if (category != null && !category.isBlank()) {
            sql.append(" AND category = ?");
            args.add(category);
        }
        if (keyword != null && !keyword.isBlank()) {
            sql.append(" AND (name LIKE ? OR tags LIKE ? OR description LIKE ?)");
            String pattern = "%" + keyword.trim() + "%";
            args.add(pattern);
            args.add(pattern);
            args.add(pattern);
        }
        sql.append(" ORDER BY sort_order, id");

        return jdbcTemplate.query(sql.toString(), TOOL_MAPPER, args.toArray());
    }

    public Optional<Tool> findByCode(String code) {
        return jdbcTemplate.query(
                "SELECT " + TOOL_COLUMNS + " FROM tool WHERE code = ? AND enabled = 1",
                TOOL_MAPPER, code).stream().findFirst();
    }

    public List<Category> findCategories() {
        return jdbcTemplate.query(
                "SELECT code, name, description, sort_order FROM category ORDER BY sort_order",
                CATEGORY_MAPPER);
    }

    public int incrementUseCount(String code) {
        return jdbcTemplate.update("UPDATE tool SET use_count = use_count + 1 WHERE code = ?", code);
    }
}
