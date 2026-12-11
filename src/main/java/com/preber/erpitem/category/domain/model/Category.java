package com.preber.erpitem.category.domain.model;

import com.preber.erpitem.global.entity.BaseTimeEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.util.List;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@Entity
@Table(name = "categories")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Category extends BaseTimeEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "parent_category_id")
    private Category parentCategory;

    @Column(nullable = false, unique = true, length = 30)
    private String code;

    @Column(nullable = false, length = 100)
    private String name;

    @Builder
    private Category(Category parentCategory, String code, String name) {
        this.parentCategory = parentCategory;
        this.code = code;
        this.name = name;
    }

    public boolean isTopLevel() {
        return parentCategory == null;
    }

    public Long getParentCategoryId() {
        return parentCategory == null ? null : parentCategory.getId();
    }

    /** 분류는 대분류, 중분류 두 단계라 경로는 [대분류명] 또는 [대분류명, 중분류명]이다. */
    public List<String> getPathNames() {
        if (parentCategory == null) {
            return List.of(name);
        }
        return List.of(parentCategory.getName(), name);
    }

    public void update(String name, Category parentCategory) {
        this.name = name;
        this.parentCategory = parentCategory;
    }
}
