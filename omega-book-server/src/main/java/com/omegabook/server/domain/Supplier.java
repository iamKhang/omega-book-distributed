package com.omegabook.server.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Nhà cung cấp. Mã dạng NCC + 4 chữ số. */
@Entity
@Table(name = "Supplier")
public class Supplier {

	@Id
	@Column(name = "supplierID")
	private String supplierId;

	@Column(name = "name", columnDefinition = "nvarchar(max)")
	private String name;

	@Column(name = "address", columnDefinition = "nvarchar(max)")
	private String address;

	@Column(name = "phone")
	private String phone;

	@Column(name = "email")
	private String email;

	@Column(name = "taxCode")
	private String taxCode;

	/** Chiết khấu mặc định (%) trên giá bìa khi đặt sách. */
	@Column(name = "defaultDiscount", nullable = false)
	private double defaultDiscount;

	/** Số ngày được nợ kể từ ngày nhận hàng. */
	@Column(name = "paymentTermDays", nullable = false)
	private int paymentTermDays = 30;

	protected Supplier() {
	}

	public Supplier(String supplierId) {
		this.supplierId = supplierId;
	}

	public void update(String name, String address, String phone, String email, String taxCode,
			double defaultDiscount, int paymentTermDays) {
		this.name = name;
		this.address = address;
		this.phone = phone;
		this.email = email;
		this.taxCode = taxCode;
		this.defaultDiscount = defaultDiscount;
		this.paymentTermDays = paymentTermDays;
	}

	public String getSupplierId() {
		return supplierId;
	}

	public String getName() {
		return name;
	}

	public String getAddress() {
		return address;
	}

	public String getPhone() {
		return phone;
	}

	public String getEmail() {
		return email;
	}

	public String getTaxCode() {
		return taxCode;
	}

	public double getDefaultDiscount() {
		return defaultDiscount;
	}

	public int getPaymentTermDays() {
		return paymentTermDays;
	}
}
