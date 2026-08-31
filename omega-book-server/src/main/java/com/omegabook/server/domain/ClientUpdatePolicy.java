package com.omegabook.server.domain;

import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Phiên bản máy quầy tối thiểu của một nền tảng (V14, mỗi nền tảng một dòng có sẵn). */
@Entity
@Table(name = "ClientUpdatePolicy")
public class ClientUpdatePolicy {

	@Id
	@Column(name = "platform", length = 20)
	private String platform;

	@Column(name = "minimumVersion", length = 40)
	private String minimumVersion;

	@Column(name = "updatedAt")
	private LocalDateTime updatedAt;

	@Column(name = "updatedBy")
	private String updatedBy;

	protected ClientUpdatePolicy() {
	}

	public ClientUpdatePolicy(String platform) {
		this.platform = platform;
	}

	public void setMinimum(String minimumVersion, String actorId, LocalDateTime now) {
		this.minimumVersion = minimumVersion;
		this.updatedBy = actorId;
		this.updatedAt = now;
	}

	public String getPlatform() {
		return platform;
	}

	public String getMinimumVersion() {
		return minimumVersion;
	}

	public LocalDateTime getUpdatedAt() {
		return updatedAt;
	}

	public String getUpdatedBy() {
		return updatedBy;
	}
}
