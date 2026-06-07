package com.omegabook.server.domain;

import java.time.LocalDateTime;

import com.omegabook.common.enums.AccessAuditAction;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Một dòng nhật ký phân quyền. Chỉ thêm, không sửa. */
@Entity
@Table(name = "AccessAudit")
public class AccessAudit {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	@Column(name = "auditID")
	private Long id;

	@Column(name = "createdAt", nullable = false)
	private LocalDateTime createdAt;

	@Column(name = "actorID")
	private String actorId;

	@Enumerated(EnumType.STRING)
	@Column(name = "action", nullable = false)
	private AccessAuditAction action;

	@Column(name = "employeeID")
	private String employeeId;

	@Column(name = "roleID")
	private String roleId;

	@Column(name = "roleName", columnDefinition = "nvarchar(100)")
	private String roleName;

	@Column(name = "detail", nullable = false, columnDefinition = "nvarchar(max)")
	private String detail;

	protected AccessAudit() {
	}

	public AccessAudit(LocalDateTime createdAt, String actorId, AccessAuditAction action, String employeeId,
			String roleId, String roleName, String detail) {
		this.createdAt = createdAt;
		this.actorId = actorId;
		this.action = action;
		this.employeeId = employeeId;
		this.roleId = roleId;
		this.roleName = roleName;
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

	public AccessAuditAction getAction() {
		return action;
	}

	public String getEmployeeId() {
		return employeeId;
	}

	public String getRoleId() {
		return roleId;
	}

	public String getRoleName() {
		return roleName;
	}

	public String getDetail() {
		return detail;
	}
}
