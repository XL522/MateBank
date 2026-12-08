package com.matebank.service;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import com.matebank.integration.JokeApiClient;

import java.io.IOException;
import java.net.http.HttpTimeoutException;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * 将 JokeAPI 数据映射为 MateBank JokeAPI 接口契约。
 */
public final class JokeService {
    private static final Map<String, String> CATEGORY_MAP = Map.of(
            "all", "Programming,Misc,Pun",
            "programming", "Programming",
            "misc", "Misc",
            "pun", "Pun"
    );
    private static final Set<String> ALLOWED_CATEGORIES =
            Set.of("Programming", "Misc", "Pun");
    private static final String[] BLOCKED_FLAGS =
            {"nsfw", "religious", "racist", "sexist", "explicit"};

    private final JokeApiClient client;

    public JokeService() {
        this(new JokeApiClient());
    }

    JokeService(JokeApiClient client) {
        this.client = client;
    }

    public JsonObject getRandomJoke(String requestedCategory) throws JokeException {
        String category = requestedCategory == null ? "all"
                : requestedCategory.toLowerCase(Locale.ROOT);
        String upstreamCategories = CATEGORY_MAP.get(category);
        if (upstreamCategories == null) {
            throw new JokeException(400, "INVALID_INPUT", "分类参数不合法");
        }

        try {
            JokeApiClient.Response response = client.fetch(upstreamCategories);
            if (response.status() == 429) {
                throw new JokeException(503, "UPSTREAM_RATE_LIMIT", "笑话服务请求过多，请稍后重试");
            }
            if (response.status() != 200) {
                throw upstreamError();
            }
            return mapResponse(response.body(), category);
        } catch (HttpTimeoutException exception) {
            throw new JokeException(504, "UPSTREAM_TIMEOUT", "笑话服务响应超时，请重试");
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new JokeException(502, "UPSTREAM_ERROR", "笑话服务请求失败，请重试");
        } catch (IOException | JsonParseException | IllegalStateException | IllegalArgumentException exception) {
            throw upstreamError();
        }
    }

    private static JsonObject mapResponse(String body, String requestedCategory) throws JokeException {
        JsonObject source;
        try {
            source = JsonParser.parseString(body).getAsJsonObject();
        } catch (RuntimeException exception) {
            throw upstreamError();
        }
        if (source == null || !source.has("error") || !isBoolean(source.get("error"))) {
            throw upstreamError();
        }

        if (source.get("error").getAsBoolean()) {
            // JokeAPI 106 表示当前筛选条件下没有匹配笑话。
            if (source.has("code") && isNumber(source.get("code"))
                    && source.get("code").getAsInt() == 106) {
                return null;
            }
            throw upstreamError();
        }

        if (!"en".equals(string(source.get("lang")))) {
            throw upstreamError();
        }

        String category = string(source.get("category"));
        if (category == null || !ALLOWED_CATEGORIES.contains(category)
                || (!"all".equals(requestedCategory)
                && !category.equals(CATEGORY_MAP.get(requestedCategory)))) {
            throw upstreamError();
        }

        JsonObject flags = object(source.get("flags"));
        for (String flag : BLOCKED_FLAGS) {
            if (!flags.has(flag) || !isBoolean(flags.get(flag))
                    || flags.get(flag).getAsBoolean()) {
                throw upstreamError();
            }
        }

        if (!isNumber(source.get("id")) || !isString(source.get("type"))) {
            throw upstreamError();
        }

        String type = source.get("type").getAsString();
        JsonArray lines = new JsonArray();
        if ("single".equals(type)) {
            String joke = string(source.get("joke"));
            if (joke == null || joke.isBlank()) {
                throw upstreamError();
            }
            lines.add(joke);
        } else if ("twopart".equals(type)) {
            String setup = string(source.get("setup"));
            String delivery = string(source.get("delivery"));
            if (setup == null || setup.isBlank() || delivery == null || delivery.isBlank()) {
                throw upstreamError();
            }
            lines.add(setup);
            lines.add(delivery);
        } else {
            throw upstreamError();
        }

        JsonObject data = new JsonObject();
        data.addProperty("id", source.get("id").getAsInt());
        data.addProperty("category", category.toLowerCase(Locale.ROOT));
        data.addProperty("type", type);
        data.add("lines", lines);
        return data;
    }

    private static JsonObject object(JsonElement value) throws JokeException {
        if (value == null || !value.isJsonObject()) {
            throw upstreamError();
        }
        return value.getAsJsonObject();
    }

    private static String string(JsonElement value) {
        return isString(value) ? value.getAsString() : null;
    }

    private static boolean isString(JsonElement value) {
        return value != null && value.isJsonPrimitive() && value.getAsJsonPrimitive().isString();
    }

    private static boolean isNumber(JsonElement value) {
        return value != null && value.isJsonPrimitive() && value.getAsJsonPrimitive().isNumber();
    }

    private static boolean isBoolean(JsonElement value) {
        return value != null && value.isJsonPrimitive() && value.getAsJsonPrimitive().isBoolean();
    }

    private static JokeException upstreamError() {
        return new JokeException(502, "UPSTREAM_ERROR", "笑话服务暂时无法返回结果，请重试");
    }

    public static final class JokeException extends Exception {
        private final int status;
        private final String code;

        public JokeException(int status, String code, String message) {
            super(message);
            this.status = status;
            this.code = code;
        }

        public int status() {
            return status;
        }

        public String code() {
            return code;
        }
    }
}
