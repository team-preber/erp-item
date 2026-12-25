package com.preber.erpitem.item.application.event;

import static com.preber.erpitem.category.domain.fixture.CategoryFixture.category;
import static org.assertj.core.api.Assertions.assertThat;

import com.preber.erpcommon.testsupport.container.EnablePostgresTestContainer;
import com.preber.erpitem.category.domain.model.Category;
import com.preber.erpitem.category.domain.repository.CategoryRepository;
import com.preber.erpitem.item.api.dto.request.ItemCreateRequest;
import com.preber.erpitem.item.api.dto.request.ItemStatusUpdateRequest;
import com.preber.erpitem.item.api.dto.request.ItemUpdateRequest;
import com.preber.erpitem.item.application.service.ItemService;
import com.preber.erpitem.item.domain.model.ItemUnit;
import com.preber.erpitem.item.domain.repository.ItemRepository;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.json.JsonMapper;

/** 부품 변경과 이벤트가 한 트랜잭션으로 Outbox에 저장되는지 실제 DB로 검증한다. */
@SpringBootTest
@EnablePostgresTestContainer
class ItemEventOutboxIntegrationTest {

    @Autowired
    private ItemService itemService;
    @Autowired
    private ItemRepository itemRepository;
    @Autowired
    private CategoryRepository categoryRepository;
    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private JsonMapper jsonMapper;
    @Autowired
    private PlatformTransactionManager transactionManager;

    private Category category;

    @BeforeEach
    void setUp() {
        category = categoryRepository.save(category(null, uniqueCode(), "부품"));
    }

    @AfterEach
    void tearDown() {
        jdbc.update("DELETE FROM outbox_events WHERE aggregate_id IN (SELECT id FROM items WHERE category_id = ?)",
                category.getId());
        jdbc.update("DELETE FROM items WHERE category_id = ?", category.getId());
        categoryRepository.deleteById(category.getId());
    }

    @Test
    @DisplayName("등록, 수정, 활성 변경마다 변경 후 전체 값과 버전을 담은 이벤트를 저장한다")
    void storesEventPerChange() {
        String sku = uniqueCode();
        long itemId = createItem(sku);
        itemService.updateItem(itemId, updateRequest());
        itemService.changeItemStatus(itemId, new ItemStatusUpdateRequest(false));
        itemService.changeItemStatus(itemId, new ItemStatusUpdateRequest(true));

        assertThat(events(itemId)).containsExactly(
                new StoredEvent("erp.item.events", "Item", "ItemCreated", 0, payload(sku, "오일필터", 10, true)),
                new StoredEvent("erp.item.events", "Item", "ItemUpdated", 1, payload(sku, "에어필터", 20, true)),
                new StoredEvent("erp.item.events", "Item", "ItemDeactivated", 2, payload(sku, "에어필터", 20, false)),
                new StoredEvent("erp.item.events", "Item", "ItemActivated", 3, payload(sku, "에어필터", 20, true)));
    }

    @Test
    @DisplayName("바뀐 값이 없으면 이벤트를 저장하지 않는다")
    void storesNothingWhenUnchanged() {
        long itemId = createItem(uniqueCode());
        itemService.updateItem(itemId, updateRequest());

        itemService.updateItem(itemId, updateRequest());
        itemService.changeItemStatus(itemId, new ItemStatusUpdateRequest(true));

        assertThat(events(itemId)).extracting(StoredEvent::eventType).containsExactly("ItemCreated", "ItemUpdated");
    }

    @Test
    @DisplayName("부품 변경 트랜잭션이 롤백되면 이벤트도 남지 않는다")
    void rollsBackTogether() {
        long itemId = createItem(uniqueCode());

        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            itemService.updateItem(itemId, updateRequest());
            status.setRollbackOnly();
        });

        assertThat(itemRepository.findById(itemId).orElseThrow().getName()).isEqualTo("오일필터");
        assertThat(events(itemId)).extracting(StoredEvent::eventType).containsExactly("ItemCreated");
    }

    @Test
    @DisplayName("초기 적재 SQL은 비활성 부품까지 현재 값과 버전으로 이벤트를 저장한다")
    void seedsCurrentItems() throws Exception {
        String sku = uniqueCode();
        long itemId = createItem(sku);
        itemService.changeItemStatus(itemId, new ItemStatusUpdateRequest(false));
        jdbc.update("DELETE FROM outbox_events WHERE aggregate_id = ?", itemId);
        String seed = new ClassPathResource("db/migration/V4__seed_item_snapshot_events.sql")
                .getContentAsString(StandardCharsets.UTF_8);

        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            jdbc.execute(seed);

            assertThat(events(itemId)).containsExactly(
                    new StoredEvent("erp.item.events", "Item", "ItemUpdated", 1, payload(sku, "오일필터", 10, false)));
            status.setRollbackOnly();
        });
    }

    private List<StoredEvent> events(long itemId) {
        return jdbc.query("""
                SELECT topic, aggregate_type, event_type, aggregate_version, payload
                FROM outbox_events WHERE aggregate_id = ? ORDER BY id
                """, (row, index) -> new StoredEvent(row.getString("topic"), row.getString("aggregate_type"),
                row.getString("event_type"), row.getLong("aggregate_version"),
                jsonMapper.readValue(row.getString("payload"), Map.class)), itemId);
    }

    // Inventory의 ItemEventPayload가 읽는 필드와 같아야 한다.
    private Map<String, Object> payload(String sku, String name, int safetyQuantity, boolean active) {
        return Map.of("sku", sku, "itemName", name, "categoryId", category.getId().intValue(),
                "safetyQuantity", safetyQuantity, "active", active);
    }

    private long createItem(String sku) {
        return itemService.createItem(
                new ItemCreateRequest(sku, "오일필터", category.getId(), null, ItemUnit.EA, 10L, 3000L)).id();
    }

    private ItemUpdateRequest updateRequest() {
        return new ItemUpdateRequest("에어필터", category.getId(), null, ItemUnit.EA, 20L, 3000L);
    }

    private static String uniqueCode() {
        return "T-" + UUID.randomUUID().toString().substring(0, 8);
    }

    private record StoredEvent(String topic, String aggregateType, String eventType, long version,
                               Map<?, ?> payload) {
    }
}
