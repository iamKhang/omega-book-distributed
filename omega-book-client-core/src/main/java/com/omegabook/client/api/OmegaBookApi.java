package com.omegabook.client.api;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.IntFunction;

import com.omegabook.common.api.ApiPaths;
import com.omegabook.common.dto.payment.CancelPaymentRequest;
import com.omegabook.common.dto.payment.GatewayRefundRequest;
import com.omegabook.common.dto.payment.ManualConfirmRequest;
import com.omegabook.common.dto.payment.PaymentAttemptDto;
import com.omegabook.common.dto.payment.PaymentProviderDto;
import com.omegabook.common.dto.payment.PaymentTransactionDetailDto;
import com.omegabook.common.dto.payment.PaymentTransactionDto;
import com.omegabook.common.dto.payment.ResolvePaymentRequest;
import com.omegabook.common.dto.admin.CatalogLimitsDto;
import com.omegabook.common.dto.admin.CompanyInfoDto;
import com.omegabook.common.dto.admin.CompanyInfoRequest;
import com.omegabook.common.dto.admin.StoreAdminDto;
import com.omegabook.common.dto.admin.StoreAuditDto;
import com.omegabook.common.dto.admin.StoreDeactivationDto;
import com.omegabook.common.dto.admin.StoreRequest;
import com.omegabook.common.dto.admin.StoreStatusRequest;
import com.omegabook.common.dto.admin.SystemSettingAuditDto;
import com.omegabook.common.dto.admin.SystemSettingDto;
import com.omegabook.common.dto.admin.SystemSettingsRequest;
import com.omegabook.common.dto.auth.ChangePasswordRequest;
import com.omegabook.common.dto.auth.LoginRequest;
import com.omegabook.common.dto.auth.LoginResponse;
import com.omegabook.common.dto.auth.SessionDto;
import com.omegabook.common.dto.cash.CashDropDto;
import com.omegabook.common.dto.cash.CashDropRequest;
import com.omegabook.common.dto.cash.CashSessionDto;
import com.omegabook.common.dto.cash.CashSessionSummaryDto;
import com.omegabook.common.dto.cash.CashSettingsDto;
import com.omegabook.common.dto.cash.CashSettingsRequest;
import com.omegabook.common.dto.cash.CloseCashSessionRequest;
import com.omegabook.common.dto.cash.DayCloseDto;
import com.omegabook.common.dto.cash.DayClosePreviewDto;
import com.omegabook.common.dto.cash.DayCloseRequest;
import com.omegabook.common.dto.cash.LegacyAccountingDto;
import com.omegabook.common.dto.cash.LegacyCashCountDto;
import com.omegabook.common.dto.cash.NoteRequest;
import com.omegabook.common.dto.cash.OpenCashSessionRequest;
import com.omegabook.common.dto.cash.RegisterDto;
import com.omegabook.common.dto.cash.RegisterRequest;
import com.omegabook.common.dto.catalog.BrandDto;
import com.omegabook.common.dto.catalog.BrandRequest;
import com.omegabook.common.dto.catalog.CustomerDto;
import com.omegabook.common.dto.catalog.CustomerRequest;
import com.omegabook.common.dto.catalog.ProductDto;
import com.omegabook.common.dto.catalog.ProductImageDto;
import com.omegabook.common.dto.catalog.ProductImportDto;
import com.omegabook.common.dto.catalog.ProductImportRowDto;
import com.omegabook.common.dto.catalog.ProductImageOrderRequest;
import com.omegabook.common.dto.catalog.ProductRequest;
import com.omegabook.common.dto.catalog.SupplierDto;
import com.omegabook.common.dto.catalog.SupplierRequest;
import com.omegabook.common.dto.common.PageResponse;
import com.omegabook.common.dto.release.ClientPlatformPolicyDto;
import com.omegabook.common.dto.release.ClientReleaseAuditDto;
import com.omegabook.common.dto.release.ClientReleaseDetailDto;
import com.omegabook.common.dto.release.ClientReleaseDto;
import com.omegabook.common.dto.release.ClientReleaseOverviewDto;
import com.omegabook.common.dto.release.ClientUpdateInfoDto;
import com.omegabook.common.dto.release.ClientUsageDto;
import com.omegabook.common.dto.release.MinimumVersionRequest;
import com.omegabook.common.dto.release.WithdrawReleaseRequest;
import com.omegabook.common.dto.inventory.CountRequest;
import com.omegabook.common.dto.inventory.MinQuantityRequest;
import com.omegabook.common.dto.inventory.ProductStockDto;
import com.omegabook.common.dto.inventory.ReceiveTransferRequest;
import com.omegabook.common.dto.inventory.StockLevelDto;
import com.omegabook.common.dto.inventory.StockMovementDto;
import com.omegabook.common.dto.inventory.StockSummaryDto;
import com.omegabook.common.dto.inventory.StocktakeDto;
import com.omegabook.common.dto.inventory.StocktakeRequest;
import com.omegabook.common.dto.inventory.StoreDto;
import com.omegabook.common.dto.inventory.TransferDto;
import com.omegabook.common.dto.inventory.TransferRequest;
import com.omegabook.common.dto.inventory.WriteOffDto;
import com.omegabook.common.dto.inventory.WriteOffRequest;
import com.omegabook.common.dto.payables.SupplierBalanceDto;
import com.omegabook.common.dto.payables.SupplierPaymentRequest;
import com.omegabook.common.dto.payables.SupplierTransactionDto;
import com.omegabook.common.dto.purchasing.GoodsReceiptDto;
import com.omegabook.common.dto.purchasing.GoodsReceiptRequest;
import com.omegabook.common.dto.purchasing.PurchaseOrderDto;
import com.omegabook.common.dto.purchasing.PurchaseOrderRequest;
import com.omegabook.common.dto.purchasing.ReasonRequest;
import com.omegabook.common.dto.purchasing.ReorderSuggestionDto;
import com.omegabook.common.dto.purchasing.SupplierReturnDto;
import com.omegabook.common.dto.purchasing.SupplierReturnRequest;
import com.omegabook.common.dto.report.CustomerReportDto;
import com.omegabook.common.dto.report.EmployeeReportDto;
import com.omegabook.common.dto.report.ProductReportDto;
import com.omegabook.common.dto.report.PromotionReportDto;
import com.omegabook.common.dto.report.ReportDocumentsDto;
import com.omegabook.common.dto.report.SalesReportDto;
import com.omegabook.common.dto.report.SlowMoversDto;
import com.omegabook.common.dto.report.VoucherReportDto;
import com.omegabook.common.dto.voucher.CancelCodesRequest;
import com.omegabook.common.dto.voucher.GenerateCodesRequest;
import com.omegabook.common.dto.voucher.ImportCodesRequest;
import com.omegabook.common.dto.voucher.IssueCodesRequest;
import com.omegabook.common.dto.voucher.UnlockVoucherEntryRequest;
import com.omegabook.common.dto.voucher.VoucherBatchDetailDto;
import com.omegabook.common.dto.voucher.VoucherBatchRequest;
import com.omegabook.common.dto.voucher.VoucherBatchSummaryDto;
import com.omegabook.common.dto.voucher.VoucherCodeDto;
import com.omegabook.common.dto.voucher.VoucherCodesResult;
import com.omegabook.common.dto.voucher.VoucherEntryLockDto;
import com.omegabook.common.dto.voucher.VoucherEventDto;
import com.omegabook.common.dto.voucher.VoucherExportDto;
import com.omegabook.common.dto.voucher.VoucherLookupDto;
import com.omegabook.common.dto.voucher.VoucherUnlockResult;
import com.omegabook.common.dto.voucher.VoucherWarningDto;
import com.omegabook.common.dto.returns.ApproveReturnRequest;
import com.omegabook.common.dto.returns.CompleteRefundRequest;
import com.omegabook.common.dto.returns.RefundDto;
import com.omegabook.common.dto.returns.ReturnOrderDto;
import com.omegabook.common.dto.promotion.PromotionDetailDto;
import com.omegabook.common.dto.promotion.PromotionRequest;
import com.omegabook.common.dto.promotion.PromotionSummaryDto;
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
import com.omegabook.common.dto.staff.AccessAuditDto;
import com.omegabook.common.dto.staff.AccessRequest;
import com.omegabook.common.dto.staff.EmployeeAccessDto;
import com.omegabook.common.dto.staff.EmployeeCreatedDto;
import com.omegabook.common.dto.staff.EmployeeDetailDto;
import com.omegabook.common.dto.staff.EmployeeRequest;
import com.omegabook.common.dto.staff.EmployeeSummaryDto;
import com.omegabook.common.dto.staff.LoginSessionDto;
import com.omegabook.common.dto.staff.PasswordResetDto;
import com.omegabook.common.dto.staff.RoleDto;
import com.omegabook.common.dto.staff.RoleRequest;
import com.omegabook.common.enums.AccessAuditAction;
import com.omegabook.common.enums.CashSessionStatus;
import com.omegabook.common.enums.PaymentMethod;
import com.omegabook.common.enums.PaymentProvider;
import com.omegabook.common.enums.PaymentAttemptStatus;
import com.omegabook.common.enums.ProductKind;
import com.omegabook.common.enums.PromotionKind;
import com.omegabook.common.enums.PromotionStatus;
import com.omegabook.common.enums.RefundStatus;
import com.omegabook.common.enums.ReportCompare;
import com.omegabook.common.enums.ReportGrouping;
import com.omegabook.common.enums.StockBucket;
import com.omegabook.common.enums.VoucherBatchStatus;
import com.omegabook.common.enums.VoucherCodeStatus;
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

	/** Mọi sản phẩm khớp bộ lọc (tải lần lượt từng trang): xuất Excel, thêm hàng loạt vào khuyến mãi. */
	public List<ProductDto> allProducts(ProductQuery query) {
		return collectPages(page -> searchProducts(query, page, MAX_PAGE_SIZE));
	}

	public ProductDto createProduct(ProductRequest request) {
		return client.post(ApiPaths.PRODUCTS, request, ProductDto.class);
	}

	public ProductDto updateProduct(String productId, ProductRequest request) {
		return client.put(ApiPaths.PRODUCTS + "/" + encode(productId), request, ProductDto.class);
	}

	/** Ảnh chính của sản phẩm (JPEG, PNG hoặc GIF), {@code null} nếu sản phẩm chưa có ảnh. */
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

	/** Nội dung một ảnh. Nội dung của một mã ảnh không bao giờ đổi nên có thể giữ lại dùng tiếp. */
	public byte[] productImage(String productId, String imageId) {
		return client.getBytes(productImagesPath(productId) + "/" + encode(imageId));
	}

	/** Thông tin các ảnh của sản phẩm theo thứ tự hiển thị (ảnh chính đứng đầu), không kèm nội dung. */
	public List<ProductImageDto> productImages(String productId) {
		return client.get(productImagesPath(productId), new TypeReference<List<ProductImageDto>>() {
		});
	}

	/** Thêm ảnh vào cuối danh sách ảnh của sản phẩm. Server tự nhận dạng định dạng từ nội dung file. */
	public ProductImageDto addProductImage(String productId, byte[] image) {
		return client.postBytes(productImagesPath(productId), image, "application/octet-stream",
				ProductImageDto.class);
	}

	public void deleteProductImage(String productId, String imageId) {
		client.delete(productImagesPath(productId) + "/" + encode(imageId), Void.class);
	}

	/** Sắp xếp lại ảnh: gửi đúng tất cả mã ảnh của sản phẩm theo thứ tự mới, ảnh đầu tiên thành ảnh chính. */
	public List<ProductImageDto> reorderProductImages(String productId, List<String> imageIds) {
		return client.put(ApiPaths.PRODUCTS + "/" + encode(productId) + ApiPaths.IMAGES_ORDER,
				new ProductImageOrderRequest(imageIds), new TypeReference<List<ProductImageDto>>() {
				});
	}

	private static String productImagesPath(String productId) {
		return ApiPaths.PRODUCTS + "/" + encode(productId) + ApiPaths.IMAGES;
	}

	/**
	 * Tìm sản phẩm theo mã quét hoặc gõ ở quầy: mã sản phẩm, ISBN (10 hoặc 13 số, có hoặc không có gạch) hoặc mã
	 * vạch. Không thấy: {@link ApiException} mã {@code PRODUCT_NOT_FOUND}.
	 */
	public ProductDto productByCode(String code) {
		return client.get(ApiPaths.PRODUCTS_LOOKUP + "?code=" + encode(code), ProductDto.class);
	}

	// ---------------------------------------------------------------- Nhập sản phẩm từ Excel

	/** Dung lượng tối đa của file nhập (server cũng chặn: 413 {@code FILE_TOO_LARGE}). */
	public static final long MAX_IMPORT_FILE_BYTES = 50L * 1024 * 1024;
	/** Tải file lên (kiểm tra cả nghìn dòng có ảnh) và ghi có thể lâu: chờ tối đa 5 phút. */
	public static final Duration IMPORT_TIMEOUT = Duration.ofMinutes(5);
	/** Kiểu MIME của file .xlsx. */
	public static final String XLSX = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";

	/** File mẫu .xlsx (danh sách chọn theo danh mục hiện tại trên server). */
	public byte[] productImportTemplate() {
		return client.getBytes(ApiPaths.PRODUCT_IMPORT_TEMPLATE, Duration.ofMinutes(1));
	}

	/**
	 * Tải file lên để server đọc và kiểm tra (chưa thêm sản phẩm nào).
	 *
	 * @throws IllegalArgumentException nếu file lớn hơn {@link #MAX_IMPORT_FILE_BYTES} (không gửi đi)
	 * @throws UncheckedIOException     nếu không đọc được file
	 */
	public ProductImportDto uploadProductImport(Path file) {
		long size;
		try {
			size = Files.size(file);
		} catch (IOException e) {
			throw new UncheckedIOException("Không đọc được file " + file.getFileName(), e);
		}
		if (size > MAX_IMPORT_FILE_BYTES) {
			throw new IllegalArgumentException("File " + file.getFileName() + " nặng " + megabytes(size)
					+ ", tối đa " + megabytes(MAX_IMPORT_FILE_BYTES) + ". Hãy chia thành nhiều file hoặc giảm dung lượng ảnh.");
		}
		return client.postMultipart(ApiPaths.PRODUCT_IMPORTS, "file", file, file.getFileName().toString(), XLSX,
				ProductImportDto.class, IMPORT_TIMEOUT);
	}

	/** "12,5 MB" (làm tròn lên một chữ số lẻ, để file vượt giới hạn một chút không hiện bằng đúng giới hạn). */
	public static String megabytes(long bytes) {
		double tenths = Math.ceil(bytes * 10 / (1024.0 * 1024.0));
		return String.format(java.util.Locale.forLanguageTag("vi-VN"), "%.1f MB", tenths / 10).replace(",0 MB",
				" MB");
	}

	/** Xem lại kết quả kiểm tra (hoặc kết quả ghi) của một lần nhập. */
	public ProductImportDto productImport(String importId) {
		return client.get(productImportPath(importId), ProductImportDto.class);
	}

	/**
	 * Ảnh hợp lệ của một dòng.
	 *
	 * @param sheet    {@code Sach} hoặc {@code VanPhongPham} ({@link ProductImportRowDto#sheet()})
	 * @param position 0 là ảnh chính
	 * @param size     cạnh dài tối đa (pixel) của ảnh trả về; 0 = ảnh đã kiểm tra nguyên bản
	 */
	public byte[] productImportImage(String importId, String sheet, int rowNumber, int position, int size) {
		return client.getBytes(productImportPath(importId) + ApiPaths.ROWS + "/" + encode(sheet) + "/" + rowNumber
				+ ApiPaths.IMPORT_IMAGES + "/" + position + "?size=" + size);
	}

	/**
	 * Ghi các dòng hợp lệ. Lần nhập đã ghi rồi (bấm hai lần, máy khác ghi): {@link ApiException} mã
	 * {@code IMPORT_ALREADY_COMMITTED}; hết hạn hoặc đã huỷ: {@code IMPORT_NOT_COMMITTABLE}.
	 */
	public ProductImportDto commitProductImport(String importId) {
		return client.post(productImportPath(importId) + ApiPaths.COMMIT, null, ProductImportDto.class,
				IMPORT_TIMEOUT);
	}

	/** File lỗi .xlsx: các dòng lỗi kèm ảnh và cột "Lỗi", sửa xong tải lên lại được. */
	public byte[] productImportErrors(String importId) {
		return client.getBytes(productImportPath(importId) + ApiPaths.ERRORS_XLSX, Duration.ofMinutes(2));
	}

	/** Huỷ lần tải lên chưa ghi (server xoá ảnh tạm). */
	public void cancelProductImport(String importId) {
		client.delete(productImportPath(importId), Void.class);
	}

	private static String productImportPath(String importId) {
		return ApiPaths.PRODUCT_IMPORTS + "/" + encode(importId);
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
		return approveReturn(returnOrderId, paymentMethod, null);
	}

	/** @param registerId quầy của máy này (tiền khách trả thêm vào ca đang mở của quầy), {@code null} nếu chưa chọn */
	public ReturnOrderDto approveReturn(String returnOrderId, PaymentMethod paymentMethod, String registerId) {
		return client.post(ApiPaths.RETURNS + "/" + encode(returnOrderId) + ApiPaths.APPROVE,
				new ApproveReturnRequest(paymentMethod, registerId), ReturnOrderDto.class);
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

	/** Gửi lại lệnh hoàn qua ví MoMo bị lỗi. */
	public RefundDto retryGatewayRefund(String returnOrderId) {
		return client.post(ApiPaths.REFUNDS + "/" + encode(returnOrderId) + ApiPaths.GATEWAY_RETRY, Map.of(),
				RefundDto.class);
	}

	// ---------------------------------------------------------------- Thanh toán qua cổng (PayOS, MoMo)

	/** Cổng đã cấu hình ở máy chủ (không kèm khoá). */
	public List<PaymentProviderDto> paymentProviders() {
		return client.get(ApiPaths.PAYMENT_PROVIDERS, new TypeReference<List<PaymentProviderDto>>() {
		});
	}

	/** Tạo mã QR cho giỏ hàng ({@code paymentMethod} PAYOS hoặc MOMO). */
	public PaymentAttemptDto startPayment(CheckoutRequest request) {
		return client.post(ApiPaths.PAYMENT_ATTEMPTS, request, PaymentAttemptDto.class);
	}

	/** Trạng thái mã (máy chủ tự hỏi cổng khi cần). */
	public PaymentAttemptDto payment(String attemptId) {
		return client.get(ApiPaths.PAYMENT_ATTEMPTS + "/" + encode(attemptId), PaymentAttemptDto.class);
	}

	public PaymentAttemptDto cancelPayment(String attemptId, String reason) {
		return client.post(ApiPaths.PAYMENT_ATTEMPTS + "/" + encode(attemptId) + ApiPaths.CANCEL,
				new CancelPaymentRequest(reason), PaymentAttemptDto.class);
	}

	public PaymentAttemptDto confirmPaymentManually(String attemptId, ManualConfirmRequest request) {
		return client.post(ApiPaths.PAYMENT_ATTEMPTS + "/" + encode(attemptId) + ApiPaths.MANUAL_CONFIRM, request,
				PaymentAttemptDto.class);
	}

	/** Đối soát: giao dịch cổng (lọc cửa hàng, cổng, trạng thái, chỉ giao dịch có vấn đề, ngày tạo). */
	public PageResponse<PaymentTransactionDto> paymentTransactions(String storeId, PaymentProvider provider,
			PaymentAttemptStatus status, boolean issuesOnly, LocalDate from, LocalDate to, int page, int size) {
		return client.get(new QueryString().add("storeId", storeId).add("provider", provider).add("status", status)
				.add("issuesOnly", issuesOnly ? "true" : null).add("from", from).add("to", to).add("page", page)
				.add("size", size).appendTo(ApiPaths.PAYMENT_TRANSACTIONS),
				new TypeReference<PageResponse<PaymentTransactionDto>>() {
				});
	}

	public PaymentTransactionDetailDto paymentTransaction(String attemptId) {
		return client.get(ApiPaths.PAYMENT_TRANSACTIONS + "/" + encode(attemptId), PaymentTransactionDetailDto.class);
	}

	public PaymentTransactionDetailDto resolvePayment(String attemptId, String note) {
		return client.post(ApiPaths.PAYMENT_TRANSACTIONS + "/" + encode(attemptId) + ApiPaths.RESOLVE,
				new ResolvePaymentRequest(note), PaymentTransactionDetailDto.class);
	}

	public PaymentTransactionDetailDto recheckPayment(String attemptId) {
		return client.post(ApiPaths.PAYMENT_TRANSACTIONS + "/" + encode(attemptId) + ApiPaths.RECHECK, Map.of(),
				PaymentTransactionDetailDto.class);
	}

	public PaymentTransactionDetailDto refundPaymentViaGateway(String attemptId, String reason) {
		return client.post(ApiPaths.PAYMENT_TRANSACTIONS + "/" + encode(attemptId) + ApiPaths.GATEWAY_REFUND,
				new GatewayRefundRequest(reason), PaymentTransactionDetailDto.class);
	}

	// ---------------------------------------------------------------- Cửa hàng, tồn kho

	public List<StoreDto> stores() {
		return client.get(ApiPaths.STORES, new TypeReference<List<StoreDto>>() {
		});
	}

	/** Tồn của một sản phẩm ở từng cửa hàng. */
	public List<ProductStockDto> productStock(String productId) {
		return client.get(ApiPaths.PRODUCTS + "/" + encode(productId) + ApiPaths.STOCK,
				new TypeReference<List<ProductStockDto>>() {
				});
	}

	/** @param storeId {@code null}: cửa hàng của người đăng nhập (nhân viên bán hàng luôn là cửa hàng mình) */
	public PageResponse<StockLevelDto> stockLevels(String storeId, String search, ProductKind kind, boolean lowOnly,
			int page, int size) {
		return client.get(new QueryString().add("storeId", storeId).add("q", search).add("kind", kind)
				.add("lowOnly", lowOnly ? "true" : null).add("page", page).add("size", size)
				.appendTo(ApiPaths.STOCK_LEVELS), new TypeReference<PageResponse<StockLevelDto>>() {
				});
	}

	public List<StockLevelDto> allStockLevels(String storeId, String search, ProductKind kind, boolean lowOnly) {
		return collectPages(page -> stockLevels(storeId, search, kind, lowOnly, page, MAX_PAGE_SIZE));
	}

	/** Đặt tồn tối thiểu tại cửa hàng của người đăng nhập (cửa hàng trưởng). */
	public StockLevelDto setMinQuantity(String productId, int minQuantity) {
		return client.put(ApiPaths.STOCK_LEVELS + "/" + encode(productId) + ApiPaths.MIN_QUANTITY,
				new MinQuantityRequest(minQuantity), StockLevelDto.class);
	}

	/** Thẻ kho, mới nhất trước. */
	public PageResponse<StockMovementDto> stockMovements(StockMovementQuery query, int page, int size) {
		return client.get(query.appendTo(ApiPaths.STOCK_MOVEMENTS, page, size),
				new TypeReference<PageResponse<StockMovementDto>>() {
				});
	}

	public List<StockMovementDto> allStockMovements(StockMovementQuery query) {
		return collectPages(page -> stockMovements(query, page, MAX_PAGE_SIZE));
	}

	/** Báo cáo nhập - xuất - tồn của một cửa hàng trong khoảng ngày. */
	public List<StockSummaryDto> stockSummary(String storeId, StockBucket bucket, LocalDate from, LocalDate to) {
		return client.get(new QueryString().add("storeId", storeId).add("bucket", bucket).add("from", from)
				.add("to", to).appendTo(ApiPaths.STOCK_SUMMARY), new TypeReference<List<StockSummaryDto>>() {
				});
	}

	// ---------------------------------------------------------------- Đơn đặt hàng nhà cung cấp

	public PageResponse<PurchaseOrderDto> purchaseOrders(DocumentQuery query, int page, int size) {
		return client.get(query.appendTo(ApiPaths.PURCHASE_ORDERS, page, size),
				new TypeReference<PageResponse<PurchaseOrderDto>>() {
				});
	}

	public List<PurchaseOrderDto> allPurchaseOrders(DocumentQuery query) {
		return collectPages(page -> purchaseOrders(query, page, MAX_PAGE_SIZE));
	}

	/** Đơn đầy đủ: các dòng hàng và các lần nhận hàng. */
	public PurchaseOrderDto purchaseOrder(String purchaseOrderId) {
		return client.get(ApiPaths.PURCHASE_ORDERS + "/" + encode(purchaseOrderId), PurchaseOrderDto.class);
	}

	public PurchaseOrderDto createPurchaseOrder(PurchaseOrderRequest request) {
		return client.post(ApiPaths.PURCHASE_ORDERS, request, PurchaseOrderDto.class);
	}

	public PurchaseOrderDto updatePurchaseOrder(String purchaseOrderId, PurchaseOrderRequest request) {
		return client.put(ApiPaths.PURCHASE_ORDERS + "/" + encode(purchaseOrderId), request, PurchaseOrderDto.class);
	}

	public PurchaseOrderDto placePurchaseOrder(String purchaseOrderId) {
		return client.post(ApiPaths.PURCHASE_ORDERS + "/" + encode(purchaseOrderId) + ApiPaths.PLACE, Map.of(),
				PurchaseOrderDto.class);
	}

	public PurchaseOrderDto cancelPurchaseOrder(String purchaseOrderId, String reason) {
		return client.post(ApiPaths.PURCHASE_ORDERS + "/" + encode(purchaseOrderId) + ApiPaths.CANCEL,
				new ReasonRequest(reason), PurchaseOrderDto.class);
	}

	public PurchaseOrderDto closePurchaseOrder(String purchaseOrderId, String reason) {
		return client.post(ApiPaths.PURCHASE_ORDERS + "/" + encode(purchaseOrderId) + ApiPaths.CLOSE,
				new ReasonRequest(reason), PurchaseOrderDto.class);
	}

	/** Sản phẩm có tồn + đang đặt không vượt tồn tối thiểu tại cửa hàng (cửa hàng trưởng). */
	public List<ReorderSuggestionDto> reorderSuggestions() {
		return client.get(ApiPaths.PURCHASE_ORDER_SUGGESTIONS, new TypeReference<List<ReorderSuggestionDto>>() {
		});
	}

	// ---------------------------------------------------------------- Phiếu nhập, trả hàng nhà cung cấp

	public PageResponse<GoodsReceiptDto> goodsReceipts(DocumentQuery query, int page, int size) {
		return client.get(query.appendTo(ApiPaths.GOODS_RECEIPTS, page, size),
				new TypeReference<PageResponse<GoodsReceiptDto>>() {
				});
	}

	public List<GoodsReceiptDto> allGoodsReceipts(DocumentQuery query) {
		return collectPages(page -> goodsReceipts(query, page, MAX_PAGE_SIZE));
	}

	public GoodsReceiptDto goodsReceipt(String receiptId) {
		return client.get(ApiPaths.GOODS_RECEIPTS + "/" + encode(receiptId), GoodsReceiptDto.class);
	}

	public GoodsReceiptDto receiveGoods(GoodsReceiptRequest request) {
		return client.post(ApiPaths.GOODS_RECEIPTS, request, GoodsReceiptDto.class);
	}

	public PageResponse<SupplierReturnDto> supplierReturns(DocumentQuery query, int page, int size) {
		return client.get(query.appendTo(ApiPaths.SUPPLIER_RETURNS, page, size),
				new TypeReference<PageResponse<SupplierReturnDto>>() {
				});
	}

	public SupplierReturnDto supplierReturn(String supplierReturnId) {
		return client.get(ApiPaths.SUPPLIER_RETURNS + "/" + encode(supplierReturnId), SupplierReturnDto.class);
	}

	public SupplierReturnDto createSupplierReturn(SupplierReturnRequest request) {
		return client.post(ApiPaths.SUPPLIER_RETURNS, request, SupplierReturnDto.class);
	}

	// ---------------------------------------------------------------- Chuyển kho, kiểm kê, xuất huỷ

	public PageResponse<TransferDto> transfers(DocumentQuery query, int page, int size) {
		return client.get(query.appendTo(ApiPaths.TRANSFERS, page, size),
				new TypeReference<PageResponse<TransferDto>>() {
				});
	}

	public TransferDto transfer(String transferId) {
		return client.get(ApiPaths.TRANSFERS + "/" + encode(transferId), TransferDto.class);
	}

	public TransferDto createTransfer(TransferRequest request) {
		return client.post(ApiPaths.TRANSFERS, request, TransferDto.class);
	}

	public TransferDto receiveTransfer(String transferId, ReceiveTransferRequest request) {
		return client.post(ApiPaths.TRANSFERS + "/" + encode(transferId) + ApiPaths.RECEIVE, request,
				TransferDto.class);
	}

	public TransferDto cancelTransfer(String transferId, String reason) {
		return client.post(ApiPaths.TRANSFERS + "/" + encode(transferId) + ApiPaths.CANCEL, new ReasonRequest(reason),
				TransferDto.class);
	}

	public PageResponse<StocktakeDto> stocktakes(DocumentQuery query, int page, int size) {
		return client.get(query.appendTo(ApiPaths.STOCKTAKES, page, size),
				new TypeReference<PageResponse<StocktakeDto>>() {
				});
	}

	public StocktakeDto stocktake(String stocktakeId) {
		return client.get(ApiPaths.STOCKTAKES + "/" + encode(stocktakeId), StocktakeDto.class);
	}

	public StocktakeDto openStocktake(StocktakeRequest request) {
		return client.post(ApiPaths.STOCKTAKES, request, StocktakeDto.class);
	}

	public StocktakeDto countStocktake(String stocktakeId, CountRequest request) {
		return client.put(ApiPaths.STOCKTAKES + "/" + encode(stocktakeId) + ApiPaths.COUNTS, request,
				StocktakeDto.class);
	}

	public StocktakeDto balanceStocktake(String stocktakeId) {
		return client.post(ApiPaths.STOCKTAKES + "/" + encode(stocktakeId) + ApiPaths.BALANCE, Map.of(),
				StocktakeDto.class);
	}

	public StocktakeDto cancelStocktake(String stocktakeId) {
		return client.post(ApiPaths.STOCKTAKES + "/" + encode(stocktakeId) + ApiPaths.CANCEL, Map.of(),
				StocktakeDto.class);
	}

	public PageResponse<WriteOffDto> writeOffs(DocumentQuery query, int page, int size) {
		return client.get(query.appendTo(ApiPaths.WRITE_OFFS, page, size),
				new TypeReference<PageResponse<WriteOffDto>>() {
				});
	}

	public WriteOffDto writeOff(String writeOffId) {
		return client.get(ApiPaths.WRITE_OFFS + "/" + encode(writeOffId), WriteOffDto.class);
	}

	public WriteOffDto createWriteOff(WriteOffRequest request) {
		return client.post(ApiPaths.WRITE_OFFS, request, WriteOffDto.class);
	}

	// ---------------------------------------------------------------- Công nợ nhà cung cấp

	/** @param outstandingOnly chỉ nhà cung cấp còn nợ */
	public List<SupplierBalanceDto> payables(String search, boolean outstandingOnly) {
		return client.get(new QueryString().add("q", search).add("outstandingOnly", outstandingOnly ? "true" : null)
				.appendTo(ApiPaths.PAYABLES), new TypeReference<List<SupplierBalanceDto>>() {
				});
	}

	public SupplierBalanceDto payable(String supplierId) {
		return client.get(ApiPaths.PAYABLES + "/" + encode(supplierId), SupplierBalanceDto.class);
	}

	/** Sổ chi tiết công nợ, mới nhất trước. */
	public PageResponse<SupplierTransactionDto> payableTransactions(String supplierId, int page, int size) {
		return client.get(new QueryString().add("page", page).add("size", size)
				.appendTo(ApiPaths.PAYABLES + "/" + encode(supplierId) + ApiPaths.TRANSACTIONS),
				new TypeReference<PageResponse<SupplierTransactionDto>>() {
				});
	}

	/** Ghi nhận trả tiền nhà cung cấp (kế toán). */
	public SupplierTransactionDto paySupplier(String supplierId, SupplierPaymentRequest request) {
		return client.post(ApiPaths.PAYABLES + "/" + encode(supplierId) + ApiPaths.PAYMENTS, request,
				SupplierTransactionDto.class);
	}

	// ---------------------------------------------------------------- Nhân viên, vai trò, phân quyền

	/** @param active {@code null}: cả đang làm và đã nghỉ */
	public PageResponse<EmployeeSummaryDto> employees(String search, String storeId, Boolean active, int page,
			int size) {
		return client.get(new QueryString().add("q", search).add("storeId", storeId).add("active", active)
				.add("page", page).add("size", size).appendTo(ApiPaths.EMPLOYEES),
				new TypeReference<PageResponse<EmployeeSummaryDto>>() {
				});
	}

	public EmployeeDetailDto employee(String employeeId) {
		return client.get(ApiPaths.EMPLOYEES + "/" + encode(employeeId), EmployeeDetailDto.class);
	}

	public EmployeeCreatedDto createEmployee(EmployeeRequest request) {
		return client.post(ApiPaths.EMPLOYEES, request, EmployeeCreatedDto.class);
	}

	public EmployeeDetailDto updateEmployee(String employeeId, EmployeeRequest request) {
		return client.put(ApiPaths.EMPLOYEES + "/" + encode(employeeId), request, EmployeeDetailDto.class);
	}

	public PasswordResetDto resetPassword(String employeeId) {
		return client.post(ApiPaths.EMPLOYEES + "/" + encode(employeeId) + ApiPaths.RESET_PASSWORD, Map.of(),
				PasswordResetDto.class);
	}

	public EmployeeAccessDto employeeAccess(String employeeId) {
		return client.get(ApiPaths.EMPLOYEES + "/" + encode(employeeId) + ApiPaths.ACCESS, EmployeeAccessDto.class);
	}

	public EmployeeAccessDto updateEmployeeAccess(String employeeId, AccessRequest request) {
		return client.put(ApiPaths.EMPLOYEES + "/" + encode(employeeId) + ApiPaths.ACCESS, request,
				EmployeeAccessDto.class);
	}

	public List<RoleDto> roles() {
		return client.get(ApiPaths.ROLES, new TypeReference<List<RoleDto>>() {
		});
	}

	public RoleDto createRole(RoleRequest request) {
		return client.post(ApiPaths.ROLES, request, RoleDto.class);
	}

	public RoleDto updateRole(String roleId, RoleRequest request) {
		return client.put(ApiPaths.ROLES + "/" + encode(roleId), request, RoleDto.class);
	}

	public void deleteRole(String roleId) {
		client.delete(ApiPaths.ROLES + "/" + encode(roleId), Void.class);
	}

	/** Nhật ký phân quyền, mới nhất trước; {@code employeeId} lọc theo người thực hiện hoặc người bị thay đổi. */
	public PageResponse<AccessAuditDto> accessAudit(String employeeId, String roleId, AccessAuditAction action,
			LocalDate from, LocalDate to, int page, int size) {
		return client.get(new QueryString().add("employeeId", employeeId).add("roleId", roleId).add("action", action)
				.add("from", from).add("to", to).add("page", page).add("size", size).appendTo(ApiPaths.ACCESS_AUDIT),
				new TypeReference<PageResponse<AccessAuditDto>>() {
				});
	}

	// ---------------------------------------------------------------- khuyến mãi

	public PageResponse<PromotionSummaryDto> promotions(String search, PromotionKind kind, PromotionStatus status,
			String storeId, int page, int size) {
		return client.get(new QueryString().add("q", search).add("kind", kind).add("status", status)
				.add("storeId", storeId).add("page", page).add("size", size).appendTo(ApiPaths.PROMOTIONS),
				new TypeReference<PageResponse<PromotionSummaryDto>>() {
				});
	}

	public PromotionDetailDto promotion(String promotionId) {
		return client.get(ApiPaths.PROMOTIONS + "/" + encode(promotionId), PromotionDetailDto.class);
	}

	public PromotionDetailDto createPromotion(PromotionRequest request) {
		return client.post(ApiPaths.PROMOTIONS, request, PromotionDetailDto.class);
	}

	public PromotionDetailDto updatePromotion(String promotionId, PromotionRequest request) {
		return client.put(ApiPaths.PROMOTIONS + "/" + encode(promotionId), request, PromotionDetailDto.class);
	}

	public PromotionDetailDto activatePromotion(String promotionId) {
		return client.post(ApiPaths.PROMOTIONS + "/" + encode(promotionId) + ApiPaths.ACTIVATE, Map.of(),
				PromotionDetailDto.class);
	}

	public PromotionDetailDto stopPromotion(String promotionId, String reason) {
		return client.post(ApiPaths.PROMOTIONS + "/" + encode(promotionId) + ApiPaths.STOP, new ReasonRequest(reason),
				PromotionDetailDto.class);
	}

	public void deletePromotion(String promotionId) {
		client.delete(ApiPaths.PROMOTIONS + "/" + encode(promotionId), Void.class);
	}

	// ---------------------------------------------------------------- quầy, ca thu ngân, kết toán ngày

	/** Quầy của một cửa hàng kèm ca đang mở; {@code storeId = null}: cửa hàng gốc. */
	public List<RegisterDto> registers(String storeId) {
		return client.get(new QueryString().add("storeId", storeId).appendTo(ApiPaths.REGISTERS),
				new TypeReference<List<RegisterDto>>() {
				});
	}

	public RegisterDto createRegister(RegisterRequest request) {
		return client.post(ApiPaths.REGISTERS, request, RegisterDto.class);
	}

	public RegisterDto updateRegister(String registerId, RegisterRequest request) {
		return client.put(ApiPaths.REGISTERS + "/" + encode(registerId), request, RegisterDto.class);
	}

	public CashSettingsDto cashSettings(String storeId) {
		return client.get(ApiPaths.CASH_SETTINGS + "/" + encode(storeId), CashSettingsDto.class);
	}

	public CashSettingsDto updateCashSettings(String storeId, CashSettingsRequest request) {
		return client.put(ApiPaths.CASH_SETTINGS + "/" + encode(storeId), request, CashSettingsDto.class);
	}

	public CashSessionDto openCashSession(OpenCashSessionRequest request) {
		return client.post(ApiPaths.CASH_SESSIONS, request, CashSessionDto.class);
	}

	/** @param pendingReview {@code true}: chỉ ca có chênh lệch đang chờ quản lý xác nhận */
	public PageResponse<CashSessionSummaryDto> cashSessions(String storeId, String registerId,
			CashSessionStatus status, boolean pendingReview, LocalDate from, LocalDate to, int page, int size) {
		return client.get(new QueryString().add("storeId", storeId).add("registerId", registerId)
				.add("status", status).add("pendingReview", pendingReview ? Boolean.TRUE : null).add("from", from)
				.add("to", to).add("page", page).add("size", size).appendTo(ApiPaths.CASH_SESSIONS),
				new TypeReference<PageResponse<CashSessionSummaryDto>>() {
				});
	}

	public CashSessionDto cashSession(String sessionId) {
		return client.get(ApiPaths.CASH_SESSIONS + "/" + encode(sessionId), CashSessionDto.class);
	}

	public CashDropDto cashDrop(String sessionId, CashDropRequest request) {
		return client.post(ApiPaths.CASH_SESSIONS + "/" + encode(sessionId) + ApiPaths.DROPS, request,
				CashDropDto.class);
	}

	public CashSessionDto closeCashSession(String sessionId, CloseCashSessionRequest request) {
		return client.post(ApiPaths.CASH_SESSIONS + "/" + encode(sessionId) + ApiPaths.CLOSE, request,
				CashSessionDto.class);
	}

	public CashSessionDto explainCashSession(String sessionId, String explanation) {
		return client.put(ApiPaths.CASH_SESSIONS + "/" + encode(sessionId) + ApiPaths.EXPLANATION,
				new NoteRequest(explanation), CashSessionDto.class);
	}

	public CashSessionDto reviewCashSession(String sessionId, String note) {
		return client.post(ApiPaths.CASH_SESSIONS + "/" + encode(sessionId) + ApiPaths.REVIEW, new NoteRequest(note),
				CashSessionDto.class);
	}

	public DayClosePreviewDto dayClosePreview(String storeId, LocalDate date) {
		return client.get(new QueryString().add("storeId", storeId).add("date", date)
				.appendTo(ApiPaths.DAY_CLOSES + ApiPaths.PREVIEW), DayClosePreviewDto.class);
	}

	public DayCloseDto createDayClose(DayCloseRequest request) {
		return client.post(ApiPaths.DAY_CLOSES, request, DayCloseDto.class);
	}

	public PageResponse<DayCloseDto> dayCloses(String storeId, LocalDate from, LocalDate to, int page, int size) {
		return client.get(new QueryString().add("storeId", storeId).add("from", from).add("to", to)
				.add("page", page).add("size", size).appendTo(ApiPaths.DAY_CLOSES),
				new TypeReference<PageResponse<DayCloseDto>>() {
				});
	}

	public DayCloseDto dayClose(String dayCloseId) {
		return client.get(ApiPaths.DAY_CLOSES + "/" + encode(dayCloseId), DayCloseDto.class);
	}

	public PageResponse<LegacyCashCountDto> legacyCashCounts(LocalDate from, LocalDate to, int page, int size) {
		return client.get(new QueryString().add("from", from).add("to", to).add("page", page).add("size", size)
				.appendTo(ApiPaths.LEGACY_CASH_COUNTS), new TypeReference<PageResponse<LegacyCashCountDto>>() {
				});
	}

	public LegacyCashCountDto legacyCashCount(String sheetId) {
		return client.get(ApiPaths.LEGACY_CASH_COUNTS + "/" + encode(sheetId), LegacyCashCountDto.class);
	}

	public PageResponse<LegacyAccountingDto> legacyAccountingVouchers(LocalDate from, LocalDate to, int page,
			int size) {
		return client.get(new QueryString().add("from", from).add("to", to).add("page", page).add("size", size)
				.appendTo(ApiPaths.LEGACY_ACCOUNTING_VOUCHERS), new TypeReference<PageResponse<LegacyAccountingDto>>() {
				});
	}

	public LegacyAccountingDto legacyAccountingVoucher(String voucherId) {
		return client.get(ApiPaths.LEGACY_ACCOUNTING_VOUCHERS + "/" + encode(voucherId), LegacyAccountingDto.class);
	}

	// ---------------------------------------------------------------- phiên đăng nhập

	public PageResponse<LoginSessionDto> loginSessions(String storeId, String employeeId, LocalDate from,
			LocalDate to, boolean openOnly, int page, int size) {
		return client.get(new QueryString().add("storeId", storeId).add("employeeId", employeeId).add("from", from)
				.add("to", to).add("openOnly", openOnly ? Boolean.TRUE : null).add("page", page).add("size", size)
				.appendTo(ApiPaths.LOGIN_SESSIONS), new TypeReference<PageResponse<LoginSessionDto>>() {
				});
	}

	public LoginSessionDto endLoginSession(String sessionId) {
		return client.post(ApiPaths.LOGIN_SESSIONS + "/" + encode(sessionId) + ApiPaths.END, Map.of(),
				LoginSessionDto.class);
	}

	// ---------------------------------------------------------------- thống kê
	// storeId = null: mọi cửa hàng người đăng nhập được xem thống kê. Kỳ tối đa 366 ngày.

	public SalesReportDto salesReport(String storeId, LocalDate from, LocalDate to, ReportCompare compare,
			ReportGrouping grouping) {
		return client.get(new QueryString().add("storeId", storeId).add("from", from).add("to", to)
				.add("compare", compare).add("grouping", grouping).appendTo(ApiPaths.REPORTS_SALES),
				SalesReportDto.class);
	}

	/** Hoá đơn, đơn đổi trả đã duyệt tạo nên số liệu của khoảng ngày (mới nhất trước, có giới hạn số dòng). */
	public ReportDocumentsDto reportDocuments(String storeId, LocalDate from, LocalDate to) {
		return client.get(new QueryString().add("storeId", storeId).add("from", from).add("to", to)
				.appendTo(ApiPaths.REPORTS_DOCUMENTS), ReportDocumentsDto.class);
	}

	public ProductReportDto productReport(String storeId, LocalDate from, LocalDate to) {
		return client.get(new QueryString().add("storeId", storeId).add("from", from).add("to", to)
				.appendTo(ApiPaths.REPORTS_PRODUCTS), ProductReportDto.class);
	}

	/** @param days số ngày không bán ({@code null}: mặc định của server, 90) */
	public SlowMoversDto slowMovers(String storeId, Integer days) {
		return client.get(new QueryString().add("storeId", storeId).add("days", days)
				.appendTo(ApiPaths.REPORTS_SLOW_MOVERS), SlowMoversDto.class);
	}

	public PromotionReportDto promotionReport(String storeId, LocalDate from, LocalDate to) {
		return client.get(new QueryString().add("storeId", storeId).add("from", from).add("to", to)
				.appendTo(ApiPaths.REPORTS_PROMOTIONS), PromotionReportDto.class);
	}

	public CustomerReportDto customerReport(String storeId, LocalDate from, LocalDate to, ReportCompare compare) {
		return client.get(new QueryString().add("storeId", storeId).add("from", from).add("to", to)
				.add("compare", compare).appendTo(ApiPaths.REPORTS_CUSTOMERS), CustomerReportDto.class);
	}

	public EmployeeReportDto employeeReport(String storeId, LocalDate from, LocalDate to) {
		return client.get(new QueryString().add("storeId", storeId).add("from", from).add("to", to)
				.appendTo(ApiPaths.REPORTS_EMPLOYEES), EmployeeReportDto.class);
	}

	// ---------------------------------------------------------------- voucher (mã giảm giá dùng một lần)

	public PageResponse<VoucherBatchSummaryDto> voucherBatches(String search, VoucherBatchStatus status,
			String storeId, int page, int size) {
		return client.get(new QueryString().add("q", search).add("status", status).add("storeId", storeId)
				.add("page", page).add("size", size).appendTo(ApiPaths.VOUCHER_BATCHES),
				new TypeReference<PageResponse<VoucherBatchSummaryDto>>() {
				});
	}

	public VoucherBatchDetailDto voucherBatch(String batchId) {
		return client.get(voucherBatchPath(batchId), VoucherBatchDetailDto.class);
	}

	public VoucherBatchDetailDto createVoucherBatch(VoucherBatchRequest request) {
		return client.post(ApiPaths.VOUCHER_BATCHES, request, VoucherBatchDetailDto.class);
	}

	public VoucherBatchDetailDto updateVoucherBatch(String batchId, VoucherBatchRequest request) {
		return client.put(voucherBatchPath(batchId), request, VoucherBatchDetailDto.class);
	}

	/** Cảnh báo của điều kiện đang soạn (chưa lưu, server không kiểm tra dữ liệu). */
	public List<VoucherWarningDto> voucherBatchWarnings(VoucherBatchRequest request) {
		return client.post(ApiPaths.VOUCHER_BATCHES_WARNINGS, request, new TypeReference<List<VoucherWarningDto>>() {
		});
	}

	/** Xoá đợt nháp (cùng các mã chưa phát hành của đợt). */
	public void deleteVoucherBatch(String batchId) {
		client.delete(voucherBatchPath(batchId), Void.class);
	}

	public VoucherBatchDetailDto activateVoucherBatch(String batchId) {
		return client.post(voucherBatchPath(batchId) + ApiPaths.ACTIVATE, Map.of(), VoucherBatchDetailDto.class);
	}

	public VoucherBatchDetailDto stopVoucherBatch(String batchId, String reason) {
		return client.post(voucherBatchPath(batchId) + ApiPaths.STOP, new ReasonRequest(reason),
				VoucherBatchDetailDto.class);
	}

	/** Lịch sử thao tác của đợt, mới nhất trước. */
	public PageResponse<VoucherEventDto> voucherBatchEvents(String batchId, int page, int size) {
		return client.get(new QueryString().add("page", page).add("size", size)
				.appendTo(voucherBatchPath(batchId) + ApiPaths.EVENTS), new TypeReference<PageResponse<VoucherEventDto>>() {
				});
	}

	/** Mã của đợt; {@code search}: một phần của mã. Mã bị che nếu không có quyền xem toàn bộ mã. */
	public PageResponse<VoucherCodeDto> voucherCodes(String batchId, VoucherCodeStatus status, String search,
			int page, int size) {
		return client.get(new QueryString().add("status", status).add("q", search).add("page", page)
				.add("size", size).appendTo(voucherBatchPath(batchId) + ApiPaths.CODES),
				new TypeReference<PageResponse<VoucherCodeDto>>() {
				});
	}

	public VoucherCodesResult generateVoucherCodes(String batchId, int quantity) {
		return client.post(voucherBatchPath(batchId) + ApiPaths.CODES + ApiPaths.GENERATE,
				new GenerateCodesRequest(quantity), VoucherCodesResult.class);
	}

	/** Nhập mã của đối tác: cả danh sách hoặc không mã nào (lỗi theo vị trí trong {@code errors}). */
	public VoucherCodesResult importVoucherCodes(String batchId, List<String> codes) {
		return client.post(voucherBatchPath(batchId) + ApiPaths.CODES + ApiPaths.IMPORT, new ImportCodesRequest(codes),
				VoucherCodesResult.class);
	}

	public VoucherCodesResult issueVoucherCodes(String batchId, IssueCodesRequest request) {
		return client.post(voucherBatchPath(batchId) + ApiPaths.CODES + ApiPaths.ISSUE, request,
				VoucherCodesResult.class);
	}

	public VoucherCodesResult cancelVoucherCodes(String batchId, CancelCodesRequest request) {
		return client.post(voucherBatchPath(batchId) + ApiPaths.CODES + ApiPaths.CANCEL, request,
				VoucherCodesResult.class);
	}

	/** Toàn bộ mã (không che) để xuất Excel, in phiếu. Mỗi lần gọi được ghi vào nhật ký của đợt. */
	public VoucherExportDto exportVoucherCodes(String batchId) {
		return client.get(voucherBatchPath(batchId) + ApiPaths.CODES + ApiPaths.EXPORT, VoucherExportDto.class);
	}

	/** Tra một mã (gõ dạng nào cũng được, server chuẩn hoá). */
	public VoucherLookupDto lookupVoucherCode(String code) {
		return client.get(ApiPaths.VOUCHER_CODES + "/" + encode(code.strip()), VoucherLookupDto.class);
	}

	public VoucherUnlockResult unlockVoucherEntry(String employeeId) {
		return client.post(ApiPaths.VOUCHER_CODES_UNLOCK, new UnlockVoucherEntryRequest(employeeId),
				VoucherUnlockResult.class);
	}

	/** Nhân viên có lần nhập sai mã voucher đang được đếm; {@code storeId = null}: mọi cửa hàng được xem. */
	public List<VoucherEntryLockDto> voucherEntryLocks(String storeId) {
		return client.get(new QueryString().add("storeId", storeId).appendTo(ApiPaths.VOUCHER_ENTRY_LOCKS),
				new TypeReference<List<VoucherEntryLockDto>>() {
				});
	}

	public VoucherReportDto voucherReport(String storeId, LocalDate from, LocalDate to) {
		return client.get(new QueryString().add("storeId", storeId).add("from", from).add("to", to)
				.appendTo(ApiPaths.REPORTS_VOUCHERS), VoucherReportDto.class);
	}

	// ---------------------------------------------------------------- quản trị hệ thống

	/** Danh sách cửa hàng kèm trạng thái, số quầy, ca đang mở (quyền {@code STORE_MANAGE}). */
	public List<StoreAdminDto> adminStores() {
		return client.get(ApiPaths.ADMIN_STORES, new TypeReference<List<StoreAdminDto>>() {
		});
	}

	public StoreAdminDto adminStore(String storeId) {
		return client.get(adminStorePath(storeId), StoreAdminDto.class);
	}

	/** Thêm cửa hàng; mã để trống thì server tự cấp mã STxxx kế tiếp. */
	public StoreAdminDto createStore(StoreRequest request) {
		return client.post(ApiPaths.ADMIN_STORES, request, StoreAdminDto.class);
	}

	public StoreAdminDto updateStore(String storeId, StoreRequest request) {
		return client.put(adminStorePath(storeId), request, StoreAdminDto.class);
	}

	/** Ngừng hoạt động hoặc cho hoạt động lại; server từ chối ngừng khi còn việc dở (STORE_DEACTIVATION_BLOCKED). */
	public StoreAdminDto setStoreActive(String storeId, boolean active, String reason) {
		return client.put(adminStorePath(storeId) + ApiPaths.STATUS, new StoreStatusRequest(active, reason),
				StoreAdminDto.class);
	}

	/** Xem trước khi ngừng hoạt động: việc đang dở chặn lại, số nhân viên ảnh hưởng. */
	public StoreDeactivationDto storeDeactivation(String storeId) {
		return client.get(adminStorePath(storeId) + ApiPaths.DEACTIVATION, StoreDeactivationDto.class);
	}

	public List<StoreAuditDto> storeHistory(String storeId) {
		return client.get(adminStorePath(storeId) + ApiPaths.HISTORY, new TypeReference<List<StoreAuditDto>>() {
		});
	}

	public List<SystemSettingDto> systemSettings() {
		return client.get(ApiPaths.ADMIN_SETTINGS, new TypeReference<List<SystemSettingDto>>() {
		});
	}

	/** Lưu các giá trị đã đổi; trả về toàn bộ cài đặt sau khi lưu. */
	public List<SystemSettingDto> updateSystemSettings(SystemSettingsRequest request) {
		return client.put(ApiPaths.ADMIN_SETTINGS, request, new TypeReference<List<SystemSettingDto>>() {
		});
	}

	/** Lịch sử thay đổi cài đặt và thông tin doanh nghiệp, mới nhất trước. */
	public PageResponse<SystemSettingAuditDto> settingsHistory(int page, int size) {
		return client.get(new QueryString().add("page", page).add("size", size)
				.appendTo(ApiPaths.ADMIN_SETTINGS + ApiPaths.HISTORY),
				new TypeReference<PageResponse<SystemSettingAuditDto>>() {
				});
	}

	/** Thông tin doanh nghiệp in trên hoá đơn, phiếu (ai đăng nhập cũng đọc được). */
	public CompanyInfoDto company() {
		return client.get(ApiPaths.COMPANY, CompanyInfoDto.class);
	}

	public CompanyInfoDto updateCompany(CompanyInfoRequest request) {
		return client.put(ApiPaths.COMPANY, request, CompanyInfoDto.class);
	}

	/** Giới hạn ảnh sản phẩm hiện hành (số ảnh, dung lượng mỗi ảnh). */
	public CatalogLimitsDto catalogLimits() {
		return client.get(ApiPaths.CATALOG_LIMITS, CatalogLimitsDto.class);
	}

	// ---------------------------------------------------------------- phiên bản máy quầy

	/** Gói phát hành lớn (cả trăm MB qua mạng cửa hàng): chờ lâu hơn bình thường. */
	public static final Duration RELEASE_UPLOAD_TIMEOUT = Duration.ofMinutes(15);

	/** Bản mới nhất, phiên bản tối thiểu của một nền tảng (endpoint công khai, không gửi token). */
	public ClientUpdateInfoDto clientUpdateInfo(String platform) {
		return client.getPublic(ApiPaths.CLIENT_UPDATES + "/" + encode(platform), ClientUpdateInfoDto.class);
	}

	/** Mọi bản phát hành ({@code platform = null}: mọi nền tảng), mới nhất trước trong từng nền tảng. */
	public List<ClientReleaseDto> clientReleases(String platform) {
		return client.get(new QueryString().add("platform", platform).appendTo(ApiPaths.ADMIN_CLIENT_RELEASES),
				new TypeReference<List<ClientReleaseDto>>() {
				});
	}

	public ClientReleaseDetailDto clientRelease(long releaseId) {
		return client.get(clientReleasePath(releaseId), ClientReleaseDetailDto.class);
	}

	/** Tải gói phát hành (zip do lệnh {@code release-bundle} tạo) lên; máy chủ lưu thành bản nháp. */
	public ClientReleaseDetailDto uploadClientRelease(Path bundle) {
		return client.postMultipart(ApiPaths.ADMIN_CLIENT_RELEASES, "file", bundle, bundle.getFileName().toString(),
				"application/zip", ClientReleaseDetailDto.class, RELEASE_UPLOAD_TIMEOUT);
	}

	public ClientReleaseDetailDto publishClientRelease(long releaseId) {
		// Máy chủ đọc lại mọi file để kiểm tra SHA-256 trước khi phát hành.
		return client.post(clientReleasePath(releaseId) + ApiPaths.PUBLISH, null, ClientReleaseDetailDto.class,
				Duration.ofMinutes(5));
	}

	public ClientReleaseDetailDto withdrawClientRelease(long releaseId, String reason) {
		return client.post(clientReleasePath(releaseId) + ApiPaths.WITHDRAW, new WithdrawReleaseRequest(reason),
				ClientReleaseDetailDto.class);
	}

	/** Xoá bản nháp chưa từng phát hành. */
	public void deleteClientRelease(long releaseId) {
		client.delete(clientReleasePath(releaseId), Void.class);
	}

	/** Khoá công khai máy chủ dùng, phiên bản tối thiểu và bản mới nhất của từng nền tảng. */
	public ClientReleaseOverviewDto clientReleaseOverview() {
		return client.get(ApiPaths.CLIENT_RELEASE_POLICY, ClientReleaseOverviewDto.class);
	}

	/** Đặt phiên bản tối thiểu được đăng nhập ({@code null}: bỏ giới hạn). */
	public ClientPlatformPolicyDto setClientMinimumVersion(String platform, String minimumVersion) {
		return client.put(ApiPaths.CLIENT_RELEASE_MINIMUM + "/" + encode(platform),
				new MinimumVersionRequest(minimumVersion), ClientPlatformPolicyDto.class);
	}

	/** Số máy đang đăng nhập theo ứng dụng, nền tảng, phiên bản. */
	public List<ClientUsageDto> clientUsage() {
		return client.get(ApiPaths.CLIENT_RELEASE_USAGE, new TypeReference<List<ClientUsageDto>>() {
		});
	}

	public PageResponse<ClientReleaseAuditDto> clientReleaseHistory(int page, int size) {
		return client.get(new QueryString().add("page", page).add("size", size)
				.appendTo(ApiPaths.CLIENT_RELEASE_HISTORY), new TypeReference<PageResponse<ClientReleaseAuditDto>>() {
				});
	}

	private static String clientReleasePath(long releaseId) {
		return ApiPaths.ADMIN_CLIENT_RELEASES + "/" + releaseId;
	}

	private static String adminStorePath(String storeId) {
		return ApiPaths.ADMIN_STORES + "/" + encode(storeId);
	}

	private static String voucherBatchPath(String batchId) {
		return ApiPaths.VOUCHER_BATCHES + "/" + encode(batchId);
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
