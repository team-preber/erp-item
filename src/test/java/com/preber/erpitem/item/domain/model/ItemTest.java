package com.preber.erpitem.item.domain.model;

import static com.preber.erpitem.category.domain.fixture.CategoryFixture.categoryWithId;
import static com.preber.erpitem.item.domain.fixture.ItemFixture.item;
import static org.assertj.core.api.Assertions.assertThat;

import com.preber.erpitem.category.domain.model.Category;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class ItemTest {

    private final Category filter = categoryWithId(2L, null, "FLT", "필터");
    private final Category oil = categoryWithId(3L, null, "OIL", "오일");

    @Test
    @DisplayName("새 부품은 활성 상태다")
    void newItemIsActive() {
        Item item = item(filter, "EN-FLT-001");

        assertThat(item.isActive()).isTrue();
    }

    @Test
    @DisplayName("수정하면 분류, 이름, 설명, 단위, 단가, 안전재고가 바뀌고 부품 코드와 활성 상태는 그대로다")
    void updateChangesEditableFields() {
        Item item = item(filter, "EN-FLT-001", "오일필터", ItemUnit.EA, 3_000, 10);
        item.changeActive(false);

        item.update(oil, "엔진오일", "5W-30", ItemUnit.L, 12_000, 30);

        assertThat(item.getCategory()).isSameAs(oil);
        assertThat(item.getName()).isEqualTo("엔진오일");
        assertThat(item.getDescription()).isEqualTo("5W-30");
        assertThat(item.getUnit()).isEqualTo(ItemUnit.L);
        assertThat(item.getUnitPrice()).isEqualTo(12_000);
        assertThat(item.getSafetyQuantity()).isEqualTo(30);
        assertThat(item.getSku()).isEqualTo("EN-FLT-001");
        assertThat(item.isActive()).isFalse();
    }

    @Test
    @DisplayName("설명을 null로 수정하면 설명이 지워진다")
    void updateClearsDescription() {
        Item item = item(filter, "EN-FLT-001");
        item.update(filter, "오일필터", "교체 주기 1만km", ItemUnit.EA, 3_000, 10);

        item.update(filter, "오일필터", null, ItemUnit.EA, 3_000, 10);

        assertThat(item.getDescription()).isNull();
    }

    @Test
    @DisplayName("활성 상태를 비활성으로 바꾸고 다시 활성으로 바꿀 수 있다")
    void changeActiveToggles() {
        Item item = item(filter, "EN-FLT-001");

        item.changeActive(false);
        assertThat(item.isActive()).isFalse();

        item.changeActive(true);
        assertThat(item.isActive()).isTrue();
    }
}
