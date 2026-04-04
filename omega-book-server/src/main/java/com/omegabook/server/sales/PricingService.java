package com.omegabook.server.sales;

import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;

import com.omegabook.common.dto.sales.CartItem;
import com.omegabook.common.enums.CustomerRank;
import com.omegabook.common.error.ApiErrorCode;
import com.omegabook.server.catalog.CatalogMapper;
import com.omegabook.server.common.ApiException;
import com.omegabook.server.domain.Customer;
import com.omegabook.server.domain.Product;
import com.omegabook.server.domain.ProductPromotionDetail;
import com.omegabook.server.domain.Promotion;
import com.omegabook.server.repository.CustomerRepository;
import com.omegabook.server.repository.ProductPromotionDetailRepository;
import com.omegabook.server.repository.ProductRepository;
import com.omegabook.server.repository.PromotionRepository;

/**
 * Tính tiền giỏ hàng ở server: giá, tồn kho, khuyến mãi sản phẩm và khuyến mãi
 * hóa đơn đều lấy từ CSDL tại thời điểm gọi, client không tự tính.
 * Phải được gọi bên trong một transaction.
 */
@Service
class PricingService {

	private final CustomerRepository customerRepository;
	private final ProductRepository productRepository;
	private final ProductPromotionDetailRepository productPromotionRepository;
	private final PromotionRepository promotionRepository;
	private final CatalogMapper catalogMapper;
	private final Clock clock;

	PricingService(CustomerRepository customerRepository, ProductRepository productRepository,
			ProductPromotionDetailRepository productPromotionRepository, PromotionRepository promotionRepository,
			CatalogMapper catalogMapper, Clock clock) {
		this.customerRepository = customerRepository;
		this.productRepository = productRepository;
		this.productPromotionRepository = productPromotionRepository;
		this.promotionRepository = promotionRepository;
		this.catalogMapper = catalogMapper;
		this.clock = clock;
	}

	/**
	 * @param requestedPromotionId khuyến mãi hóa đơn khách chọn; {@code null} = tự chọn tốt nhất
	 * @param applyPromotions      {@code false} khi lưu tạm (đơn tạm không giữ khuyến mãi)
	 */
	PricedCart price(String customerId, List<CartItem> cartItems, String requestedPromotionId,
			boolean applyPromotions) {
		Customer customer = customerRepository.findById(customerId.trim())
				.orElseThrow(() -> new ApiException(ApiErrorCode.CUSTOMER_NOT_FOUND));
		boolean defaultCustomer = catalogMapper.isDefaultCustomer(customer);
		LocalDate today = LocalDate.now(clock);

		Map<String, Integer> quantities = mergeQuantities(cartItems);
		Map<String, Product> products = productRepository.findByProductIdIn(quantities.keySet()).stream()
				.collect(Collectors.toMap(Product::getProductId, Function.identity()));
		Map<String, List<PricingCalculator.Discount>> productDiscounts = applyPromotions && !quantities.isEmpty()
				? productDiscounts(quantities.keySet(), today)
				: Map.of();

		List<PricedCart.Item> items = new ArrayList<>();
		double subTotal = 0;
		for (Map.Entry<String, Integer> entry : quantities.entrySet()) {
			String productId = entry.getKey();
			int quantity = entry.getValue();
			Product product = products.get(productId);
			if (product == null) {
				throw new ApiException(ApiErrorCode.PRODUCT_NOT_FOUND, "Không tìm thấy sản phẩm có mã " + productId,
						Map.of("productId", productId));
			}
			if (product.getPrice() <= 0) {
				throw new ApiException(ApiErrorCode.VALIDATION_FAILED, "Sản phẩm " + productId + " chưa có giá bán",
						Map.of("productId", productId));
			}
			if (quantity > product.getInventory()) {
				throw insufficientStock(product);
			}
			double unitDiscount = PricingCalculator.bestUnitDiscount(product.getPrice(),
					productDiscounts.getOrDefault(productId, List.of()));
			PricingCalculator.Line line = PricingCalculator.priceLine(product.getPrice(), quantity, unitDiscount);
			items.add(new PricedCart.Item(product, line));
			subTotal += line.lineTotal();
		}

		List<PricingCalculator.Choice<Promotion>> available = List.of();
		PricingCalculator.Choice<Promotion> applied = null;
		if (applyPromotions) {
			if (defaultCustomer) {
				if (requestedPromotionId != null) {
					throw new ApiException(ApiErrorCode.PROMOTION_NOT_APPLICABLE,
							"Khách hàng mặc định không thể sử dụng khuyến mãi trên hóa đơn");
				}
			} else {
				available = orderPromotionChoices(customer.getRank(), today, subTotal);
				applied = selectPromotion(available, requestedPromotionId);
			}
		}
		double totalDue = subTotal - (applied == null ? 0 : applied.amount());
		return new PricedCart(customer, defaultCustomer, items, subTotal, applied, totalDue, available);
	}

	static ApiException insufficientStock(Product product) {
		return new ApiException(ApiErrorCode.INSUFFICIENT_STOCK,
				"Sản phẩm " + product.getProductId() + " chỉ còn " + product.getInventory() + " trong kho",
				Map.of("productId", product.getProductId(), "available", product.getInventory()));
	}

	private static Map<String, Integer> mergeQuantities(List<CartItem> cartItems) {
		Map<String, Integer> quantities = new LinkedHashMap<>();
		for (CartItem item : cartItems) {
			if (item.quantity() <= 0) {
				throw new ApiException(ApiErrorCode.VALIDATION_FAILED, "Số lượng sản phẩm phải lớn hơn 0");
			}
			quantities.merge(item.productId().trim(), item.quantity(), Integer::sum);
		}
		return quantities;
	}

	private Map<String, List<PricingCalculator.Discount>> productDiscounts(java.util.Set<String> productIds,
			LocalDate today) {
		Map<String, List<PricingCalculator.Discount>> result = new LinkedHashMap<>();
		for (ProductPromotionDetail detail : productPromotionRepository.findActiveForProducts(productIds, today)) {
			Promotion promotion = detail.getPromotion();
			result.computeIfAbsent(detail.getProductId(), id -> new ArrayList<>())
					.add(new PricingCalculator.Discount(promotion.getDiscountType(), promotion.getDiscount()));
		}
		return result;
	}

	private List<PricingCalculator.Choice<Promotion>> orderPromotionChoices(CustomerRank rank, LocalDate today,
			double subTotal) {
		List<CustomerRank> eligibleRanks = Arrays.stream(CustomerRank.values()).filter(rank::satisfies).toList();
		return promotionRepository.findActiveOrderPromotions(today, eligibleRanks).stream()
				.map(p -> new PricingCalculator.Choice<>(p,
						PricingCalculator.discountAmount(p.getDiscountType(), p.getDiscount(), subTotal)))
				.toList();
	}

	private static PricingCalculator.Choice<Promotion> selectPromotion(
			List<PricingCalculator.Choice<Promotion>> available, String requestedPromotionId) {
		if (requestedPromotionId == null || requestedPromotionId.isBlank()) {
			return PricingCalculator.best(available).orElse(null);
		}
		String id = requestedPromotionId.trim();
		return available.stream().filter(choice -> choice.promotion().getPromotionId().equals(id)).findFirst()
				.orElseThrow(() -> new ApiException(ApiErrorCode.PROMOTION_NOT_APPLICABLE,
						"Khuyến mãi " + id + " không áp dụng được cho khách hàng/hóa đơn này"));
	}
}
