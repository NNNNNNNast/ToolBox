package com.example.toolbox.entity;

public record Tool(
        Long id,
        String code,
        String name,
        String category,
        String description,
        String icon,
        String route,
        String tags,
        boolean enabled,
        int sortOrder,
        int useCount
) {
}
