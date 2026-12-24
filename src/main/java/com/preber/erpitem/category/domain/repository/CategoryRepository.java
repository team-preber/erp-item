package com.preber.erpitem.category.domain.repository;

import com.preber.erpitem.category.domain.model.Category;
import jakarta.persistence.LockModeType;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface CategoryRepository extends JpaRepository<Category, Long> {

    boolean existsByCode(String code);

    /**
     * 분류 행을 쓰기 락(PostgreSQL에서는 SELECT ... FOR NO KEY UPDATE)으로 읽는다.
     * 분류 계층을 바꾸는 요청끼리, 그리고 부품 등록과 차례로 처리되게 한다.
     * 같은 트랜잭션에서 이미 읽은 분류는 최신 값으로 다시 채워지지 않으므로, 분류를 처음 읽을 때 쓴다.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT c FROM Category c WHERE c.id = :categoryId")
    Optional<Category> findByIdForUpdate(@Param("categoryId") Long categoryId);

    /**
     * 분류 행을 공유 락(SELECT ... FOR SHARE)으로 읽는다.
     * 같은 분류에 부품을 등록하는 요청끼리는 막지 않고, 그 분류의 계층을 바꾸는 요청과만 차례로 처리되게 한다.
     */
    @Lock(LockModeType.PESSIMISTIC_READ)
    @Query("SELECT c FROM Category c WHERE c.id = :categoryId")
    Optional<Category> findByIdForShare(@Param("categoryId") Long categoryId);

    boolean existsByParentCategory_Id(Long parentCategoryId);

    List<Category> findByParentCategoryIsNullOrderByIdAsc();

    List<Category> findByParentCategory_IdOrderByIdAsc(Long parentCategoryId);

    List<Category> findByParentCategory_IdInOrderByIdAsc(Collection<Long> parentCategoryIds);

    /** 주어진 분류 중 하위 분류가 있는 분류의 ID. 목록의 hasChildren을 쿼리 한 번으로 채운다. */
    @Query("SELECT DISTINCT c.parentCategory.id FROM Category c WHERE c.parentCategory.id IN :categoryIds")
    Set<Long> findIdsHavingChildren(@Param("categoryIds") Collection<Long> categoryIds);
}
