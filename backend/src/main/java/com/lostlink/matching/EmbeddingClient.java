package com.lostlink.matching;

import com.lostlink.item.PhotoStore;
import com.lostlink.item.Reports.Item;
import java.time.Duration;
import java.util.Arrays;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

@Component
class EmbeddingClient {
    static final String TEXT = "sentence-transformers/all-MiniLM-L6-v2@1110a243fdf4706b3f48f1d95db1a4f5529b4d41";
    static final String IMAGE = "laion/CLIP-ViT-B-32-laion2B-s34B-b79K@1a25a446712ba5ee05982a381eed697ef9b435cf";

    record Input(String text, List<byte[]> images) {}
    record Vectors(float[] text, List<float[]> images, String textModel, String imageModel) {}
    private final RestClient client;
    private final PhotoStore photos;

    EmbeddingClient(RestClient.Builder builder, PhotoStore photos, @Value("${lostlink.ml-url}") String url,
                    @Value("${lostlink.ml-secret}") String secret) {
        this.photos = photos;
        var transport = new SimpleClientHttpRequestFactory();
        transport.setConnectTimeout(Duration.ofSeconds(2));
        transport.setReadTimeout(Duration.ofSeconds(20));
        this.client = builder.baseUrl(url).requestFactory(transport).defaultHeader("X-ML-Key",secret).build();
    }

    String inference() {
        try {
            var health = client.get().uri("/health").retrieve().body(com.fasterxml.jackson.databind.JsonNode.class);
            return health == null ? "failed" : health.path("inference").asText();
        } catch (org.springframework.web.client.RestClientException ex) {
            return "failed";
        }
    }

    Input input(Item item) {
        return new Input(description(item), item.photos().stream()
                .map(id -> photos.reportPhoto(item.id(),item.version(),id)).toList());
    }

    Vectors encode(Item item) {
        var features = input(item);
        var output = client.post().uri("/internal/embed").body(features).retrieve().body(Vectors.class);
        validate(output,features.images().size());
        return output;
    }

    static void validate(Vectors output,int photos) {
        if (output == null || !TEXT.equals(output.textModel()) || !IMAGE.equals(output.imageModel())
                || output.images() == null || output.images().size() != photos)
            throw new IllegalArgumentException("Unexpected embedding contract");
        vector(output.text(),384);
        output.images().forEach(v -> vector(v,512));
    }

    static String description(Item item) {
        return String.join(" ",item.title(),item.category(),item.subcategory(),item.colour(),
                item.brand(),item.model(),item.attributes(),item.description()).replaceAll("\\s+"," ").strip();
    }

    static String vector(float[] values, int size) {
        if (values == null || values.length != size) throw new IllegalArgumentException("Wrong embedding size");
        double normSquared = 0;
        for (float x : values) normSquared += (double)x * x;
        if (!Double.isFinite(normSquared) || Math.abs(normSquared-1) > .001)
            throw new IllegalArgumentException("Expected a unit vector");
        return Arrays.toString(values);
    }
}
