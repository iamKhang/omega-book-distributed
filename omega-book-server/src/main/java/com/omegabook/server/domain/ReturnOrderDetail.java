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
 * Một sản phẩm khách trả trong đơn đổi trả.
 * <p>
 * {@code price} = giá trị được tính lại cho khách của CẢ dòng (đơn mới). Ở dữ liệu hệ thống cũ cột này
 * không nhất quán (lúc là đơn giá, lúc là thành tiền) nên chỉ dùng để xem.
 */
@Entity
@Table(name = "ReturnOrderDetail")
public class ReturnOrderDetail {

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

	@Column(name = "restockQuantity", nullable = false)
	private int restockQuantity;

	@Column(name = "price", nullable = false)
	private double amount;

	protected ReturnOrderDetail() {
	}

	ReturnOrderDetail(ReturnOrder returnOrder, Product product, int quantity, int restockQuantity, double amount) {
		this.id = new Id(returnOrder.getReturnOrderId(), product.getProductId());
		this.returnOrder = returnOrder;
		this.product = product;
		this.quantity = quantity;
		this.restockQuantity = restockQuantity;
		this.amount = amount;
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

	public int getRestockQuantity() {
		return restockQuantity;
	}

	public double getAmount() {
		return amount;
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
