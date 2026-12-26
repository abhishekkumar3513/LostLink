package com.lostlink.matching;

import com.lostlink.item.Reports.Item;
import com.lostlink.item.Reports.Kind;
import java.text.Normalizer;
import java.time.Duration;
import java.util.*;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.stereotype.Component;

@Component
@EnableConfigurationProperties(RankingPolicy.class)
class Ranker {
    record Signals(Double image, Double text, Double location, Double attributes, Double time) {}
    record Evidence(double score, Signals components, Signals weights, Double distanceKm, Double elapsedHours,
                    List<String> reasons) {}

    private final RankingPolicy policy;

    Ranker(RankingPolicy policy) { this.policy = policy; }

    private static String normalize(String value) {
        return value == null ? "" : Normalizer.normalize(value, Normalizer.Form.NFKC)
                .toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}]+", "");
    }

    private static Double cosine(Double value) {
        return value == null ? null : Math.clamp(value, 0.0, 1.0);
    }

    private static double measure(Double value) { return value == null ? 0 : value; }

    Evidence compare(Item a, Item b, Double image, Double text, Double distanceKm) {
        if (a.id().equals(b.id()) || a.kind() == b.kind()) throw new IllegalArgumentException("Invalid pair");
        List<String> reasons = new ArrayList<>();
        String[] left = {a.category(),a.subcategory(),a.brand(),a.model(),a.colour(),a.attributes()};
        String[] right = {b.category(),b.subcategory(),b.brand(),b.model(),b.colour(),b.attributes()};
        String[] names = {"category","subcategory","brand","model","colour","other attributes"};
        int available = 0;
        List<String> equal = new ArrayList<>();
        for (int i=0; i<left.length; i++) {
            String l = normalize(left[i]);
            String r = normalize(right[i]);
            if (l.isBlank() || r.isBlank()) continue;
            available++;
            if (l.equals(r)) equal.add(names[i]);
        }
        Double attributes = available == 0 ? null : equal.size() / (double) available;
        if (!equal.isEmpty()) reasons.add("Same " + String.join(", ", equal) + ".");
        Double location = distanceKm == null ? null : Math.exp(-distanceKm / policy.distanceKm());
        if (distanceKm != null) reasons.add(String.format(Locale.ROOT, "Approximate locations %.1f km apart.", distanceKm));

        Item lost = a.kind() == Kind.LOST ? a : b;
        Item found = a.kind() == Kind.FOUND ? a : b;
        Double hours = null;
        Double time = null;
        if (lost.occurredAt() != null && found.occurredAt() != null) {
            hours = Duration.between(lost.occurredAt(),found.occurredAt()).toSeconds() / 3600.0;
            // Loss times can be estimates. Penalize reversed order without excluding the pair.
            time = Math.exp(-Math.abs(hours) / (24 * policy.days()));
            if (hours < -6) {
                time *= 0.35;
                reasons.add("Found time precedes the reported loss by more than six hours.");
            } else if (Math.abs(hours) <= 24) reasons.add("Reported times are within one day.");
        }
        if (image == null) reasons.add("No photo pair available. Other signals carry more weight.");
        else if (image >= 0.8) reasons.add("Strong visual similarity in the closest photo pair.");
        if (text != null && text >= 0.65) reasons.add("Similar public descriptions.");
        Signals signals = new Signals(cosine(image),cosine(text),location,attributes,time);
        double wi = image == null ? 0 : policy.image();
        double wt = text == null ? 0 : policy.text();
        double wl = location == null ? 0 : policy.location();
        double wa = attributes == null ? 0 : policy.attributes();
        double wh = time == null ? 0 : policy.time();
        double sum = wi + wt + wl + wa + wh;
        if (!(sum > 0)) throw new IllegalArgumentException("No weighted signal");
        double score = (wi * measure(signals.image()) + wt * measure(signals.text()) + wl * measure(location)
                + wa * measure(attributes) + wh * measure(time)) / sum;
        return new Evidence(Math.clamp(score,0.0,1.0),signals,new Signals(wi/sum,wt/sum,wl/sum,wa/sum,wh/sum),
                distanceKm,hours,List.copyOf(reasons));
    }
}
