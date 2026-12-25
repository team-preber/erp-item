package com.preber.erpitem.item.application.event;

import com.preber.erpcommon.kafka.event.EventEnvelope;
import com.preber.erpcommon.outbox.OutboxEventWriter;
import com.preber.erpitem.item.domain.model.Item;
import java.time.Clock;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/** 부품 이벤트를 부품 변경과 같은 트랜잭션에 저장한다. Kafka 발행은 커밋 뒤 공통 모듈이 한다. */
@Component
@RequiredArgsConstructor
public class ItemEventWriter {

    private static final String TOPIC = "erp.item.events";
    private static final String AGGREGATE_TYPE = "Item";

    private final OutboxEventWriter outbox;
    private final Clock clock;

    public void created(Item item) {
        write("ItemCreated", item);
    }

    public void updated(Item item) {
        write("ItemUpdated", item);
    }

    public void activeChanged(Item item) {
        write(item.isActive() ? "ItemActivated" : "ItemDeactivated", item);
    }

    // 버전은 flush해야 올라가므로 flush한 뒤에 호출한다.
    private void write(String eventType, Item item) {
        outbox.write(TOPIC, EventEnvelope.event(eventType, 1, AGGREGATE_TYPE, item.getId(),
                item.getSnapshotVersion(), ItemEventPayload.from(item), clock.instant()));
    }
}
