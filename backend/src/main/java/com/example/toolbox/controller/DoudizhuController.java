package com.example.toolbox.controller;

import com.example.toolbox.dto.ApiResponse;
import com.example.toolbox.service.DoudizhuRoom;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * 斗地主联机接口，三人公共桌，沿用五子棋/黑白棋的轮询模型。
 */
@RestController
@RequestMapping("/api/doudizhu")
public class DoudizhuController {

    private static final int CLIENT_ID_MIN = 8;
    private static final int CLIENT_ID_MAX = 64;

    private final DoudizhuRoom room;

    public DoudizhuController(DoudizhuRoom room) {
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

    @PostMapping("/bid")
    public ApiResponse<Map<String, Object>> bid(
            @RequestParam("clientId") String clientId,
            @RequestParam("want") int want) {
        if (!validClientId(clientId)) {
            return ApiResponse.fail("客户端标识不合法，刷新页面重试");
        }
        return checked(room.bid(clientId, want));
    }

    @PostMapping("/reveal")
    public ApiResponse<Map<String, Object>> reveal(@RequestParam("clientId") String clientId) {
        if (!validClientId(clientId)) {
            return ApiResponse.fail("客户端标识不合法，刷新页面重试");
        }
        return checked(room.reveal(clientId));
    }

    @PostMapping("/play")
    public ApiResponse<Map<String, Object>> play(
            @RequestParam("clientId") String clientId,
            @RequestParam("cards") String cards) {
        if (!validClientId(clientId)) {
            return ApiResponse.fail("客户端标识不合法，刷新页面重试");
        }
        int[] parsed = parseCards(cards);
        if (parsed == null) {
            return ApiResponse.fail("选牌格式不合法");
        }
        return checked(room.play(clientId, parsed));
    }

    @PostMapping("/pass")
    public ApiResponse<Map<String, Object>> pass(@RequestParam("clientId") String clientId) {
        if (!validClientId(clientId)) {
            return ApiResponse.fail("客户端标识不合法，刷新页面重试");
        }
        return checked(room.pass(clientId));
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
        return checked(room.restart(clientId));
    }

    @PostMapping("/leave")
    public ApiResponse<Map<String, Object>> leave(@RequestParam("clientId") String clientId) {
        if (!validClientId(clientId)) {
            return ApiResponse.ok(Map.of("left", false));
        }
        return ApiResponse.ok(room.leave(clientId));
    }

    private static ApiResponse<Map<String, Object>> checked(Map<String, Object> result) {
        if (result.containsKey("error")) {
            return ApiResponse.fail(String.valueOf(result.get("error")));
        }
        return ApiResponse.ok(result);
    }

    /** cards 形如 "3,17,29"，最多 20 张，拒绝空项与非数字 */
    private static int[] parseCards(String raw) {
        if (raw == null || raw.isEmpty()) {
            return null;
        }
        String[] parts = raw.split(",", -1);
        if (parts.length == 0 || parts.length > 20) {
            return null;
        }
        List<Integer> values = new ArrayList<>(parts.length);
        for (String part : parts) {
            String trimmed = part.trim();
            if (trimmed.isEmpty()) {
                return null;
            }
            try {
                values.add(Integer.parseInt(trimmed));
            } catch (NumberFormatException e) {
                return null;
            }
        }
        int[] result = new int[values.size()];
        for (int i = 0; i < result.length; i++) {
            result[i] = values.get(i);
        }
        return result;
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
            return "玩家";
        }
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < raw.length() && sb.length() < 16; i++) {
            char c = raw.charAt(i);
            if (!Character.isISOControl(c)) {
                sb.append(c);
            }
        }
        String value = sb.toString().trim();
        return value.isEmpty() ? "玩家" : value;
    }
}
