package com.veloraa.credit.internal;

import com.veloraa.credit.api.CreditSource;
import com.veloraa.shared.domain.AbstractCreatedEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Append-only journal row for one credit movement. Constructed only via the
 * static factories so each {@link LedgerType} is built consistently. The only
 * mutation allowed after creation is a HOLD's {@code holdStatus} (OPEN ->
 * CAPTURED/RELEASED).
 */
@Entity
@Table(name = "credit_ledger")
public class CreditLedgerEntry extends AbstractCreatedEntity {

    @Enumerated(EnumType.STRING)
    @Column(name = "type", nullable = false, updatable = false)
    private LedgerType type;

    @Column(name = "wallet_id", nullable = false, updatable = false)
    private UUID walletId;

    @Column(name = "amount", nullable = false, updatable = false)
    private int amount;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "lot_allocations", nullable = false, columnDefinition = "jsonb")
    private List<LotAllocation> lotAllocations = new ArrayList<>();

    @Column(name = "reference_type")
    private String referenceType;

    @Column(name = "reference_id")
    private UUID referenceId;

    @Column(name = "idempotency_key")
    private String idempotencyKey;

    @Column(name = "actor_user_id")
    private UUID actorUserId;

    @Column(name = "reason")
    private String reason;

    @Enumerated(EnumType.STRING)
    @Column(name = "hold_status")
    private HoldStatus holdStatus;

    protected CreditLedgerEntry() {
    }

    private CreditLedgerEntry(LedgerType type, UUID walletId, int amount, List<LotAllocation> allocations) {
        this.type = type;
        this.walletId = walletId;
        this.amount = amount;
        this.lotAllocations = allocations != null ? allocations : new ArrayList<>();
    }

    static CreditLedgerEntry grant(UUID walletId, int amount, CreditSource source, UUID sourceRef,
                                   String idempotencyKey, List<LotAllocation> allocations) {
        CreditLedgerEntry e = new CreditLedgerEntry(LedgerType.GRANT, walletId, amount, allocations);
        e.referenceType = "LOT:" + source.name();
        e.referenceId = sourceRef;
        e.idempotencyKey = idempotencyKey;
        return e;
    }

    static CreditLedgerEntry hold(UUID walletId, int amount, String referenceType, UUID referenceId,
                                  String idempotencyKey, UUID actorUserId, List<LotAllocation> allocations) {
        CreditLedgerEntry e = new CreditLedgerEntry(LedgerType.HOLD, walletId, -amount, allocations);
        e.referenceType = referenceType;
        e.referenceId = referenceId;
        e.idempotencyKey = idempotencyKey;
        e.actorUserId = actorUserId; // who spent it — powers per-member usage + caps
        e.holdStatus = HoldStatus.OPEN;
        return e;
    }

    static CreditLedgerEntry capture(CreditLedgerEntry hold) {
        // Zero net movement: the decrement already happened at HOLD time.
        CreditLedgerEntry e = new CreditLedgerEntry(LedgerType.CAPTURE, hold.walletId, 0,
                new ArrayList<>(hold.lotAllocations));
        e.referenceType = "HOLD";
        e.referenceId = hold.getId();
        return e;
    }

    static CreditLedgerEntry release(CreditLedgerEntry hold, int restored) {
        CreditLedgerEntry e = new CreditLedgerEntry(LedgerType.RELEASE, hold.walletId, restored,
                new ArrayList<>(hold.lotAllocations));
        e.referenceType = "HOLD";
        e.referenceId = hold.getId();
        return e;
    }

    static CreditLedgerEntry expire(UUID walletId, int amount, UUID lotId) {
        List<LotAllocation> allocations = new ArrayList<>();
        allocations.add(new LotAllocation(lotId, amount));
        return new CreditLedgerEntry(LedgerType.EXPIRE, walletId, -amount, allocations);
    }

    static CreditLedgerEntry adminAdjust(UUID walletId, int amount, String reason, UUID actorUserId,
                                         List<LotAllocation> allocations) {
        CreditLedgerEntry e = new CreditLedgerEntry(LedgerType.ADMIN_ADJUST, walletId, amount, allocations);
        e.reason = reason;
        e.actorUserId = actorUserId;
        return e;
    }

    LedgerType getType() {
        return type;
    }

    UUID getWalletId() {
        return walletId;
    }

    int getAmount() {
        return amount;
    }

    List<LotAllocation> getLotAllocations() {
        return lotAllocations;
    }

    HoldStatus getHoldStatus() {
        return holdStatus;
    }

    String getIdempotencyKey() {
        return idempotencyKey;
    }

    void markCaptured() {
        this.holdStatus = HoldStatus.CAPTURED;
    }

    void markReleased() {
        this.holdStatus = HoldStatus.RELEASED;
    }
}
