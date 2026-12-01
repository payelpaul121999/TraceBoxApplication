package com.tracebox.inventory.transaction;

import com.tracebox.inventory.common.enums.StockOperation;
import com.tracebox.inventory.item.Item;
import com.tracebox.inventory.stock.StockUpdateRequest;
import com.tracebox.inventory.user.User;
import jakarta.persistence.*;
import org.hibernate.annotations.CreationTimestamp;

import java.time.Instant;

/** Immutable ledger row written when an approved request changes inventory. */
@Entity
@Table(name = "stock_transactions")
public class StockTransaction {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "item_id", nullable = false, updatable = false)
    private Item item;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "request_id", nullable = false, unique = true, updatable = false)
    private StockUpdateRequest request;

    @Enumerated(EnumType.STRING)
    @Column(name = "transaction_type", nullable = false, length = 20, updatable = false)
    private StockOperation transactionType;

    @Column(nullable = false, updatable = false)
    private int quantity;

    @Column(name = "previous_quantity", nullable = false, updatable = false)
    private int previousQuantity;

    @Column(name = "new_quantity", nullable = false, updatable = false)
    private int newQuantity;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "approved_by", nullable = false, updatable = false)
    private User approvedBy;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected StockTransaction() { }

    public StockTransaction(Item item, StockUpdateRequest request, StockOperation transactionType,
                            int quantity, int previousQuantity, int newQuantity, User approvedBy) {
        this.item = item;
        this.request = request;
        this.transactionType = transactionType;
        this.quantity = quantity;
        this.previousQuantity = previousQuantity;
        this.newQuantity = newQuantity;
        this.approvedBy = approvedBy;
    }

    public Long getId() { return id; }
    public Item getItem() { return item; }
    public StockUpdateRequest getRequest() { return request; }
    public StockOperation getTransactionType() { return transactionType; }
    public int getQuantity() { return quantity; }
    public int getPreviousQuantity() { return previousQuantity; }
    public int getNewQuantity() { return newQuantity; }
    public User getApprovedBy() { return approvedBy; }
    public Instant getCreatedAt() { return createdAt; }
}
