package ru.kalachi.service;

import org.springframework.stereotype.Service;

import ru.kalachi.model.auth.Identity;
import ru.kalachi.model.customer.Customer;
import ru.kalachi.model.error.ApiException;
import ru.kalachi.model.store.Store;
import ru.kalachi.repository.CustomerRepository;
import ru.kalachi.repository.StoreRepository;

import java.util.UUID;

@Service
class AccountService {
    private final CustomerRepository customers;
    private final StoreRepository stores;

    AccountService(CustomerRepository customers, StoreRepository stores) {
        this.customers = customers;
        this.stores = stores;
    }

    Customer customer(UUID id, boolean forUpdate) {
        var customer = (forUpdate ? customers.findByIdForUpdate(id) : customers.findById(id)).orElse(null);
        if (customer == null || !customer.isActive()) {
            throw ApiException.forbidden("Аккаунт недоступен");
        }
        return customer;
    }

    Store workplace(Identity identity) {
        if (identity.storeId() == null || !("BARISTA".equals(identity.role()) || "ADMIN".equals(identity.role()))) {
            throw ApiException.forbidden("Рабочее место недоступно");
        }
        var store = stores.findById(identity.storeId()).orElse(null);
        if (store == null) {
            throw ApiException.forbidden("Рабочее место недоступно");
        }
        return store;
    }
}
