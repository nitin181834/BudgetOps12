package com.fico.aws.optimizer.repository;

import com.fico.aws.optimizer.model.OptimizationHistory;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

/**
 * Repository for Optimization History
 */
@Repository
public interface OptimizationHistoryRepository extends JpaRepository<OptimizationHistory, Long> {

    Optional<OptimizationHistory> findByExecutionId(String executionId);

    List<OptimizationHistory> findByResourceId(String resourceId);

    List<OptimizationHistory> findByStatusOrderByCreatedAtDesc(String status);

    List<OptimizationHistory> findBySuccessTrueOrderByCreatedAtDesc();

    List<OptimizationHistory> findByIsDryRunFalseAndSuccessTrueOrderByCreatedAtDesc();

    @Query("SELECT SUM(o.monthlySavings) FROM OptimizationHistory o WHERE o.success = true AND o.isDryRun = false")
    Double calculateTotalMonthlySavings();

    @Query("SELECT SUM(o.annualSavings) FROM OptimizationHistory o WHERE o.success = true AND o.isDryRun = false")
    Double calculateTotalAnnualSavings();

    @Query("SELECT o FROM OptimizationHistory o WHERE o.createdAt >= :startDate ORDER BY o.createdAt DESC")
    List<OptimizationHistory> findRecentHistory(LocalDateTime startDate);

    Long countBySuccessTrue();

    Long countBySuccessFalse();
}
