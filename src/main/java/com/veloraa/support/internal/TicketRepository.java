package com.veloraa.support.internal;

import com.veloraa.support.api.TicketStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.UUID;

interface TicketRepository extends JpaRepository<Ticket, UUID> {

    List<Ticket> findByUserIdOrderByCreatedAtDesc(UUID userId);

    /** Admin triage: one status' tickets, newest first, a page at a time (scales past 10k+). */
    Page<Ticket> findByStatusOrderByCreatedAtDesc(TicketStatus status, Pageable pageable);

    Page<Ticket> findAllByOrderByCreatedAtDesc(Pageable pageable);

    @Query("select t.status as status, count(t) as cnt from Ticket t group by t.status")
    List<StatusCount> statusCounts();

    interface StatusCount {
        TicketStatus getStatus();

        long getCnt();
    }
}
