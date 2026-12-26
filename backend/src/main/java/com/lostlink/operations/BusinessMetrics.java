package com.lostlink.operations;

import io.micrometer.core.instrument.MeterRegistry;
import java.util.concurrent.atomic.AtomicLong;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
class BusinessMetrics {
    private final JdbcClient db;
    private final AtomicLong failed;
    private final AtomicLong returns;

    BusinessMetrics(JdbcClient db,MeterRegistry registry) {
        this.db=db;
        failed=registry.gauge("lostlink.jobs.failed",new AtomicLong());
        returns=registry.gauge("lostlink.recoveries",new AtomicLong());
    }

    @Scheduled(fixedDelay=15000)
    void refresh() {
        db.sql("""
                select (select count(*) from processing_jobs where state='FAILED'),
                       (select count(*) from recoveries)
                """).query((row,n)->{
            failed.set(row.getLong(1));
            returns.set(row.getLong(2));
            return true;
        }).single();
    }
}
