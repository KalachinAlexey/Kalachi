package ru.kalachi.repository;

import jakarta.persistence.EntityManager;

class InsertRepositoryImpl<T> implements InsertRepository<T> {
    private final EntityManager em;

    InsertRepositoryImpl(EntityManager em) {
        this.em = em;
    }

    @Override
    public void insert(T entity) {
        // Keep insert semantics for entities with a preassigned identifier.
        em.persist(entity);
    }
}
