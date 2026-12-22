package com.preber.erpitem.item.application.snapshot;

// 부품 변경 트랜잭션 안에서 발행한다. 발행 시점의 값을 담아 커밋 후 그대로 보낸다.
public record ItemSnapshotChangedEvent(ItemSnapshot snapshot) {
}
