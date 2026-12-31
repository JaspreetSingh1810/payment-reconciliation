package com.portfolio.payments.reconciliation.domain;

import jakarta.persistence.*;
import java.time.OffsetDateTime;

/** The fix a resolution rule proposes for one exception. Nothing happens until finance approves it. */
@Entity
@Table(name = "proposed_actions")
public class ProposedAction {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private Long exceptionId;
    private String actionType;
    private Long correctedAmountMinor;
    private String rootCause;
    private String explanation;
    private String draftNote;
    private String ruleName;
    private String status;             // PENDING_APPROVAL, APPROVED, REJECTED, SUPERSEDED
    private String decidedBy;
    private OffsetDateTime decidedAt;
    private String decisionNote;
    private OffsetDateTime createdAt;

    /** Two finance users deciding the same action at once: the second save fails instead of overwriting. */
    @Version
    private long version;

    protected ProposedAction() {}

    public ProposedAction(Long exceptionId, String actionType, Long correctedAmountMinor, String rootCause,
                          String explanation, String draftNote, String ruleName) {
        this.exceptionId = exceptionId;
        this.actionType = actionType;
        this.correctedAmountMinor = correctedAmountMinor;
        this.rootCause = rootCause;
        this.explanation = explanation;
        this.draftNote = draftNote;
        this.ruleName = ruleName;
        this.status = "PENDING_APPROVAL";
        this.createdAt = OffsetDateTime.now();
    }

    public void approve(String by, String note) { decide("APPROVED", by, note); }
    public void reject(String by, String note) { decide("REJECTED", by, note); }
    public void supersede() { decide("SUPERSEDED", null, null); }

    private void decide(String newStatus, String by, String note) {
        if (!"PENDING_APPROVAL".equals(status)) {
            throw new IllegalStateException("Action " + id + " is already " + status);
        }
        this.status = newStatus;
        this.decidedBy = by;
        this.decisionNote = note;
        this.decidedAt = OffsetDateTime.now();
    }

    public Long getId() { return id; }
    public Long getExceptionId() { return exceptionId; }
    public String getActionType() { return actionType; }
    public Long getCorrectedAmountMinor() { return correctedAmountMinor; }
    public String getRootCause() { return rootCause; }
    public String getExplanation() { return explanation; }
    public String getDraftNote() { return draftNote; }
    public String getRuleName() { return ruleName; }
    public String getStatus() { return status; }
    public String getDecidedBy() { return decidedBy; }
    public OffsetDateTime getDecidedAt() { return decidedAt; }
    public String getDecisionNote() { return decisionNote; }
    public OffsetDateTime getCreatedAt() { return createdAt; }
    public long getVersion() { return version; }
}
