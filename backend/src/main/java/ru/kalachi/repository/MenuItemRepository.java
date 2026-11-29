package ru.kalachi.repository;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.CrudRepository;
import org.springframework.data.repository.query.Param;

import ru.kalachi.model.catalog.MenuItem;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface MenuItemRepository extends CrudRepository<MenuItem, UUID>, InsertRepository<MenuItem> {
    // New positions have no variants. Replaced positions keep only historical variants.
    String EDITABLE = """
        (not exists (select v.id from MenuVariant v where v.menuItemId = item.id)
         or exists (select v.id from MenuVariant v where v.menuItemId = item.id and v.current = true))
        """;

    @Query("select item from MenuItem item where " + EDITABLE + "order by item.name, item.id")
    List<MenuItem> findEditableByName();

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select item from MenuItem item where item.id = :id")
    Optional<MenuItem> findByIdForUpdate(@Param("id") UUID id);

    @Query("select count(item) > 0 from MenuItem item where item.id = :id and " + EDITABLE)
    boolean isEditable(@Param("id") UUID id);
}
