package com.preber.erpitem.item.application.snapshot;

import static com.preber.erpitem.category.domain.fixture.CategoryFixture.category;
import static com.preber.erpitem.item.domain.fixture.ItemFixture.item;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import com.preber.erpcommon.testsupport.container.EnablePostgresTestContainer;
import com.preber.erpcommon.web.exception.BusinessException;
import com.preber.erpcommon.web.response.ErpResponse;
import com.preber.erpitem.category.domain.model.Category;
import com.preber.erpitem.category.domain.repository.CategoryRepository;
import com.preber.erpitem.item.api.dto.request.ItemCreateRequest;
import com.preber.erpitem.item.api.dto.request.ItemStatusUpdateRequest;
import com.preber.erpitem.item.api.dto.request.ItemUpdateRequest;
import com.preber.erpitem.item.application.service.ItemService;
import com.preber.erpitem.item.domain.model.Item;
import com.preber.erpitem.item.domain.model.ItemUnit;
import com.preber.erpitem.item.domain.repository.ItemRepository;
import com.preber.erpitem.item.exception.ItemErrorCode;
import com.preber.erpitem.item.infra.client.inventory.ItemSnapshotClient;
import feign.FeignException;
import feign.Request;
import feign.Response;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

@SpringBootTest
@EnablePostgresTestContainer
class ItemSnapshotSyncIntegrationTest {

    @Autowired
    private ItemService itemService;

    @Autowired
    private ItemRepository itemRepository;

    @Autowired
    private CategoryRepository categoryRepository;

    @Autowired
    private ItemSnapshotFullSyncService itemSnapshotFullSyncService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @MockitoBean
    private ItemSnapshotClient inventoryClient;

    private Category category;

    @BeforeEach
    void setUp() {
        category = categoryRepository.save(category(null, uniqueCode(), "부품"));
    }

    @AfterEach
    void tearDown() {
        jdbcTemplate.update("DELETE FROM items WHERE category_id = ?", category.getId());
        categoryRepository.deleteById(category.getId());
    }

    @Test
    @DisplayName("등록, 정보 수정 및 활성 변경은 같은 요청 안에서 최신 부품 정보를 Inventory에 보내고 바뀐 것이 없으면 보내지 않는다")
    void syncsChangesWithinRequest() {
        List<ItemSnapshot> sent = new CopyOnWriteArrayList<>();
        List<String> threads = new CopyOnWriteArrayList<>();
        given(inventoryClient.sync(any())).willAnswer(invocation -> {
            ItemSnapshotClient.BatchRequest request = invocation.getArgument(0);
            sent.addAll(request.items());
            threads.add(Thread.currentThread().getName());
            return ErpResponse.ok((long) request.items().size());
        });

        long itemId = createItem(uniqueCode());
        itemService.updateItem(itemId, updateRequest());
        itemService.changeItemStatus(itemId, new ItemStatusUpdateRequest(false));
        itemService.changeItemStatus(itemId, new ItemStatusUpdateRequest(false));

        assertThat(sent).containsExactly(
                new ItemSnapshot(itemId, "오일필터", 10L, true, 0L),
                new ItemSnapshot(itemId, "에어필터", 20L, true, 1L),
                new ItemSnapshot(itemId, "에어필터", 20L, false, 2L));
        assertThat(threads).containsOnly(Thread.currentThread().getName());
    }

    @Test
    @DisplayName("Inventory 동기화에 실패하면 부품 등록을 롤백하고 INVENTORY_SERVICE_UNAVAILABLE이다")
    void rollsBackCreateWhenSyncFails() {
        given(inventoryClient.sync(any())).willThrow(serverError());
        String sku = uniqueCode();

        assertThatThrownBy(() -> createItem(sku))
                .isInstanceOf(BusinessException.class)
                .extracting(exception -> ((BusinessException) exception).getErrorCode())
                .isEqualTo(ItemErrorCode.INVENTORY_SERVICE_UNAVAILABLE);
        assertThat(itemRepository.existsBySku(sku)).isFalse();
    }

    @Test
    @DisplayName("Inventory 동기화에 실패하면 부품 수정과 활성 변경을 롤백한다")
    void rollsBackUpdateWhenSyncFails() {
        given(inventoryClient.sync(any())).willReturn(ErpResponse.ok(1L));
        long itemId = createItem(uniqueCode());
        given(inventoryClient.sync(any())).willReturn(null);

        assertThatThrownBy(() -> itemService.updateItem(itemId, updateRequest()))
                .isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> itemService.changeItemStatus(itemId, new ItemStatusUpdateRequest(false)))
                .isInstanceOf(BusinessException.class);

        Item saved = itemRepository.findById(itemId).orElseThrow();
        assertThat(saved.getName()).isEqualTo("오일필터");
        assertThat(saved.isActive()).isTrue();
        assertThat(saved.getSnapshotVersion()).isZero();
    }

    @Test
    @DisplayName("전체 동기화는 비활성 부품도 포함하고 반복 실행해도 같은 값을 보낸다")
    void syncsAllExistingItems() {
        Item active = itemRepository.saveAndFlush(item(category, uniqueCode()));
        Item inactive = item(category, uniqueCode());
        inactive.changeActive(false);
        itemRepository.saveAndFlush(inactive);
        given(inventoryClient.sync(any())).willReturn(ErpResponse.ok(2L));

        assertThat(itemSnapshotFullSyncService.syncAll()).isEqualTo(2L);
        assertThat(itemSnapshotFullSyncService.syncAll()).isEqualTo(2L);

        verify(inventoryClient, times(2)).sync(new ItemSnapshotClient.BatchRequest(List.of(
                ItemSnapshot.from(active), ItemSnapshot.from(inactive))));
    }

    @Test
    @DisplayName("전체 동기화는 1,000건 경계를 넘어 원본의 ID와 값 전체를 보낸다")
    void syncsMultipleKeysetPages() {
        jdbcTemplate.update("""
                INSERT INTO items (category_id, sku, name, unit, unit_price, safety_quantity, active, created_at, updated_at)
                SELECT ?, 'BOOT-' || n, '부품-' || n, 'EA', 0, n, n % 2 = 0, now(), now()
                FROM generate_series(1, 1001) AS n
                """, category.getId());
        given(inventoryClient.sync(any())).willAnswer(invocation -> {
            ItemSnapshotClient.BatchRequest request = invocation.getArgument(0);
            return ErpResponse.ok((long) request.items().size());
        });

        assertThat(itemSnapshotFullSyncService.syncAll()).isEqualTo(1001L);

        ArgumentCaptor<ItemSnapshotClient.BatchRequest> captor = ArgumentCaptor.forClass(ItemSnapshotClient.BatchRequest.class);
        verify(inventoryClient, times(2)).sync(captor.capture());
        assertThat(captor.getAllValues()).extracting(batch -> batch.items().size()).containsExactly(1000, 1);
        assertThat(captor.getAllValues().stream().flatMap(batch -> batch.items().stream()).toList())
                .containsExactlyInAnyOrderElementsOf(itemRepository.findAll().stream().map(ItemSnapshot::from).toList());
    }

    private long createItem(String sku) {
        return itemService.createItem(new ItemCreateRequest(sku, "오일필터", category.getId(), null, ItemUnit.EA, 10L, 3000L)).id();
    }

    private ItemUpdateRequest updateRequest() {
        return new ItemUpdateRequest("에어필터", category.getId(), null, ItemUnit.EA, 20L, 3000L);
    }

    private static FeignException serverError() {
        Request request = Request.create(Request.HttpMethod.POST, "/internal/v1/item-snapshots/batch", Map.of(), null,
                StandardCharsets.UTF_8, null);
        return FeignException.errorStatus("sync", Response.builder().status(500).request(request).headers(Map.of()).build());
    }

    private static String uniqueCode() {
        return "T-" + UUID.randomUUID().toString().substring(0, 8);
    }
}
