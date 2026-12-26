package com.lostlink.item;

import static com.lostlink.item.Reports.*;
import static org.springframework.http.HttpStatus.*;
import java.sql.Timestamp;
import java.util.*;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

@Service
class ReportService {
    private final JdbcClient db;
    private final ReportQueries queries;
    private final TransactionTemplate transaction;
    private final PhotoStore photos;

    ReportService(JdbcClient db, ReportQueries queries, TransactionTemplate transaction, PhotoStore photos) {
        this.db = db;
        this.queries = queries;
        this.transaction = transaction;
        this.photos = photos;
    }

    private Item editable(UUID owner, UUID id, long version) {
        Item item = queries.detail(owner,id).item();
        if (!item.mine()) throw new ResponseStatusException(FORBIDDEN);
        if (!item.status().equals("ACTIVE")) throw new ResponseStatusException(CONFLICT);
        if (item.version() != version) throw new ResponseStatusException(PRECONDITION_FAILED);
        return item;
    }

    private String clean(String value) { return value == null ? "" : value.strip(); }

    Detail save(UUID owner, UUID existing, Form f, List<MultipartFile> files) {
        List<UUID> ids = new ArrayList<>(f.retain());
        if (ids.size() + files.size() > 5 || new HashSet<>(ids).size() != ids.size()
                || !queries.categories().contains(f.category()) || clean(f.title()).length() < 3
                || clean(f.description()).length() < 5)
            throw new ResponseStatusException(BAD_REQUEST);
        if (existing != null) {
            var old = editable(owner, existing, f.version());
            if (old.kind() != f.kind() || !old.photos().containsAll(ids)) throw new ResponseStatusException(BAD_REQUEST);
        } else if (!ids.isEmpty() || f.version() != 0) throw new ResponseStatusException(BAD_REQUEST);

        UUID id = existing == null ? UUID.randomUUID() : existing;
        // Avoid holding a SQL connection during image decoding and remote object writes.
        for (var file : files) ids.add(photos.upload(file));
        return transaction.execute(status -> {
            write(owner, id, f, existing == null);
            db.sql("""
                    insert into item_private_details(report_id,identifying_details) values (?,?)
                    on conflict(report_id) do update set identifying_details=excluded.identifying_details
                    """).params(id,clean(f.privateDetails())).update();
            db.sql("delete from item_images where report_id=?").param(id).update();
            for (int i=0; i<ids.size(); i++) {
                db.sql("insert into item_images(report_id,position,photo_id) values (?,?,?)")
                        .params(id,i,ids.get(i)).update();
            }
            return queries.detail(owner,id);
        });
    }

    private void write(UUID owner, UUID id, Form f, boolean create) {
        String sql = create ? """
                insert into item_reports(id,owner_id,kind,title,category,subcategory,description,brand,model,
                                         colour,attributes,area,occurred_at,location)
                values (:id,:owner,:kind,:title,:category,:subcategory,:description,:brand,:model,
                        :colour,:attributes,:area,:time,ST_SetSRID(ST_MakePoint(:lng,:lat),4326)::geography)
                """ : """
                update item_reports set title=:title, category=:category, subcategory=:subcategory,
                    description=:description, brand=:brand, model=:model, colour=:colour, attributes=:attributes,
                    area=:area, occurred_at=:time, location=ST_SetSRID(ST_MakePoint(:lng,:lat),4326)::geography,
                    version=version+1, updated_at=now()
                where id=:id and owner_id=:owner and status='ACTIVE' and coalesce(intake,'') not in ('REQUESTED','RECEIVED') and version=:version
                """;
        var command = db.sql(sql).param("owner",owner).param("id",id)
                .param("title",clean(f.title())).param("category",f.category()).param("subcategory",clean(f.subcategory()))
                .param("description",clean(f.description())).param("brand",clean(f.brand())).param("model",clean(f.model()))
                .param("colour",clean(f.colour())).param("attributes",clean(f.attributes())).param("area",clean(f.area()))
                .param("time",Timestamp.from(f.occurredAt()))
                .param("lat",Math.round(f.lat()*100)/100.0).param("lng",Math.round(f.lng()*100)/100.0);
        if (create) command.param("kind",f.kind().name());
        else command.param("version",f.version());
        if (command.update() != 1) throw new ResponseStatusException(PRECONDITION_FAILED);
    }

    Detail end(UUID owner, UUID id, Transition transition) {
        return transaction.execute(status -> {
            editable(owner,id,transition.version());
            int count = db.sql("""
                    update item_reports set status=?,version=version+1,updated_at=now()
                    where id=? and owner_id=? and status='ACTIVE' and coalesce(intake,'') not in ('REQUESTED','RECEIVED') and version=?
                    """).params(transition.status().name(),id,owner,transition.version()).update();
            if (count != 1) throw new ResponseStatusException(PRECONDITION_FAILED);
            return queries.detail(owner,id);
        });
    }
}
