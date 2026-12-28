package com.example.toolbox.controller;

import com.example.toolbox.dto.ApiResponse;
import com.example.toolbox.entity.VoiceMessage;
import com.example.toolbox.repository.VoiceRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;

/**
 * 公共语音留言墙：浏览器录音 → 上传落盘 → 所有人可在线播放。
 * 只做三件事：列表、上传、作者本人（持删除令牌）删除。
 */
@RestController
@RequestMapping("/api")
public class VoiceController {

    private static final Logger log = LoggerFactory.getLogger(VoiceController.class);

    private static final long MAX_FILE_BYTES = 8L * 1024 * 1024;
    private static final long MAX_TOTAL_BYTES = 500L * 1024 * 1024;
    private static final long MAX_DURATION_MS = 3L * 60 * 1000;
    private static final long POST_INTERVAL_MS = 8000;
    private static final int MAX_PEAKS = 96;
    private static final int RANGE_CHUNK_LIMIT = 4 * 1024 * 1024;

    private final VoiceRepository repository;
    private final Path storageRoot;
    private final Map<String, Long> lastPostAt = new ConcurrentHashMap<>();

    public VoiceController(VoiceRepository repository, @Value("${voice.path:./data/voice}") String path) {
        this.repository = repository;
        this.storageRoot = Paths.get(path).toAbsolutePath().normalize();
    }

    @GetMapping("/voice")
    public ApiResponse<List<VoiceMessage>> list(@RequestParam(defaultValue = "0") long before,
                                                @RequestParam(defaultValue = "30") int limit) {
        int size = Math.max(1, Math.min(limit, 60));
        return ApiResponse.ok(repository.findPage(before, size));
    }

    @PostMapping("/voice")
    public ApiResponse<Object> upload(@RequestParam(value = "file", required = false) MultipartFile file,
                                      @RequestParam(value = "nickname", required = false) String nickname,
                                      @RequestParam(value = "durationMs", defaultValue = "0") long durationMs,
                                      @RequestParam(value = "peaks", required = false) String peaks,
                                      jakarta.servlet.http.HttpServletRequest request) {
        String ip = clientIp(request);
        long now = System.currentTimeMillis();
        Long previous = lastPostAt.get(ip);
        if (previous != null && now - previous < POST_INTERVAL_MS) {
            return ApiResponse.fail("发得太快了，休息几秒再来");
        }

        if (file == null || file.isEmpty()) {
            return ApiResponse.fail("没有收到录音");
        }
        if (file.getSize() > MAX_FILE_BYTES) {
            return ApiResponse.fail("单条录音不能超过 8 MB");
        }
        if (repository.totalBytes() + file.getSize() > MAX_TOTAL_BYTES) {
            return ApiResponse.fail("留言墙空间已满，请联系站长清理");
        }

        String mime = normalizeMime(file.getContentType());
        if (!mime.startsWith("audio/")) {
            return ApiResponse.fail("只接受音频文件");
        }

        String name = cleanNickname(nickname);
        long duration = Math.max(0, Math.min(durationMs, MAX_DURATION_MS));
        String peakCsv = cleanPeaks(peaks);

        String fileName = UUID.randomUUID().toString().replace("-", "") + extensionOf(mime);
        String token = UUID.randomUUID().toString().replace("-", "");
        try {
            Files.createDirectories(storageRoot);
            file.transferTo(storageRoot.resolve(fileName).toFile());
        } catch (IOException e) {
            log.warn("语音写入失败: {}", e.getMessage());
            return ApiResponse.fail("保存失败，请稍后重试");
        }

        long id = repository.insert(name, fileName, mime, file.getSize(), duration, peakCsv, token, now);
        if (id == 0) {
            try {
                Files.deleteIfExists(storageRoot.resolve(fileName));
            } catch (IOException ignored) {
                // 落盘文件清理失败不影响结果
            }
            return ApiResponse.fail("保存失败，请稍后重试");
        }

        lastPostAt.put(ip, now);
        if (lastPostAt.size() > 5000) {
            lastPostAt.clear();
        }

        VoiceMessage saved = repository.findById(id).orElse(null);
        if (saved == null) {
            return ApiResponse.fail("保存失败，请稍后重试");
        }
        return new ApiResponse<>(0, "ok", withToken(saved, token));
    }

    /**
     * 新建后的这一条会额外带一个删除令牌，只返回给发布者一次，前端存在 localStorage 里。
     */
    private Map<String, Object> withToken(VoiceMessage message, String token) {
        return Map.of(
                "message", message,
                "deleteToken", token
        );
    }

    @DeleteMapping("/voice/{id}")
    public ApiResponse<Map<String, Object>> delete(@PathVariable long id,
                                                   @RequestHeader(value = "X-Delete-Token", required = false) String token) {
        if (token == null || token.isBlank()) {
            return ApiResponse.fail("缺少删除凭证");
        }
        var stored = repository.findStored(id).orElse(null);
        if (stored == null) {
            return ApiResponse.fail("留言不存在");
        }
        if (!stored.token().equals(token)) {
            return ApiResponse.fail("只能删除自己发布的留言");
        }
        if (repository.deleteByIdAndToken(id, token) == 0) {
            return ApiResponse.fail("删除失败");
        }
        try {
            Files.deleteIfExists(storageRoot.resolve(stored.fileName()));
        } catch (IOException e) {
            log.warn("语音文件删除失败 {}: {}", stored.fileName(), e.getMessage());
        }
        return ApiResponse.ok(Map.of("id", id, "deleted", true));
    }

    /**
     * 流式返回音频，支持 Range —— 拖进度条和 Safari 播放都依赖它。
     */
    @GetMapping("/voice/{id}/audio")
    public ResponseEntity<byte[]> audio(@PathVariable long id,
                                        @RequestHeader(value = "Range", required = false) String range) {
        var stored = repository.findStored(id).orElse(null);
        if (stored == null) {
            return ResponseEntity.notFound().build();
        }
        Path path = storageRoot.resolve(stored.fileName()).normalize();
        if (!path.startsWith(storageRoot) || !Files.isRegularFile(path)) {
            return ResponseEntity.notFound().build();
        }

        long total;
        try {
            total = Files.size(path);
        } catch (IOException e) {
            return ResponseEntity.notFound().build();
        }
        MediaType mediaType = parseMediaType(stored.mimeType());
        CacheControl cache = CacheControl.maxAge(365, TimeUnit.DAYS).cachePublic().immutable();

        long start = 0;
        long end = total - 1;
        boolean partial = false;
        if (range != null && range.startsWith("bytes=") && total > 0) {
            String spec = range.substring("bytes=".length()).split(",")[0].trim();
            int dash = spec.indexOf('-');
            try {
                if (dash == 0) {
                    long suffix = Long.parseLong(spec.substring(1));
                    start = Math.max(0, total - suffix);
                } else {
                    start = Long.parseLong(spec.substring(0, dash));
                    if (dash < spec.length() - 1) {
                        end = Long.parseLong(spec.substring(dash + 1));
                    }
                }
            } catch (NumberFormatException e) {
                start = 0;
                end = total - 1;
            }
            start = Math.max(0, Math.min(start, total - 1));
            end = Math.max(start, Math.min(end, total - 1));
            partial = true;
        }

        if (!partial) {
            try {
                byte[] all = Files.readAllBytes(path);
                return ResponseEntity.ok()
                        .contentType(mediaType)
                        .cacheControl(cache)
                        .header("Accept-Ranges", "bytes")
                        .contentLength(all.length)
                        .body(all);
            } catch (IOException e) {
                return ResponseEntity.internalServerError().build();
            }
        }

        int length = (int) Math.min(end - start + 1, RANGE_CHUNK_LIMIT);
        byte[] data = new byte[length];
        try (RandomAccessFile raf = new RandomAccessFile(path.toFile(), "r")) {
            raf.seek(start);
            raf.readFully(data);
        } catch (IOException e) {
            return ResponseEntity.internalServerError().build();
        }

        return ResponseEntity.status(206)
                .contentType(mediaType)
                .cacheControl(cache)
                .header("Accept-Ranges", "bytes")
                .header("Content-Range", "bytes " + start + "-" + (start + length - 1) + "/" + total)
                .contentLength(length)
                .body(data);
    }

    private static MediaType parseMediaType(String mime) {
        try {
            return MediaType.parseMediaType(mime);
        } catch (Exception e) {
            return MediaType.APPLICATION_OCTET_STREAM;
        }
    }

    private static String normalizeMime(String raw) {
        if (raw == null) {
            return "";
        }
        String mime = raw.split(";")[0].trim().toLowerCase();
        // Safari 录出来可能是 audio/mp4，个别环境给 audio/x-m4a
        if (mime.equals("audio/x-m4a")) {
            return "audio/mp4";
        }
        return mime;
    }

    private static String extensionOf(String mime) {
        return switch (mime) {
            case "audio/webm" -> ".webm";
            case "audio/ogg", "audio/opus" -> ".ogg";
            case "audio/mp4", "audio/aac" -> ".m4a";
            case "audio/mpeg" -> ".mp3";
            case "audio/wav", "audio/x-wav" -> ".wav";
            default -> ".bin";
        };
    }

    private static String cleanNickname(String nickname) {
        if (nickname == null) {
            return "匿名";
        }
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < nickname.length() && sb.length() < 16; i++) {
            char c = nickname.charAt(i);
            if (!Character.isISOControl(c)) {
                sb.append(c);
            }
        }
        String value = sb.toString().trim();
        return value.isEmpty() ? "匿名" : value;
    }

    private static String cleanPeaks(String peaks) {
        if (peaks == null || peaks.isBlank()) {
            return "";
        }
        List<String> parts = new ArrayList<>();
        for (String part : peaks.replace("[", "").replace("]", "").split(",")) {
            if (parts.size() >= MAX_PEAKS) {
                break;
            }
            try {
                int value = Integer.parseInt(part.trim());
                parts.add(String.valueOf(Math.max(0, Math.min(100, value))));
            } catch (NumberFormatException ignored) {
                // 非法值直接忽略
            }
        }
        return String.join(",", parts);
    }

    private static String clientIp(jakarta.servlet.http.HttpServletRequest request) {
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
