package com.matebank.web;

import com.matebank.service.JokeService;
import com.matebank.service.JokeService.JokeException;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import java.io.IOException;
import java.util.Set;

@WebServlet("/api/jokes/random")
public final class JokeApiServlet extends HttpServlet {
    private static final Set<String> CATEGORIES =
            Set.of("all", "programming", "misc", "pun");

    private final JokeService jokes;

    public JokeApiServlet() {
        this(new JokeService());
    }

    JokeApiServlet(JokeService jokes) {
        this.jokes = jokes;
    }

    @Override
    protected void doGet(HttpServletRequest request, HttpServletResponse response)
            throws IOException {
        request.setCharacterEncoding("UTF-8");

        String category = request.getParameter("category");
        if (category == null || category.isBlank()) {
            category = "all";
        } else {
            category = category.strip().toLowerCase(java.util.Locale.ROOT);
        }

        if (!CATEGORIES.contains(category)) {
            ApiJson.error(response, 400, "INVALID_INPUT", "分类参数不合法");
            return;
        }

        try {
            ApiJson.success(response, jokes.getRandomJoke(category));
        } catch (JokeException exception) {
            ApiJson.error(response, exception.status(), exception.code(), exception.getMessage());
        } catch (RuntimeException exception) {
            log("JokeAPI request failed internally: " + exception.getClass().getSimpleName());
            ApiJson.error(response, 500, "INTERNAL_ERROR", "笑话模块处理失败，请重试");
        }
    }
}
