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

/** Phiếu xuất huỷ hàng hỏng/mất, giá trị tính theo giá vốn. */
@Entity
@Table(name = "StockWriteOff")
public class StockWriteOff {

	@Id
	@Column(name = "writeOffID")
	private String writeOffId;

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

	@OneToMany(mappedBy = "writeOff", cascade = CascadeType.ALL, orphanRemoval = true)
	private List<StockWriteOffDetail> details = new ArrayList<>();

	protected StockWriteOff() {
	}

	public StockWriteOff(String writeOffId, Store store, Employee employee, LocalDateTime createdAt, String reason) {
		this.writeOffId = writeOffId;
		this.store = store;
		this.employee = employee;
		this.createdAt = createdAt;
		this.reason = reason;
	}

	public void addDetail(Product product, StockBucket bucket, int quantity, double unitCost) {
		StockWriteOffDetail detail = new StockWriteOffDetail(this, product, bucket, quantity, unitCost);
		details.add(detail);
		total += detail.getLineTotal();
	}

	public String getWriteOffId() {
		return writeOffId;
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

	public List<StockWriteOffDetail> getDetails() {
		return Collections.unmodifiableList(details);
	}
}
