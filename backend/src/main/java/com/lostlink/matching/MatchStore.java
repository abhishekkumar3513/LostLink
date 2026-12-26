package com.lostlink.matching;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.lostlink.item.Reports.Item;
import com.lostlink.matching.Ranker.Evidence;
import java.util.*;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class MatchStore {
    record Candidate(UUID id, long version, Double image, double text, double km) {}
    record Saved(UUID id, long version, Evidence evidence) {}
    private final JdbcClient db;
    private final RankingPolicy policy;
    private final ObjectMapper json;

    MatchStore(JdbcClient db, RankingPolicy policy, ObjectMapper json) {
        this.db = db;
        this.policy = policy;
        this.json = json;
    }

    private JdbcClient.StatementSpec compatible(String sql) {
        return db.sql(sql).param("textModel",EmbeddingClient.TEXT)
                .param("imageModel",EmbeddingClient.IMAGE).param("policy",policy.version());
    }

    boolean ready(Item source) {
        return compatible("""
                select count(*)>0 from report_embeddings where report_id=:id and report_version=:v
                and text_model=:textModel and image_model=:imageModel and policy=:policy
                """).param("id",source.id()).param("v",source.version()).query(Boolean.class).single();
    }

    boolean lockCurrent(Item source) {
        return db.sql("""
                select r.id from item_reports r join users u on u.id=r.owner_id
                where r.id=? and r.version=? and r.status='ACTIVE' and not u.suspended for update of r
                """).params(source.id(),source.version()).query(UUID.class).optional().isPresent();
    }

    void replace(Item source, EmbeddingClient.Vectors vectors) {
        db.sql("delete from report_embeddings where report_id=?").param(source.id()).update();
        db.sql("""
                insert into report_embeddings(report_id,report_version,text_model,image_model,policy,text_embedding)
                values (?,?,?,?,?,?::vector)
                """).params(source.id(),source.version(),vectors.textModel(),vectors.imageModel(),policy.version(),
                        EmbeddingClient.vector(vectors.text(),384)).update();
        for (int i=0; i<source.photos().size(); i++) {
            db.sql("insert into image_embeddings values (?,?,?::vector)")
                    .params(source.id(),source.photos().get(i),EmbeddingClient.vector(vectors.images().get(i),512)).update();
        }
    }

    List<Candidate> candidates(UUID id) {
        return compatible("""
                with src as (
                    select r.*,e.text_embedding from item_reports r join report_embeddings e on e.report_id=r.id
                    where r.id=:id
                ), eligible as not materialized (
                    select r.id,r.version,r.category,r.location,r.occurred_at,e.text_embedding
                    from item_reports r join report_embeddings e on e.report_id=r.id
                    join users u on u.id=r.owner_id cross join src s
                    where r.status='ACTIVE' and not u.suspended and matching_allowed(s.org,r.org) and r.kind<>s.kind and r.owner_id<>s.owner_id
                      and e.report_version=r.version and e.text_model=:textModel
                      and e.image_model=:imageModel and e.policy=:policy
                ), visual as (
                    select a.report_id id,min(a.embedding <=> b.embedding) distance
                    from image_embeddings a join eligible e on e.id=a.report_id
                    join image_embeddings b on b.report_id=:id group by a.report_id
                ), pool as (
                    (select e.id from eligible e,src s order by e.text_embedding <=> s.text_embedding,e.id limit :k)
                    union (select id from visual order by distance,id limit :k)
                    union (select e.id from eligible e,src s where e.category=s.category
                           order by abs(extract(epoch from e.occurred_at-s.occurred_at)),e.id limit :k)
                    union (select e.id from eligible e,src s where ST_DWithin(e.location,s.location,:radius)
                           order by ST_Distance(e.location,s.location),e.id limit :k)
                )
                select e.id,e.version,1-v.distance as image,1-(e.text_embedding <=> s.text_embedding) as semantic,
                       ST_Distance(e.location,s.location)/1000.0 as km
                from pool p join eligible e on e.id=p.id left join visual v on v.id=e.id cross join src s
                """).param("id",id).param("k",policy.pool()).param("radius",policy.distanceKm()*1000)
                .query((r,n) -> new Candidate(r.getObject("id",UUID.class),r.getLong("version"),
                        r.getObject("image",Double.class),r.getDouble("semantic"),r.getDouble("km"))).list();
    }

    void save(UUID lost, UUID found, Evidence evidence) {
        try {
            if (db.sql("""
                    insert into match_results(lost_id,found_id,score,evidence)
                    select l.id,f.id,?,?::jsonb from item_reports l,item_reports f
                    where l.id=? and f.id=? and matching_allowed(l.org,f.org)
                    """)
                    .params(evidence.score(),json.writeValueAsString(evidence),lost,found).update()==0) return;
            if (evidence.score()>=policy.threshold()) {
                db.sql("""
                        insert into notifications(member,kind,target,dedup)
                        select owner_id,'MATCH',id,? from item_reports where id in (?,?) and status='ACTIVE'
                        on conflict(member,dedup) do nothing
                        """).params("match:"+lost+":"+found,lost,found).update();
            }
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException(ex);
        }
    }

    boolean feedback(UUID viewer,Item source,Item other,boolean confirmed) {
        return db.sql("""
                insert into match_feedback(lost_id,found_id,lost_version,found_version,actor,confirmed,features)
                select p.lost_id,p.found_id,p.lost_version,p.found_version,:actor,:confirmed,p.features
                from ranking_features p join item_reports s on s.id=:source
                where s.owner_id=:actor and s.version=:revision and
                 ((p.lost_id=:source and p.found_id=:other and p.found_version=:otherRevision) or
                  (p.found_id=:source and p.lost_id=:other and p.lost_version=:otherRevision))
                on conflict(lost_id,found_id,lost_version,found_version,actor)
                do update set confirmed=excluded.confirmed,recorded_at=now()
                """).param("actor",viewer).param("confirmed",confirmed).param("source",source.id())
                .param("revision",source.version()).param("other",other.id()).param("otherRevision",other.version())
                .update()==1;
    }

    private Evidence parse(String value) {
        try { return json.readValue(value,Evidence.class); }
        catch (JsonProcessingException ex) { throw new IllegalStateException(ex); }
    }

    List<Saved> results(Item source) {
        return compatible("""
                select r.id,r.version,m.evidence from match_results m
                join item_reports r on r.id=case when m.lost_id=:id then m.found_id else m.lost_id end
                join report_embeddings e on e.report_id=r.id join users u on u.id=r.owner_id
                join report_embeddings s on s.report_id=:id and s.report_version=:version
                where (m.lost_id=:id or m.found_id=:id) and r.status='ACTIVE' and not u.suspended
                  and e.report_version=r.version and e.text_model=:textModel and e.image_model=:imageModel
                  and matching_allowed((select org from item_reports where id=:id),r.org)
                  and e.policy=:policy and m.score>=:threshold
                order by m.score desc,r.id limit :k
                """).param("id",source.id()).param("version",source.version()).param("threshold",policy.threshold())
                .param("k",policy.topK()).query((r,n) -> new Saved(r.getObject(1,UUID.class),r.getLong(2),
                        parse(r.getString(3)))).list();
    }
}
