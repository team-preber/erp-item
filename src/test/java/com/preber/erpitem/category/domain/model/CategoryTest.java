package com.preber.erpitem.category.domain.model;

import static com.preber.erpitem.category.domain.fixture.CategoryFixture.categoryWithId;
import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class CategoryTest {

    private final Category engine = categoryWithId(10L, null, "ENG", "엔진");
    private final Category brake = categoryWithId(20L, null, "BRK", "브레이크");
    private final Category lubrication = categoryWithId(12L, engine, "ENG-LUBE", "윤활계통");

    @Test
    @DisplayName("상위 분류가 없으면 대분류이고 있으면 중분류다")
    void topLevelWhenNoParent() {
        assertThat(engine.isTopLevel()).isTrue();
        assertThat(lubrication.isTopLevel()).isFalse();
    }

    @Test
    @DisplayName("대분류의 경로는 자기 이름 하나다")
    void topLevelPathHasOwnName() {
        assertThat(engine.getPathNames()).containsExactly("엔진");
        assertThat(engine.getParentCategoryId()).isNull();
    }

    @Test
    @DisplayName("중분류의 경로는 대분류명, 중분류명 순서다")
    void childPathStartsWithParent() {
        assertThat(lubrication.getPathNames()).containsExactly("엔진", "윤활계통");
        assertThat(lubrication.getParentCategoryId()).isEqualTo(10L);
    }

    @Test
    @DisplayName("수정하면 이름과 상위 분류가 바뀌고 코드는 그대로다")
    void updateChangesNameAndParent() {
        lubrication.update("오일계통", brake);

        assertThat(lubrication.getName()).isEqualTo("오일계통");
        assertThat(lubrication.getParentCategoryId()).isEqualTo(20L);
        assertThat(lubrication.getPathNames()).containsExactly("브레이크", "오일계통");
        assertThat(lubrication.getCode()).isEqualTo("ENG-LUBE");
    }

    @Test
    @DisplayName("상위 분류를 null로 수정하면 대분류가 된다")
    void updateWithoutParentBecomesTopLevel() {
        lubrication.update("윤활계통", null);

        assertThat(lubrication.isTopLevel()).isTrue();
        assertThat(lubrication.getPathNames()).containsExactly("윤활계통");
    }
}
