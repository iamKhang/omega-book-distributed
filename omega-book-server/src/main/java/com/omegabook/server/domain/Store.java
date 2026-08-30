package com.omegabook.server.domain;

import java.time.LocalDateTime;

import org.hibernate.annotations.DynamicUpdate;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * Cửa hàng. {@link DynamicUpdate}: Quản trị cửa hàng (tên, địa chỉ, trạng thái) và Quầy &amp; ca (cài đặt quỹ) cùng sửa
 * một dòng mà không khoá như nhau; chỉ ghi cột thay đổi để một bên không ghi đè giá trị cũ lên thay đổi của bên kia.
 */
@Entity
@DynamicUpdate
@Table(name = "Store")
public class Store {

	/** Tiền lẻ đầu ca mặc định của cửa hàng mới (như V7). */
	public static final double DEFAULT_OPENING_FLOAT = 1_765_000;

	@Id
	@Column(name = "storeID")
	private String storeId;

	@Column(name = "name", columnDefinition = "text")
	private String name;

	@Column(name = "address", columnDefinition = "text")
	private String address;

	@Column(name = "phoneNumber", length = 20)
	private String phoneNumber;

	/** {@code false}: ngừng hoạt động (V13). */
	@Column(name = "active", nullable = false)
	private boolean active = true;

	@Column(name = "createdAt")
	private LocalDateTime createdAt;

	@Column(name = "updatedAt")
	private LocalDateTime updatedAt;

	@Column(name = "deactivatedAt")
	private LocalDateTime deactivatedAt;

	/** Tiền lẻ để lại trong két cho ca sau. */
	@Column(name = "openingFloat", nullable = false)
	private double openingFloat;

	/** Chênh lệch quỹ vượt số này thì cần quản lý xác nhận. */
	@Column(name = "varianceTolerance", nullable = false)
	private double varianceTolerance;

	protected Store() {
	}

	/** Cửa hàng mới, đang hoạt động, cài đặt quỹ mặc định. */
	public Store(String storeId, String name, String address, String phoneNumber, LocalDateTime now) {
		this.storeId = storeId;
		this.name = name;
		this.address = address;
		this.phoneNumber = phoneNumber;
		this.active = true;
		this.createdAt = now;
		this.updatedAt = now;
		this.openingFloat = DEFAULT_OPENING_FLOAT;
		this.varianceTolerance = 0;
	}

	public String getStoreId() {
		return storeId;
	}

	public String getName() {
		return name;
	}

	public String getAddress() {
		return address;
	}

	public String getPhoneNumber() {
		return phoneNumber;
	}

	public boolean isActive() {
		return active;
	}

	public LocalDateTime getCreatedAt() {
		return createdAt;
	}

	public LocalDateTime getUpdatedAt() {
		return updatedAt;
	}

	public LocalDateTime getDeactivatedAt() {
		return deactivatedAt;
	}

	public double getOpeningFloat() {
		return openingFloat;
	}

	public double getVarianceTolerance() {
		return varianceTolerance;
	}

	public void updateCashSettings(double openingFloat, double varianceTolerance) {
		this.openingFloat = openingFloat;
		this.varianceTolerance = varianceTolerance;
	}

	public void updateInfo(String name, String address, String phoneNumber, LocalDateTime now) {
		this.name = name;
		this.address = address;
		this.phoneNumber = phoneNumber;
		this.updatedAt = now;
	}

	public void setActive(boolean active, LocalDateTime now) {
		this.active = active;
		this.updatedAt = now;
		this.deactivatedAt = active ? null : now;
	}
}
