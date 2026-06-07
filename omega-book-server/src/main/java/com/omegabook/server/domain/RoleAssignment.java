package com.omegabook.server.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

/** Nhân viên giữ một vai trò tại một cửa hàng, hoặc toàn chuỗi ({@code store == null}). */
@Entity
@Table(name = "RoleAssignment")
public class RoleAssignment {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	@Column(name = "assignmentID")
	private Long id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "employeeID", nullable = false)
	private Employee employee;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "roleID", nullable = false)
	private Role role;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "storeID")
	private Store store;

	protected RoleAssignment() {
	}

	public RoleAssignment(Employee employee, Role role, Store store) {
		this.employee = employee;
		this.role = role;
		this.store = store;
	}

	public Long getId() {
		return id;
	}

	public Employee getEmployee() {
		return employee;
	}

	public Role getRole() {
		return role;
	}

	public Store getStore() {
		return store;
	}

	public String getStoreId() {
		return store == null ? null : store.getStoreId();
	}
}
