package com.tracebox.inventory.stock;

import com.tracebox.inventory.common.enums.RequestStatus;
import com.tracebox.inventory.common.enums.StockOperation;
import com.tracebox.inventory.item.Item;
import com.tracebox.inventory.qrcode.ItemQrCode;
import com.tracebox.inventory.user.User;
import jakarta.persistence.*;
import org.hibernate.annotations.CreationTimestamp;

import java.time.Instant;

@Entity
@Table(name = "stock_update_requests")
public class StockUpdateRequest {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "item_id", nullable = false, updatable = false)
    private Item item;

    /** Null when the request was submitted by itemId instead of a scanned QR token. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "qr_code_id", updatable = false)
    private ItemQrCode qrCode;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false, updatable = false)
    private User user;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20, updatable = false)
    private StockOperation operation;

    @Column(nullable = false, updatable = false)
    private int quantity;

    @Column(length = 500)
    private String remarks;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private RequestStatus status = RequestStatus.PENDING;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "reviewed_by")
    private User reviewedBy;

    @Column(name = "reviewed_at")
    private Instant reviewedAt;

    @Column(name = "rejection_reason", length = 500)
    private String rejectionReason;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected StockUpdateRequest() { }

    public StockUpdateRequest(Item item, ItemQrCode qrCode, User user,
                              StockOperation operation, int quantity, String remarks) {
        this.item = item;
        this.qrCode = qrCode;
        this.user = user;
        this.operation = operation;
        this.quantity = quantity;
        this.remarks = remarks;
    }

    public boolean isPending() { return status == RequestStatus.PENDING; }

    public Long getId() { return id; }
    public Item getItem() { return item; }
    public ItemQrCode getQrCode() { return qrCode; }
    public User getUser() { return user; }
    public StockOperation getOperation() { return operation; }
    public int getQuantity() { return quantity; }
    public String getRemarks() { return remarks; }
    public RequestStatus getStatus() { return status; }
    public void setStatus(RequestStatus status) { this.status = status; }
    public User getReviewedBy() { return reviewedBy; }
    public void setReviewedBy(User reviewedBy) { this.reviewedBy = reviewedBy; }
    public Instant getReviewedAt() { return reviewedAt; }
    public void setReviewedAt(Instant reviewedAt) { this.reviewedAt = reviewedAt; }
    public String getRejectionReason() { return rejectionReason; }
    public void setRejectionReason(String rejectionReason) { this.rejectionReason = rejectionReason; }
    public Instant getCreatedAt() { return createdAt; }
}
