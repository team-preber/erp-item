-- 이미 있는 부품을 Inventory 스냅샷에 채운다. 같은 버전도 덮어쓰므로 비어 있던 부품 코드와 분류도 채워진다.
-- 어긋난 부품만 다시 보낼 때도 WHERE i.id IN (...)을 붙여 이 SQL을 쓴다.
-- payload 필드는 ItemEventPayload와 같아야 한다.
INSERT INTO outbox_events (event_id, aggregate_type, aggregate_id, aggregate_version, event_type, topic, payload)
SELECT gen_random_uuid(), 'Item', i.id, i.snapshot_version, 'ItemUpdated', 'erp.item.events',
       jsonb_build_object(
           'sku', i.sku,
           'itemName', i.name,
           'categoryId', i.category_id,
           'safetyQuantity', i.safety_quantity,
           'active', i.active)
FROM items i;
