package com.devlog.devlog.auth.repository;

import com.devlog.devlog.auth.entity.PortfolioHistory;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.repository.Repository;

import java.util.Optional;

public interface PortfolioHistoryRepository extends Repository<PortfolioHistory, Long> {
    Optional<PortfolioHistory> findById(Long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<PortfolioHistory> findLockedById(Long id);
}
