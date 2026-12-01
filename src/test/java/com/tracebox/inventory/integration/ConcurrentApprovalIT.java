package com.tracebox.inventory.integration;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

/**
 * Proves the pessimistic-locking design against real PostgreSQL: simultaneous approvals
 * must never double-apply a request nor drive stock negative.
 */
class ConcurrentApprovalIT extends AbstractIntegrationTest {

    private List<Integer> runSimultaneously(List<Callable<Integer>> tasks) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(tasks.size());
        CyclicBarrier startTogether = new CyclicBarrier(tasks.size());
        try {
            List<Future<Integer>> futures = new ArrayList<>();
            for (Callable<Integer> task : tasks) {
                futures.add(pool.submit(() -> {
                    startTogether.await(30, TimeUnit.SECONDS);
                    return task.call();
                }));
            }
            List<Integer> statuses = new ArrayList<>();
            for (Future<Integer> future : futures) {
                statuses.add(future.get(90, TimeUnit.SECONDS));
            }
            Collections.sort(statuses);
            return statuses;
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void sameRequestApprovedTwiceAtTheSameTime_isAppliedExactlyOnce() throws Exception {
        String admin = adminToken();
        TestUser user = registerUser();
        long itemId = createItem(admin, 20);
        long requestId = submitRequest(user.token(), createQr(admin, itemId).token(), "STOCK_IN", 5);

        List<Integer> statuses = runSimultaneously(List.of(
                () -> approveStatus(admin, requestId),
                () -> approveStatus(admin, requestId)));

        assertThat(statuses).containsExactly(200, 409);
        assertThat(stockOf(admin, itemId)).isEqualTo(25);          // 20 + 5, not 30
        call(HttpMethod.GET, "/api/v1/admin/inventory/" + itemId + "/transactions", admin, null)
                .andExpect(jsonPath("$.data.totalElements").value(1));
    }

    @Test
    void sameRequestApprovedAndRejectedAtTheSameTime_hasExactlyOneOutcome() throws Exception {
        String admin = adminToken();
        TestUser user = registerUser();
        long itemId = createItem(admin, 20);
        long requestId = submitRequest(user.token(), createQr(admin, itemId).token(), "STOCK_IN", 5);

        List<Integer> statuses = runSimultaneously(List.of(
                () -> approveStatus(admin, requestId),
                () -> call(HttpMethod.POST, "/api/v1/admin/approvals/" + requestId + "/reject", admin,
                        java.util.Map.of("reason", "race")).andReturn().getResponse().getStatus()));

        assertThat(statuses).containsExactly(200, 409);
        long stock = stockOf(admin, itemId);
        // stock is 25 if the approval won and 20 if the rejection won - never anything else
        assertThat(stock).isIn(20L, 25L);
        call(HttpMethod.GET, "/api/v1/admin/inventory/" + itemId + "/transactions", admin, null)
                .andExpect(jsonPath("$.data.totalElements").value(stock == 25 ? 1 : 0));
    }

    @Test
    void competingStockOutRequests_neverMakeInventoryNegative() throws Exception {
        String admin = adminToken();
        TestUser user = registerUser();
        long itemId = createItem(admin, 10);
        Qr qr = createQr(admin, itemId);
        long first = submitRequest(user.token(), qr.token(), "STOCK_OUT", 8);
        long second = submitRequest(user.token(), qr.token(), "STOCK_OUT", 8);

        List<Integer> statuses = runSimultaneously(List.of(
                () -> approveStatus(admin, first),
                () -> approveStatus(admin, second)));

        assertThat(statuses).containsExactly(200, 409);            // only one 8 fits into 10
        assertThat(stockOf(admin, itemId)).isEqualTo(2);
    }

    @Test
    void manyConcurrentStockOuts_exactlyAsManyAsFitAreApproved() throws Exception {
        String admin = adminToken();
        TestUser user = registerUser();
        long itemId = createItem(admin, 10);
        Qr qr = createQr(admin, itemId);
        List<Long> requestIds = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            requestIds.add(submitRequest(user.token(), qr.token(), "STOCK_OUT", 3));
        }

        List<Callable<Integer>> tasks = new ArrayList<>();
        for (long id : requestIds) {
            tasks.add(() -> approveStatus(admin, id));
        }
        List<Integer> statuses = runSimultaneously(tasks);

        assertThat(statuses).containsExactly(200, 200, 200, 409, 409);   // 3 x 3 = 9 <= 10 < 12
        assertThat(stockOf(admin, itemId)).isEqualTo(1);
        call(HttpMethod.GET, "/api/v1/admin/inventory/" + itemId + "/transactions?sortBy=id&direction=asc", admin, null)
                .andExpect(jsonPath("$.data.totalElements").value(3))
                .andExpect(jsonPath("$.data.content[0].previousQuantity").value(10))
                .andExpect(jsonPath("$.data.content[2].newQuantity").value(1));
    }
}
