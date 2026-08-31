package com.omegabook.fx.screens.promotions.voucher;

import static com.omegabook.fx.screens.promotions.PromoStub.json;
import static com.omegabook.fx.screens.promotions.PromoStub.page;
import static com.omegabook.fx.screens.promotions.PromoStub.problem;
import static com.omegabook.fx.screens.promotions.PromoUi.waitToast;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.omegabook.client.format.Formats;
import com.omegabook.common.dto.catalog.CustomerDto;
import com.omegabook.common.dto.inventory.StoreDto;
import com.omegabook.common.dto.voucher.CancelCodesRequest;
import com.omegabook.common.dto.voucher.IssueCodesRequest;
import com.omegabook.common.dto.voucher.VoucherBatchDetailDto;
import com.omegabook.common.dto.voucher.VoucherBatchDto;
import com.omegabook.common.dto.voucher.VoucherBatchRequest;
import com.omegabook.common.dto.voucher.VoucherBatchSummaryDto;
import com.omegabook.common.dto.voucher.VoucherCodeCounts;
import com.omegabook.common.dto.voucher.VoucherCodeDto;
import com.omegabook.common.dto.voucher.VoucherCodesResult;
import com.omegabook.common.dto.voucher.VoucherEntryLockDto;
import com.omegabook.common.dto.voucher.VoucherEventDto;
import com.omegabook.common.dto.voucher.VoucherExportDto;
import com.omegabook.common.dto.voucher.VoucherFailedAttemptDto;
import com.omegabook.common.dto.voucher.VoucherLookupDto;
import com.omegabook.common.dto.voucher.VoucherRedemptionDto;
import com.omegabook.common.dto.voucher.VoucherUnlockResult;
import com.omegabook.common.dto.voucher.VoucherWarningDto;
import com.omegabook.common.enums.CustomerRank;
import com.omegabook.common.enums.DiscountType;
import com.omegabook.common.enums.Permission;
import com.omegabook.common.enums.VoucherAction;
import com.omegabook.common.enums.VoucherBatchStatus;
import com.omegabook.common.enums.VoucherCodeSource;
import com.omegabook.common.enums.VoucherCodeStatus;
import com.omegabook.common.enums.VoucherRejectReason;
import com.omegabook.common.voucher.VoucherCodes;
import com.omegabook.fx.screens.promotions.PromoFiles;
import com.omegabook.fx.screens.promotions.PromoStub;
import com.omegabook.fx.screens.promotions.PromoUi;
import com.omegabook.fx.testing.Fx;
import com.omegabook.fx.testing.TestStage;

import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.ListView;
import javafx.scene.control.RadioButton;
import javafx.scene.control.TabPane;
import javafx.scene.control.TableView;

/**
 * Voucher với máy chủ giả: tạo đợt (lỗi tiền tố, lỗi server dưới ô, cảnh báo), sinh mã → kích hoạt → phát hành mã
 * đang chọn → huỷ một khoảng mã → phát hành cho khách, nhập mã từ Excel (lỗi trong file, lỗi server theo dòng), xuất
 * Excel, in phiếu, tra mã, mở khoá ô voucher, quyền.
 */
class VouchersViewTest {

	static final LocalDate TODAY = LocalDate.now();
	static final StoreDto HOME = new StoreDto("CH01", "Omega Quận 1", "1 Lê Lợi");

	/** Một đợt trên máy chủ giả. */
	static final class Batch {
		VoucherBatchDto dto;
		VoucherBatchStatus status;
		final List<VoucherCodeDto> codes = new CopyOnWriteArrayList<>();
		final List<VoucherEventDto> events = new CopyOnWriteArrayList<>();
		boolean manageable = true;
		boolean exportable = true;
		List<VoucherWarningDto> warnings = List.of();

		Batch(VoucherBatchDto dto, VoucherBatchStatus status) {
			this.dto = dto;
			this.status = status;
		}

		VoucherCodeCounts counts() {
			return new VoucherCodeCounts(codes.size(), count(VoucherCodeStatus.NEW), count(VoucherCodeStatus.ISSUED),
					count(VoucherCodeStatus.USED), count(VoucherCodeStatus.EXPIRED),
					count(VoucherCodeStatus.CANCELLED));
		}

		private int count(VoucherCodeStatus s) {
			return (int) codes.stream().filter(c -> c.status() == s).count();
		}

		VoucherBatchDetailDto detail() {
			return new VoucherBatchDetailDto(dto, "Tặng khách dịp Tết", status, true, List.of(), counts(),
					List.of("Giảm " + Formats.money(dto.discount()), "Không quy đổi thành tiền mặt"),
					LocalDateTime.of(2026, 12, 1, 9, 0), "NV0001", "Nguyễn Văn An", null, null, null, warnings,
					manageable, exportable);
		}

		VoucherBatchSummaryDto summary() {
			return new VoucherBatchSummaryDto(dto, status, true, List.of(), counts(),
					LocalDateTime.of(2026, 12, 1, 9, 0), "Nguyễn Văn An");
		}

		void event(VoucherAction action, String detail) {
			events.add(0, new VoucherEventDto(events.size() + 1, LocalDateTime.now(), action, "NV0001",
					"Nguyễn Văn An", "CH01", null, detail));
		}

		void set(int index, VoucherCodeDto code) {
			codes.set(index, code);
		}
	}

	private final PromoUi ui = new PromoUi();
	private final Map<String, Batch> batches = new LinkedHashMap<>();
	private final AtomicReference<Path> openFile = new AtomicReference<>();
	private final AtomicReference<Path> saveFile = new AtomicReference<>();
	private final AtomicReference<Path> pdfFile = new AtomicReference<>();
	private final Random random = new Random(7);
	private PromoStub stub;

	@BeforeAll
	static void toolkit() {
		Fx.start();
	}

	@BeforeEach
	void server() throws Exception {
		stub = new PromoStub();
		PromoFiles.use(new PromoFiles.Picker() {
			@Override
			public Path saveExcel(Node owner, String suggestedName) {
				return saveFile.get() == null ? null : saveFile.get().resolveSibling(suggestedName);
			}

			@Override
			public Path savePdf(Node owner, String suggestedName) {
				return pdfFile.get();
			}

			@Override
			public Path openExcel(Node owner) {
				return openFile.get();
			}

			@Override
			public boolean open(Path file) {
				return false;
			}
		});
		stub.on("GET", "/api/stores", (r, p) -> json(List.of(HOME)));
		stub.on("GET", "/api/voucher-batches", (r, p) -> json(page(batches.values().stream()
				.filter(b -> r.param("status") == null || b.status.name().equals(r.param("status")))
				.map(Batch::summary).toList(), r)));
		stub.on("GET", "/api/voucher-batches/([^/]+)", (r, p) -> batches.containsKey(p.group(1))
				? json(batches.get(p.group(1)).detail())
				: problem(404, "VOUCHER_BATCH_NOT_FOUND", "Không có đợt " + p.group(1)));
		stub.on("GET", "/api/voucher-batches/([^/]+)/codes", (r, p) -> {
			Batch b = batches.get(p.group(1));
			return json(page(b.codes.stream()
					.filter(c -> r.param("status") == null || c.status().name().equals(r.param("status")))
					.filter(c -> r.param("q") == null || VoucherCodes.normalize(c.code()).contains(r.param("q")))
					.toList(), r));
		});
		stub.on("GET", "/api/voucher-batches/([^/]+)/events",
				(r, p) -> json(page(batches.get(p.group(1)).events, r)));
		stub.on("POST", "/api/voucher-batches/([^/]+)/activate", (r, p) -> {
			Batch b = batches.get(p.group(1));
			b.status = VoucherBatchStatus.ACTIVE;
			b.event(VoucherAction.BATCH_ACTIVATED, null);
			return json(b.detail());
		});
		stub.on("POST", "/api/voucher-batches/([^/]+)/codes/generate", (r, p) -> {
			Batch b = batches.get(p.group(1));
			int quantity = PromoStub.JSON.readTree(r.body()).get("quantity").asInt();
			for (int i = 0; i < quantity; i++) {
				b.codes.add(code(b.codes.size() + 1, VoucherCodes.format(VoucherCodes.generate(b.dto.prefix(), random)),
						VoucherCodeSource.GENERATED, VoucherCodeStatus.NEW));
			}
			b.event(VoucherAction.GENERATED, "Sinh " + quantity + " mã");
			return json(new VoucherCodesResult(quantity, 0, b.counts(), List.of()));
		});
	}

	@AfterEach
	void stop() {
		stub.close();
		PromoFiles.use(null);
		PromoUi.closeOwnedWindows();
	}

	static VoucherBatchDto dto(String id, String prefix, boolean bound) {
		return new VoucherBatchDto(id, "Tết 2026", prefix, DiscountType.PRICE, 50000, null, 200000, false, null, false,
				false, bound, TODAY, TODAY.plusDays(30), null);
	}

	static VoucherCodeDto code(long id, String code, VoucherCodeSource source, VoucherCodeStatus status) {
		return new VoucherCodeDto(id, code, false, source, status, null, null, null, null,
				LocalDateTime.of(2026, 12, 1, 8, 0), null, null, null, null, null, null, null, null, null);
	}

	static VoucherCodeDto withStatus(VoucherCodeDto c, VoucherCodeStatus status, String customerId,
			String customerName) {
		return new VoucherCodeDto(c.codeId(), c.code(), c.masked(), c.source(), status,
				status == VoucherCodeStatus.ISSUED ? TODAY : c.validFrom(),
				status == VoucherCodeStatus.ISSUED ? TODAY.plusDays(30) : c.validTo(), customerId, customerName,
				c.createdAt(), status == VoucherCodeStatus.ISSUED ? LocalDateTime.now() : c.issuedAt(),
				status == VoucherCodeStatus.ISSUED ? "Nguyễn Văn An" : c.issuedByName(), c.issueNote(), c.usedAt(),
				c.usedOrderId(), c.usedStoreName(), status == VoucherCodeStatus.CANCELLED ? LocalDateTime.now() : null,
				null, null);
	}

	private Batch put(String id, VoucherBatchStatus status, boolean bound, int codes) {
		Batch b = new Batch(dto(id, "TET26", bound), status);
		for (int i = 0; i < codes; i++) {
			b.codes.add(code(i + 1, VoucherCodes.format(VoucherCodes.generate("TET26", random)),
					VoucherCodeSource.GENERATED, VoucherCodeStatus.NEW));
		}
		b.event(VoucherAction.BATCH_CREATED, "Tạo đợt");
		batches.put(id, b);
		return b;
	}

	private void open(VouchersView view, String id) {
		ui.open(view, (VoucherBatchSummaryDto s) -> s.batch().batchId().equals(id));
		Fx.waitUntil("mở đợt " + id, () -> view.panel() != null && view.panel().batchId().equals(id)
				&& ui.present("#voucher-detail"));
	}

	private void tab(VouchersView view, int index) {
		Fx.run(() -> view.panel().tabs().getSelectionModel().select(index));
	}

	/** Bảng mã; gọi ngoài luồng JavaFX (có chờ bảng hiện), không gọi bên trong {@code Fx.waitUntil}. */
	private TableView<VoucherCodeDto> codes() {
		return ui.table("#codes-table");
	}

	private static <T> T body(PromoStub.Request request, Class<T> type) {
		return PromoStub.JSON.readValue(request.body(), type);
	}

	// ---------------------------------------------------------------- tạo đợt

	@Test
	void createBatchValidatesPrefixShowsServerErrorsAndWarnings() {
		stub.install(Permission.VOUCHER_MANAGE, Permission.VOUCHER_EXPORT);
		AtomicInteger posts = new AtomicInteger();
		List<VoucherBatchRequest> sent = new ArrayList<>();
		stub.on("POST", "/api/voucher-batches", (r, p) -> {
			sent.add(body(r, VoucherBatchRequest.class));
			if (posts.incrementAndGet() == 1) {
				return problem(400, "VALIDATION_FAILED", "Dữ liệu không hợp lệ", Map.of("name", "Tên đợt đã có"));
			}
			Batch b = put("DV0001", VoucherBatchStatus.DRAFT, false, 0);
			b.warnings = List.of(new VoucherWarningDto(VoucherWarningDto.DEEP_DISCOUNT, "Mức giảm rất sâu"));
			return json(b.detail());
		});
		try (TestStage window = TestStage.show(VouchersView::new)) {
			ui.robot().targetWindow(window.stage());
			VouchersView view = window.content();
			Fx.waitUntil("tải xong", () -> !view.loadingProperty().get());
			ui.click("#action-them-dot");
			ui.waitFor("#voucher-name");
			ui.type("#voucher-prefix", "SP1");
			Fx.waitUntil("tiền tố sai", () -> VoucherCodes.prefixProblem("SP1").equals(ui.text("#voucher-prefix-hint")));
			ui.click("#form-ok");
			ui.waitFieldError("#voucher-name", "Vui lòng nhập tên đợt phát hành");
			assertEquals(VoucherCodes.prefixProblem("SP1"), ui.fieldError("#voucher-prefix"));
			assertEquals("Mức giảm phải là số lớn hơn 0", ui.fieldError("#voucher-discount"));
			assertEquals(0, posts.get());

			ui.type("#voucher-prefix", "tet26");
			Fx.waitUntil("ví dụ mã", () -> ui.text("#voucher-prefix-hint").startsWith("Ví dụ mã: TET26-"));
			ui.type("#voucher-name", "Tết 2026");
			ui.type("#voucher-discount", "50.000");
			Fx.waitUntil("câu xem trước", () -> ("Mỗi mã giảm " + Formats.money(50000) + " cho mọi đơn trên toàn chuỗi")
					.equals(ui.text("#voucher-preview")));
			assertTrue(ui.text("#voucher-sample").startsWith("TET26-"));
			assertTrue(Fx.call(() -> ui.find("#voucher-max").isDisabled()), "giảm tiền thì không có giảm tối đa");

			ui.click("#form-ok");
			ui.waitFieldError("#voucher-name", "Tên đợt đã có");
			ui.click("#form-ok");
			Fx.waitUntil("cảnh báo sau khi lưu", () -> ui.dialogText("Mức giảm rất sâu"));
			ui.dialogButton("Đóng");
			waitToast("Đã lưu nháp đợt DV0001");
			VoucherBatchRequest request = sent.get(1);
			assertEquals("TET26", request.prefix());
			assertEquals(DiscountType.PRICE, request.discountType());
			assertEquals(50000.0, request.discount());
			assertNull(request.maxDiscount());
			assertEquals(TODAY, request.startDate());
			assertEquals(TODAY.plusDays(30), request.endDate());
			assertEquals(List.of(), request.storeIds());
			Fx.waitUntil("danh sách có đợt", () -> view.table().getItems().size() == 1);
		}
	}

	// ---------------------------------------------------------------- vòng đời mã

	@Test
	void generateActivateIssueCancelRangeAndIssueToCustomer() {
		stub.install(Permission.VOUCHER_MANAGE, Permission.VOUCHER_EXPORT);
		Batch b = put("DV0002", VoucherBatchStatus.DRAFT, false, 0);
		List<IssueCodesRequest> issues = new ArrayList<>();
		List<CancelCodesRequest> cancels = new ArrayList<>();
		stub.on("POST", "/api/voucher-batches/DV0002/codes/issue", (r, p) -> {
			IssueCodesRequest request = body(r, IssueCodesRequest.class);
			issues.add(request);
			List<VoucherCodeDto> done = new ArrayList<>();
			for (int i = 0; i < b.codes.size(); i++) {
				VoucherCodeDto c = b.codes.get(i);
				boolean hit = request.codeIds() != null && request.codeIds().contains(c.codeId())
						|| request.customerId() != null && done.isEmpty() && c.status() == VoucherCodeStatus.NEW;
				if (hit && c.status() == VoucherCodeStatus.NEW) {
					VoucherCodeDto issued = request.customerId() == null ? withStatus(c, VoucherCodeStatus.ISSUED, null, null)
							: withStatus(c, VoucherCodeStatus.ISSUED, "KH0001", "Trần Thị Bình");
					b.set(i, issued);
					done.add(issued);
				}
			}
			b.event(VoucherAction.ISSUED, "Phát hành " + done.size() + " mã");
			return json(new VoucherCodesResult(done.size(), 0, b.counts(), done));
		});
		stub.on("POST", "/api/voucher-batches/DV0002/codes/cancel", (r, p) -> {
			CancelCodesRequest request = body(r, CancelCodesRequest.class);
			cancels.add(request);
			int from = -1;
			int to = -1;
			for (int i = 0; i < b.codes.size(); i++) {
				if (b.codes.get(i).code().equals(request.fromCode())) {
					from = i;
				}
				if (b.codes.get(i).code().equals(request.toCode())) {
					to = i;
				}
			}
			int affected = 0;
			int skipped = 0;
			for (int i = from; i <= to && i >= 0; i++) {
				if (b.codes.get(i).status() == VoucherCodeStatus.NEW || b.codes.get(i).status() == VoucherCodeStatus.ISSUED) {
					b.set(i, withStatus(b.codes.get(i), VoucherCodeStatus.CANCELLED, null, null));
					affected++;
				} else {
					skipped++;
				}
			}
			b.event(VoucherAction.CANCELLED, request.reason());
			return json(new VoucherCodesResult(affected, skipped, b.counts(), List.of()));
		});
		stub.on("GET", "/api/customers", (r, p) -> "0901234567".equals(r.param("phone"))
				? json(new CustomerDto("KH0001", "Trần Thị Bình", "0901234567", 120, CustomerRank.SILVER, false, null,
						null, null))
				: problem(404, "CUSTOMER_NOT_FOUND", "Không có khách"));
		try (TestStage window = TestStage.show(VouchersView::new)) {
			ui.robot().targetWindow(window.stage());
			VouchersView view = window.content();
			open(view, "DV0002");
			assertEquals("0", ui.text("#voucher-total"));
			Fx.waitUntil("chưa kích hoạt thì chưa phát hành", () -> ui.find("#codes-issue").isDisabled());

			// Sinh mã: kiểm tra số lượng trên máy
			ui.click("#codes-generate");
			ui.type("#generate-quantity", "mười");
			ui.click("#form-ok");
			ui.waitFieldError("#generate-quantity", "Số mã phải là số nguyên");
			ui.type("#generate-quantity", "5");
			ui.click("#form-ok");
			waitToast("Đã sinh 5 mã cho đợt DV0002");
			TableView<VoucherCodeDto> generated = codes();
			Fx.waitUntil("5 mã", () -> "5".equals(ui.text("#voucher-total")) && generated.getItems().size() == 5);

			ui.click("#action-kich-hoat");
			Fx.waitUntil("hỏi kích hoạt", () -> ui.dialogText("Sau khi kích hoạt mới phát hành được mã"));
			ui.dialogButton("Kích hoạt");
			waitToast("Đã kích hoạt đợt DV0002");
			Fx.waitUntil("đợt đang chạy", () -> Formats.label(VoucherBatchStatus.ACTIVE).equals(ui.text("#voucher-status")));

			// Phát hành hai mã đang chọn
			Fx.waitUntil("nút phát hành bật", () -> !ui.find("#codes-issue").isDisabled());
			Fx.run(() -> codes().getSelectionModel().selectIndices(0, 1));
			ui.click("#codes-issue");
			Fx.waitUntil("thẻ phát hành", () -> view.panel().tabs().getSelectionModel().getSelectedIndex() == 1
					&& ((RadioButton) ui.find("#issue-selected")).isSelected());
			assertEquals("Các mã đang chọn ở thẻ Mã (2 mã)", Fx.call(() -> ((RadioButton) ui.find("#issue-selected")).getText()));
			ui.click("#issue-submit");
			Fx.waitUntil("hỏi phát hành", () -> ui.dialogText("Phát hành 2 mã đang chọn?"));
			ui.dialogButton("Phát hành");
			waitToast("Đã phát hành 2 mã");
			assertEquals(List.of(1L, 2L), issues.get(0).codeIds());
			try {
				Fx.waitUntil("đếm lại", () -> "2".equals(ui.text("#voucher-issued"))
						&& "3".equals(ui.text("#voucher-unissued")));
			} catch (AssertionError e) {
				throw new AssertionError(e.getMessage() + " issued=" + ui.text("#voucher-issued") + " unissued="
						+ ui.text("#voucher-unissued") + " toasts=" + Fx.call(com.omegabook.fx.ui.Toasts::visible)
						+ " requests=" + stub.requests().stream().map(r -> r.method() + " " + r.path()).toList(), e);
			}

			// Huỷ một khoảng mã (lựa chọn đã bỏ sau khi phát hành)
			tab(view, 0);
			String from = b.codes.get(1).code();
			String to = b.codes.get(2).code();
			ui.click("#codes-cancel");
			ui.waitFor("#cancel-reason");
			assertTrue(Fx.call(() -> ((RadioButton) ui.find("#cancel-range")).isSelected()), "không chọn mã nào");
			ui.type("#cancel-from", from);
			ui.type("#cancel-to", to);
			ui.click("#form-ok");
			ui.waitFieldError("#cancel-reason", "Vui lòng nhập lí do huỷ");
			ui.type("#cancel-reason", "Mất xấp phiếu");
			ui.click("#form-ok");
			Fx.waitUntil("hỏi huỷ", () -> ui.dialogText("Huỷ các mã từ " + from + " đến " + to + "?"));
			ui.dialogButton("Huỷ mã");
			waitToast("Đã huỷ 2 mã");
			assertEquals("Mất xấp phiếu", cancels.get(0).reason());
			assertTrue(cancels.get(0).codeIds() == null || cancels.get(0).codeIds().isEmpty());
			Fx.waitUntil("thanh tiến độ cập nhật", () -> "1".equals(ui.text("#voucher-issued")));

			// Phát hành cho một khách tìm theo số điện thoại
			tab(view, 1);
			ui.click("#issue-customer");
			ui.click("#issue-submit");
			ui.waitFieldError("#issue-phone", "Hãy tìm khách hàng theo số điện thoại");
			ui.enter("#issue-phone", "0909999999");
			Fx.waitUntil("không thấy khách", () -> "Không có khách hàng có số 0909999999".equals(ui.text("#issue-customer-label")));
			ui.enter("#issue-phone", "0901 234 567");
			Fx.waitUntil("thấy khách", () -> ui.text("#issue-customer-label").startsWith("KH0001 - Trần Thị Bình"));
			ui.type("#issue-note", "Tặng khách hội sách");
			ui.click("#issue-submit");
			waitToast("Đã phát hành 1 mã");
			assertEquals("KH0001", issues.get(1).customerId());
			assertEquals("Tặng khách hội sách", issues.get(1).note());
			Fx.waitUntil("hiện mã của khách", () -> b.codes.get(3).code().equals(ui.text("#issue-code")));

			// Lịch sử đợt
			tab(view, 3);
			Fx.waitUntil("lịch sử", () -> ui.present("#voucher-events")
					&& PromoUi.hasText((Parent) ui.find("#voucher-events"), "Sinh 5 mã")
					&& PromoUi.hasText((Parent) ui.find("#voucher-events"), "Mất xấp phiếu"));
		}
	}

	@Test
	void customerBoundBatchOnlyIssuesToCustomers() {
		stub.install(Permission.VOUCHER_MANAGE, Permission.VOUCHER_EXPORT);
		put("DV0003", VoucherBatchStatus.ACTIVE, true, 3);
		try (TestStage window = TestStage.show(VouchersView::new)) {
			ui.robot().targetWindow(window.stage());
			VouchersView view = window.content();
			open(view, "DV0003");
			Fx.run(() -> codes().getSelectionModel().selectIndices(0, 1));
			tab(view, 1);
			Fx.waitUntil("chỉ cho khách", () -> ((RadioButton) ui.find("#issue-customer")).isSelected()
					&& ui.find("#issue-all").isDisabled() && ui.find("#issue-range").isDisabled()
					&& ui.find("#issue-selected").isDisabled());
		}
	}

	// ---------------------------------------------------------------- nhập mã

	private static Path excel(Path file, String... codes) throws Exception {
		try (XSSFWorkbook workbook = new XSSFWorkbook(); OutputStream out = Files.newOutputStream(file)) {
			Sheet sheet = workbook.createSheet("Mã voucher");
			sheet.createRow(0).createCell(0).setCellValue("Mã");
			for (int i = 0; i < codes.length; i++) {
				sheet.createRow(i + 1).createCell(0).setCellValue(codes[i]);
			}
			workbook.write(out);
		}
		return file;
	}

	@SuppressWarnings("unchecked")
	private List<String> problems() {
		Node list = ui.find("#import-problems");
		if (list == null) {
			return List.of();
		}
		return javafx.application.Platform.isFxApplicationThread() ? List.copyOf(((ListView<String>) list).getItems())
				: Fx.call(() -> List.copyOf(((ListView<String>) list).getItems()));
	}

	@Test
	void importCodesShowsFileAndServerProblems(@TempDir Path folder) throws Exception {
		stub.install(Permission.VOUCHER_MANAGE, Permission.VOUCHER_EXPORT);
		Batch b = put("DV0005", VoucherBatchStatus.DRAFT, false, 0);
		AtomicInteger imports = new AtomicInteger();
		List<String> sent = new ArrayList<>();
		stub.on("POST", "/api/voucher-batches/DV0005/codes/import", (r, p) -> {
			PromoStub.JSON.readTree(r.body()).get("codes").forEach(n -> sent.add(n.asString()));
			if (imports.incrementAndGet() == 1) {
				return problem(400, "VALIDATION_FAILED", "Có mã không nhập được",
						Map.of("codes[1]", "Mã đã có trong hệ thống"));
			}
			for (String c : List.of("ABCD1234", "EFGH5678", "KLMN9012")) {
				b.codes.add(code(b.codes.size() + 1, VoucherCodes.format(c, VoucherCodeSource.IMPORTED),
						VoucherCodeSource.IMPORTED, VoucherCodeStatus.NEW));
			}
			return json(new VoucherCodesResult(3, 0, b.counts(), List.of()));
		});
		saveFile.set(folder.resolve("x.xlsx"));
		try (TestStage window = TestStage.show(VouchersView::new)) {
			ui.robot().targetWindow(window.stage());
			VouchersView view = window.content();
			open(view, "DV0005");
			ui.click("#codes-import");
			ui.waitFor("#import-choose");
			ui.click("#import-template");
			waitToast("Đã lưu file mẫu MauNhapMaVoucher.xlsx");
			assertTrue(Files.size(folder.resolve("MauNhapMaVoucher.xlsx")) > 0);

			ui.click("#form-ok");
			Fx.waitUntil("chưa chọn file", () -> "Hãy chọn file Excel chứa mã cần nhập".equals(ui.text("#form-error")));

			openFile.set(excel(folder.resolve("loi.xlsx"), "SP0001", "ABCD1234", "abcd-1234"));
			ui.click("#import-choose");
			Fx.waitUntil("lỗi trong file", () -> ui.text("#import-summary") != null
					&& ui.text("#import-summary").startsWith("File có lỗi"));
			List<String> problems = problems();
			assertTrue(problems.stream().anyMatch(s -> s.startsWith("Dòng 2 (SP0001)")), problems.toString());
			assertTrue(problems.stream().anyMatch(s -> s.contains("Trùng với mã ở dòng 3")), problems.toString());
			ui.click("#form-ok");
			Fx.waitUntil("không nhập file lỗi", () -> ui.text("#form-error").startsWith("File có lỗi"));
			assertEquals(0, imports.get());

			openFile.set(excel(folder.resolve("dung.xlsx"), "ABCD1234", "EFGH5678", "KLMN9012"));
			ui.click("#import-choose");
			Fx.waitUntil("file đúng", () -> "3 mã hợp lệ, sẵn sàng nhập".equals(ui.text("#import-summary")));
			ui.click("#form-ok");
			Fx.waitUntil("hỏi nhập", () -> ui.dialogText("Nhập 3 mã từ file dung.xlsx vào đợt DV0005?"));
			ui.dialogButton("Nhập mã");
			Fx.waitUntil("lỗi server theo dòng", () -> problems().contains("Dòng 3: Mã đã có trong hệ thống"));
			assertTrue(PromoUi.dialogOpen());

			ui.click("#form-ok");
			ui.dialogButton("Nhập mã");
			waitToast("Đã nhập 3 mã vào đợt DV0005");
			assertEquals(List.of("ABCD1234", "EFGH5678", "KLMN9012"), sent.subList(3, 6));
			Fx.waitUntil("đợt có 3 mã", () -> "3".equals(ui.text("#voucher-total")));
		}
	}

	// ---------------------------------------------------------------- xuất, in, tra mã, mở khoá

	@Test
	void exportPrintLookupAndUnlock(@TempDir Path folder) throws Exception {
		stub.install(Permission.VOUCHER_MANAGE, Permission.VOUCHER_EXPORT);
		Batch b = put("DV0004", VoucherBatchStatus.ACTIVE, false, 3);
		b.set(1, withStatus(b.codes.get(1), VoucherCodeStatus.ISSUED, null, null));
		b.set(2, withStatus(b.codes.get(2), VoucherCodeStatus.USED, null, null));
		stub.on("GET", "/api/voucher-batches/DV0004/codes/export", (r, p) -> {
			b.event(VoucherAction.EXPORTED, "Xuất " + b.codes.size() + " mã");
			return json(new VoucherExportDto(b.detail(), b.codes, LocalDateTime.now()));
		});
		String used = b.codes.get(2).code();
		stub.on("GET", "/api/voucher-codes/(.+)", (r, p) -> VoucherCodes.normalize(p.group(1))
				.equals(VoucherCodes.normalize(used))
						? json(new VoucherLookupDto(b.codes.get(2), b.detail(),
								List.of(new VoucherRedemptionDto("HD0001", LocalDateTime.of(2026, 12, 5, 10, 0), "CH01",
										"Omega Quận 1", "NV0001", "Nguyễn Văn An", 50000, null, null)),
								List.of(new VoucherEventDto(1, LocalDateTime.of(2026, 12, 1, 9, 0),
										VoucherAction.GENERATED, "NV0001", "Nguyễn Văn An", "CH01", null, "Sinh mã"))))
						: problem(404, "VOUCHER_CODE_NOT_FOUND", "Không có mã này"));
		List<VoucherEntryLockDto> locks = new CopyOnWriteArrayList<>(List.of(new VoucherEntryLockDto("NV0002",
				"Lê Văn Cường", "CH01", 5, true, LocalDateTime.now().plusMinutes(10),
				List.of(new VoucherFailedAttemptDto(LocalDateTime.now(), "CH01", "ABCD", VoucherRejectReason.NOT_FOUND)))));
		stub.on("GET", "/api/voucher-entry-locks", (r, p) -> json(locks));
		stub.on("POST", "/api/voucher-codes/unlock", (r, p) -> {
			locks.clear();
			return json(new VoucherUnlockResult("NV0002", "Lê Văn Cường", 5));
		});
		saveFile.set(folder.resolve("x.xlsx"));
		pdfFile.set(folder.resolve("phieu"));
		try (TestStage window = TestStage.show(VouchersView::new)) {
			ui.robot().targetWindow(window.stage());
			VouchersView view = window.content();
			open(view, "DV0004");
			TableView<VoucherCodeDto> codeTable = codes();
			Fx.waitUntil("3 mã", () -> codeTable.getItems().size() == 3);

			ui.click("#codes-export");
			waitToast("Đã xuất 3 mã ra Voucher_DV0004.xlsx");
			assertTrue(Files.size(folder.resolve("Voucher_DV0004.xlsx")) > 0);

			ui.click("#codes-print");
			Fx.waitUntil("hỏi in", () -> ui.dialogText("In 2 phiếu (mọi mã chưa dùng của đợt), 1 trang A4?"));
			ui.dialogButton("In phiếu");
			waitToast("Đã tạo file phiếu phieu.pdf");
			assertTrue(Files.size(folder.resolve("phieu.pdf")) > 0);
			Fx.waitUntil("nút bật lại", () -> !ui.find("#codes-print").isDisabled());

			// Chỉ in mã đã chọn còn dùng được
			Fx.run(() -> codes().getSelectionModel().select(2));
			ui.click("#codes-print");
			waitToast("Các mã đang chọn đã dùng, hết hạn hoặc đã huỷ");

			// Tra mã
			ui.click("#action-tra-ma");
			ui.waitFor("#lookup-input");
			ui.enter("#lookup-input", "SP0001");
			Fx.waitUntil("báo dạng mã sản phẩm", () -> VoucherCodes.checkInput("SP0001").message()
					.equals(ui.text("#lookup-error")));
			ui.enter("#lookup-input", VoucherCodes.normalize(used).toLowerCase());
			Fx.waitUntil("kết quả tra", () -> used.equals(ui.text("#lookup-code")));
			assertEquals(Formats.label(VoucherCodeStatus.USED), ui.text("#lookup-status"));
			Fx.waitUntil("dòng thời gian", () -> PromoUi.hasText((Parent) ui.find("#lookup-history"), "Dùng ở hoá đơn HD0001")
					&& PromoUi.hasText((Parent) ui.find("#lookup-history"), "Sinh mã"));
			ui.dialogButton("Đóng");
			Fx.waitUntil("đóng tra mã", () -> !PromoUi.dialogOpen());

			// Mở khoá ô voucher
			ui.click("#action-mo-khoa-nhap-voucher");
			TableView<VoucherEntryLockDto> table = ui.table("#unlock-table");
			Fx.waitUntil("danh sách khoá", () -> table.getItems().size() == 1);
			assertTrue(Fx.call(() -> ui.find("#unlock-submit").isDisabled()), "chưa chọn nhân viên");
			Fx.run(() -> table.getSelectionModel().select(0));
			ui.click("#unlock-submit");
			ui.dialogButton("Mở khoá");
			waitToast("Đã mở khoá ô voucher cho NV0002 - Lê Văn Cường (xoá 5 lần nhập sai)");
			Fx.waitUntil("tải lại", () -> table.getItems().isEmpty()
					&& "Không có nhân viên nào đang bị đếm lần nhập sai".equals(ui.text("#unlock-status")));
			assertEquals(1, stub.requests("POST", "/api/voucher-codes/unlock").size());
		}
	}

	// ---------------------------------------------------------------- quyền

	@Test
	void permissionGating() {
		Batch b = put("DV0006", VoucherBatchStatus.ACTIVE, false, 2);
		b.manageable = false;
		stub.install(Permission.VOUCHER_EXPORT);
		try (TestStage window = TestStage.show(VouchersView::new)) {
			ui.robot().targetWindow(window.stage());
			VouchersView view = window.content();
			open(view, "DV0006");
			assertFalse(ui.present("#action-them-dot"));
			assertFalse(ui.present("#action-tra-ma"));
			assertFalse(ui.present("#action-mo-khoa-nhap-voucher"));
			assertFalse(ui.present("#action-dung"));
			Fx.waitUntil("nút theo quyền", () -> ui.find("#codes-generate").isDisabled()
					&& ui.find("#codes-cancel").isDisabled() && !ui.find("#codes-export").isDisabled()
					&& ui.present("#codes-hint"));
			tab(view, 1);
			Fx.waitUntil("không phát hành được", () -> ui.find("#issue-submit").isDisabled());
		}
		PromoUi.closeOwnedWindows();
		b.manageable = true;
		b.exportable = false;
		stub.install(Permission.VOUCHER_MANAGE);
		try (TestStage window = TestStage.show(VouchersView::new)) {
			ui.robot().targetWindow(window.stage());
			VouchersView view = window.content();
			open(view, "DV0006");
			Fx.waitUntil("không xuất được", () -> ui.find("#codes-export").isDisabled()
					&& ui.find("#codes-print").isDisabled() && !ui.find("#codes-generate").isDisabled());
			assertTrue(ui.present("#action-dung"));
			assertTrue(Fx.call(() -> view.panel().tabs() instanceof TabPane));
		}
	}
}
