package com.omegabook.server.domain;

import com.omegabook.common.enums.CustomerRank;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "Customer")
public class Customer {

	@Id
	@Column(name = "customerID")
	private String customerId;

	@Column(name = "name", columnDefinition = "nvarchar(max)")
	private String name;

	@Column(name = "phoneNumber")
	private String phoneNumber;

	/** Điểm tích lũy. Cập nhật bằng câu lệnh UPDATE nguyên tử, xem CustomerRepository#addPoints. */
	@Column(name = "score", nullable = false)
	private int score;

	protected Customer() {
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
}
