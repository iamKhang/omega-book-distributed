package com.omegabook.server.sales;

import com.omegabook.server.domain.Product;
import com.omegabook.server.domain.Promotion;

/** Một sản phẩm đã tính giá theo giá bán hiện tại (xem {@link PricingService#priceProducts}). */
public record PricedProduct(Product product, PricingCalculator.Line line, Promotion promotion) {
}
