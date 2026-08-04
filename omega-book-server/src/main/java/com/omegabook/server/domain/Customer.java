package com.omegabook.server.domain;

import java.time.LocalDate;

import org.hibernate.annotations.DynamicUpdate;

import com.omegabook.common.enums.CustomerRank;
import com.omegabook.common.enums.Gender;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * Khách hàng.
 * <p>
 * {@link DynamicUpdate}: khi sửa thông tin khách hàng chỉ ghi các cột thay đổi, nên không ghi đè điểm tích
 * lũy vừa được cộng bởi một hóa đơn đang thanh toán song song (xem CustomerRepository#addPoints).
 */
@Entity
@Table(name = "Customer")
@DynamicUpdate
public class Customer {

	@Id
	@Column(name = "customerID")
	private String customerId;

	@Column(name = "name", columnDefinition = "text")
	private String name;

	@Column(name = "phoneNumber")
	private String phoneNumber;

	/** Điểm tích lũy. Cập nhật bằng câu lệnh UPDATE nguyên tử, xem CustomerRepository#addPoints. */
	@Column(name = "score", nullable = false)
	private int score;

	/** Giới tính lưu dạng boolean (bit trên SQL Server cũ): true = nam. */
	@Column(name = "gender", nullable = false)
	private boolean male;

	@Column(name = "dateOfBirth")
	private LocalDate dateOfBirth;

	@Column(name = "address", columnDefinition = "text")
	private String address;

	protected Customer() {
	}

	public Customer(String customerId, String name, String phoneNumber, Gender gender, LocalDate dateOfBirth,
			String address) {
		this.customerId = customerId;
		this.score = 0;
		update(name, phoneNumber, gender, dateOfBirth, address);
	}

	/** Sửa thông tin cá nhân. Mã khách hàng giữ nguyên kể cả khi đổi ngày sinh/giới tính (như hệ thống cũ). */
	public void update(String name, String phoneNumber, Gender gender, LocalDate dateOfBirth, String address) {
		this.name = name;
		this.phoneNumber = phoneNumber;
		this.male = gender.isMale();
		this.dateOfBirth = dateOfBirth;
		this.address = address;
	}

	public String getCustomerId() {
		return customerId;
	}

	public String getName() {
		return name;
	}

	public String getPhoneNumber() {
		return phoneNumber;
	}

	public int getScore() {
		return score;
	}

	public CustomerRank getRank() {
		return CustomerRank.fromScore(score);
	}

	public Gender getGender() {
		return Gender.fromLegacy(male);
	}

	public LocalDate getDateOfBirth() {
		return dateOfBirth;
	}

	public String getAddress() {
		return address;
	}
}
