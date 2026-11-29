package ru.kalachi.service;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import ru.kalachi.model.auth.Identity;
import ru.kalachi.model.catalog.CoffeeSize;
import ru.kalachi.model.catalog.MenuItemType;
import ru.kalachi.model.catalog.VariantDetails;
import ru.kalachi.model.customer.Customer;
import ru.kalachi.model.error.ApiException;
import ru.kalachi.model.loyalty.BonusReason;
import ru.kalachi.model.loyalty.Tier;
import ru.kalachi.model.order.CafeOrder;
import ru.kalachi.model.order.OrderItem;
import ru.kalachi.model.order.OrderStatus;
import ru.kalachi.model.order.dto.Basket;
import ru.kalachi.model.order.dto.CheckoutRequest;
import ru.kalachi.model.order.dto.CloseOrderRequest;
import ru.kalachi.model.order.dto.GuestView;
import ru.kalachi.model.order.dto.OrderQuote;
import ru.kalachi.model.order.dto.OrderReference;
import ru.kalachi.model.order.dto.OrderView;
import ru.kalachi.model.order.dto.PurchaseItem;
import ru.kalachi.model.order.dto.RewardSelection;
import ru.kalachi.model.staff.dto.WorkplaceView;
import ru.kalachi.repository.CustomerRepository;
import ru.kalachi.repository.MenuItemRepository;
import ru.kalachi.repository.MenuVariantRepository;
import ru.kalachi.repository.OrderItemRepository;
import ru.kalachi.repository.OrderRepository;

import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import java.util.stream.Collectors;

@Service
public class OrderService {
    private final AccountService access;
    private final CustomerRepository customers;
    private final OrderRepository orders;
    private final OrderItemRepository orderItems;
    private final MenuItemRepository menuItems;
    private final MenuVariantRepository menuVariants;
    private final LoyaltyService loyalty;
    private final Clock clock;

    OrderService(AccountService access, CustomerRepository customers, OrderRepository orders,
                 OrderItemRepository orderItems, MenuItemRepository menuItems,
                 MenuVariantRepository menuVariants, LoyaltyService loyalty,
                 Clock clock) {
        this.access = access;
        this.customers = customers;
        this.orders = orders;
        this.orderItems = orderItems;
        this.menuItems = menuItems;
        this.menuVariants = menuVariants;
        this.loyalty = loyalty;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public WorkplaceView workplace(Identity identity) {
        var store = access.workplace(identity);
        String login = "ADMIN".equals(identity.role()) ? "admin" : "barista";
        return new WorkplaceView(store.getId(), store.getAddress(), login, identity.role());
    }

    @Transactional(readOnly = true)
    public GuestView lookupGuest(Identity identity, String phone) {
        access.workplace(identity);
        var customer = customers.findByPhoneAndActiveTrue(InputValidation.phone(phone))
            .orElseThrow(() -> ApiException.missing("Карта гостя не найдена"));
        UUID customerId = customer.getId();
        return new GuestView(customerId, customer.getDisplayName(), customer.getPhone(), loyalty.balance(customerId),
            loyalty.tier(customerId, clock.instant()), customer.getFavoriteId(), loyalty.progress(customerId).rewardAvailable());
    }

    @Transactional(readOnly = true)
    public RewardSelection reward(Identity identity, UUID customerId) {
        access.workplace(identity);
        if (customerId == null) {
            throw ApiException.invalid("Укажите гостя");
        }
        access.customer(customerId, false);
        if (!loyalty.progress(customerId).rewardAvailable()) {
            throw ApiException.conflict("Бесплатный напиток пока недоступен");
        }
        var choices = menuVariants.availableRewardVariants(MenuItemType.DRINK, CoffeeSize.SMALL);
        if (choices.isEmpty()) {
            throw ApiException.conflict("В меню пока нет доступных напитков для награды");
        }
        UUID variantId = choices.get(ThreadLocalRandom.current().nextInt(choices.size()));
        var variant = menuVariants.findById(variantId).orElseThrow();
        var drink = menuItems.findById(variant.getMenuItemId()).orElseThrow();
        return new RewardSelection(variantId, drink.getName());
    }

    @Transactional(readOnly = true)
    public OrderQuote quote(Identity identity, Basket basket) {
        access.workplace(identity);
        if (basket != null && basket.customerId() != null) access.customer(basket.customerId(), false);
        return calculate(basket, clock.instant());
    }

    @Transactional
    public OrderView checkout(Identity identity, UUID orderId, CheckoutRequest input) {
        UUID storeId = access.workplace(identity).getId();
        Basket basket = input.basket();
        UUID customerId = basket == null ? null : basket.customerId();
        if (customerId != null) access.customer(customerId, true);
        Instant now = clock.instant().truncatedTo(ChronoUnit.MICROS);
        var quote = calculate(basket, now);
        if (quote.items().isEmpty()) {
            throw ApiException.invalid("Добавьте позиции в заказ");
        }
        if (input.expectedTotal() == null || input.expectedTotal() != quote.total()
            || input.basket().points() != quote.points()) {
            throw ApiException.conflict("Итог изменился. Пересчитайте заказ");
        }
        var order = new CafeOrder();
        order.setId(orderId);
        order.setCustomerId(customerId);
        order.setStoreId(storeId);
        order.setStatus(OrderStatus.CREATED);
        order.setCreatedAt(now);
        order.setTotalAmount(quote.total());
        orders.insert(order);
        for (var line : quote.items()) {
            var item = new OrderItem();
            item.setId(UUID.randomUUID());
            item.setOrderId(order.getId());
            item.setMenuVariantId(line.variantId());
            item.setQuantity(line.quantity());
            item.setReward(line.reward());
            orderItems.insert(item);
        }
        if (quote.points() > 0) {
            loyalty.record(order, order.getCustomerId(), -quote.points(), BonusReason.REDEMPTION, now);
        }
        return view(order, quote.items());
    }

    @Transactional
    public OrderView close(Identity identity, UUID id, CloseOrderRequest input) {
        UUID storeId = access.workplace(identity).getId();
        if (input.status() != OrderStatus.ISSUED && input.status() != OrderStatus.CANCELLED) {
            throw ApiException.invalid("Выберите выдачу или отмену заказа");
        }
        var order = orders.findByIdForUpdate(id).orElse(null);
        if (order == null || !storeId.equals(order.getStoreId())) {
            throw ApiException.missing("Заказ не найден");
        }
        if (order.getStatus() == input.status()) {
            return view(order, items(List.of(order.getId())).get(order.getId()));
        }
        if (order.getStatus() != OrderStatus.CREATED) {
            throw ApiException.conflict("Заказ уже закрыт. Обновите очередь");
        }
        var customer = order.getCustomerId() == null ? null
            : customers.findByIdForUpdate(order.getCustomerId()).orElse(null);
        Instant now = clock.instant().truncatedTo(ChronoUnit.MICROS);
        Tier previousTier = customer == null || input.status() != OrderStatus.ISSUED ? null : loyalty.tier(customer.getId(), now);

        order.setStatus(input.status());
        order.setClosedAt(now);
        if (customer != null && order.getStatus() == OrderStatus.ISSUED) {
            loyalty.issue(order, customer, previousTier, now);
        }
        if (customer != null && order.getStatus() == OrderStatus.CANCELLED) {
            loyalty.refund(order, now);
        }
        return view(order, items(List.of(order.getId())).get(order.getId()));
    }

    @Transactional(readOnly = true)
    public OrderView order(Identity identity, UUID id) {
        UUID storeId = access.workplace(identity).getId();
        var order = orders.findById(id).filter(candidate -> storeId.equals(candidate.getStoreId()))
            .orElseThrow(() -> ApiException.missing("Заказ не найден"));
        return view(order, items(List.of(id)).get(id));
    }

    @Transactional(readOnly = true)
    public List<OrderReference> references(Identity identity) {
        return orders.references(access.workplace(identity).getId());
    }

    @Transactional(readOnly = true)
    public List<OrderView> queue(Identity identity) {
        UUID storeId = access.workplace(identity).getId();
        var open = orders.findByStoreIdAndStatusOrderByCreatedAtAscIdAsc(storeId, OrderStatus.CREATED);
        var closed = orders.findTop50ByStoreIdAndStatusNotOrderByClosedAtDescIdAsc(storeId, OrderStatus.CREATED);
        var all = new ArrayList<>(open);
        all.addAll(closed);
        var lines = items(all.stream().map(CafeOrder::getId).toList());
        var customerIds = all.stream().map(CafeOrder::getCustomerId).filter(Objects::nonNull).distinct().toList();
        var customerNames = new HashMap<UUID, String>();
        customers.findAllById(customerIds).forEach(customer -> customerNames.put(customer.getId(), customer.getDisplayName()));
        return all.stream().map(order -> view(order, lines.get(order.getId()), customerNames.get(order.getCustomerId()))).toList();
    }

    private OrderQuote calculate(Basket basket, Instant now) {
        if (basket == null || basket.lines() == null || basket.lines().size() > 50 || basket.points() < 0) {
            throw ApiException.invalid("Проверьте позиции и баллы");
        }
        UUID customerId = basket.customerId();
        UUID favoriteId = basket.favoriteId();
        UUID rewardId = basket.rewardVariantId();
        if (customerId == null && (basket.points() > 0 || favoriteId != null || rewardId != null)) {
            throw ApiException.forbidden("Привяжите аккаунт гостя по телефону");
        }
        var ids = new LinkedHashSet<UUID>();
        for (var line : basket.lines()) {
            if (line == null || line.variantId() == null || line.quantity() < 1 || line.quantity() > 99
                || line.unitPrice() == null || !ids.add(line.variantId())) {
                throw ApiException.invalid("Проверьте количество и состав заказа");
            }
        }
        if (rewardId != null) {
            if (!loyalty.progress(customerId).rewardAvailable()) {
                throw ApiException.conflict("Бесплатный напиток недоступен");
            }
            ids.add(rewardId);
        }
        Map<UUID, VariantDetails> variants = new HashMap<>();
        if (!ids.isEmpty()) {
            menuVariants.availableVariants(ids).forEach(details -> variants.put(details.variant().getId(), details));
        }

        List<PurchaseItem> items = new ArrayList<>();
        long subtotal = 0;
        long discount = 0;
        for (var line : basket.lines()) {
            var details = variants.get(line.variantId());
            if (details == null || details.variant().getPrice() != line.unitPrice()) {
                throw ApiException.conflict("Меню изменилось. Обновите позиции заказа");
            }
            try {
                long lineTotal = Math.multiplyExact(details.variant().getPrice(), line.quantity());
                subtotal = Math.addExact(subtotal, lineTotal);
                if (lineTotal > 0 && details.item().getType() == MenuItemType.DRINK && details.item().getId().equals(favoriteId)) {
                    long lineDiscount = lineTotal / 10 + (lineTotal % 10 >= 5 ? 1 : 0);
                    discount = Math.addExact(discount, lineDiscount);
                }
            } catch (ArithmeticException exception) {
                throw ApiException.invalid("Сумма заказа выходит за допустимый диапазон");
            }
            items.add(new PurchaseItem(details.variant().getId(), details.item().getName(), details.variant().getSize().name(),
                line.quantity(), details.variant().getPrice(), false));
        }
        if (rewardId != null) {
            var details = variants.get(rewardId);
            if (details == null) {
                throw ApiException.conflict("Напиток для награды снят с продажи. Удалите его и добавьте награду заново");
            }
            if (details.item().getType() != MenuItemType.DRINK || details.variant().getSize() != CoffeeSize.SMALL) {
                throw ApiException.invalid("Наградой может быть только напиток малого размера");
            }
            items.add(new PurchaseItem(details.variant().getId(), details.item().getName(), details.variant().getSize().name(), 1, 0, true));
        }
        if (subtotal < discount) {
            throw ApiException.invalid("Итоговая сумма заказа должна быть неотрицательной");
        }
        long discountedTotal = subtotal - discount;
        long maxPoints = customerId == null ? 0
            : Math.min(Math.max(0, loyalty.balance(customerId)), discountedTotal / 100);
        int applied = (int) Math.min(maxPoints, basket.points());
        long total = discountedTotal - applied * 100L;
        Tier tier = customerId == null ? null : loyalty.tier(customerId, now);
        return new OrderQuote(items, subtotal, discount, applied, total,
            tier == null ? 0 : LoyaltyService.points(total, tier.getPercent()), maxPoints);
    }

    private Map<UUID, List<PurchaseItem>> items(List<UUID> orderIds) {
        if (orderIds.isEmpty()) {
            return Map.of();
        }
        return orderItems.findForOrders(orderIds).stream().collect(Collectors.groupingBy(details -> details.item().getOrderId(),
                Collectors.mapping(details -> new PurchaseItem(details.item().getMenuVariantId(), details.name(), details.size().name(),
                    details.item().getQuantity(), details.item().isReward() ? 0 : details.catalogPrice(), details.item().isReward()),
                    Collectors.toList())));
    }

    private OrderView view(CafeOrder order, List<PurchaseItem> items) {
        String customerName = order.getCustomerId() == null ? null
            : customers.findById(order.getCustomerId()).map(Customer::getDisplayName).orElse(null);
        return view(order, items, customerName);
    }

    private static OrderView view(CafeOrder order, List<PurchaseItem> items, String customerName) {
        return new OrderView(order.getId(), order.getStoreId(), order.getCustomerId(), customerName,
            order.getStatus(), order.getCreatedAt(), order.getClosedAt(), items == null ? List.of() : items, order.getTotalAmount());
    }
}
