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

	protected Supplier() {
	}

	public Supplier(String supplierId, String name, String address) {
		this.supplierId = supplierId;
		update(name, address);
	}

	public void update(String name, String address) {
		this.name = name;
		this.address = address;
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
}
