package com.omegabook.server.domain;

import java.time.LocalDateTime;

import com.omegabook.common.enums.VoucherAction;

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

/**
 * Một dòng nhật ký voucher. Chỉ thêm, không sửa. {@code codeId} NULL: thao tác trên cả đợt hoặc tóm tắt thao tác trên
 * nhiều mã; có giá trị: thao tác trên một mã (phát hành, huỷ, dùng, khôi phục). Mã trong {@code detail} luôn ở dạng đã
 * che.
 */
@Entity
@Table(name = "VoucherEvent")
public class VoucherEvent {

	private static final int MAX_DETAIL = 1000;

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	@Column(name = "eventID")
	private Long id;

	@Column(name = "batchID", nullable = false, length = 20)
	private String batchId;

	@Column(name = "codeID")
	private Long codeId;

	@Enumerated(EnumType.STRING)
	@Column(name = "action", nullable = false, length = 20)
	private VoucherAction action;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "employeeID")
	private Employee employee;

	@Column(name = "storeID")
	private String storeId;

	@Column(name = "orderID")
	private String orderId;

	@Column(name = "detail", length = MAX_DETAIL)
	private String detail;

	@Column(name = "at", nullable = false)
	private LocalDateTime occurredAt;

	protected VoucherEvent() {
	}

	/**
	 * @param codeId  mã cụ thể, {@code null} với thao tác trên cả đợt
	 * @param storeId cửa hàng nơi thao tác (dùng, khôi phục mã), có thể {@code null}
	 * @param orderId hoá đơn liên quan, có thể {@code null}
	 */
	public VoucherEvent(String batchId, Long codeId, VoucherAction action, Employee employee, String storeId,
			String orderId, String detail, LocalDateTime occurredAt) {
		this.batchId = batchId;
		this.codeId = codeId;
		this.action = action;
		this.employee = employee;
		this.storeId = storeId;
		this.orderId = orderId;
		this.detail = truncate(detail);
		this.occurredAt = occurredAt;
	}

	/** Cắt nội dung còn tối đa 1000 kí tự (độ dài cột). */
	public static String truncate(String detail) {
		return detail == null || detail.length() <= MAX_DETAIL ? detail : detail.substring(0, MAX_DETAIL - 3) + "...";
	}

	public Long getId() {
		return id;
	}

	public String getBatchId() {
		return batchId;
	}

	public Long getCodeId() {
		return codeId;
	}

	public VoucherAction getAction() {
		return action;
	}

	public Employee getEmployee() {
		return employee;
	}

	public String getStoreId() {
		return storeId;
	}

	public String getOrderId() {
		return orderId;
	}

	public String getDetail() {
		return detail;
	}

	public LocalDateTime getOccurredAt() {
		return occurredAt;
	}
}
