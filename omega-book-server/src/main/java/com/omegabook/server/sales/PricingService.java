package com.omegabook.server.sales;

import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;

import com.omegabook.common.dto.sales.CartItem;
import com.omegabook.common.enums.PromotionKind;
import com.omegabook.common.enums.StockBucket;
import com.omegabook.common.error.ApiErrorCode;
import com.omegabook.server.catalog.CatalogMapper;
import com.omegabook.server.common.ApiException;
import com.omegabook.server.common.Texts;
import com.omegabook.server.domain.Customer;
import com.omegabook.server.domain.Product;
import com.omegabook.server.domain.ProductPromotionDetail;
import com.omegabook.server.domain.Promotion;
import com.omegabook.server.domain.StockLevel;
import com.omegabook.server.inventory.StockService;
import com.omegabook.server.repository.CustomerRepository;
import com.omegabook.server.repository.ProductPromotionDetailRepository;
import com.omegabook.server.repository.ProductRepository;
import com.omegabook.server.repository.PromotionRepository;
import com.omegabook.server.repository.StockLevelRepository;
import com.omegabook.server.vouchers.VoucherCalculator;
import com.omegabook.server.vouchers.VoucherCheck;
import com.omegabook.server.vouchers.VoucherValidator;

/**
 * Tính tiền giỏ hàng ở server: giá, tồn kho (của cửa hàng bán), khuyến mãi sản phẩm và khuyến mãi
 * hóa đơn đều lấy từ CSDL tại thời điểm gọi, client không tự tính. Chỉ xét chương trình đang diễn ra tại cửa hàng
 * bán (chương trình đã dừng hết hiệu lực ngay). Voucher (giai đoạn 10) tính sau cùng, xem
 * {@link PricingCalculator#withVoucher}.
 * Phải được gọi bên trong một transaction.
 */
@Service
public class PricingService {

	private final CustomerRepository customerRepository;
	private final ProductRepository productRepository;
	private final ProductPromotionDetailRepository productPromotionRepository;
	private final PromotionRepository promotionRepository;
	private final StockLevelRepository stockLevelRepository;
	private final CatalogMapper catalogMapper;
	private final VoucherValidator voucherValidator;
	private final Clock clock;

	PricingService(CustomerRepository customerRepository, ProductRepository productRepository,
			ProductPromotionDetailRepository productPromotionRepository, PromotionRepository promotionRepository,
			StockLevelRepository stockLevelRepository, CatalogMapper catalogMapper, VoucherValidator voucherValidator,
			Clock clock) {
		this.voucherValidator = voucherValidator;
		this.customerRepository = customerRepository;
		this.productRepository = productRepository;
		this.stockLevelRepository = stockLevelRepository;
		this.productPromotionRepository = productPromotionRepository;
		this.promotionRepository = promotionRepository;
		this.catalogMapper = catalogMapper;
		this.clock = clock;
	}

	/**
	 * Mã voucher thu ngân nhập cho giỏ hàng.
	 *
	 * @param employeeId nhân viên nhập mã (chống dò mã tính theo nhân viên)
	 * @param code       mã đã nhập (chưa chuẩn hoá)
	 * @param forUpdate  {@code true} khi thanh toán: khoá dòng mã rồi dòng đợt và xét lại dưới khoá
	 */
	record VoucherEntry(String employeeId, String code, boolean forUpdate) {

		/** {@code null} khi không nhập mã. */
		static VoucherEntry of(String employeeId, String code, boolean forUpdate) {
			return code == null || code.isBlank() ? null : new VoucherEntry(employeeId, code, forUpdate);
		}
	}

	PricedCart price(String storeId, String customerId, List<CartItem> cartItems, String requestedPromotionId,
			boolean applyPromotions) {
		return price(storeId, customerId, cartItems, requestedPromotionId, applyPromotions, null);
	}

	/**
	 * @param storeId              cửa hàng bán (kiểm tra tồn của cửa hàng này)
	 * @param requestedPromotionId khuyến mãi hóa đơn khách chọn; {@code null} = tự chọn tốt nhất
	 * @param applyPromotions      {@code false} khi lưu tạm (đơn tạm không giữ khuyến mãi, không xét voucher)
	 * @param voucher              mã voucher, {@code null} = không dùng voucher. Mã không dùng được thì ném
	 *                             {@code VOUCHER_NOT_APPLICABLE} (lí do trong {@code errors.reason}); nhân viên đang
	 *                             bị khoá ô voucher thì {@code VOUCHER_ENTRY_LOCKED}
	 */
	PricedCart price(String storeId, String customerId, List<CartItem> cartItems, String requestedPromotionId,
			boolean applyPromotions, VoucherEntry voucher) {
		// Mã gõ tay/quét (khách hàng, sản phẩm) không phân biệt hoa thường như trên SQL Server cũ.
		Customer customer = customerRepository.findById(Texts.normalizeId(customerId))
				.orElseThrow(() -> new ApiException(ApiErrorCode.CUSTOMER_NOT_FOUND));
		boolean defaultCustomer = catalogMapper.isDefaultCustomer(customer);
		LocalDate today = LocalDate.now(clock);

		Map<String, Integer> quantities = mergeQuantities(cartItems);
		List<PricedCart.Item> items = priceItems(storeId, quantities, applyPromotions, today);
		double subTotal = items.stream().mapToDouble(item -> item.line().lineTotal()).sum();

		List<PricingCalculator.Choice<Promotion>> available = List.of();
		List<PricingCalculator.Hint<Promotion>> hints = List.of();
		PricingCalculator.Choice<Promotion> applied = null;
		if (applyPromotions) {
			List<PricingCalculator.OrderOffer<Promotion>> offers = promotionRepository
					.findRunning(PromotionKind.ORDER, today, storeId).stream()
					.filter(promotion -> serves(promotion, customer, defaultCustomer))
					.map(PricingService::orderOffer).toList();
			PricingCalculator.OrderEvaluation<Promotion> evaluation = PricingCalculator
					.evaluateOrder(items.stream().map(PricedCart.Item::line).toList(), offers);
			available = evaluation.eligible();
			hints = evaluation.hints();
			applied = selectPromotion(available, requestedPromotionId);
		}
		if (!applyPromotions || voucher == null) {
			double totalDue = subTotal - (applied == null ? 0 : applied.amount());
			return new PricedCart(customer, defaultCustomer, items, subTotal, applied, totalDue, available, hints);
		}

		// Voucher: xét mã (khoá, lí do không dùng được), rồi tính trên giỏ hàng sau khuyến mãi hoá đơn.
		VoucherCheck check = voucherValidator
				.check(voucher.employeeId(), storeId, voucher.code(), customer, defaultCustomer, voucher.forUpdate())
				.orThrow();
		PricingCalculator.VoucherPricing<Promotion> pricing = PricingCalculator.withVoucher(
				items.stream().map(PricedCart.Item::line).toList(), VoucherCalculator.Terms.of(check.batch()), applied,
				applied != null && applied.promotion().isExcludeDiscountedItems(), available);
		if (!pricing.evaluation().applicable()) {
			throw VoucherValidator.cartRejection(check, pricing.evaluation()).toException();
		}
		double totalDue = Math.max(0, subTotal - pricing.totalDiscount());
		return new PricedCart(customer, defaultCustomer, items, subTotal, pricing.appliedPromotion(), totalDue,
				available, hints, check, pricing.evaluation(), pricing.betterPromotion());
	}

	/**
	 * Khách có thuộc đối tượng của khuyến mãi hoá đơn không: chương trình "mọi khách" áp dụng cả khách lẻ; chương
	 * trình "chỉ thành viên" cần khách có tài khoản thành viên, đạt hạng tối thiểu (nếu có).
	 */
	static boolean serves(Promotion promotion, Customer customer, boolean defaultCustomer) {
		if (!promotion.isMembersOnly()) {
			return true;
		}
		return !defaultCustomer && customer.getRank() != null && customer.getRank().satisfies(promotion.getMinimumRank());
	}

	private static PricingCalculator.OrderOffer<Promotion> orderOffer(Promotion promotion) {
		return new PricingCalculator.OrderOffer<>(promotion, promotion.getDiscountType(), promotion.getDiscount(),
				promotion.getMaxDiscount(), promotion.getMinSubtotal(), promotion.isExcludeDiscountedItems());
	}

	/**
	 * Giá bán hiện tại của từng sản phẩm, gồm giảm giá theo sản phẩm nhưng KHÔNG có khuyến mãi hóa đơn
	 * (dùng cho hàng khách nhận khi đổi hàng). Kiểm tra sản phẩm tồn tại, có giá bán và cửa hàng đủ tồn kho.
	 */
	public List<PricedProduct> priceProducts(String storeId, List<CartItem> cartItems) {
		LocalDate today = LocalDate.now(clock);
		return priceItems(storeId, mergeQuantities(cartItems), true, today).stream()
				.map(item -> new PricedProduct(item.product(), item.line(), item.promotion())).toList();
	}

	private List<PricedCart.Item> priceItems(String storeId, Map<String, Integer> quantities,
			boolean applyPromotions, LocalDate today) {
		Map<String, Product> products = productRepository.findByProductIdIn(quantities.keySet()).stream()
				.collect(Collectors.toMap(Product::getProductId, Function.identity()));
		Map<String, Integer> available = quantities.isEmpty() ? Map.of()
				: stockLevelRepository.findByStore(storeId, quantities.keySet()).stream()
						.collect(Collectors.toMap(StockLevel::getProductId, StockLevel::getOnHand));
		Map<String, List<PricingCalculator.Offer<Promotion>>> productOffers = applyPromotions && !quantities.isEmpty()
				? productOffers(quantities.keySet(), today, storeId)
				: Map.of();

		List<PricedCart.Item> items = new ArrayList<>();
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
			int inStore = available.getOrDefault(productId, 0);
			if (quantity > inStore) {
				throw StockService.insufficient(storeId, product, StockBucket.SELLABLE, inStore);
			}
			PricingCalculator.Choice<Promotion> best = PricingCalculator
					.bestUnitDiscount(product.getPrice(), productOffers.getOrDefault(productId, List.of()))
					.orElse(null);
			PricingCalculator.Line line = PricingCalculator.priceLine(product.getPrice(), quantity,
					best == null ? 0 : best.amount());
			items.add(new PricedCart.Item(product, line, inStore, best == null ? null : best.promotion()));
		}
		return items;
	}

	private static Map<String, Integer> mergeQuantities(List<CartItem> cartItems) {
		Map<String, Integer> quantities = new LinkedHashMap<>();
		for (CartItem item : cartItems) {
			if (item.quantity() <= 0) {
				throw new ApiException(ApiErrorCode.VALIDATION_FAILED, "Số lượng sản phẩm phải lớn hơn 0");
			}
			quantities.merge(Texts.normalizeId(item.productId()), item.quantity(), Integer::sum);
		}
		return quantities;
	}

	private Map<String, List<PricingCalculator.Offer<Promotion>>> productOffers(Set<String> productIds,
			LocalDate today, String storeId) {
		Map<String, List<PricingCalculator.Offer<Promotion>>> result = new LinkedHashMap<>();
		List<ProductPromotionDetail> details = new ArrayList<>(
				productPromotionRepository.findRunningForProducts(productIds, today, storeId));
		details.sort(Comparator.comparing(detail -> detail.getPromotion().getPromotionId()));
		for (ProductPromotionDetail detail : details) {
			Promotion promotion = detail.getPromotion();
			result.computeIfAbsent(detail.getProductId(), id -> new ArrayList<>()).add(
					new PricingCalculator.Offer<>(promotion, promotion.getDiscountType(), promotion.getDiscount()));
		}
		return result;
	}

	private static PricingCalculator.Choice<Promotion> selectPromotion(
			List<PricingCalculator.Choice<Promotion>> available, String requestedPromotionId) {
		if (requestedPromotionId == null || requestedPromotionId.isBlank()) {
			return PricingCalculator.best(available).orElse(null);
		}
		String id = Texts.normalizeId(requestedPromotionId);
		return available.stream().filter(choice -> choice.promotion().getPromotionId().equals(id)).findFirst()
				.orElseThrow(() -> new ApiException(ApiErrorCode.PROMOTION_NOT_APPLICABLE,
						"Khuyến mãi " + id + " không áp dụng được cho khách hàng, hoá đơn này",
						Map.of("promotionId", id)));
	}
}
