package ru.kalachi.service;

import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import ru.kalachi.model.auth.Identity;
import ru.kalachi.model.catalog.MenuItemType;
import ru.kalachi.model.catalog.dto.MenuView;
import ru.kalachi.model.customer.Customer;
import ru.kalachi.model.customer.dto.FavoriteRequest;
import ru.kalachi.model.error.ApiException;
import ru.kalachi.model.loyalty.dto.BonusOperationView;
import ru.kalachi.model.loyalty.dto.LoyaltyCardView;
import ru.kalachi.repository.BonusTransactionRepository;
import ru.kalachi.repository.MenuItemRepository;

import java.time.Clock;
import java.util.List;

@Service
public class CustomerService {
    private final AccountService access;
    private final MenuItemRepository menuItems;
    private final BonusTransactionRepository bonusTransactions;
    private final LoyaltyService loyalty;
    private final Clock clock;
    private final CatalogService catalog;

    CustomerService(AccountService access, MenuItemRepository menuItems,
                    BonusTransactionRepository bonusTransactions,
                    LoyaltyService loyalty, Clock clock, CatalogService catalog) {
        this.access = access;
        this.menuItems = menuItems;
        this.bonusTransactions = bonusTransactions;
        this.loyalty = loyalty;
        this.clock = clock;
        this.catalog = catalog;
    }

    @Transactional(readOnly = true)
    public LoyaltyCardView card(Identity identity) {
        return card(access.customer(identity.id(), false));
    }

    @Transactional(readOnly = true)
    public List<BonusOperationView> history(Identity identity, int page) {
        access.customer(identity.id(), false);
        if (page < 0 || page > 10000) {
            throw ApiException.invalid("Недопустимая страница истории");
        }
        return bonusTransactions.findByCustomerIdOrderByCreatedAtDescIdDesc(identity.id(), PageRequest.of(page, 30)).stream()
            .map(entry -> new BonusOperationView(entry.getCreatedAt(), entry.getPointsDelta(), entry.getReason(), entry.getOrderId()))
            .toList();
    }

    @Transactional(readOnly = true)
    public List<MenuView> menu(Identity identity) {
        access.customer(identity.id(), false);
        return catalog.menu(false).stream().filter(i -> i.type().equals("DRINK")).toList();
    }

    @Transactional
    public LoyaltyCardView favorite(Identity identity, FavoriteRequest input) {
        var customer = access.customer(identity.id(), true);
        var drink = input.id() == null ? null : menuItems.findById(input.id()).orElse(null);
        if (drink == null || !drink.isAvailable() || drink.getType() != MenuItemType.DRINK ||
            catalog.menu(false).stream().noneMatch(item -> item.id().equals(input.id()))) {
            throw ApiException.invalid("Выберите напиток из доступного меню");
        }
        customer.setFavoriteId(drink.getId());
        return card(customer);
    }

    private LoyaltyCardView card(Customer customer) {
        var tier = loyalty.tier(customer.getId(), clock.instant());
        var favorite = customer.getFavoriteId() == null ? null : menuItems.findById(customer.getFavoriteId()).orElse(null);
        var progress = loyalty.progress(customer.getId());
        return new LoyaltyCardView(customer.getDisplayName(), loyalty.balance(customer.getId()), tier, tier.getPercent(),
            customer.getFavoriteId(), favorite == null ? null : favorite.getName(),
            progress.availableDrinks(), progress.rewardAvailable());
    }
}
