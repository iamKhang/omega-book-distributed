package com.omegabook.server.domain;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;

/** Nộp tiền giữa ca: rút bớt tiền khỏi két bỏ két sắt, có quản lý xác nhận. */
@Entity
@Table(name = "CashDrop")
public class CashDrop {

	@Id
	@Column(name = "dropID")
	private String dropId;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "sessionID")
	private CashSession session;

	@Column(name = "createdAt", nullable = false)
	private LocalDateTime createdAt;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "createdBy")
	private Employee createdBy;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "approvedBy")
	private Employee approvedBy;

	@Column(name = "amount", nullable = false)
	private double amount;

	@Column(name = "note", length = 500)
	private String note;

	@ElementCollection
	@CollectionTable(name = "CashDropCount", joinColumns = @JoinColumn(name = "dropID"))
	@OrderBy("denomination DESC")
	private List<CashCount> counts = new ArrayList<>();

	protected CashDrop() {
	}

	public CashDrop(String dropId, CashSession session, LocalDateTime createdAt, Employee createdBy,
			Employee approvedBy, List<CashCount> counts, String note) {
		this.dropId = dropId;
		this.session = session;
		this.createdAt = createdAt;
		this.createdBy = createdBy;
		this.approvedBy = approvedBy;
		this.counts.addAll(counts);
		this.amount = CashCount.total(counts);
		this.note = note;
	}

	public String getDropId() {
		return dropId;
	}

	public CashSession getSession() {
		return session;
	}

	public LocalDateTime getCreatedAt() {
		return createdAt;
	}

	public Employee getCreatedBy() {
		return createdBy;
	}

	public Employee getApprovedBy() {
		return approvedBy;
	}

	public double getAmount() {
		return amount;
	}

	public String getNote() {
		return note;
	}

	public List<CashCount> getCounts() {
		return counts;
	}
}
