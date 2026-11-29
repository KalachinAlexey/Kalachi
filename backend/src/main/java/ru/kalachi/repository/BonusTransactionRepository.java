package ru.kalachi.repository;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.CrudRepository;
import org.springframework.data.repository.query.Param;

import ru.kalachi.model.loyalty.BonusTransaction;
import ru.kalachi.model.loyalty.BonusReason;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface BonusTransactionRepository extends CrudRepository<BonusTransaction, UUID>, InsertRepository<BonusTransaction> {
    @Query("select coalesce(sum(pointsDelta), 0) from BonusTransaction where customerId = :customer")
    long balance(@Param("customer") UUID customer);

    List<BonusTransaction> findByCustomerIdOrderByCreatedAtDescIdDesc(UUID customerId, Pageable page);

    Optional<BonusTransaction> findByOrderIdAndCustomerIdAndReason(UUID orderId, UUID customerId, BonusReason reason);
}
