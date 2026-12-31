package com.portfolio.payments.reconciliation.domain;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * Ledger, PSP notifications and settlement lines. Plain SQL: these are read-mostly facts, and
 * ON CONFLICT DO NOTHING gives idempotent inserts that JPA can't express.
 */
@Repository
public class PaymentRepository {

    private final JdbcClient jdbc;

    public PaymentRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public Optional<Payment> payment(String ref) {
        return jdbc.sql("SELECT * FROM payments WHERE merchant_reference = :ref")
                .param("ref", ref).query(Payment.class).optional();
    }

    public List<Payment> capturedOn(LocalDate day) {
        return jdbc.sql("""
                SELECT * FROM payments
                WHERE captured_at::date = :day AND status <> 'CANCELLED'
                ORDER BY merchant_reference""")
                .param("day", day).query(Payment.class).list();
    }

    public List<PspNotification> notifications(String ref) {
        return jdbc.sql("SELECT * FROM psp_notifications WHERE merchant_reference = :ref ORDER BY event_date")
                .param("ref", ref).query(PspNotification.class).list();
    }

    public List<SettlementLine> settlementLines(String ref) {
        return jdbc.sql("SELECT * FROM settlement_lines WHERE merchant_reference = :ref ORDER BY batch_date, id")
                .param("ref", ref).query(SettlementLine.class).list();
    }

    public List<SettlementLine> batch(LocalDate batchDate) {
        return jdbc.sql("SELECT * FROM settlement_lines WHERE batch_date = :d ORDER BY merchant_reference, id")
                .param("d", batchDate).query(SettlementLine.class).list();
    }

    /** Returns true only the first time a notification is seen (PSPs retry webhooks). */
    public boolean saveNotification(String pspRef, String originalRef, String merchantRef, String eventCode,
                                    boolean success, long amountMinor, String currency, String reason,
                                    OffsetDateTime eventDate) {
        return jdbc.sql("""
                INSERT INTO psp_notifications (psp_reference, original_reference, merchant_reference, event_code,
                                               success, amount_minor, currency, reason, event_date)
                VALUES (:psp, :orig, :ref, :code, :success, :amount, :currency, :reason, :date)
                ON CONFLICT (psp_reference, event_code) DO NOTHING""")
                .param("psp", pspRef).param("orig", originalRef).param("ref", merchantRef)
                .param("code", eventCode).param("success", success).param("amount", amountMinor)
                .param("currency", currency).param("reason", reason).param("date", eventDate)
                .update() == 1;
    }

    public void setStatus(String ref, String status) {
        jdbc.sql("UPDATE payments SET status = :status, updated_at = now() WHERE merchant_reference = :ref")
                .param("status", status).param("ref", ref).update();
    }

    public void setAmount(String ref, long amountMinor) {
        jdbc.sql("UPDATE payments SET amount_minor = :amount, updated_at = now() WHERE merchant_reference = :ref")
                .param("amount", amountMinor).param("ref", ref).update();
    }

    /** Opens an exception once per batch, type and order, so running the same batch twice opens nothing new. */
    public Optional<Long> openException(LocalDate batch, String type, String ref, String details) {
        return jdbc.sql("""
                INSERT INTO recon_exceptions (batch_date, exception_type, merchant_reference, details, status)
                VALUES (:batch, :type, :ref, :details, 'OPEN')
                ON CONFLICT (batch_date, exception_type, merchant_reference) DO NOTHING
                RETURNING id""")
                .param("batch", batch).param("type", type).param("ref", ref).param("details", details)
                .query(Long.class).optional();
    }

    public void addFinanceTask(long exceptionId, String type, String ref, String note) {
        jdbc.sql("""
                INSERT INTO finance_tasks (exception_id, task_type, merchant_reference, note)
                VALUES (:exc, :type, :ref, :note)""")
                .param("exc", exceptionId).param("type", type).param("ref", ref).param("note", note).update();
    }

    public List<java.util.Map<String, Object>> financeTasks() {
        return jdbc.sql("SELECT * FROM finance_tasks ORDER BY id").query().listOfRows();
    }

    public LocalDate yesterday() {
        return jdbc.sql("SELECT current_date - 1").query(LocalDate.class).single();
    }
}
