package com.tracebox.inventory.integration;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.test.web.servlet.MvcResult;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class InventoryWorkflowIT extends AbstractIntegrationTest {

    // ------------------------------------------------------------------ the example from the spec

    @Test
    void laptopExample_scanRequestApprove_stock20becomes25() throws Exception {
        String admin = adminToken();
        TestUser user = registerUser();
        long itemId = createItem(admin, 20);
        Qr qr = createQr(admin, itemId);

        // 1-3: user scans, backend validates and returns item + stock
        call(HttpMethod.POST, "/api/v1/user/qr/validate", user.token(), Map.of("qrToken", qr.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.itemName").value("Laptop"))
                .andExpect(jsonPath("$.data.category").value("Electronics"))
                .andExpect(jsonPath("$.data.unit").value("pcs"))
                .andExpect(jsonPath("$.data.availableQuantity").value(20));

        // 4-6: STOCK_IN 5 is saved as PENDING and inventory stays 20
        long requestId = submitRequest(user.token(), qr.token(), "STOCK_IN", 5);
        call(HttpMethod.GET, "/api/v1/user/stock-requests/" + requestId, user.token(), null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("PENDING"));
        assertThat(stockOf(admin, itemId)).isEqualTo(20);
        call(HttpMethod.GET, "/api/v1/user/inventory/" + itemId, user.token(), null)
                .andExpect(jsonPath("$.data.availableQuantity").value(20));

        // 7-13: admin approves -> inventory 25, request APPROVED, transaction + history recorded
        call(HttpMethod.POST, "/api/v1/admin/approvals/" + requestId + "/approve", admin, Map.of("comments", "ok"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("APPROVED"));
        assertThat(stockOf(admin, itemId)).isEqualTo(25);

        call(HttpMethod.GET, "/api/v1/admin/inventory/" + itemId + "/transactions", admin, null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(1))
                .andExpect(jsonPath("$.data.content[0].transactionType").value("STOCK_IN"))
                .andExpect(jsonPath("$.data.content[0].previousQuantity").value(20))
                .andExpect(jsonPath("$.data.content[0].newQuantity").value(25));
        call(HttpMethod.GET, "/api/v1/admin/approvals/history?action=APPROVED&size=100", admin, null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content[?(@.requestId == " + requestId + ")]").isNotEmpty());
        call(HttpMethod.GET, "/api/v1/admin/approvals/" + requestId, admin, null)
                .andExpect(jsonPath("$.data.decision.action").value("APPROVED"))
                .andExpect(jsonPath("$.data.currentStock").value(25));
    }

    @Test
    void stockOut_isApprovedAndReducesStock() throws Exception {
        String admin = adminToken();
        TestUser user = registerUser();
        long itemId = createItem(admin, 10);
        Qr qr = createQr(admin, itemId);

        long requestId = submitRequest(user.token(), qr.token(), "STOCK_OUT", 4);
        assertThat(approveStatus(admin, requestId)).isEqualTo(200);

        assertThat(stockOf(admin, itemId)).isEqualTo(6);
    }

    // ------------------------------------------------------------------ approval rules

    @Test
    void approvingTwice_orRejectingAfterApproval_isConflict_andStockChangesOnlyOnce() throws Exception {
        String admin = adminToken();
        TestUser user = registerUser();
        long itemId = createItem(admin, 20);
        long requestId = submitRequest(user.token(), createQr(admin, itemId).token(), "STOCK_IN", 5);

        assertThat(approveStatus(admin, requestId)).isEqualTo(200);
        call(HttpMethod.POST, "/api/v1/admin/approvals/" + requestId + "/approve", admin, null)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value(containsString("already been approved")));
        call(HttpMethod.POST, "/api/v1/admin/approvals/" + requestId + "/reject", admin, Map.of("reason", "too late"))
                .andExpect(status().isConflict());

        assertThat(stockOf(admin, itemId)).isEqualTo(25);
        call(HttpMethod.GET, "/api/v1/admin/inventory/" + itemId + "/transactions", admin, null)
                .andExpect(jsonPath("$.data.totalElements").value(1));
    }

    @Test
    void rejection_storesReason_keepsStock_createsNoTransaction_andCannotBeApprovedLater() throws Exception {
        String admin = adminToken();
        TestUser user = registerUser();
        long itemId = createItem(admin, 20);
        long requestId = submitRequest(user.token(), createQr(admin, itemId).token(), "STOCK_OUT", 5);

        call(HttpMethod.POST, "/api/v1/admin/approvals/" + requestId + "/reject", admin,
                Map.of("reason", "Not authorised", "comments", "Ask your manager"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("REJECTED"))
                .andExpect(jsonPath("$.data.rejectionReason").value("Not authorised"));

        assertThat(stockOf(admin, itemId)).isEqualTo(20);
        call(HttpMethod.GET, "/api/v1/admin/inventory/" + itemId + "/transactions", admin, null)
                .andExpect(jsonPath("$.data.totalElements").value(0));
        call(HttpMethod.GET, "/api/v1/user/stock-requests/" + requestId, user.token(), null)
                .andExpect(jsonPath("$.data.status").value("REJECTED"))
                .andExpect(jsonPath("$.data.rejectionReason").value("Not authorised"));
        call(HttpMethod.GET, "/api/v1/admin/approvals/history?action=REJECTED&size=100", admin, null)
                .andExpect(jsonPath("$.data.content[?(@.requestId == " + requestId + ")]").isNotEmpty());

        assertThat(approveStatus(admin, requestId)).isEqualTo(409);
        assertThat(stockOf(admin, itemId)).isEqualTo(20);
    }

    @Test
    void rejection_requiresAReason() throws Exception {
        String admin = adminToken();
        TestUser user = registerUser();
        long requestId = submitRequest(user.token(), createQr(admin, createItem(admin, 5)).token(), "STOCK_IN", 1);

        call(HttpMethod.POST, "/api/v1/admin/approvals/" + requestId + "/reject", admin, Map.of("reason", " "))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.data.reason").exists());
    }

    @Test
    void insufficientStock_failsWith409_andLeavesTheRequestPending() throws Exception {
        String admin = adminToken();
        TestUser user = registerUser();
        long itemId = createItem(admin, 3);
        long requestId = submitRequest(user.token(), createQr(admin, itemId).token(), "STOCK_OUT", 10);

        call(HttpMethod.POST, "/api/v1/admin/approvals/" + requestId + "/approve", admin, null)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value(containsString("Insufficient stock")));

        assertThat(stockOf(admin, itemId)).isEqualTo(3);
        call(HttpMethod.GET, "/api/v1/admin/approvals/" + requestId, admin, null)
                .andExpect(jsonPath("$.data.request.status").value("PENDING"))
                .andExpect(jsonPath("$.data.decision").doesNotExist());
        call(HttpMethod.GET, "/api/v1/admin/inventory/" + itemId + "/transactions", admin, null)
                .andExpect(jsonPath("$.data.totalElements").value(0));
    }

    @Test
    void pendingQueueAndFilters_work() throws Exception {
        String admin = adminToken();
        TestUser user = registerUser();
        long itemId = createItem(admin, 5);
        long requestId = submitRequest(user.token(), createQr(admin, itemId).token(), "STOCK_IN", 1);

        call(HttpMethod.GET, "/api/v1/admin/approvals/pending?size=100", admin, null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content[?(@.id == " + requestId + ")]").isNotEmpty());
        call(HttpMethod.GET, "/api/v1/admin/approvals?status=PENDING&from=2000-01-01&to=2999-12-31&size=100", admin, null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content[?(@.id == " + requestId + ")]").isNotEmpty());
        call(HttpMethod.GET, "/api/v1/admin/approvals?from=2999-01-01", admin, null)
                .andExpect(jsonPath("$.data.totalElements").value(0));
        call(HttpMethod.GET, "/api/v1/admin/approvals?from=2026-02-01&to=2026-01-01", admin, null)
                .andExpect(status().isBadRequest());
        call(HttpMethod.GET, "/api/v1/admin/approvals/pending?sortBy=password", admin, null)
                .andExpect(status().isBadRequest());
    }

    // ------------------------------------------------------------------ user-side rules

    @Test
    void users_cannotSeeEachOthersRequests() throws Exception {
        String admin = adminToken();
        TestUser alice = registerUser();
        TestUser bob = registerUser();
        long requestId = submitRequest(alice.token(), createQr(admin, createItem(admin, 5)).token(), "STOCK_IN", 1);

        call(HttpMethod.GET, "/api/v1/user/stock-requests/" + requestId, alice.token(), null).andExpect(status().isOk());
        call(HttpMethod.GET, "/api/v1/user/stock-requests/" + requestId, bob.token(), null).andExpect(status().isNotFound());
        call(HttpMethod.GET, "/api/v1/user/stock-requests", bob.token(), null)
                .andExpect(jsonPath("$.data.totalElements").value(0));
        call(HttpMethod.GET, "/api/v1/user/stock-requests", alice.token(), null)
                .andExpect(jsonPath("$.data.totalElements").value(1));
    }

    @Test
    void stockRequestValidation_isEnforced() throws Exception {
        String admin = adminToken();
        TestUser user = registerUser();
        long itemId = createItem(admin, 5);
        Qr qr = createQr(admin, itemId);

        call(HttpMethod.POST, "/api/v1/user/stock-requests", user.token(),
                Map.of("qrToken", qr.token(), "operation", "STOCK_IN", "quantity", 0))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.data.quantity").exists());
        call(HttpMethod.POST, "/api/v1/user/stock-requests", user.token(),
                Map.of("qrToken", qr.token(), "operation", "STOCK_IN", "quantity", -5))
                .andExpect(status().isBadRequest());
        call(HttpMethod.POST, "/api/v1/user/stock-requests", user.token(),
                Map.of("qrToken", qr.token(), "operation", "TELEPORT", "quantity", 1))
                .andExpect(status().isBadRequest());
        call(HttpMethod.POST, "/api/v1/user/stock-requests", user.token(),
                Map.of("operation", "STOCK_IN", "quantity", 1))
                .andExpect(status().isBadRequest());
        call(HttpMethod.POST, "/api/v1/user/stock-requests", user.token(),
                Map.of("itemId", itemId + 100000, "operation", "STOCK_IN", "quantity", 1))
                .andExpect(status().isNotFound());
        assertThat(stockOf(admin, itemId)).isEqualTo(5);
    }

    @Test
    void invalidAndDeactivatedQrCodes_areRejectedEverywhere() throws Exception {
        String admin = adminToken();
        TestUser user = registerUser();
        Qr qr = createQr(admin, createItem(admin, 5));

        call(HttpMethod.POST, "/api/v1/user/qr/validate", user.token(), Map.of("qrToken", "QR-DEADBEEFDEADBEEF"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Invalid QR code"));
        call(HttpMethod.POST, "/api/v1/user/qr/validate", user.token(), Map.of("qrToken", "not-a-qr"))
                .andExpect(status().isBadRequest());

        call(HttpMethod.PATCH, "/api/v1/admin/qr/" + qr.id() + "/deactivate", admin, null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("INACTIVE"));

        call(HttpMethod.POST, "/api/v1/user/qr/validate", user.token(), Map.of("qrToken", qr.token()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(containsString("deactivated")));
        call(HttpMethod.POST, "/api/v1/user/stock-requests", user.token(),
                Map.of("qrToken", qr.token(), "operation", "STOCK_IN", "quantity", 1))
                .andExpect(status().isBadRequest());
    }

    @Test
    void inactiveItems_cannotBeScannedRequestedOrViewedByUsers() throws Exception {
        String admin = adminToken();
        TestUser user = registerUser();
        long itemId = createItem(admin, 5);
        Qr qr = createQr(admin, itemId);

        call(HttpMethod.DELETE, "/api/v1/admin/items/" + itemId, admin, null).andExpect(status().isOk());

        call(HttpMethod.POST, "/api/v1/user/qr/validate", user.token(), Map.of("qrToken", qr.token()))
                .andExpect(status().isBadRequest());
        call(HttpMethod.POST, "/api/v1/user/stock-requests", user.token(),
                Map.of("itemId", itemId, "operation", "STOCK_IN", "quantity", 1))
                .andExpect(status().isBadRequest());
        call(HttpMethod.GET, "/api/v1/user/inventory/" + itemId, user.token(), null).andExpect(status().isNotFound());
        // still visible (as inactive) to the admin: soft delete keeps history
        call(HttpMethod.GET, "/api/v1/admin/items/" + itemId, admin, null)
                .andExpect(jsonPath("$.data.active").value(false));
    }

    // ------------------------------------------------------------------ items and QR management

    @Test
    void itemManagement_duplicateSkuSearchFilterUpdate() throws Exception {
        String admin = adminToken();
        String sku = unique("DUP-").toUpperCase();
        Map<String, Object> body = Map.of("itemName", "Chair", "sku", sku, "category", "Furniture",
                "unit", "pcs", "minStockLevel", 1, "initialQuantity", 2);

        call(HttpMethod.POST, "/api/v1/admin/items", admin, body).andExpect(status().isCreated());
        call(HttpMethod.POST, "/api/v1/admin/items", admin, body).andExpect(status().isConflict());
        call(HttpMethod.POST, "/api/v1/admin/items", admin,
                Map.of("itemName", "Chair", "sku", sku.toLowerCase(), "category", "Furniture", "unit", "pcs", "minStockLevel", 1))
                .andExpect(status().isConflict());
        call(HttpMethod.POST, "/api/v1/admin/items", admin, Map.of("sku", "NO-NAME", "category", "x", "unit", "y", "minStockLevel", 1))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.data.itemName").exists());

        MvcResult search = call(HttpMethod.GET, "/api/v1/admin/items/search?q=" + sku.toLowerCase(), admin, null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(1))
                .andExpect(jsonPath("$.data.content[0].availableQuantity").value(2))
                .andReturn();
        long id = readLong(search, "$.data.content[0].id");

        call(HttpMethod.GET, "/api/v1/admin/items?category=furniture&size=100", admin, null)
                .andExpect(jsonPath("$.data.content[?(@.id == " + id + ")]").isNotEmpty());

        call(HttpMethod.PUT, "/api/v1/admin/items/" + id, admin, Map.of("itemName", "Office Chair", "sku", sku,
                "category", "Furniture", "unit", "pcs", "minStockLevel", 3))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.itemName").value("Office Chair"))
                .andExpect(jsonPath("$.data.minStockLevel").value(3))
                .andExpect(jsonPath("$.data.availableQuantity").value(2));
        call(HttpMethod.GET, "/api/v1/admin/items/999999999", admin, null).andExpect(status().isNotFound());
    }

    @Test
    void lowStockEndpoint_listsItemsAtOrBelowTheirMinimum() throws Exception {
        String admin = adminToken();
        long lowItem = createItem(admin, 2);      // min level is 5 -> low
        long healthyItem = createItem(admin, 50);

        call(HttpMethod.GET, "/api/v1/admin/inventory/low-stock?size=100", admin, null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content[?(@.itemId == " + lowItem + ")]").isNotEmpty())
                .andExpect(jsonPath("$.data.content[?(@.itemId == " + healthyItem + ")]").isEmpty());
        call(HttpMethod.GET, "/api/v1/admin/inventory?size=100", admin, null)
                .andExpect(jsonPath("$.data.content[?(@.itemId == " + healthyItem + ")]").isNotEmpty());
    }

    @Test
    void qrLifecycle_regenerateDeactivateDownload() throws Exception {
        String admin = adminToken();
        long itemId = createItem(admin, 5);
        Qr first = createQr(admin, itemId);

        call(HttpMethod.POST, "/api/v1/admin/items/" + itemId + "/qr", admin, null).andExpect(status().isConflict());

        MvcResult regenerated = call(HttpMethod.POST, "/api/v1/admin/items/" + itemId + "/qr?regenerate=true", admin, null)
                .andExpect(status().isCreated()).andReturn();
        String secondToken = read(regenerated, "$.data.qrToken");
        long secondId = readLong(regenerated, "$.data.id");
        assertThat(secondToken).isNotEqualTo(first.token()).matches("^QR-[0-9A-F]{16}$");

        call(HttpMethod.GET, "/api/v1/admin/items/" + itemId + "/qr", admin, null)
                .andExpect(jsonPath("$.data.length()").value(2))
                .andExpect(jsonPath("$.data[0].status").value("ACTIVE"))
                .andExpect(jsonPath("$.data[1].status").value("INACTIVE"));

        // the old code is dead, the new one works
        TestUser user = registerUser();
        call(HttpMethod.POST, "/api/v1/user/qr/validate", user.token(), Map.of("qrToken", first.token()))
                .andExpect(status().isBadRequest());
        call(HttpMethod.POST, "/api/v1/user/qr/validate", user.token(), Map.of("qrToken", secondToken))
                .andExpect(status().isOk());

        MvcResult png = call(HttpMethod.GET, "/api/v1/admin/qr/" + secondId + "/download", admin, null)
                .andExpect(status().isOk())
                .andExpect(content().contentType("image/png"))
                .andReturn();
        byte[] bytes = png.getResponse().getContentAsByteArray();
        assertThat(bytes).startsWith(0x89, 'P', 'N', 'G');
        call(HttpMethod.GET, "/api/v1/admin/qr/" + first.id() + "/download", admin, null)
                .andExpect(status().isBadRequest());
    }
}
