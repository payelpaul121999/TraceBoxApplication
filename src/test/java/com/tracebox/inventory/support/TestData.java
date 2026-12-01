package com.tracebox.inventory.support;

import com.tracebox.inventory.common.enums.RoleName;
import com.tracebox.inventory.common.enums.StockOperation;
import com.tracebox.inventory.item.Item;
import com.tracebox.inventory.qrcode.ItemQrCode;
import com.tracebox.inventory.role.Role;
import com.tracebox.inventory.stock.StockUpdateRequest;
import com.tracebox.inventory.user.User;
import org.springframework.test.util.ReflectionTestUtils;

/** Builds entities for unit tests (ids are normally assigned by the database, so set them by reflection). */
public final class TestData {

    private TestData() { }

    public static Role role(RoleName name) {
        Role role = new Role(name, name.name());
        ReflectionTestUtils.setField(role, "id", name == RoleName.ADMIN ? 1L : 2L);
        return role;
    }

    public static User user(Long id, RoleName roleName, String email) {
        User user = new User(role(roleName), "Test " + roleName, email, "HASH");
        ReflectionTestUtils.setField(user, "id", id);
        return user;
    }

    public static Item item(Long id, String sku, User creator) {
        Item item = new Item("Laptop", sku, "Test laptop", "Electronics", "pcs", 5, creator);
        ReflectionTestUtils.setField(item, "id", id);
        return item;
    }

    public static ItemQrCode qr(Long id, Item item, String token) {
        ItemQrCode qr = new ItemQrCode(item, token);
        ReflectionTestUtils.setField(qr, "id", id);
        return qr;
    }

    public static StockUpdateRequest request(Long id, Item item, ItemQrCode qr, User user,
                                             StockOperation operation, int quantity) {
        StockUpdateRequest request = new StockUpdateRequest(item, qr, user, operation, quantity, null);
        ReflectionTestUtils.setField(request, "id", id);
        return request;
    }
}
