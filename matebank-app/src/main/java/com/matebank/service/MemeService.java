package com.matebank.service;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpTimeoutException;
import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import java.util.regex.Pattern;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.Strictness;
import com.matebank.config.ApiConfig;
import com.matebank.integration.ImgflipClient;

public final class MemeService {
    public static final int MAX_BOXES = 20;
    private static final Gson GSON = new GsonBuilder().setStrictness(Strictness.STRICT).create();
    private static final Pattern TEMPLATE_ID = Pattern.compile("[0-9]+");
    private static final Pattern BLANK = Pattern.compile("[\\s\\uFEFF]*", Pattern.UNICODE_CHARACTER_CLASS);
    private static final Map<String, String> EXTENSIONS = Map.of(
            "image/jpeg", "jpg", "image/png", "png", "image/webp", "webp",
            "image/gif", "gif", "image/avif", "avif");

    private final ImgflipClient client;
    private final Supplier<String> apiKey;
    private final MemeDownloadRef refs;
    private volatile TemplateList latestTemplates;

    public MemeService() {
        this(new ImgflipClient(), ApiConfig::imgflipApiKey, Clock.systemUTC());
    }

    MemeService(ImgflipClient client, Supplier<String> apiKey, Clock clock) {
        this.client = client;
        this.apiKey = apiKey;
        this.refs = new MemeDownloadRef(clock);
    }

    public TemplateList templates() throws MemeException {
        TemplateList result = upstream(() -> {
            JsonElement memes = data(client.templates()).get("memes");
            if (memes == null || !memes.isJsonArray()) {
                throw new JsonParseException("Invalid Imgflip template list");
            }

            List<Template> items = new ArrayList<>();
            for (JsonElement element : memes.getAsJsonArray()) {
                JsonObject template = object(element);
                String id = requiredString(template, "id");
                if (!TEMPLATE_ID.matcher(id).matches()) {
                    throw new JsonParseException("Invalid Imgflip template ID");
                }
                URI preview = imageUrl(template);
                items.add(new Template(id, requiredString(template, "name"), preview.toASCIIString(),
                        boxCount(template)));
            }
            return new TemplateList(List.copyOf(items), false);
        });
        latestTemplates = result;
        return result;
    }

    public GeneratedMeme generate(String templateId, String topText, String bottomText) throws MemeException {
        validateId(templateId);
        String top = captionText(topText);
        String bottom = captionText(bottomText);
        if (top.isEmpty() && bottom.isEmpty()) {
            throw new MemeException(400, "INVALID_INPUT", "请至少填写一处文字");
        }

        String key = requireApiKey();
        return upstream(() -> generated(client.caption(key, templateId, top, bottom)));
    }

    public GeneratedMeme generate(String templateId, List<String> texts) throws MemeException {
        validateId(templateId);
        if (texts.isEmpty() || texts.size() > MAX_BOXES) {
            throw new MemeException(400, "INVALID_INPUT", "文字框数量超出范围");
        }

        List<String> captions = texts.stream().map(MemeService::captionText).toList();
        if (captions.stream().allMatch(String::isEmpty)) {
            throw new MemeException(400, "INVALID_INPUT", "请至少填写一处文字");
        }

        String key = requireApiKey();
        TemplateList available = latestTemplates;
        if (available == null) {
            available = templates();
        }
        Template template = available.items().stream().filter(item -> item.id().equals(templateId))
                .findFirst().orElseThrow(() -> new MemeException(400, "INVALID_INPUT", "请重新选择模板"));
        if (captions.size() != template.boxCount()) {
            throw new MemeException(400, "INVALID_INPUT", "文字框数量与模板不符，请刷新模板列表");
        }

        return upstream(() -> generated(template.boxCount() == 2
                ? client.caption(key, templateId, captions.get(0), captions.get(1))
                : client.caption(key, templateId, captions)));
    }

    private static void validateId(String templateId) throws MemeException {
        if (templateId == null || !TEMPLATE_ID.matcher(templateId).matches()) {
            throw new MemeException(400, "INVALID_INPUT", "请选择模板");
        }
    }

    private String requireApiKey() throws MemeException {
        String key = apiKey.get();
        if (key == null || key.isBlank()) {
            throw new MemeException(503, "MODULE_UNAVAILABLE", "表情包生成暂不可用，请检查 API 配置");
        }

        return key.strip();
    }

    private GeneratedMeme generated(ImgflipClient.Response response) throws IOException, MemeException {
        URI image = imageUrl(data(response));
        return new GeneratedMeme(image.toASCIIString(), refs.sign(image));
    }

    public Download download(String ref) throws MemeException {
        URI uri;
        try {
            uri = refs.resolve(ref);
            ImgflipClient.validateImage(uri);
        } catch (MemeDownloadRef.ExpiredException exception) {
            throw new MemeException(404, "MEME_DOWNLOAD_EXPIRED", "下载链接已过期，请重新生成表情包");
        } catch (IllegalArgumentException | IOException exception) {
            throw new MemeException(400, "INVALID_INPUT", "下载引用无效");
        }

        return upstream(() -> {
            ImgflipClient.Image image = client.download(uri);
            checkStatus(image.status());
            String extension = EXTENSIONS.get(image.mime());
            if (extension == null || image.bytes().length == 0) {
                throw new IOException("Invalid Imgflip image response");
            }
            return new Download("matebank-meme." + extension, image.mime(), image.bytes());
        });
    }

    private static String captionText(String value) {
        return value == null || BLANK.matcher(value).matches() ? "" : value;
    }

    private static int boxCount(JsonObject template) {
        JsonElement value = template.get("box_count");
        if (value != null && value.isJsonPrimitive() && value.getAsJsonPrimitive().isNumber()) {
            try {
                int count = value.getAsBigDecimal().intValueExact();
                if (count >= 1 && count <= MAX_BOXES) {
                    return count;
                }
            } catch (NumberFormatException | ArithmeticException exception) {
                throw new JsonParseException("Invalid Imgflip box count", exception);
            }
        }
        throw new JsonParseException("Invalid Imgflip box count");
    }

    private static JsonObject data(ImgflipClient.Response response) throws MemeException {
        checkStatus(response.status());
        JsonObject result = object(GSON.fromJson(response.body(), JsonElement.class));
        JsonElement success = result.get("success");
        if (success == null || !success.isJsonPrimitive() || !success.getAsJsonPrimitive().isBoolean()
                || !success.getAsBoolean()) {
            throw upstreamError();
        }
        return object(result.get("data"));
    }

    private static JsonObject object(JsonElement element) {
        if (element == null || !element.isJsonObject()) {
            throw new JsonParseException("Expected Imgflip object");
        }
        return element.getAsJsonObject();
    }

    private static URI imageUrl(JsonObject object) throws IOException {
        URI uri = URI.create(requiredString(object, "url"));
        ImgflipClient.validateImage(uri);
        return uri;
    }

    private static String requiredString(JsonObject object, String name) {
        JsonElement value = object.get(name);
        if (value == null || !value.isJsonPrimitive() || !value.getAsJsonPrimitive().isString()
                || value.getAsString().isBlank()) {
            throw new JsonParseException("Invalid Imgflip field");
        }
        return value.getAsString();
    }

    private static void checkStatus(int status) throws MemeException {
        if (status == 429) {
            throw new MemeException(503, "UPSTREAM_RATE_LIMIT", "表情包服务请求过多，请稍后重试");
        }
        if (status != 200) {
            throw upstreamError();
        }
    }

    private static <T> T upstream(Request<T> request) throws MemeException {
        try {
            return request.run();
        } catch (HttpTimeoutException exception) {
            throw new MemeException(504, "UPSTREAM_TIMEOUT", "表情包服务响应超时，请重试");
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new MemeException(500, "INTERNAL_ERROR", "表情包处理失败，请重试");
        } catch (IOException | JsonParseException | IllegalArgumentException exception) {
            throw upstreamError();
        }
    }

    private static MemeException upstreamError() {
        return new MemeException(502, "UPSTREAM_ERROR", "表情包服务暂时无法返回结果，请重试");
    }

    @FunctionalInterface
    private interface Request<T> {
        T run() throws IOException, InterruptedException, MemeException;
    }

    public record Template(String id, String name, String previewUrl, int boxCount) {
    }

    public record TemplateList(List<Template> items, boolean hasMore) {
    }

    public record GeneratedMeme(String imageUrl, String ref) {
    }

    public record Download(String filename, String mime, byte[] bytes) {
    }

    public static final class MemeException extends Exception {
        private final int status;
        private final String code;

        private MemeException(int status, String code, String message) {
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
