package com.omegabook.server.domain;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import com.omegabook.common.enums.StockBucket;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;

/** Phiếu trả hàng nhà cung cấp: xuất kho ngay khi lập và giảm công nợ. */
@Entity
@Table(name = "SupplierReturn")
public class SupplierReturn {

	@Id
	@Column(name = "supplierReturnID")
	private String supplierReturnId;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "supplierID")
	private Supplier supplier;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "storeID")
	private Store store;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "employeeID")
	private Employee employee;

	@Column(name = "createdAt", nullable = false)
	private LocalDateTime createdAt;

	@Column(name = "reason", nullable = false)
	private String reason;

	@Column(name = "total", nullable = false)
	private double total;

	@OneToMany(mappedBy = "supplierReturn", cascade = CascadeType.ALL, orphanRemoval = true)
	private List<SupplierReturnDetail> details = new ArrayList<>();

	protected SupplierReturn() {
	}

	public SupplierReturn(String supplierReturnId, Supplier supplier, Store store, Employee employee,
			LocalDateTime createdAt, String reason) {
		this.supplierReturnId = supplierReturnId;
		this.supplier = supplier;
		this.store = store;
		this.employee = employee;
		this.createdAt = createdAt;
		this.reason = reason;
	}

	public void addDetail(Product product, StockBucket bucket, int quantity, double unitCost) {
		SupplierReturnDetail detail = new SupplierReturnDetail(this, product, bucket, quantity, unitCost);
		details.add(detail);
		total += detail.getLineTotal();
	}

	public String getSupplierReturnId() {
		return supplierReturnId;
	}

	public Supplier getSupplier() {
		return supplier;
	}

	public Store getStore() {
		return store;
	}

	public Employee getEmployee() {
		return employee;
	}

	public LocalDateTime getCreatedAt() {
		return createdAt;
	}

	public String getReason() {
		return reason;
	}

	public double getTotal() {
		return total;
	}

	public List<SupplierReturnDetail> getDetails() {
		return Collections.unmodifiableList(details);
	}
}
