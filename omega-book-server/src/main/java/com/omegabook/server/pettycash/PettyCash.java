package com.omegabook.server.pettycash;

import java.time.LocalDate;
import java.time.LocalDateTime;

import com.omegabook.common.enums.PettyCashCategory;
import com.omegabook.common.enums.PettyCashKind;
import com.omegabook.common.enums.PettyCashStatus;
import com.omegabook.server.domain.CashSession;
import com.omegabook.server.domain.Employee;
import com.omegabook.server.domain.Register;
import com.omegabook.server.domain.Store;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

/** Phiếu thu / phiếu chi quỹ tiền mặt trong một ca thu ngân (V17). */
@Entity
@Table(name = "PettyCash")
public class PettyCash {

	@Id
	@Column(name = "pettyCashID")
	private String pettyCashId;

	@Enumerated(EnumType.STRING)
	@Column(name = "kind", nullable = false, length = 10)
	private PettyCashKind kind;

	@Enumerated(EnumType.STRING)
	@Column(name = "category", nullable = false, length = 30)
	private PettyCashCategory category;

	@Column(name = "amount", nullable = false)
	private long amount;

	@Column(name = "reason", nullable = false, length = 500)
	private String reason;

	@Column(name = "counterparty", length = 150)
	private String counterparty;

	@Column(name = "reference", length = 100)
	private String reference;

	@Enumerated(EnumType.STRING)
	@Column(name = "status", nullable = false, length = 10)
	private PettyCashStatus status;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "storeID")
	private Store store;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "registerID")
	private Register register;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "sessionID")
	private CashSession session;

	@Column(name = "businessDate", nullable = false)
	private LocalDate businessDate;

	@Column(name = "createdAt", nullable = false)
	private LocalDateTime createdAt;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "createdBy")
	private Employee createdBy;

	@Column(name = "deviceID")
	private Long deviceId;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "approvedBy")
	private Employee approvedBy;

	@Column(name = "approvedAt")
	private LocalDateTime approvedAt;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "voidedBy")
	private Employee voidedBy;

	@Column(name = "voidedAt")
	private LocalDateTime voidedAt;

	@Column(name = "voidReason", length = 500)
	private String voidReason;

	protected PettyCash() {
	}

	PettyCash(String pettyCashId, PettyCashCategory category, long amount, String reason, String counterparty,
			String reference, CashSession session, LocalDateTime createdAt, Employee createdBy, Long deviceId) {
		this.pettyCashId = pettyCashId;
		this.kind = category.kind();
		this.category = category;
		this.amount = amount;
		this.reason = reason;
		this.counterparty = counterparty;
		this.reference = reference;
		this.status = PettyCashStatus.DONE;
		this.session = session;
		this.store = session.getStore();
		this.register = session.getRegister();
		this.businessDate = session.getBusinessDate();
		this.createdAt = createdAt;
		this.createdBy = createdBy;
		this.deviceId = deviceId;
	}

	void approve(Employee approver, LocalDateTime at) {
		this.approvedBy = approver;
		this.approvedAt = at;
	}

	void voidBy(Employee employee, LocalDateTime at, String reason) {
		this.status = PettyCashStatus.VOIDED;
		this.voidedBy = employee;
		this.voidedAt = at;
		this.voidReason = reason;
	}

	boolean isDone() {
		return status == PettyCashStatus.DONE;
	}

	/** Số tiền làm tiền trong két tăng (phiếu thu, dương) hoặc giảm (phiếu chi, âm). */
	long drawerEffect() {
		return kind == PettyCashKind.CASH_IN ? amount : -amount;
	}

	public String getPettyCashId() {
		return pettyCashId;
	}

	public PettyCashKind getKind() {
		return kind;
	}

	public PettyCashCategory getCategory() {
		return category;
	}

	public long getAmount() {
		return amount;
	}

	public String getReason() {
		return reason;
	}

	public String getCounterparty() {
		return counterparty;
	}

	public String getReference() {
		return reference;
	}

	public PettyCashStatus getStatus() {
		return status;
	}

	public Store getStore() {
		return store;
	}

	public Register getRegister() {
		return register;
	}

	public CashSession getSession() {
		return session;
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

	public Long getDeviceId() {
		return deviceId;
	}

	public Employee getApprovedBy() {
		return approvedBy;
	}

	public LocalDateTime getApprovedAt() {
		return approvedAt;
	}

	public Employee getVoidedBy() {
		return voidedBy;
	}

	public LocalDateTime getVoidedAt() {
		return voidedAt;
	}

	public String getVoidReason() {
		return voidReason;
	}
}
