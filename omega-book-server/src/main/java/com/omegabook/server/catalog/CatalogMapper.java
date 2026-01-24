package com.omegabook.server.catalog;

import org.springframework.stereotype.Component;

import com.omegabook.common.dto.catalog.CustomerDto;
import com.omegabook.common.dto.catalog.ProductDto;
import com.omegabook.common.dto.catalog.PromotionDto;
import com.omegabook.server.config.OmegaProperties;
import com.omegabook.server.domain.Customer;
import com.omegabook.server.domain.Product;
import com.omegabook.server.domain.Promotion;

@Component
public class CatalogMapper {

	private final String defaultCustomerId;

	public CatalogMapper(OmegaProperties properties) {
		this.defaultCustomerId = properties.sales().defaultCustomerId();
	}

	public boolean isDefaultCustomer(Customer customer) {
		return defaultCustomerId.equals(customer.getCustomerId());
	}

	public CustomerDto toDto(Customer customer) {
		return new CustomerDto(customer.getCustomerId(), customer.getName(), customer.getPhoneNumber(),
				customer.getScore(), customer.getRank(), isDefaultCustomer(customer));
	}

	public ProductDto toDto(Product product) {
		return new ProductDto(product.getProductId(), product.getName(), product.getKind(), product.getPrice(),
				product.getVat(), product.getInventory());
	}

	public PromotionDto toDto(Promotion promotion) {
		return new PromotionDto(promotion.getPromotionId(), promotion.getDiscountType(), promotion.getDiscount(),
				promotion.getStartedDate(), promotion.getEndedDate(), promotion.getMinimumRank());
	}
}
