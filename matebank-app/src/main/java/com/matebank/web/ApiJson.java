package com.matebank.web;

import java.io.IOException;
import java.util.Map;
import java.util.Collections;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import jakarta.servlet.http.HttpServletResponse;

final class ApiJson {
    private static final Gson GSON = new GsonBuilder().serializeNulls().create();

    private ApiJson() {
    }

    static void success(HttpServletResponse response, Object data) throws IOException {
        write(response, 200, Collections.singletonMap("data", data));
    }

    static void error(HttpServletResponse response, int status, String code, String message) throws IOException {
        write(response, status, Map.of("error", Map.of("code", code, "message", message)));
    }

    private static void write(HttpServletResponse response, int status, Object payload) throws IOException {
        String json = GSON.toJson(payload);
        response.setStatus(status);
        response.setContentType("application/json");
        response.setCharacterEncoding("UTF-8");
        response.setHeader("Cache-Control", "no-store");
        response.getWriter().write(json);
    }
}
