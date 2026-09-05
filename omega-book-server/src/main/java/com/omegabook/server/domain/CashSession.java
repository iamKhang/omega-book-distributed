package com.omegabook.server.domain;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import com.omegabook.common.enums.CashSessionStatus;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

/**
 * Ca thu ngân của một quầy: từ lúc đếm tiền đầu ca tới lúc kết ca. Người mở ca chịu trách nhiệm két trong ca; ai bán ở
 * quầy đó thì hoá đơn vào ca đó.
 */
@Entity
@Table(name = "CashSession")
public class CashSession {

	@Id
	@Column(name = "sessionID")
	private String sessionId;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "storeID")
	private Store store;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "registerID")
	private Register register;

	@Column(name = "businessDate", nullable = false)
	private LocalDate businessDate;

	@Enumerated(EnumType.STRING)
	@Column(name = "status", nullable = false, length = 10)
	private CashSessionStatus status;

	@Column(name = "openedAt", nullable = false)
	private LocalDateTime openedAt;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "openedBy")
	private Employee openedBy;

	@Column(name = "openingCounted", nullable = false)
	private double openingCounted;

	@Column(name = "openingExpected", nullable = false)
	private double openingExpected;

	@Column(name = "openingNote", length = 500)
	private String openingNote;

	@Column(name = "closedAt")
	private LocalDateTime closedAt;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "closedBy")
	private Employee closedBy;

	/** Máy quầy web mở, kết ca (từ V16), {@code null} khi làm từ máy quầy JavaFX, Swing. */
	@Column(name = "openDeviceID")
	private Long openDeviceId;

	@Column(name = "closeDeviceID")
	private Long closeDeviceId;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "witnessID")
	private Employee witness;

	@Column(name = "closedOnBehalf", nullable = false)
	private boolean closedOnBehalf;

	@Column(name = "expectedCash")
	private Double expectedCash;

	@Column(name = "countedCash")
	private Double countedCash;

	@Column(name = "keptFloat")
	private Double keptFloat;

	@Column(name = "closingNote", length = 500)
	private String closingNote;

	@Column(name = "explanation", length = 500)
	private String explanation;

	@Column(name = "needsReview", nullable = false)
	private boolean needsReview;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "reviewedBy")
	private Employee reviewedBy;

	@Column(name = "reviewedAt")
	private LocalDateTime reviewedAt;

	@Column(name = "reviewNote", length = 500)
	private String reviewNote;

	@ElementCollection
	@CollectionTable(name = "CashSessionCount", joinColumns = @JoinColumn(name = "sessionID"))
	private List<SessionCount> counts = new ArrayList<>();

	protected CashSession() {
	}

	public static CashSession open(String sessionId, Register register, Employee openedBy, LocalDateTime now,
			List<CashCount> openingCounts, double openingExpected, String note) {
		CashSession session = new CashSession();
		session.sessionId = sessionId;
		session.store = register.getStore();
		session.register = register;
		session.businessDate = now.toLocalDate();
		session.status = CashSessionStatus.OPEN;
		session.openedAt = now;
		session.openedBy = openedBy;
		session.openingCounted = CashCount.total(openingCounts);
		session.openingExpected = openingExpected;
		session.openingNote = note;
		openingCounts.forEach(count -> session.counts.add(new SessionCount(SessionCount.OPENING, count)));
		return session;
	}

	/**
	 * Kết ca với số đã đếm (đếm mù: số này chốt luôn, không sửa lại).
	 *
	 * @param needsReview chênh lệch vượt ngưỡng mà người đồng kiểm không có quyền quản lý quỹ
	 */
	public void close(Employee closedBy, Employee witness, LocalDateTime now, List<CashCount> closingCounts,
			double expectedCash, double keptFloat, String note, boolean onBehalf, boolean needsReview,
			boolean reviewedByWitness) {
		this.status = CashSessionStatus.CLOSED;
		this.closedBy = closedBy;
		this.witness = witness;
		this.closedAt = now;
		this.countedCash = CashCount.total(closingCounts);
		this.expectedCash = expectedCash;
		this.keptFloat = keptFloat;
		this.closingNote = note;
		this.closedOnBehalf = onBehalf;
		this.needsReview = needsReview;
		if (reviewedByWitness) {
			this.reviewedBy = witness;
			this.reviewedAt = now;
		}
		closingCounts.forEach(count -> counts.add(new SessionCount(SessionCount.CLOSING, count)));
	}

	public void explain(String explanation) {
		this.explanation = explanation;
	}

	public void review(Employee reviewer, LocalDateTime now, String note) {
		this.reviewedBy = reviewer;
		this.reviewedAt = now;
		this.reviewNote = note;
	}

	public boolean isOpen() {
		return status == CashSessionStatus.OPEN;
	}

	/** Chênh lệch khi kết ca: dương là thừa, âm là thiếu; {@code null} khi chưa kết. */
	public Double getVariance() {
		return countedCash == null || expectedCash == null ? null : countedCash - expectedCash;
	}

	public boolean hasVariance() {
		Double variance = getVariance();
		return variance != null && Math.abs(variance) >= 0.5;
	}

	/** Chênh lệch đã được giải trình (luôn đúng khi không chênh lệch). */
	public boolean isExplained() {
		return !hasVariance() || (explanation != null && !explanation.isBlank());
	}

	public boolean isReviewed() {
		return reviewedAt != null;
	}

	public List<CashCount> countsOf(String phase) {
		return counts.stream().filter(count -> count.getPhase().equals(phase)).map(SessionCount::getCount).toList();
	}

	public String getSessionId() {
		return sessionId;
	}

	public Store getStore() {
		return store;
	}

	public Register getRegister() {
		return register;
	}

	public LocalDate getBusinessDate() {
		return businessDate;
	}

	public CashSessionStatus getStatus() {
		return status;
	}

	public LocalDateTime getOpenedAt() {
		return openedAt;
	}

	public Employee getOpenedBy() {
		return openedBy;
	}

	public double getOpeningCounted() {
		return openingCounted;
	}

	public double getOpeningExpected() {
		return openingExpected;
	}

	public String getOpeningNote() {
		return openingNote;
	}

	public LocalDateTime getClosedAt() {
		return closedAt;
	}

	public Employee getClosedBy() {
		return closedBy;
	}

	public Employee getWitness() {
		return witness;
	}

	public boolean isClosedOnBehalf() {
		return closedOnBehalf;
	}

	public Double getExpectedCash() {
		return expectedCash;
	}

	public Double getCountedCash() {
		return countedCash;
	}

	public Double getKeptFloat() {
		return keptFloat;
	}

	/** Tiền nộp khi kết ca: đếm được trừ tiền để lại cho ca sau. */
	public Double getHandedOver() {
		return countedCash == null || keptFloat == null ? null : countedCash - keptFloat;
	}

	public String getClosingNote() {
		return closingNote;
	}

	public String getExplanation() {
		return explanation;
	}

	public boolean isNeedsReview() {
		return needsReview;
	}

	public Employee getReviewedBy() {
		return reviewedBy;
	}

	public LocalDateTime getReviewedAt() {
		return reviewedAt;
	}

	public String getReviewNote() {
		return reviewNote;
	}

	public void recordOpenDevice(Long deviceId) {
		this.openDeviceId = deviceId;
	}

	public void recordCloseDevice(Long deviceId) {
		this.closeDeviceId = deviceId;
	}

	public Long getOpenDeviceId() {
		return openDeviceId;
	}

	public Long getCloseDeviceId() {
		return closeDeviceId;
	}
}
