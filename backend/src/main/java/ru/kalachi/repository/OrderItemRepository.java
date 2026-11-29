package ru.kalachi.repository;

import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.CrudRepository;
import org.springframework.data.repository.query.Param;

import ru.kalachi.model.order.OrderItem;
import ru.kalachi.model.order.OrderItemDetails;

import java.util.List;
import java.util.UUID;

public interface OrderItemRepository extends CrudRepository<OrderItem, UUID>, InsertRepository<OrderItem> {
    @Query("""
        select new ru.kalachi.model.order.OrderItemDetails(i, m.name, v.size, v.price)
        from OrderItem i, MenuVariant v, MenuItem m
        where i.menuVariantId = v.id and v.menuItemId = m.id and i.orderId in :ids
        order by i.reward, m.name, v.size, i.id
        """)
    List<OrderItemDetails> findForOrders(@Param("ids") List<UUID> ids);
}
