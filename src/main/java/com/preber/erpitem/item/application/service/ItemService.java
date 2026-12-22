package com.preber.erpitem.item.application.service;

import com.preber.erpcommon.web.request.PageRequestFactory;
import com.preber.erpcommon.web.request.SortParser;
import com.preber.erpcommon.web.request.SortSpec;
import com.preber.erpcommon.web.response.PageResponse;
import com.preber.erpitem.category.application.service.CategoryService;
import com.preber.erpitem.category.domain.model.Category;
import com.preber.erpitem.global.jpa.ConstraintViolations;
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
import com.preber.erpitem.item.domain.repository.ItemRepository;
import com.preber.erpitem.item.domain.repository.ItemSearchCondition;
import com.preber.erpitem.item.domain.repository.ItemSortField;
import com.preber.erpitem.item.exception.ItemErrorCode;
import com.preber.erpitem.item.exception.ItemException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ItemService {

    private static final String ITEM_SKU_UNIQUE_CONSTRAINT = "uk_items_sku";

    // SQL 한 건의 IN 절에 전달할 부품 ID 수를 제한한다.
    private static final int ID_QUERY_CHUNK_SIZE = 1000;

    private final ItemRepository itemRepository;
    private final CategoryService categoryService;
    private final ApplicationEventPublisher applicationEventPublisher;

    public PageResponse<ItemSummaryResponse> getItems(ItemSearchRequest request) {
        SortSpec<ItemSortField> sort = SortParser.parse(request.sort(), ItemSortField.class, ItemSortField.NAME);
        PageRequest page = PageRequestFactory.of(request.page(), request.size());
        ItemSearchCondition condition = new ItemSearchCondition(
                request.keyword(), categoryFilterOf(request.rootCategoryId(), request.categoryId()), request.active(), request.unit());

        Page<ItemSummaryResponse> items = itemRepository.search(condition, sort, page)
                .map(ItemSummaryResponse::from);

        return PageResponse.from(items);
    }

    public ItemActiveCountInternalResponse countActiveItems() {
        return ItemActiveCountInternalResponse.of(itemRepository.countByActiveTrue());
    }

    // 내부 검색. Inventory가 재고 기준으로 정렬하고 나누므로 활성 부품 전체를 페이지 없이 돌려준다.
    public List<ItemInternalSearchResponse> searchActiveItems(ItemInternalSearchRequest request) {
        ItemSearchCondition condition = new ItemSearchCondition(
                request.keyword(), categoryFilterOf(request.rootCategoryId(), request.categoryId()), true, null);

        List<Item> items = itemRepository.searchAll(condition);

        return ItemInternalSearchResponse.from(items);
    }

    public ItemResponse getItem(Long itemId) {
        return ItemResponse.from(findItem(itemId));
    }

    // 내부 ID 목록 조회. 찾은 부품만 요청한 id 순서로 돌려주고, 없는 id는 빠진다. 중복 id는 한 번만 담는다.
    public List<ItemInternalResponse> getItemsByIds(List<Long> itemIds) {
        List<Long> distinctIds = itemIds.stream().distinct().toList();
        Map<Long, Item> itemsById = new HashMap<>();
        for (int from = 0; from < distinctIds.size(); from += ID_QUERY_CHUNK_SIZE) {
            List<Long> chunk = distinctIds.subList(from, Math.min(from + ID_QUERY_CHUNK_SIZE, distinctIds.size()));
            itemRepository.findAllWithCategoryByIds(chunk).forEach(item -> itemsById.put(item.getId(), item));
        }

        return distinctIds.stream()
                .filter(itemsById::containsKey)
                .map(itemId -> ItemInternalResponse.from(itemsById.get(itemId)))
                .toList();
    }

    @Transactional
    public ItemSummaryResponse createItem(ItemCreateRequest request) {
        Category category = leafCategoryOf(request.categoryId());
        if (itemRepository.existsBySku(request.sku())) {
            throw new ItemException(ItemErrorCode.ITEM_SKU_DUPLICATE);
        }
        Item item = Item.builder()
                .category(category)
                .sku(request.sku())
                .name(request.name())
                .description(request.description())
                .unit(request.unit())
                .unitPrice(request.unitPrice())
                .safetyQuantity(request.safetyQuantity())
                .build();

        try {
            itemRepository.saveAndFlush(item);
        } catch (DataIntegrityViolationException exception) { // 동시에 같은 부품 코드로 등록하면 사전 확인을 지나치더라도 DB UNIQUE 제약이 막는다.
            if (ConstraintViolations.isViolationOf(exception, ITEM_SKU_UNIQUE_CONSTRAINT)) {
                throw new ItemException(ItemErrorCode.ITEM_SKU_DUPLICATE);
            }
            throw exception;
        }
        publishSnapshotChanged(item);
        return ItemSummaryResponse.from(item);
    }

    @Transactional
    public ItemSummaryResponse updateItem(Long itemId, ItemUpdateRequest request) {
        Item item = findItemForUpdate(itemId);
        Category category = leafCategoryOf(request.categoryId());
        long previousVersion = item.getSnapshotVersion();

        item.update(category, request.name(), request.description(), request.unit(),
                request.unitPrice(), request.safetyQuantity());
        itemRepository.flush();
        if (item.getSnapshotVersion() != previousVersion) {
            publishSnapshotChanged(item);
        }
        return ItemSummaryResponse.from(item);
    }

    @Transactional
    public ItemSummaryResponse changeItemStatus(Long itemId, ItemStatusUpdateRequest request) {
        Item item = findItemForUpdate(itemId);
        long previousVersion = item.getSnapshotVersion();
        item.changeActive(request.active());
        itemRepository.flush();
        if (item.getSnapshotVersion() != previousVersion) {
            publishSnapshotChanged(item);
        }
        return ItemSummaryResponse.from(item);
    }

    // flush로 올라간 버전을 담아 발행하고, Inventory 전송은 커밋 후 리스너가 한다.
    private void publishSnapshotChanged(Item item) {
        applicationEventPublisher.publishEvent(new ItemSnapshotChangedEvent(ItemSnapshot.from(item)));
    }

    private Item findItem(Long itemId) {
        return itemRepository.findById(itemId).orElseThrow(() -> new ItemException(ItemErrorCode.ITEM_NOT_FOUND));
    }

    /**
     * 바꿀 부품을 쓰기 락으로 읽는다. Hibernate는 바꾸지 않은 열도 UPDATE에 넣으므로,
     * 잠그지 않으면 정보 수정과 활성 상태 변경이 겹칠 때 나중 요청이 앞 요청의 변경을 이전 값으로 되돌린다.
     */
    private Item findItemForUpdate(Long itemId) {
        return itemRepository.findByIdForUpdate(itemId)
                .orElseThrow(() -> new ItemException(ItemErrorCode.ITEM_NOT_FOUND));
    }

    /** 부품은 중분류, 또는 중분류가 없는 대분류에만 직접 소속될 수 있다. */
    private Category leafCategoryOf(Long categoryId) {
        // 확인부터 커밋까지 이 분류 아래에 하위 분류가 생기지 않도록 분류를 공유 락으로 읽는다.
        Category category = categoryService.findCategoryForShare(categoryId);

        if (category.isTopLevel() && categoryService.hasChildren(categoryId)) {
            throw new ItemException(ItemErrorCode.ITEM_CATEGORY_NOT_LEAF);
        }

        return category;
    }

    /** 걸러낼 분류 ID. 대분류와 분류가 함께 오면 분류가 그 대분류에 속해야 하고, 분류 기준으로 거른다. 필터가 없으면 null. */
    private Long categoryFilterOf(Long rootCategoryId, Long categoryId) {
        if (rootCategoryId != null && !categoryService.findCategory(rootCategoryId).isTopLevel()) {
            throw new ItemException(ItemErrorCode.ITEM_SEARCH_ROOT_NOT_TOP_LEVEL);
        }

        if (categoryId == null) {
            return rootCategoryId;
        }

        Category category = categoryService.findCategory(categoryId);

        if (rootCategoryId != null
                && !rootCategoryId.equals(category.getId())
                && !rootCategoryId.equals(category.getParentCategoryId())) {
            throw new ItemException(ItemErrorCode.ITEM_SEARCH_CATEGORY_MISMATCH);
        }
        return categoryId;
    }
}
