package com.lostlink.item;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.micrometer.core.instrument.MeterRegistry;
import java.time.Duration;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

@Component
public class CategoryCache {
    public record CatalogChanged() {}
    static final String KEY="lostlink:v1:catalog:categories";
    private final StringRedisTemplate redis;
    private final ObjectMapper json;
    private final ReportQueries reports;
    private final MeterRegistry metrics;
    private final Duration ttl;

    CategoryCache(StringRedisTemplate redis,ObjectMapper json,ReportQueries reports,MeterRegistry metrics,
                  @Value("${lostlink.catalog-ttl}") Duration ttl) {
        this.redis=redis;
        this.json=json;
        this.reports=reports;
        this.metrics=metrics;
        this.ttl=ttl;
    }

    private void count(String result) {
        metrics.counter("lostlink.catalog","result",result).increment();
    }

    List<String> list() {
        if (ttl.isZero() || ttl.isNegative()) return reports.categories();
        try {
            String encoded=redis.opsForValue().get(KEY);
            if (encoded!=null) {
                var values=List.of(json.readValue(encoded,String[].class));
                count("hit");
                return values;
            }
            count("miss");
        } catch (DataAccessException | JsonProcessingException | NullPointerException ex) {
            count("fallback");
            return reports.categories();
        }
        var values=reports.categories();
        try {
            redis.opsForValue().set(KEY,json.writeValueAsString(values),ttl);
        } catch (DataAccessException | JsonProcessingException ex) { count("fallback"); }
        return values;
    }

    @TransactionalEventListener
    public void invalidate(CatalogChanged event) {
        try { redis.delete(KEY); }
        catch (DataAccessException ex) { count("fallback"); }
    }

    public Map<String,Long> stats() {
        var result=new LinkedHashMap<String,Long>();
        for (String key:List.of("hit","miss","fallback"))
            result.put(key,(long)metrics.counter("lostlink.catalog","result",key).count());
        return result;
    }
}
