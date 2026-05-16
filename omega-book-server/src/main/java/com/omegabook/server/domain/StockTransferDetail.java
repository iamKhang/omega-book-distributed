package com.omegabook.server.domain;

import jakarta.persistence.AttributeOverride;
import jakarta.persistence.Column;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.MapsId;
import jakarta.persistence.Table;

@Entity
@Table(name = "StockTransferDetail")
public class StockTransferDetail {

	@EmbeddedId
	@AttributeOverride(name = "documentId", column = @Column(name = "transferID"))
	private LineId id;

	@MapsId("documentId")
	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "transferID")
	private StockTransfer transfer;

	@MapsId("productId")
	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "productID")
	private Product product;

	@Column(name = "quantity", nullable = false)
	private int quantity;

	/** {@code null} khi chưa nhận. */
	@Column(name = "receivedQuantity")
	private Integer receivedQuantity;

	@Column(name = "note")
	private String note;

	protected StockTransferDetail() {
	}

	StockTransferDetail(StockTransfer transfer, Product product, int quantity) {
		this.id = new LineId(transfer.getTransferId(), product.getProductId());
		this.transfer = transfer;
		this.product = product;
		this.quantity = quantity;
	}

	public void receive(int receivedQuantity, String note) {
		this.receivedQuantity = receivedQuantity;
		this.note = note;
	}

	public String getProductId() {
		return id.getProductId();
	}

	public Product getProduct() {
		return product;
	}

	public int getQuantity() {
		return quantity;
	}

	public Integer getReceivedQuantity() {
		return receivedQuantity;
	}

	public String getNote() {
		return note;
	}
}
