package com.fileguard.app.database.dao;

import java.util.List;

/**
 * Foundational DAO interface pattern for CRUD persistence operations.
 *
 * @param <T> Entity type
 */
public interface BaseDao<T> {
    long insert(T entity);
    int update(T entity);
    int delete(T entity);
    List<T> getAll();
}
