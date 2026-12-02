package com.matebank.service;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpTimeoutException;
import java.nio.ByteBuffer;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.Map;
import java.util.regex.Pattern;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Supplier;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.Strictness;
import com.matebank.config.ApiConfig;
import com.matebank.integration.UnsplashClient;

public final class PhotoService {
    private static final Gson GSON = new GsonBuilder().setStrictness(Strictness.STRICT).create();

    private static final Pattern PHOTO_ID = Pattern.compile("[A-Za-z0-9_-]{1,128}");
    private static final Map<String, String> EXTENSIONS = Map.of(
            "image/jpeg", "jpg", "image/png", "png", "image/webp", "webp",
            "image/gif", "gif", "image/avif", "avif");
    private static final HexFormat HEX = HexFormat.of();
    private static final int AVIF_BRAND = 0x61766966;
    private static final int AVIF_SEQUENCE_BRAND = 0x61766973;

    private final UnsplashClient client;
    private final Supplier<String> accessKey;

    public PhotoService() {
        this(new UnsplashClient(), ApiConfig::unsplashAccessKey);
    }

    PhotoService(UnsplashClient client, Supplier<String> accessKey) {
        this.client = client;
        this.accessKey = accessKey;
    }

    public PhotoPage search(String query, int page) throws PhotoException {
        String key = requireAccessKey();
        try {
            var response = client.search(key, query, page);
            checkStatus(response.status(), false);
            return mapPage(response.body(), page);
        } catch (HttpTimeoutException exception) {
            throw new PhotoException(504, "UPSTREAM_TIMEOUT", "图片服务响应超时，请重试");
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new PhotoException(500, "INTERNAL_ERROR", "图片模块处理失败，请重试");
        } catch (IOException | JsonParseException | IllegalArgumentException | IllegalStateException exception) {
            throw upstreamError();
        }
    }

    public PhotoFile download(String id) throws PhotoException {
        if (id == null || !PHOTO_ID.matcher(id).matches()) {
            throw new PhotoException(400, "INVALID_INPUT", "图片 ID 无效");
        }
        String key = requireAccessKey();
        try {
            var response = client.photo(key, id);
            checkStatus(response.status(), true);
            JsonObject metadata = GSON.fromJson(response.body(), JsonObject.class);
            if (metadata == null) {
                throw new JsonParseException("Missing image metadata");
            }
            URI tracking = URI.create(required(object(metadata, "links"), "download_location"));
            URI media = URI.create(required(object(metadata, "urls"), "full"));
            client.validateDownloadLocations(id, tracking, media);
            checkStatus(client.trackDownload(key, tracking), true);
            var image = client.downloadImage(media);
            checkStatus(image.status(), true);
            String extension = EXTENSIONS.get(image.mime());
            if (extension == null || !matchesType(image.mime(), image.body())) {
                throw new IOException("Image bytes do not match the declared content type");
            }
            return new PhotoFile("matebank-" + id + "." + extension, image.mime(), image.body());
        } catch (HttpTimeoutException exception) {
            throw new PhotoException(504, "UPSTREAM_TIMEOUT", "图片服务响应超时，请重试");
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new PhotoException(500, "INTERNAL_ERROR", "图片模块处理失败，请重试");
        } catch (IOException | JsonParseException | IllegalArgumentException | IllegalStateException exception) {
            throw new PhotoException(502, "UPSTREAM_ERROR", "图片下载失败，请重试");
        }
    }

    private String requireAccessKey() throws PhotoException {
        String key = accessKey.get();
        if (key == null || key.isBlank()) {
            throw new PhotoException(503, "MODULE_UNAVAILABLE", "图片模块暂不可用，请检查 API 配置");
        }
        return key.strip();
    }

    private static void checkStatus(int status, boolean download) throws PhotoException {
        if (status == 200) {
            return;
        }
        if (status == 429) {
            throw new PhotoException(503, "UPSTREAM_RATE_LIMIT", "图片服务请求过多，请稍后重试");
        }
        if (download && status == 404) {
            throw new PhotoException(404, "PHOTO_NOT_FOUND", "图片不存在");
        }
        throw upstreamError();
    }

    private static boolean matchesType(String mime, byte[] bytes) {
        return switch (mime) {
            case "image/jpeg" -> hasSignature(bytes, 0, "ffd8ff");
            case "image/png" -> hasSignature(bytes, 0, "89504e470d0a1a0a");
            case "image/webp" -> hasSignature(bytes, 0, "52494646") && hasSignature(bytes, 8, "57454250");
            case "image/gif" -> hasSignature(bytes, 0, "474946383761") || hasSignature(bytes, 0, "474946383961");
            case "image/avif" -> isAvif(bytes);
            default -> false;
        };
    }

    private static boolean isAvif(byte[] bytes) {
        if (bytes.length < 16 || !hasSignature(bytes, 4, "66747970")) {
            return false;
        }
        ByteBuffer fileTypeBox = ByteBuffer.wrap(bytes);
        long boxSize = Integer.toUnsignedLong(fileTypeBox.getInt(0));
        if (boxSize < 16 || boxSize > bytes.length) {
            return false;
        }
        if (isAvifBrand(fileTypeBox.getInt(8))) {
            return true;
        }
        for (int offset = 16; offset <= boxSize - 4; offset += 4) {
            if (isAvifBrand(fileTypeBox.getInt(offset))) {
                return true;
            }
        }
        return false;
    }

    private static boolean isAvifBrand(int brand) {
        return brand == AVIF_BRAND || brand == AVIF_SEQUENCE_BRAND;
    }

    private static boolean hasSignature(byte[] bytes, int offset, String hex) {
        byte[] signature = HEX.parseHex(hex);
        int end = offset + signature.length;
        return bytes.length >= end && Arrays.equals(bytes, offset, end, signature, 0, signature.length);
    }

    private static PhotoPage mapPage(String body, int page) {
        JsonObject result = GSON.fromJson(body, JsonObject.class);
        if (result == null || !result.has("total_pages") || !result.has("results")) {
            throw new JsonParseException("Missing search results");
        }
        JsonElement pageCount = result.get("total_pages");
        JsonElement resultItems = result.get("results");
        if (!pageCount.isJsonPrimitive() || !pageCount.getAsJsonPrimitive().isNumber() || !resultItems.isJsonArray()) {
            throw new JsonParseException("Invalid search metadata");
        }
        JsonArray results = resultItems.getAsJsonArray();
        int totalPages;
        try {
            totalPages = pageCount.getAsBigDecimal().intValueExact();
        } catch (ArithmeticException exception) {
            throw new JsonParseException("Invalid number of pages", exception);
        }
        if (totalPages < 0) {
            throw new JsonParseException("Negative number of pages");
        }

        List<Photo> items = new ArrayList<>();
        for (JsonElement element : results) {
            if (items.size() == UnsplashClient.PAGE_SIZE) {
                break;
            }
            JsonObject photo = element.getAsJsonObject();
            JsonObject user = object(photo, "user");
            String alt = string(photo.get("alt_description"));
            items.add(new Photo(
                    required(photo, "id"),
                    httpsUrl(required(object(photo, "urls"), "regular"), "images.unsplash.com", "plus.unsplash.com"),
                    pageUrl(object(photo, "links")),
                    alt == null || alt.isBlank() ? "Unsplash 图片" : alt,
                    required(user, "name"),
                    pageUrl(object(user, "links"))));
        }

        boolean hasMore = !items.isEmpty() && page < totalPages;
        return new PhotoPage(items, hasMore, hasMore ? page + 1 : null);
    }

    private static JsonObject object(JsonObject parent, String property) {
        JsonElement value = parent.get(property);
        if (value == null || !value.isJsonObject()) {
            throw new JsonParseException("Missing object in search response");
        }
        return value.getAsJsonObject();
    }

    private static String string(JsonElement value) {
        return value != null && value.isJsonPrimitive() && value.getAsJsonPrimitive().isString()
                ? value.getAsString() : null;
    }

    private static String required(JsonObject object, String property) {
        String value = string(object.get(property));
        if (value == null || value.isBlank()) {
            throw new JsonParseException("Missing field in search response");
        }
        return value;
    }

    private static String pageUrl(JsonObject links) {
        String value = required(links, "html");
        URI uri = URI.create(value);
        if ("http".equalsIgnoreCase(uri.getScheme()) && uri.getPort() == -1) {
            value = "https" + value.substring(uri.getScheme().length());
        }
        return httpsUrl(value, "unsplash.com");
    }

    private static String httpsUrl(String value, String... hosts) {
        URI uri = URI.create(value);
        String host = uri.getHost();
        if (!"https".equalsIgnoreCase(uri.getScheme()) || uri.getRawUserInfo() != null
                || (uri.getPort() != -1 && uri.getPort() != 443)
                || host == null || !List.of(hosts).contains(host.toLowerCase(Locale.ROOT))) {
            throw new JsonParseException("Unexpected address in search response");
        }
        return value;
    }

    private static PhotoException upstreamError() {
        return new PhotoException(502, "UPSTREAM_ERROR", "图片服务暂时无法返回结果，请重试");
    }

    public record PhotoFile(String filename, String mime, byte[] bytes) {
    }

    public record Photo(String id, String previewUrl, String sourceUrl, String altText,
                        String photographerName, String photographerUrl) {
    }

    public record PhotoPage(List<Photo> items, boolean hasMore, Integer nextPage) {
    }

    public static final class PhotoException extends Exception {
        private final int status;
        private final String code;

        private PhotoException(int status, String code, String message) {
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
