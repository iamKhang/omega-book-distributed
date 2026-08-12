package com.omegabook.server.domain;

import java.time.LocalDate;
import java.time.LocalDateTime;

import com.omegabook.common.enums.VoucherCodeSource;
import com.omegabook.common.enums.VoucherCodeStatus;
import com.omegabook.common.voucher.VoucherCodes;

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
 * Một mã voucher dùng một lần. {@code code} lưu dạng đã chuẩn hoá ({@link VoucherCodes#normalize}), duy nhất trên mọi
 * đợt. Hạn dùng gán khi phát hành; "Hết hạn" suy ra từ ngày ({@link #status(LocalDate)}).
 * <p>
 * Sinh, phát hành, huỷ hàng loạt chạy bằng câu SQL trực tiếp (xem {@code VoucherCodeService}); bán hàng đánh dấu đã
 * dùng bằng câu UPDATE có điều kiện trạng thái ({@code VoucherCodeRepository#markUsed}).
 */
@Entity
@Table(name = "VoucherCode")
public class VoucherCode {

	/** Trạng thái lưu trong CSDL. */
	public enum State {
		NEW, ISSUED, USED, CANCELLED
	}

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	@Column(name = "codeID")
	private Long id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "batchID", nullable = false)
	private VoucherBatch batch;

	@Column(name = "code", nullable = false, length = 20)
	private String code;

	@Enumerated(EnumType.STRING)
	@Column(name = "status", nullable = false, length = 20)
	private State state;

	@Enumerated(EnumType.STRING)
	@Column(name = "source", nullable = false, length = 20)
	private VoucherCodeSource source;

	@Column(name = "createdAt", nullable = false)
	private LocalDateTime createdAt;

	@Column(name = "validFrom")
	private LocalDate validFrom;

	@Column(name = "validTo")
	private LocalDate validTo;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "customerID")
	private Customer customer;

	@Column(name = "issuedAt")
	private LocalDateTime issuedAt;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "issuedBy")
	private Employee issuedBy;

	@Column(name = "issueNote", length = 200)
	private String issueNote;

	@Column(name = "cancelledAt")
	private LocalDateTime cancelledAt;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "cancelledBy")
	private Employee cancelledBy;

	@Column(name = "cancelReason", length = 500)
	private String cancelReason;

	protected VoucherCode() {
	}

	/** Mã mới (chưa phát hành) của đợt. */
	public static VoucherCode create(VoucherBatch batch, String normalizedCode, VoucherCodeSource source,
			LocalDateTime now) {
		VoucherCode code = new VoucherCode();
		code.batch = batch;
		code.code = normalizedCode;
		code.state = State.NEW;
		code.source = source;
		code.createdAt = now;
		return code;
	}

	/** Phát hành mã chưa phát hành. */
	public void issue(LocalDate validFrom, LocalDate validTo, Customer customer, Employee employee, String note,
			LocalDateTime now) {
		this.state = State.ISSUED;
		this.validFrom = validFrom;
		this.validTo = validTo;
		this.customer = customer;
		this.issuedBy = employee;
		this.issueNote = note;
		this.issuedAt = now;
	}

	/**
	 * Trạng thái hiển thị: mã đã phát hành mà hạn dùng đã qua là "Hết hạn".
	 */
	public VoucherCodeStatus status(LocalDate today) {
		return switch (state) {
		case NEW -> VoucherCodeStatus.NEW;
		case USED -> VoucherCodeStatus.USED;
		case CANCELLED -> VoucherCodeStatus.CANCELLED;
		case ISSUED -> validTo != null && today.isAfter(validTo) ? VoucherCodeStatus.EXPIRED : VoucherCodeStatus.ISSUED;
		};
	}

	/** Mã dạng hiển thị đầy đủ ({@code TET26-K7QM-8XPA-R}). */
	public String formatted() {
		return VoucherCodes.format(code, source);
	}

	/** Mã đã che ({@code TET26-****-**PA-R}). */
	public String masked() {
		return VoucherCodes.mask(code, source);
	}

	public Long getId() {
		return id;
	}

	public VoucherBatch getBatch() {
		return batch;
	}

	/** Mã đã chuẩn hoá. */
	public String getCode() {
		return code;
	}

	public State getState() {
		return state;
	}

	public VoucherCodeSource getSource() {
		return source;
	}

	public LocalDateTime getCreatedAt() {
		return createdAt;
	}

	public LocalDate getValidFrom() {
		return validFrom;
	}

	public LocalDate getValidTo() {
		return validTo;
	}

	public Customer getCustomer() {
		return customer;
	}

	public LocalDateTime getIssuedAt() {
		return issuedAt;
	}

	public Employee getIssuedBy() {
		return issuedBy;
	}

	public String getIssueNote() {
		return issueNote;
	}

	public LocalDateTime getCancelledAt() {
		return cancelledAt;
	}

	public Employee getCancelledBy() {
		return cancelledBy;
	}

	public String getCancelReason() {
		return cancelReason;
	}
}
