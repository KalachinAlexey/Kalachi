package ru.kalachi.repository;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.CrudRepository;
import org.springframework.data.repository.query.Param;

import ru.kalachi.model.loyalty.LoyaltyTotals;
import ru.kalachi.model.catalog.CoffeeSize;
import ru.kalachi.model.order.CafeOrder;
import ru.kalachi.model.order.OrderStatus;
import ru.kalachi.model.order.dto.OrderReference;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface OrderRepository extends CrudRepository<CafeOrder, UUID>, InsertRepository<CafeOrder> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select o from CafeOrder o where o.id = :id")
    Optional<CafeOrder> findByIdForUpdate(@Param("id") UUID id);

    List<CafeOrder> findByStoreIdAndStatusOrderByCreatedAtAscIdAsc(UUID storeId, OrderStatus status);

    List<CafeOrder> findTop50ByStoreIdAndStatusNotOrderByClosedAtDescIdAsc(UUID storeId, OrderStatus status);

    @Query("select new ru.kalachi.model.order.dto.OrderReference(o.id, o.createdAt) from CafeOrder o where o.storeId = :storeId")
    List<OrderReference> references(@Param("storeId") UUID storeId);

    @Query("""
        select coalesce(sum(i.quantity), 0)
        from CafeOrder o, OrderItem i, MenuVariant v
        where o.id = i.orderId and v.id = i.menuVariantId and o.customerId = :customer and o.status = :status
          and i.reward = false and v.price > 0 and v.size in :sizes
        """)
    long qualifyingDrinks(@Param("customer") UUID customer, @Param("status") OrderStatus status,
                          @Param("sizes") List<CoffeeSize> sizes);

    @Query("""
        select count(o) from CafeOrder o where o.customerId = :customer and o.status <> :cancelled
        and exists (select 1 from OrderItem i where i.orderId = o.id and i.reward = true)
        """)
    long usedRewards(@Param("customer") UUID customer, @Param("cancelled") OrderStatus cancelled);

    @Query("""
        select new ru.kalachi.model.loyalty.LoyaltyTotals(coalesce(sum(totalAmount), 0), max(closedAt))
        from CafeOrder where customerId = :customer and status = :status
        """)
    LoyaltyTotals totals(@Param("customer") UUID customer, @Param("status") OrderStatus status);

}
