package ru.kalachi.repository;

import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.repository.CrudRepository;
import org.springframework.data.repository.query.Param;

import ru.kalachi.model.catalog.MenuVariant;
import ru.kalachi.model.catalog.MenuItemType;
import ru.kalachi.model.catalog.CoffeeSize;
import ru.kalachi.model.catalog.VariantDetails;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface MenuVariantRepository extends CrudRepository<MenuVariant, UUID>, InsertRepository<MenuVariant> {
    List<MenuVariant> findByMenuItemIdAndCurrentTrue(UUID menuItemId);

    List<MenuVariant> findByCurrentTrue();

    Optional<MenuVariant> findByMenuItemIdAndSizeAndCurrentTrue(UUID menuItemId, CoffeeSize size);

    @Modifying
    @Query("update MenuVariant set current = false, available = false where id = :id")
    void retire(@Param("id") UUID id);

    @Query("""
        select v.id from MenuVariant v, MenuItem i
        where i.id = v.menuItemId and i.type = :type and i.available = true
          and v.available = true and v.size = :size order by v.id
        """)
    List<UUID> availableRewardVariants(@Param("type") MenuItemType type, @Param("size") CoffeeSize size);

    @Query("""
        select new ru.kalachi.model.catalog.VariantDetails(v, i)
        from MenuVariant v, MenuItem i where i.id = v.menuItemId and v.id in :ids
          and v.available = true and i.available = true
        """)
    List<VariantDetails> availableVariants(@Param("ids") Collection<UUID> ids);
}
