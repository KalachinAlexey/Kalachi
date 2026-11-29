package ru.kalachi.controller;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import ru.kalachi.model.auth.Identity;
import ru.kalachi.model.catalog.dto.MenuView;
import ru.kalachi.model.customer.dto.FavoriteRequest;
import ru.kalachi.model.loyalty.dto.BonusOperationView;
import ru.kalachi.model.loyalty.dto.LoyaltyCardView;
import ru.kalachi.service.CustomerService;

import java.util.List;

@RestController
@RequestMapping("/api/customer")
public class CustomerController {
    private final CustomerService customers;

    CustomerController(CustomerService customers) {
        this.customers = customers;
    }

    @GetMapping("/card")
    LoyaltyCardView card(@AuthenticationPrincipal Identity identity) {
        return customers.card(identity);
    }

    @GetMapping("/history")
    List<BonusOperationView> history(@AuthenticationPrincipal Identity identity, @RequestParam(defaultValue = "0") int page) {
        return customers.history(identity, page);
    }

    @GetMapping("/menu")
    List<MenuView> menu(@AuthenticationPrincipal Identity identity) {
        return customers.menu(identity);
    }

    @PutMapping("/favorite")
    LoyaltyCardView favorite(@AuthenticationPrincipal Identity identity, @RequestBody FavoriteRequest input) {
        return customers.favorite(identity, input);
    }
}
