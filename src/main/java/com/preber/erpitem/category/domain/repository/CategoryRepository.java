package com.preber.erpitem.category.domain.repository;

import com.preber.erpitem.category.domain.model.Category;
import java.util.Collection;
import java.util.List;
import java.util.Set;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface CategoryRepository extends JpaRepository<Category, Long> {

    boolean existsByCode(String code);

    boolean existsByParentCategory_Id(Long parentCategoryId);

    List<Category> findByParentCategoryIsNullOrderByIdAsc();

    List<Category> findByParentCategory_IdOrderByIdAsc(Long parentCategoryId);

    /** 주어진 분류 중 하위 분류가 있는 분류의 ID. 목록의 hasChildren을 쿼리 한 번으로 채운다. */
    @Query("SELECT DISTINCT c.parentCategory.id FROM Category c WHERE c.parentCategory.id IN :categoryIds")
    Set<Long> findIdsHavingChildren(@Param("categoryIds") Collection<Long> categoryIds);
}
