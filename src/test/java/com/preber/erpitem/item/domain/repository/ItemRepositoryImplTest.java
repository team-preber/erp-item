package com.preber.erpitem.item.domain.repository;

import static com.preber.erpitem.category.domain.fixture.CategoryFixture.category;
import static com.preber.erpitem.item.domain.fixture.ItemFixture.item;
import static org.assertj.core.api.Assertions.assertThat;

import com.preber.erpcommon.querydsl.autoconfigure.ErpQuerydslAutoConfiguration;
import com.preber.erpcommon.testsupport.container.EnablePostgresTestContainer;
import com.preber.erpcommon.web.request.SortSpec;
import com.preber.erpitem.category.domain.model.Category;
import com.preber.erpitem.category.domain.repository.CategoryRepository;
import com.preber.erpitem.global.config.JpaAuditingConfig;
import com.preber.erpitem.item.domain.model.Item;
import com.preber.erpitem.item.domain.model.ItemUnit;
import jakarta.persistence.EntityManager;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;
import org.hibernate.Hibernate;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;

@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@EnablePostgresTestContainer
@ImportAutoConfiguration(ErpQuerydslAutoConfiguration.class)
@Import(JpaAuditingConfig.class)
class ItemRepositoryImplTest {

    private static final PageRequest ALL = PageRequest.of(0, 50);
    private static final ItemSearchCondition NO_CONDITION = new ItemSearchCondition(null, null, null, null);
    private static final SortSpec<ItemSortField> NAME_ASC = new SortSpec<>(ItemSortField.NAME, Sort.Direction.ASC);

    @Autowired
    private ItemRepository itemRepository;

    @Autowired
    private CategoryRepository categoryRepository;

    @Autowired
    private EntityManager entityManager;

    private Category engine;
    private Category filter;
    private Category oil;
    private Category brake;

    @BeforeEach
    void setUp() {
        engine = saveCategory(null, "ENG", "엔진");
        filter = saveCategory(engine, "ENG-FLT", "필터");
        oil = saveCategory(engine, "ENG-OIL", "오일");
        brake = saveCategory(null, "BRK", "브레이크");

        saveItem(filter, "EN-FLT-001", "오일필터", ItemUnit.EA, 3_000, 10, true);
        saveItem(filter, "EN-FLT-002", "에어필터", ItemUnit.EA, 3_000, 5, false);
        saveItem(oil, "EN-OIL-001", "엔진오일 100%_합성", ItemUnit.L, 12_000, 30, true);
        saveItem(oil, "EN-OIL-002", "엔진오일 1000ml", ItemUnit.L, 9_000, 30, true);
        saveItem(brake, "BR-PAD-001", "브레이크패드", ItemUnit.SET, 50_000, 20, true);

        entityManager.flush();
        entityManager.clear();
    }

    @Test
    @DisplayName("조건이 없으면 모든 부품을 이름 가나다순으로 반환하고 분류와 상위 분류를 함께 가져온다")
    void returnsAllItemsSortedByNameWithCategoriesFetched() {
        Page<Item> result = itemRepository.search(NO_CONDITION, NAME_ASC, ALL);

        assertThat(result.getContent()).extracting(Item::getName)
                .containsExactly("브레이크패드", "에어필터", "엔진오일 100%_합성", "엔진오일 1000ml", "오일필터");
        assertThat(result.getContent()).allSatisfy(item -> {
            assertThat(Hibernate.isInitialized(item.getCategory())).isTrue();
            if (item.getCategory().getParentCategory() != null) {
                assertThat(Hibernate.isInitialized(item.getCategory().getParentCategory())).isTrue();
            }
        });
    }

    @Test
    @DisplayName("검색어는 부품명과 부품 코드에서 대소문자를 무시하고 부분 일치로 찾는다")
    void searchesNameAndSkuIgnoringCase() {
        Page<Item> bySku = itemRepository.search(condition("en-flt"), NAME_ASC, ALL);
        Page<Item> byName = itemRepository.search(condition("  패드 "), NAME_ASC, ALL);

        assertThat(bySku.getContent()).extracting(Item::getSku).containsExactly("EN-FLT-002", "EN-FLT-001");
        assertThat(byName.getContent()).extracting(Item::getSku).containsExactly("BR-PAD-001");
    }

    @ParameterizedTest(name = "keyword=\"{0}\"")
    @ValueSource(strings = {"100%", "_", "%_"})
    @DisplayName("검색어의 %와 _는 와일드카드가 아니라 글자 그대로 찾는다")
    void treatsLikeWildcardsLiterally(String keyword) {
        Page<Item> result = itemRepository.search(condition(keyword), NAME_ASC, ALL);

        assertThat(result.getContent()).extracting(Item::getSku).containsExactly("EN-OIL-001");
    }

    @Test
    @DisplayName("공백만 있는 검색어는 조건 없음으로 본다")
    void ignoresBlankKeyword() {
        Page<Item> result = itemRepository.search(condition("   "), NAME_ASC, ALL);

        assertThat(result.getTotalElements()).isEqualTo(5);
    }

    @Test
    @DisplayName("대분류로 찾으면 그 아래 중분류의 부품까지 함께 찾는다")
    void includesChildCategoryItemsForTopLevelCategory() {
        Page<Item> byTopLevel = itemRepository.search(
                new ItemSearchCondition(null, engine.getId(), null, null), NAME_ASC, ALL);
        Page<Item> byChild = itemRepository.search(
                new ItemSearchCondition(null, filter.getId(), null, null), NAME_ASC, ALL);

        assertThat(byTopLevel.getContent()).extracting(Item::getSku)
                .containsExactlyInAnyOrder("EN-FLT-001", "EN-FLT-002", "EN-OIL-001", "EN-OIL-002");
        assertThat(byChild.getContent()).extracting(Item::getSku)
                .containsExactlyInAnyOrder("EN-FLT-001", "EN-FLT-002");
    }

    @Test
    @DisplayName("활성 여부와 단위 조건으로 거른다")
    void filtersByActiveAndUnit() {
        Page<Item> inactive = itemRepository.search(new ItemSearchCondition(null, null, false, null), NAME_ASC, ALL);
        Page<Item> set = itemRepository.search(new ItemSearchCondition(null, null, null, ItemUnit.SET), NAME_ASC, ALL);

        assertThat(inactive.getContent()).extracting(Item::getSku).containsExactly("EN-FLT-002");
        assertThat(set.getContent()).extracting(Item::getSku).containsExactly("BR-PAD-001");
    }

    @Test
    @DisplayName("분류명 정렬은 대분류명, 분류명 순서이고 같은 분류 안에서는 id 오름차순이다")
    void sortsByTopLevelThenCategoryName() {
        Page<Item> result = itemRepository.search(
                NO_CONDITION, new SortSpec<>(ItemSortField.CATEGORY_NAME, Sort.Direction.ASC), ALL);

        assertThat(result.getContent()).extracting(Item::getSku)
                .containsExactly("BR-PAD-001", "EN-OIL-001", "EN-OIL-002", "EN-FLT-001", "EN-FLT-002");
    }

    @Test
    @DisplayName("내림차순에서도 값이 같은 부품은 id 오름차순으로 고정한다")
    void breaksTiesByIdAscending() {
        Page<Item> result = itemRepository.search(
                NO_CONDITION, new SortSpec<>(ItemSortField.UNIT_PRICE, Sort.Direction.DESC), ALL);

        assertThat(result.getContent()).extracting(Item::getSku)
                .containsExactly("BR-PAD-001", "EN-OIL-001", "EN-OIL-002", "EN-FLT-001", "EN-FLT-002");
    }

    @ParameterizedTest(name = "{0} {1}")
    @MethodSource("sortFieldsAndDirections")
    @DisplayName("모든 허용 정렬 필드가 지정한 방향으로 정렬되고 값이 같으면 id 오름차순이다")
    void sortsByEveryFieldInGivenDirection(ItemSortField field, Sort.Direction direction) {
        List<Item> result = itemRepository.search(NO_CONDITION, new SortSpec<>(field, direction), ALL).getContent();

        Comparator<Item> byField = direction.isAscending() ? sortKeyOf(field) : sortKeyOf(field).reversed();
        assertThat(result).hasSize(5);
        assertThat(result)
                .as("정렬 결과 부품 코드 %s", result.stream().map(Item::getSku).toList())
                .isSortedAccordingTo(byField.thenComparing(Item::getId));
    }

    static Stream<Arguments> sortFieldsAndDirections() {
        return Arrays.stream(ItemSortField.values())
                .flatMap(field -> Stream.of(
                        Arguments.of(field, Sort.Direction.ASC),
                        Arguments.of(field, Sort.Direction.DESC)));
    }

    /**
     * DB 정렬 기준과 같은 비교 기준. 단위는 문자열로 저장하므로 enum 순서가 아니라 이름으로 비교한다.
     * 한글은 완성형 글자의 코드 순서가 가나다순과 같아 이 테스트 데이터에서는 String 비교로 충분하다.
     */
    private static Comparator<Item> sortKeyOf(ItemSortField field) {
        return switch (field) {
            case NAME -> Comparator.comparing(Item::getName);
            case SKU -> Comparator.comparing(Item::getSku);
            case CATEGORY_NAME -> Comparator.comparing((Item item) -> item.getCategory().getPathNames().getFirst())
                    .thenComparing(item -> item.getCategory().getName());
            case UNIT -> Comparator.comparing(item -> item.getUnit().name());
            case SAFETY_QUANTITY -> Comparator.comparingLong(Item::getSafetyQuantity);
            case ACTIVE -> Comparator.comparing(Item::isActive);
            case CREATED_AT -> Comparator.comparing(Item::getCreatedAt);
            case UPDATED_AT -> Comparator.comparing(Item::getUpdatedAt);
            case UNIT_PRICE -> Comparator.comparingLong(Item::getUnitPrice);
        };
    }

    @Test
    @DisplayName("페이지를 나누고 전체 건수와 페이지 수를 함께 반환한다")
    void paginatesWithTotalCount() {
        Page<Item> result = itemRepository.search(NO_CONDITION, NAME_ASC, PageRequest.of(1, 2));

        assertThat(result.getContent()).extracting(Item::getName).containsExactly("엔진오일 100%_합성", "엔진오일 1000ml");
        assertThat(result.getTotalElements()).isEqualTo(5);
        assertThat(result.getTotalPages()).isEqualTo(3);
        assertThat(result.hasNext()).isTrue();
    }

    @Test
    @DisplayName("분류나 검색어로 거른 결과가 한 페이지를 넘으면 조건에 맞는 부품만 전체 건수로 센다")
    void countsOnlyMatchingItemsWhenFiltered() {
        PageRequest firstOne = PageRequest.of(0, 1);

        Page<Item> byTopLevel = itemRepository.search(
                new ItemSearchCondition(null, engine.getId(), null, null), NAME_ASC, firstOne);
        Page<Item> byChild = itemRepository.search(
                new ItemSearchCondition(null, filter.getId(), null, null), NAME_ASC, firstOne);
        Page<Item> byKeyword = itemRepository.search(condition("엔진오일"), NAME_ASC, firstOne);
        Page<Item> byKeywordAndCategory = itemRepository.search(
                new ItemSearchCondition("필터", engine.getId(), true, null), NAME_ASC, firstOne);

        assertThat(byTopLevel.getTotalElements()).isEqualTo(4);
        assertThat(byChild.getTotalElements()).isEqualTo(2);
        assertThat(byKeyword.getTotalElements()).isEqualTo(2);
        assertThat(byKeywordAndCategory.getTotalElements()).isEqualTo(1);
    }

    @Test
    @DisplayName("전체 검색은 페이지 없이 조건에 맞는 부품을 부품 코드 오름차순으로 모두 반환한다")
    void searchesAllItemsSortedBySku() {
        List<Item> result = itemRepository.searchAll(new ItemSearchCondition(null, engine.getId(), true, null));

        assertThat(result).extracting(Item::getSku).containsExactly("EN-FLT-001", "EN-OIL-001", "EN-OIL-002");
        assertThat(result).allSatisfy(item -> assertThat(Hibernate.isInitialized(item.getCategory())).isTrue());
    }

    private ItemSearchCondition condition(String keyword) {
        return new ItemSearchCondition(keyword, null, null, null);
    }

    private Category saveCategory(Category parent, String code, String name) {
        return categoryRepository.save(category(parent, code, name));
    }

    private void saveItem(Category category, String sku, String name, ItemUnit unit,
                          long unitPrice, long safetyQuantity, boolean active) {
        Item item = itemRepository.save(item(category, sku, name, unit, unitPrice, safetyQuantity));
        item.changeActive(active);
    }
}
