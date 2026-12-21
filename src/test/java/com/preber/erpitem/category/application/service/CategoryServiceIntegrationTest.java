package com.preber.erpitem.category.application.service;

import static com.preber.erpitem.category.domain.fixture.CategoryFixture.category;
import static com.preber.erpitem.item.domain.fixture.ItemFixture.item;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

import com.preber.erpcommon.testsupport.container.EnablePostgresTestContainer;
import com.preber.erpitem.category.api.dto.request.CategoryCreateRequest;
import com.preber.erpitem.category.api.dto.request.CategoryUpdateRequest;
import com.preber.erpitem.category.api.dto.response.CategoryResponse;
import com.preber.erpitem.category.api.dto.response.CategorySummaryResponse;
import com.preber.erpitem.category.domain.model.Category;
import com.preber.erpitem.category.domain.repository.CategoryRepository;
import com.preber.erpitem.category.exception.CategoryErrorCode;
import com.preber.erpitem.category.exception.CategoryException;
import com.preber.erpitem.item.domain.repository.ItemRepository;
import jakarta.persistence.EntityManager;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

/** 하위 분류와 부품 존재 여부를 실제 쿼리로 판단하는 분류 규칙을 DB와 함께 검증한다. */
@SpringBootTest
@EnablePostgresTestContainer
@Transactional
class CategoryServiceIntegrationTest {

    @Autowired
    private CategoryService categoryService;

    @Autowired
    private CategoryRepository categoryRepository;

    @Autowired
    private ItemRepository itemRepository;

    @Autowired
    private EntityManager entityManager;

    private Category engine;
    private Category brake;
    private Category filter;
    private Category oil;

    @BeforeEach
    void setUp() {
        engine = categoryRepository.save(category(null, uniqueCode(), "엔진"));
        brake = categoryRepository.save(category(null, uniqueCode(), "브레이크"));
        filter = categoryRepository.save(category(engine, uniqueCode(), "필터"));
        oil = categoryRepository.save(category(engine, uniqueCode(), "오일"));
        itemRepository.save(item(filter, uniqueCode()));

        entityManager.flush();
        entityManager.clear();
    }

    private static String uniqueCode() {
        return "T-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
    }

    @Test
    @DisplayName("중분류 목록은 id 순서이고 하위 분류 존재 여부를 함께 채운다")
    void listsChildrenWithChildrenFlag() {
        List<CategorySummaryResponse> result = categoryService.getCategories(engine.getId());

        assertThat(result).extracting(CategorySummaryResponse::id).containsExactly(filter.getId(), oil.getId());
        assertThat(result).extracting(CategorySummaryResponse::hasChildren).containsOnly(false);
        assertThat(categoryService.getCategory(engine.getId()).hasChildren()).isTrue();
    }

    @Test
    @DisplayName("부품이 없는 대분류 아래에 중분류를 등록하면 DB에 저장된다")
    void createsChildCategory() {
        String code = uniqueCode();

        CategoryResponse created = categoryService.createCategory(new CategoryCreateRequest(code, "패드", brake.getId()));
        entityManager.clear();

        Category saved = categoryRepository.findById(created.id()).orElseThrow();
        assertThat(saved.getCode()).isEqualTo(code);
        assertThat(saved.getParentCategoryId()).isEqualTo(brake.getId());
        assertThat(saved.getCreatedAt()).isNotNull();
    }

    @Test
    @DisplayName("부품이 달린 중분류를 다른 대분류로 옮기면 CATEGORY_IN_USE이고 DB는 바뀌지 않는다")
    void rejectsMovingCategoryWithItems() {
        Throwable thrown = catchThrowable(() ->
                categoryService.updateCategory(filter.getId(), new CategoryUpdateRequest("필터", brake.getId())));

        assertThat(thrown).isInstanceOfSatisfying(CategoryException.class, exception ->
                assertThat(exception.getErrorCode()).isEqualTo(CategoryErrorCode.CATEGORY_IN_USE));
        entityManager.clear();
        assertThat(categoryRepository.findById(filter.getId()).orElseThrow().getParentCategoryId())
                .isEqualTo(engine.getId());
    }

    @Test
    @DisplayName("부품이 없는 중분류는 다른 대분류로 옮기고 이름을 바꿀 수 있다")
    void movesCategoryWithoutItems() {
        categoryService.updateCategory(oil.getId(), new CategoryUpdateRequest("엔진오일", brake.getId()));
        entityManager.clear();

        Category moved = categoryRepository.findById(oil.getId()).orElseThrow();
        assertThat(moved.getName()).isEqualTo("엔진오일");
        assertThat(moved.getParentCategoryId()).isEqualTo(brake.getId());
    }

    @Test
    @DisplayName("부품이 달린 대분류를 다른 대분류 아래로 옮기면 CATEGORY_IN_USE다")
    void rejectsMovingTopLevelWithItems() {
        itemRepository.save(item(categoryRepository.getReferenceById(brake.getId()), uniqueCode()));
        entityManager.flush();
        entityManager.clear();

        Throwable thrown = catchThrowable(() ->
                categoryService.updateCategory(brake.getId(), new CategoryUpdateRequest("브레이크", engine.getId())));

        assertThat(thrown).isInstanceOfSatisfying(CategoryException.class, exception ->
                assertThat(exception.getErrorCode()).isEqualTo(CategoryErrorCode.CATEGORY_IN_USE));
    }
}
