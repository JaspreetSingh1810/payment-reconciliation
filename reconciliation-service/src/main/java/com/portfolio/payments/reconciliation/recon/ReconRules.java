package com.portfolio.payments.reconciliation.recon;

import com.portfolio.payments.reconciliation.domain.PspNotification;
import com.portfolio.payments.reconciliation.domain.ReconException;
import com.portfolio.payments.reconciliation.domain.SettlementLine;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

public final class ReconRules {

    /** Which actions make sense for which exception type. */
    public static final Map<String, Set<String>> ALLOWED = Map.of(
            "STATUS_MISMATCH", Set.of("MARK_LEDGER_REFUNDED", "PREPARE_DISPUTE_RESPONSE", "ESCALATE_TO_FINANCE"),
            "DUPLICATE_CAPTURE", Set.of("REQUEST_DUPLICATE_REFUND", "ESCALATE_TO_FINANCE"),
            "AMOUNT_MISMATCH", Set.of("CORRECT_LEDGER_AMOUNT", "ESCALATE_TO_FINANCE"),
            "MISSING_IN_SETTLEMENT", Set.of("ACCEPT_AS_TIMING_DIFFERENCE", "ESCALATE_TO_FINANCE"),
            "MISSING_IN_LEDGER", Set.of("ESCALATE_TO_FINANCE"));

    public static final String[] ALL_ACTIONS = {
            "MARK_LEDGER_REFUNDED", "PREPARE_DISPUTE_RESPONSE", "REQUEST_DUPLICATE_REFUND",
            "CORRECT_LEDGER_AMOUNT", "ACCEPT_AS_TIMING_DIFFERENCE", "ESCALATE_TO_FINANCE"};

    private ReconRules() {}

    public static Optional<String> check(ReconException ex, String action, long correctedAmount,
                                         List<PspNotification> notes, List<SettlementLine> lines,
                                         String draftNote) {
        if (!ALLOWED.getOrDefault(ex.getExceptionType(), Set.of()).contains(action)) {
            return Optional.of("%s is not allowed for %s. Allowed: %s"
                    .formatted(action, ex.getExceptionType(), ALLOWED.get(ex.getExceptionType())));
        }
        if (!action.equals("CORRECT_LEDGER_AMOUNT") && correctedAmount != 0) {
            return Optional.of("corrected_amount_minor must be 0 unless the action is CORRECT_LEDGER_AMOUNT.");
        }
        switch (action) {
            case "CORRECT_LEDGER_AMOUNT" -> {
                List<SettlementLine> settled = lines.stream()
                        .filter(l -> l.batchDate().equals(ex.getBatchDate()) && l.recordType().equals("Settled"))
                        .toList();
                boolean settledMatches = settled.size() == 1 && settled.get(0).grossMinor() == correctedAmount;
                boolean captureMatches = notes.stream().anyMatch(n -> n.eventCode().equals("CAPTURE")
                        && n.success() && n.amountMinor() == correctedAmount);
                if (!settledMatches || !captureMatches) {
                    return Optional.of("corrected_amount_minor %d is not backed by both the settled line and a "
                            .formatted(correctedAmount) + "successful CAPTURE notification.");
                }
            }
            case "MARK_LEDGER_REFUNDED" -> {
                boolean refundSeen = notes.stream().anyMatch(n -> n.eventCode().equals("REFUND") && n.success())
                        || lines.stream().anyMatch(l -> l.recordType().equals("Refunded"));
                if (!refundSeen) return Optional.of("No successful refund is recorded for this order.");
            }
            case "PREPARE_DISPUTE_RESPONSE" -> {
                boolean chargeback = notes.stream().anyMatch(n -> n.eventCode().equals("CHARGEBACK"))
                        || lines.stream().anyMatch(l -> l.recordType().equals("Chargeback"));
                if (!chargeback) return Optional.of("No chargeback is recorded for this order.");
            }
            case "ACCEPT_AS_TIMING_DIFFERENCE" -> {
                boolean settledLater = lines.stream().anyMatch(l -> l.recordType().equals("Settled")
                        && l.batchDate().isAfter(ex.getBatchDate()));
                if (!settledLater) return Optional.of("No later batch settles this order, so it is not a timing difference.");
            }
            case "REQUEST_DUPLICATE_REFUND" -> {
                long captures = notes.stream().filter(n -> n.eventCode().equals("CAPTURE") && n.success()).count();
                if (captures < 2) return Optional.of("Fewer than two successful captures: not a duplicate.");
            }
            default -> { }
        }
        if (draftNote == null || draftNote.isBlank() || draftNote.length() > 1000) {
            return Optional.of("draft_note must be between 1 and 1000 characters.");
        }
        return Optional.empty();
    }
}
