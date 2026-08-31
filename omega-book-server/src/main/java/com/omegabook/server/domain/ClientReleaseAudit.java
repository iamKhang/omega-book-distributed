package com.omegabook.server.domain;

import java.time.LocalDateTime;

import com.omegabook.common.enums.ClientReleaseAuditAction;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Một dòng nhật ký phiên bản máy quầy. Chỉ thêm, không sửa. */
@Entity
@Table(name = "ClientReleaseAudit")
public class ClientReleaseAudit {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	@Column(name = "auditID")
	private Long id;

	@Column(name = "createdAt", nullable = false)
	private LocalDateTime createdAt;

	@Column(name = "actorID")
	private String actorId;

	@Column(name = "platform", nullable = false, length = 20)
	private String platform;

	@Column(name = "version", length = 40)
	private String version;

	@Enumerated(EnumType.STRING)
	@Column(name = "action", nullable = false, length = 20)
	private ClientReleaseAuditAction action;

	@Column(name = "detail", nullable = false, columnDefinition = "text")
	private String detail;

	protected ClientReleaseAudit() {
	}

	public ClientReleaseAudit(LocalDateTime createdAt, String actorId, String platform, String version,
			ClientReleaseAuditAction action, String detail) {
		this.createdAt = createdAt;
		this.actorId = actorId;
		this.platform = platform;
		this.version = version;
		this.action = action;
		this.detail = detail;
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

	public String getPlatform() {
		return platform;
	}

	public String getVersion() {
		return version;
	}

	public ClientReleaseAuditAction getAction() {
		return action;
	}

	public String getDetail() {
		return detail;
	}
}
