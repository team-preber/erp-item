package com.preber.erpitem.item.application.service;

import static com.preber.erpitem.category.domain.fixture.CategoryFixture.category;
import static com.preber.erpitem.item.domain.fixture.ItemFixture.item;
import static org.assertj.core.api.Assertions.assertThat;

import com.preber.erpcommon.testsupport.container.EnablePostgresTestContainer;
import com.preber.erpitem.category.domain.model.Category;
import com.preber.erpitem.category.domain.repository.CategoryRepository;
import com.preber.erpitem.item.api.dto.request.ItemCreateRequest;
import com.preber.erpitem.item.api.dto.request.ItemStatusUpdateRequest;
import com.preber.erpitem.item.api.dto.request.ItemUpdateRequest;
import com.preber.erpitem.item.application.snapshot.ItemSnapshotSyncService;
import com.preber.erpitem.item.domain.model.Item;
import com.preber.erpitem.item.domain.model.ItemUnit;
import com.preber.erpitem.item.domain.repository.ItemRepository;
import com.preber.erpitem.item.exception.ItemErrorCode;
import com.preber.erpitem.item.exception.ItemException;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/**
 * 같은 부품 코드로 동시에 등록하는 경우와, 같은 부품을 동시에 수정하는 경우를 검증한다.
 * 요청마다 독립된 트랜잭션이 필요하므로 테스트 트랜잭션을 쓰지 않고, 만든 데이터는 직접 지운다.
 */
@SpringBootTest
@EnablePostgresTestContainer
class ItemServiceConcurrencyTest {

    // Inventory 없이 실행하므로 부품 스냅샷 동기화 호출을 막는다.
    @MockitoBean
    private ItemSnapshotSyncService itemSnapshotSyncService;

    private static final int REQUEST_COUNT = 5;
    private static final int ROUNDS = 30;

    @Autowired
    private ItemService itemService;

    @Autowired
    private ItemRepository itemRepository;

    @Autowired
    private CategoryRepository categoryRepository;

    private Category category;
    private String sku;

    @BeforeEach
    void setUp() {
        category = categoryRepository.save(category(null, "T-" + UUID.randomUUID().toString().substring(0, 8), "동시성"));
        sku = "C-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
    }

    @AfterEach
    void tearDown() {
        itemRepository.findAll().stream()
                .filter(saved -> saved.getCategory().getId().equals(category.getId()))
                .forEach(itemRepository::delete);
        categoryRepository.deleteById(category.getId());
    }

    @Test
    @DisplayName("같은 부품 코드로 동시에 등록하면 하나만 저장되고 나머지는 모두 ITEM_SKU_DUPLICATE다")
    void onlyOneSucceedsForSameSku() throws Exception {
        CountDownLatch ready = new CountDownLatch(REQUEST_COUNT);
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(REQUEST_COUNT);
        List<Future<Throwable>> results = new ArrayList<>();

        try {
            for (int i = 0; i < REQUEST_COUNT; i++) {
                results.add(executor.submit(() -> {
                    ready.countDown();
                    start.await();
                    try {
                        itemService.createItem(new ItemCreateRequest(
                                sku, "오일필터", category.getId(), null, ItemUnit.EA, 0L, 3_000L));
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

            assertThat(failures).hasSize(REQUEST_COUNT - 1);
            assertThat(failures).allSatisfy(failure ->
                    assertThat(failure).isInstanceOfSatisfying(ItemException.class, exception ->
                            assertThat(exception.getErrorCode()).isEqualTo(ItemErrorCode.ITEM_SKU_DUPLICATE)));
            assertThat(itemRepository.existsBySku(sku)).isTrue();
            assertThat(itemRepository.findAll()).filteredOn(item -> item.getSku().equals(sku)).hasSize(1);
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    @DisplayName("같은 부품을 정보 수정과 활성 상태 변경으로 동시에 바꾸면 두 변경이 모두 남는다")
    void keepsBothChangesWhenUpdateAndStatusChangeOverlap() throws Exception {
        for (int round = 0; round < ROUNDS; round++) {
            Item saved = itemRepository.save(item(category, uniqueSku()));
            Long itemId = saved.getId();

            List<Throwable> failures = race(
                    () -> itemService.updateItem(itemId, new ItemUpdateRequest(
                            "에어필터", category.getId(), "수정한 설명", ItemUnit.BOX, 20L, 5_000L)),
                    () -> itemService.changeItemStatus(itemId, new ItemStatusUpdateRequest(false)));

            assertThat(failures).as("%d번째 경쟁", round).isEmpty();
            Item result = itemRepository.findById(itemId).orElseThrow();
            assertThat(result.isActive()).as("%d번째 경쟁의 활성 상태", round).isFalse();
            assertThat(result.getName()).as("%d번째 경쟁의 부품명", round).isEqualTo("에어필터");
            assertThat(result.getUnitPrice()).isEqualTo(5_000L);
        }
    }

    private static String uniqueSku() {
        return "C-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
    }

    /** 두 요청을 같은 시점에 시작하고, 실패한 요청의 예외만 모아 돌려준다. */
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
}
