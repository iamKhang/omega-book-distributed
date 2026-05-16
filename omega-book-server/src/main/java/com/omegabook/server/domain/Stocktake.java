package com.omegabook.server.domain;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import com.omegabook.common.enums.StocktakeStatus;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;

/**
 * Phiếu kiểm kê hàng bán được của một cửa hàng. Mỗi dòng lưu tồn hệ thống tại lúc nhập số đếm; khi cân bằng,
 * phần chênh lệch (số đếm - tồn lúc đếm) được cộng/trừ vào tồn hiện tại, nên vẫn đúng nếu cửa hàng còn bán
 * hàng giữa lúc đếm và lúc duyệt.
 */
@Entity
@Table(name = "Stocktake")
public class Stocktake {

	@Id
	@Column(name = "stocktakeID")
	private String stocktakeId;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "storeID")
	private Store store;

	@Convert(converter = CodeConverters.StocktakeStatusConverter.class)
	@Column(name = "status", nullable = false)
	private StocktakeStatus status;

	@Column(name = "scope", nullable = false)
	private String scope;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "createdBy")
	private Employee createdBy;

	@Column(name = "createdAt", nullable = false)
	private LocalDateTime createdAt;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "closedBy")
	private Employee closedBy;

	@Column(name = "closedAt")
	private LocalDateTime closedAt;

	@Column(name = "note")
	private String note;

	@OneToMany(mappedBy = "stocktake", cascade = CascadeType.ALL, orphanRemoval = true)
	private List<StocktakeLine> lines = new ArrayList<>();

	protected Stocktake() {
	}

	public Stocktake(String stocktakeId, Store store, String scope, Employee createdBy, LocalDateTime createdAt,
			String note) {
		this.stocktakeId = stocktakeId;
		this.store = store;
		this.status = StocktakeStatus.OPEN;
		this.scope = scope;
		this.createdBy = createdBy;
		this.createdAt = createdAt;
		this.note = note;
	}

	public void addLine(Product product) {
		lines.add(new StocktakeLine(this, product));
	}

	public void balance(Employee employee, LocalDateTime now) {
		status = StocktakeStatus.BALANCED;
		closedBy = employee;
		closedAt = now;
	}

	public void cancel(Employee employee, LocalDateTime now) {
		status = StocktakeStatus.CANCELLED;
		closedBy = employee;
		closedAt = now;
	}

	public String getStocktakeId() {
		return stocktakeId;
	}

	public Store getStore() {
		return store;
	}

	public StocktakeStatus getStatus() {
		return status;
	}

	public String getScope() {
		return scope;
	}

	public Employee getCreatedBy() {
		return createdBy;
	}

	public LocalDateTime getCreatedAt() {
		return createdAt;
	}

	public Employee getClosedBy() {
		return closedBy;
	}

	public LocalDateTime getClosedAt() {
		return closedAt;
	}

	public String getNote() {
		return note;
	}

	public List<StocktakeLine> getLines() {
		return Collections.unmodifiableList(lines);
	}
}
