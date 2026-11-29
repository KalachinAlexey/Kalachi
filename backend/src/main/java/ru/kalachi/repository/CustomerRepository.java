package ru.kalachi.repository;

import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.CrudRepository;
import org.springframework.data.repository.query.Param;

import ru.kalachi.model.customer.Customer;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface CustomerRepository extends CrudRepository<Customer, UUID>, InsertRepository<Customer> {
    boolean existsByPhone(String phone);

    Optional<Customer> findByPhone(String phone);

    Optional<Customer> findByPhoneAndActiveTrue(String phone);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from Customer c where c.id = :id")
    Optional<Customer> findByIdForUpdate(@Param("id") UUID id);

    @Modifying(flushAutomatically = true)
    @Query("update Customer set favoriteId = :replacement where favoriteId = :previous")
    void replaceFavorite(@Param("previous") UUID previous, @Param("replacement") UUID replacement);

    @Query("""
        from Customer where locate(:search, lower(displayName)) > 0
            or locate(:search, phone) > 0 order by createdAt desc
        """)
    List<Customer> searchCustomers(@Param("search") String search, Pageable page);
}
