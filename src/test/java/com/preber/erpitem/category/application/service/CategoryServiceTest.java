package com.preber.erpitem.category.application.service;

import static com.preber.erpitem.category.domain.fixture.CategoryFixture.categoryWithId;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import com.preber.erpitem.category.api.dto.request.CategoryCreateRequest;
import com.preber.erpitem.category.api.dto.request.CategoryUpdateRequest;
import com.preber.erpitem.category.api.dto.response.CategoryInternalResponse;
import com.preber.erpitem.category.api.dto.response.CategoryResponse;
import com.preber.erpitem.category.api.dto.response.CategorySummaryResponse;
import com.preber.erpitem.category.domain.model.Category;
import com.preber.erpitem.category.domain.repository.CategoryRepository;
import com.preber.erpitem.category.exception.CategoryErrorCode;
import com.preber.erpitem.category.exception.CategoryException;
import com.preber.erpitem.item.domain.repository.ItemRepository;
import java.sql.SQLException;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.hibernate.exception.ConstraintViolationException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;

@ExtendWith(MockitoExtension.class)
class CategoryServiceTest {

    @Mock
    private CategoryRepository categoryRepository;

    @Mock
    private ItemRepository itemRepository;

    @InjectMocks
    private CategoryService categoryService;

    private final Category engine = categoryWithId(1L, null, "ENG", "엔진");
    private final Category brake = categoryWithId(2L, null, "BRK", "브레이크");
    private final Category filter = categoryWithId(11L, engine, "ENG-FLT", "필터");

    private static void assertErrorCode(Throwable thrown, CategoryErrorCode errorCode) {
        assertThat(thrown).isInstanceOfSatisfying(CategoryException.class,
                exception -> assertThat(exception.getErrorCode()).isEqualTo(errorCode));
    }

    private static DataIntegrityViolationException violationOf(String constraintName) {
        return new DataIntegrityViolationException("constraint violation",
                new ConstraintViolationException("constraint violation", new SQLException(), constraintName));
    }

    @Nested
    @DisplayName("내부 분류 ID 목록 조회")
    class GetCategoriesByIds {

        @Test
        @DisplayName("찾은 분류만 계층과 관계없이 요청 순서로 반환하고 없는 ID는 뺀다")
        void returnsFoundInRequestOrder() {
            given(categoryRepository.findAllById(List.of(11L, 99L, 1L))).willReturn(List.of(engine, filter));

            List<CategoryInternalResponse> result = categoryService.getCategoriesByIds(List.of(11L, 99L, 1L), false);

            assertThat(result).extracting(CategoryInternalResponse::id, CategoryInternalResponse::code,
                            CategoryInternalResponse::parentCategoryId)
                    .containsExactly(
                            tuple(11L, "ENG-FLT", 1L),
                            tuple(1L, "ENG", null));
        }

        @Test
        @DisplayName("중복 ID는 처음 나온 순서대로 한 번만 반환한다")
        void returnsDuplicateIdsOnce() {
            given(categoryRepository.findAllById(List.of(11L, 1L))).willReturn(List.of(engine, filter));

            List<CategoryInternalResponse> result = categoryService.getCategoriesByIds(List.of(11L, 1L, 11L), false);

            assertThat(result).extracting(CategoryInternalResponse::id).containsExactly(11L, 1L);
        }

        @Test
        @DisplayName("하위 분류 포함이면 요청한 분류 다음에 바로 아래 하위 분류를 ID 순서로 붙이고, 이미 담은 분류는 다시 넣지 않는다")
        void appendsChildrenWhenRequested() {
            Category oil = categoryWithId(12L, engine, "ENG-OIL", "오일");
            given(categoryRepository.findAllById(List.of(1L, 11L))).willReturn(List.of(engine, filter));
            given(categoryRepository.findByParentCategory_IdInOrderByIdAsc(List.of(1L, 11L))).willReturn(List.of(filter, oil));

            List<CategoryInternalResponse> result = categoryService.getCategoriesByIds(List.of(1L, 11L), true);

            assertThat(result).extracting(CategoryInternalResponse::id, CategoryInternalResponse::parentCategoryId)
                    .containsExactly(tuple(1L, null), tuple(11L, 1L), tuple(12L, 1L));
        }

        @Test
        @DisplayName("하위 분류 포함이 아니면 하위 분류를 조회하지 않는다")
        void skipsChildrenByDefault() {
            given(categoryRepository.findAllById(List.of(1L))).willReturn(List.of(engine));

            List<CategoryInternalResponse> result = categoryService.getCategoriesByIds(List.of(1L), false);

            assertThat(result).extracting(CategoryInternalResponse::id).containsExactly(1L);
            verify(categoryRepository, never()).findByParentCategory_IdInOrderByIdAsc(anyCollection());
        }
    }

    @Nested
    @DisplayName("분류 목록 조회")
    class GetCategories {

        @Test
        @DisplayName("상위 분류를 지정하지 않으면 대분류를 하위 분류 존재 여부와 함께 반환한다")
        void returnsTopLevelWithChildrenFlag() {
            given(categoryRepository.findByParentCategoryIsNullOrderByIdAsc()).willReturn(List.of(engine, brake));
            given(categoryRepository.findIdsHavingChildren(List.of(1L, 2L))).willReturn(Set.of(1L));

            List<CategorySummaryResponse> result = categoryService.getCategories(null);

            assertThat(result).extracting(CategorySummaryResponse::id, CategorySummaryResponse::hasChildren)
                    .containsExactly(
                            tuple(1L, true),
                            tuple(2L, false));
        }

        @Test
        @DisplayName("상위 분류를 지정하면 그 분류의 중분류를 반환한다")
        void returnsChildrenOfParent() {
            given(categoryRepository.findById(1L)).willReturn(Optional.of(engine));
            given(categoryRepository.findByParentCategory_IdOrderByIdAsc(1L)).willReturn(List.of(filter));
            given(categoryRepository.findIdsHavingChildren(List.of(11L))).willReturn(Set.of());

            List<CategorySummaryResponse> result = categoryService.getCategories(1L);

            assertThat(result).singleElement().satisfies(summary -> {
                assertThat(summary.id()).isEqualTo(11L);
                assertThat(summary.parentCategoryId()).isEqualTo(1L);
                assertThat(summary.hasChildren()).isFalse();
            });
        }

        @Test
        @DisplayName("없는 상위 분류를 지정하면 CATEGORY_NOT_FOUND다")
        void failsWhenParentNotFound() {
            given(categoryRepository.findById(99L)).willReturn(Optional.empty());

            Throwable thrown = catchThrowable(() -> categoryService.getCategories(99L));

            assertErrorCode(thrown, CategoryErrorCode.CATEGORY_NOT_FOUND);
        }

        @Test
        @DisplayName("결과가 없으면 하위 분류 여부를 조회하지 않고 빈 목록을 반환한다")
        void skipsChildrenQueryWhenEmpty() {
            given(categoryRepository.findByParentCategoryIsNullOrderByIdAsc()).willReturn(List.of());

            assertThat(categoryService.getCategories(null)).isEmpty();
            verify(categoryRepository, never()).findIdsHavingChildren(anyCollection());
        }
    }

    @Nested
    @DisplayName("분류 상세 조회")
    class GetCategory {

        @Test
        @DisplayName("분류와 하위 분류 존재 여부를 반환한다")
        void returnsCategory() {
            given(categoryRepository.findById(1L)).willReturn(Optional.of(engine));
            given(categoryRepository.existsByParentCategory_Id(1L)).willReturn(true);

            CategoryResponse result = categoryService.getCategory(1L);

            assertThat(result.code()).isEqualTo("ENG");
            assertThat(result.hasChildren()).isTrue();
        }

        @Test
        @DisplayName("없는 분류면 CATEGORY_NOT_FOUND다")
        void failsWhenNotFound() {
            given(categoryRepository.findById(99L)).willReturn(Optional.empty());

            assertErrorCode(catchThrowable(() -> categoryService.getCategory(99L)),
                    CategoryErrorCode.CATEGORY_NOT_FOUND);
        }
    }

    @Nested
    @DisplayName("분류 등록")
    class CreateCategory {

        @Test
        @DisplayName("상위 분류 없이 등록하면 대분류로 저장한다")
        void createsTopLevel() {
            ArgumentCaptor<Category> saved = ArgumentCaptor.forClass(Category.class);

            CategoryResponse result = categoryService.createCategory(new CategoryCreateRequest("SUS", "서스펜션", null));

            verify(categoryRepository).saveAndFlush(saved.capture());
            assertThat(saved.getValue().isTopLevel()).isTrue();
            assertThat(saved.getValue().getCode()).isEqualTo("SUS");
            assertThat(result.name()).isEqualTo("서스펜션");
            assertThat(result.hasChildren()).isFalse();
        }

        @Test
        @DisplayName("부품이 없는 대분류 아래에 중분류로 저장한다")
        void createsChildUnderTopLevel() {
            given(categoryRepository.findByIdForUpdate(2L)).willReturn(Optional.of(brake));
            given(itemRepository.existsByCategoryId(2L)).willReturn(false);

            CategoryResponse result = categoryService.createCategory(new CategoryCreateRequest("BRK-PAD", "패드", 2L));

            assertThat(result.parentCategoryId()).isEqualTo(2L);
        }

        @Test
        @DisplayName("이미 있는 코드면 CATEGORY_CODE_DUPLICATE이고 저장하지 않는다")
        void failsWhenCodeExists() {
            given(categoryRepository.existsByCode("ENG")).willReturn(true);

            Throwable thrown = catchThrowable(
                    () -> categoryService.createCategory(new CategoryCreateRequest("ENG", "엔진", null)));

            assertErrorCode(thrown, CategoryErrorCode.CATEGORY_CODE_DUPLICATE);
            verify(categoryRepository, never()).saveAndFlush(any());
        }

        @Test
        @DisplayName("중분류 아래에 등록하면 CATEGORY_DEPTH_EXCEEDED다")
        void failsUnderChildCategory() {
            given(categoryRepository.findByIdForUpdate(11L)).willReturn(Optional.of(filter));

            Throwable thrown = catchThrowable(
                    () -> categoryService.createCategory(new CategoryCreateRequest("ENG-FLT-OIL", "오일필터", 11L)));

            assertErrorCode(thrown, CategoryErrorCode.CATEGORY_DEPTH_EXCEEDED);
            verify(categoryRepository, never()).saveAndFlush(any());
        }

        @Test
        @DisplayName("부품이 달린 대분류 아래에 등록하면 CATEGORY_IN_USE다")
        void failsUnderCategoryWithItems() {
            given(categoryRepository.findByIdForUpdate(2L)).willReturn(Optional.of(brake));
            given(itemRepository.existsByCategoryId(2L)).willReturn(true);

            Throwable thrown = catchThrowable(
                    () -> categoryService.createCategory(new CategoryCreateRequest("BRK-PAD", "패드", 2L)));

            assertErrorCode(thrown, CategoryErrorCode.CATEGORY_IN_USE);
            verify(categoryRepository, never()).saveAndFlush(any());
        }

        @Test
        @DisplayName("사전 확인을 지나 코드 UNIQUE 제약에 걸리면 CATEGORY_CODE_DUPLICATE다")
        void mapsUniqueViolationToDuplicate() {
            given(categoryRepository.saveAndFlush(any())).willThrow(violationOf("uk_categories_code"));

            Throwable thrown = catchThrowable(
                    () -> categoryService.createCategory(new CategoryCreateRequest("SUS", "서스펜션", null)));

            assertErrorCode(thrown, CategoryErrorCode.CATEGORY_CODE_DUPLICATE);
        }

        @Test
        @DisplayName("다른 제약 위반은 바꾸지 않고 그대로 던진다")
        void rethrowsOtherViolations() {
            DataIntegrityViolationException other = violationOf("fk_categories_parent_category_id");
            given(categoryRepository.saveAndFlush(any())).willThrow(other);

            assertThatThrownBy(() -> categoryService.createCategory(new CategoryCreateRequest("SUS", "서스펜션", null)))
                    .isSameAs(other);
        }
    }

    @Nested
    @DisplayName("분류 수정")
    class UpdateCategory {

        @Test
        @DisplayName("상위 분류가 그대로면 계층 검사 없이 이름만 바꾼다")
        void renamesWithoutHierarchyChecks() {
            given(categoryRepository.findByIdForUpdate(11L)).willReturn(Optional.of(filter));
            given(categoryRepository.findById(11L)).willReturn(Optional.of(filter));
            given(categoryRepository.findByIdForUpdate(1L)).willReturn(Optional.of(engine));
            given(categoryRepository.findById(1L)).willReturn(Optional.of(engine));

            CategoryResponse result = categoryService.updateCategory(11L, new CategoryUpdateRequest("필터류", 1L));

            assertThat(result.name()).isEqualTo("필터류");
            assertThat(filter.getName()).isEqualTo("필터류");
            verify(itemRepository, never()).existsInCategoryOrChildren(anyLong());
            verify(categoryRepository).flush();
        }

        @Test
        @DisplayName("부품이 없는 중분류를 다른 대분류 아래로 옮긴다")
        void movesChildToAnotherTopLevel() {
            given(categoryRepository.findByIdForUpdate(11L)).willReturn(Optional.of(filter));
            given(categoryRepository.findById(11L)).willReturn(Optional.of(filter));
            given(categoryRepository.findByIdForUpdate(2L)).willReturn(Optional.of(brake));
            given(categoryRepository.findById(2L)).willReturn(Optional.of(brake));
            given(categoryRepository.existsByParentCategory_Id(11L)).willReturn(false);
            given(itemRepository.existsByCategoryId(2L)).willReturn(false);
            given(itemRepository.existsInCategoryOrChildren(11L)).willReturn(false);

            CategoryResponse result = categoryService.updateCategory(11L, new CategoryUpdateRequest("필터", 2L));

            assertThat(result.parentCategoryId()).isEqualTo(2L);
            assertThat(filter.getParentCategory()).isSameAs(brake);
        }

        @Test
        @DisplayName("자기 자신을 상위 분류로 지정하면 CATEGORY_CYCLE이다")
        void failsWhenParentIsSelf() {
            given(categoryRepository.findByIdForUpdate(1L)).willReturn(Optional.of(engine));
            given(categoryRepository.findById(1L)).willReturn(Optional.of(engine));

            Throwable thrown = catchThrowable(
                    () -> categoryService.updateCategory(1L, new CategoryUpdateRequest("엔진", 1L)));

            assertErrorCode(thrown, CategoryErrorCode.CATEGORY_CYCLE);
            assertThat(engine.isTopLevel()).isTrue();
        }

        @Test
        @DisplayName("중분류가 있는 대분류를 다른 대분류 아래로 옮기면 CATEGORY_DEPTH_EXCEEDED다")
        void failsWhenMovingTopLevelWithChildren() {
            given(categoryRepository.findByIdForUpdate(1L)).willReturn(Optional.of(engine));
            given(categoryRepository.findById(1L)).willReturn(Optional.of(engine));
            given(categoryRepository.findByIdForUpdate(2L)).willReturn(Optional.of(brake));
            given(categoryRepository.findById(2L)).willReturn(Optional.of(brake));
            given(categoryRepository.existsByParentCategory_Id(1L)).willReturn(true);

            Throwable thrown = catchThrowable(
                    () -> categoryService.updateCategory(1L, new CategoryUpdateRequest("엔진", 2L)));

            assertErrorCode(thrown, CategoryErrorCode.CATEGORY_DEPTH_EXCEEDED);
            assertThat(engine.isTopLevel()).isTrue();
        }

        @Test
        @DisplayName("중분류를 상위 분류로 지정하면 CATEGORY_DEPTH_EXCEEDED다")
        void failsWhenNewParentIsChild() {
            given(categoryRepository.findByIdForUpdate(2L)).willReturn(Optional.of(brake));
            given(categoryRepository.findById(2L)).willReturn(Optional.of(brake));
            given(categoryRepository.findByIdForUpdate(11L)).willReturn(Optional.of(filter));
            given(categoryRepository.findById(11L)).willReturn(Optional.of(filter));
            given(categoryRepository.existsByParentCategory_Id(2L)).willReturn(false);

            Throwable thrown = catchThrowable(
                    () -> categoryService.updateCategory(2L, new CategoryUpdateRequest("브레이크", 11L)));

            assertErrorCode(thrown, CategoryErrorCode.CATEGORY_DEPTH_EXCEEDED);
        }

        @Test
        @DisplayName("부품이 달린 대분류를 상위 분류로 지정하면 CATEGORY_IN_USE다")
        void failsWhenNewParentHasItems() {
            given(categoryRepository.findByIdForUpdate(11L)).willReturn(Optional.of(filter));
            given(categoryRepository.findById(11L)).willReturn(Optional.of(filter));
            given(categoryRepository.findByIdForUpdate(2L)).willReturn(Optional.of(brake));
            given(categoryRepository.findById(2L)).willReturn(Optional.of(brake));
            given(categoryRepository.existsByParentCategory_Id(11L)).willReturn(false);
            given(itemRepository.existsByCategoryId(2L)).willReturn(true);

            Throwable thrown = catchThrowable(
                    () -> categoryService.updateCategory(11L, new CategoryUpdateRequest("필터", 2L)));

            assertErrorCode(thrown, CategoryErrorCode.CATEGORY_IN_USE);
        }

        @Test
        @DisplayName("부품이 달린 분류를 대분류로 옮기면 CATEGORY_IN_USE이고 바꾸지 않는다")
        void failsWhenMovingCategoryWithItems() {
            given(categoryRepository.findByIdForUpdate(11L)).willReturn(Optional.of(filter));
            given(categoryRepository.findById(11L)).willReturn(Optional.of(filter));
            given(itemRepository.existsInCategoryOrChildren(11L)).willReturn(true);

            Throwable thrown = catchThrowable(
                    () -> categoryService.updateCategory(11L, new CategoryUpdateRequest("필터", null)));

            assertErrorCode(thrown, CategoryErrorCode.CATEGORY_IN_USE);
            assertThat(filter.getParentCategory()).isSameAs(engine);
            verify(categoryRepository, never()).flush();
        }
    }
}
