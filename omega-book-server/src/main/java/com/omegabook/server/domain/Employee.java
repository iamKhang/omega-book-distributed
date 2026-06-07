package com.omegabook.server.domain;

import java.time.LocalDate;
import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

/** Nhân viên. Quyền không nằm ở đây mà ở phân công vai trò ({@link RoleAssignment}) và quyền lẻ. */
@Entity
@Table(name = "Employee")
public class Employee {

	@Id
	@Column(name = "employeeID")
	private String employeeId;

	@Column(name = "name", columnDefinition = "nvarchar(max)")
	private String name;

	/** Chức danh. Từ giai đoạn 5 chỉ để hiển thị (các màn hình RMI cũ vẫn đọc cột này). */
	@Column(name = "role", columnDefinition = "nvarchar(max)")
	private String title;

	/** true = đang làm việc, false = đã thôi việc. */
	@Column(name = "status", nullable = false)
	private boolean status;

	/** true = nam (như hệ thống cũ). */
	@Column(name = "gender", nullable = false)
	private boolean male;

	@Column(name = "dateOfBirth")
	private LocalDateTime dateOfBirth;

	@Column(name = "phoneNumber")
	private String phoneNumber;

	@Column(name = "citizenIdentification")
	private String citizenId;

	@Column(name = "address", columnDefinition = "nvarchar(max)")
	private String address;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "storeID")
	private Store store;

	protected Employee() {
	}

	/** Hồ sơ nhân viên mới, đang làm việc. */
	public static Employee create(String employeeId, Profile profile, Store store) {
		Employee employee = new Employee();
		employee.employeeId = employeeId;
		employee.status = true;
		employee.update(profile, store);
		return employee;
	}

	public void update(Profile profile, Store store) {
		this.name = profile.name();
		this.title = profile.title();
		this.male = profile.male();
		this.dateOfBirth = profile.dateOfBirth() == null ? null : profile.dateOfBirth().atStartOfDay();
		this.phoneNumber = profile.phoneNumber();
		this.citizenId = profile.citizenId();
		this.address = profile.address();
		this.store = store;
	}

	public void setActive(boolean active) {
		this.status = active;
	}

	public String getEmployeeId() {
		return employeeId;
	}

	public String getName() {
		return name;
	}

	public String getTitle() {
		return title;
	}

	public boolean isActive() {
		return status;
	}

	public boolean isMale() {
		return male;
	}

	public LocalDate getDateOfBirth() {
		return dateOfBirth == null ? null : dateOfBirth.toLocalDate();
	}

	public String getPhoneNumber() {
		return phoneNumber;
	}

	public String getCitizenId() {
		return citizenId;
	}

	public String getAddress() {
		return address;
	}

	public Store getStore() {
		return store;
	}

	/** Mã cửa hàng gốc, {@code null} nếu chưa thuộc cửa hàng nào. */
	public String getStoreId() {
		return store == null ? null : store.getStoreId();
	}

	/** Các trường hồ sơ sửa được. */
	public record Profile(String name, String title, boolean male, LocalDate dateOfBirth, String phoneNumber,
			String citizenId, String address) {
	}
}
