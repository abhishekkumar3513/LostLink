package com.lostlink.claim;

import static com.lostlink.claim.Claims.*;
import static org.springframework.http.HttpStatus.*;
import com.lostlink.item.PhotoStore;
import java.io.IOException;
import java.security.MessageDigest;
import java.util.*;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

@Service
public class ClaimService {
    private final JdbcClient db;
    private final com.lostlink.matching.RankingPolicy policy;
    private final TransactionTemplate tx;
    private final Handover codes;
    private final PhotoStore photos;
    // Queue bursts before opening a transaction. Leave capacity for reads and the job consumer.
    private final Semaphore writers=new Semaphore(3,true);

    ClaimService(JdbcClient db,TransactionTemplate tx,Handover codes,PhotoStore photos,com.lostlink.matching.RankingPolicy policy) {
        this.policy=policy;
        this.db=db;
        this.tx=tx;
        this.codes=codes;
        this.photos=photos;
    }

    private static void require(boolean condition) {
        if (!condition) throw new ResponseStatusException(CONFLICT);
    }

    private Receipt replay(UUID actor, UUID key, byte[] fingerprint) {
        return db.sql("select * from claim_requests where actor=? and request_key=?").params(actor,key)
                .query((r,n) -> {
                    require(MessageDigest.isEqual(fingerprint,r.getBytes("fingerprint")));
                    return new Receipt(r.getObject("claim_id",UUID.class),r.getString("outcome"));
                }).optional().orElse(null);
    }

    private Receipt once(UUID actor,UUID key,byte[] fingerprint,Supplier<Receipt> operation) {
        try {
            if (!writers.tryAcquire(20,TimeUnit.SECONDS)) throw new ResponseStatusException(SERVICE_UNAVAILABLE);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw new ResponseStatusException(SERVICE_UNAVAILABLE);
        }
        try {
            return tx.execute(status -> {
                // A repeated request must observe the original receipt even if the claim has since changed.
                db.sql("select pg_advisory_xact_lock(hashtextextended(?,0))")
                        .param(actor.toString()+key).query((r,n) -> true).single();
                var prior = replay(actor,key,fingerprint);
                if (prior!=null) return prior;
                var receipt = operation.get();
                db.sql("insert into claim_requests(actor,request_key,fingerprint,claim_id,outcome) values (?,?,?,?,?)")
                        .params(actor,key,fingerprint,receipt.claimId(),receipt.outcome()).update();
                return receipt;
            });
        } catch (DuplicateKeyException conflict) { throw new ResponseStatusException(CONFLICT); }
        catch (org.springframework.transaction.CannotCreateTransactionException unavailable) {
            throw new ResponseStatusException(SERVICE_UNAVAILABLE);
        } finally { writers.release(); }
    }

    private Report lock(UUID found) {
        return db.sql("""
                select r.owner_id,r.status from item_reports r join users u on u.id=r.owner_id
                where r.id=? and r.kind='FOUND' and not u.suspended for update of r
                """).param(found).query((r,n) -> new Report(found,r.getObject(1,UUID.class),r.getString(2)))
                .optional().orElseThrow(() -> new ResponseStatusException(NOT_FOUND));
    }

    Receipt submit(UUID actor,UUID key,UUID found,Submission form,MultipartFile proof) throws IOException {
        if (form.details().strip().length()<5 || form.answer().strip().length()<3)
            throw new ResponseStatusException(BAD_REQUEST);
        byte[] fingerprint = codes.digest("submit:"+found+":"+form.lostId()+":"+form.details().length()+":"
                +form.details()+form.answer(), proof==null ? new byte[0] : proof.getBytes());
        var prior = replay(actor,key,fingerprint);
        if (prior!=null) return prior;
        boolean eligible = db.sql("""
                select exists(select from item_reports r join users u on u.id=r.owner_id
                where r.id=? and r.kind='FOUND' and r.status='ACTIVE' and r.owner_id<>? and not u.suspended)
                """).params(found,actor).query(Boolean.class).single();
        if (!eligible) throw new ResponseStatusException(FORBIDDEN);
        UUID photo = proof==null ? null : photos.upload(proof);
        return once(actor,key,fingerprint,() -> {
            var report=lock(found);
            require("ACTIVE".equals(report.state()) && !report.owner().equals(actor));
            Long lostVersion = form.lostId()==null ? null : db.sql("""
                    select version from item_reports where id=? and kind='LOST' and status='ACTIVE' and owner_id=?
                    """).params(form.lostId(),actor).query(Long.class).optional()
                    .orElseThrow(() -> new ResponseStatusException(FORBIDDEN));
            UUID id = UUID.randomUUID();
            db.sql("""
                    insert into claims(id,found_id,claimant_id,lost_id,lost_version,identifying_details,answer,proof_id)
                    values (?,?,?,?,?,?,?,?)
                    """).params(id,found,actor,form.lostId(),lostVersion,form.details().strip(),form.answer().strip(),photo).update();
            if (form.lostId()!=null) db.sql("""
                    update claims set suggested=true where id=? and exists(
                        select from match_results m join item_reports l on l.id=m.lost_id
                        join item_reports f on f.id=m.found_id
                        where lost_id=? and found_id=? and score>=? and matching_allowed(l.org,f.org))
                    """).params(id,form.lostId(),found,policy.threshold()).update();
            history(id,actor,"SUBMITTED");
            return new Receipt(id,"SUBMITTED");
        });
    }

    Receipt act(UUID actor,UUID key,UUID id,Command command) {
        if ((command.action()==Action.HANDOVER)!=(command.code()!=null)) throw new ResponseStatusException(BAD_REQUEST);
        byte[] fingerprint=codes.digest("action:"+id+":"+command.action()+":"+command.version()+":"+command.code(),new byte[0]);
        return once(actor,key,fingerprint,() -> {
            var found = db.sql("""
                    select c.found_id from claims c join item_reports r on r.id=c.found_id
                    where c.id=? and (c.claimant_id=? or r.owner_id=?)
                    """).params(id,actor,actor).query(UUID.class).optional()
                    .orElseThrow(() -> new ResponseStatusException(NOT_FOUND));
            Report report=lock(found);
            var claim=db.sql("select * from claims where id=? for update").param(id).query((r,n) ->
                    new Locked(id,r.getObject("claimant_id",UUID.class),r.getObject("lost_id",UUID.class),
                        r.getObject("lost_version",Long.class),r.getString("status"),r.getBoolean("reserved"),
                        r.getLong("version"))).single();
            boolean memberAction=switch(command.action()) {
                case DISPUTE,WITHDRAW,RESEND -> true;
                default -> false;
            };
            if (!(memberAction ? claim.member() : report.owner()).equals(actor)) throw new ResponseStatusException(FORBIDDEN);
            require(command.version()==claim.version() && Set.of("ACTIVE","RESERVED").contains(report.state()));
            return transition(actor,report,claim,command);
        });
    }

    @org.springframework.transaction.annotation.Transactional
    public void moderate(UUID actor,UUID id,long version,boolean reopen) {
        UUID found=db.sql("select found_id from claims where id=?").param(id).query(UUID.class).optional()
                .orElseThrow(() -> new ResponseStatusException(NOT_FOUND));
        Report report=lock(found);
        var claim=db.sql("select * from claims where id=? for update").param(id).query((r,n) ->
                new Locked(id,r.getObject("claimant_id",UUID.class),r.getObject("lost_id",UUID.class),
                    r.getObject("lost_version",Long.class),r.getString("status"),r.getBoolean("reserved"),
                    r.getLong("version"))).single();
        require(!actor.equals(report.owner()) && !actor.equals(claim.member()) && version==claim.version()
                && "DISPUTED".equals(claim.state()) && Set.of("ACTIVE","RESERVED").contains(report.state()));
        var result=transition(actor,report,claim,new Command(reopen?Action.REOPEN:Action.REJECT,version,null));
        // The existing history trigger already informs the finder when a third party acts.
        db.sql("insert into notifications(member,kind,target,dedup) values (?,?,?,?)")
                .params(claim.member(),result.outcome(),id,"resolution:"+id+":"+version).update();
    }

    private Receipt transition(UUID actor,Report report,Locked c,Command cmd) {
        UUID id=c.id();
        boolean open=Set.of("SUBMITTED","UNDER_REVIEW").contains(c.state());
        boolean approved=c.state().equals("APPROVED");
        boolean disputed=c.state().equals("DISPUTED");
        String next;
        boolean reserved=false;
        switch (cmd.action()) {
            case REVIEW -> {
                require(c.state().equals("SUBMITTED"));
                next="UNDER_REVIEW";
            }
            case APPROVE -> {
                require(c.state().equals("UNDER_REVIEW") && report.state().equals("ACTIVE"));
                require(db.sql("select coalesce(intake,'') not in ('REQUESTED','RECEIVED') from item_reports where id=?")
                        .param(report.id()).query(Boolean.class).single());
                codes.issue(id,c.member());
                next="APPROVED";
                reserved=true;
                reportState(report,"RESERVED");
                custody(report,actor,"RESERVED");
            }
            case REJECT,WITHDRAW,REOPEN -> {
                require(cmd.action()==Action.REOPEN ? disputed : open || disputed || approved);
                if (c.reserved()) {
                    require(report.state().equals("RESERVED"));
                    reportState(report,"ACTIVE");
                    custody(report,actor,"RELEASED");
                }
                next=switch(cmd.action()) {
                    case WITHDRAW -> "WITHDRAWN";
                    case REOPEN -> "UNDER_REVIEW";
                    default -> "REJECTED";
                };
            }
            case DISPUTE -> {
                require(approved || c.state().equals("REJECTED"));
                reserved=c.reserved();
                next="DISPUTED";
            }
            case RESEND -> {
                require(approved && report.state().equals("RESERVED"));
                codes.issue(id,c.member());
                next="APPROVED";
                reserved=true;
            }
            case HANDOVER -> {
                require(approved && c.reserved() && report.state().equals("RESERVED"));
                require(db.sql("select verified and not suspended from users where id=? for share")
                        .param(c.member()).query(Boolean.class).single());
                if (!codes.consume(id,cmd.code())) {
                    history(id,actor,"CODE_INCORRECT");
                    return new Receipt(id,"INVALID_CODE");
                }
                next="COMPLETED";
                reserved=true;
            }
            default -> throw new ResponseStatusException(BAD_REQUEST);
        }
        require(db.sql("update claims set status=?,reserved=?,version=version+1 where id=? and version=?")
                .params(next,reserved,id,c.version()).update()==1);
        history(id,actor,cmd.action()==Action.RESEND ? "RESENT" : next);
        if (cmd.action()==Action.APPROVE || cmd.action()==Action.RESEND) history(id,actor,"CODE_SENT");
        if (next.equals("COMPLETED")) {
            UUID linked=null;
            if (c.lostId()!=null && db.sql("""
                    update item_reports set status='RECOVERED',version=version+1,updated_at=now()
                    where id=? and owner_id=? and kind='LOST' and status='ACTIVE' and version=?
                    """).params(c.lostId(),c.member(),c.lostVersion()).update()==1) linked=c.lostId();
            reportState(report,"RECOVERED");
            db.sql("insert into recoveries(id,found_id,claim_id,lost_id) values (?,?,?,?)")
                    .params(UUID.randomUUID(),report.id(),id,linked).update();
            custody(report,actor,"RETURNED");
        }
        return new Receipt(id,next);
    }

    private void history(UUID id,UUID actor,String event) {
        db.sql("insert into claim_history(claim_id,actor,event) values (?,?,?)").params(id,actor,event).update();
    }

    private void custody(Report report,UUID actor,String event) {
        db.sql("insert into custody_events(found_id,actor,event) values (?,?,?)").params(report.id(),actor,event).update();
    }

    private void reportState(Report report,String state) {
        require(db.sql("""
                update item_reports set status=?,version=version+1,updated_at=now()
                where id=? and status=?
                """).params(state,report.id(),report.state()).update()==1);
    }
}
