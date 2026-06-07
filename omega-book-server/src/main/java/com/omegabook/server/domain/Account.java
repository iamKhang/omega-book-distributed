package com.omegabook.server.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;

/** Tài khoản đăng nhập; khóa chính chính là mã nhân viên. */
@Entity
@Table(name = "Account")
public class Account {

	@Id
	@Column(name = "employeeID")
	private String employeeId;

	/**
	 * Mật khẩu đã băm. Dữ liệu cũ là MD5 hex (không tiền tố); mật khẩu mới/được nâng
	 * cấp có dạng {@code {bcrypt}...}.
	 */
	@Column(name = "password")
	private String passwordHash;

	@OneToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "employeeID", insertable = false, updatable = false)
	private Employee employee;

	protected Account() {
	}

	public static Account create(String employeeId, String passwordHash) {
		Account account = new Account();
		account.employeeId = employeeId;
		account.passwordHash = passwordHash;
		return account;
	}

	public String getEmployeeId() {
		return employeeId;
	}

	public String getPasswordHash() {
		return passwordHash;
	}

	public void changePasswordHash(String passwordHash) {
		this.passwordHash = passwordHash;
	}

	public Employee getEmployee() {
		return employee;
	}
}
