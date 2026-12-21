package com.preber.erpitem.item.domain.repository;

import com.preber.erpitem.item.domain.model.Item;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ItemRepository extends JpaRepository<Item, Long>, ItemRepositoryCustom {

    boolean existsBySku(String sku);

    long countByActiveTrue();

    @Query("SELECT MAX(i.id) FROM Item i")
    Long findMaxId();

    long countByIdLessThanEqual(long lastId);

    List<Item> findByIdGreaterThanAndIdLessThanEqualOrderByIdAsc(long afterId, long lastId, Pageable pageable);

    /**
     * 부품 행을 쓰기 락(PostgreSQL에서는 SELECT ... FOR NO KEY UPDATE)으로 읽는다.
     * 같은 부품을 바꾸는 요청을 차례로 처리해, 나중 요청이 앞 요청의 변경을 이전 값으로 덮어쓰지 않게 한다.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT i FROM Item i WHERE i.id = :itemId")
    Optional<Item> findByIdForUpdate(@Param("itemId") Long itemId);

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
