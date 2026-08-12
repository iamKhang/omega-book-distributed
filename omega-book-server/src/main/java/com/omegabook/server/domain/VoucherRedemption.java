package com.omegabook.server.domain;

import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

/**
 * Một lần dùng mã voucher trên hoá đơn. Mỗi mã có tối đa một lần dùng còn hiệu lực ({@code reversedAt} NULL, chỉ mục
 * duy nhất {@code UX_VoucherRedemption_active}); khi khách trả toàn bộ hoá đơn và mã được khôi phục thì lần dùng bị
 * huỷ ({@link #reverse}). Mỗi hoá đơn dùng tối đa một mã ({@code UX_VoucherRedemption_order}).
 */
@Entity
@Table(name = "VoucherRedemption")
public class VoucherRedemption {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	@Column(name = "redemptionID")
	private Long id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "codeID", nullable = false)
	private VoucherCode code;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "orderID", nullable = false)
	private Bill bill;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "storeID")
	private Store store;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "employeeID", nullable = false)
	private Employee employee;

	/** Số tiền voucher đã giảm cho hoá đơn. */
	@Column(name = "discount", nullable = false)
	private double discount;

	@Column(name = "usedAt", nullable = false)
	private LocalDateTime usedAt;

	@Column(name = "reversedAt")
	private LocalDateTime reversedAt;

	@Column(name = "returnOrderID")
	private String returnOrderId;

	protected VoucherRedemption() {
	}

	public VoucherRedemption(VoucherCode code, Bill bill, Store store, Employee employee, double discount,
			LocalDateTime usedAt) {
		this.code = code;
		this.bill = bill;
		this.store = store;
		this.employee = employee;
		this.discount = discount;
		this.usedAt = usedAt;
	}

	/** Huỷ lần dùng khi mã được khôi phục (khách trả toàn bộ hoá đơn). */
	public void reverse(String returnOrderId, LocalDateTime now) {
		this.returnOrderId = returnOrderId;
		this.reversedAt = now;
	}

	public boolean isActive() {
		return reversedAt == null;
	}

	public Long getId() {
		return id;
	}

	public VoucherCode getCode() {
		return code;
	}

	public Bill getBill() {
		return bill;
	}

	public Store getStore() {
		return store;
	}

	public Employee getEmployee() {
		return employee;
	}

	public double getDiscount() {
		return discount;
	}

	public LocalDateTime getUsedAt() {
		return usedAt;
	}

	public LocalDateTime getReversedAt() {
		return reversedAt;
	}

	public String getReturnOrderId() {
		return returnOrderId;
	}
}
