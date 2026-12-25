-- 부품 목록과 검색에서 요청마다 items 전체를 읽고 정렬하던 것을 줄인다.

-- 기본 정렬(부품명, id). 정렬된 순서로 필요한 페이지까지만 읽는다.
CREATE INDEX idx_items_name_id ON items (name, id);

-- 부분 일치 검색(lower(컬럼) LIKE '%검색어%'). 세 글자 이상인 검색어에 쓰인다.
-- pg_trgm은 신뢰된 확장이라 슈퍼유저가 아닌 DB 소유 계정도 설치할 수 있다.
CREATE EXTENSION IF NOT EXISTS pg_trgm;
CREATE INDEX idx_items_name_trgm ON items USING gin (lower(name) gin_trgm_ops);
CREATE INDEX idx_items_sku_trgm ON items USING gin (lower(sku) gin_trgm_ops);

-- lower(name), lower(sku)의 통계는 ANALYZE를 해야 생긴다. 통계가 없으면 검색 조건의 예상 건수가 틀려 계획을 잘못 고를 수 있다.
ANALYZE items;
