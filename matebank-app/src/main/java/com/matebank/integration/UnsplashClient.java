package com.matebank.integration;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpHeaders;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Flow;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

public class UnsplashClient {
    public static final int PAGE_SIZE = 12;

    private static final String API_HOST = "api.unsplash.com";
    private static final Set<String> MEDIA_HOSTS = Set.of("images.unsplash.com", "plus.unsplash.com", "hd.unsplash.com");
    private static final Set<Integer> REDIRECTS = Set.of(301, 302, 303, 307, 308);
    private static final int MAX_REDIRECTS = 3;
    private static final int MAX_JSON_BYTES = 2 * 1024 * 1024;
    static final int MAX_IMAGE_BYTES = 20 * 1024 * 1024;
    private static final Duration REQUEST_TIMEOUT = Duration.ofSeconds(10);


    private final Transport transport;

    public UnsplashClient() {
        this((request, handler) -> SharedHttp.CLIENT.sendAsync(request, handler));
    }

    UnsplashClient(Transport transport) {
        this.transport = transport;
    }

    public SearchResponse search(String accessKey, String query, int page)
            throws IOException, InterruptedException {
        return json(searchRequest(accessKey, query, page));
    }

    public SearchResponse photo(String accessKey, String id) throws IOException, InterruptedException {
        return json(apiRequest(accessKey, URI.create("https://" + API_HOST + "/photos/" + id)));
    }

    public int trackDownload(String accessKey, URI location) throws IOException, InterruptedException {
        checkAddress(location, Set.of(API_HOST));
        return json(apiRequest(accessKey, location)).status();
    }

    public void validateDownloadLocations(String id, URI tracking, URI media) throws IOException {
        checkAddress(tracking, Set.of(API_HOST));
        if (!("/photos/" + id + "/download").equals(tracking.getRawPath())) {
            throw new IOException("Unexpected download tracking path");
        }
        checkAddress(media, MEDIA_HOSTS);
    }

    public MediaResponse downloadImage(URI location) throws IOException, InterruptedException {
        long deadline = deadline();
        for (int redirects = 0; ; redirects++) {
            checkAddress(location, MEDIA_HOSTS);
            HttpRequest request = HttpRequest.newBuilder(location)
                    .timeout(REQUEST_TIMEOUT)
                    .header("Accept", "image/jpeg, image/png, image/webp, image/gif, image/avif")
                    .GET().build();
            var response = send(request, imageHandler(), deadline);
            if (!REDIRECTS.contains(response.statusCode())) {
                String mime = response.statusCode() == 200 ? imageType(response.headers()) : null;
                return new MediaResponse(response.statusCode(), mime, response.body());
            }
            if (redirects >= MAX_REDIRECTS) {
                throw new IOException("Too many image redirects");
            }
            String next = response.headers().firstValue("Location")
                    .orElseThrow(() -> new IOException("Missing redirect location"));
            location = location.resolve(next);
        }
    }

    private static HttpResponse.BodyHandler<byte[]> imageHandler() {
        return info -> {
            if (info.statusCode() != 200) {
                // Ignore redirect/error bodies, closing their subscriptions immediately.
                return limitedBody(0, true);
            }
            try {
                imageType(info.headers());
                long length = info.headers().firstValueAsLong("Content-Length").orElse(-1);
                if (length == 0 || length > MAX_IMAGE_BYTES || length < -1) {
                    throw new IOException("Invalid image size");
                }
                return limitedBody(MAX_IMAGE_BYTES, false);
            } catch (IOException exception) {
                throw new UncheckedIOException(exception);
            }
        };
    }

    private static String imageType(HttpHeaders headers) throws IOException {
        String mime = headers.firstValue("Content-Type").orElse("").split(";", 2)[0]
                .strip().toLowerCase(Locale.ROOT);
        if (!Set.of("image/jpeg", "image/png", "image/webp", "image/gif", "image/avif").contains(mime)) {
            throw new IOException("Unexpected image content type");
        }
        return mime;
    }

    private static void checkAddress(URI uri, Set<String> hosts) throws IOException {
        String host = uri.getHost();
        if (!"https".equalsIgnoreCase(uri.getScheme()) || host == null
                || !hosts.contains(host.toLowerCase(Locale.ROOT))
                || uri.getRawUserInfo() != null || uri.getRawFragment() != null
                || (uri.getPort() != -1 && uri.getPort() != 443)) {
            throw new IOException("Unexpected Unsplash request destination");
        }
    }

    private SearchResponse json(HttpRequest request) throws IOException, InterruptedException {
        var response = send(request, info -> limitedBody(MAX_JSON_BYTES, false), deadline());
        return new SearchResponse(response.statusCode(), new String(response.body(), StandardCharsets.UTF_8));
    }

    private HttpResponse<byte[]> send(HttpRequest request, HttpResponse.BodyHandler<byte[]> handler, long deadline)
            throws IOException, InterruptedException {
        long remaining = deadline - System.nanoTime();
        if (remaining <= 0) {
            throw new HttpTimeoutException("Unsplash request timed out");
        }
        var pending = transport.send(request, handler);
        try {
            return pending.get(remaining, TimeUnit.NANOSECONDS);
        } catch (TimeoutException exception) {
            pending.cancel(true);
            throw new HttpTimeoutException("Unsplash request timed out");
        } catch (InterruptedException exception) {
            pending.cancel(true);
            throw exception;
        } catch (ExecutionException exception) {
            if (exception.getCause() instanceof IOException failure) {
                throw failure;
            }
            throw new IOException("Unsplash request failed", exception.getCause());
        }
    }

    private static long deadline() {
        return System.nanoTime() + REQUEST_TIMEOUT.toNanos();
    }

    static HttpRequest searchRequest(String accessKey, String query, int page) {
        String encoded = URLEncoder.encode(query, StandardCharsets.UTF_8);
        URI uri = URI.create("https://" + API_HOST + "/search/photos?query=" + encoded
                + "&page=" + page + "&per_page=" + PAGE_SIZE);
        return apiRequest(accessKey, uri);
    }

    private static HttpRequest apiRequest(String accessKey, URI uri) {
        return HttpRequest.newBuilder(uri)
                .timeout(REQUEST_TIMEOUT)
                .header("Authorization", "Client-ID " + accessKey)
                .header("Accept-Version", "v1")
                .header("Accept", "application/json")
                .GET().build();
    }

    private static HttpResponse.BodySubscriber<byte[]> limitedBody(int maxBytes, boolean ignore) {
        var target = HttpResponse.BodySubscribers.ofByteArray();
        return new HttpResponse.BodySubscriber<>() {
            private Flow.Subscription subscription;
            private long size;
            private boolean stopped;

            @Override
            public CompletionStage<byte[]> getBody() {
                return target.getBody();
            }

            @Override
            public void onSubscribe(Flow.Subscription subscription) {
                this.subscription = subscription;
                target.onSubscribe(subscription);
                if (ignore) {
                    stopped = true;
                    target.onComplete();
                    subscription.cancel();
                }
            }

            @Override
            public void onNext(List<ByteBuffer> buffers) {
                if (stopped) {
                    return;
                }
                for (ByteBuffer buffer : buffers) {
                    size += buffer.remaining();
                }
                if (size > maxBytes) {
                    stopped = true;
                    target.onError(new IOException("Unsplash response exceeds the size limit"));
                    subscription.cancel();
                    return;
                }
                target.onNext(buffers);
            }

            @Override
            public void onError(Throwable failure) {
                if (!stopped) {
                    target.onError(failure);
                }
            }

            @Override
            public void onComplete() {
                if (!stopped) {
                    target.onComplete();
                }
            }
        };
    }

    private static final class SharedHttp {
        private static final HttpClient CLIENT = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(3))
                .followRedirects(HttpClient.Redirect.NEVER)
                .build();
    }

    @FunctionalInterface
    interface Transport {
        CompletableFuture<HttpResponse<byte[]>> send(HttpRequest request, HttpResponse.BodyHandler<byte[]> handler);
    }

    public record SearchResponse(int status, String body) {
    }

    public record MediaResponse(int status, String mime, byte[] body) {
    }
}

