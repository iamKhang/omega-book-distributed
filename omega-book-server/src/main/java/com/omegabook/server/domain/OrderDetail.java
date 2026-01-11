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

/**
 * Chi tiết hóa đơn. Giữ ý nghĩa cột như hệ thống cũ:
 * {@code seasonalDiscount} = tổng tiền giảm của cả dòng,
 * {@code lineTotal = price * quantity - seasonalDiscount}.
 */
@Entity
@Table(name = "OrderDetail")
public class OrderDetail {

	@EmbeddedId
	private Id id;

	@MapsId("orderId")
	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "orderID")
	private Bill bill;

	@MapsId("productId")
	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "productID")
	private Product product;

	@Column(name = "quantity", nullable = false)
	private int quantity;

	/** Giá bán một sản phẩm tại thời điểm bán (đã gồm VAT). */
	@Column(name = "price", nullable = false)
	private double price;

	@Column(name = "VAT", nullable = false)
	private double vat;

	@Column(name = "seasonalDiscount", nullable = false)
	private double seasonalDiscount;

	@Column(name = "lineTotal", nullable = false)
	private double lineTotal;

	protected OrderDetail() {
	}

	OrderDetail(Bill bill, Product product, int quantity, double price, double vat, double seasonalDiscount,
			double lineTotal) {
		this.id = new Id(bill.getOrderId(), product.getProductId());
		this.bill = bill;
		this.product = product;
		this.quantity = quantity;
		this.price = price;
		this.vat = vat;
		this.seasonalDiscount = seasonalDiscount;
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

	public double getPrice() {
		return price;
	}

	public double getVat() {
		return vat;
	}

	public double getSeasonalDiscount() {
		return seasonalDiscount;
	}

	public double getLineTotal() {
		return lineTotal;
	}

	@Embeddable
	public static class Id implements Serializable {
		private static final long serialVersionUID = 1L;

		@Column(name = "orderID")
		private String orderId;

		@Column(name = "productID")
		private String productId;

		protected Id() {
		}

		Id(String orderId, String productId) {
			this.orderId = orderId;
			this.productId = productId;
		}

		@Override
		public boolean equals(Object o) {
			return o instanceof Id other && Objects.equals(orderId, other.orderId)
					&& Objects.equals(productId, other.productId);
		}

		@Override
		public int hashCode() {
			return Objects.hash(orderId, productId);
		}
	}
}
