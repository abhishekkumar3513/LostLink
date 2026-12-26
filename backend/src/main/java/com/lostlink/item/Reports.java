package com.lostlink.item;

import jakarta.validation.constraints.*;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public final class Reports {
    private Reports() {}

    public enum Kind { LOST, FOUND }
    public enum End { CLOSED, WITHDRAWN }
    public enum Sort { RECENT, OLDEST, NEAREST }

    public record Form(
            @NotNull Kind kind,
            @NotBlank @Size(min=3,max=100) String title,
            @NotBlank @Size(max=40) String category,
            @Size(max=60) String subcategory,
            @NotBlank @Size(min=5,max=1500) String description,
            @Size(max=60) String brand,
            @Size(max=60) String model,
            @Size(max=40) String colour,
            @Size(max=400) String attributes,
            @NotBlank @Size(max=100) String area,
            @NotNull @DecimalMin("-90") @DecimalMax("90") Double lat,
            @NotNull @DecimalMin("-180") @DecimalMax("180") Double lng,
            @NotNull @PastOrPresent Instant occurredAt,
            @Size(max=1000) String privateDetails,
            @NotNull @Size(max=5) List<@NotNull UUID> retain,
            @NotNull @PositiveOrZero Long version) {}

    public record Filter(
            Kind kind, @Size(max=100) String q, @Size(max=40) String category,
            @Size(max=60) String brand, @Size(max=40) String colour,
            Instant from, Instant until,
            @DecimalMin("-90") @DecimalMax("90") Double lat,
            @DecimalMin("-180") @DecimalMax("180") Double lng,
            @DecimalMin("0.1") @DecimalMax("500") Double radiusKm,
            Sort sort, @Min(0) @Max(10000) Integer page, Boolean mine, UUID organization) {}

    public record Waypoint(@NotNull @DecimalMin("-90") @DecimalMax("90") Double lat,
                           @NotNull @DecimalMin("-180") @DecimalMax("180") Double lng) {}
    public record Route(@NotNull @Size(min=2,max=32) List<@NotNull @jakarta.validation.Valid Waypoint> points,
                        @NotNull @DecimalMin("0.1") @DecimalMax("25") Double widthKm,
                        Kind kind,@Min(0) @Max(10000) int page) {}

    public record Transition(@NotNull End status, @NotNull @PositiveOrZero Long version) {}

    public record Item(UUID id, boolean mine, Kind kind, String status, String title, String category,
                       String subcategory, String description, String brand, String model, String colour,
                       String attributes, String area, double lat, double lng, Instant occurredAt,
                       Instant createdAt, long version, List<UUID> photos, Double distanceKm) {}

    public record Detail(Item item, String privateDetails, UUID org, UUID desk, String intake) {}
    public record Page(List<Item> items, boolean hasMore) {}
    public record Counts(int lost, int found, int archived) {}
}
