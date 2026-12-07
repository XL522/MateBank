package com.matebank.web;

import java.io.IOException;

import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * 向 GIF 页面提供 GIPHY 客户端 Key。
 *
 * <p>GIPHY 允许浏览器使用客户端 Key 直连其 API，因此该 Key 会出现在页面请求中。
 * Key 只从 Tomcat 进程环境变量读取，不写入仓库、JSP 或前端脚本。</p>
 */
@WebServlet("/api/gifs/config")
public class GifConfigServlet extends HttpServlet {
    static final String API_KEY_ENV = "GIPHY_API_KEY";

    @Override
    protected void doGet(HttpServletRequest request, HttpServletResponse response) throws IOException {
        response.setContentType("application/json");
        response.setCharacterEncoding("UTF-8");
        response.setHeader("Cache-Control", "no-store");
        response.setHeader("X-Content-Type-Options", "nosniff");

        String apiKey = System.getenv(API_KEY_ENV);
        apiKey = apiKey == null ? "" : apiKey.trim();

        StringBuilder json = new StringBuilder(96);
        json.append("{\"data\":{\"configured\":").append(!apiKey.isEmpty());
        json.append(",\"apiKey\":");
        appendJsonString(json, apiKey);
        json.append("}}");
        response.getWriter().write(json.toString());
    }

    private static void appendJsonString(StringBuilder out, String value) {
        out.append('"');
        for (int i = 0; i < value.length(); i++) {
            char ch = value.charAt(i);
            switch (ch) {
                case '"' -> out.append("\\\"");
                case '\\' -> out.append("\\\\");
                case '\b' -> out.append("\\b");
                case '\f' -> out.append("\\f");
                case '\n' -> out.append("\\n");
                case '\r' -> out.append("\\r");
                case '\t' -> out.append("\\t");
                default -> {
                    if (ch < 0x20) {
                        out.append(String.format("\\u%04x", (int) ch));
                    } else {
                        out.append(ch);
                    }
                }
            }
        }
        out.append('"');
    }
}
