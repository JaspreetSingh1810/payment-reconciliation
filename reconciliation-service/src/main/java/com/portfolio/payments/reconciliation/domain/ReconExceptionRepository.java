package com.portfolio.payments.reconciliation.domain;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ReconExceptionRepository extends JpaRepository<ReconException, Long> {

    List<ReconException> findAllByOrderByIdAsc();
}
