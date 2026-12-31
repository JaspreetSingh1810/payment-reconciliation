package com.portfolio.payments.reconciliation.recon;

import com.portfolio.payments.reconciliation.domain.*;
import com.portfolio.payments.reconciliation.events.EventPublisher;
import com.portfolio.payments.reconciliation.events.Topics;
import io.micrometer.core.instrument.MeterRegistry;
import java.time.LocalDate;
import java.util.*;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

/**
 * Matches the ledger against one settlement batch. Amounts are compared in minor units, so there are
 * no rounding errors, and the unique key on exceptions means running the same batch twice opens nothing new.
 */
@Component
public class Reconciler {

    private final PaymentRepository payments;
    private final EventPublisher publisher;
    private final MeterRegistry metrics;

    public Reconciler(PaymentRepository payments, EventPublisher publisher, MeterRegistry metrics) {
        this.payments = payments;
        this.publisher = publisher;
        this.metrics = metrics;
    }

    public List<Long> reconcile(LocalDate batch) {
        List<Long> opened = new ArrayList<>();
        Map<String, List<SettlementLine>> byOrder = payments.batch(batch).stream()
                .collect(Collectors.groupingBy(SettlementLine::merchantReference, LinkedHashMap::new, Collectors.toList()));

        byOrder.forEach((ref, lines) -> {
            Optional<Payment> found = payments.payment(ref);
            if (found.isEmpty()) {
                open(batch, "MISSING_IN_LEDGER", ref,
                        "Settlement has %d line(s) for an order the ledger does not know.".formatted(lines.size()), opened);
                return;
            }
            Payment p = found.get();
            List<SettlementLine> settled = lines.stream().filter(l -> l.recordType().equals("Settled")).toList();

            if (settled.size() > 1) {
                long total = settled.stream().mapToLong(SettlementLine::grossMinor).sum();
                String refs = settled.stream().map(SettlementLine::pspReference).collect(Collectors.joining(", "));
                open(batch, "DUPLICATE_CAPTURE", ref,
                        "Settlement has %d Settled lines (%s) totalling %d %s; ledger amount is %d."
                                .formatted(settled.size(), refs, total, p.currency(), p.amountMinor()), opened);
            } else if (settled.size() == 1 && settled.get(0).grossMinor() != p.amountMinor()) {
                open(batch, "AMOUNT_MISMATCH", ref,
                        "Settled gross is %d %s; ledger amount is %d."
                                .formatted(settled.get(0).grossMinor(), p.currency(), p.amountMinor()), opened);
            }
            if (has(lines, "Refunded") && !p.status().equals("REFUNDED")) {
                open(batch, "STATUS_MISMATCH", ref,
                        "Settlement shows a refund; ledger status is %s.".formatted(p.status()), opened);
            }
            if (has(lines, "Chargeback") && !p.status().equals("CHARGEBACK")) {
                open(batch, "STATUS_MISMATCH", ref,
                        "Settlement shows a chargeback; ledger status is %s.".formatted(p.status()), opened);
            }
        });

        for (Payment p : payments.capturedOn(batch)) {
            List<SettlementLine> lines = byOrder.getOrDefault(p.merchantReference(), List.of());
            if (!has(lines, "Settled")) {
                open(batch, "MISSING_IN_SETTLEMENT", p.merchantReference(),
                        "Ledger shows a capture at %s, but batch %s has no Settled line."
                                .formatted(p.capturedAt(), batch), opened);
            }
        }
        return opened;
    }

    private static boolean has(List<SettlementLine> lines, String type) {
        return lines.stream().anyMatch(l -> l.recordType().equals(type));
    }

    private void open(LocalDate batch, String type, String ref, String details, List<Long> opened) {
        payments.openException(batch, type, ref, details).ifPresent(id -> {
            opened.add(id);
            metrics.counter("recon.exceptions.opened", "type", type).increment();
            publisher.publish(Topics.RECON_EXCEPTIONS, ref, new Topics.ExceptionMessage(id));
        });
    }
}
