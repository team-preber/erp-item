package com.preber.erpitem.item.domain.repository;

import com.preber.erpitem.item.domain.model.Item;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ItemRepository extends JpaRepository<Item, Long>, ItemRepositoryCustom {

    boolean existsBySku(String sku);

    boolean existsByCategoryId(Long categoryId);

    /** 분류 자신 또는 그 중분류에 부품이 있는지 확인한다. */
    @Query("""
            SELECT COUNT(i) > 0 FROM Item i
            JOIN i.category c
            LEFT JOIN c.parentCategory p
            WHERE c.id = :categoryId OR p.id = :categoryId
            """)
    boolean existsInCategoryOrChildren(@Param("categoryId") Long categoryId);
}
