package com.omegabook.server.pettycash;

import java.time.LocalDateTime;

import com.omegabook.common.enums.PettyCashAction;
import com.omegabook.server.domain.Employee;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

/** Một dòng lịch sử của phiếu thu / chi (chỉ thêm, không sửa). */
@Entity
@Table(name = "PettyCashEvent")
public class PettyCashEvent {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	@Column(name = "eventID")
	private Long eventId;

	@Column(name = "pettyCashID", nullable = false)
	private String pettyCashId;

	@Enumerated(EnumType.STRING)
	@Column(name = "action", nullable = false, length = 20)
	private PettyCashAction action;

	@Column(name = "at", nullable = false)
	private LocalDateTime at;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "employeeID")
	private Employee employee;

	@Column(name = "note", length = 500)
	private String note;

	protected PettyCashEvent() {
	}

	PettyCashEvent(String pettyCashId, PettyCashAction action, LocalDateTime at, Employee employee, String note) {
		this.pettyCashId = pettyCashId;
		this.action = action;
		this.at = at;
		this.employee = employee;
		this.note = note;
	}

	public Long getEventId() {
		return eventId;
	}

	public String getPettyCashId() {
		return pettyCashId;
	}

	public PettyCashAction getAction() {
		return action;
	}

	public LocalDateTime getAt() {
		return at;
	}

	public Employee getEmployee() {
		return employee;
	}

	public String getNote() {
		return note;
	}
}
