package ru.kalachi.repository;

public interface InsertRepository<T> {
    void insert(T entity);
}
