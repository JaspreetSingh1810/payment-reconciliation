package com.portfolio.payments.reconciliation.recon;

import com.portfolio.payments.reconciliation.domain.*;
import java.time.Duration;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Stream;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** Turns one reconciliation exception into one proposed action, or hands it to a person. */
@Component
public class Resolver {

    /** Everything known about one order. payment is null for MISSING_IN_LEDGER. */
    public record Evidence(ReconException exception, Payment payment,
                           List<PspNotification> notifications, List<SettlementLine> lines) {}

    public record Proposal(String ruleName, String actionType, Long correctedAmountMinor,
                           String rootCause, String explanation, String draftNote) {}

    private final Duration duplicateWindow;
    private final int maxSettlementDelayDays;

    public Resolver(@Value("${recon.duplicate-window:5m}") Duration duplicateWindow,
                    @Value("${recon.max-settlement-delay-days:3}") int maxSettlementDelayDays) {
        this.duplicateWindow = duplicateWindow;
        this.maxSettlementDelayDays = maxSettlementDelayDays;
    }

    public Proposal propose(Evidence e) {
        Optional<Proposal> match = switch (e.exception().getExceptionType()) {
            case "STATUS_MISMATCH" -> missedRefund(e).or(() -> chargeback(e));
            case "DUPLICATE_CAPTURE" -> duplicateCapture(e);
            case "AMOUNT_MISMATCH" -> partialCapture(e);
            case "MISSING_IN_SETTLEMENT" -> settledInLaterBatch(e);
            default -> Optional.empty();
        };
        return match.orElseGet(() -> escalate(e));
    }

    private Optional<Proposal> missedRefund(Evidence e) {
        if ("REFUNDED".equals(e.payment().status())) return Optional.empty();
        return successful(e, "REFUND").findFirst().map(r -> new Proposal(
                "MISSED_REFUND_WEBHOOK", "MARK_LEDGER_REFUNDED", null,
                "Refund %s of %s succeeded at the PSP at %s, but the ledger still shows %s."
                        .formatted(r.pspReference(), money(r.amountMinor(), r.currency()), r.eventDate(),
                                e.payment().status()),
                "The PSP confirmed the refund, so only the ledger is out of date. The ledger update was "
                        + "lost before it was written, for example while the notification consumer was down.",
                "Set ledger status of %s to REFUNDED to match PSP refund %s. No money movement needed."
                        .formatted(e.exception().getMerchantReference(), r.pspReference())));
    }

    private Optional<Proposal> chargeback(Evidence e) {
        return e.notifications().stream().filter(n -> n.eventCode().equals("CHARGEBACK")).findFirst()
                .map(c -> new Proposal("CHARGEBACK_RECEIVED", "PREPARE_DISPUTE_RESPONSE", null,
                        "The cardholder raised chargeback %s on %s: %s."
                                .formatted(c.pspReference(), c.eventDate().toLocalDate(), c.reason()),
                        "A CHARGEBACK notification arrived after a successful capture. The ledger must show "
                                + "CHARGEBACK, and finance decides whether to defend it.",
                        disputeEvidence(e, c)));
    }

    private Optional<Proposal> duplicateCapture(Evidence e) {
        List<PspNotification> captures = successful(e, "CAPTURE")
                .sorted(Comparator.comparing(PspNotification::eventDate))
                .toList();
        if (captures.size() < 2) return Optional.empty();
        PspNotification first = captures.get(0);
        PspNotification second = captures.get(1);
        Duration gap = Duration.between(first.eventDate(), second.eventDate());
        boolean sameAuthorisation = Objects.equals(first.originalReference(), second.originalReference());
        if (!sameAuthorisation || first.amountMinor() != second.amountMinor()
                || gap.compareTo(duplicateWindow) > 0) {
            return Optional.empty();
        }
        return Optional.of(new Proposal("DUPLICATE_CAPTURE_RETRY", "REQUEST_DUPLICATE_REFUND", null,
                "The card was captured twice for authorisation %s, %d seconds apart (%s and %s)."
                        .formatted(first.originalReference(), gap.toSeconds(), first.pspReference(),
                                second.pspReference()),
                "Two successful captures of %s within %d minutes is the pattern of a till retrying after a timeout."
                        .formatted(money(first.amountMinor(), first.currency()), duplicateWindow.toMinutes()),
                "Refund the second capture %s (%s) in the PSP portal. Keep the first capture %s."
                        .formatted(second.pspReference(), money(second.amountMinor(), second.currency()),
                                first.pspReference())));
    }

    private Optional<Proposal> partialCapture(Evidence e) {
        List<SettlementLine> settled = e.lines().stream()
                .filter(l -> l.recordType().equals("Settled") && l.batchDate().equals(e.exception().getBatchDate()))
                .toList();
        if (settled.size() != 1) return Optional.empty();
        long settledAmount = settled.get(0).grossMinor();
        boolean captureMatches = successful(e, "CAPTURE").anyMatch(n -> n.amountMinor() == settledAmount);
        if (!captureMatches || settledAmount >= e.payment().amountMinor()) return Optional.empty();
        String currency = e.payment().currency();
        return Optional.of(new Proposal("PARTIAL_CAPTURE", "CORRECT_LEDGER_AMOUNT", settledAmount,
                "Only %s of the authorised %s was captured, so the ledger amount is too high."
                        .formatted(money(settledAmount, currency), money(e.payment().amountMinor(), currency)),
                "The capture notification and the settlement line agree on %s. A partial capture usually "
                        .formatted(money(settledAmount, currency))
                        + "means an item was removed from the order before it was charged.",
                "Correct the ledger amount of %s from %d to %d (minor units) to match capture and settlement."
                        .formatted(e.exception().getMerchantReference(), e.payment().amountMinor(), settledAmount)));
    }

    private Optional<Proposal> settledInLaterBatch(Evidence e) {
        LocalDate batch = e.exception().getBatchDate();
        return e.lines().stream()
                .filter(l -> l.recordType().equals("Settled")
                        && l.grossMinor() == e.payment().amountMinor()
                        && l.batchDate().isAfter(batch)
                        && !l.batchDate().isAfter(batch.plusDays(maxSettlementDelayDays)))
                .findFirst()
                .map(l -> new Proposal("SETTLED_NEXT_BATCH", "ACCEPT_AS_TIMING_DIFFERENCE", null,
                        "Captured at %s and settled in the %s batch instead of %s."
                                .formatted(e.payment().capturedAt(), l.batchDate(), batch),
                        "The full amount appears as Settled %d day(s) later. Late-evening captures often "
                                .formatted(l.batchDate().toEpochDay() - batch.toEpochDay())
                                + "miss the PSP's daily cut-off.",
                        "Timing difference only: %s settled in batch %s (%s). No action needed."
                                .formatted(e.exception().getMerchantReference(), l.batchDate(), l.pspReference())));
    }

    private Proposal escalate(Evidence e) {
        ReconException ex = e.exception();
        return new Proposal("NO_RULE_MATCHED", "ESCALATE_TO_FINANCE", null,
                "No known pattern matches this exception.", ex.getDetails(),
                "Please investigate %s for order %s in batch %s. Reconciler found: %s"
                        .formatted(ex.getExceptionType(), ex.getMerchantReference(), ex.getBatchDate(), ex.getDetails()));
    }

    private String disputeEvidence(Evidence e, PspNotification chargeback) {
        Payment p = e.payment();
        String authorisation = successful(e, "AUTHORISATION")
                .map(n -> n.pspReference() + " at " + n.eventDate())
                .findFirst().orElse("not found");
        return """
                Dispute evidence for %s (chargeback %s, %s)
                Store: %s
                Authorisation: %s
                Captured: %s
                Reason given: %s
                Attach the till receipt and the PIN or signature log for this transaction."""
                .formatted(p.merchantReference(), chargeback.pspReference(),
                        money(chargeback.amountMinor(), chargeback.currency()), p.storeId(), authorisation,
                        p.capturedAt(), chargeback.reason());
    }

    private static Stream<PspNotification> successful(Evidence e, String eventCode) {
        return e.notifications().stream().filter(n -> n.success() && n.eventCode().equals(eventCode));
    }

    static String money(long minor, String currency) {
        return "%s %,.2f".formatted(currency, minor / 100.0);
    }
}
