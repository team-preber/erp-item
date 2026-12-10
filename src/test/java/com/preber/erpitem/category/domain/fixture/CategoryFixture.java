package com.preber.erpitem.category.domain.fixture;

import com.preber.erpitem.category.domain.model.Category;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.springframework.test.util.ReflectionTestUtils;

/**
 * 테스트용 분류를 만든다.
 * DB에 저장할 분류는 {@link #category}로, 저장하지 않는 단위 테스트용 분류는 {@link #categoryWithId}로 만든다.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class CategoryFixture {

    /** id가 없는 새 분류. parent가 null이면 대분류다. */
    public static Category category(Category parent, String code, String name) {
        return Category.builder()
                .parentCategory(parent)
                .code(code)
                .name(name)
                .build();
    }

    /** id를 넣은 단위 테스트용 분류. DB에 저장하지 않는다. */
    public static Category categoryWithId(Long id, Category parent, String code, String name) {
        Category category = category(parent, code, name);
        ReflectionTestUtils.setField(category, "id", id);
        return category;
    }
}
