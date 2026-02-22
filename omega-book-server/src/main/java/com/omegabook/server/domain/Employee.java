package com.omegabook.server.domain;

import com.omegabook.common.enums.EmployeeRole;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

/** Nhân viên. Chỉ ánh xạ các cột cần cho giai đoạn 1 (đăng nhập, bán hàng). */
@Entity
@Table(name = "Employee")
public class Employee {

	@Id
	@Column(name = "employeeID")
	private String employeeId;

	@Column(name = "name", columnDefinition = "nvarchar(max)")
	private String name;

	@Column(name = "role", columnDefinition = "nvarchar(max)")
	private String role;

	/** true = đang làm việc, false = đã thôi việc. */
	@Column(name = "status", nullable = false)
	private boolean status;

	@Column(name = "phoneNumber")
	private String phoneNumber;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "storeID")
	private Store store;

	protected Employee() {
	}

	public String getEmployeeId() {
		return employeeId;
	}

	public String getName() {
		return name;
	}

	/** Vai trò dạng chuỗi như trong CSDL. */
	public String getRoleName() {
		return role;
	}

	public EmployeeRole getRole() {
		return EmployeeRole.fromLegacy(role);
	}

	public boolean isActive() {
		return status;
	}

	public String getPhoneNumber() {
		return phoneNumber;
	}

	public Store getStore() {
		return store;
	}
}
