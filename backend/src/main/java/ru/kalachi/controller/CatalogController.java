package ru.kalachi.controller;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import ru.kalachi.model.auth.Identity;
import ru.kalachi.model.catalog.CoffeeSize;
import ru.kalachi.model.catalog.dto.MenuInput;
import ru.kalachi.model.catalog.dto.MenuView;
import ru.kalachi.model.catalog.dto.VariantInput;
import ru.kalachi.model.catalog.dto.VariantView;
import ru.kalachi.model.customer.dto.CustomerActiveRequest;
import ru.kalachi.model.customer.dto.CustomerAdminView;
import ru.kalachi.service.CatalogService;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/staff")
public class CatalogController {
    private final CatalogService catalog;

    CatalogController(CatalogService catalog) {
        this.catalog = catalog;
    }

    @GetMapping("/menu")
    List<MenuView> menu(@AuthenticationPrincipal Identity identity) {
        return catalog.staffMenu(identity, false);
    }

    @GetMapping("/admin/menu")
    List<MenuView> all(@AuthenticationPrincipal Identity identity) {
        return catalog.staffMenu(identity, true);
    }

    @PostMapping("/admin/menu")
    MenuView add(@AuthenticationPrincipal Identity identity, @RequestBody MenuInput input) {
        return catalog.addItem(identity, input);
    }

    @PutMapping("/admin/menu/{id}")
    MenuView edit(@AuthenticationPrincipal Identity identity, @PathVariable UUID id, @RequestBody MenuInput input) {
        return catalog.editItem(identity, id, input);
    }

    @PutMapping("/admin/menu/{id}/variants/{size}")
    VariantView putVariant(@AuthenticationPrincipal Identity identity, @PathVariable UUID id,
                           @PathVariable CoffeeSize size, @RequestBody VariantInput input) {
        return catalog.putVariant(identity, id, size, input);
    }

    @GetMapping("/admin/customers")
    List<CustomerAdminView> customers(@AuthenticationPrincipal Identity identity,
                                  @RequestParam(defaultValue = "") String search) {
        return catalog.customers(identity, search);
    }

    @PutMapping("/admin/customers/{id}")
    CustomerAdminView active(@AuthenticationPrincipal Identity identity, @PathVariable UUID id, @RequestBody CustomerActiveRequest input) {
        return catalog.active(identity, id, input.active());
    }
}
