package com.omegabook.server.domain;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import com.omegabook.common.enums.TransferStatus;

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
 * Phiếu chuyển kho giữa hai cửa hàng. Lập phiếu = xuất kho ở cửa hàng gửi (hàng đang đi đường); cửa hàng nhận
 * kiểm đếm rồi xác nhận (nhập kho số thực nhận); huỷ khi đang đi đường thì hàng quay về cửa hàng gửi.
 */
@Entity
@Table(name = "StockTransfer")
public class StockTransfer {

	@Id
	@Column(name = "transferID")
	private String transferId;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "fromStoreID")
	private Store fromStore;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "toStoreID")
	private Store toStore;

	@Convert(converter = CodeConverters.TransferStatusConverter.class)
	@Column(name = "status", nullable = false)
	private TransferStatus status;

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

	@Column(name = "receiveNote")
	private String receiveNote;

	@OneToMany(mappedBy = "transfer", cascade = CascadeType.ALL, orphanRemoval = true)
	private List<StockTransferDetail> details = new ArrayList<>();

	protected StockTransfer() {
	}

	public StockTransfer(String transferId, Store fromStore, Store toStore, Employee createdBy, LocalDateTime createdAt,
			String note) {
		this.transferId = transferId;
		this.fromStore = fromStore;
		this.toStore = toStore;
		this.status = TransferStatus.IN_TRANSIT;
		this.createdBy = createdBy;
		this.createdAt = createdAt;
		this.note = note;
	}

	public void addDetail(Product product, int quantity) {
		details.add(new StockTransferDetail(this, product, quantity));
	}

	public void receive(Employee employee, LocalDateTime now, String note) {
		status = TransferStatus.RECEIVED;
		closedBy = employee;
		closedAt = now;
		receiveNote = note;
	}

	public void cancel(Employee employee, LocalDateTime now, String reason) {
		status = TransferStatus.CANCELLED;
		closedBy = employee;
		closedAt = now;
		receiveNote = reason;
	}

	public int totalQuantity() {
		return details.stream().mapToInt(StockTransferDetail::getQuantity).sum();
	}

	public int shortage() {
		return details.stream()
				.mapToInt(d -> d.getReceivedQuantity() == null ? 0 : d.getQuantity() - d.getReceivedQuantity()).sum();
	}

	public String getTransferId() {
		return transferId;
	}

	public Store getFromStore() {
		return fromStore;
	}

	public Store getToStore() {
		return toStore;
	}

	public TransferStatus getStatus() {
		return status;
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

	public String getReceiveNote() {
		return receiveNote;
	}

	public List<StockTransferDetail> getDetails() {
		return Collections.unmodifiableList(details);
	}
}
