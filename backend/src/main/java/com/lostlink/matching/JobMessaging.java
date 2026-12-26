package com.lostlink.matching;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.rabbitmq.client.Channel;
import java.io.IOException;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.TimeUnit;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.core.*;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name="lostlink.jobs",havingValue="true")
class JobMessaging {
    static final String EXCHANGE = "lostlink.jobs";
    static final String REQUESTS = "item.processing.queue";
    static final String RESULTS = "embedding.results.queue";

    @Bean
    static Declarables topology() {
        var exchange = new DirectExchange(EXCHANGE,true,false);
        var work = QueueBuilder.durable(REQUESTS).deadLetterExchange(EXCHANGE).deadLetterRoutingKey("dead").build();
        var results = QueueBuilder.durable(RESULTS).deadLetterExchange(EXCHANGE).deadLetterRoutingKey("dead").build();
        var dead = QueueBuilder.durable("processing.dead.queue").build();
        return new Declarables(exchange,work,results,dead,
                BindingBuilder.bind(work).to(exchange).with("request"),
                BindingBuilder.bind(results).to(exchange).with("result"),
                BindingBuilder.bind(dead).to(exchange).with("dead"));
    }

    record Request(UUID eventId, String eventType, int schemaVersion, UUID correlationId,
                   UUID reportId, long reportVersion, Instant createdAt, int attempt, Map<String,String> payload) {}
    record Payload(EmbeddingClient.Vectors vectors, String failure, Long inferenceMillis) {}
    record Result(UUID eventId, UUID requestId, String eventType, int schemaVersion, UUID correlationId,
                  UUID reportId, Long reportVersion, Instant createdAt, int attempt, Payload payload) {
        boolean valid() {
            return eventId!=null && requestId!=null && createdAt!=null && schemaVersion==1
                    && "embedding.result".equals(eventType) && reportId!=null && correlationId!=null
                    && reportVersion!=null && reportVersion>=0 && attempt>=1 && attempt<=4 && payload!=null
                    && ((payload.vectors()!=null) != (payload.failure()!=null))
                    && (payload.failure()==null || Set.of("INPUT","STORAGE","INFERENCE").contains(payload.failure()));
        }
    }

    private final io.micrometer.core.instrument.Timer inference;
    private final io.micrometer.core.instrument.Counter completed;
    private final ProcessingJobs jobs;
    private final MatchService matches;
    private final RankingPolicy policy;
    private final RabbitTemplate rabbit;
    private final ObjectMapper mapper;
    private final boolean enabled;

    JobMessaging(ProcessingJobs jobs, MatchService matches, RankingPolicy policy, RabbitTemplate rabbit,
                 ObjectMapper mapper, io.micrometer.core.instrument.MeterRegistry registry, @Value("${lostlink.enabled}") boolean enabled) {
        this.inference=registry.timer("lostlink.inference");
        this.completed=registry.counter("lostlink.matching.completed");
        this.jobs = jobs;
        this.matches = matches;
        this.policy = policy;
        this.rabbit = rabbit;
        this.mapper = mapper;
        this.enabled = enabled;
    }

    @Scheduled(fixedDelayString="PT1M",initialDelayString="PT2S")
    void reconcile() { if (enabled) jobs.reconcile(policy); }

    @Scheduled(fixedDelayString="PT1S")
    void publish() {
        if (!enabled) return;
        for (int i=0; i<8; i++) {
            var job = jobs.claim().orElse(null);
            if (job==null) return;
            try {
                var request = new Request(job.eventId(),"embedding.requested",1,job.correlationId(),
                        job.reportId(),job.reportVersion(),job.createdAt(),job.attempt(),Map.of());
                var message = MessageBuilder.withBody(mapper.writeValueAsBytes(request))
                        .setContentType("application/json").setDeliveryMode(MessageDeliveryMode.PERSISTENT)
                        .setMessageId(job.eventId().toString()).setCorrelationId(job.correlationId().toString()).build();
                var confirmation = new CorrelationData();
                rabbit.send(EXCHANGE,"request",message,confirmation);
                if (!confirmation.getFuture().get(5,TimeUnit.SECONDS).isAck() || confirmation.getReturned()!=null)
                    throw new IOException("Unconfirmed job");
            } catch (Exception failure) {
                if (failure instanceof InterruptedException) Thread.currentThread().interrupt();
                jobs.release(job);
                LoggerFactory.getLogger(getClass()).warn("Publication deferred for {}",job.correlationId());
                return;
            }
        }
    }

    @RabbitListener(queues=RESULTS)
    void consume(Message message, Channel channel) throws IOException {
        long tag = message.getMessageProperties().getDeliveryTag();
        Result result;
        try {
            result = mapper.readValue(message.getBody(),Result.class);
            if (result==null || !result.valid()) throw new IllegalArgumentException();
        } catch (IOException | IllegalArgumentException invalid) {
            channel.basicReject(tag,false);
            return;
        }
        boolean dead = false;
        try {
            var job = jobs.input(result.requestId()).orElse(null);
            if (job!=null) {
                if (!job.correlationId().equals(result.correlationId()) || job.attempt()!=result.attempt()
                        || !job.reportId().equals(result.reportId()) || job.reportVersion()!=result.reportVersion()) {
                    dead = true;
                } else if (result.payload().failure()!=null) {
                    dead = jobs.fail(job.eventId(),result.payload().failure());
                } else {
                    try {
                        if (matches.apply(job,result.payload().vectors())) {
                            completed.increment();
                            Long ms=result.payload().inferenceMillis();
                            if (ms!=null && ms>=0 && ms<=120000) inference.record(ms,TimeUnit.MILLISECONDS);
                        }
                    }
                    catch (IllegalArgumentException invalid) {
                        dead = jobs.fail(job.eventId(),"CONTRACT");
                    }
                }
            }
        } catch (RuntimeException failure) {
            LoggerFactory.getLogger(getClass()).warn("Result handling failed for {} ({})",
                    result.correlationId(),failure.getClass().getSimpleName());
            try { dead = jobs.fail(result.requestId(),"PERSISTENCE"); }
            catch (RuntimeException unavailable) {
                // The durable SQL lease will recover the request when PostgreSQL returns.
                channel.basicReject(tag,false);
                return;
            }
        }
        if (dead) channel.basicReject(tag,false);
        else channel.basicAck(tag,false);
    }
}
