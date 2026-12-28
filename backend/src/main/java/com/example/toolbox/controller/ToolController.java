package com.example.toolbox.controller;

import com.example.toolbox.dto.ApiResponse;
import com.example.toolbox.entity.Category;
import com.example.toolbox.entity.Tool;
import com.example.toolbox.repository.ToolRepository;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api")
public class ToolController {

    private final ToolRepository toolRepository;

    public ToolController(ToolRepository toolRepository) {
        this.toolRepository = toolRepository;
    }

    @GetMapping("/tools")
    public ApiResponse<List<Tool>> tools(
            @RequestParam(required = false) String category,
            @RequestParam(required = false) String keyword) {
        return ApiResponse.ok(toolRepository.findAll(category, keyword));
    }

    @GetMapping("/categories")
    public ApiResponse<List<Category>> categories() {
        return ApiResponse.ok(toolRepository.findCategories());
    }

    @GetMapping("/tools/{code}")
    public ApiResponse<Tool> detail(@PathVariable String code) {
        return toolRepository.findByCode(code)
                .map(ApiResponse::ok)
                .orElseGet(() -> ApiResponse.fail("工具不存在"));
    }

    @PostMapping("/tools/{code}/use")
    public ApiResponse<Map<String, Object>> use(@PathVariable String code) {
        int updated = toolRepository.incrementUseCount(code);
        if (updated == 0) {
            return ApiResponse.fail("工具不存在");
        }
        return ApiResponse.ok(Map.of("code", code, "accepted", true));
    }

    @GetMapping("/health")
    public ApiResponse<Map<String, Object>> health() {
        return ApiResponse.ok(Map.of("status", "UP", "service", "toolbox"));
    }
}
