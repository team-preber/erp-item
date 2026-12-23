package com.preber.erpitem.category.application.service;

import static com.preber.erpitem.category.domain.fixture.CategoryFixture.category;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import com.preber.erpcommon.testsupport.container.EnablePostgresTestContainer;
import com.preber.erpcommon.web.exception.BusinessException;
import com.preber.erpcommon.web.exception.ErrorCode;
import com.preber.erpitem.category.api.dto.request.CategoryCreateRequest;
import com.preber.erpitem.category.api.dto.request.CategoryUpdateRequest;
import com.preber.erpitem.category.domain.model.Category;
import com.preber.erpitem.category.domain.repository.CategoryRepository;
import com.preber.erpitem.category.exception.CategoryErrorCode;
import com.preber.erpitem.item.api.dto.request.ItemCreateRequest;
import com.preber.erpitem.item.application.service.ItemService;
import com.preber.erpitem.item.application.snapshot.ItemSnapshotSyncService;
import com.preber.erpitem.item.domain.model.ItemUnit;
import com.preber.erpitem.item.domain.repository.ItemRepository;
import com.preber.erpitem.item.exception.ItemErrorCode;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.time.Duration;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 분류 계층을 바꾸는 요청이 동시에 와도 분류가 세 단계가 되거나, 하위 분류가 있는 분류에 부품이 붙지 않는지 검증한다.
 * 두 요청이 정확히 겹치는 때만 문제가 드러나므로 같은 경쟁을 여러 번 반복한다.
 * 요청마다 독립된 트랜잭션이 필요하므로 테스트 트랜잭션을 쓰지 않고, 만든 데이터는 직접 지운다.
 */
@SpringBootTest
@EnablePostgresTestContainer
class CategoryServiceConcurrencyTest {

    // Inventory 없이 실행하므로 부품 스냅샷 동기화 호출을 막는다.
    @MockitoBean
    private ItemSnapshotSyncService itemSnapshotSyncService;

    private static final int ROUNDS = 30;

    @Autowired
    private CategoryService categoryService;

    @Autowired
    private ItemService itemService;

    @Autowired
    private CategoryRepository categoryRepository;

    @Autowired
    private ItemRepository itemRepository;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private final Set<Long> createdCategoryIds = new HashSet<>();

    @AfterEach
    void tearDown() {
        itemRepository.findAll().stream()
                .filter(item -> createdCategoryIds.contains(item.getCategory().getId()))
                .forEach(itemRepository::delete);

        // 하위 분류부터 지워야 외래 키에 걸리지 않는다.
        List<Category> remaining = new ArrayList<>(categoryRepository.findAllById(createdCategoryIds));
        while (!remaining.isEmpty()) {
            Set<Long> parentIds = new HashSet<>();
            remaining.forEach(category -> parentIds.add(category.getParentCategoryId()));
            List<Category> leaves = remaining.stream()
                    .filter(category -> !parentIds.contains(category.getId()))
                    .toList();
            categoryRepository.deleteAll(leaves);
            remaining.removeAll(leaves);
        }
    }

    @Test
    @DisplayName("대분류를 다른 대분류 아래로 옮기면서 그 아래에 중분류를 등록하면 하나만 성공한다")
    void moveAndCreateChildDoNotMakeThreeLevels() throws Exception {
        for (int round = 0; round < ROUNDS; round++) {
            Category moving = saveTopLevel();
            Category newParent = saveTopLevel();

            List<Throwable> failures = race(
                    () -> categoryService.updateCategory(moving.getId(),
                            new CategoryUpdateRequest("옮길 분류", newParent.getId())),
                    () -> createChild(moving.getId()));

            assertOnlyOneSucceeds(failures, CategoryErrorCode.CATEGORY_DEPTH_EXCEEDED);
            assertNoThirdLevel();
        }
    }

    @Test
    @DisplayName("대분류를 다른 대분류 아래로 옮기면서 그 대상 대분류도 옮기면 하나만 성공한다")
    void moveIntoCategoryBeingMovedDoNotMakeThreeLevels() throws Exception {
        for (int round = 0; round < ROUNDS; round++) {
            Category child = saveTopLevel();
            Category parent = saveTopLevel();
            Category grandParent = saveTopLevel();

            List<Throwable> failures = race(
                    () -> categoryService.updateCategory(child.getId(),
                            new CategoryUpdateRequest("아래로 갈 분류", parent.getId())),
                    () -> categoryService.updateCategory(parent.getId(),
                            new CategoryUpdateRequest("중간 분류", grandParent.getId())));

            assertOnlyOneSucceeds(failures, CategoryErrorCode.CATEGORY_DEPTH_EXCEEDED);
            assertNoThirdLevel();
        }
    }

    @Test
    @DisplayName("대분류에 부품을 등록하면서 그 아래에 중분류를 등록하면 하나만 성공한다")
    void createItemAndCreateChildDoNotMixInOneCategory() throws Exception {
        for (int round = 0; round < ROUNDS; round++) {
            Category topLevel = saveTopLevel();

            List<Throwable> failures = race(
                    () -> itemService.createItem(new ItemCreateRequest(
                            uniqueCode("S"), "오일필터", topLevel.getId(), null, ItemUnit.EA, 0L, 3_000L)),
                    () -> createChild(topLevel.getId()));

            assertThat(failures).as("%d번째 경쟁", round).hasSize(1);
            assertThat(errorCodeOf(failures.getFirst())).isIn(
                    ItemErrorCode.ITEM_CATEGORY_NOT_LEAF, CategoryErrorCode.CATEGORY_IN_USE);
            boolean hasItem = itemRepository.findAll().stream()
                    .anyMatch(item -> item.getCategory().getId().equals(topLevel.getId()));
            assertThat(hasItem && categoryService.hasChildren(topLevel.getId()))
                    .as("부품과 하위 분류가 한 분류에 함께 있으면 안 된다").isFalse();
        }
    }

    @Test
    @DisplayName("중분류에 부품을 배정하는 트랜잭션이 끝나기 전에는 그 중분류를 옮기지 못하고, 끝나면 CATEGORY_IN_USE다")
    void moveWaitsForItemAssignmentAndThenFails() throws Exception {
        Category parent = saveTopLevel();
        Category child = saveChild(parent);
        Category newParent = saveTopLevel();
        CountDownLatch itemSaved = new CountDownLatch(1);
        CountDownLatch commitItem = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(2);

        try {
            // 부품 배정 트랜잭션을 커밋하지 않고 붙잡아 둔다. 이 동안 중분류에는 공유 락이 걸려 있다.
            Future<?> assignment = executor.submit(() -> new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
                itemService.createItem(new ItemCreateRequest(
                        uniqueCode("S"), "오일필터", child.getId(), null, ItemUnit.EA, 0L, 3_000L));
                itemSaved.countDown();
                awaitUninterruptibly(commitItem);
            }));
            assertThat(itemSaved.await(10, TimeUnit.SECONDS)).isTrue();

            Future<?> move = executor.submit(() -> categoryService.updateCategory(child.getId(),
                    new CategoryUpdateRequest("옮길 중분류", newParent.getId())));

            // 분류 이동이 실제로 락을 기다리는 상태가 될 때까지 기다린다.
            await().atMost(Duration.ofSeconds(10)).until(() -> lockWaitingCount() > 0);
            assertThat(move).isNotDone();

            commitItem.countDown();
            assignment.get(30, TimeUnit.SECONDS);

            Throwable failure = catchFailure(move);
            assertThat(errorCodeOf(failure)).isEqualTo(CategoryErrorCode.CATEGORY_IN_USE);
            assertThat(categoryRepository.findById(child.getId()).orElseThrow().getParentCategoryId())
                    .isEqualTo(parent.getId());
        } finally {
            commitItem.countDown();
            executor.shutdownNow();
        }
    }

    private int lockWaitingCount() {
        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM pg_stat_activity WHERE datname = current_database() AND wait_event_type = 'Lock'",
                Integer.class);
        return count == null ? 0 : count;
    }

    private static Throwable catchFailure(Future<?> future) throws Exception {
        try {
            future.get(30, TimeUnit.SECONDS);
            return null;
        } catch (java.util.concurrent.ExecutionException exception) {
            return exception.getCause();
        }
    }

    private static void awaitUninterruptibly(CountDownLatch latch) {
        try {
            latch.await(30, TimeUnit.SECONDS);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
        }
    }

    private Category saveChild(Category parent) {
        Category saved = categoryRepository.save(category(parent, uniqueCode("C"), "중분류"));
        createdCategoryIds.add(saved.getId());
        return saved;
    }

    private Category saveTopLevel() {
        Category saved = categoryRepository.save(category(null, uniqueCode("T"), "동시성"));
        createdCategoryIds.add(saved.getId());
        return saved;
    }

    private Object createChild(Long parentId) {
        var response = categoryService.createCategory(new CategoryCreateRequest(uniqueCode("C"), "하위", parentId));
        createdCategoryIds.add(response.id());
        return response;
    }

    private static String uniqueCode(String prefix) {
        return prefix + "-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
    }

    /** 두 요청을 같은 시점에 시작하고, 요청별로 실패하면 예외를, 성공하면 아무것도 담지 않은 실패 목록을 돌려준다. */
    private static List<Throwable> race(Callable<?> first, Callable<?> second) throws Exception {
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            List<Future<Throwable>> results = new ArrayList<>();
            for (Callable<?> request : List.of(first, second)) {
                results.add(executor.submit(() -> {
                    ready.countDown();
                    start.await();
                    try {
                        request.call();
                        return null;
                    } catch (Throwable failure) {
                        return failure;
                    }
                }));
            }
            assertThat(ready.await(10, TimeUnit.SECONDS)).isTrue();
            start.countDown();

            List<Throwable> failures = new ArrayList<>();
            for (Future<Throwable> result : results) {
                Throwable failure = result.get(30, TimeUnit.SECONDS);
                if (failure != null) {
                    failures.add(failure);
                }
            }
            return failures;
        } finally {
            executor.shutdownNow();
        }
    }

    private static void assertOnlyOneSucceeds(List<Throwable> failures, ErrorCode expected) {
        assertThat(failures).hasSize(1);
        assertThat(errorCodeOf(failures.getFirst())).isEqualTo(expected);
    }

    private static ErrorCode errorCodeOf(Throwable failure) {
        assertThat(failure).isInstanceOf(BusinessException.class);
        return ((BusinessException) failure).getErrorCode();
    }

    private void assertNoThirdLevel() {
        List<Category> categories = categoryRepository.findAllById(createdCategoryIds);
        Set<Long> childIds = new HashSet<>();
        categories.stream().filter(category -> !category.isTopLevel()).forEach(category -> childIds.add(category.getId()));
        assertThat(categories)
                .as("상위 분류가 중분류인 분류가 있으면 세 단계다")
                .noneMatch(category -> childIds.contains(category.getParentCategoryId()));
    }
}
