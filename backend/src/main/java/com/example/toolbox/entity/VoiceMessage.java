package com.example.toolbox.entity;

import java.util.List;

/**
 * 语音留言的对外视图：不带文件名和删除令牌，避免泄露存储细节。
 */
public record VoiceMessage(
        long id,
        String nickname,
        String mimeType,
        long sizeBytes,
        long durationMs,
        List<Integer> peaks,
        long createdAt,
        String url
) {
}
