package com.preber.erpitem.item.domain.repository;

import com.preber.erpitem.item.domain.model.ItemUnit;

/**
 * 부품 목록 검색 조건. null인 조건은 적용하지 않는다.
 *
 * @param keyword    부품명·부품 코드 부분 일치. 대소문자를 무시하고 %, _, \ 는 글자 그대로 찾는다. 공백만 있으면 조건 없음
 * @param categoryId 분류 자신과 그 중분류를 함께 찾는다
 */
public record ItemSearchCondition(String keyword, Long categoryId, Boolean active, ItemUnit unit) {
}
