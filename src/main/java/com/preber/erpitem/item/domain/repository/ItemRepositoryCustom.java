package com.preber.erpitem.item.domain.repository;

import com.preber.erpcommon.web.request.SortSpec;
import com.preber.erpitem.item.domain.model.Item;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

public interface ItemRepositoryCustom {

    /** pageable의 정렬은 쓰지 않고 sort로 정렬한다. 분류와 상위 분류를 함께 가져온다. */
    Page<Item> search(ItemSearchCondition condition, SortSpec<ItemSortField> sort, Pageable pageable);
}
