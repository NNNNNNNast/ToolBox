package com.example.toolbox.controller;

import com.example.toolbox.dto.ApiResponse;
import com.example.toolbox.service.XiangqiRoom;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * 中国象棋联机接口，与五子棋、黑白棋同一套轮询模型。
 */
@RestController
@RequestMapping("/api/xiangqi")
public class XiangqiController {

    private static final int CLIENT_ID_MIN = 8;
    private static final int CLIENT_ID_MAX = 64;

    private final XiangqiRoom room;

    public XiangqiController(XiangqiRoom room) {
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
            @RequestParam("from") int from,
            @RequestParam("to") int to) {
        if (!validClientId(clientId)) {
            return ApiResponse.fail("客户端标识不合法，刷新页面重试");
        }
        Map<String, Object> result = room.move(clientId, from, to);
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
