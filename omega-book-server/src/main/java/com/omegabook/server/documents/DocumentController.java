package com.omegabook.server.documents;

import static com.omegabook.common.enums.Permission.BILL_VIEW;
import static com.omegabook.common.enums.Permission.CASH_VIEW;
import static com.omegabook.common.enums.Permission.PETTY_CASH_CREATE;
import static com.omegabook.common.enums.Permission.PETTY_CASH_VIEW;
import static com.omegabook.common.enums.Permission.RETURN_VIEW;
import static com.omegabook.common.enums.Permission.VOUCHER_EXPORT;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import com.omegabook.common.api.ApiPaths;
import com.omegabook.common.dto.cash.CashSessionDto;
import com.omegabook.common.dto.cash.DayCloseDto;
import com.omegabook.common.dto.catalog.ProductDto;
import com.omegabook.common.dto.export.ReportExportRequest;
import com.omegabook.common.dto.export.TableExportRequest;
import com.omegabook.common.dto.pettycash.PettyCashDto;
import com.omegabook.common.dto.returns.ReturnOrderDto;
import com.omegabook.common.dto.sales.BillDto;
import com.omegabook.common.dto.voucher.VoucherCodeDto;
import com.omegabook.common.dto.voucher.VoucherExportDto;
import com.omegabook.common.dto.voucher.VoucherSheetRequest;
import com.omegabook.common.enums.VoucherCodeStatus;
import com.omegabook.documents.BarcodeSheetPdf;
import com.omegabook.documents.BillPdf;
import com.omegabook.documents.CashPdf;
import com.omegabook.documents.ExcelTable;
import com.omegabook.documents.Letterhead;
import com.omegabook.documents.PettyCashPdf;
import com.omegabook.documents.ReportExcel;
import com.omegabook.documents.ReturnPdf;
import com.omegabook.documents.VoucherExcel;
import com.omegabook.documents.VoucherSheetPdf;
import com.omegabook.server.access.AnyEmployee;
import com.omegabook.server.access.RequiresPermission;
import com.omegabook.server.admin.SystemSettingsService;
import com.omegabook.server.auth.CurrentEmployee;
import com.omegabook.server.cash.CashSessionService;
import com.omegabook.server.cash.DayCloseService;
import com.omegabook.server.catalog.ProductService;
import com.omegabook.server.common.FieldErrors;
import com.omegabook.server.orders.BillService;
import com.omegabook.server.pettycash.PettyCashService;
import com.omegabook.server.returns.ReturnService;
import com.omegabook.server.vouchers.VoucherCodeService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import jakarta.validation.Valid;

/**
 * Chứng từ PDF và file Excel cho bản web: máy chủ dựng file bằng đúng mã của máy quầy JavaFX, Swing
 * ({@code omega-book-documents}), trình duyệt chỉ tải về rồi in hoặc lưu. Quyền tải file giống hệt quyền xem dữ liệu
 * của nó (mỗi endpoint gọi lại đúng hàm đọc dữ liệu, kể cả phần che số liệu khi thu ngân đếm mù).
 */
@RestController
public class DocumentController {

	static final String XLSX = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";

	private final BillService bills;
	private final ReturnService returns;
	private final CashSessionService cashSessions;
	private final DayCloseService dayCloses;
	private final ProductService products;
	private final VoucherCodeService voucherCodes;
	private final SystemSettingsService settings;
	private final PettyCashService pettyCash;
	private final ExportWorkbooks workbooks;
	private final Clock clock;

	public DocumentController(BillService bills, ReturnService returns, CashSessionService cashSessions,
			DayCloseService dayCloses, ProductService products, VoucherCodeService voucherCodes,
			SystemSettingsService settings, PettyCashService pettyCash, ExportWorkbooks workbooks, Clock clock) {
		this.bills = bills;
		this.returns = returns;
		this.cashSessions = cashSessions;
		this.dayCloses = dayCloses;
		this.products = products;
		this.voucherCodes = voucherCodes;
		this.settings = settings;
		this.pettyCash = pettyCash;
		this.workbooks = workbooks;
		this.clock = clock;
	}

	// ---------------------------------------------------------------- PDF

	@RequiresPermission(BILL_VIEW)
	@GetMapping(ApiPaths.BILLS + "/{orderId}" + ApiPaths.PDF)
	@Operation(summary = "Hoá đơn PDF (cùng bố cục với máy quầy)")
	@ApiResponse(responseCode = "200", description = "File PDF", content = @Content(mediaType = "application/pdf",
			schema = @Schema(type = "string", format = "binary")))
	public ResponseEntity<byte[]> billPdf(@PathVariable String orderId) {
		BillDto bill = bills.get(orderId);
		return Downloads.pdf(BillPdf.fileName(bill), out -> BillPdf.write(bill, letterhead(), out));
	}

	@RequiresPermission(RETURN_VIEW)
	@GetMapping(ApiPaths.RETURNS + "/{returnOrderId}" + ApiPaths.PDF)
	@Operation(summary = "Phiếu đổi trả PDF")
	@ApiResponse(responseCode = "200", description = "File PDF", content = @Content(mediaType = "application/pdf",
			schema = @Schema(type = "string", format = "binary")))
	public ResponseEntity<byte[]> returnPdf(@PathVariable String returnOrderId) {
		ReturnOrderDto order = returns.get(returnOrderId);
		return Downloads.pdf(ReturnPdf.fileName(order), out -> ReturnPdf.write(order, letterhead(), out));
	}

	/** Như xem ca: thu ngân xem ca đang mở thì phiếu không có tiền phải có, chênh lệch (đếm mù). */
	@AnyEmployee
	@GetMapping(ApiPaths.CASH_SESSIONS + "/{sessionId}" + ApiPaths.PDF)
	@Operation(summary = "Phiếu kết ca thu ngân PDF")
	@ApiResponse(responseCode = "200", description = "File PDF", content = @Content(mediaType = "application/pdf",
			schema = @Schema(type = "string", format = "binary")))
	public ResponseEntity<byte[]> cashSessionPdf(@AuthenticationPrincipal Jwt jwt, @PathVariable String sessionId) {
		CashSessionDto session = cashSessions.get(CurrentEmployee.from(jwt), sessionId);
		return Downloads.pdf(session.sessionId(), out -> CashPdf.write(session, letterhead(), out));
	}

	@RequiresPermission(CASH_VIEW)
	@GetMapping(ApiPaths.DAY_CLOSES + "/{dayCloseId}" + ApiPaths.PDF)
	@Operation(summary = "Phiếu kết toán ngày PDF")
	@ApiResponse(responseCode = "200", description = "File PDF", content = @Content(mediaType = "application/pdf",
			schema = @Schema(type = "string", format = "binary")))
	public ResponseEntity<byte[]> dayClosePdf(@AuthenticationPrincipal Jwt jwt, @PathVariable String dayCloseId) {
		DayCloseDto dayClose = dayCloses.get(CurrentEmployee.from(jwt), dayCloseId);
		return Downloads.pdf(dayClose.dayCloseId(), out -> CashPdf.write(dayClose, letterhead(), out));
	}

	/** Như xem phiếu: quyền xem phiếu ở cửa hàng của phiếu, hoặc chính người lập. */
	@RequiresPermission({ PETTY_CASH_VIEW, PETTY_CASH_CREATE })
	@GetMapping(ApiPaths.PETTY_CASH + "/{pettyCashId}" + ApiPaths.PDF)
	@Operation(summary = "Phiếu thu / phiếu chi PDF")
	@ApiResponse(responseCode = "200", description = "File PDF", content = @Content(mediaType = "application/pdf",
			schema = @Schema(type = "string", format = "binary")))
	public ResponseEntity<byte[]> pettyCashPdf(@AuthenticationPrincipal Jwt jwt, @PathVariable String pettyCashId) {
		PettyCashDto slip = pettyCash.get(CurrentEmployee.from(jwt), pettyCashId);
		return Downloads.pdf(PettyCashPdf.fileName(slip), out -> PettyCashPdf.write(slip, letterhead(), out));
	}

	@AnyEmployee
	@GetMapping(ApiPaths.PRODUCTS + "/{productId}" + ApiPaths.BARCODE_LABELS)
	@Operation(summary = "Trang tem mã vạch của sản phẩm (" + BarcodeSheetPdf.LABELS + " tem, PDF)")
	@ApiResponse(responseCode = "200", description = "File PDF", content = @Content(mediaType = "application/pdf",
			schema = @Schema(type = "string", format = "binary")))
	public ResponseEntity<byte[]> barcodeLabels(@AuthenticationPrincipal Jwt jwt, @PathVariable String productId) {
		ProductDto product = products.get(CurrentEmployee.from(jwt), productId);
		return Downloads.pdf("Tem_" + product.productId(),
				out -> BarcodeSheetPdf.write(product.productId(), product.name(), out));
	}

	/**
	 * Phiếu voucher: mã đầy đủ nên cần quyền xuất mã ở mọi cửa hàng của đợt; mỗi lần in được ghi vào lịch sử đợt (như
	 * máy quầy, vốn đọc mã qua lệnh xuất).
	 */
	@RequiresPermission(VOUCHER_EXPORT)
	@PostMapping(ApiPaths.VOUCHER_BATCHES + "/{batchId}" + ApiPaths.CODES + ApiPaths.SHEET)
	@Operation(summary = "Phiếu voucher PDF (A4, " + VoucherSheetPdf.PER_PAGE + " phiếu mỗi trang)")
	@ApiResponse(responseCode = "200", description = "File PDF", content = @Content(mediaType = "application/pdf",
			schema = @Schema(type = "string", format = "binary")))
	public ResponseEntity<byte[]> voucherSheet(@AuthenticationPrincipal Jwt jwt, @PathVariable String batchId,
			@Valid @RequestBody VoucherSheetRequest request) {
		VoucherExportDto data = voucherCodes.export(CurrentEmployee.from(jwt), batchId);
		List<VoucherCodeDto> printable = printable(data.codes(), new HashSet<>(request.codeIds()));
		if (printable.isEmpty()) {
			throw FieldErrors.invalid("codeIds", request.codeIds().isEmpty() ? "Đợt không có mã chưa dùng để in"
					: "Các mã đang chọn đã dùng, hết hạn hoặc đã huỷ");
		}
		return Downloads.pdf("PhieuVoucher_" + batchId,
				out -> VoucherSheetPdf.write(data.batch(), printable, letterhead(), out));
	}

	// ---------------------------------------------------------------- Excel

	@RequiresPermission(VOUCHER_EXPORT)
	@GetMapping(ApiPaths.VOUCHER_BATCHES + "/{batchId}" + ApiPaths.CODES + ApiPaths.EXPORT + ApiPaths.XLSX)
	@Operation(summary = "Danh sách mã voucher của đợt (Excel, mã đầy đủ)")
	@ApiResponse(responseCode = "200", description = "File Excel", content = @Content(mediaType = XLSX,
			schema = @Schema(type = "string", format = "binary")))
	public ResponseEntity<byte[]> voucherCodesXlsx(@AuthenticationPrincipal Jwt jwt, @PathVariable String batchId) {
		VoucherExportDto data = voucherCodes.export(CurrentEmployee.from(jwt), batchId);
		ExcelTable table = VoucherExcel.table(data);
		return Downloads.xlsx(VoucherExcel.fileName(batchId), out -> table.writeTo(out, now(), printedBy(jwt)));
	}

	/** Bảng đang hiện trên web; máy chủ chỉ dựng file từ dữ liệu gửi lên (không đọc thêm gì), nên ai đăng nhập cũng dùng được. */
	@AnyEmployee
	@PostMapping(ApiPaths.EXPORTS_TABLE)
	@Operation(summary = "Xuất bảng danh sách ra Excel (cùng mẫu với máy quầy)")
	@ApiResponse(responseCode = "200", description = "File Excel", content = @Content(mediaType = XLSX,
			schema = @Schema(type = "string", format = "binary")))
	public ResponseEntity<byte[]> exportTable(@AuthenticationPrincipal Jwt jwt,
			@Valid @RequestBody TableExportRequest request) {
		ExcelTable table = workbooks.table(request);
		return Downloads.xlsx(Downloads.safeName(request.fileName(), request.title()),
				out -> table.writeTo(out, now(), printedBy(jwt)));
	}

	@AnyEmployee
	@PostMapping(ApiPaths.EXPORTS_REPORT)
	@Operation(summary = "Xuất báo cáo thống kê ra Excel (nhiều trang tính, định dạng số theo cột)")
	@ApiResponse(responseCode = "200", description = "File Excel", content = @Content(mediaType = XLSX,
			schema = @Schema(type = "string", format = "binary")))
	public ResponseEntity<byte[]> exportReport(@AuthenticationPrincipal Jwt jwt,
			@Valid @RequestBody ReportExportRequest request) {
		ReportExcel report = workbooks.report(request);
		return Downloads.xlsx(Downloads.safeName(request.fileName(), request.title()),
				out -> report.writeTo(out, now(), printedBy(jwt)));
	}

	// ---------------------------------------------------------------- nội bộ

	/** Mã để in: các mã chọn (nếu có), chỉ mã chưa phát hành hoặc đã phát hành còn dùng được (như máy quầy). */
	static List<VoucherCodeDto> printable(List<VoucherCodeDto> all, Set<Long> selectedIds) {
		return all.stream().filter(code -> selectedIds.isEmpty() || selectedIds.contains(code.codeId()))
				.filter(code -> code.status() == VoucherCodeStatus.NEW || code.status() == VoucherCodeStatus.ISSUED)
				.toList();
	}

	private Letterhead letterhead() {
		return new Letterhead(settings.company());
	}

	private LocalDateTime now() {
		return LocalDateTime.now(clock);
	}

	/** "Mã - Tên" như máy quầy in ở dòng "Nhân viên"/"Người xuất". */
	private static String printedBy(Jwt jwt) {
		String name = jwt.getClaimAsString(CurrentEmployee.CLAIM_NAME);
		return jwt.getSubject() + (name == null || name.isBlank() ? "" : " - " + name);
	}
}
