package ru.kalachi.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import ru.kalachi.model.catalog.CoffeeSize;
import ru.kalachi.model.catalog.MenuItem;
import ru.kalachi.model.catalog.MenuItemType;
import ru.kalachi.model.catalog.MenuVariant;
import ru.kalachi.repository.MenuItemRepository;
import ru.kalachi.repository.MenuVariantRepository;
import ru.kalachi.repository.StoreRepository;
import ru.kalachi.service.CatalogService;

import java.util.List;
import java.util.UUID;

@Component
class Bootstrap implements ApplicationRunner {
    private final UUID storeId;
    private final StoreRepository stores;
    private final MenuItemRepository menuItems;
    private final MenuVariantRepository menuVariants;

    Bootstrap(StoreRepository stores, MenuItemRepository menuItems, MenuVariantRepository menuVariants,
              @Value("${kalachi.store-id}") UUID storeId) {
        this.stores = stores;
        this.menuItems = menuItems;
        this.menuVariants = menuVariants;
        this.storeId = storeId;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        stores.insertIfMissing(storeId, "Кофейня «Калачи»");
        stores.findByIdForUpdate(storeId).orElseThrow();
        if (menuItems.count() == 0) {
            menu("Капучино", "Молочный кофе с плотной пенкой", List.of(220, 280, 340));
            menu("Латте", "Мягкий кофе с молоком", List.of(240, 300, 360));
            menu("Флэт уайт", "Двойной эспрессо и молоко", List.of(250, 310, 370));
            menu("Американо", "Эспрессо и горячая вода", List.of(160, 210, 250));
            menu("Ванильный сироп", "Сладкая добавка к кофе", List.of(40));
            menu("Овсяное молоко", "Растительная добавка", List.of(60));
        }
    }

    private void menu(String name, String description, List<Integer> prices) {
        boolean drink = prices.size() == 3;
        var item = new MenuItem();
        item.setId(UUID.randomUUID());
        item.setName(name);
        item.setDescription(description);
        item.setType(drink ? MenuItemType.DRINK : MenuItemType.ADDON);
        item.setAvailable(true);
        menuItems.insert(item);
        for (int index = 0; index < prices.size(); index++) {
            var variant = new MenuVariant();
            variant.setId(UUID.randomUUID());
            variant.setMenuItemId(item.getId());
            variant.setSize(drink ? CatalogService.SIZE_ORDER.get(index) : CoffeeSize.ADDON);
            variant.setPrice(prices.get(index) * 100L);
            variant.setAvailable(true);
            menuVariants.insert(variant);
        }
    }
}
