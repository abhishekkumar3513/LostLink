package com.lostlink.item;

import static com.lostlink.item.Reports.*;
import static org.junit.jupiter.api.Assertions.*;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@SpringBootTest
@Transactional
class ReportsIT {
    @Autowired ReportService service;
    @Autowired ReportQueries queries;
    @Autowired JdbcClient db;

    private UUID account() {
        UUID id = UUID.randomUUID();
        db.sql("insert into users(id,email,display_name,password_hash,verified) values (?,?,?,?,true)")
                .params(id, id + "@example.test", "Report fixture", UUID.randomUUID().toString()).update();
        return id;
    }

    private Form form(String title) {
        return new Form(Kind.FOUND,title,"Wallets","Coin purse","Blue wallet","Example",null,
                "Blue","Canvas","Main plaza",12.97163,77.59466,Instant.parse("2025-01-01T10:00:00Z"),
                "initials inside",List.of(),0L);
    }

    private Filter filter(String title, int page) {
        return new Filter(Kind.FOUND,title,"Wallets","EXAMPLE","blue",
                Instant.parse("2025-01-01T10:00:00Z"), Instant.parse("2025-01-01T10:00:01Z"),
                12.97,77.59,1.0,Sort.NEAREST,page,false,null);
    }

    @Test void privateCorridorUsesSegmentsAndVisibility() {
        UUID owner=account(),viewer=account();
        var item=service.save(owner,null,form("Route bag"),List.of()).item();
        var line=List.of(new Waypoint(12.97,77.49),new Waypoint(12.97,77.69));
        var query=new Route(line,.5,Kind.FOUND,0);
        assertTrue(queries.corridor(viewer,query).items().stream().anyMatch(r->r.id().equals(item.id()) && r.distanceKm()<.1));
        assertTrue(queries.corridor(viewer,new Route(line,.5,Kind.LOST,0)).items().stream().noneMatch(r->r.id().equals(item.id())));
        db.sql("update users set suspended=true where id=?").param(owner).update();
        assertTrue(queries.corridor(viewer,query).items().stream().noneMatch(r->r.id().equals(item.id())));
        assertThrows(ResponseStatusException.class,()->queries.corridor(viewer,
                new Route(List.of(line.getFirst(),line.getFirst()),1.,null,0)));
    }

    @Test
    void filtersWithStablePaginationAndPrivateProjection() {
        UUID owner = account();
        UUID viewer = account();
        String prefix = UUID.randomUUID().toString();
        for (int i=0; i<13; i++) service.save(owner,null,form(prefix+i),List.of());
        var page = queries.search(viewer,filter(prefix,0));
        var next = queries.search(viewer,filter(prefix,1));
        assertEquals(12,page.items().size());
        assertTrue(page.hasMore());
        assertFalse(next.hasMore());
        assertEquals(1,next.items().size());
        assertFalse(page.items().contains(next.items().getFirst()));
        var first = page.items().getFirst();
        assertEquals(0,first.distanceKm(),0.001);
        assertNull(queries.detail(viewer,first.id()).privateDetails());
        assertEquals("initials inside",queries.detail(owner,first.id()).privateDetails());
        assertEquals(13,queries.counts(owner).found());
        assertEquals(0,queries.counts(viewer).found());
        db.sql("update users set suspended=true where id=?").param(owner).update();
        assertTrue(queries.search(viewer,filter(prefix,0)).items().isEmpty());
        assertThrows(ResponseStatusException.class, () -> queries.detail(viewer,first.id()));
    }

    @Test
    void rejectsNonOwnerAndForeignPhotoIds() {
        var owner = account();
        var viewer = account();
        var data = form("Sample wallet");
        var item = service.save(owner,null,data,List.of()).item();
        assertEquals(403,assertThrows(ResponseStatusException.class,
                () -> service.save(viewer,item.id(),data,List.of())).getStatusCode().value());
        var injected = new Form(Kind.FOUND,"Sample wallet","Wallets",null,"Blue wallet",null,null,
                null,null,"Main plaza",12.97,77.59,data.occurredAt(),null,List.of(UUID.randomUUID()),0L);
        assertEquals(400,assertThrows(ResponseStatusException.class,
                () -> service.save(owner,item.id(),injected,List.of())).getStatusCode().value());
    }
}
