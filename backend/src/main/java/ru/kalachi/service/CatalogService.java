package ru.kalachi.service;

import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import ru.kalachi.model.auth.Identity;
import ru.kalachi.model.catalog.CoffeeSize;
import ru.kalachi.model.catalog.MenuItem;
import ru.kalachi.model.catalog.MenuItemType;
import ru.kalachi.model.catalog.MenuVariant;
import ru.kalachi.model.catalog.dto.MenuInput;
import ru.kalachi.model.catalog.dto.MenuView;
import ru.kalachi.model.catalog.dto.VariantInput;
import ru.kalachi.model.catalog.dto.VariantView;
import ru.kalachi.model.customer.Customer;
import ru.kalachi.model.customer.dto.CustomerAdminView;
import ru.kalachi.model.error.ApiException;
import ru.kalachi.repository.CustomerRepository;
import ru.kalachi.repository.MenuItemRepository;
import ru.kalachi.repository.MenuVariantRepository;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

@Service
public class CatalogService {
    public static final List<CoffeeSize> SIZE_ORDER = List.of(CoffeeSize.SMALL, CoffeeSize.MEDIUM, CoffeeSize.LARGE, CoffeeSize.ADDON);

    private final AccountService access;
    private final CustomerRepository customers;
    private final MenuItemRepository menuItems;
    private final MenuVariantRepository menuVariants;

    CatalogService(AccountService access, CustomerRepository customers, MenuItemRepository menuItems,
                   MenuVariantRepository menuVariants) {
        this.access = access;
        this.customers = customers;
        this.menuItems = menuItems;
        this.menuVariants = menuVariants;
    }

    @Transactional(readOnly = true)
    public List<MenuView> staffMenu(Identity identity, boolean all) {
        access.workplace(identity);
        return menu(all);
    }

    List<MenuView> menu(boolean all) {
        var items = menuItems.findEditableByName();
        var variants = menuVariants.findByCurrentTrue();
        var byItem = new HashMap<UUID, List<MenuVariant>>();
        variants.forEach(variant -> byItem.computeIfAbsent(variant.getMenuItemId(), id -> new ArrayList<>()).add(variant));
        return items.stream()
            .filter(item -> all || item.isAvailable())
            .map(item -> view(item, byItem.getOrDefault(item.getId(), List.of()), all))
            .filter(item -> all || !item.variants().isEmpty())
            .toList();
    }

    @Transactional
    public MenuView addItem(Identity identity, MenuInput input) {
        access.workplace(identity);
        String name = InputValidation.label(input.name(), "Укажите название позиции");
        var item = insertItem(name, parseType(input.type()), input);
        return view(item, List.of(), true);
    }

    @Transactional
    public MenuView editItem(Identity identity, UUID id, MenuInput input) {
        access.workplace(identity);
        var item = editableItem(id);
        if (input.type() != null && parseType(input.type()) != item.getType()) {
            throw ApiException.invalid("Тип существующей позиции зафиксирован");
        }
        String name = InputValidation.label(input.name(), "Укажите название позиции");
        var variants = menuVariants.findByMenuItemIdAndCurrentTrue(id);
        if (item.getName().equals(name) || variants.isEmpty()) {
            updateItem(item, name, input);
            return view(item, variants, true);
        }

        // Existing orders still read the old name through their original variant.
        var replacement = insertItem(name, item.getType(), input);
        item.setAvailable(false);
        var replacements = new ArrayList<MenuVariant>();
        for (var variant : variants) {
            menuVariants.retire(variant.getId());
            replacements.add(insertVariant(replacement.getId(), variant.getSize(), variant.getPrice(), variant.isAvailable()));
        }
        customers.replaceFavorite(id, replacement.getId());
        return view(replacement, replacements, true);
    }

    @Transactional
    public VariantView putVariant(Identity identity, UUID itemId, CoffeeSize size, VariantInput input) {
        access.workplace(identity);
        var item = editableItem(itemId);
        if ((item.getType() == MenuItemType.ADDON) != (size == CoffeeSize.ADDON)) {
            throw ApiException.invalid("Размер не подходит для этой позиции");
        }
        if (input.price() == null) {
            throw ApiException.invalid("Укажите цену");
        }
        var current = menuVariants.findByMenuItemIdAndSizeAndCurrentTrue(itemId, size).orElse(null);
        if (current != null && current.getPrice() == input.price()) {
            current.setAvailable(input.available());
            return variantView(current);
        }
        if (current != null) {
            menuVariants.retire(current.getId());
        }
        return variantView(insertVariant(itemId, size, input.price(), input.available()));
    }

    private MenuItem editableItem(UUID id) {
        return menuItems.findByIdForUpdate(id).filter(item -> menuItems.isEditable(id))
            .orElseThrow(() -> ApiException.missing("Позиция не найдена"));
    }

    private MenuItem insertItem(String name, MenuItemType type, MenuInput input) {
        var item = new MenuItem();
        item.setId(UUID.randomUUID());
        item.setType(type);
        updateItem(item, name, input);
        menuItems.insert(item);
        return item;
    }

    private static void updateItem(MenuItem item, String name, MenuInput input) {
        String description = input.description() == null ? "" : input.description().strip();
        item.setName(name);
        item.setDescription(description);
        item.setAvailable(input.available());
    }

    private static MenuItemType parseType(String type) {
        if ("DRINK".equals(type)) return MenuItemType.DRINK;
        if ("ADDON".equals(type)) return MenuItemType.ADDON;
        throw ApiException.invalid("Выберите тип позиции");
    }

    private MenuVariant insertVariant(UUID itemId, CoffeeSize size, long price, boolean available) {
        var variant = new MenuVariant();
        variant.setId(UUID.randomUUID());
        variant.setMenuItemId(itemId);
        variant.setSize(size);
        variant.setPrice(price);
        variant.setAvailable(available);
        menuVariants.insert(variant);
        return variant;
    }

    @Transactional(readOnly = true)
    public List<CustomerAdminView> customers(Identity identity, String search) {
        access.workplace(identity);
        String value = search.strip().toLowerCase(Locale.ROOT);
        return customers.searchCustomers(value, Pageable.ofSize(100)).stream().map(CatalogService::adminView).toList();
    }

    @Transactional
    public CustomerAdminView active(Identity identity, UUID id, boolean active) {
        access.workplace(identity);
        var customer = customers.findByIdForUpdate(id).orElse(null);
        if (customer == null) {
            throw ApiException.missing("Клиент не найден");
        }
        customer.setActive(active);
        return adminView(customer);
    }

    private static CustomerAdminView adminView(Customer customer) {
        return new CustomerAdminView(customer.getId(), customer.getDisplayName(), customer.getPhone(), customer.isActive(), customer.getLoyaltyTier());
    }

    private static MenuView view(MenuItem item, List<MenuVariant> variants, boolean all) {
        return new MenuView(item.getId(), item.getName(), item.getDescription(), item.getType().name(), item.isAvailable(), variants.stream()
            .filter(v -> all || v.isAvailable())
            .sorted(Comparator.comparingInt(v -> SIZE_ORDER.indexOf(v.getSize())))
            .map(CatalogService::variantView).toList());
    }

    private static VariantView variantView(MenuVariant variant) {
        return new VariantView(variant.getId(), variant.getSize().name(), variant.getPrice(), variant.isAvailable());
    }
}
