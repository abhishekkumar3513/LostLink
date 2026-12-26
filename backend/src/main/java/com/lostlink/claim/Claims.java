package com.lostlink.claim;

import jakarta.validation.constraints.*;
import java.time.Instant;
import java.util.*;

final class Claims {
    private Claims() {}

    enum Action { REVIEW, APPROVE, REJECT, WITHDRAW, DISPUTE, REOPEN, RESEND, HANDOVER }
    record Submission(@NotBlank @Size(min=5,max=1200) String details,
                      @NotBlank @Size(min=3,max=800) String answer, UUID lostId) {}
    record Command(@NotNull Action action, @NotNull @PositiveOrZero Long version,
                   @Pattern(regexp="[0-9]{8}") String code) {}
    record Receipt(UUID claimId,String outcome) {}
    record Summary(UUID id,UUID foundId,String title,boolean reviewer,String status,
                   boolean reserved,long version,Instant createdAt,String reportStatus) {}
    record Event(String event,Instant at,String actor) {}
    record Detail(Summary claim,String details,String answer,boolean proof,Instant expiresAt,
                  UUID recoveryId,List<Event> history,List<Event> custody) {}
    record Locked(UUID id,UUID member,UUID lostId,Long lostVersion,String state,boolean reserved,long version) {}
    record Report(UUID id,UUID owner,String state) {}
}
