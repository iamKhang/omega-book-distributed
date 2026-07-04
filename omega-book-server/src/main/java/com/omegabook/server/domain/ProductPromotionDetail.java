package com.omegabook.server.domain;

import java.io.Serializable;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.MapsId;
import jakarta.persistence.Table;

/** Sản phẩm thuộc một chương trình khuyến mãi sản phẩm. */
@Entity
@Table(name = "ProductPromotionDetail")
public class ProductPromotionDetail {

	@EmbeddedId
	private Id id;

	@MapsId("promotionId")
	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "promotionID")
	private Promotion promotion;

	@MapsId("productId")
	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "productID")
	private Product product;

	protected ProductPromotionDetail() {
	}

	ProductPromotionDetail(Promotion promotion, Product product) {
		this.id = new Id(product.getProductId(), promotion.getPromotionId());
		this.promotion = promotion;
		this.product = product;
	}

	public String getProductId() {
		return id.productId;
	}

	public Promotion getPromotion() {
		return promotion;
	}

	public Product getProduct() {
		return product;
	}

	@Embeddable
	public static class Id implements Serializable {
		private static final long serialVersionUID = 1L;

		@Column(name = "productID")
		private String productId;

		@Column(name = "promotionID")
		private String promotionId;

		protected Id() {
		}

		Id(String productId, String promotionId) {
			this.productId = productId;
			this.promotionId = promotionId;
		}

		@Override
		public boolean equals(Object o) {
			return o instanceof Id other && java.util.Objects.equals(productId, other.productId)
					&& java.util.Objects.equals(promotionId, other.promotionId);
		}

		@Override
		public int hashCode() {
			return java.util.Objects.hash(productId, promotionId);
		}
	}
}
