package com.portfolio.payments.reconciliation;

import static org.assertj.core.api.Assertions.assertThat;

import com.portfolio.payments.reconciliation.domain.*;
import com.portfolio.payments.reconciliation.recon.ReconRules;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import org.junit.jupiter.api.Test;

class ReconRulesTest {

    private final LocalDate batch = LocalDate.of(2026, 12, 25);
    private final OffsetDateTime t = OffsetDateTime.parse("2026-12-25T14:10:00+05:30");

    private ReconException ex(String type) {
        return new ReconException(batch, type, "ORD-1005", "details");
    }

    private PspNotification capture(long amount) {
        return new PspNotification(1, "PSP-1005C", "PSP-1005", "ORD-1005", "CAPTURE", true, amount, "INR", null, t, t);
    }

    private SettlementLine settled(LocalDate day, long amount) {
        return new SettlementLine(1, day, "ORD-1005", "PSP-1005C", "Settled", amount, 0, "INR");
    }

    @Test void acceptsAmountCorrectionBackedByEvidence() {
        assertThat(ReconRules.check(ex("AMOUNT_MISMATCH"), "CORRECT_LEDGER_AMOUNT", 499900,
                List.of(capture(499900)), List.of(settled(batch, 499900)), "note")).isEmpty();
    }

    @Test void rejectsAmountNotInEvidence() {
        assertThat(ReconRules.check(ex("AMOUNT_MISMATCH"), "CORRECT_LEDGER_AMOUNT", 549900,
                List.of(capture(499900)), List.of(settled(batch, 499900)), "note")).isPresent();
    }

    @Test void rejectsActionNotAllowedForType() {
        assertThat(ReconRules.check(ex("AMOUNT_MISMATCH"), "MARK_LEDGER_REFUNDED", 0,
                List.of(), List.of(), "note")).hasValueSatisfying(e -> assertThat(e).contains("not allowed"));
    }

    @Test void timingDifferenceNeedsALaterBatch() {
        assertThat(ReconRules.check(ex("MISSING_IN_SETTLEMENT"), "ACCEPT_AS_TIMING_DIFFERENCE", 0,
                List.of(), List.of(), "note")).isPresent();
        assertThat(ReconRules.check(ex("MISSING_IN_SETTLEMENT"), "ACCEPT_AS_TIMING_DIFFERENCE", 0,
                List.of(), List.of(settled(batch.plusDays(1), 349900)), "note")).isEmpty();
    }
}
