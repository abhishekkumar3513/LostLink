package com.lostlink.matching;

import static org.springframework.http.HttpStatus.*;
import com.lostlink.item.ReportQueries;
import com.lostlink.item.Reports.Item;
import com.lostlink.item.Reports.Kind;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;

@Service
class MatchService {
    record Pair(int rank, Item item, Ranker.Evidence evidence) {}
    record Results(Item source, String state, double threshold, List<Pair> matches, ProcessingJobs.Job job) {}

    private final MatchStore store;
    private final ReportQueries reports;
    private final EmbeddingClient client;
    private final TransactionTemplate tx;
    private final Ranker ranker;
    private final RankingPolicy policy;
    private final ProcessingJobs jobs;
    private final boolean enabled;

    MatchService(MatchStore store, ReportQueries reports, EmbeddingClient client, TransactionTemplate tx,
                 Ranker ranker, RankingPolicy policy, ProcessingJobs jobs, @Value("${lostlink.enabled}") boolean enabled) {
        this.store = store;
        this.reports = reports;
        this.client = client;
        this.tx = tx;
        this.ranker = ranker;
        this.policy = policy;
        this.jobs = jobs;
        this.enabled = enabled;
    }

    private Item owned(UUID viewer, UUID id) {
        Item source = reports.active(viewer,List.of(id)).get(id);
        if (source == null) throw new ResponseStatusException(NOT_FOUND);
        if (!source.mine()) throw new ResponseStatusException(FORBIDDEN);
        return source;
    }

    Results read(UUID viewer, UUID id) {
        Item source = owned(viewer,id);
        var job = jobs.current(id).orElseThrow(() -> new ResponseStatusException(CONFLICT));
        boolean ready = store.ready(source);
        String state = !enabled || job.state().equals("FAILED") ? "UNAVAILABLE"
                : ready && job.state().equals("DONE") ? "READY" : "PENDING";
        if (!ready) return new Results(source,state,policy.threshold(),List.of(),job);
        var rows = store.results(source);
        var items = reports.active(viewer,rows.stream().map(MatchStore.Saved::id).toList());
        List<Pair> pairs = new ArrayList<>();
        for (var row : rows) {
            Item item = items.get(row.id());
            if (item != null && !item.mine() && item.version()==row.version() && item.kind()!=source.kind())
                pairs.add(new Pair(pairs.size()+1,item,row.evidence()));
        }
        return new Results(source,state,policy.threshold(),pairs,job);
    }

    void feedback(UUID viewer,UUID id,UUID candidate,long revision,long otherRevision,boolean confirmed) {
        var results=read(viewer,id);
        var item=results.matches().stream().map(Pair::item).filter(r->r.id().equals(candidate)).findFirst()
                .orElseThrow(()->new ResponseStatusException(NOT_FOUND));
        if (revision!=results.source().version() || otherRevision!=item.version()
                || !store.feedback(viewer,results.source(),item,confirmed)) throw new ResponseStatusException(CONFLICT);
    }

    void refresh(UUID viewer, UUID id) {
        jobs.enqueue(owned(viewer,id));
    }

    EmbeddingClient.Input input(UUID event) {
        var job = jobs.input(event).orElseThrow(() -> new ResponseStatusException(NOT_FOUND));
        Item source = reports.active(job.reportId(),List.of(job.reportId())).get(job.reportId());
        if (source == null || source.version()!=job.reportVersion()) throw new ResponseStatusException(NOT_FOUND);
        return client.input(source);
    }

    // Serialize ranking transactions so two simultaneous complementary reports see each other.
    synchronized boolean apply(ProcessingJobs.Job job, EmbeddingClient.Vectors vectors) {
        return Boolean.TRUE.equals(tx.execute(status -> {
            Item source = reports.active(job.reportId(),List.of(job.reportId())).get(job.reportId());
            if (source == null || source.version()!=job.reportVersion() || !store.lockCurrent(source)
                    || !jobs.lock(job.eventId())) return false;
            EmbeddingClient.validate(vectors,source.photos().size());
            store.replace(source,vectors);
            var candidates = store.candidates(source.id());
            var items = reports.active(source.id(), candidates.stream().map(MatchStore.Candidate::id).toList());
            for (var candidate : candidates) {
                Item other = items.get(candidate.id());
                if (other == null || other.version()!=candidate.version()) continue;
                var evidence = ranker.compare(source,other,candidate.image(),candidate.text(),candidate.km());
                if (source.kind()==Kind.LOST) store.save(source.id(),other.id(),evidence);
                else store.save(other.id(),source.id(),evidence);
            }
            jobs.finish(job.eventId());
            return true;
        }));
    }
}
