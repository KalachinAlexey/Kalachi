package ru.kalachi.repository;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.CrudRepository;
import org.springframework.data.repository.query.Param;

import ru.kalachi.model.store.Store;

import java.util.Optional;
import java.util.UUID;

public interface StoreRepository extends CrudRepository<Store, UUID> {
    @Modifying
    @Query(value = "insert into stores (id, address) values (:id, :address) on conflict (id) do nothing", nativeQuery = true)
    void insertIfMissing(@Param("id") UUID id, @Param("address") String address);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select store from Store store where store.id = :id")
    Optional<Store> findByIdForUpdate(@Param("id") UUID id);
}
