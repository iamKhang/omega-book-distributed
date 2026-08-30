package com.omegabook.server.domain;

import java.time.LocalDateTime;

import com.omegabook.common.enums.StoreAuditAction;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Một dòng nhật ký cửa hàng. Chỉ thêm, không sửa. */
@Entity
@Table(name = "StoreAudit")
public class StoreAudit {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	@Column(name = "auditID")
	private Long id;

	@Column(name = "storeID", nullable = false)
	private String storeId;

	@Column(name = "createdAt", nullable = false)
	private LocalDateTime createdAt;

	@Column(name = "actorID")
	private String actorId;

	@Enumerated(EnumType.STRING)
	@Column(name = "action", nullable = false, length = 20)
	private StoreAuditAction action;

	@Column(name = "detail", nullable = false, columnDefinition = "text")
	private String detail;

	protected StoreAudit() {
	}

	public StoreAudit(String storeId, LocalDateTime createdAt, String actorId, StoreAuditAction action, String detail) {
		this.storeId = storeId;
		this.createdAt = createdAt;
		this.actorId = actorId;
		this.action = action;
		this.detail = detail;
	}

	public Long getId() {
		return id;
	}

	public String getStoreId() {
		return storeId;
	}

	public LocalDateTime getCreatedAt() {
		return createdAt;
	}

	public String getActorId() {
		return actorId;
	}

	public StoreAuditAction getAction() {
		return action;
	}

	public String getDetail() {
		return detail;
	}
}
