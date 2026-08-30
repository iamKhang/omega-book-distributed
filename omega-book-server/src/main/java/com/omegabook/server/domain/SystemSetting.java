package com.omegabook.server.domain;

import java.time.LocalDateTime;

import com.omegabook.common.enums.SystemSettingKey;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Giá trị của một tham số Cài đặt hệ thống. */
@Entity
@Table(name = "SystemSetting")
public class SystemSetting {

	@Id
	@Enumerated(EnumType.STRING)
	@Column(name = "settingKey", length = 50)
	private SystemSettingKey key;

	@Column(name = "value", nullable = false)
	private int value;

	@Column(name = "updatedAt")
	private LocalDateTime updatedAt;

	@Column(name = "updatedBy")
	private String updatedBy;

	protected SystemSetting() {
	}

	public SystemSetting(SystemSettingKey key, int value) {
		this.key = key;
		this.value = value;
	}

	public SystemSettingKey getKey() {
		return key;
	}

	public int getValue() {
		return value;
	}

	public LocalDateTime getUpdatedAt() {
		return updatedAt;
	}

	public String getUpdatedBy() {
		return updatedBy;
	}

	public void change(int value, String employeeId, LocalDateTime now) {
		this.value = value;
		this.updatedBy = employeeId;
		this.updatedAt = now;
	}
}
