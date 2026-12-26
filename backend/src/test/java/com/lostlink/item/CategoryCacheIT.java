package com.lostlink.item;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.time.Duration;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.support.TransactionTemplate;

@SpringBootTest
class CategoryCacheIT {
    @Autowired StringRedisTemplate redis;
    @Autowired ReportQueries reports;
    @Autowired CategoryCache cache;
    @Autowired ObjectMapper json;
    @Autowired TransactionTemplate tx;
    @Autowired ApplicationEventPublisher events;
    @Autowired PhotoStore photos;
    @Autowired ReportService service;

    @Test void commitEvictsAndFailureFallsBack() {
        redis.delete(CategoryCache.KEY);
        assertEquals(reports.categories(),cache.list());
        assertTrue(redis.getExpire(CategoryCache.KEY)>0);
        tx.executeWithoutResult(s->{
            events.publishEvent(new CategoryCache.CatalogChanged());
            s.setRollbackOnly();
        });
        assertTrue(redis.hasKey(CategoryCache.KEY));
        tx.executeWithoutResult(s->events.publishEvent(new CategoryCache.CatalogChanged()));
        assertFalse(redis.hasKey(CategoryCache.KEY));
        var disconnected=mock(StringRedisTemplate.class);
        when(disconnected.opsForValue()).thenThrow(new RedisConnectionFailureException("offline"));
        var offline=new CategoryCache(disconnected,json,reports,new SimpleMeterRegistry(),Duration.ofMinutes(1));
        assertEquals(reports.categories(),offline.list());
        assertEquals(1L,offline.stats().get("fallback"));
    }

    @Test void compareCatalogResponses() throws Exception {
        var direct=new CategoryCache(redis,json,reports,new SimpleMeterRegistry(),Duration.ZERO);
        var clients=List.of(direct,cache).stream().map(c->MockMvcBuilders.standaloneSetup(
                new ReportController(reports,service,photos,c)).build()).toList();
        long[][] timings=new long[2][100];
        cache.list();
        long hits=cache.stats().get("hit");
        for (int i=0;i<120;i++) {
            String previous=null;
            for (int j=0;j<2;j++) {
                int k=(i+j)%2;
                long start=System.nanoTime();
                String body=clients.get(k).perform(get("/api/v1/categories")).andExpect(status().isOk())
                        .andReturn().getResponse().getContentAsString();
                if (i>=20) timings[k][i-20]=System.nanoTime()-start;
                if (previous!=null) assertEquals(previous,body);
                previous=body;
            }
        }
        assertEquals(hits+120,cache.stats().get("hit"));
        for (int k=0;k<2;k++) {
            Arrays.sort(timings[k]);
            System.out.printf(Locale.ROOT,"Catalog %s median %.3f ms p95 %.3f ms%n",
                    k==0?"postgres":"redis",timings[k][49]/1e6,timings[k][94]/1e6);
        }
    }
}
