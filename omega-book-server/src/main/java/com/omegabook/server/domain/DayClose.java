package com.omegabook.server.domain;

import java.time.LocalDate;
import java.time.LocalDateTime;

import com.omegabook.common.dto.cash.CashTotalsDto;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

/** Kết toán ngày của một cửa hàng; số liệu chốt tại thời điểm kết toán. */
@Entity
@Table(name = "DayClose")
public class DayClose {

	@Id
	@Column(name = "dayCloseID")
	private String dayCloseId;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "storeID")
	private Store store;

	@Column(name = "businessDate", nullable = false)
	private LocalDate businessDate;

	@Column(name = "createdAt", nullable = false)
	private LocalDateTime createdAt;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "createdBy")
	private Employee createdBy;

	@Column(name = "billCount", nullable = false)
	private int billCount;

	@Column(name = "cashSales", nullable = false)
	private double cashSales;

	@Column(name = "atmSales", nullable = false)
	private double atmSales;

	@Column(name = "cashExchange", nullable = false)
	private double cashExchange;

	@Column(name = "atmExchange", nullable = false)
	private double atmExchange;

	@Column(name = "drops", nullable = false)
	private double drops;

	@Column(name = "varianceTotal", nullable = false)
	private double varianceTotal;

	@Column(name = "cashToDeposit", nullable = false)
	private double cashToDeposit;

	@Column(name = "atmSettlement", nullable = false)
	private double atmSettlement;

	@Column(name = "note", length = 500)
	private String note;

	/** Tiền hoá đơn qua PayOS, MoMo (V15; phiếu trước V15: 0). */
	@Column(name = "payosSales", nullable = false)
	private double payosSales;

	@Column(name = "momoSales", nullable = false)
	private double momoSales;

	/** Phiếu chi, phiếu thu quỹ tiền mặt có hiệu lực của các ca (V17; phiếu trước V17: 0). */
	@Column(name = "pettyCashOut", nullable = false)
	private double pettyCashOut;

	@Column(name = "pettyCashIn", nullable = false)
	private double pettyCashIn;

	protected DayClose() {
	}

	public DayClose(String dayCloseId, Store store, LocalDate businessDate, LocalDateTime createdAt,
			Employee createdBy, CashTotalsDto totals, double varianceTotal, double cashToDeposit,
			double atmSettlement, String note) {
		this.dayCloseId = dayCloseId;
		this.store = store;
		this.businessDate = businessDate;
		this.createdAt = createdAt;
		this.createdBy = createdBy;
		this.billCount = totals.billCount();
		this.cashSales = totals.cashSales();
		this.atmSales = totals.atmSales();
		this.cashExchange = totals.cashExchange();
		this.atmExchange = totals.atmExchange();
		this.drops = totals.drops();
		this.payosSales = totals.payosSales();
		this.momoSales = totals.momoSales();
		this.pettyCashOut = totals.pettyCashOut();
		this.pettyCashIn = totals.pettyCashIn();
		this.varianceTotal = varianceTotal;
		this.cashToDeposit = cashToDeposit;
		this.atmSettlement = atmSettlement;
		this.note = note;
	}

	public CashTotalsDto totals() {
		return new CashTotalsDto(billCount, cashSales, atmSales, cashExchange, atmExchange, drops, payosSales,
				momoSales, pettyCashOut, pettyCashIn);
	}

	public String getDayCloseId() {
		return dayCloseId;
	}

	public Store getStore() {
		return store;
	}

	public LocalDate getBusinessDate() {
		return businessDate;
	}

	public LocalDateTime getCreatedAt() {
		return createdAt;
	}

	public Employee getCreatedBy() {
		return createdBy;
	}

	public double getVarianceTotal() {
		return varianceTotal;
	}

	public double getCashToDeposit() {
		return cashToDeposit;
	}

	public double getAtmSettlement() {
		return atmSettlement;
	}

	public String getNote() {
		return note;
	}
}
