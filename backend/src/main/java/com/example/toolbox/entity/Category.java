package com.example.toolbox.entity;

public record Category(
        String code,
        String name,
        String description,
        int sortOrder
) {
}
