package com.omegabook.fx.screens.sales;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import com.omegabook.common.dto.catalog.CustomerDto;
import com.omegabook.common.dto.sales.CartItem;
import com.omegabook.common.dto.sales.QuoteLine;
import com.omegabook.common.dto.sales.QuoteResponse;

/**
 * Đơn hàng đang lập ở quầy. Mọi con số (giá, khuyến mãi, voucher, tồn kho) là của server ({@link #quote()}); đơn chỉ
 * giữ giỏ hàng (mã sản phẩm → số lượng) và các lựa chọn của thu ngân. Giỏ chỉ đổi khi server đã chấp nhận (báo giá
 * thành công), nên thiếu hàng hay sai mã thì giỏ giữ nguyên. Chỉ dùng trên luồng JavaFX.
 */
final class SalesOrder {

	private CustomerDto customer;
	private Map<String, Integer> cart = new LinkedHashMap<>();
	private QuoteResponse quote;
	/** Tăng mỗi lần nhận báo giá mới: thanh toán chỉ gửi khi màn hình đang hiện đúng báo giá thu ngân đã xem. */
	private long quoteVersion;
	/** Khuyến mãi hoá đơn thu ngân tự chọn; {@code null} = server chọn khuyến mãi tốt nhất. */
	private String selectedPromotionId;
	/** Đơn lưu tạm đang xử lí, {@code null} nếu là đơn mới. */
	private String draftId;
	/**
	 * Mã voucher đang áp dụng (dạng hiển thị server trả về). Chỉ đặt khi server đã báo giá thành công với mã này; mọi
	 * lần báo giá, thanh toán, lưu tạm đều gửi đúng mã này.
	 */
	private String voucherCode;

	void reset() {
		customer = null;
		cart = new LinkedHashMap<>();
		quote = null;
		quoteVersion++;
		selectedPromotionId = null;
		draftId = null;
		voucherCode = null;
	}

	/** Nhận báo giá thành công: giỏ, mã voucher và khách hàng theo đúng kết quả của server. */
	void apply(QuoteResponse result) {
		cart = toCart(result.lines());
		voucherCode = result.voucher() == null ? null : result.voucher().code();
		quote = result;
		quoteVersion++;
		if (result.customer() != null) {
			customer = result.customer();
		}
	}

	CustomerDto customer() {
		return customer;
	}

	void setCustomer(CustomerDto value) {
		customer = value;
	}

	boolean hasCustomer() {
		return customer != null;
	}

	/** Bản sao giỏ hàng (thứ tự thêm vào). */
	Map<String, Integer> cart() {
		return new LinkedHashMap<>(cart);
	}

	boolean isEmpty() {
		return cart.isEmpty();
	}

	boolean contains(String productId) {
		return cart.containsKey(productId);
	}

	/** Tổng số lượng các dòng. */
	int itemCount() {
		return cart.values().stream().mapToInt(Integer::intValue).sum();
	}

	QuoteResponse quote() {
		return quote;
	}

	long quoteVersion() {
		return quoteVersion;
	}

	List<QuoteLine> lines() {
		return quote == null ? List.of() : quote.lines();
	}

	String selectedPromotionId() {
		return selectedPromotionId;
	}

	void setSelectedPromotionId(String value) {
		selectedPromotionId = value;
	}

	String draftId() {
		return draftId;
	}

	void setDraftId(String value) {
		draftId = value;
	}

	String voucherCode() {
		return voucherCode;
	}

	void setVoucherCode(String value) {
		voucherCode = value;
	}

	double subTotal() {
		return quote == null ? 0 : quote.subTotal();
	}

	double orderDiscount() {
		return quote == null ? 0 : quote.orderDiscount();
	}

	/** Giảm voucher của báo giá đang hiện, chỉ khi báo giá đó đúng là của mã đang áp dụng. */
	double voucherDiscount() {
		return quote == null || voucherCode == null || !voucherMatchesQuote() ? 0 : quote.voucherDiscount();
	}

	/** Tổng giảm giá sản phẩm của các dòng. */
	double lineDiscount() {
		return lines().stream().mapToDouble(QuoteLine::discountAmount).sum();
	}

	double totalDue() {
		return quote == null ? 0 : quote.totalDue();
	}

	/** Khuyến mãi hoá đơn đang áp dụng (theo báo giá đang hiện), {@code null} nếu không có. */
	String appliedPromotionId() {
		return quote == null || quote.appliedPromotion() == null ? null
				: quote.appliedPromotion().promotion().promotionId();
	}

	/**
	 * Mã voucher của báo giá đang hiện khớp với mã thu ngân đang áp dụng. Không khớp khi thu ngân vừa bỏ (hoặc máy
	 * vừa bỏ) mã mà báo giá lại chưa xong: khi đó số tiền trên màn hình còn là của báo giá cũ.
	 */
	boolean voucherMatchesQuote() {
		String quoted = quote == null || quote.voucher() == null ? null : quote.voucher().code();
		return Objects.equals(voucherCode, quoted);
	}

	List<CartItem> items() {
		return toItems(cart);
	}

	static List<CartItem> toItems(Map<String, Integer> cart) {
		List<CartItem> items = new ArrayList<>(cart.size());
		cart.forEach((productId, quantity) -> items.add(new CartItem(productId, quantity)));
		return items;
	}

	static Map<String, Integer> toCart(List<QuoteLine> lines) {
		Map<String, Integer> result = new LinkedHashMap<>();
		for (QuoteLine line : lines) {
			result.put(line.productId(), line.quantity());
		}
		return result;
	}
}
