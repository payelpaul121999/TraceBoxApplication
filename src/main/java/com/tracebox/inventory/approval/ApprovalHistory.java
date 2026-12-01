package com.tracebox.inventory.approval;

import com.tracebox.inventory.common.enums.ApprovalAction;
import com.tracebox.inventory.stock.StockUpdateRequest;
import com.tracebox.inventory.user.User;
import jakarta.persistence.*;
import org.hibernate.annotations.CreationTimestamp;

import java.time.Instant;

@Entity
@Table(name = "approval_history")
public class ApprovalHistory {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "request_id", nullable = false, unique = true, updatable = false)
    private StockUpdateRequest request;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "admin_id", nullable = false, updatable = false)
    private User admin;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20, updatable = false)
    private ApprovalAction action;

    @Column(length = 500, updatable = false)
    private String comments;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected ApprovalHistory() { }

    public ApprovalHistory(StockUpdateRequest request, User admin, ApprovalAction action, String comments) {
        this.request = request;
        this.admin = admin;
        this.action = action;
        this.comments = comments;
    }

    public Long getId() { return id; }
    public StockUpdateRequest getRequest() { return request; }
    public User getAdmin() { return admin; }
    public ApprovalAction getAction() { return action; }
    public String getComments() { return comments; }
    public Instant getCreatedAt() { return createdAt; }
}
