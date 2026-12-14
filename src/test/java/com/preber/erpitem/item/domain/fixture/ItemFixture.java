package com.preber.erpitem.item.domain.fixture;

import com.preber.erpitem.category.domain.model.Category;
import com.preber.erpitem.item.domain.model.Item;
import com.preber.erpitem.item.domain.model.ItemUnit;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.springframework.test.util.ReflectionTestUtils;

/**
 * 테스트용 부품을 만든다.
 * DB에 저장할 부품은 {@link #item}으로, 저장하지 않는 단위 테스트용 부품은 {@link #itemWithId}로 만든다.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class ItemFixture {

    /** id가 없는 새 부품. 검증에 쓰지 않는 값은 기본값으로 채운다. */
    public static Item item(Category category, String sku) {
        return item(category, sku, "오일필터", ItemUnit.EA, 3_000, 10);
    }

    /** id가 없는 새 부품. 설명과 바코드는 비운다. */
    public static Item item(Category category, String sku, String name, ItemUnit unit, long unitPrice, long safetyQuantity) {
        return Item.builder()
                .category(category)
                .sku(sku)
                .name(name)
                .unit(unit)
                .unitPrice(unitPrice)
                .safetyQuantity(safetyQuantity)
                .build();
    }

    /** id를 넣은 단위 테스트용 부품. DB에 저장하지 않는다. */
    public static Item itemWithId(Long id, Category category, String sku) {
        return itemWithId(id, category, sku, null);
    }

    /** id와 바코드를 넣은 단위 테스트용 부품. DB에 저장하지 않는다. */
    public static Item itemWithId(Long id, Category category, String sku, String barcode) {
        Item item = Item.builder()
                .category(category)
                .sku(sku)
                .barcode(barcode)
                .name("오일필터")
                .unit(ItemUnit.EA)
                .unitPrice(3_000)
                .safetyQuantity(10)
                .build();
        ReflectionTestUtils.setField(item, "id", id);
        return item;
    }
}
