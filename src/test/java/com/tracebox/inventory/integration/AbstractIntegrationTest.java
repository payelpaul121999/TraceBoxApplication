package com.tracebox.inventory.integration;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.jayway.jsonpath.JsonPath;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Boots the full application against a real PostgreSQL (Testcontainers) so Flyway migrations,
 * Hibernate mappings, row locking, security rules and JSON contracts are all exercised for real.
 * Skipped automatically when Docker is not available. One container is shared by all subclasses.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers(disabledWithoutDocker = true)
public abstract class AbstractIntegrationTest {

    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine");

    protected static final String ADMIN_EMAIL = "admin@tracebox.test";
    protected static final String ADMIN_PASSWORD = "Adm1n#Passw0rd";
    protected static final String USER_PASSWORD = "Passw0rd#1";

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        POSTGRES.start();                                   // idempotent; only runs when a context is built
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
        registry.add("app.jwt.secret", () -> Base64.getEncoder()
                .encodeToString("integration-test-secret-key-0123456789-abcdef".getBytes(StandardCharsets.UTF_8)));
        registry.add("app.admin-bootstrap.enabled", () -> "true");
        registry.add("app.admin-bootstrap.email", () -> ADMIN_EMAIL);
        registry.add("app.admin-bootstrap.password", () -> ADMIN_PASSWORD);
    }

    @Autowired protected MockMvc mockMvc;
    @Autowired protected ObjectMapper objectMapper;

    protected record TestUser(long id, String email, String token) { }

    protected record Qr(long id, String token) { }

    // ---------------------------------------------------------------- low level helpers

    protected ResultActions call(HttpMethod method, String url, String token, Object body) throws Exception {
        MockHttpServletRequestBuilder builder =
                MockMvcRequestBuilders.request(method, url).contentType(MediaType.APPLICATION_JSON);
        if (token != null) {
            builder.header("Authorization", "Bearer " + token);
        }
        if (body != null) {
            builder.content(objectMapper.writeValueAsString(body));
        }
        return mockMvc.perform(builder);
    }

    protected static <T> T read(MvcResult result, String jsonPath) throws Exception {
        return JsonPath.read(result.getResponse().getContentAsString(), jsonPath);
    }

    protected static long readLong(MvcResult result, String jsonPath) throws Exception {
        Number number = read(result, jsonPath);
        return number.longValue();
    }

    protected static String unique(String prefix) {
        return prefix + UUID.randomUUID().toString().replace("-", "").substring(0, 10);
    }

    // ---------------------------------------------------------------- domain helpers

    protected String login(String email, String password) throws Exception {
        MvcResult result = call(HttpMethod.POST, "/api/v1/auth/login", null,
                Map.of("email", email, "password", password))
                .andExpect(status().isOk()).andReturn();
        return read(result, "$.data.accessToken");
    }

    protected String adminToken() throws Exception {
        return login(ADMIN_EMAIL, ADMIN_PASSWORD);
    }

    protected TestUser registerUser() throws Exception {
        String email = unique("user-") + "@test.com";
        MvcResult result = call(HttpMethod.POST, "/api/v1/auth/register", null, Map.of(
                "name", "Test User", "email", email, "password", USER_PASSWORD))
                .andExpect(status().isCreated()).andReturn();
        return new TestUser(readLong(result, "$.data.id"), email, login(email, USER_PASSWORD));
    }

    /** Creates an active item with the given opening stock and minimum level 5. Returns its id. */
    protected long createItem(String adminToken, int initialQuantity) throws Exception {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("itemName", "Laptop");
        body.put("sku", unique("SKU-").toUpperCase());
        body.put("description", "Integration test item");
        body.put("category", "Electronics");
        body.put("unit", "pcs");
        body.put("minStockLevel", 5);
        body.put("initialQuantity", initialQuantity);
        MvcResult result = call(HttpMethod.POST, "/api/v1/admin/items", adminToken, body)
                .andExpect(status().isCreated()).andReturn();
        return readLong(result, "$.data.id");
    }

    protected Qr createQr(String adminToken, long itemId) throws Exception {
        MvcResult result = call(HttpMethod.POST, "/api/v1/admin/items/" + itemId + "/qr", adminToken, null)
                .andExpect(status().isCreated()).andReturn();
        return new Qr(readLong(result, "$.data.id"), read(result, "$.data.qrToken"));
    }

    /** Submits a stock request using a scanned QR token. Returns the request id. */
    protected long submitRequest(String userToken, String qrToken, String operation, int quantity) throws Exception {
        MvcResult result = call(HttpMethod.POST, "/api/v1/user/stock-requests", userToken, Map.of(
                "qrToken", qrToken, "operation", operation, "quantity", quantity, "remarks", "integration test"))
                .andExpect(status().isCreated()).andReturn();
        return readLong(result, "$.data.id");
    }

    protected long stockOf(String adminToken, long itemId) throws Exception {
        MvcResult result = call(HttpMethod.GET, "/api/v1/admin/items/" + itemId, adminToken, null)
                .andExpect(status().isOk()).andReturn();
        return readLong(result, "$.data.availableQuantity");
    }

    protected int approveStatus(String adminToken, long requestId) throws Exception {
        return call(HttpMethod.POST, "/api/v1/admin/approvals/" + requestId + "/approve", adminToken, null)
                .andReturn().getResponse().getStatus();
    }
}
