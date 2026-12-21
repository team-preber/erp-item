package com.preber.erpitem.item.application.service;

import static com.preber.erpitem.category.domain.fixture.CategoryFixture.category;
import static com.preber.erpitem.item.domain.fixture.ItemFixture.item;
import static org.assertj.core.api.Assertions.assertThat;

import com.preber.erpcommon.testsupport.container.EnablePostgresTestContainer;
import com.preber.erpcommon.web.response.PageResponse;
import com.preber.erpitem.category.domain.model.Category;
import com.preber.erpitem.category.domain.repository.CategoryRepository;
import com.preber.erpitem.item.api.dto.request.ItemCreateRequest;
import com.preber.erpitem.item.api.dto.request.ItemSearchRequest;
import com.preber.erpitem.item.api.dto.request.ItemStatusUpdateRequest;
import com.preber.erpitem.item.api.dto.request.ItemUpdateRequest;
import com.preber.erpitem.item.api.dto.response.ItemResponse;
import com.preber.erpitem.item.api.dto.response.ItemSummaryResponse;
import com.preber.erpitem.item.application.snapshot.ItemSnapshotSyncService;
import com.preber.erpitem.item.domain.model.Item;
import com.preber.erpitem.item.domain.model.ItemUnit;
import com.preber.erpitem.item.domain.repository.ItemRepository;
import jakarta.persistence.EntityManager;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Transactional;

/** 부품 서비스가 실제 DB에 저장, 수정, 검색한 결과를 검증한다. */
@SpringBootTest
@EnablePostgresTestContainer
@Transactional
class ItemServiceIntegrationTest {

    // Inventory 없이 실행하므로 부품 스냅샷 동기화 호출을 막는다.
    @MockitoBean
    private ItemSnapshotSyncService itemSnapshotSyncService;

    @Autowired
    private ItemService itemService;

    @Autowired
    private ItemRepository itemRepository;

    @Autowired
    private CategoryRepository categoryRepository;

    @Autowired
    private EntityManager entityManager;

    private Category engine;
    private Category filter;
    private Category brake;

    @BeforeEach
    void setUp() {
        engine = categoryRepository.save(category(null, uniqueCode(), "엔진"));
        filter = categoryRepository.save(category(engine, uniqueCode(), "필터"));
        brake = categoryRepository.save(category(null, uniqueCode(), "브레이크"));

        entityManager.flush();
        entityManager.clear();
    }

    private static String uniqueCode() {
        return "T-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
    }

    @Test
    @DisplayName("등록한 부품은 활성 상태로 저장되고 등록, 수정 일시와 분류 경로를 함께 조회한다")
    void createsAndReadsItem() {
        String sku = uniqueCode();

        ItemSummaryResponse created = itemService.createItem(
                new ItemCreateRequest(sku, "  오일필터  ", filter.getId(), "교체 주기 1만km", ItemUnit.EA, 10L, 3_000L));
        entityManager.clear();

        ItemResponse found = itemService.getItem(created.id());
        assertThat(found.sku()).isEqualTo(sku);
        assertThat(found.name()).isEqualTo("오일필터");
        assertThat(found.categoryPath()).containsExactly("엔진", "필터");
        assertThat(found.active()).isTrue();
        assertThat(found.createdAt()).isNotNull();
        assertThat(found.updatedAt()).isNotNull();
    }

    @Test
    @DisplayName("부품을 수정하면 DB에 반영되고 부품 코드는 바뀌지 않는다")
    void updatesItem() {
        Item saved = itemRepository.saveAndFlush(item(filter, uniqueCode()));
        entityManager.clear();

        itemService.updateItem(saved.getId(),
                new ItemUpdateRequest("브레이크패드", brake.getId(), null, ItemUnit.SET, 5L, 50_000L));
        entityManager.clear();

        Item updated = itemRepository.findById(saved.getId()).orElseThrow();
        assertThat(updated.getName()).isEqualTo("브레이크패드");
        assertThat(updated.getCategory().getId()).isEqualTo(brake.getId());
        assertThat(updated.getUnit()).isEqualTo(ItemUnit.SET);
        assertThat(updated.getUnitPrice()).isEqualTo(50_000);
        assertThat(updated.getSku()).isEqualTo(saved.getSku());
    }

    @Test
    @DisplayName("활성 상태를 바꾸면 DB에 반영된다")
    void changesStatus() {
        Item saved = itemRepository.saveAndFlush(item(filter, uniqueCode()));
        entityManager.clear();

        itemService.changeItemStatus(saved.getId(), new ItemStatusUpdateRequest(false));
        entityManager.clear();

        assertThat(itemRepository.findById(saved.getId()).orElseThrow().isActive()).isFalse();
    }

    @Test
    @DisplayName("대분류와 그 아래 중분류로 검색하면 그 중분류의 부품만 찾는다")
    void searchesByRootAndChild() {
        Item inFilter = itemRepository.save(item(filter, uniqueCode()));
        itemRepository.save(item(brake, uniqueCode()));
        entityManager.flush();
        entityManager.clear();

        PageResponse<ItemSummaryResponse> result = itemService.getItems(
                new ItemSearchRequest(null, engine.getId(), filter.getId(), null, null, null, null, null));

        assertThat(result.getContent()).extracting(ItemSummaryResponse::id).containsExactly(inFilter.getId());
        assertThat(result.getTotalElements()).isEqualTo(1);
    }
}
