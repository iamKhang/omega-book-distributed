package com.omegabook.server.domain;

import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Một lần đổi cài đặt hệ thống hoặc thông tin doanh nghiệp. Chỉ thêm, không sửa. */
@Entity
@Table(name = "SystemSettingAudit")
public class SystemSettingAudit {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	@Column(name = "auditID")
	private Long id;

	@Column(name = "createdAt", nullable = false)
	private LocalDateTime createdAt;

	@Column(name = "actorID")
	private String actorId;

	@Column(name = "settingKey", nullable = false, length = 60)
	private String key;

	@Column(name = "oldValue", columnDefinition = "text")
	private String oldValue;

	@Column(name = "newValue", columnDefinition = "text")
	private String newValue;

	protected SystemSettingAudit() {
	}

	public SystemSettingAudit(LocalDateTime createdAt, String actorId, String key, String oldValue, String newValue) {
		this.createdAt = createdAt;
		this.actorId = actorId;
		this.key = key;
		this.oldValue = oldValue;
		this.newValue = newValue;
	}

	public Long getId() {
		return id;
	}

	public LocalDateTime getCreatedAt() {
		return createdAt;
	}

	public String getActorId() {
		return actorId;
	}

	public String getKey() {
		return key;
	}

	public String getOldValue() {
		return oldValue;
	}

	public String getNewValue() {
		return newValue;
	}
}
