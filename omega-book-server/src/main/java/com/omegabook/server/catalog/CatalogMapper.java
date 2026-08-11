package com.omegabook.server.catalog;

import java.util.List;

import org.springframework.stereotype.Component;

import com.omegabook.common.dto.catalog.BookDetails;
import com.omegabook.common.dto.catalog.BrandDto;
import com.omegabook.common.dto.catalog.CustomerDto;
import com.omegabook.common.dto.catalog.ProductDto;
import com.omegabook.common.dto.catalog.ProductImageDto;
import com.omegabook.common.dto.catalog.PromotionDto;
import com.omegabook.common.dto.catalog.StationeryDetails;
import com.omegabook.common.dto.catalog.SupplierDto;
import com.omegabook.common.enums.ProductKind;
import com.omegabook.server.config.OmegaProperties;
import com.omegabook.server.domain.Brand;
import com.omegabook.server.domain.Customer;
import com.omegabook.server.domain.Product;
import com.omegabook.server.domain.ProductImage;
import com.omegabook.server.domain.Promotion;
import com.omegabook.server.domain.Supplier;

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
				customer.getScore(), customer.getRank(), isDefaultCustomer(customer), customer.getGender(),
				customer.getDateOfBirth(), customer.getAddress());
	}

	/**
	 * @param brandName tên thương hiệu của văn phòng phẩm ({@code null} với sách hoặc khi không cần)
	 * @param imageIds  mã ảnh theo thứ tự hiển thị (ảnh chính đứng đầu)
	 */
	public ProductDto toDto(Product product, String brandName, int storeInventory, List<String> imageIds) {
		BookDetails book = null;
		StationeryDetails stationery = null;
		if (product.getKind() == ProductKind.BOOK) {
			book = new BookDetails(product.getAuthor(), product.getPublisher(), product.getPublishYear(),
					product.getDescription(), product.getPageQuantity(), product.isHardCover(), product.getLanguage(),
					product.getTranslator(), product.getBookOrigin(), product.getBookCategory());
		} else if (product.getKind() == ProductKind.STATIONERY) {
			stationery = new StationeryDetails(product.getColor(), product.getWeight(), product.getMaterial(),
					product.getOrigin(), product.getStationeryType(), product.getBrandId(), brandName);
		}
		return new ProductDto(product.getProductId(), product.getName(), product.getKind(), product.getPrice(),
				product.getVat(), product.getInventory(), storeInventory, product.getCostPrice(), !imageIds.isEmpty(),
				imageIds, book, stationery, product.getIsbn(), product.getBarcode());
	}

	public ProductImageDto toDto(ProductImage image) {
		return new ProductImageDto(image.getImageId(), image.getPosition(), image.getContentType(),
				image.getSizeBytes(), image.getWidth(), image.getHeight());
	}

	public BrandDto toDto(Brand brand) {
		return new BrandDto(brand.getBrandId(), brand.getName(), brand.getCountry());
	}

	public SupplierDto toDto(Supplier supplier) {
		return new SupplierDto(supplier.getSupplierId(), supplier.getName(), supplier.getAddress(),
				supplier.getPhone(), supplier.getEmail(), supplier.getTaxCode(), supplier.getDefaultDiscount(),
				supplier.getPaymentTermDays());
	}

	public PromotionDto toDto(Promotion promotion) {
		return new PromotionDto(promotion.getPromotionId(), promotion.getName(), promotion.getKind(),
				promotion.getDiscountType(), promotion.getDiscount(), promotion.getMaxDiscount(),
				promotion.getMinSubtotal(), promotion.isMembersOnly(), promotion.getMinimumRank(),
				promotion.isExcludeDiscountedItems(), promotion.isAllowReturns(), promotion.getStartedDate(),
				promotion.getEndedDate());
	}
}
