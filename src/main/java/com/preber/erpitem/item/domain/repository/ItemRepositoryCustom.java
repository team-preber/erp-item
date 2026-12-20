package com.preber.erpitem.item.domain.repository;

import com.preber.erpcommon.web.request.SortSpec;
import com.preber.erpitem.item.domain.model.Item;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

public interface ItemRepositoryCustom {

    /** pageable의 정렬은 쓰지 않고 sort로 정렬한다. 분류와 상위 분류를 함께 가져온다. */
    Page<Item> search(ItemSearchCondition condition, SortSpec<ItemSortField> sort, Pageable pageable);

    /** 조건에 맞는 부품 전체를 부품 코드 오름차순으로 찾는다. 분류와 상위 분류를 함께 가져온다. */
    List<Item> searchAll(ItemSearchCondition condition);

    /** ID 목록으로 부품을 찾는다. 순서는 보장하지 않는다. 분류 경로를 응답에 넣으므로 분류와 상위 분류를 함께 가져온다. */
    List<Item> findAllWithCategoryByIds(List<Long> itemIds);
}
