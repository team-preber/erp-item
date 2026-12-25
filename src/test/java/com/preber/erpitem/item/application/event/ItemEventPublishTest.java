package com.preber.erpitem.item.application.event;

import static com.preber.erpitem.category.domain.fixture.CategoryFixture.category;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import com.preber.erpcommon.testsupport.container.EnableKafkaTestContainer;
import com.preber.erpcommon.testsupport.container.EnablePostgresTestContainer;
import com.preber.erpitem.category.domain.repository.CategoryRepository;
import com.preber.erpitem.item.api.dto.request.ItemCreateRequest;
import com.preber.erpitem.item.application.service.ItemService;
import com.preber.erpitem.item.domain.model.ItemUnit;
import java.time.Duration;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.apache.kafka.clients.consumer.Consumer;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.kafka.core.ConsumerFactory;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** 저장한 부품 이벤트가 실제 Kafka로 나가는지 검증한다. */
@SpringBootTest(properties = {"erp.outbox.relay.enabled=true", "erp.outbox.poll-interval=100ms"})
@EnablePostgresTestContainer
@EnableKafkaTestContainer
class ItemEventPublishTest {

    @Autowired
    private ItemService itemService;
    @Autowired
    private CategoryRepository categoryRepository;
    @Autowired
    private ConsumerFactory<String, byte[]> consumerFactory;
    @Autowired
    private JsonMapper jsonMapper;

    @Test
    @DisplayName("부품을 등록하면 부품 ID를 키로 erp.item.events에 발행한다")
    void publishesToKafka() {
        String code = "T-" + UUID.randomUUID().toString().substring(0, 8);
        Long categoryId = categoryRepository.save(category(null, code, "부품")).getId();

        long itemId = itemService.createItem(
                new ItemCreateRequest(code, "오일필터", categoryId, null, ItemUnit.EA, 10L, 3000L)).id();

        JsonNode event = jsonMapper.readTree(awaitRecord("Item:" + itemId).value());
        assertThat(event.path("eventType").asString()).isEqualTo("ItemCreated");
        assertThat(event.path("aggregateId").asLong()).isEqualTo(itemId);
        assertThat(event.path("aggregateVersion").asLong()).isZero();
        assertThat(event.path("payload").path("sku").asString()).isEqualTo(code);
    }

    private ConsumerRecord<String, byte[]> awaitRecord(String key) {
        try (Consumer<String, byte[]> consumer = consumerFactory.createConsumer("item-event-check", null)) {
            consumer.subscribe(List.of("erp.item.events"));
            return await().pollInSameThread().atMost(Duration.ofSeconds(20)).until(() -> {
                for (ConsumerRecord<String, byte[]> record : consumer.poll(Duration.ofMillis(500))) {
                    if (key.equals(record.key())) {
                        return record;
                    }
                }
                return null;
            }, Objects::nonNull);
        }
    }
}
