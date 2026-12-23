package com.preber.erpitem.item.application.snapshot;

import static com.preber.erpitem.category.domain.fixture.CategoryFixture.category;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import com.preber.erpcommon.testsupport.container.EnablePostgresTestContainer;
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
import com.preber.erpitem.item.infra.client.inventory.ItemSnapshotClient;
import com.preber.erpitem.item.infra.client.inventory.dto.request.ItemSnapshotBatchRequest;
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
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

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
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private PlatformTransactionManager transactionManager;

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
    @DisplayName("등록, 정보 수정 및 활성 변경은 커밋 후 같은 스레드에서 최신 부품 정보를 Inventory에 보내고 바뀐 것이 없으면 보내지 않는다")
    void syncsChangesAfterCommit() {
        List<ItemSnapshot> sent = new CopyOnWriteArrayList<>();
        List<String> threads = new CopyOnWriteArrayList<>();
        given(inventoryClient.sync(any())).willAnswer(invocation -> {
            ItemSnapshotBatchRequest request = invocation.getArgument(0);
            sent.addAll(request.items());
            threads.add(Thread.currentThread().getName());
            return ErpResponse.ok((long) request.items().size());
        });

        String sku = uniqueCode();
        long itemId = createItem(sku);
        itemService.updateItem(itemId, updateRequest());
        itemService.changeItemStatus(itemId, new ItemStatusUpdateRequest(false));
        itemService.changeItemStatus(itemId, new ItemStatusUpdateRequest(false));

        assertThat(sent).containsExactly(
                snapshot(itemId, sku, "오일필터", 10L, true, 0L),
                snapshot(itemId, sku, "에어필터", 20L, true, 1L),
                snapshot(itemId, sku, "에어필터", 20L, false, 2L));
        assertThat(threads).containsOnly(Thread.currentThread().getName());
    }

    @Test
    @DisplayName("Inventory 동기화에 실패해도 커밋된 부품 등록, 수정, 활성 변경은 유지한다")
    void keepsCommittedChangesWhenSyncFails() {
        given(inventoryClient.sync(any())).willThrow(serverError());
        String sku = uniqueCode();

        long itemId = createItem(sku);
        itemService.updateItem(itemId, updateRequest());
        itemService.changeItemStatus(itemId, new ItemStatusUpdateRequest(false));

        Item saved = itemRepository.findById(itemId).orElseThrow();
        assertThat(saved.getName()).isEqualTo("에어필터");
        assertThat(saved.isActive()).isFalse();
        assertThat(saved.getSnapshotVersion()).isEqualTo(2L);
        verify(inventoryClient, times(3)).sync(any());
    }

    @Test
    @DisplayName("부품 변경 트랜잭션이 롤백되면 Inventory에 보내지 않는다")
    void doesNotSyncWhenTransactionRollsBack() {
        given(inventoryClient.sync(any())).willReturn(ErpResponse.ok(1L));
        long itemId = createItem(uniqueCode());
        clearInvocations(inventoryClient);

        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            itemService.updateItem(itemId, updateRequest());
            status.setRollbackOnly();
        });

        verify(inventoryClient, never()).sync(any());
        assertThat(itemRepository.findById(itemId).orElseThrow().getName()).isEqualTo("오일필터");
    }

    private ItemSnapshot snapshot(long itemId, String sku, String name, long safetyQuantity, boolean active, long version) {
        return new ItemSnapshot(itemId, sku, name, category.getId(), safetyQuantity, active, version);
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
