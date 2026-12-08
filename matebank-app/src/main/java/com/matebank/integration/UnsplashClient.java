package com.matebank.integration;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpRequest;
import java.nio.charset.StandardCharsets;
import java.util.Set;

public class UnsplashClient {
    public static final int PAGE_SIZE = 12;

    private static final String API_HOST = "api.unsplash.com";
    private static final Set<String> MEDIA_HOSTS = Set.of("images.unsplash.com", "plus.unsplash.com", "hd.unsplash.com");
    private static final int MAX_JSON_BYTES = 2 * 1024 * 1024;
    static final int MAX_IMAGE_BYTES = UpstreamHttp.MAX_IMAGE_BYTES;

    private final UpstreamHttp http;

    public UnsplashClient() {
        http = new UpstreamHttp();
    }

    UnsplashClient(UpstreamHttp.Transport transport) {
        http = new UpstreamHttp(transport);
    }

    public SearchResponse search(String accessKey, String query, int page)
            throws IOException, InterruptedException {
        return json(searchRequest(accessKey, query, page));
    }

    public SearchResponse photo(String accessKey, String id) throws IOException, InterruptedException {
        return json(apiRequest(accessKey, URI.create("https://" + API_HOST + "/photos/" + id)));
    }

    public int trackDownload(String accessKey, URI location) throws IOException, InterruptedException {
        UpstreamHttp.checkAddress(location, Set.of(API_HOST));
        return json(apiRequest(accessKey, location)).status();
    }

    public void validateDownloadLocations(String id, URI tracking, URI media) throws IOException {
        UpstreamHttp.checkAddress(tracking, Set.of(API_HOST));
        if (!("/photos/" + id + "/download").equals(tracking.getRawPath())) {
            throw new IOException("Unexpected download tracking path");
        }
        UpstreamHttp.checkAddress(media, MEDIA_HOSTS);
    }

    public MediaResponse downloadImage(URI location) throws IOException, InterruptedException {
        var response = http.downloadImage(location, MEDIA_HOSTS);
        return new MediaResponse(response.status(), response.mime(), response.body());
    }

    private SearchResponse json(HttpRequest request) throws IOException, InterruptedException {
        var response = http.send(request,
                info -> UpstreamHttp.limitedBody(MAX_JSON_BYTES, false), UpstreamHttp.deadline());
        return new SearchResponse(response.statusCode(), new String(response.body(), StandardCharsets.UTF_8));
    }

    static HttpRequest searchRequest(String accessKey, String query, int page) {
        String encoded = URLEncoder.encode(query, StandardCharsets.UTF_8);
        URI uri = URI.create("https://" + API_HOST + "/search/photos?query=" + encoded
                + "&page=" + page + "&per_page=" + PAGE_SIZE);
        return apiRequest(accessKey, uri);
    }

    private static HttpRequest apiRequest(String accessKey, URI uri) {
        return HttpRequest.newBuilder(uri)
                .timeout(UpstreamHttp.REQUEST_TIMEOUT)
                .header("Authorization", "Client-ID " + accessKey)
                .header("Accept-Version", "v1")
                .header("Accept", "application/json")
                .GET().build();
    }

    public record SearchResponse(int status, String body) {
    }

    public record MediaResponse(int status, String mime, byte[] body) {
    }
}
