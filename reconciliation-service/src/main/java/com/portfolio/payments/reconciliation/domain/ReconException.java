package com.portfolio.payments.reconciliation.domain;

import jakarta.persistence.*;
import java.time.LocalDate;
import java.time.OffsetDateTime;

/** One mismatch found by the reconciler. Its status changes as finance works on it. */
@Entity
@Table(name = "recon_exceptions")
public class ReconException {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private LocalDate batchDate;
    private String exceptionType;      // STATUS_MISMATCH, DUPLICATE_CAPTURE, AMOUNT_MISMATCH, MISSING_IN_SETTLEMENT, MISSING_IN_LEDGER
    private String merchantReference;
    private String details;
    private String status;             // OPEN, PROPOSED, RESOLVED, REJECTED
    private OffsetDateTime createdAt;

    @Version
    private long version;

    protected ReconException() {}

    public ReconException(LocalDate batchDate, String exceptionType, String merchantReference, String details) {
        this.batchDate = batchDate;
        this.exceptionType = exceptionType;
        this.merchantReference = merchantReference;
        this.details = details;
        this.status = "OPEN";
        this.createdAt = OffsetDateTime.now();
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public Long getId() { return id; }
    public LocalDate getBatchDate() { return batchDate; }
    public String getExceptionType() { return exceptionType; }
    public String getMerchantReference() { return merchantReference; }
    public String getDetails() { return details; }
    public String getStatus() { return status; }
    public OffsetDateTime getCreatedAt() { return createdAt; }
    public long getVersion() { return version; }
}
