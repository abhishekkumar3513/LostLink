package com.lostlink.matching;

import jakarta.validation.constraints.*;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties("lostlink.matching")
public record RankingPolicy(
        @DefaultValue("0.40") @PositiveOrZero double image,
        @DefaultValue("0.25") @Positive double text,
        @DefaultValue("0.15") @PositiveOrZero double location,
        @DefaultValue("0.10") @PositiveOrZero double attributes,
        @DefaultValue("0.10") @PositiveOrZero double time,
        @DefaultValue("5") @Positive double distanceKm,
        @DefaultValue("7") @Positive double days,
        @DefaultValue("0.48") @DecimalMin("0") @DecimalMax("1") double threshold,
        @DefaultValue("10") @Min(1) @Max(50) int topK,
        @DefaultValue("50") @Min(1) @Max(250) int pool) {
    String version() {
        return "weighted-v1:" + image + ":" + text + ":" + location + ":" + attributes + ":" + time
                + ":" + distanceKm + ":" + days + ":" + pool;
    }
}
