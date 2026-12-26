package com.lostlink.status;

import com.fasterxml.jackson.annotation.JsonProperty;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

@Service
class Connectivity {
    private static final Logger log = LoggerFactory.getLogger(Connectivity.class);
    private final JdbcClient db;
    private final RestClient ml;

    Connectivity(JdbcClient db, RestClient.Builder builder, @Value("${lostlink.ml-url}") String url) {
        this.db = db;
        ml = builder.baseUrl(url).build();
    }

    @com.fasterxml.jackson.annotation.JsonIgnoreProperties(ignoreUnknown = true)
    record MlHealth(String status, @JsonProperty("models_loaded") Integer models, String inference) {}
    record Snapshot(boolean database, boolean ml, Integer modelsLoaded, String inference) {}

    Snapshot check() {
        boolean database = false;
        try {
            database = db.sql("""
                    SELECT count(*) = 2 FROM pg_extension
                    WHERE extname IN ('vector', 'postgis')
                    """).query(Boolean.class).single();
        } catch (DataAccessException ex) {
            log.warn("Database check failed ({})", ex.getClass().getSimpleName());
        }

        try {
            var health = ml.get().uri("/health").retrieve().body(MlHealth.class);
            if (health != null && "UP".equals(health.status()) && health.models() != null && health.models() >= 0) {
                return new Snapshot(database, true, health.models(), health.inference());
            }
        } catch (RestClientException ex) {
            log.warn("ML check failed ({})", ex.getClass().getSimpleName());
        }
        return new Snapshot(database, false, null, "unavailable");
    }
}
