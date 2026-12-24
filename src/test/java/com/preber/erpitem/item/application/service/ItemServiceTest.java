package com.preber.erpitem.item.application.service;

import static com.preber.erpitem.category.domain.fixture.CategoryFixture.categoryWithId;
import static com.preber.erpitem.item.domain.fixture.ItemFixture.itemWithId;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import com.preber.erpcommon.web.request.SortSpec;
import com.preber.erpcommon.web.response.PageResponse;
import com.preber.erpitem.category.application.service.CategoryService;
import com.preber.erpitem.category.domain.model.Category;
import com.preber.erpitem.category.exception.CategoryErrorCode;
import com.preber.erpitem.category.exception.CategoryException;
import com.preber.erpitem.item.api.dto.request.ItemCreateRequest;
import com.preber.erpitem.item.api.dto.request.ItemInternalSearchRequest;
import com.preber.erpitem.item.api.dto.request.ItemSearchRequest;
import com.preber.erpitem.item.api.dto.request.ItemStatusUpdateRequest;
import com.preber.erpitem.item.api.dto.request.ItemUpdateRequest;
import com.preber.erpitem.item.api.dto.response.ItemActiveCountInternalResponse;
import com.preber.erpitem.item.api.dto.response.ItemInternalResponse;
import com.preber.erpitem.item.api.dto.response.ItemInternalSearchResponse;
import com.preber.erpitem.item.api.dto.response.ItemResponse;
import com.preber.erpitem.item.api.dto.response.ItemSummaryResponse;
import com.preber.erpitem.item.application.snapshot.ItemSnapshot;
import com.preber.erpitem.item.application.snapshot.ItemSnapshotChangedEvent;
import com.preber.erpitem.item.domain.model.Item;
import com.preber.erpitem.item.domain.model.ItemUnit;
import com.preber.erpitem.item.domain.repository.ItemRepository;
import com.preber.erpitem.item.domain.repository.ItemSearchCondition;
import com.preber.erpitem.item.domain.repository.ItemSortField;
import com.preber.erpitem.item.exception.ItemErrorCode;
import com.preber.erpitem.item.exception.ItemException;
import java.sql.SQLException;
import java.util.List;
import java.util.stream.LongStream;
import java.util.Optional;
import org.hibernate.exception.ConstraintViolationException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class ItemServiceTest {

    @Mock
    private ItemRepository itemRepository;

    @Mock
    private CategoryService categoryService;

    @Mock
    private ApplicationEventPublisher applicationEventPublisher;

    @InjectMocks
    private ItemService itemService;

    private final Category engine = categoryWithId(1L, null, "ENG", "엔진");
    private final Category brake = categoryWithId(2L, null, "BRK", "브레이크");
    private final Category filter = categoryWithId(11L, engine, "ENG-FLT", "필터");

    private static void assertErrorCode(Throwable thrown, ItemErrorCode errorCode) {
        assertThat(thrown).isInstanceOfSatisfying(ItemException.class,
                exception -> assertThat(exception.getErrorCode()).isEqualTo(errorCode));
    }

    private static ItemCreateRequest createRequest(String sku, Long categoryId) {
        return new ItemCreateRequest(sku, "오일필터", categoryId, "교체 주기 1만km", ItemUnit.EA, 10L, 3_000L);
    }

    private static ItemUpdateRequest updateRequest(Long categoryId) {
        return new ItemUpdateRequest("엔진오일", categoryId, "5W-30", ItemUnit.L, 30L, 12_000L);
    }

    private static ItemSearchRequest searchRequest(Long rootCategoryId, Long categoryId) {
        return new ItemSearchRequest(null, rootCategoryId, categoryId, null, null, null, null, null);
    }

    @Nested
    @DisplayName("부품 목록 조회")
    class GetItems {

        @SuppressWarnings("unchecked")
        private final ArgumentCaptor<SortSpec<ItemSortField>> sort = ArgumentCaptor.forClass(SortSpec.class);
        private final ArgumentCaptor<ItemSearchCondition> condition = ArgumentCaptor.forClass(ItemSearchCondition.class);
        private final ArgumentCaptor<Pageable> page = ArgumentCaptor.forClass(Pageable.class);

        private void givenSearchReturns(List<Item> items) {
            given(itemRepository.search(any(), any(), any()))
                    .willAnswer(invocation -> new PageImpl<>(items, invocation.getArgument(2), items.size()));
        }

        private ItemSearchCondition searchedCondition() {
            verify(itemRepository).search(condition.capture(), sort.capture(), page.capture());
            return condition.getValue();
        }

        @Test
        @DisplayName("정렬과 페이지를 생략하면 이름 오름차순, 0페이지, 10건으로 찾는다")
        void usesDefaultSortAndPage() {
            givenSearchReturns(List.of(itemWithId(100L, filter, "EN-FLT-001")));

            PageResponse<ItemSummaryResponse> result = itemService.getItems(
                    new ItemSearchRequest("필터", null, null, true, ItemUnit.EA, null, null, null));

            assertThat(searchedCondition()).isEqualTo(new ItemSearchCondition("필터", null, true, ItemUnit.EA));
            assertThat(sort.getValue()).isEqualTo(new SortSpec<>(ItemSortField.NAME, Sort.Direction.ASC));
            assertThat(page.getValue()).isEqualTo(PageRequest.of(0, 10));
            assertThat(result.getContent()).extracting(ItemSummaryResponse::sku).containsExactly("EN-FLT-001");
        }

        @Test
        @DisplayName("요청한 정렬과 페이지로 찾는다")
        void usesRequestedSortAndPage() {
            givenSearchReturns(List.of());

            itemService.getItems(new ItemSearchRequest(null, null, null, null, null, 2, 20, "unitPrice,desc"));

            searchedCondition();
            assertThat(sort.getValue()).isEqualTo(new SortSpec<>(ItemSortField.UNIT_PRICE, Sort.Direction.DESC));
            assertThat(page.getValue()).isEqualTo(PageRequest.of(2, 20));
        }

        @Test
        @DisplayName("대분류만 지정하면 대분류로 거른다")
        void filtersByRootOnly() {
            given(categoryService.findCategory(1L)).willReturn(engine);
            givenSearchReturns(List.of());

            itemService.getItems(searchRequest(1L, null));

            assertThat(searchedCondition().categoryId()).isEqualTo(1L);
        }

        @Test
        @DisplayName("대분류와 그 아래 중분류를 함께 지정하면 중분류로 거른다")
        void filtersByChildUnderRoot() {
            given(categoryService.findCategory(1L)).willReturn(engine);
            given(categoryService.findCategory(11L)).willReturn(filter);
            givenSearchReturns(List.of());

            itemService.getItems(searchRequest(1L, 11L));

            assertThat(searchedCondition().categoryId()).isEqualTo(11L);
        }

        @Test
        @DisplayName("대분류와 분류에 같은 대분류를 지정하면 그 대분류로 거른다")
        void filtersBySameRootAndCategory() {
            given(categoryService.findCategory(1L)).willReturn(engine);
            givenSearchReturns(List.of());

            itemService.getItems(searchRequest(1L, 1L));

            assertThat(searchedCondition().categoryId()).isEqualTo(1L);
        }

        @Test
        @DisplayName("대분류 필터에 중분류를 넣으면 ITEM_SEARCH_ROOT_NOT_TOP_LEVEL이고 검색하지 않는다")
        void failsWhenRootIsNotTopLevel() {
            given(categoryService.findCategory(11L)).willReturn(filter);

            Throwable thrown = catchThrowable(() -> itemService.getItems(searchRequest(11L, null)));

            assertErrorCode(thrown, ItemErrorCode.ITEM_SEARCH_ROOT_NOT_TOP_LEVEL);
            verify(itemRepository, never()).search(any(), any(), any());
        }

        @Test
        @DisplayName("분류가 지정한 대분류에 속하지 않으면 ITEM_SEARCH_CATEGORY_MISMATCH이고 검색하지 않는다")
        void failsWhenCategoryNotUnderRoot() {
            given(categoryService.findCategory(2L)).willReturn(brake);
            given(categoryService.findCategory(11L)).willReturn(filter);

            Throwable thrown = catchThrowable(() -> itemService.getItems(searchRequest(2L, 11L)));

            assertErrorCode(thrown, ItemErrorCode.ITEM_SEARCH_CATEGORY_MISMATCH);
            verify(itemRepository, never()).search(any(), any(), any());
        }

        @Test
        @DisplayName("없는 분류로 거르면 분류 서비스의 CATEGORY_NOT_FOUND를 그대로 던진다")
        void propagatesCategoryNotFound() {
            CategoryException notFound = new CategoryException(CategoryErrorCode.CATEGORY_NOT_FOUND);
            given(categoryService.findCategory(99L)).willThrow(notFound);

            assertThatThrownBy(() -> itemService.getItems(searchRequest(null, 99L))).isSameAs(notFound);
        }
    }

    @Test
    @DisplayName("활성 부품 수를 반환한다")
    void countActiveItems() {
        given(itemRepository.countByActiveTrue()).willReturn(40L);

        ItemActiveCountInternalResponse result = itemService.countActiveItems();

        assertThat(result).isEqualTo(new ItemActiveCountInternalResponse(40));
    }

    @Nested
    @DisplayName("내부 부품 검색")
    class SearchActiveItems {

        @Test
        @DisplayName("활성 부품만 찾도록 조건을 만들고 찾은 부품을 분류 ID와 함께 반환한다")
        void searchesActiveItemsOnly() {
            given(categoryService.findCategory(1L)).willReturn(engine);
            given(categoryService.findCategory(11L)).willReturn(filter);
            given(itemRepository.searchAll(any())).willReturn(List.of(itemWithId(100L, filter, "EN-FLT-001")));

            List<ItemInternalSearchResponse> result = itemService.searchActiveItems(
                    new ItemInternalSearchRequest("필터", 1L, 11L));

            verify(itemRepository).searchAll(new ItemSearchCondition("필터", 11L, true, null));
            assertThat(result).extracting(ItemInternalSearchResponse::sku, ItemInternalSearchResponse::categoryId)
                    .containsExactly(tuple("EN-FLT-001", 11L));
        }

        @Test
        @DisplayName("분류가 지정한 대분류에 속하지 않으면 ITEM_SEARCH_CATEGORY_MISMATCH이고 검색하지 않는다")
        void failsWhenCategoryNotUnderRoot() {
            given(categoryService.findCategory(2L)).willReturn(brake);
            given(categoryService.findCategory(11L)).willReturn(filter);

            Throwable thrown = catchThrowable(() -> itemService.searchActiveItems(
                    new ItemInternalSearchRequest(null, 2L, 11L)));

            assertErrorCode(thrown, ItemErrorCode.ITEM_SEARCH_CATEGORY_MISMATCH);
            verify(itemRepository, never()).searchAll(any());
        }
    }

    @Nested
    @DisplayName("부품 상세 조회")
    class GetItem {

        @Test
        @DisplayName("부품과 분류 경로를 반환한다")
        void returnsItem() {
            given(itemRepository.findById(100L)).willReturn(Optional.of(itemWithId(100L, filter, "EN-FLT-001")));

            ItemResponse result = itemService.getItem(100L);

            assertThat(result.sku()).isEqualTo("EN-FLT-001");
            assertThat(result.categoryPath()).containsExactly("엔진", "필터");
        }

        @Test
        @DisplayName("없는 부품이면 ITEM_NOT_FOUND다")
        void failsWhenNotFound() {
            given(itemRepository.findById(999L)).willReturn(Optional.empty());

            assertErrorCode(catchThrowable(() -> itemService.getItem(999L)), ItemErrorCode.ITEM_NOT_FOUND);
        }
    }

    @Nested
    @DisplayName("부품 등록")
    class CreateItem {

        @Test
        @DisplayName("요청 값으로 활성 부품을 저장한다")
        void createsActiveItem() {
            given(categoryService.findCategoryForShare(11L)).willReturn(filter);
            ArgumentCaptor<Item> saved = ArgumentCaptor.forClass(Item.class);
            given(itemRepository.saveAndFlush(saved.capture())).willAnswer(invocation -> {
                Item savedItem = invocation.getArgument(0);
                ReflectionTestUtils.setField(savedItem, "id", 7L);
                return savedItem;
            });

            ItemSummaryResponse result = itemService.createItem(createRequest("EN-FLT-001", 11L));

            Item item = saved.getValue();
            verify(applicationEventPublisher).publishEvent(
                    new ItemSnapshotChangedEvent(new ItemSnapshot(7L, "EN-FLT-001", "오일필터", 11L, 10L, true, 0L)));
            assertThat(item.getCategory()).isSameAs(filter);
            assertThat(item.getSku()).isEqualTo("EN-FLT-001");
            assertThat(item.getName()).isEqualTo("오일필터");
            assertThat(item.getDescription()).isEqualTo("교체 주기 1만km");
            assertThat(item.getUnit()).isEqualTo(ItemUnit.EA);
            assertThat(item.getSafetyQuantity()).isEqualTo(10);
            assertThat(item.getUnitPrice()).isEqualTo(3_000);
            assertThat(result.active()).isTrue();
            assertThat(result.categoryPath()).containsExactly("엔진", "필터");
        }

        @Test
        @DisplayName("중분류가 없는 대분류에는 등록할 수 있다")
        void allowsTopLevelWithoutChildren() {
            given(categoryService.findCategoryForShare(2L)).willReturn(brake);
            given(categoryService.hasChildren(2L)).willReturn(false);
            given(itemRepository.saveAndFlush(any())).willAnswer(invocation -> {
                Item savedItem = invocation.getArgument(0);
                ReflectionTestUtils.setField(savedItem, "id", 8L);
                return savedItem;
            });

            ItemSummaryResponse result = itemService.createItem(createRequest("BR-PAD-001", 2L));

            assertThat(result.categoryId()).isEqualTo(2L);
        }

        @Test
        @DisplayName("중분류가 있는 대분류에 등록하면 ITEM_CATEGORY_NOT_LEAF이고 저장하지 않는다")
        void failsWhenCategoryHasChildren() {
            given(categoryService.findCategoryForShare(1L)).willReturn(engine);
            given(categoryService.hasChildren(1L)).willReturn(true);

            Throwable thrown = catchThrowable(() -> itemService.createItem(createRequest("EN-000-001", 1L)));

            assertErrorCode(thrown, ItemErrorCode.ITEM_CATEGORY_NOT_LEAF);
            verify(itemRepository, never()).saveAndFlush(any());
        }

        @Test
        @DisplayName("이미 있는 부품 코드면 ITEM_SKU_DUPLICATE이고 저장하지 않는다")
        void failsWhenSkuExists() {
            given(categoryService.findCategoryForShare(11L)).willReturn(filter);
            given(itemRepository.existsBySku("EN-FLT-001")).willReturn(true);

            Throwable thrown = catchThrowable(() -> itemService.createItem(createRequest("EN-FLT-001", 11L)));

            assertErrorCode(thrown, ItemErrorCode.ITEM_SKU_DUPLICATE);
            verify(itemRepository, never()).saveAndFlush(any());
        }

        @Test
        @DisplayName("사전 확인을 지나 부품 코드 UNIQUE 제약에 걸리면 ITEM_SKU_DUPLICATE다")
        void mapsUniqueViolationToDuplicate() {
            given(categoryService.findCategoryForShare(11L)).willReturn(filter);
            given(itemRepository.saveAndFlush(any())).willThrow(violationOf("uk_items_sku"));

            Throwable thrown = catchThrowable(() -> itemService.createItem(createRequest("EN-FLT-001", 11L)));

            assertErrorCode(thrown, ItemErrorCode.ITEM_SKU_DUPLICATE);
        }

        @Test
        @DisplayName("다른 제약 위반은 바꾸지 않고 그대로 던진다")
        void rethrowsOtherViolations() {
            given(categoryService.findCategoryForShare(11L)).willReturn(filter);
            DataIntegrityViolationException other = violationOf("ck_items_unit_price");
            given(itemRepository.saveAndFlush(any())).willThrow(other);

            assertThatThrownBy(() -> itemService.createItem(createRequest("EN-FLT-001", 11L))).isSameAs(other);
        }

        private static DataIntegrityViolationException violationOf(String constraintName) {
            return new DataIntegrityViolationException("constraint violation",
                    new ConstraintViolationException("constraint violation", new SQLException(), constraintName));
        }
    }

    @Nested
    @DisplayName("부품 수정")
    class UpdateItem {

        @Test
        @DisplayName("요청 값으로 부품을 바꾸고 반영한다")
        void updatesItem() {
            Item item = itemWithId(100L, filter, "EN-FLT-001");
            given(itemRepository.findByIdForUpdate(100L)).willReturn(Optional.of(item));
            given(categoryService.findCategoryForShare(2L)).willReturn(brake);
            given(categoryService.hasChildren(2L)).willReturn(false);

            ItemSummaryResponse result = itemService.updateItem(100L, updateRequest(2L));

            assertThat(item.getCategory()).isSameAs(brake);
            assertThat(item.getName()).isEqualTo("엔진오일");
            assertThat(item.getUnitPrice()).isEqualTo(12_000);
            assertThat(item.getSku()).isEqualTo("EN-FLT-001");
            assertThat(result.categoryPath()).containsExactly("브레이크");
            verify(itemRepository).flush();
        }

        @Test
        @DisplayName("없는 부품이면 ITEM_NOT_FOUND다")
        void failsWhenNotFound() {
            given(itemRepository.findByIdForUpdate(999L)).willReturn(Optional.empty());

            assertErrorCode(catchThrowable(() -> itemService.updateItem(999L, updateRequest(11L))),
                    ItemErrorCode.ITEM_NOT_FOUND);
        }

        @Test
        @DisplayName("중분류가 있는 대분류로 옮기면 ITEM_CATEGORY_NOT_LEAF이고 바꾸지 않는다")
        void failsWhenCategoryHasChildren() {
            Item item = itemWithId(100L, filter, "EN-FLT-001");
            given(itemRepository.findByIdForUpdate(100L)).willReturn(Optional.of(item));
            given(categoryService.findCategoryForShare(1L)).willReturn(engine);
            given(categoryService.hasChildren(1L)).willReturn(true);

            Throwable thrown = catchThrowable(() -> itemService.updateItem(100L, updateRequest(1L)));

            assertErrorCode(thrown, ItemErrorCode.ITEM_CATEGORY_NOT_LEAF);
            assertThat(item.getCategory()).isSameAs(filter);
            assertThat(item.getName()).isEqualTo("오일필터");
        }
    }

    @Nested
    @DisplayName("부품 활성 상태 변경")
    class ChangeItemStatus {

        @Test
        @DisplayName("활성 상태를 바꾸고 반영한다")
        void changesStatus() {
            Item item = itemWithId(100L, filter, "EN-FLT-001");
            given(itemRepository.findByIdForUpdate(100L)).willReturn(Optional.of(item));

            ItemSummaryResponse result = itemService.changeItemStatus(100L, new ItemStatusUpdateRequest(false));

            assertThat(item.isActive()).isFalse();
            assertThat(result.active()).isFalse();
            verify(itemRepository).flush();
        }

        @Test
        @DisplayName("없는 부품이면 ITEM_NOT_FOUND다")
        void failsWhenNotFound() {
            given(itemRepository.findByIdForUpdate(999L)).willReturn(Optional.empty());

            assertErrorCode(catchThrowable(() -> itemService.changeItemStatus(999L, new ItemStatusUpdateRequest(false))),
                    ItemErrorCode.ITEM_NOT_FOUND);
        }
    }

    @Nested
    @DisplayName("내부 부품 일괄 조회")
    class GetItemsByIds {

        @Test
        @DisplayName("찾은 부품만 요청한 ID 순서로 반환하고 없는 ID는 빼며 비활성 부품도 포함한다")
        void returnsFoundItemsInRequestOrder() {
            Item first = itemWithId(20L, filter, "EN-FLT-020");
            first.changeActive(false);
            Item second = itemWithId(10L, filter, "EN-FLT-010", "8801234567890");
            given(itemRepository.findAllWithCategoryByIds(List.of(20L, 99L, 10L))).willReturn(List.of(second, first));

            List<ItemInternalResponse> items = itemService.getItemsByIds(List.of(20L, 99L, 10L));

            assertThat(items).extracting(ItemInternalResponse::id).containsExactly(20L, 10L);
            assertThat(items).extracting(ItemInternalResponse::active).containsExactly(false, true);
            assertThat(items.get(0).categoryPath()).containsExactly("엔진", "필터");
            assertThat(items).extracting(ItemInternalResponse::barcode).containsExactly(null, "8801234567890");
        }

        @Test
        @DisplayName("ID가 많으면 1000개씩 나눠 조회하고 결과를 요청 순서로 합친다")
        void queriesManyIdsInChunks() {
            List<Long> itemIds = LongStream.rangeClosed(1, 2_500).boxed().toList();
            Item last = itemWithId(2_500L, filter, "EN-FLT-2500");
            Item first = itemWithId(1L, filter, "EN-FLT-0001");
            given(itemRepository.findAllWithCategoryByIds(itemIds.subList(0, 1_000))).willReturn(List.of(first));
            given(itemRepository.findAllWithCategoryByIds(itemIds.subList(1_000, 2_000))).willReturn(List.of());
            given(itemRepository.findAllWithCategoryByIds(itemIds.subList(2_000, 2_500))).willReturn(List.of(last));

            List<ItemInternalResponse> items = itemService.getItemsByIds(itemIds);

            assertThat(items).extracting(ItemInternalResponse::id).containsExactly(1L, 2_500L);
            verify(itemRepository, times(3)).findAllWithCategoryByIds(any());
        }

        @Test
        @DisplayName("중복 ID는 처음 나온 순서대로 한 번만 조회한다")
        void queriesDuplicateIdsOnce() {
            Item item = itemWithId(10L, filter, "EN-FLT-010");
            given(itemRepository.findAllWithCategoryByIds(List.of(10L, 99L))).willReturn(List.of(item));

            List<ItemInternalResponse> items = itemService.getItemsByIds(List.of(10L, 99L, 10L, 99L));

            assertThat(items).extracting(ItemInternalResponse::id).containsExactly(10L);
        }
    }
}
