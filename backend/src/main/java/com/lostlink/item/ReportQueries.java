package com.lostlink.item;

import static com.lostlink.item.Reports.*;
import static org.springframework.http.HttpStatus.*;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.*;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.web.server.ResponseStatusException;

@Repository
public class ReportQueries {
    private static final int PAGE_SIZE = 12;
    private static final String FIELDS = """
            select r.*, r.owner_id=:viewer as mine,
              ST_Y(r.location::geometry) as lat, ST_X(r.location::geometry) as lng,
              array(select photo_id from item_images where report_id=r.id order by position) photos,
            """;
    private static final String SOURCE = " from item_reports r join users u on u.id=r.owner_id where ";
    private static final String VISIBLE = "(r.status='ACTIVE' and not u.suspended)";
    private static final String CENTER = "ST_SetSRID(ST_MakePoint(:lng,:lat),4326)::geography";
    private final JdbcClient db;

    ReportQueries(JdbcClient db) { this.db = db; }

    List<String> categories() {
        return db.sql("select name from categories order by name='Other', name").query(String.class).list();
    }

    Counts counts(UUID viewer) {
        return db.sql("""
                select count(*) filter(where status='ACTIVE' and kind='LOST'),
                       count(*) filter(where status='ACTIVE' and kind='FOUND'),
                       count(*) filter(where status<>'ACTIVE')
                from item_reports where owner_id=?
                """).param(viewer).query((r,n) -> new Counts(r.getInt(1),r.getInt(2),r.getInt(3))).single();
    }

    private Item map(ResultSet r, int row) throws SQLException {
        return new Item(r.getObject("id", UUID.class), r.getBoolean("mine"), Kind.valueOf(r.getString("kind")),
                r.getString("status"), r.getString("title"), r.getString("category"), r.getString("subcategory"),
                r.getString("description"), r.getString("brand"), r.getString("model"), r.getString("colour"),
                r.getString("attributes"), r.getString("area"), r.getDouble("lat"), r.getDouble("lng"),
                r.getTimestamp("occurred_at").toInstant(), r.getTimestamp("created_at").toInstant(), r.getLong("version"),
                Arrays.asList((UUID[]) r.getArray("photos").getArray()), r.getObject("distance", Double.class));
    }

    // Public projection for inference and recommendations. Never join item_private_details.
    public Map<UUID,Item> active(UUID viewer, Collection<UUID> ids) {
        if (ids.isEmpty()) return Map.of();
        var rows = db.sql(FIELDS + "null::float8 as distance" + SOURCE + VISIBLE + " and r.id in (:ids)")
                .param("viewer", viewer).param("ids", ids).query(this::map).list();
        Map<UUID,Item> result = new HashMap<>();
        rows.forEach(row -> result.put(row.id(), row));
        return result;
    }

    Detail detail(UUID viewer, UUID id) {
        String query = FIELDS + "null::float8 as distance, " +
                "(select identifying_details from item_private_details where report_id=r.id and r.owner_id=:viewer) secret" +
                SOURCE + "r.id=:id and (r.owner_id=:viewer or " + VISIBLE + ")";
        return db.sql(query).param("viewer", viewer).param("id", id)
                .query((r,n) -> new Detail(map(r,n), r.getString("secret"),
                        r.getObject("org",UUID.class),r.getObject("desk",UUID.class),
                        r.getBoolean("mine") ? r.getString("intake") : null)).optional()
                .orElseThrow(() -> new ResponseStatusException(NOT_FOUND));
    }

    Page corridor(UUID viewer,Route route) {
        var points=route.points().stream().map(p -> Math.round(p.lng()*100)/100.0+" "+Math.round(p.lat()*100)/100.0).toList();
        if (points.stream().distinct().count()<2) throw new ResponseStatusException(BAD_REQUEST);
        var sql=FIELDS+"ST_Distance(r.location,ST_GeogFromText(:line))/1000.0 as distance"+SOURCE+VISIBLE+
                " and ST_DWithin(r.location,ST_GeogFromText(:line),:meters)"+
                (route.kind()==null?"":" and r.kind=:kind")+" order by distance,r.id limit :limit offset :offset";
        var query=db.sql(sql).param("viewer",viewer).param("line","LINESTRING("+String.join(",",points)+")")
                .param("meters",route.widthKm()*1000).param("limit",PAGE_SIZE+1).param("offset",route.page()*PAGE_SIZE);
        if (route.kind()!=null) query.param("kind",route.kind().name());
        var rows=query.query(this::map).list();
        return new Page(rows.subList(0,Math.min(PAGE_SIZE,rows.size())),rows.size()>PAGE_SIZE);
    }

    Page search(UUID viewer, Filter filter) {
        boolean nearby = filter.radiusKm() != null;
        if (nearby != (filter.lat() != null && filter.lng() != null)
                || (filter.lat() == null) != (filter.lng() == null)
                || !nearby && filter.sort() == Sort.NEAREST
                || filter.from() != null && filter.until() != null && !filter.from().isBefore(filter.until()))
            throw new ResponseStatusException(BAD_REQUEST);
        Map<String,Object> params = new HashMap<>();
        params.put("viewer", viewer);
        String distance = nearby ? "ST_Distance(r.location," + CENTER + ")/1000.0" : "null::float8";
        StringBuilder sql = new StringBuilder(FIELDS).append(distance).append(" as distance").append(SOURCE)
                .append(Boolean.TRUE.equals(filter.mine()) ? "r.owner_id=:viewer" : VISIBLE);
        if (nearby) {
            params.put("lat", filter.lat());
            params.put("lng", filter.lng());
            params.put("radius", filter.radiusKm() * 1000);
            sql.append(" and ST_DWithin(r.location,").append(CENTER).append(",:radius)");
        }
        if (filter.organization()!=null) {
            sql.append(" and r.org=:org and exists(select from organizations where id=r.org and state='APPROVED')");
            params.put("org",filter.organization());
        }
        if (filter.kind() != null) {
            sql.append(" and r.kind=:kind");
            params.put("kind",filter.kind().name());
        }
        if (filter.category() != null && !filter.category().isBlank()) {
            sql.append(" and r.category=:category");
            params.put("category",filter.category());
        }
        if (filter.from() != null) {
            sql.append(" and r.occurred_at >= :start");
            params.put("start",java.sql.Timestamp.from(filter.from()));
        }
        if (filter.until() != null) {
            sql.append(" and r.occurred_at < :end");
            params.put("end",java.sql.Timestamp.from(filter.until()));
        }
        contains(sql, params, "q", filter.q(),
                "concat_ws(' ',r.title,r.description,r.category,r.subcategory,r.brand,r.model,r.colour,r.area,r.attributes)");
        contains(sql, params, "brand", filter.brand(), "r.brand");
        contains(sql, params, "colour", filter.colour(), "r.colour");
        sql.append(" order by ");
        if (filter.sort() == Sort.NEAREST) sql.append("distance, ");
        sql.append(filter.sort() == Sort.OLDEST ? "r.created_at asc" : "r.created_at desc");
        sql.append(",r.id limit :limit offset :offset");
        params.put("limit", PAGE_SIZE + 1);
        params.put("offset", Objects.requireNonNullElse(filter.page(),0) * PAGE_SIZE);
        var rows = db.sql(sql.toString()).params(params).query(this::map).list();
        return new Page(rows.subList(0, Math.min(PAGE_SIZE, rows.size())), rows.size() > PAGE_SIZE);
    }

    private void contains(StringBuilder sql, Map<String,Object> params, String key, String value, String column) {
        if (value == null || value.isBlank()) return;
        params.put(key, value.strip());
        sql.append(" and strpos(lower(").append(column).append("),lower(:").append(key).append(")) > 0");
    }
}
