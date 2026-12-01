package com.tracebox.inventory.qrcode;

import com.tracebox.inventory.common.enums.QrStatus;
import com.tracebox.inventory.item.Item;
import jakarta.persistence.*;
import org.hibernate.annotations.CreationTimestamp;

import java.time.Instant;

@Entity
@Table(name = "item_qr_codes")
public class ItemQrCode {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "item_id", nullable = false, updatable = false)
    private Item item;

    /** Random opaque token, e.g. QR-8F7A92BC. The database item id is never exposed. */
    @Column(name = "qr_token", nullable = false, unique = true, length = 64, updatable = false)
    private String qrToken;

    @Column(name = "qr_image_url", length = 500)
    private String qrImageUrl;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private QrStatus status = QrStatus.ACTIVE;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected ItemQrCode() { }

    public ItemQrCode(Item item, String qrToken) {
        this.item = item;
        this.qrToken = qrToken;
    }

    public boolean isActive() { return status == QrStatus.ACTIVE; }

    public Long getId() { return id; }
    public Item getItem() { return item; }
    public String getQrToken() { return qrToken; }
    public String getQrImageUrl() { return qrImageUrl; }
    public void setQrImageUrl(String qrImageUrl) { this.qrImageUrl = qrImageUrl; }
    public QrStatus getStatus() { return status; }
    public void setStatus(QrStatus status) { this.status = status; }
    public Instant getCreatedAt() { return createdAt; }
}
