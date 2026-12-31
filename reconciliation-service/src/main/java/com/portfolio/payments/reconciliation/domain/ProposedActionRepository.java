package com.portfolio.payments.reconciliation.domain;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ProposedActionRepository extends JpaRepository<ProposedAction, Long> {

    Optional<ProposedAction> findFirstByExceptionIdAndStatusOrderByIdDesc(Long exceptionId, String status);

    List<ProposedAction> findByExceptionIdOrderByIdDesc(Long exceptionId);

    default Optional<ProposedAction> pendingFor(Long exceptionId) {
        return findFirstByExceptionIdAndStatusOrderByIdDesc(exceptionId, "PENDING_APPROVAL");
    }
}
