package com.portfolio.payments.reconciliation.api;

import com.portfolio.payments.reconciliation.domain.*;
import com.portfolio.payments.reconciliation.recon.ActionService;
import com.portfolio.payments.reconciliation.recon.Reconciler;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import java.time.LocalDate;
import java.util.*;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.*;

@RestController
public class ReconController {

    public record Decision(@NotBlank String by, String note) {}

    private final Reconciler reconciler;
    private final ReconExceptionRepository exceptions;
    private final ProposedActionRepository actions;
    private final PaymentRepository payments;
    private final ActionService service;

    public ReconController(Reconciler reconciler, ReconExceptionRepository exceptions,
                           ProposedActionRepository actions, PaymentRepository payments, ActionService service) {
        this.reconciler = reconciler;
        this.exceptions = exceptions;
        this.actions = actions;
        this.payments = payments;
        this.service = service;
    }

    /** Defaults to yesterday's batch (by the database's date). */
    @PostMapping("/reconciliation/runs")
    public Map<String, Object> run(@RequestParam(required = false)
                                   @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate batchDate) {
        LocalDate day = batchDate != null ? batchDate : payments.yesterday();
        return Map.of("batchDate", day, "exceptionsOpened", reconciler.reconcile(day));
    }

    @GetMapping("/exceptions")
    public List<Map<String, Object>> exceptions() {
        List<Map<String, Object>> out = new ArrayList<>();
        for (ReconException ex : exceptions.findAllByOrderByIdAsc()) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("exception", ex);
            row.put("latestAction", actions.findByExceptionIdOrderByIdDesc(ex.getId()).stream().findFirst().orElse(null));
            out.add(row);
        }
        return out;
    }

    /** The exception with all its evidence, so a finance user can check the proposal. */
    @GetMapping("/exceptions/{id}")
    public Map<String, Object> exception(@PathVariable long id) {
        ReconException ex = exceptions.findById(id).orElseThrow(() -> new NoSuchElementException("No exception " + id));
        String ref = ex.getMerchantReference();
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("exception", ex);
        out.put("actions", actions.findByExceptionIdOrderByIdDesc(id));
        out.put("payment", payments.payment(ref).orElse(null));
        out.put("notifications", payments.notifications(ref));
        out.put("settlementLines", payments.settlementLines(ref));
        return out;
    }

    @PostMapping("/exceptions/{id}/rerun")
    public ProposedAction rerun(@PathVariable long id) {
        return service.rerun(id);
    }

    @PostMapping("/actions/{id}/approve")
    public ProposedAction approve(@PathVariable long id, @Valid @RequestBody Decision d) {
        return service.approve(id, d.by(), d.note());
    }

    @PostMapping("/actions/{id}/reject")
    public ProposedAction reject(@PathVariable long id, @Valid @RequestBody Decision d) {
        return service.reject(id, d.by(), d.note());
    }

    @GetMapping("/payments/{ref}")
    public Payment payment(@PathVariable String ref) {
        return payments.payment(ref).orElseThrow(() -> new NoSuchElementException("No payment " + ref));
    }

    @GetMapping("/finance-tasks")
    public List<Map<String, Object>> financeTasks() {
        return payments.financeTasks();
    }
}
