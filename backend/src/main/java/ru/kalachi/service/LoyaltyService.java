package ru.kalachi.service;

import org.springframework.stereotype.Service;

import ru.kalachi.model.customer.Customer;
import ru.kalachi.model.catalog.CoffeeSize;
import ru.kalachi.model.error.ApiException;
import ru.kalachi.model.loyalty.BonusReason;
import ru.kalachi.model.loyalty.BonusTransaction;
import ru.kalachi.model.loyalty.Tier;
import ru.kalachi.model.order.CafeOrder;
import ru.kalachi.model.order.OrderStatus;
import ru.kalachi.repository.BonusTransactionRepository;
import ru.kalachi.repository.OrderRepository;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Service
class LoyaltyService {

    private final BonusTransactionRepository bonusTransactions;
    private final OrderRepository orders;

    LoyaltyService(BonusTransactionRepository bonusTransactions, OrderRepository orders) {
        this.bonusTransactions = bonusTransactions;
        this.orders = orders;
    }

    long balance(UUID customer) {
        return bonusTransactions.balance(customer);
    }

    RewardProgress progress(UUID customer) {
        return new RewardProgress(orders.qualifyingDrinks(customer, OrderStatus.ISSUED, List.of(CoffeeSize.MEDIUM, CoffeeSize.LARGE)),
            orders.usedRewards(customer, OrderStatus.CANCELLED));
    }

    Tier tier(UUID customer, Instant now) {
        var totals = orders.totals(customer, OrderStatus.ISSUED);
        long paid = totals.paid();
        Tier tier = paid >= 1_000_000 ? Tier.GOLD : paid >= 500_000 ? Tier.SILVER : Tier.BRONZE;
        Instant last = totals.lastPurchase();
        if (last != null && !now.isBefore(last.plus(Duration.ofDays(14)))) {
            return switch (tier) {
                case GOLD -> Tier.SILVER;
                case SILVER, BRONZE -> Tier.BRONZE;
            };
        }
        return tier;
    }

    void issue(CafeOrder order, Customer customer, Tier previousTier, Instant now) {
        int earned = points(order.getTotalAmount(), previousTier.getPercent());
        record(order, customer.getId(), earned, BonusReason.ORDER, now);
        customer.setLoyaltyTier(tier(customer.getId(), now));
    }

    void refund(CafeOrder order, Instant now) {
        bonusTransactions.findByOrderIdAndCustomerIdAndReason(order.getId(), order.getCustomerId(), BonusReason.REDEMPTION)
            .ifPresent(debit -> record(order, order.getCustomerId(), -debit.getPointsDelta(), BonusReason.CANCELLATION_REFUND, now));
    }

    void record(CafeOrder order, UUID customer, int amount, BonusReason reason, Instant now) {
        if (amount == 0) {
            return;
        }
        BonusTransaction entry = new BonusTransaction();
        entry.setId(UUID.randomUUID());
        entry.setCustomerId(customer);
        entry.setOrderId(order.getId());
        entry.setPointsDelta(amount);
        entry.setReason(reason);
        entry.setCreatedAt(now);
        bonusTransactions.insert(entry);
    }

    static int points(long cents, int percent) {
        long points = cents / 10_000 * percent + cents % 10_000 * percent / 10_000;
        if (points > Integer.MAX_VALUE) {
            throw ApiException.invalid("Сумма начисления баллов выходит за допустимый диапазон");
        }
        return (int) points;
    }
}
