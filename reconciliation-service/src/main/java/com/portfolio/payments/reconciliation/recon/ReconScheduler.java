package com.portfolio.payments.reconciliation.recon;

import com.portfolio.payments.reconciliation.domain.PaymentRepository;
import java.time.LocalDate;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class ReconScheduler {

    private static final Logger log = LoggerFactory.getLogger(ReconScheduler.class);

    private final Reconciler reconciler;
    private final PaymentRepository payments;

    public ReconScheduler(Reconciler reconciler, PaymentRepository payments) {
        this.reconciler = reconciler;
        this.payments = payments;
    }

    /** Reconciles yesterday's batch every morning. A second run the same day opens nothing new. */
    @Scheduled(cron = "${recon.daily-cron}", zone = "Asia/Kolkata")
    public void reconcileYesterday() {
        LocalDate yesterday = payments.yesterday();
        List<Long> opened = reconciler.reconcile(yesterday);
        log.info("Daily reconciliation for {} opened {} exception(s)", yesterday, opened.size());
    }
}
