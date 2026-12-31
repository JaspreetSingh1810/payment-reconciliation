package com.portfolio.payments.reconciliation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.portfolio.payments.reconciliation.domain.*;
import com.portfolio.payments.reconciliation.events.PaymentListeners;
import com.portfolio.payments.reconciliation.recon.ActionService;
import com.portfolio.payments.reconciliation.recon.Reconciler;
import java.time.LocalDate;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.test.annotation.DirtiesContext;

/**
 * Runs against the seeded demo batch in a real Postgres. Listeners are off, so each test drives the
 * steps itself; DirtiesContext gives every test a freshly seeded database.
 */
@SpringBootTest(properties = "spring.kafka.listener.auto-startup=false")
@Import(ContainersConfig.class)
@DirtiesContext(classMode = DirtiesContext.ClassMode.BEFORE_EACH_TEST_METHOD)
class ReconciliationFlowIT {

    @Autowired Reconciler reconciler;
    @Autowired ActionService actions;
    @Autowired ReconExceptionRepository exceptions;
    @Autowired ProposedActionRepository proposals;
    @Autowired PaymentRepository payments;
    @Autowired PaymentListeners listeners;

    @Test
    void findsExactlyTheFiveSeededProblemsOnce() {
        LocalDate yesterday = payments.yesterday();

        reconciler.reconcile(yesterday);

        Map<String, String> typeByOrder = exceptions.findAll().stream()
                .collect(Collectors.toMap(ReconException::getMerchantReference, ReconException::getExceptionType));
        assertThat(typeByOrder).containsExactlyInAnyOrderEntriesOf(Map.of(
                "ORD-1002", "STATUS_MISMATCH",
                "ORD-1003", "DUPLICATE_CAPTURE",
                "ORD-1004", "MISSING_IN_SETTLEMENT",
                "ORD-1005", "AMOUNT_MISMATCH",
                "ORD-1006", "STATUS_MISMATCH"));
        assertThat(reconciler.reconcile(yesterday)).isEmpty();   // running twice opens nothing new
    }

    @Test
    void proposesTheRightActionForEveryExceptionAndApprovalFixesTheLedger() {
        reconciler.reconcile(payments.yesterday());

        Map<String, String> actual = new TreeMap<>();
        for (ReconException ex : exceptions.findAll()) {
            actual.put(ex.getMerchantReference(), actions.resolve(ex.getId()).getActionType());
        }
        assertThat(actual).isEqualTo(new TreeMap<>(Map.of(
                "ORD-1002", "MARK_LEDGER_REFUNDED",
                "ORD-1003", "REQUEST_DUPLICATE_REFUND",
                "ORD-1004", "ACCEPT_AS_TIMING_DIFFERENCE",
                "ORD-1005", "CORRECT_LEDGER_AMOUNT",
                "ORD-1006", "PREPARE_DISPUTE_RESPONSE")));

        ProposedAction partial = pendingFor("ORD-1005");
        actions.approve(partial.getId(), "finance.ops", null);
        assertThat(payments.payment("ORD-1005").orElseThrow().amountMinor()).isEqualTo(499900L);
        assertThatThrownBy(() -> actions.approve(partial.getId(), "finance.ops", null))
                .isInstanceOf(IllegalStateException.class);   // approving twice is refused
    }

    @Test
    void twoFinanceUsersCannotBothDecideTheSameAction() {
        reconciler.reconcile(payments.yesterday());
        ReconException ex = exceptions.findAll().getFirst();
        ProposedAction saved = actions.resolve(ex.getId());

        ProposedAction alice = proposals.findById(saved.getId()).orElseThrow();
        ProposedAction bob = proposals.findById(saved.getId()).orElseThrow();
        alice.approve("alice", null);
        proposals.save(alice);
        bob.reject("bob", null);

        assertThatThrownBy(() -> proposals.save(bob)).isInstanceOf(ObjectOptimisticLockingFailureException.class);
    }

    @Test
    void aWebhookDeliveredTwiceChangesTheLedgerOnce() throws Exception {
        String refund = """
                {"psp":"ADYEN","pspReference":"PSP-1001R","originalReference":"PSP-1001","merchantReference":"ORD-1001",
                 "eventCode":"REFUND","success":true,"amountMinor":129900,"currency":"INR","reason":null,
                 "eventDate":"2026-12-26T10:15:00+05:30"}""";

        listeners.onNotification(refund);
        listeners.onNotification(refund);

        assertThat(payments.payment("ORD-1001").orElseThrow().status()).isEqualTo("REFUNDED");
        assertThat(payments.notifications("ORD-1001")).filteredOn(n -> n.eventCode().equals("REFUND")).hasSize(1);
    }

    private ProposedAction pendingFor(String ref) {
        return exceptions.findAll().stream()
                .filter(ex -> ex.getMerchantReference().equals(ref))
                .map(ex -> proposals.pendingFor(ex.getId()).orElseThrow())
                .findFirst().orElseThrow();
    }
}
