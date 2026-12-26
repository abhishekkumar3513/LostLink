package com.lostlink.item;

import io.minio.*;
import jakarta.annotation.PostConstruct;
import java.io.ByteArrayInputStream;
import java.util.List;
import java.util.UUID;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;
import static org.springframework.http.HttpStatus.*;

@Service
public class PhotoStore {
    private static final String BUCKET = "lostlink-private";
    private final MinioClient storage;
    private final JdbcClient db;

    PhotoStore(JdbcClient db, @Value("${lostlink.storage.url}") String url,
               @Value("${lostlink.storage.user}") String user, @Value("${lostlink.storage.password}") String password) {
        this.db = db;
        storage = MinioClient.builder().endpoint(url).credentials(user, password).build();
        storage.setTimeout(3000, 10000, 10000);
    }

    @PostConstruct
    void initialize() throws Exception {
        if (!storage.bucketExists(BucketExistsArgs.builder().bucket(BUCKET).build()))
            storage.makeBucket(MakeBucketArgs.builder().bucket(BUCKET).build());
    }

    public UUID upload(MultipartFile file) {
        byte[] safe = ImageCodec.sanitize(file);
        UUID id = UUID.randomUUID();
        db.sql("insert into media_objects(id) values (?)").param(id).update();
        try {
            storage.putObject(PutObjectArgs.builder().bucket(BUCKET).object(id.toString())
                    .stream(new ByteArrayInputStream(safe), safe.length, -1).contentType("image/jpeg").build());
            return id;
        } catch (Exception failure) {
            throw unavailable(failure);
        }
    }

    byte[] read(UUID id, UUID viewer) {
        boolean allowed = db.sql("""
                select exists(
                  select 1 from item_images i join item_reports r on r.id=i.report_id
                  join users u on u.id=r.owner_id
                  where i.photo_id=? and (r.owner_id=? or (r.status='ACTIVE' and not u.suspended))
                  union all select 1 from profile_photos where photo_id=? and user_id=?)
                """).params(id, viewer, id, viewer).query(Boolean.class).single();
        if (!allowed) throw new ResponseStatusException(NOT_FOUND);
        return download(id);
    }

    public byte[] reportPhoto(UUID report, long revision, UUID id) {
        boolean linked = db.sql("""
                select exists(select from item_images i join item_reports r on r.id=i.report_id
                    join users u on u.id=r.owner_id where i.photo_id=? and r.id=? and r.version=?
                    and r.status='ACTIVE' and not u.suspended)
                """).params(id,report,revision).query(Boolean.class).single();
        if (!linked) throw new ResponseStatusException(NOT_FOUND);
        return download(id);
    }

    public byte[] proof(UUID claim, UUID viewer) {
        var id = db.sql("""
                select c.proof_id from claims c join item_reports r on r.id=c.found_id
                where c.id=? and c.proof_id is not null and (c.claimant_id=? or r.owner_id=?)
                """).params(claim,viewer,viewer).query(UUID.class).optional()
                .orElseThrow(() -> new ResponseStatusException(NOT_FOUND));
        return download(id);
    }

    private byte[] download(UUID id) {
        try (var stream = storage.getObject(GetObjectArgs.builder().bucket(BUCKET).object(id.toString()).build())) {
            return stream.readAllBytes();
        } catch (Exception failure) {
            throw unavailable(failure);
        }
    }

    List<UUID> avatar(UUID user) {
        return db.sql("select photo_id from profile_photos where user_id=?").param(user).query(UUID.class).list();
    }

    void avatar(UUID user, MultipartFile file) {
        UUID photo = upload(file);
        db.sql("""
                insert into profile_photos(user_id,photo_id) values (?,?)
                on conflict(user_id) do update set photo_id=excluded.photo_id
                """).params(user, photo).update();
    }

    private ResponseStatusException unavailable(Exception failure) {
        LoggerFactory.getLogger(PhotoStore.class).warn("Photo storage unavailable ({})", failure.getClass().getSimpleName());
        return new ResponseStatusException(SERVICE_UNAVAILABLE);
    }

    @Scheduled(fixedDelayString="PT30M", initialDelayString="PT5M")
    void cleanUp() {
        // Only fresh uploads and photo IDs still attached to that exact report can ever be linked.
        var orphaned = db.sql("""
                select id from media_objects m where created_at < now() - interval '1 hour'
                and not exists (select from item_images where photo_id=m.id)
                and not exists (select from profile_photos where photo_id=m.id)
                and not exists (select from claims where proof_id=m.id)
                order by created_at limit 100
                """).query(UUID.class).list();
        for (UUID id : orphaned) {
            try {
                storage.removeObject(RemoveObjectArgs.builder().bucket(BUCKET).object(id.toString()).build());
                db.sql("delete from media_objects where id=?").param(id).update();
            } catch (Exception failure) {
                LoggerFactory.getLogger(PhotoStore.class).warn("Photo cleanup deferred ({})", failure.getClass().getSimpleName());
                break;
            }
        }
    }
}
