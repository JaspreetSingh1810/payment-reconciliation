package com.portfolio.payments.reconciliation.recon;

import com.portfolio.payments.reconciliation.domain.*;
import io.micrometer.core.instrument.MeterRegistry;
import java.util.NoSuchElementException;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ActionService {

    private static final Logger log = LoggerFactory.getLogger(ActionService.class);

    private final ReconExceptionRepository exceptions;
    private final ProposedActionRepository actions;
    private final PaymentRepository payments;
    private final Resolver resolver;
    private final MeterRegistry metrics;

    public ActionService(ReconExceptionRepository exceptions, ProposedActionRepository actions,
                         PaymentRepository payments, Resolver resolver, MeterRegistry metrics) {
        this.exceptions = exceptions;
        this.actions = actions;
        this.payments = payments;
        this.resolver = resolver;
        this.metrics = metrics;
    }

    /** Loads the evidence, gets one proposal from the rules, checks it and saves it. */
    @Transactional
    public ProposedAction resolve(long exceptionId) {
        Optional<ProposedAction> existing = actions.pendingFor(exceptionId);
        if (existing.isPresent()) return existing.get();   // Kafka may deliver the same message twice

        ReconException ex = findException(exceptionId);
        String ref = ex.getMerchantReference();
        Resolver.Evidence evidence = new Resolver.Evidence(ex, payments.payment(ref).orElse(null),
                payments.notifications(ref), payments.settlementLines(ref));
        Resolver.Proposal p = resolver.propose(evidence);

        Optional<String> problem = ReconRules.check(ex, p.actionType(),
                p.correctedAmountMinor() == null ? 0 : p.correctedAmountMinor(),
                evidence.notifications(), evidence.lines(), p.draftNote());
        if (problem.isPresent()) {
            log.warn("Rule {} gave an invalid proposal for exception {}: {}", p.ruleName(), exceptionId, problem.get());
            p = new Resolver.Proposal("RULE_CHECK_FAILED", "ESCALATE_TO_FINANCE", null,
                    "The automatic proposal failed validation: " + problem.get(), ex.getDetails(),
                    "Please investigate exception %d for %s manually.".formatted(ex.getId(), ref));
        }

        ProposedAction saved = actions.save(new ProposedAction(ex.getId(), p.actionType(), p.correctedAmountMinor(),
                p.rootCause(), p.explanation(), p.draftNote(), p.ruleName()));
        ex.setStatus("PROPOSED");
        metrics.counter("recon.proposals", "rule", p.ruleName()).increment();
        return saved;
    }

    @Transactional
    public ProposedAction rerun(long exceptionId) {
        actions.pendingFor(exceptionId).ifPresent(ProposedAction::supersede);
        actions.flush();   // the partial unique index allows only one pending action per exception
        return resolve(exceptionId);
    }

    /** The only code path that changes the ledger. It never calls the PSP. */
    @Transactional
    public ProposedAction approve(long actionId, String by, String note) {
        ProposedAction a = findAction(actionId);
        ReconException ex = findException(a.getExceptionId());
        String ref = ex.getMerchantReference();

        a.approve(by, note);   // throws if the action is not pending
        switch (a.getActionType()) {
            case "MARK_LEDGER_REFUNDED" -> payments.setStatus(ref, "REFUNDED");
            case "CORRECT_LEDGER_AMOUNT" -> payments.setAmount(ref, a.getCorrectedAmountMinor());
            case "PREPARE_DISPUTE_RESPONSE" -> {
                payments.setStatus(ref, "CHARGEBACK");
                payments.addFinanceTask(ex.getId(), "DISPUTE_RESPONSE", ref, a.getDraftNote());
            }
            case "REQUEST_DUPLICATE_REFUND" -> payments.addFinanceTask(ex.getId(), "REFUND_REQUEST", ref, a.getDraftNote());
            case "ESCALATE_TO_FINANCE" -> payments.addFinanceTask(ex.getId(), "ESCALATION", ref, a.getDraftNote());
            case "ACCEPT_AS_TIMING_DIFFERENCE" -> { /* nothing to change: the next batch settles it */ }
            default -> throw new IllegalStateException("Unknown action " + a.getActionType());
        }
        ex.setStatus("RESOLVED");
        metrics.counter("recon.decisions", "decision", "approved", "rule", a.getRuleName()).increment();
        return a;
    }

    @Transactional
    public ProposedAction reject(long actionId, String by, String note) {
        ProposedAction a = findAction(actionId);
        a.reject(by, note);
        findException(a.getExceptionId()).setStatus("REJECTED");
        metrics.counter("recon.decisions", "decision", "rejected", "rule", a.getRuleName()).increment();
        return a;
    }

    private ProposedAction findAction(long id) {
        return actions.findById(id).orElseThrow(() -> new NoSuchElementException("No action " + id));
    }

    private ReconException findException(long id) {
        return exceptions.findById(id).orElseThrow(() -> new NoSuchElementException("No exception " + id));
    }
}
