package com.veloraa.acquisition.internal;

import com.veloraa.acquisition.api.OutreachChannel;
import com.veloraa.acquisition.api.OutreachStatus;
import com.veloraa.shared.domain.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

/** A generated (and optionally hand-edited) outreach draft. Sending is the inbox module's job. */
@Entity
@Table(name = "outreach_messages")
public class OutreachMessage extends BaseEntity {

    @Column(name = "organization_id", nullable = false, updatable = false)
    private UUID organizationId;

    @Column(name = "org_lead_id", nullable = false, updatable = false)
    private UUID orgLeadId;

    @Column(name = "lead_id", nullable = false, updatable = false)
    private UUID leadId;

    @Enumerated(EnumType.STRING)
    @Column(name = "channel", nullable = false, updatable = false)
    private OutreachChannel channel;

    @Column(name = "subject")
    private String subject;

    @Column(name = "body", nullable = false)
    private String body;

    @Column(name = "model")
    private String model;

    @Column(name = "edited", nullable = false)
    private boolean edited = false;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false)
    private OutreachStatus status = OutreachStatus.DRAFT;

    @Column(name = "sent_at")
    private Instant sentAt;

    @Column(name = "sent_to")
    private String sentTo;

    @Column(name = "provider_message_id")
    private String providerMessageId;

    @Column(name = "gmail_thread_id")
    private String gmailThreadId;

    @Column(name = "sent_by_user_id")
    private UUID sentByUserId;

    @Column(name = "replied_at")
    private Instant repliedAt;

    protected OutreachMessage() {
    }

    OutreachMessage(UUID organizationId, UUID orgLeadId, UUID leadId, OutreachChannel channel,
                    String subject, String body, String model) {
        this.organizationId = organizationId;
        this.orgLeadId = orgLeadId;
        this.leadId = leadId;
        this.channel = channel;
        this.subject = subject;
        this.body = body;
        this.model = model;
    }

    public OutreachChannel getChannel() {
        return channel;
    }

    public String getSubject() {
        return subject;
    }

    public String getBody() {
        return body;
    }

    public String getModel() {
        return model;
    }

    public boolean isEdited() {
        return edited;
    }

    void editContent(String subject, String body) {
        this.subject = subject;
        this.body = body;
        this.edited = true;
    }

    public UUID getOrganizationId() {
        return organizationId;
    }

    public UUID getOrgLeadId() {
        return orgLeadId;
    }

    public OutreachStatus getStatus() {
        return status;
    }

    public Instant getSentAt() {
        return sentAt;
    }

    public Instant getRepliedAt() {
        return repliedAt;
    }

    public String getGmailThreadId() {
        return gmailThreadId;
    }

    public UUID getSentByUserId() {
        return sentByUserId;
    }

    void markSent(String providerMessageId, String threadId, String sentTo, UUID sentByUserId) {
        this.status = OutreachStatus.SENT;
        this.providerMessageId = providerMessageId;
        this.gmailThreadId = threadId;
        this.sentTo = sentTo;
        this.sentByUserId = sentByUserId;
        this.sentAt = Instant.now();
    }

    /** A reply landed in this thread. Idempotent: a no-op once already marked replied. */
    void markReplied(Instant repliedAt) {
        if (this.status == OutreachStatus.REPLIED) {
            return;
        }
        this.status = OutreachStatus.REPLIED;
        this.repliedAt = repliedAt;
    }
}
