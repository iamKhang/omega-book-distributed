package com.omegabook.server.domain;

import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

/**
 * Trình duyệt được đăng kí làm một quầy thu ngân (bản web, từ V16). Mã máy nằm trong cookie của trình duyệt; ở đây chỉ
 * có SHA-256 của mã ({@code tokenHash}), nên CSDL bị lộ cũng không dựng lại được cookie.
 */
@Entity
@Table(name = "RegisterDevice")
public class RegisterDevice {

	/** Lí do máy không còn dùng được. */
	public enum RevokeReason {
		/** Quản lý thu hồi. */
		REVOKED,
		/** Trình duyệt được đăng kí lại, mã mới thay mã cũ. */
		REPLACED
	}

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	@Column(name = "deviceID")
	private Long deviceId;

	@Column(name = "tokenHash", nullable = false, length = 64)
	private String tokenHash;

	@Column(name = "name", nullable = false, length = 100)
	private String name;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "storeID")
	private Store store;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "registerID")
	private Register register;

	@Column(name = "userAgent", length = 255)
	private String userAgent;

	@Column(name = "createdAt", nullable = false)
	private LocalDateTime createdAt;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "createdBy")
	private Employee createdBy;

	@Column(name = "lastSeenAt")
	private LocalDateTime lastSeenAt;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "lastSeenBy")
	private Employee lastSeenBy;

	@Column(name = "revokedAt")
	private LocalDateTime revokedAt;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "revokedBy")
	private Employee revokedBy;

	@Enumerated(EnumType.STRING)
	@Column(name = "revokeReason", length = 20)
	private RevokeReason revokeReason;

	protected RegisterDevice() {
	}

	public RegisterDevice(String tokenHash, String name, Register register, String userAgent, Employee createdBy,
			LocalDateTime now) {
		this.tokenHash = tokenHash;
		this.name = name;
		this.register = register;
		this.store = register.getStore();
		this.userAgent = userAgent;
		this.createdBy = createdBy;
		this.createdAt = now;
		this.lastSeenAt = now;
		this.lastSeenBy = createdBy;
	}

	/** Ghi lần gọi gần nhất. */
	public void seen(Employee employee, LocalDateTime now) {
		this.lastSeenAt = now;
		this.lastSeenBy = employee;
	}

	public void revoke(Employee by, LocalDateTime now, RevokeReason reason) {
		this.revokedAt = now;
		this.revokedBy = by;
		this.revokeReason = reason;
	}

	public boolean isRevoked() {
		return revokedAt != null;
	}

	/** Chưa thu hồi và quầy còn dùng. */
	public boolean isUsable() {
		return !isRevoked() && register.isActive();
	}

	public Long getDeviceId() {
		return deviceId;
	}

	public String getName() {
		return name;
	}

	public Store getStore() {
		return store;
	}

	public Register getRegister() {
		return register;
	}

	public String getUserAgent() {
		return userAgent;
	}

	public LocalDateTime getCreatedAt() {
		return createdAt;
	}

	public Employee getCreatedBy() {
		return createdBy;
	}

	public LocalDateTime getLastSeenAt() {
		return lastSeenAt;
	}

	public Employee getLastSeenBy() {
		return lastSeenBy;
	}

	public LocalDateTime getRevokedAt() {
		return revokedAt;
	}

	public Employee getRevokedBy() {
		return revokedBy;
	}

	public RevokeReason getRevokeReason() {
		return revokeReason;
	}
}
