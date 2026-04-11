package com.omegabook.server.sales;

import com.omegabook.server.domain.Product;

/** Một sản phẩm đã tính giá theo giá bán hiện tại (xem {@link PricingService#priceProducts}). */
public record PricedProduct(Product product, PricingCalculator.Line line) {
}
