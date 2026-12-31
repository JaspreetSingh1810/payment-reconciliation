package com.portfolio.payments.reconciliation;

import static org.assertj.core.api.Assertions.assertThat;

import com.portfolio.payments.reconciliation.domain.*;
import com.portfolio.payments.reconciliation.recon.Resolver;
import java.time.Duration;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import org.junit.jupiter.api.Test;

class ResolverTest {

    private final Resolver resolver = new Resolver(Duration.ofMinutes(5), 3);
    private final LocalDate batch = LocalDate.of(2026, 12, 25);
    private final OffsetDateTime noon = OffsetDateTime.parse("2026-12-25T12:00:00+05:30");

    private ReconException ex(String type) {
        return new ReconException(batch, type, "ORD-1", "details");
    }

    private Payment payment(long amount) {
        return new Payment("ORD-1", "BLR-012", "PSP-1", amount, "INR", "CAPTURED", noon, noon);
    }

    private PspNotification capture(String ref, long amount, OffsetDateTime at) {
        return new PspNotification(1, ref, "PSP-1", "ORD-1", "CAPTURE", true, amount, "INR", null, at, at);
    }

    private SettlementLine settled(String ref, long amount) {
        return new SettlementLine(1, batch, "ORD-1", ref, "Settled", amount, 0, "INR");
    }

    @Test void partialCaptureCorrectsTheLedgerToTheCapturedAmount() {
        Resolver.Proposal p = resolver.propose(new Resolver.Evidence(ex("AMOUNT_MISMATCH"), payment(549900),
                List.of(capture("PSP-1C", 499900, noon)), List.of(settled("PSP-1C", 499900))));
        assertThat(p.actionType()).isEqualTo("CORRECT_LEDGER_AMOUNT");
        assertThat(p.correctedAmountMinor()).isEqualTo(499900L);
    }

    @Test void twoCapturesSecondsApartAreADuplicate() {
        Resolver.Proposal p = resolver.propose(new Resolver.Evidence(ex("DUPLICATE_CAPTURE"), payment(89900),
                List.of(capture("PSP-1C", 89900, noon), capture("PSP-1D", 89900, noon.plusSeconds(36))), List.of()));
        assertThat(p.actionType()).isEqualTo("REQUEST_DUPLICATE_REFUND");
        assertThat(p.draftNote()).contains("PSP-1D");
    }

    @Test void capturesFortyMinutesApartGoToAPerson() {
        Resolver.Proposal p = resolver.propose(new Resolver.Evidence(ex("DUPLICATE_CAPTURE"), payment(89900),
                List.of(capture("PSP-1C", 89900, noon), capture("PSP-1D", 89900, noon.plusMinutes(40))), List.of()));
        assertThat(p.actionType()).isEqualTo("ESCALATE_TO_FINANCE");
    }
}
