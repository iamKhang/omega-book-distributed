package com.omegabook.server.domain;

import java.time.LocalDate;

import com.omegabook.common.enums.CustomerRank;
import com.omegabook.common.enums.DiscountType;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * Khuyến mãi. Bảng Promotion dùng chung cho 2 loại, phân biệt bằng cột
 * {@code promotionType}: {@value #ORDER_TYPE} (giảm trên hóa đơn, có điều kiện hạng
 * thành viên) và {@value #PRODUCT_TYPE} (giảm trên từng sản phẩm).
 */
@Entity
@Table(name = "Promotion")
public class Promotion {

	public static final String ORDER_TYPE = "PromotionForOrder";
	public static final String PRODUCT_TYPE = "PromotionForProduct";

	@Id
	@Column(name = "promotionID")
	private String promotionId;

	@Column(name = "promotionType", insertable = false, updatable = false)
	private String promotionType;

	@Column(name = "startedDate")
	private LocalDate startedDate;

	@Column(name = "endedDate")
	private LocalDate endedDate;

	@Enumerated(EnumType.ORDINAL)
	@Column(name = "typeDiscount")
	private DiscountType discountType;

	@Column(name = "discount", nullable = false)
	private double discount;

	/** Hạng thành viên tối thiểu, chỉ có ở khuyến mãi hóa đơn. */
	@Enumerated(EnumType.ORDINAL)
	@Column(name = "condition")
	private CustomerRank minimumRank;

	protected Promotion() {
	}

	public String getPromotionId() {
		return promotionId;
	}

	public String getPromotionType() {
		return promotionType;
	}

	public LocalDate getStartedDate() {
		return startedDate;
	}

	public LocalDate getEndedDate() {
		return endedDate;
	}

	public DiscountType getDiscountType() {
		return discountType;
	}

	public double getDiscount() {
		return discount;
	}

	public CustomerRank getMinimumRank() {
		return minimumRank;
	}
}
