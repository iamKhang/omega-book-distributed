package com.omegabook.server.domain;

import java.time.LocalDateTime;

import com.omegabook.common.enums.PromotionAction;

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

/** Một thao tác trên chương trình khuyến mãi (tạo, sửa, kích hoạt, dừng). Chỉ thêm, không sửa. */
@Entity
@Table(name = "PromotionLog")
public class PromotionLog {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	@Column(name = "logID")
	private Long id;

	@Column(name = "promotionID", nullable = false)
	private String promotionId;

	@Column(name = "createdAt", nullable = false)
	private LocalDateTime createdAt;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "employeeID")
	private Employee employee;

	@Enumerated(EnumType.STRING)
	@Column(name = "action", nullable = false, length = 20)
	private PromotionAction action;

	@Column(name = "detail", columnDefinition = "nvarchar(1000)")
	private String detail;

	protected PromotionLog() {
	}

	public PromotionLog(String promotionId, LocalDateTime createdAt, Employee employee, PromotionAction action,
			String detail) {
		this.promotionId = promotionId;
		this.createdAt = createdAt;
		this.employee = employee;
		this.action = action;
		this.detail = detail == null || detail.length() <= 1000 ? detail : detail.substring(0, 997) + "...";
	}

	public LocalDateTime getCreatedAt() {
		return createdAt;
	}

	public Employee getEmployee() {
		return employee;
	}

	public PromotionAction getAction() {
		return action;
	}

	public String getDetail() {
		return detail;
	}
}
