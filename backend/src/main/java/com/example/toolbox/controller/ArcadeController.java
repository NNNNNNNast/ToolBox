package com.example.toolbox.controller;

import com.example.toolbox.dto.ApiResponse;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.RandomAccessFile;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * 内部街机厅：口令门 + 受保护的 ROM 文件服务。
 * 口令从环境变量 ARCADE_PASSWORD 读取，令牌只存 HttpOnly Cookie，
 * ROM 放在 jar 同级 data/arcade/roms/，不进源码、不进 jar。
 */
@RestController
@RequestMapping("/api/arcade")
public class ArcadeController {

    private static final String COOKIE_NAME = "arcade_token";
    private static final String SALT = "toolbox-arcade-v1";
    private static final int MAX_FAILS = 5;
    private static final long LOCK_MS = 60_000;
    private static final long RANGE_CHUNK_LIMIT = 4L * 1024 * 1024;

    private final String password;
    private final String token;
    private final Path romRoot;
    private final Path emuRoot;
    private final Map<String, Fail> failures = new ConcurrentHashMap<>();

    public ArcadeController(@Value("${arcade.password:}") String password,
                            @Value("${arcade.rom.path:./data/arcade/roms}") String romPath,
                            @Value("${arcade.emu.path:./data/arcade/emulatorjs}") String emuPath) {
        this.password = password == null ? "" : password.trim();
        this.token = this.password.isEmpty() ? "" : digest(this.password);
        this.romRoot = Paths.get(romPath).toAbsolutePath().normalize();
        this.emuRoot = Paths.get(emuPath).toAbsolutePath().normalize();
    }

    @GetMapping("/status")
    public ApiResponse<Map<String, Object>> status(HttpServletRequest request) {
        boolean configured = !password.isEmpty();
        boolean unlocked = configured && token.equals(cookieOf(request));
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("configured", configured);
        data.put("unlocked", unlocked);
        if (unlocked) {
            data.put("roms", listRoms());
        }
        return ApiResponse.ok(data);
    }

    @PostMapping("/auth")
    public ApiResponse<Map<String, Object>> auth(@RequestParam(value = "password", required = false) String input,
                                                 HttpServletRequest request,
                                                 HttpServletResponse response) {
        if (password.isEmpty()) {
            return ApiResponse.fail("站长还没有配置街机口令");
        }
        String ip = clientIp(request);
        Fail fail = failures.get(ip);
        if (fail != null && fail.count() >= MAX_FAILS && System.currentTimeMillis() - fail.at() < LOCK_MS) {
            return ApiResponse.fail("试错太多次，一分钟后再试");
        }
        String candidate = input == null ? "" : digest(input.trim());
        if (!constantEquals(token, candidate)) {
            failures.put(ip, fail == null || System.currentTimeMillis() - fail.at() >= LOCK_MS
                    ? new Fail(1, System.currentTimeMillis())
                    : new Fail(fail.count() + 1, fail.at()));
            return ApiResponse.fail("口令不对");
        }
        failures.remove(ip);
        ResponseCookie cookie = ResponseCookie.from(COOKIE_NAME, token)
                .httpOnly(true)
                .secure(request.isSecure())
                .path("/")
                .sameSite("Lax")
                .maxAge(Duration.ofDays(7))
                .build();
        response.addHeader(HttpHeaders.SET_COOKIE, cookie.toString());
        return ApiResponse.ok(Map.of("unlocked", true));
    }

    @PostMapping("/logout")
    public ApiResponse<Map<String, Object>> logout(HttpServletResponse response) {
        ResponseCookie cookie = ResponseCookie.from(COOKIE_NAME, "")
                .httpOnly(true)
                .path("/")
                .maxAge(0)
                .build();
        response.addHeader(HttpHeaders.SET_COOKIE, cookie.toString());
        return ApiResponse.ok(Map.of("unlocked", false));
    }

    /**
     * 本地托管的 EmulatorJS 程序文件。这些是开源程序，不需要口令，
     * 只有 ROM 走受保护的接口。{*path} 匹配 src/、cores/ 等多级子目录。
     */
    @GetMapping("/emu/{*path}")
    public ResponseEntity<Resource> emu(@PathVariable String path) {
        if (path == null || path.isEmpty()) {
            return ResponseEntity.notFound().build();
        }
        String rel = path.startsWith("/") ? path.substring(1) : path;
        Path file = emuRoot.resolve(rel).normalize();
        if (!file.startsWith(emuRoot) || !Files.isRegularFile(file)) {
            return ResponseEntity.notFound().build();
        }
        long size;
        try {
            size = Files.size(file);
        } catch (IOException e) {
            return ResponseEntity.notFound().build();
        }
        return ResponseEntity.ok()
                .cacheControl(CacheControl.maxAge(7, TimeUnit.DAYS).cachePublic())
                .contentType(emuContentType(file.getFileName().toString()))
                .contentLength(size)
                .body(new FileSystemResource(file));
    }

    /** 合并后的 ROM 缓存：FBNeo 的 NeoGeo BIOS 必须和游戏在同一个 zip 里。 */
    private final Map<String, byte[]> romSetCache = new ConcurrentHashMap<>();

    /**
     * 把游戏 zip 和 neogeo.zip 合并成一个 zip 返回。FBNeo 的 NeoGeo 游戏
     * 需要 BIOS 与主 ROM 同包，仅靠 EJS_biosUrl 分离加载不生效。
     * 输出保留请求的文件名语义（调用方用 gameName 指定 romset）。
     */
    @GetMapping("/romset/{name}")
    public ResponseEntity<byte[]> romSet(@PathVariable String name,
                                         HttpServletRequest request) {
        if (!token.isEmpty() && !token.equals(cookieOf(request))) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }
        if (!name.matches("[A-Za-z0-9._-]{1,100}") || name.contains("..")) {
            return ResponseEntity.badRequest().build();
        }
        Path game = romRoot.resolve(name).normalize();
        Path bios = romRoot.resolve("neogeo.zip").normalize();
        if (!game.startsWith(romRoot) || !Files.isRegularFile(game)
                || !bios.startsWith(romRoot) || !Files.isRegularFile(bios)) {
            return ResponseEntity.notFound().build();
        }
        final String cacheKey;
        try {
            cacheKey = name + "|" + Files.size(game) + "|" + Files.size(bios);
        } catch (IOException e) {
            return ResponseEntity.notFound().build();
        }
        byte[] merged = romSetCache.get(cacheKey);
        if (merged == null) {
            try {
                merged = mergeZip(game, bios);
            } catch (IOException e) {
                return ResponseEntity.internalServerError().build();
            }
            if (romSetCache.size() >= 4) {
                romSetCache.clear();
            }
            romSetCache.put(cacheKey, merged);
        }
        return ResponseEntity.ok()
                .cacheControl(CacheControl.maxAge(1, TimeUnit.HOURS).cachePrivate())
                .contentType(MediaType.APPLICATION_OCTET_STREAM)
                .contentLength(merged.length)
                .body(merged);
    }

    /**
     * 合并 zip：游戏包根目录条目 + BIOS 全部条目，跳过子目录（改版 ROM）和重名条目。
     */
    private static byte[] mergeZip(Path game, Path bios) throws IOException {
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        Set<String> seen = new HashSet<>();
        try (ZipOutputStream out = new ZipOutputStream(buffer)) {
            writeZipEntries(game, out, seen, false);
            writeZipEntries(bios, out, seen, true);
        }
        return buffer.toByteArray();
    }

    private static void writeZipEntries(Path zipPath, ZipOutputStream out, Set<String> seen, boolean allLevels)
            throws IOException {
        try (java.util.zip.ZipFile zip = new java.util.zip.ZipFile(zipPath.toFile())) {
            var entries = zip.entries();
            while (entries.hasMoreElements()) {
                ZipEntry entry = entries.nextElement();
                String name = entry.getName();
                if (entry.isDirectory() || (!allLevels && name.contains("/")) || !seen.add(name)) {
                    continue;
                }
                out.putNextEntry(new ZipEntry(name));
                try (InputStream in = zip.getInputStream(entry)) {
                    in.transferTo(out);
                }
                out.closeEntry();
            }
        }
    }

    private static MediaType emuContentType(String name) {
        String lower = name.toLowerCase();
        if (lower.endsWith(".js")) {
            return MediaType.parseMediaType("application/javascript;charset=UTF-8");
        }
        if (lower.endsWith(".css")) {
            return MediaType.parseMediaType("text/css;charset=UTF-8");
        }
        if (lower.endsWith(".json")) {
            return MediaType.parseMediaType("application/json;charset=UTF-8");
        }
        if (lower.endsWith(".wasm")) {
            return MediaType.parseMediaType("application/wasm");
        }
        return MediaType.APPLICATION_OCTET_STREAM;
    }

    /**
     * 支持 Range：FBNeo 加载 ROM 时会分段随机读取。
     */
    @GetMapping("/rom/{name}")
    public ResponseEntity<byte[]> rom(@PathVariable String name,
                                      @RequestHeader(value = "Range", required = false) String range,
                                      HttpServletRequest request) {
        if (!token.isEmpty() && !token.equals(cookieOf(request))) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }
        if (!name.matches("[A-Za-z0-9._-]{1,100}") || name.contains("..")) {
            return ResponseEntity.badRequest().build();
        }
        Path path = romRoot.resolve(name).normalize();
        if (!path.startsWith(romRoot) || !Files.isRegularFile(path)) {
            return ResponseEntity.notFound().build();
        }

        long total;
        try {
            total = Files.size(path);
        } catch (IOException e) {
            return ResponseEntity.notFound().build();
        }
        CacheControl cache = CacheControl.maxAge(1, TimeUnit.HOURS).cachePrivate();

        long start = 0;
        long end = total - 1;
        boolean partial = false;
        if (range != null && range.startsWith("bytes=") && total > 0) {
            String spec = range.substring("bytes=".length()).split(",")[0].trim();
            int dash = spec.indexOf('-');
            try {
                if (dash == 0) {
                    start = Math.max(0, total - Long.parseLong(spec.substring(1)));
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
        return ResponseEntity.status(HttpStatus.PARTIAL_CONTENT)
                .cacheControl(cache)
                .header("Accept-Ranges", "bytes")
                .header("Content-Range", "bytes " + start + "-" + (start + length - 1) + "/" + total)
                .contentLength(length)
                .body(data);
    }

    private List<String> listRoms() {
        if (!Files.isDirectory(romRoot)) {
            return List.of();
        }
        try (Stream<Path> stream = Files.list(romRoot)) {
            return stream.filter(Files::isRegularFile)
                    .map(path -> path.getFileName().toString())
                    .filter(name -> name.toLowerCase().endsWith(".zip"))
                    .sorted()
                    .toList();
        } catch (IOException e) {
            return List.of();
        }
    }

    private String cookieOf(HttpServletRequest request) {
        Cookie[] cookies = request.getCookies();
        if (cookies == null) {
            return "";
        }
        for (Cookie cookie : cookies) {
            if (COOKIE_NAME.equals(cookie.getName())) {
                return cookie.getValue() == null ? "" : cookie.getValue();
            }
        }
        return "";
    }

    private static boolean constantEquals(String expected, String actual) {
        byte[] left = expected.getBytes(StandardCharsets.UTF_8);
        byte[] right = actual.getBytes(StandardCharsets.UTF_8);
        return MessageDigest.isEqual(left, right);
    }

    private static String digest(String value) {
        try {
            byte[] bytes = MessageDigest.getInstance("SHA-256")
                    .digest((SALT + value).getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder(bytes.length * 2);
            for (byte b : bytes) {
                sb.append(Character.forDigit((b >> 4) & 0xf, 16));
                sb.append(Character.forDigit(b & 0xf, 16));
            }
            return sb.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private static String clientIp(HttpServletRequest request) {
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            return forwarded.split(",")[0].trim();
        }
        return request.getRemoteAddr();
    }

    private record Fail(int count, long at) {
    }
}
