package com.preber.erpitem.category.domain.repository;

import static com.preber.erpitem.category.domain.fixture.CategoryFixture.category;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.preber.erpcommon.querydsl.autoconfigure.ErpQuerydslAutoConfiguration;
import com.preber.erpcommon.testsupport.container.EnablePostgresTestContainer;
import com.preber.erpitem.category.domain.model.Category;
import com.preber.erpitem.global.config.JpaAuditingConfig;
import com.preber.erpitem.global.jpa.ConstraintViolations;
import jakarta.persistence.EntityManager;
import java.util.List;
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
class CategoryRepositoryTest {

    @Autowired
    private CategoryRepository categoryRepository;

    @Autowired
    private EntityManager entityManager;

    private Category engine;
    private Category brake;
    private Category filter;
    private Category oil;

    @BeforeEach
    void setUp() {
        engine = categoryRepository.save(category(null, "ENG", "엔진"));
        brake = categoryRepository.save(category(null, "BRK", "브레이크"));
        filter = categoryRepository.save(category(engine, "ENG-FLT", "필터"));
        oil = categoryRepository.save(category(engine, "ENG-OIL", "오일"));

        entityManager.flush();
        entityManager.clear();
    }

    @Test
    @DisplayName("대분류만 id 오름차순으로 조회한다")
    void findsTopLevelCategoriesOrderedById() {
        List<Category> result = categoryRepository.findByParentCategoryIsNullOrderByIdAsc();

        assertThat(result).extracting(Category::getId).containsExactly(engine.getId(), brake.getId());
    }

    @Test
    @DisplayName("지정한 대분류의 중분류만 id 오름차순으로 조회한다")
    void findsChildrenOrderedById() {
        assertThat(categoryRepository.findByParentCategory_IdOrderByIdAsc(engine.getId()))
                .extracting(Category::getId).containsExactly(filter.getId(), oil.getId());
        assertThat(categoryRepository.findByParentCategory_IdOrderByIdAsc(brake.getId())).isEmpty();
    }

    @Test
    @DisplayName("주어진 분류 중 하위 분류가 있는 분류의 id만 반환한다")
    void findsIdsHavingChildren() {
        assertThat(categoryRepository.findIdsHavingChildren(
                List.of(engine.getId(), brake.getId(), filter.getId())))
                .containsExactly(engine.getId());
    }

    @Test
    @DisplayName("하위 분류 존재 여부와 코드 존재 여부를 확인한다")
    void checksChildrenAndCodeExistence() {
        assertThat(categoryRepository.existsByParentCategory_Id(engine.getId())).isTrue();
        assertThat(categoryRepository.existsByParentCategory_Id(brake.getId())).isFalse();
        assertThat(categoryRepository.existsByCode("ENG")).isTrue();
        assertThat(categoryRepository.existsByCode("XXX")).isFalse();
    }

    @Test
    @DisplayName("분류 코드가 겹치면 uk_categories_code 제약 위반으로 판별된다")
    void duplicateCodeViolatesUniqueConstraint() {
        assertThatThrownBy(() -> categoryRepository.saveAndFlush(category(null, "ENG", "엔진2")))
                .isInstanceOfSatisfying(DataIntegrityViolationException.class, exception ->
                        assertThat(ConstraintViolations.isViolationOf(exception, "uk_categories_code")).isTrue());
    }
}
