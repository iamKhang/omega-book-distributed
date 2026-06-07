package com.omegabook.server.domain;

import com.omegabook.common.enums.Permission;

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

/** Quyền lẻ của một nhân viên: cộng thêm hoặc trừ đi một quyền, tại một cửa hàng hoặc toàn chuỗi. */
@Entity
@Table(name = "PermissionOverride")
public class PermissionOverride {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	@Column(name = "overrideID")
	private Long id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "employeeID", nullable = false)
	private Employee employee;

	@Enumerated(EnumType.STRING)
	@Column(name = "permission", nullable = false)
	private Permission permission;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "storeID")
	private Store store;

	/** true = cộng, false = trừ. */
	@Column(name = "isGrant", nullable = false)
	private boolean grant;

	protected PermissionOverride() {
	}

	public PermissionOverride(Employee employee, Permission permission, Store store, boolean grant) {
		this.employee = employee;
		this.permission = permission;
		this.store = store;
		this.grant = grant;
	}

	public Long getId() {
		return id;
	}

	public Employee getEmployee() {
		return employee;
	}

	public Permission getPermission() {
		return permission;
	}

	public Store getStore() {
		return store;
	}

	public String getStoreId() {
		return store == null ? null : store.getStoreId();
	}

	public boolean isGrant() {
		return grant;
	}
}
