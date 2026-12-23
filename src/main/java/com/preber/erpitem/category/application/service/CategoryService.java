package com.preber.erpitem.category.application.service;

import com.preber.erpitem.category.api.dto.request.CategoryCreateRequest;
import com.preber.erpitem.category.api.dto.request.CategoryUpdateRequest;
import com.preber.erpitem.category.api.dto.response.CategoryInternalResponse;
import com.preber.erpitem.category.api.dto.response.CategoryResponse;
import com.preber.erpitem.category.api.dto.response.CategorySummaryResponse;
import com.preber.erpitem.category.domain.model.Category;
import com.preber.erpitem.category.domain.repository.CategoryRepository;
import com.preber.erpitem.category.exception.CategoryErrorCode;
import com.preber.erpitem.category.exception.CategoryException;
import com.preber.erpitem.global.jpa.ConstraintViolations;
import com.preber.erpitem.item.domain.repository.ItemRepository;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 분류는 대분류, 중분류 두 단계로 고정한다. 상위 분류가 없으면 대분류다. */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class CategoryService {

    private static final String CATEGORY_CODE_UNIQUE_CONSTRAINT = "uk_categories_code";

    private final CategoryRepository categoryRepository;
    private final ItemRepository itemRepository;

    public List<CategorySummaryResponse> getCategories(Long parentCategoryId) {
        List<Category> categories;
        if (parentCategoryId == null) {
            categories = categoryRepository.findByParentCategoryIsNullOrderByIdAsc();
        } else {
            findCategory(parentCategoryId);
            categories = categoryRepository.findByParentCategory_IdOrderByIdAsc(parentCategoryId);
        }
        if (categories.isEmpty()) {
            return List.of();
        }
        Set<Long> idsHavingChildren = categoryRepository.findIdsHavingChildren(
                categories.stream().map(Category::getId).toList());
        return categories.stream()
                .map(category -> CategorySummaryResponse.of(category, idsHavingChildren.contains(category.getId())))
                .toList();
    }

    public CategoryResponse getCategory(Long categoryId) {
        Category category = findCategory(categoryId);
        return CategoryResponse.of(category, categoryRepository.existsByParentCategory_Id(categoryId));
    }

    // 내부 ID 목록 조회. 찾은 분류만 요청한 id 순서로 돌려주고, 없는 id는 빠진다. 중복 id는 한 번만 담는다.
    public List<CategoryInternalResponse> getCategoriesByIds(List<Long> categoryIds, boolean includeChildren) {
        List<Long> distinctIds = categoryIds.stream().distinct().toList();
        Map<Long, Category> categoriesById = categoryRepository.findAllById(distinctIds).stream()
                .collect(Collectors.toMap(Category::getId, Function.identity()));

        List<Category> categories = new ArrayList<>(distinctIds.stream()
                .filter(categoriesById::containsKey)
                .map(categoriesById::get)
                .toList());
        // 하위 분류는 요청한 분류 다음에 ID 순서로 붙인다. 요청 목록에 이미 있는 분류는 다시 넣지 않는다.
        if (includeChildren) {
            categoryRepository.findByParentCategory_IdInOrderByIdAsc(distinctIds).stream()
                    .filter(child -> !categoriesById.containsKey(child.getId()))
                    .forEach(categories::add);
        }
        return categories.stream().map(CategoryInternalResponse::from).toList();
    }

    public Category findCategory(Long categoryId) {
        return categoryRepository.findById(categoryId)
                .orElseThrow(() -> new CategoryException(CategoryErrorCode.CATEGORY_NOT_FOUND));
    }

    /**
     * 부품을 붙일 분류를 공유 락으로 읽는다.
     * 확인부터 커밋까지 이 분류 아래에 하위 분류가 생기거나 분류가 옮겨지지 않는다.
     */
    public Category findCategoryForShare(Long categoryId) {
        return categoryRepository.findByIdForShare(categoryId)
                .orElseThrow(() -> new CategoryException(CategoryErrorCode.CATEGORY_NOT_FOUND));
    }

    public boolean hasChildren(Long categoryId) {
        return categoryRepository.existsByParentCategory_Id(categoryId);
    }

    @Transactional
    public CategoryResponse createCategory(CategoryCreateRequest request) {
        if (categoryRepository.existsByCode(request.code())) {
            throw new CategoryException(CategoryErrorCode.CATEGORY_CODE_DUPLICATE);
        }
        // 확인한 뒤 저장하기 전에 상위 분류가 옮겨지거나 부품이 붙지 않도록 상위 분류를 잠근다.
        Category parent = null;
        if (request.parentCategoryId() != null) {
            parent = findCategoryForUpdate(request.parentCategoryId());
            validateCanBeParent(parent);
        }

        Category category = Category.builder()
                .parentCategory(parent)
                .code(request.code())
                .name(request.name())
                .build();
        try {
            categoryRepository.saveAndFlush(category);
        } catch (DataIntegrityViolationException exception) {
            if (ConstraintViolations.isViolationOf(exception, CATEGORY_CODE_UNIQUE_CONSTRAINT)) {
                throw new CategoryException(CategoryErrorCode.CATEGORY_CODE_DUPLICATE);
            }
            throw exception;
        }
        return CategoryResponse.of(category, false);
    }

    @Transactional
    public CategoryResponse updateCategory(Long categoryId, CategoryUpdateRequest request) {
        Long newParentId = request.parentCategoryId();
        // 옮길 분류와 새 상위 분류를 잠가, 확인한 뒤 저장하기 전에 다른 요청이 둘의 계층을 바꾸지 못하게 한다.
        lockForMove(categoryId, newParentId);
        Category category = findCategory(categoryId);
        Category newParent = findParentCategory(newParentId);

        if (!Objects.equals(category.getParentCategoryId(), newParentId)) {
            if (newParent != null) {
                if (newParent.getId().equals(categoryId)) {
                    throw new CategoryException(CategoryErrorCode.CATEGORY_CYCLE);
                }
                // 중분류가 있는 대분류를 다른 대분류 아래로 옮기면 3단계가 된다.
                if (categoryRepository.existsByParentCategory_Id(categoryId)) {
                    throw new CategoryException(CategoryErrorCode.CATEGORY_DEPTH_EXCEEDED);
                }
                validateCanBeParent(newParent);
            }
            // 부품이 달린 분류를 옮기면 부품의 대분류와 경로가 바뀌므로 막는다.
            if (itemRepository.existsInCategoryOrChildren(categoryId)) {
                throw new CategoryException(CategoryErrorCode.CATEGORY_IN_USE);
            }
        }

        category.update(request.name(), newParent);
        categoryRepository.flush();
        return CategoryResponse.of(category, categoryRepository.existsByParentCategory_Id(categoryId));
    }

    private Category findCategoryForUpdate(Long categoryId) {
        return categoryRepository.findByIdForUpdate(categoryId)
                .orElseThrow(() -> new CategoryException(CategoryErrorCode.CATEGORY_NOT_FOUND));
    }

    /** 옮길 분류와 새 상위 분류를 잠근다. 두 요청이 서로 반대 순서로 잠가 교착 상태가 되지 않도록 id 순서로 잠근다. */
    private void lockForMove(Long categoryId, Long newParentId) {
        Stream.of(categoryId, newParentId)
                .filter(Objects::nonNull)
                .distinct()
                .sorted()
                .forEach(this::findCategoryForUpdate);
    }

    /** 상위 분류를 지정하지 않으면 대분류가 되므로 null을 반환한다. */
    private Category findParentCategory(Long parentCategoryId) {
        if (parentCategoryId == null) {
            return null;
        }
        return findCategory(parentCategoryId);
    }

    /** 상위 분류는 대분류만 될 수 있고, 부품이 달린 분류 아래에는 중분류를 둘 수 없다. */
    private void validateCanBeParent(Category parent) {
        if (!parent.isTopLevel()) {
            throw new CategoryException(CategoryErrorCode.CATEGORY_DEPTH_EXCEEDED);
        }
        if (itemRepository.existsByCategoryId(parent.getId())) {
            throw new CategoryException(CategoryErrorCode.CATEGORY_IN_USE);
        }
    }
}
