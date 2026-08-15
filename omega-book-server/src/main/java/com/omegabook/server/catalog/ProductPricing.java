package com.omegabook.server.catalog;

import java.math.BigDecimal;
import java.math.RoundingMode;

import com.omegabook.common.enums.BookOrigin;
import com.omegabook.common.enums.ProductKind;

/**
 * Giá bán = giá nhập x hệ số x (1 + VAT), làm tròn đến đồng.
 * <p>
 * Hệ số (giữ quy tắc hệ thống cũ): sách trong nước 1.4, sách ngoại văn 1.6, văn phòng phẩm giá nhập dưới
 * 20.000đ 1.6, còn lại 1.5. Hệ thống cũ tính giá trước khi gán nguồn gốc sách nên mọi sách đều bị tính 1.4.
 */
public final class ProductPricing {

	static final BigDecimal LOCAL_BOOK_RATE = new BigDecimal("1.4");
	static final BigDecimal FOREIGN_BOOK_RATE = new BigDecimal("1.6");
	static final BigDecimal CHEAP_STATIONERY_RATE = new BigDecimal("1.6");
	static final BigDecimal STATIONERY_RATE = new BigDecimal("1.5");
	static final double CHEAP_STATIONERY_LIMIT = 20_000;

	private ProductPricing() {
	}

	public static BigDecimal rate(ProductKind kind, BookOrigin origin, double costPrice) {
		if (kind == ProductKind.BOOK) {
			return origin == BookOrigin.FOREIGN ? FOREIGN_BOOK_RATE : LOCAL_BOOK_RATE;
		}
		return costPrice < CHEAP_STATIONERY_LIMIT ? CHEAP_STATIONERY_RATE : STATIONERY_RATE;
	}

	public static double price(ProductKind kind, BookOrigin origin, double costPrice, double vat) {
		BigDecimal vatFactor = BigDecimal.ONE.add(BigDecimal.valueOf(vat).movePointLeft(2));
		return BigDecimal.valueOf(costPrice).multiply(rate(kind, origin, costPrice)).multiply(vatFactor)
				.setScale(0, RoundingMode.HALF_UP).doubleValue();
	}
}
