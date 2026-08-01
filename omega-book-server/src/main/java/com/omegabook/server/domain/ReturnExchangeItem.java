package com.omegabook.server.domain;

import java.io.Serializable;
import java.util.Objects;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.MapsId;
import jakarta.persistence.Table;

/** Một sản phẩm khách nhận thay thế khi đổi hàng; giá chốt tại lúc lập đơn. */
@Entity
@Table(name = "ReturnOrderExchangeItem")
public class ReturnExchangeItem {

	@EmbeddedId
	private Id id;

	@MapsId("returnOrderId")
	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "returnOrderID")
	private ReturnOrder returnOrder;

	@MapsId("productId")
	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "productID")
	private Product product;

	@Column(name = "quantity", nullable = false)
	private int quantity;

	@Column(name = "unitPrice", nullable = false)
	private double unitPrice;

	@Column(name = "unitDiscount", nullable = false)
	private double unitDiscount;

	@Column(name = "lineTotal", nullable = false)
	private double lineTotal;

	/** Thuế suất (%) của sản phẩm lúc lập đơn. */
	@Column(name = "VAT", nullable = false)
	private double vat;

	protected ReturnExchangeItem() {
	}

	ReturnExchangeItem(ReturnOrder returnOrder, Product product, int quantity, double unitPrice, double unitDiscount,
			double lineTotal) {
		this.vat = product.getVat();
		this.id = new Id(returnOrder.getReturnOrderId(), product.getProductId());
		this.returnOrder = returnOrder;
		this.product = product;
		this.quantity = quantity;
		this.unitPrice = unitPrice;
		this.unitDiscount = unitDiscount;
		this.lineTotal = lineTotal;
	}

	public String getProductId() {
		return id.productId;
	}

	public Product getProduct() {
		return product;
	}

	public int getQuantity() {
		return quantity;
	}

	public double getUnitPrice() {
		return unitPrice;
	}

	public double getUnitDiscount() {
		return unitDiscount;
	}

	public double getLineTotal() {
		return lineTotal;
	}

	public double getVat() {
		return vat;
	}

	@Embeddable
	public static class Id implements Serializable {
		private static final long serialVersionUID = 1L;

		@Column(name = "returnOrderID")
		private String returnOrderId;

		@Column(name = "productID")
		private String productId;

		protected Id() {
		}

		Id(String returnOrderId, String productId) {
			this.returnOrderId = returnOrderId;
			this.productId = productId;
		}

		@Override
		public boolean equals(Object o) {
			return o instanceof Id other && Objects.equals(returnOrderId, other.returnOrderId)
					&& Objects.equals(productId, other.productId);
		}

		@Override
		public int hashCode() {
			return Objects.hash(returnOrderId, productId);
		}
	}
}
