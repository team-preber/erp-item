package com.preber.erpitem.item.application.snapshot;

import com.preber.erpitem.item.domain.repository.ItemRepository;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;

/**
 * 전체 부품을 ID 순으로 1,000건씩 읽어 재고 서비스에 보낸다. 최초 적재와 실패 후 수동 복구에 쓴다.
 * 읽기는 저장소 메서드마다 짧게 끝나고, 호출하는 동안 트랜잭션을 열어 두지 않는다.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ItemSnapshotFullSyncService {

    private static final int BATCH_SIZE = 1000;

    private final ItemRepository itemRepository;
    private final ItemSnapshotSyncService itemSnapshotSyncService;

    public long syncAll() {
        Long lastId = itemRepository.findMaxId();
        long synced = 0;
        if (lastId != null) {
            long afterId = Long.MIN_VALUE;
            while (afterId < lastId) {
                List<ItemSnapshot> batch = itemRepository
                        .findByIdGreaterThanAndIdLessThanEqualOrderByIdAsc(afterId, lastId, PageRequest.of(0, BATCH_SIZE))
                        .stream().map(ItemSnapshot::from).toList();
                if (batch.isEmpty()) {
                    break;
                }
                itemSnapshotSyncService.sync(batch);
                afterId = batch.getLast().itemId();
                synced += batch.size();
            }
        }
        log.info("Item snapshot sync complete: synced={}, lastId={}", synced, lastId);
        return synced;
    }
}
