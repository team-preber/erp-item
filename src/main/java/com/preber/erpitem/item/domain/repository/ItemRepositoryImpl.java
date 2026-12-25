package com.preber.erpitem.item.domain.repository;

import static com.preber.erpitem.item.domain.model.QItem.item;

import com.preber.erpcommon.web.request.SortSpec;
import com.preber.erpitem.category.domain.model.QCategory;
import com.preber.erpitem.item.domain.model.Item;
import com.preber.erpitem.item.domain.model.ItemUnit;
import com.querydsl.core.types.OrderSpecifier;
import com.querydsl.core.types.dsl.BooleanExpression;
import com.querydsl.core.types.dsl.ComparableExpressionBase;
import com.querydsl.jpa.impl.JPAQuery;
import com.querydsl.jpa.impl.JPAQueryFactory;
import java.util.List;
import java.util.stream.Stream;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.support.PageableExecutionUtils;

@RequiredArgsConstructor
public class ItemRepositoryImpl implements ItemRepositoryCustom {

    private static final QCategory category = new QCategory("category");
    private static final QCategory parentCategory = new QCategory("parentCategory");

    private final JPAQueryFactory queryFactory;

    @Override
    public Page<Item> search(ItemSearchCondition condition, SortSpec<ItemSortField> sort, Pageable pageable) {
        BooleanExpression[] where = conditionsOf(condition);

        List<Item> content = queryFactory
                .selectFrom(item)
                .join(item.category, category).fetchJoin()
                .leftJoin(category.parentCategory, parentCategory).fetchJoin()
                .where(where)
                .orderBy(orderOf(sort))
                .offset(pageable.getOffset())
                .limit(pageable.getPageSize())
                .fetch();

        JPAQuery<Long> countQuery = queryFactory
                .select(item.count())
                .from(item)
                .where(where);
        // 부품마다 분류가 반드시 하나라 조인해도 건수가 같다. 분류 조건이 쓰는 경우에만 조인한다.
        if (condition.categoryId() != null) {
            countQuery.join(item.category, category)
                    .leftJoin(category.parentCategory, parentCategory);
        }

        return PageableExecutionUtils.getPage(content, pageable, countQuery::fetchOne);
    }

    @Override
    public List<Item> searchAll(ItemSearchCondition condition) {
        return queryFactory
                .selectFrom(item)
                .join(item.category, category).fetchJoin()
                .leftJoin(category.parentCategory, parentCategory).fetchJoin()
                .where(conditionsOf(condition))
                .orderBy(item.sku.asc())
                .fetch();
    }

    @Override
    public List<Item> findAllWithCategoryByIds(List<Long> itemIds) {
        return queryFactory
                .selectFrom(item)
                .join(item.category, category).fetchJoin()
                .leftJoin(category.parentCategory, parentCategory).fetchJoin()
                .where(item.id.in(itemIds))
                .fetch();
    }

    private BooleanExpression[] conditionsOf(ItemSearchCondition condition) {
        return new BooleanExpression[] {
                keywordContains(condition.keyword()),
                inCategory(condition.categoryId()),
                activeEq(condition.active()),
                unitEq(condition.unit())
        };
    }

    /** containsIgnoreCase는 LIKE 특수문자(%, _)를 이스케이프하므로 입력 글자 그대로 찾는다. */
    private BooleanExpression keywordContains(String keyword) {
        if (keyword == null || keyword.isBlank()) {
            return null;
        }
        String value = keyword.strip();
        return item.name.containsIgnoreCase(value).or(item.sku.containsIgnoreCase(value));
    }

    private BooleanExpression inCategory(Long categoryId) {
        if (categoryId == null) {
            return null;
        }
        return category.id.eq(categoryId).or(parentCategory.id.eq(categoryId));
    }

    private BooleanExpression activeEq(Boolean active) {
        return active == null ? null : item.active.eq(active);
    }

    private BooleanExpression unitEq(ItemUnit unit) {
        return unit == null ? null : item.unit.eq(unit);
    }

    /**
     * 분류명 정렬은 대분류명, 분류명 순서다. 부품은 최하위 분류에만 달리므로 대분류 직속 부품과 중분류 부품이
     * 같은 대분류 안에 섞이지 않아 두 번째 키는 분류명으로 충분하다. 동률은 id 오름차순으로 고정한다.
     */
    private OrderSpecifier<?>[] orderOf(SortSpec<ItemSortField> sort) {
        List<ComparableExpressionBase<?>> keys = switch (sort.field()) {
            case NAME -> List.of(item.name);
            case SKU -> List.of(item.sku);
            case CATEGORY_NAME -> List.of(parentCategory.name.coalesce(category.name), category.name);
            case UNIT -> List.of(item.unit);
            case SAFETY_QUANTITY -> List.of(item.safetyQuantity);
            case ACTIVE -> List.of(item.active);
            case CREATED_AT -> List.of(item.createdAt);
            case UPDATED_AT -> List.of(item.updatedAt);
            case UNIT_PRICE -> List.of(item.unitPrice);
        };
        return Stream.concat(
                        keys.stream().map(key -> sort.isAscending() ? key.asc() : key.desc()),
                        Stream.of(item.id.asc()))
                .toArray(OrderSpecifier[]::new);
    }
}
