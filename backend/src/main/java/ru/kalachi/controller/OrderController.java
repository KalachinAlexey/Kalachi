package ru.kalachi.controller;

import org.hibernate.exception.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import ru.kalachi.model.auth.Identity;
import ru.kalachi.model.error.ApiException;
import ru.kalachi.model.order.dto.Basket;
import ru.kalachi.model.order.dto.CheckoutRequest;
import ru.kalachi.model.order.dto.CloseOrderRequest;
import ru.kalachi.model.order.dto.CustomerLookupRequest;
import ru.kalachi.model.order.dto.GuestView;
import ru.kalachi.model.order.dto.OrderQuote;
import ru.kalachi.model.order.dto.OrderReference;
import ru.kalachi.model.order.dto.OrderView;
import ru.kalachi.model.order.dto.RewardRequest;
import ru.kalachi.model.order.dto.RewardSelection;
import ru.kalachi.model.staff.dto.WorkplaceView;
import ru.kalachi.service.OrderService;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/staff")
public class OrderController {
    private final OrderService orders;
    OrderController(OrderService orders) {
        this.orders = orders;
    }

    @GetMapping("/workplace")
    WorkplaceView workplace(@AuthenticationPrincipal Identity identity) {
        return orders.workplace(identity);
    }

    @PostMapping("/guests/phone")
    GuestView phone(@AuthenticationPrincipal Identity identity, @RequestBody CustomerLookupRequest input) {
        return orders.lookupGuest(identity, input.value());
    }

    @PostMapping("/rewards")
    RewardSelection reward(@AuthenticationPrincipal Identity identity, @RequestBody RewardRequest input) {
        return orders.reward(identity, input.customerId());
    }

    @PostMapping("/orders/quote")
    OrderQuote quote(@AuthenticationPrincipal Identity identity, @RequestBody Basket basket) {
        return orders.quote(identity, basket);
    }

    @PostMapping("/orders/{id}/checkout")
    OrderView checkout(@AuthenticationPrincipal Identity identity, @PathVariable UUID id, @RequestBody CheckoutRequest input) {
        try {
            return orders.checkout(identity, id, input);
        } catch (DataIntegrityViolationException exception) {
            for (Throwable cause = exception.getCause(); cause != null; cause = cause.getCause()) {
                if (cause instanceof ConstraintViolationException violation
                    && "orders_pkey".equals(violation.getConstraintName())) {
                    throw ApiException.conflict("Заказ уже оформлен. Проверьте очередь");
                }
            }
            throw exception;
        }
    }

    @GetMapping("/orders")
    List<OrderView> queue(@AuthenticationPrincipal Identity identity) {
        return orders.queue(identity);
    }

    @GetMapping("/orders/index")
    List<OrderReference> references(@AuthenticationPrincipal Identity identity) {
        return orders.references(identity);
    }

    @GetMapping("/orders/{id}")
    OrderView order(@AuthenticationPrincipal Identity identity, @PathVariable UUID id) {
        return orders.order(identity, id);
    }

    @PostMapping("/orders/{id}/close")
    OrderView close(@AuthenticationPrincipal Identity identity, @PathVariable UUID id, @RequestBody CloseOrderRequest input) {
        return orders.close(identity, id, input);
    }
}
