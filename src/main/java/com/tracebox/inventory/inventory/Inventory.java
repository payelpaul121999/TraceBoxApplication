package com.tracebox.inventory.inventory;

import com.tracebox.inventory.item.Item;
import jakarta.persistence.*;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.Instant;

@Entity
@Table(name = "inventory")
public class Inventory {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "item_id", nullable = false, unique = true, updatable = false)
    private Item item;

    @Column(name = "available_quantity", nullable = false)
    private int availableQuantity;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected Inventory() { }

    public Inventory(Item item, int availableQuantity) {
        this.item = item;
        this.availableQuantity = availableQuantity;
    }

    public Long getId() { return id; }
    public Item getItem() { return item; }
    public int getAvailableQuantity() { return availableQuantity; }
    public void setAvailableQuantity(int availableQuantity) { this.availableQuantity = availableQuantity; }
    public Instant getUpdatedAt() { return updatedAt; }
}
