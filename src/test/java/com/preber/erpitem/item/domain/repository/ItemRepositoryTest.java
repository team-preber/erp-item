package com.preber.erpitem.item.domain.repository;

import static com.preber.erpitem.category.domain.fixture.CategoryFixture.category;
import static com.preber.erpitem.item.domain.fixture.ItemFixture.item;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.preber.erpcommon.querydsl.autoconfigure.ErpQuerydslAutoConfiguration;
import com.preber.erpcommon.testsupport.container.EnablePostgresTestContainer;
import com.preber.erpitem.category.domain.model.Category;
import com.preber.erpitem.category.domain.repository.CategoryRepository;
import com.preber.erpitem.global.config.JpaAuditingConfig;
import com.preber.erpitem.global.jpa.ConstraintViolations;
import com.preber.erpitem.item.domain.model.Item;
import com.preber.erpitem.item.domain.model.ItemUnit;
import jakarta.persistence.EntityManager;
import java.util.List;
import org.hibernate.Hibernate;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;

@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@EnablePostgresTestContainer
@ImportAutoConfiguration(ErpQuerydslAutoConfiguration.class)
@Import(JpaAuditingConfig.class)
class ItemRepositoryTest {

    @Autowired
    private ItemRepository itemRepository;

    @Autowired
    private CategoryRepository categoryRepository;

    @Autowired
    private EntityManager entityManager;

    private Category engine;
    private Category filter;
    private Category brake;

    @BeforeEach
    void setUp() {
        engine = categoryRepository.save(category(null, "ENG", "엔진"));
        filter = categoryRepository.save(category(engine, "ENG-FLT", "필터"));
        brake = categoryRepository.save(category(null, "BRK", "브레이크"));
        itemRepository.save(item(filter, "EN-FLT-001"));

        entityManager.flush();
        entityManager.clear();
    }

    @Test
    @DisplayName("부품 코드가 이미 있으면 true, 없으면 false다")
    void existsBySku() {
        assertThat(itemRepository.existsBySku("EN-FLT-001")).isTrue();
        assertThat(itemRepository.existsBySku("EN-FLT-999")).isFalse();
    }

    @Test
    @DisplayName("분류에 직접 달린 부품만 센다")
    void existsByCategoryIdCountsDirectItemsOnly() {
        assertThat(itemRepository.existsByCategoryId(filter.getId())).isTrue();
        assertThat(itemRepository.existsByCategoryId(engine.getId())).isFalse();
    }

    @Test
    @DisplayName("대분류는 중분류에 달린 부품까지 함께 확인하고, 부품이 없는 분류는 false다")
    void existsInCategoryOrChildrenIncludesChildItems() {
        assertThat(itemRepository.existsInCategoryOrChildren(engine.getId())).isTrue();
        assertThat(itemRepository.existsInCategoryOrChildren(filter.getId())).isTrue();
        assertThat(itemRepository.existsInCategoryOrChildren(brake.getId())).isFalse();
    }

    @Test
    @DisplayName("부품 코드가 겹치면 uk_items_sku 제약 위반으로 판별된다")
    void duplicateSkuViolatesUniqueConstraint() {
        assertThatThrownBy(() -> itemRepository.saveAndFlush(item(brake, "EN-FLT-001")))
                .isInstanceOfSatisfying(DataIntegrityViolationException.class, exception ->
                        assertThat(ConstraintViolations.isViolationOf(exception, "uk_items_sku")).isTrue());
    }

    @Test
    @DisplayName("단가가 음수면 DB CHECK 제약이 막는다")
    void negativeUnitPriceViolatesCheckConstraint() {
        Item negativePrice = item(brake, "BR-PAD-001", "브레이크패드", ItemUnit.SET, -1, 0);

        assertThatThrownBy(() -> itemRepository.saveAndFlush(negativePrice))
                .isInstanceOfSatisfying(DataIntegrityViolationException.class, exception ->
                        assertThat(ConstraintViolations.isViolationOf(exception, "ck_items_unit_price")).isTrue());
    }

    @Test
    @DisplayName("없는 분류를 참조하면 DB FK 제약이 막는다")
    void missingCategoryViolatesForeignKey() {
        Category missing = entityManager.getReference(Category.class, Long.MAX_VALUE);

        assertThatThrownBy(() -> itemRepository.saveAndFlush(item(missing, "XX-000-001")))
                .isInstanceOfSatisfying(DataIntegrityViolationException.class, exception ->
                        assertThat(ConstraintViolations.isViolationOf(exception, "fk_items_category_id")).isTrue());
    }

    @Test
    @DisplayName("ID 목록으로 찾은 부품만 반환하고 분류와 상위 분류를 함께 가져온다")
    void findAllWithCategoryByIds() {
        Item brakePad = itemRepository.save(item(brake, "BR-PAD-001"));
        Long filterItemId = itemRepository.findAll().stream()
                .filter(item -> item.getSku().equals("EN-FLT-001"))
                .findFirst().orElseThrow().getId();
        entityManager.flush();
        entityManager.clear();

        List<Item> items = itemRepository.findAllWithCategoryByIds(List.of(brakePad.getId(), Long.MAX_VALUE, filterItemId));

        assertThat(items).extracting(Item::getSku).containsExactlyInAnyOrder("BR-PAD-001", "EN-FLT-001");
        assertThat(items).allSatisfy(item -> assertThat(Hibernate.isInitialized(item.getCategory())).isTrue());
        Item filterItem = items.stream().filter(item -> item.getSku().equals("EN-FLT-001")).findFirst().orElseThrow();
        assertThat(Hibernate.isInitialized(filterItem.getCategory().getParentCategory())).isTrue();
        assertThat(filterItem.getCategory().getPathNames()).containsExactly("엔진", "필터");
    }

    @Test
    @DisplayName("활성 부품만 센다")
    void countByActiveTrueCountsActiveItemsOnly() {
        long before = itemRepository.countByActiveTrue();
        itemRepository.save(item(brake, "BR-PAD-001"));
        Item inactive = itemRepository.save(item(brake, "BR-PAD-002"));
        inactive.changeActive(false);
        entityManager.flush();
        entityManager.clear();

        long after = itemRepository.countByActiveTrue();

        assertThat(after - before).isEqualTo(1);
    }
}
