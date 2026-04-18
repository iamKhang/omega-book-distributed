package com.omegabook.client.api;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.IntFunction;

import com.omegabook.common.api.ApiPaths;
import com.omegabook.common.dto.auth.ChangePasswordRequest;
import com.omegabook.common.dto.auth.LoginRequest;
import com.omegabook.common.dto.auth.LoginResponse;
import com.omegabook.common.dto.auth.SessionDto;
import com.omegabook.common.dto.catalog.BrandDto;
import com.omegabook.common.dto.catalog.BrandRequest;
import com.omegabook.common.dto.catalog.CustomerDto;
import com.omegabook.common.dto.catalog.CustomerRequest;
import com.omegabook.common.dto.catalog.ProductDto;
import com.omegabook.common.dto.catalog.ProductRequest;
import com.omegabook.common.dto.catalog.SupplierDto;
import com.omegabook.common.dto.catalog.SupplierRequest;
import com.omegabook.common.dto.common.PageResponse;
import com.omegabook.common.dto.returns.ApproveReturnRequest;
import com.omegabook.common.dto.returns.CompleteRefundRequest;
import com.omegabook.common.dto.returns.RefundDto;
import com.omegabook.common.dto.returns.ReturnOrderDto;
import com.omegabook.common.dto.returns.ReturnOrderSummaryDto;
import com.omegabook.common.dto.returns.ReturnQuoteDto;
import com.omegabook.common.dto.returns.ReturnQuoteRequest;
import com.omegabook.common.dto.returns.ReturnRequest;
import com.omegabook.common.dto.returns.ReturnableBillDto;
import com.omegabook.common.dto.sales.BillDto;
import com.omegabook.common.dto.sales.BillSummaryDto;
import com.omegabook.common.dto.sales.CheckoutRequest;
import com.omegabook.common.dto.sales.DraftDto;
import com.omegabook.common.dto.sales.DraftRequest;
import com.omegabook.common.dto.sales.DraftSummaryDto;
import com.omegabook.common.dto.sales.QuoteRequest;
import com.omegabook.common.dto.sales.QuoteResponse;
import com.omegabook.common.enums.PaymentMethod;
import com.omegabook.common.enums.RefundStatus;
import com.omegabook.common.error.ApiErrorCode;

import tools.jackson.core.type.TypeReference;

/**
 * Các API của Omega Book server mà client đang dùng. Các phương thức chặn
 * (blocking), gọi từ luồng nền.
 */
public final class OmegaBookApi {

	private final ApiClient client;

	public OmegaBookApi(ApiClient client) {
		this.client = client;
	}

	public ApiClient client() {
		return client;
	}

	// ---------------------------------------------------------------- Đăng nhập

	public LoginResponse login(String employeeId, String password, boolean force) {
		LoginResponse response = client.post(ApiPaths.AUTH_LOGIN, new LoginRequest(employeeId, password, force),
				LoginResponse.class);
		client.setAccessToken(response.accessToken());
		return response;
	}

	/** Đóng ca làm việc của phiên hiện tại. Token luôn bị xóa ở client, kể cả khi lỗi. */
	public void logout() {
		logout(client.accessToken());
	}

	/**
	 * Đóng ca làm việc của phiên có token {@code token}. Dùng khi giao diện đã chuyển
	 * về màn hình đăng nhập trước khi yêu cầu này chạy xong.
	 */
	public void logout(String token) {
		if (token == null) {
			return;
		}
		try {
			client.postWithToken(token, ApiPaths.AUTH_LOGOUT, null, Void.class);
		} finally {
			client.clearAccessToken(token);
		}
	}

	public SessionDto me() {
		return client.get(ApiPaths.AUTH_ME, SessionDto.class);
	}

	public void changePassword(String employeeId, String currentPassword, String newPassword) {
		client.post(ApiPaths.AUTH_CHANGE_PASSWORD, new ChangePasswordRequest(employeeId, currentPassword, newPassword),
				Void.class);
	}

	// ---------------------------------------------------------------- Sản phẩm

	/** Số phần tử tối đa server trả về trong một trang. */
	public static final int MAX_PAGE_SIZE = 200;

	public ProductDto product(String productId) {
		return client.get(ApiPaths.PRODUCTS + "/" + encode(productId), ProductDto.class);
	}

	/** @param page số trang, bắt đầu từ 0 */
	public PageResponse<ProductDto> searchProducts(ProductQuery query, int page, int size) {
		return client.get(query.appendTo(ApiPaths.PRODUCTS, page, size), new TypeReference<PageResponse<ProductDto>>() {
		});
	}

	/** Mọi sản phẩm khớp bộ lọc (tải lần lượt từng trang), dùng cho xuất Excel. */
	public List<ProductDto> allProducts(ProductQuery query) {
		return collectPages(page -> searchProducts(query, page, MAX_PAGE_SIZE));
	}

	public ProductDto createProduct(ProductRequest request) {
		return client.post(ApiPaths.PRODUCTS, request, ProductDto.class);
	}

	public ProductDto updateProduct(String productId, ProductRequest request) {
		return client.put(ApiPaths.PRODUCTS + "/" + encode(productId), request, ProductDto.class);
	}

	/** Ảnh của sản phẩm (JPEG, PNG hoặc GIF), {@code null} nếu sản phẩm chưa có ảnh. */
	public byte[] productImage(String productId) {
		try {
			return client.getBytes(ApiPaths.PRODUCTS + "/" + encode(productId) + ApiPaths.IMAGE);
		} catch (ApiException e) {
			if (e.is(ApiErrorCode.PRODUCT_IMAGE_NOT_FOUND)) {
				return null;
			}
			throw e;
		}
	}

	/** Lưu ảnh sản phẩm. Server tự nhận dạng định dạng từ nội dung file. */
	public void saveProductImage(String productId, byte[] image) {
		client.putBytes(ApiPaths.PRODUCTS + "/" + encode(productId) + ApiPaths.IMAGE, image,
				"application/octet-stream");
	}

	// ---------------------------------------------------------------- Khách hàng

	public CustomerDto customer(String customerId) {
		return client.get(ApiPaths.CUSTOMERS + "/" + encode(customerId), CustomerDto.class);
	}

	/** @param page số trang, bắt đầu từ 0 */
	public PageResponse<CustomerDto> searchCustomers(CustomerQuery query, int page, int size) {
		return client.get(query.appendTo(ApiPaths.CUSTOMERS, page, size),
				new TypeReference<PageResponse<CustomerDto>>() {
				});
	}

	/** Mọi khách hàng khớp bộ lọc (tải lần lượt từng trang). */
	public List<CustomerDto> allCustomers(CustomerQuery query) {
		return collectPages(page -> searchCustomers(query, page, MAX_PAGE_SIZE));
	}

	public CustomerDto createCustomer(CustomerRequest request) {
		return client.post(ApiPaths.CUSTOMERS, request, CustomerDto.class);
	}

	public CustomerDto updateCustomer(String customerId, CustomerRequest request) {
		return client.put(ApiPaths.CUSTOMERS + "/" + encode(customerId), request, CustomerDto.class);
	}

	/** Tìm khách hàng theo số điện thoại, trả về {@code null} nếu không có. */
	public CustomerDto findCustomerByPhone(String phone) {
		try {
			return client.get(ApiPaths.CUSTOMERS + "?phone=" + encode(phone), CustomerDto.class);
		} catch (ApiException e) {
			if (e.is(ApiErrorCode.CUSTOMER_NOT_FOUND)) {
				return null;
			}
			throw e;
		}
	}

	public CustomerDto defaultCustomer() {
		return client.get(ApiPaths.CUSTOMERS_DEFAULT, CustomerDto.class);
	}

	// ---------------------------------------------------------------- Thương hiệu, nhà cung cấp

	/** @param search mã bắt đầu bằng, hoặc tên/quốc gia chứa chuỗi này; rỗng để lấy tất cả */
	public List<BrandDto> brands(String search) {
		return client.get(new QueryString().add("search", search).appendTo(ApiPaths.BRANDS),
				new TypeReference<List<BrandDto>>() {
				});
	}

	public BrandDto createBrand(BrandRequest request) {
		return client.post(ApiPaths.BRANDS, request, BrandDto.class);
	}

	public BrandDto updateBrand(String brandId, BrandRequest request) {
		return client.put(ApiPaths.BRANDS + "/" + encode(brandId), request, BrandDto.class);
	}

	/** @param search mã bắt đầu bằng, hoặc tên/địa chỉ chứa chuỗi này; rỗng để lấy tất cả */
	public List<SupplierDto> suppliers(String search) {
		return client.get(new QueryString().add("search", search).appendTo(ApiPaths.SUPPLIERS),
				new TypeReference<List<SupplierDto>>() {
				});
	}

	/** Chỉ cửa hàng trưởng. */
	public SupplierDto createSupplier(SupplierRequest request) {
		return client.post(ApiPaths.SUPPLIERS, request, SupplierDto.class);
	}

	/** Chỉ cửa hàng trưởng. */
	public SupplierDto updateSupplier(String supplierId, SupplierRequest request) {
		return client.put(ApiPaths.SUPPLIERS + "/" + encode(supplierId), request, SupplierDto.class);
	}

	// ---------------------------------------------------------------- Bán hàng

	public QuoteResponse quote(QuoteRequest request) {
		return client.post(ApiPaths.SALES_QUOTE, request, QuoteResponse.class);
	}

	public BillDto checkout(CheckoutRequest request) {
		return client.post(ApiPaths.SALES_CHECKOUT, request, BillDto.class);
	}

	public List<DraftSummaryDto> drafts() {
		return client.get(ApiPaths.SALES_DRAFTS, new TypeReference<List<DraftSummaryDto>>() {
		});
	}

	public DraftDto draft(String draftId) {
		return client.get(ApiPaths.SALES_DRAFTS + "/" + encode(draftId), DraftDto.class);
	}

	public DraftDto createDraft(DraftRequest request) {
		return client.post(ApiPaths.SALES_DRAFTS, request, DraftDto.class);
	}

	public DraftDto updateDraft(String draftId, DraftRequest request) {
		return client.put(ApiPaths.SALES_DRAFTS + "/" + encode(draftId), request, DraftDto.class);
	}

	public void deleteDraft(String draftId) {
		client.delete(ApiPaths.SALES_DRAFTS + "/" + encode(draftId), Void.class);
	}

	/** Xóa mọi đơn tạm do nhân viên đang đăng nhập tạo, trả về số đơn đã xóa. */
	public int deleteMyDrafts() {
		Map<?, ?> result = client.delete(ApiPaths.SALES_DRAFTS_MINE, Map.class);
		Object deleted = result == null ? null : result.get("deleted");
		return deleted instanceof Number number ? number.intValue() : 0;
	}

	// ---------------------------------------------------------------- Hóa đơn

	/** Hóa đơn đã thanh toán, mới nhất trước. @param page số trang, bắt đầu từ 0 */
	public PageResponse<BillSummaryDto> searchBills(BillQuery query, int page, int size) {
		return client.get(query.appendTo(ApiPaths.BILLS, page, size),
				new TypeReference<PageResponse<BillSummaryDto>>() {
				});
	}

	/** Mọi hóa đơn khớp bộ lọc, dùng cho xuất Excel. */
	public List<BillSummaryDto> allBills(BillQuery query) {
		return collectPages(page -> searchBills(query, page, MAX_PAGE_SIZE));
	}

	/** Hóa đơn đầy đủ (xem chi tiết, in lại). */
	public BillDto bill(String orderId) {
		return client.get(ApiPaths.BILLS + "/" + encode(orderId), BillDto.class);
	}

	// ---------------------------------------------------------------- Đổi trả

	/** Hạn đổi trả và số lượng còn được đổi trả của từng sản phẩm trong hóa đơn. */
	public ReturnableBillDto returnableBill(String orderId) {
		return client.get(ApiPaths.BILLS + "/" + encode(orderId) + ApiPaths.RETURNABLE, ReturnableBillDto.class);
	}

	public ReturnQuoteDto quoteReturn(ReturnQuoteRequest request) {
		return client.post(ApiPaths.RETURNS_QUOTE, request, ReturnQuoteDto.class);
	}

	public ReturnOrderDto createReturn(ReturnRequest request) {
		return client.post(ApiPaths.RETURNS, request, ReturnOrderDto.class);
	}

	/** Đơn đổi trả, mới nhất trước. @param page số trang, bắt đầu từ 0 */
	public PageResponse<ReturnOrderSummaryDto> searchReturns(ReturnQuery query, int page, int size) {
		return client.get(query.appendTo(ApiPaths.RETURNS, page, size),
				new TypeReference<PageResponse<ReturnOrderSummaryDto>>() {
				});
	}

	public ReturnOrderDto returnOrder(String returnOrderId) {
		return client.get(ApiPaths.RETURNS + "/" + encode(returnOrderId), ReturnOrderDto.class);
	}

	/** @param paymentMethod cách khách trả phần chênh lệch khi đổi sang hàng đắt hơn, còn lại {@code null} */
	public ReturnOrderDto approveReturn(String returnOrderId, PaymentMethod paymentMethod) {
		return client.post(ApiPaths.RETURNS + "/" + encode(returnOrderId) + ApiPaths.APPROVE,
				new ApproveReturnRequest(paymentMethod), ReturnOrderDto.class);
	}

	public ReturnOrderDto rejectReturn(String returnOrderId) {
		return client.post(ApiPaths.RETURNS + "/" + encode(returnOrderId) + ApiPaths.REJECT, Map.of(),
				ReturnOrderDto.class);
	}

	// ---------------------------------------------------------------- Hoàn tiền (kế toán)

	/** @param status {@code PENDING} (xếp theo hạn chót) hoặc {@code REFUNDED} (mới hoàn trước) */
	public PageResponse<RefundDto> refunds(RefundStatus status, int page, int size) {
		return client.get(new QueryString().add("status", status).add("page", page).add("size", size)
				.appendTo(ApiPaths.REFUNDS), new TypeReference<PageResponse<RefundDto>>() {
				});
	}

	/** Ghi nhận đã chuyển khoản hoàn tiền, kèm mã giao dịch ngân hàng. */
	public RefundDto completeRefund(String returnOrderId, String reference) {
		return client.post(ApiPaths.REFUNDS + "/" + encode(returnOrderId) + ApiPaths.COMPLETE,
				new CompleteRefundRequest(reference), RefundDto.class);
	}

	private static String encode(String value) {
		return QueryString.encode(value);
	}

	/** Gom mọi trang; dừng ở trang cuối mà server báo, tối đa 1000 trang để không lặp vô hạn. */
	static <T> List<T> collectPages(IntFunction<PageResponse<T>> loader) {
		List<T> all = new ArrayList<>();
		for (int page = 0; page < 1000; page++) {
			PageResponse<T> result = loader.apply(page);
			all.addAll(result.content());
			if (!result.hasNext() || result.content().isEmpty()) {
				break;
			}
		}
		return all;
	}
}
