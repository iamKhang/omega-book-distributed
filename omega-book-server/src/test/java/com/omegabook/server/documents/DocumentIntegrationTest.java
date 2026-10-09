package com.omegabook.server.documents;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.io.ByteArrayInputStream;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.DateUtil;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.openpdf.text.pdf.PdfReader;
import org.openpdf.text.pdf.parser.PdfTextExtractor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;

import com.omegabook.common.api.ApiPaths;
import com.omegabook.common.dto.export.ExportColumn;
import com.omegabook.common.dto.export.ExportFormat;
import com.omegabook.common.dto.export.ReportExportRequest;
import com.omegabook.common.dto.export.TableExportRequest;
import com.omegabook.common.dto.sales.BillDto;
import com.omegabook.common.dto.sales.CartItem;
import com.omegabook.common.dto.sales.CheckoutRequest;
import com.omegabook.common.dto.voucher.GenerateCodesRequest;
import com.omegabook.common.dto.voucher.VoucherBatchDetailDto;
import com.omegabook.common.dto.voucher.VoucherBatchRequest;
import com.omegabook.common.dto.voucher.VoucherSheetRequest;
import com.omegabook.common.enums.DiscountType;
import com.omegabook.common.enums.PaymentMethod;
import com.omegabook.server.support.IntegrationTest;

/** PDF, Excel dựng trên máy chủ cho bản web: kiểu nội dung, tên file, nội dung, và quyền giống quyền xem dữ liệu. */
class DocumentIntegrationTest extends IntegrationTest {

	private static final String XLSX = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";
	private static final String BOOK = "SP11020001";
	private static final String SEEDED_SESSION = "CATEST0001";

	private String manager;
	private String staff;

	@BeforeEach
	void setUp() throws Exception {
		manager = login(MANAGER);
		staff = login(STAFF);
	}

	private void deny(String employeeId, String permission) {
		jdbc.update("insert into PermissionOverride (employeeID, permission, storeID, isGrant) values (?, ?, null, false)",
				employeeId, permission);
		accessService.invalidate();
	}

	private static String pdfText(byte[] pdf) throws Exception {
		assertThat(new String(pdf, 0, 5, java.nio.charset.StandardCharsets.US_ASCII)).isEqualTo("%PDF-");
		PdfReader reader = new PdfReader(pdf);
		try {
			PdfTextExtractor extractor = new PdfTextExtractor(reader);
			StringBuilder text = new StringBuilder();
			for (int page = 1; page <= reader.getNumberOfPages(); page++) {
				text.append(extractor.getTextFromPage(page)).append('\n');
			}
			// Gộp khoảng trắng: bộ đọc chữ của OpenPDF chèn dấu cách theo khoảng hở giữa các chữ
			return text.toString().replaceAll("[ \\t\\u00a0\\u202f]+", " ").replaceAll("(?m)^ | $", "");
		} finally {
			reader.close();
		}
	}

	// ---------------------------------------------------------------- PDF

	@Test
	void billPdfIsTheSameDocumentAsTheTillPrintsAndNeedsBillView() throws Exception {
		BillDto bill = read(postJson(staff, "/api/sales/checkout", new CheckoutRequest(DEFAULT_CUSTOMER,
				List.of(new CartItem(BOOK, 1)), null, PaymentMethod.CASH, 500_000.0, null))
				.andExpect(status().isCreated()).andReturn(), BillDto.class);

		MvcResult result = getWith(manager, ApiPaths.BILLS + "/{id}" + ApiPaths.PDF, bill.orderId())
				.andExpect(status().isOk()).andExpect(content().contentType(MediaType.APPLICATION_PDF))
				.andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store"))
				.andExpect(header().string(HttpHeaders.CONTENT_DISPOSITION,
						"inline; filename=\"" + bill.orderId() + ".pdf\"; filename*=UTF-8''" + bill.orderId() + ".pdf"))
				.andReturn();
		String text = pdfText(result.getResponse().getContentAsByteArray());
		assertThat(text).contains(bill.orderId(), "HÓA ĐƠN THANH TOÁN", "Hình thức thanh toán: Tiền mặt",
				"Tiền khách đưa: 500.000 ₫");

		getWith(manager, ApiPaths.BILLS + "/{id}" + ApiPaths.PDF, "HD-KHONG-CO").andExpect(status().isNotFound());
		getWith(null, ApiPaths.BILLS + "/{id}" + ApiPaths.PDF, bill.orderId()).andExpect(status().isUnauthorized());
		deny(STAFF, "BILL_VIEW");
		getWith(staff, ApiPaths.BILLS + "/{id}" + ApiPaths.PDF, bill.orderId()).andExpect(status().isForbidden());
	}

	@Test
	void returnAndDayClosePdfFollowViewPermissions() throws Exception {
		getWith(manager, ApiPaths.RETURNS + "/{id}" + ApiPaths.PDF, "DT-KHONG-CO").andExpect(status().isNotFound());
		getWith(manager, ApiPaths.DAY_CLOSES + "/{id}" + ApiPaths.PDF, "KT-KHONG-CO").andExpect(status().isNotFound());
		deny(STAFF, "RETURN_VIEW");
		deny(STAFF, "CASH_VIEW");
		getWith(staff, ApiPaths.RETURNS + "/{id}" + ApiPaths.PDF, "DT-KHONG-CO").andExpect(status().isForbidden());
		getWith(staff, ApiPaths.DAY_CLOSES + "/{id}" + ApiPaths.PDF, "KT-KHONG-CO").andExpect(status().isForbidden());
	}

	@Test
	void cashSessionPdfFollowsTheSameAccessAndBlindCountAsViewing() throws Exception {
		// Thu ngân xem ca của mình đang mở: đếm mù, phiếu không có số tiền phải có.
		String cashier = pdfText(getWith(staff, ApiPaths.CASH_SESSIONS + "/{id}" + ApiPaths.PDF, SEEDED_SESSION)
				.andExpect(status().isOk()).andExpect(content().contentType(MediaType.APPLICATION_PDF)).andReturn()
				.getResponse().getContentAsByteArray());
		assertThat(cashier).contains(SEEDED_SESSION, "PHIẾU KẾT CA THU NGÂN", "Ngày làm việc:");
		String managerText = pdfText(getWith(manager, ApiPaths.CASH_SESSIONS + "/{id}" + ApiPaths.PDF, SEEDED_SESSION)
				.andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray());
		assertThat(managerText).contains(SEEDED_SESSION);
		assertThat(managerText.length()).isGreaterThanOrEqualTo(cashier.length());
		// Nhân viên cửa hàng khác không xem được ca (như GET /api/cash-sessions/{id}).
		int viewStatus = getWith(login(OTHER_STORE_STAFF), ApiPaths.CASH_SESSIONS + "/{id}", SEEDED_SESSION).andReturn()
				.getResponse().getStatus();
		assertThat(viewStatus).isIn(403, 404);
		getWith(login(OTHER_STORE_STAFF), ApiPaths.CASH_SESSIONS + "/{id}" + ApiPaths.PDF, SEEDED_SESSION)
				.andExpect(status().is(viewStatus));
	}

	@Test
	void barcodeLabelsForAProduct() throws Exception {
		String text = pdfText(getWith(staff, ApiPaths.PRODUCTS + "/{id}" + ApiPaths.BARCODE_LABELS, BOOK)
				.andExpect(status().isOk())
				.andExpect(header().string(HttpHeaders.CONTENT_DISPOSITION,
						"inline; filename=\"Tem_" + BOOK + ".pdf\"; filename*=UTF-8''Tem_" + BOOK + ".pdf"))
				.andReturn().getResponse().getContentAsByteArray());
		assertThat(text).contains("Mã sản phẩm: " + BOOK + " - ");
		getWith(staff, ApiPaths.PRODUCTS + "/{id}" + ApiPaths.BARCODE_LABELS, "SP-KHONG-CO")
				.andExpect(status().isNotFound());
	}

	@Test
	void voucherSheetAndExcelNeedVoucherExportAndAreLogged() throws Exception {
		String admin = login(ADMIN);
		LocalDate today = LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh"));
		String batchId = read(postJson(manager, "/api/voucher-batches", new VoucherBatchRequest("Khai trương", null,
				"KT", DiscountType.PRICE, 20_000, null, 100_000, false, null, false, false, false, null,
				today.plusDays(30), null, List.of(STORE))).andExpect(status().isCreated()).andReturn(),
				VoucherBatchDetailDto.class).batch().batchId();
		postJson(manager, "/api/voucher-batches/" + batchId + "/codes/generate", new GenerateCodesRequest(3))
				.andExpect(status().isOk());
		postJson(manager, "/api/voucher-batches/" + batchId + "/activate", Map.of()).andExpect(status().isOk());

		String sheet = ApiPaths.VOUCHER_BATCHES + "/" + batchId + ApiPaths.CODES + ApiPaths.SHEET;
		String xlsx = ApiPaths.VOUCHER_BATCHES + "/" + batchId + ApiPaths.CODES + ApiPaths.EXPORT + ApiPaths.XLSX;
		postJson(manager, sheet, new VoucherSheetRequest(List.of())).andExpect(status().isForbidden());
		getWith(manager, xlsx).andExpect(status().isForbidden());

		String text = pdfText(postJson(admin, sheet, new VoucherSheetRequest(List.of())).andExpect(status().isOk())
				.andExpect(content().contentType(MediaType.APPLICATION_PDF)).andReturn().getResponse()
				.getContentAsByteArray());
		List<String> stored = jdbc.queryForList("select code from VoucherCode where batchID = ? order by codeID",
				String.class, batchId);
		assertThat(stored).hasSize(3);
		assertThat(text.replace("-", "")).contains(stored.get(0).substring(stored.get(0).length() - 4));
		assertThat(text).contains("- VOUCHER", "Khai trương", "Không quy đổi thành tiền mặt, phần dư không hoàn lại");

		Long firstId = jdbc.queryForObject("select min(codeID) from VoucherCode where batchID = ?", Long.class, batchId);
		postJson(admin, sheet, new VoucherSheetRequest(List.of(firstId))).andExpect(status().isOk());
		postJson(admin, sheet, new VoucherSheetRequest(List.of(-1L))).andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.errors.codeIds").exists());

		MvcResult excel = getWith(admin, xlsx).andExpect(status().isOk()).andExpect(content().contentType(XLSX))
				.andExpect(header().string(HttpHeaders.CONTENT_DISPOSITION,
						"attachment; filename=\"Voucher_" + batchId + ".xlsx\"; filename*=UTF-8''Voucher_" + batchId
								+ ".xlsx"))
				.andReturn();
		try (XSSFWorkbook workbook = new XSSFWorkbook(
				new ByteArrayInputStream(excel.getResponse().getContentAsByteArray()))) {
			assertThat(cells(workbook.getSheetAt(0))).anyMatch(value -> value.contains("Khai trương"));
		}
		assertThat(jdbc.queryForObject("select count(*) from VoucherEvent where batchID = ? and action = 'EXPORTED'",
				Integer.class, batchId)).isGreaterThanOrEqualTo(3);
	}

	// ---------------------------------------------------------------- Excel chung

	@Test
	void tableExportBuildsTheSameWorkbookAsTheTill() throws Exception {
		TableExportRequest request = new TableExportRequest("Danh sách sản phẩm", "Sản phẩm: tháng 12",
				List.of(new ExportColumn("Mã", ExportFormat.TEXT), new ExportColumn("Giá", ExportFormat.MONEY),
						new ExportColumn("Ngày", ExportFormat.DATE), new ExportColumn("Lúc", ExportFormat.DATE_TIME)),
				List.of(List.of("SP1", 120000, "2026-12-01", "2026-12-01T08:30:00"),
						java.util.Arrays.asList("SP2", "abc", null, "2026-12-01T01:30:00Z")));
		MvcResult result = postJson(staff, ApiPaths.EXPORTS_TABLE, request).andExpect(status().isOk())
				.andExpect(content().contentType(XLSX)).andReturn();
		assertThat(result.getResponse().getHeader(HttpHeaders.CONTENT_DISPOSITION))
				.startsWith("attachment; filename=").contains("filename*=UTF-8''S%E1%BA%A3n%20ph%E1%BA%A9m_%20th%C3%A1ng%2012.xlsx");
		try (XSSFWorkbook workbook = new XSSFWorkbook(
				new ByteArrayInputStream(result.getResponse().getContentAsByteArray()))) {
			Sheet sheet = workbook.getSheetAt(0);
			List<String> values = cells(sheet);
			assertThat(values).anyMatch(v -> v.contains("Danh sách sản phẩm")).contains("SP1", "120000.0")
					.anyMatch(v -> v.contains(STAFF));
			Cell date = find(sheet, "SP1", 2);
			assertThat(date.getCellType()).isEqualTo(CellType.NUMERIC);
			assertThat(DateUtil.isCellDateFormatted(date)).isTrue();
			// Giờ UTC đổi sang giờ Việt Nam (08:30)
			Cell utc = find(sheet, "SP2", 3);
			assertThat(utc.getLocalDateTimeCellValue().getHour()).isEqualTo(8);
		}

		postJson(staff, ApiPaths.EXPORTS_TABLE, new TableExportRequest("X", null,
				List.of(new ExportColumn("A", null)), List.of(List.of("1", "2")))).andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
		List<List<Object>> huge = new ArrayList<>();
		for (int i = 0; i < ExportWorkbooks.MAX_CELLS / 2 + 1; i++) {
			huge.add(List.of(i, i));
		}
		postJson(staff, ApiPaths.EXPORTS_TABLE, new TableExportRequest("X", null,
				List.of(new ExportColumn("A", null), new ExportColumn("B", null)), huge))
				.andExpect(status().isBadRequest());
		mvc.perform(post(ApiPaths.EXPORTS_TABLE).contentType(MediaType.APPLICATION_JSON).content("{}"))
				.andExpect(status().isUnauthorized());
	}

	@Test
	void reportExportHasSheetsTablesAndTotals() throws Exception {
		ReportExportRequest request = new ReportExportRequest("Thống kê doanh thu", null,
				List.of("Cửa hàng: ST001", "Từ 01/12/2026 đến 31/12/2026"),
				List.of(new ReportExportRequest.Sheet("Theo ngày", List.of(new ReportExportRequest.Table("Doanh thu",
						List.of(new ExportColumn("Ngày", ExportFormat.DATE), new ExportColumn("Doanh thu", ExportFormat.MONEY),
								new ExportColumn("Tỉ lệ", ExportFormat.PERCENT)),
						List.of(List.of("2026-12-01", 100000, 0.25),
								List.of(Map.of("value", "Tổng", "format", "TEXT"), 400000, 1)),
						true)))));
		MvcResult result = postJson(manager, ApiPaths.EXPORTS_REPORT, request).andExpect(status().isOk())
				.andExpect(content().contentType(XLSX)).andReturn();
		try (XSSFWorkbook workbook = new XSSFWorkbook(
				new ByteArrayInputStream(result.getResponse().getContentAsByteArray()))) {
			assertThat(workbook.getSheetAt(0).getSheetName()).isEqualTo("Theo ngày");
			assertThat(cells(workbook.getSheetAt(0))).anyMatch(v -> v.contains("Thống kê doanh thu"))
					.anyMatch(v -> v.contains("Cửa hàng: ST001")).contains("Tổng", "Doanh thu");
		}
	}

	private static List<String> cells(Sheet sheet) {
		List<String> values = new ArrayList<>();
		for (Row row : sheet) {
			for (Cell cell : row) {
				values.add(switch (cell.getCellType()) {
				case NUMERIC -> String.valueOf(cell.getNumericCellValue());
				case BOOLEAN -> String.valueOf(cell.getBooleanCellValue());
				default -> cell.toString();
				});
			}
		}
		return values;
	}

	private static Cell find(Sheet sheet, String firstCell, int column) {
		for (Row row : sheet) {
			Cell first = row.getCell(0);
			if (first != null && first.getCellType() == CellType.STRING && firstCell.equals(first.getStringCellValue())) {
				return row.getCell(column);
			}
		}
		throw new AssertionError("Không thấy dòng " + firstCell);
	}
}
