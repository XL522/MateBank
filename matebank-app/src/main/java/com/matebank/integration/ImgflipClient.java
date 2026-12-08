package com.matebank.integration;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpRequest;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Set;

public class ImgflipClient {
    private static final URI API = URI.create("https://api.imgflip.com/");
    private static final Set<String> MEDIA_HOSTS = Set.of("i.imgflip.com");
    private static final int MAX_IMAGE_URL_LENGTH = 2048;
    private static final int MAX_JSON_BYTES = 2 * 1024 * 1024;

    private final UpstreamHttp http;

    public ImgflipClient() {
        http = new UpstreamHttp();
    }

    ImgflipClient(UpstreamHttp.Transport transport) {
        http = new UpstreamHttp(transport);
    }

    public Response templates() throws IOException, InterruptedException {
        return json(request("get_memes").GET().build());
    }

    public Response caption(String key, String templateId, String topText, String bottomText)
            throws IOException, InterruptedException {
        return json(captionRequest(key, templateId, topText, bottomText));
    }

    static HttpRequest captionRequest(String key, String templateId, String topText, String bottomText) {
        return captionForm(key, "template_id=" + encode(templateId) + "&text0=" + encode(topText)
                + "&text1=" + encode(bottomText));
    }

    public Response caption(String key, String templateId, List<String> texts)
            throws IOException, InterruptedException {
        return json(captionRequest(key, templateId, texts));
    }

    static HttpRequest captionRequest(String key, String templateId, List<String> texts) {
        StringBuilder form = new StringBuilder("template_id=").append(encode(templateId));
        for (int index = 0; index < texts.size(); index++) {
            form.append('&').append(encode("boxes[" + index + "][text]"))
                    .append('=').append(encode(texts.get(index)));
        }
        return captionForm(key, form.toString());
    }

    private static HttpRequest captionForm(String key, String form) {
        return request("caption_image")
                .header("Authorization", "Bearer " + key)
                .header("Content-Type", "application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString(form, StandardCharsets.UTF_8))
                .build();
    }

    public Image download(URI uri) throws IOException, InterruptedException {
        validateImage(uri);
        var response = http.downloadImage(uri, MEDIA_HOSTS);
        return new Image(response.status(), response.mime(), response.body());
    }

    public static void validateImage(URI uri) throws IOException {
        UpstreamHttp.checkAddress(uri, MEDIA_HOSTS);
        if (uri.toASCIIString().length() > MAX_IMAGE_URL_LENGTH
                || uri.getRawPath().isEmpty() || "/".equals(uri.getRawPath())) {
            throw new IOException("Invalid Imgflip image path");
        }
    }

    private Response json(HttpRequest request) throws IOException, InterruptedException {
        var response = http.send(request, info -> info.statusCode() == 200
                ? UpstreamHttp.limitedBody(MAX_JSON_BYTES, false)
                : UpstreamHttp.limitedBody(0, true), UpstreamHttp.deadline());
        return new Response(response.statusCode(), new String(response.body(), StandardCharsets.UTF_8));
    }

    private static HttpRequest.Builder request(String endpoint) {
        return HttpRequest.newBuilder(API.resolve(endpoint))
                .timeout(UpstreamHttp.REQUEST_TIMEOUT)
                .header("Accept", "application/json");
    }

    private static String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }

    public record Response(int status, String body) {
    }

    public record Image(int status, String mime, byte[] bytes) {
    }
}
