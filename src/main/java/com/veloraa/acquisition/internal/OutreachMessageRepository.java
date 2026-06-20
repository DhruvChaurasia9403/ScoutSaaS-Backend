package com.veloraa.acquisition.internal;

import com.veloraa.acquisition.api.OutreachStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

interface OutreachMessageRepository extends JpaRepository<OutreachMessage, UUID> {

    List<OutreachMessage> findByOrgLeadIdOrderByCreatedAtDesc(UUID orgLeadId);

    /** Every outreach message for an org, most-recently-touched first - the inbox feed. */
    List<OutreachMessage> findByOrganizationIdOrderByUpdatedAtDesc(UUID organizationId);

    Optional<OutreachMessage> findByIdAndOrganizationId(UUID id, UUID organizationId);

    long countByOrgLeadId(UUID orgLeadId);

    /** Recently-sent, still-unreplied messages with a Gmail thread to re-check for replies. */
    List<OutreachMessage> findTop200ByStatusAndGmailThreadIdIsNotNullAndSentAtAfterOrderBySentAtAsc(
            OutreachStatus status, Instant sentAfter);

    @Query("select count(m) from OutreachMessage m where m.organizationId = :org and m.status in :statuses")
    long countByOrganizationIdAndStatusIn(@Param("org") UUID organizationId,
                                          @Param("statuses") Collection<OutreachStatus> statuses);

    @Query("select count(distinct m.orgLeadId) from OutreachMessage m "
            + "where m.organizationId = :org and m.status in :statuses")
    long countDistinctOrgLeadsByStatusIn(@Param("org") UUID organizationId,
                                         @Param("statuses") Collection<OutreachStatus> statuses);

    /** Per-member outreach counts within an org: messages actually dispatched + how many got a reply. */
    @Query("select m.sentByUserId as userId, "
            + "sum(case when m.status in (com.veloraa.acquisition.api.OutreachStatus.SENT, "
            + "com.veloraa.acquisition.api.OutreachStatus.REPLIED, "
            + "com.veloraa.acquisition.api.OutreachStatus.BOUNCED) then 1 else 0 end) as sent, "
            + "sum(case when m.status = com.veloraa.acquisition.api.OutreachStatus.REPLIED then 1 else 0 end) as replied "
            + "from OutreachMessage m where m.organizationId = :org and m.sentByUserId is not null "
            + "group by m.sentByUserId")
    List<MemberStat> memberStats(@Param("org") UUID organizationId);

    interface MemberStat {
        UUID getUserId();

        long getSent();

        long getReplied();
    }
}
