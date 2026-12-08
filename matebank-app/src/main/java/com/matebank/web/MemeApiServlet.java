package com.matebank.web;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.Strictness;
import com.matebank.service.MemeService;
import com.matebank.service.MemeService.MemeException;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

@WebServlet(urlPatterns = {"/api/memes", "/api/memes/templates", "/api/memes/download"})
public final class MemeApiServlet extends HttpServlet {
    private static final Gson GSON = new GsonBuilder().setStrictness(Strictness.STRICT).create();
    private static final int MAX_REQUEST_BYTES = 64 * 1024;

    private final MemeService memes;

    public MemeApiServlet() {
        this(new MemeService());
    }

    MemeApiServlet(MemeService memes) {
        this.memes = memes;
    }

    @Override
    protected void doGet(HttpServletRequest request, HttpServletResponse response) throws IOException {
        String path = request.getServletPath();
        try {
            switch (path) {
                case "/api/memes/templates" -> ApiJson.success(response, memes.templates());
                case "/api/memes/download" -> download(request, response);
                default -> methodNotAllowed(response, "POST");
            }
        } catch (MemeException exception) {
            ApiJson.error(response, exception.status(), exception.code(), exception.getMessage());
        } catch (RuntimeException exception) {
            internalError(response, exception);
        }
    }

    @Override
    protected void doPost(HttpServletRequest request, HttpServletResponse response) throws IOException {
        if (!"/api/memes".equals(request.getServletPath())) {
            methodNotAllowed(response, "GET, HEAD");
            return;
        }
        byte[] bytes = request.getInputStream().readNBytes(MAX_REQUEST_BYTES + 1);
        if (bytes.length > MAX_REQUEST_BYTES) {
            ApiJson.error(response, 400, "INVALID_INPUT", "请求内容过长");
            return;
        }

        try {
            String json = StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(bytes)).toString();
            JsonObject input = GSON.fromJson(json, JsonObject.class);
            if (input == null) {
                throw new JsonParseException("Missing request body");
            }
            String templateId = text(input, "templateId");
            var generated = input.has("texts")
                    ? memes.generate(templateId, captions(input))
                    : memes.generate(templateId, text(input, "topText"), text(input, "bottomText"));
            ApiJson.success(response, Map.of(
                    "imageUrl", generated.imageUrl(),
                    "downloadPath", request.getContextPath() + "/api/memes/download?ref=" + generated.ref()));
        } catch (JsonParseException | CharacterCodingException exception) {
            ApiJson.error(response, 400, "INVALID_INPUT", "请输入有效的模板和文字");
        } catch (MemeException exception) {
            ApiJson.error(response, exception.status(), exception.code(), exception.getMessage());
        } catch (RuntimeException exception) {
            internalError(response, exception);
        }
    }

    private void download(HttpServletRequest request, HttpServletResponse response) throws IOException, MemeException {
        String[] refs = request.getParameterValues("ref");
        if (refs == null || refs.length != 1 || request.getParameterMap().size() != 1) {
            ApiJson.error(response, 400, "INVALID_INPUT", "下载请求只接受一个下载引用");
            return;
        }
        var file = memes.download(refs[0]);
        response.setContentType(file.mime());
        response.setHeader("Content-Disposition", "attachment; filename=\"" + file.filename() + "\"");
        response.setHeader("X-Content-Type-Options", "nosniff");
        response.setHeader("Cache-Control", "no-store");
        response.setContentLength(file.bytes().length);
        try {
            response.getOutputStream().write(file.bytes());
        } catch (IOException exception) {
            if (response.isCommitted()) {
                throw exception;
            }
            response.reset();
            ApiJson.error(response, 500, "INTERNAL_ERROR", "表情包下载失败，请重试");
        }
    }

    private static String text(JsonObject input, String field) {
        JsonElement value = input.get(field);
        if (value == null || value.isJsonNull()) {
            return null;
        }
        if (!value.isJsonPrimitive() || !value.getAsJsonPrimitive().isString()) {
            throw new JsonParseException("Expected text field");
        }
        return value.getAsString();
    }

    private static List<String> captions(JsonObject input) {
        JsonElement value = input.get("texts");
        if (input.has("topText") || input.has("bottomText") || !value.isJsonArray()
                || value.getAsJsonArray().size() > MemeService.MAX_BOXES) {
            throw new JsonParseException("Invalid texts array");
        }
        List<String> captions = new ArrayList<>();
        for (JsonElement caption : value.getAsJsonArray()) {
            if (!caption.isJsonPrimitive() || !caption.getAsJsonPrimitive().isString()) {
                throw new JsonParseException("Expected caption string");
            }
            captions.add(caption.getAsString());
        }
        return captions;
    }

    private static void methodNotAllowed(HttpServletResponse response, String allow) throws IOException {
        response.setHeader("Allow", allow);
        ApiJson.error(response, 405, "METHOD_NOT_ALLOWED", "此接口不支持该请求方式");
    }

    private void internalError(HttpServletResponse response, RuntimeException exception) throws IOException {
        log("Meme request failed internally: " + exception.getClass().getSimpleName());
        ApiJson.error(response, 500, "INTERNAL_ERROR", "表情包处理失败，请重试");
    }
}
