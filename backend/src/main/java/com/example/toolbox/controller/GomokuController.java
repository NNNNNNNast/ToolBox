package com.example.toolbox.controller;

import com.example.toolbox.dto.ApiResponse;
import com.example.toolbox.service.GomokuRoom;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * 五子棋联机接口。一个公共房间，进入即入座，靠前端 1 秒轮询同步。
 *
 * <p>没有用户体系，身份用浏览器本地生成的 clientId，因此只能防误操作，不能防恶意冒充。
 * 内部小工具的定位下接受这个取舍。
 */
@RestController
@RequestMapping("/api/gomoku")
public class GomokuController {

    private static final int CLIENT_ID_MIN = 8;
    private static final int CLIENT_ID_MAX = 64;

    private final GomokuRoom room;

    public GomokuController(GomokuRoom room) {
        this.room = room;
    }

    @PostMapping("/enter")
    public ApiResponse<Map<String, Object>> enter(
            @RequestParam("clientId") String clientId,
            @RequestParam(value = "name", required = false) String name) {
        if (!validClientId(clientId)) {
            return ApiResponse.fail("客户端标识不合法，刷新页面重试");
        }
        return ApiResponse.ok(room.enter(clientId, cleanName(name)));
    }

    @PostMapping("/move")
    public ApiResponse<Map<String, Object>> move(
            @RequestParam("clientId") String clientId,
            @RequestParam("index") int index) {
        if (!validClientId(clientId)) {
            return ApiResponse.fail("客户端标识不合法，刷新页面重试");
        }
        Map<String, Object> result = room.move(clientId, index);
        if (result.containsKey("error")) {
            return ApiResponse.fail(String.valueOf(result.get("error")));
        }
        return ApiResponse.ok(result);
    }

    @GetMapping("/state")
    public ApiResponse<Map<String, Object>> state(
            @RequestParam(value = "clientId", required = false) String clientId,
            @RequestParam(value = "v", defaultValue = "-1") int version) {
        return ApiResponse.ok(room.state(clientId == null ? "" : clientId, version));
    }

    @PostMapping("/restart")
    public ApiResponse<Map<String, Object>> restart(@RequestParam("clientId") String clientId) {
        if (!validClientId(clientId)) {
            return ApiResponse.fail("客户端标识不合法，刷新页面重试");
        }
        Map<String, Object> result = room.restart(clientId);
        if (result.containsKey("error")) {
            return ApiResponse.fail(String.valueOf(result.get("error")));
        }
        return ApiResponse.ok(result);
    }

    @PostMapping("/leave")
    public ApiResponse<Map<String, Object>> leave(@RequestParam("clientId") String clientId) {
        if (!validClientId(clientId)) {
            return ApiResponse.ok(Map.of("left", false));
        }
        room.leave(clientId);
        return ApiResponse.ok(Map.of("left", true));
    }

    private static boolean validClientId(String clientId) {
        if (clientId == null || clientId.length() < CLIENT_ID_MIN || clientId.length() > CLIENT_ID_MAX) {
            return false;
        }
        for (int i = 0; i < clientId.length(); i++) {
            char c = clientId.charAt(i);
            boolean ok = (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z') || (c >= '0' && c <= '9')
                    || c == '-' || c == '_';
            if (!ok) {
                return false;
            }
        }
        return true;
    }

    private static String cleanName(String raw) {
        if (raw == null) {
            return "棋手";
        }
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < raw.length() && sb.length() < 16; i++) {
            char c = raw.charAt(i);
            if (!Character.isISOControl(c)) {
                sb.append(c);
            }
        }
        String value = sb.toString().trim();
        return value.isEmpty() ? "棋手" : value;
    }
}
