package com.omegabook.fx.screens.promotions.program;

import static com.omegabook.fx.screens.promotions.PromoStub.json;
import static com.omegabook.fx.screens.promotions.PromoStub.page;
import static com.omegabook.fx.screens.promotions.PromoStub.problem;
import static com.omegabook.fx.screens.promotions.PromoUi.waitToast;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.omegabook.common.dto.auth.AccessDto;
import com.omegabook.common.dto.catalog.ProductDto;
import com.omegabook.common.dto.catalog.PromotionDto;
import com.omegabook.common.dto.inventory.StoreDto;
import com.omegabook.common.dto.promotion.PromotionDetailDto;
import com.omegabook.common.dto.promotion.PromotionLogDto;
import com.omegabook.common.dto.promotion.PromotionProductDto;
import com.omegabook.common.dto.promotion.PromotionRequest;
import com.omegabook.common.dto.promotion.PromotionSummaryDto;
import com.omegabook.common.dto.promotion.PromotionWarningDto;
import com.omegabook.common.enums.DiscountType;
import com.omegabook.common.enums.Permission;
import com.omegabook.common.enums.ProductKind;
import com.omegabook.common.enums.PromotionAction;
import com.omegabook.common.enums.PromotionKind;
import com.omegabook.common.enums.PromotionStatus;
import com.omegabook.fx.screens.promotions.PromoStub;
import com.omegabook.fx.screens.promotions.PromoUi;
import com.omegabook.fx.testing.Fx;
import com.omegabook.fx.testing.StubServer;
import com.omegabook.fx.testing.TestStage;


/**
 * Khuyến mãi với máy chủ giả: tạo khuyến mãi sản phẩm (lỗi trên máy và lỗi server hiện dưới ô, câu xem trước), sửa
 * chương trình đang chạy (chỉ đổi được vài ô), kích hoạt, dừng, xoá nháp, lịch sử, quyền.
 */
class PromotionsViewTest {

	static final LocalDate TODAY = LocalDate.now();
	static final StoreDto HOME = new StoreDto("CH01", "Omega Quận 1", "1 Lê Lợi");
	static final StoreDto OTHER = new StoreDto("CH02", "Omega Thủ Đức", "2 Võ Văn Ngân");

	private final PromoUi ui = new PromoUi();
	private final Map<String, PromotionDetailDto> data = new LinkedHashMap<>();
	private PromoStub stub;

	@BeforeAll
	static void toolkit() {
		Fx.start();
	}

	@BeforeEach
	void server() throws Exception {
		stub = new PromoStub();
		stub.on("GET", "/api/stores", (r, p) -> json(List.of(HOME)));
		stub.on("GET", "/api/promotions", (r, p) -> json(page(summaries(r), r)));
		stub.on("GET", "/api/promotions/([^/]+)", (r, p) -> data.containsKey(p.group(1)) ? json(data.get(p.group(1)))
				: problem(404, "PROMOTION_NOT_FOUND", "Không có chương trình " + p.group(1)));
		stub.on("GET", "/api/products/lookup", (r, p) -> switch (r.param("code").toUpperCase()) {
		case "SP01" -> json(book("SP01", "Mắt biếc", 100000));
		case "SP02" -> json(book("SP02", "Tôi thấy hoa vàng", 90000));
		default -> problem(404, "PRODUCT_NOT_FOUND", "Không tìm thấy sản phẩm " + r.param("code"));
		});
	}

	@AfterEach
	void stop() {
		stub.close();
		PromoUi.closeOwnedWindows();
	}

	private List<PromotionSummaryDto> summaries(PromoStub.Request r) {
		return data.values().stream()
				.filter(d -> r.param("status") == null || d.status().name().equals(r.param("status")))
				.filter(d -> r.param("kind") == null || d.promotion().kind().name().equals(r.param("kind")))
				.map(d -> new PromotionSummaryDto(d.promotion(), d.status(), d.allStores(),
						d.stores().stream().map(StoreDto::name).toList(), d.products().size()))
				.toList();
	}

	static ProductDto book(String id, String name, double price) {
		return new ProductDto(id, name, ProductKind.BOOK, price, 5, 10, 10, price * 0.6, false, List.of(), null, null,
				"978" + id, null);
	}

	static PromotionDetailDto detail(String id, PromotionKind kind, PromotionStatus status, boolean allStores,
			List<StoreDto> stores, List<PromotionWarningDto> warnings) {
		PromotionDto p = kind == PromotionKind.ORDER
				? new PromotionDto(id, "Giáng sinh an lành", kind, DiscountType.PERCENT, 10, 50000.0, 300000, false,
						null, false, false, TODAY.minusDays(2), TODAY.plusDays(10))
				: new PromotionDto(id, "Tuần lễ sách", kind, DiscountType.PERCENT, 20, null, 0, false, null, false,
						false, TODAY.plusDays(1), TODAY.plusDays(7));
		List<PromotionProductDto> products = kind == PromotionKind.PRODUCT
				? List.of(new PromotionProductDto("SP01", "Mắt biếc", 100000, 80000, 60000.0))
				: List.of();
		List<PromotionLogDto> history = List.of(
				new PromotionLogDto(LocalDateTime.of(2026, 12, 2, 9, 0), "NV0001", "Nguyễn Văn An",
						PromotionAction.ACTIVATED, null),
				new PromotionLogDto(LocalDateTime.of(2026, 12, 1, 9, 0), "NV0001", "Nguyễn Văn An",
						PromotionAction.CREATED, "Tạo chương trình"));
		return new PromotionDetailDto(p, "Mô tả", status, allStores, stores, products, null, null, null, warnings,
				history);
	}

	private static PromotionDetailDto with(PromotionDetailDto d, PromotionStatus status, String name) {
		PromotionDto p = d.promotion();
		PromotionDto renamed = new PromotionDto(p.promotionId(), name, p.kind(), p.discountType(), p.discount(),
				p.maxDiscount(), p.minSubtotal(), p.membersOnly(), p.minimumRank(), p.excludeDiscountedItems(),
				p.allowReturns(), p.startedDate(), p.endedDate());
		return new PromotionDetailDto(renamed, d.description(), status, d.allStores(), d.stores(), d.products(),
				status == PromotionStatus.STOPPED ? LocalDateTime.now() : null,
				status == PromotionStatus.STOPPED ? "Nguyễn Văn An" : null,
				status == PromotionStatus.STOPPED ? "Hết hàng" : null, d.warnings(), d.history());
	}

	private static <T> T body(PromoStub.Request request, Class<T> type) {
		return PromoStub.JSON.readValue(request.body(), type);
	}

	private void open(PromotionsView view, String id) {
		ui.open(view, (PromotionSummaryDto s) -> s.promotion().promotionId().equals(id));
		ui.waitFor("#promo-hero-title");
	}

	// ---------------------------------------------------------------- tạo

	@Test
	void createProductPromotionShowsLocalAndServerErrorsUnderFields() {
		stub.install(Permission.PROMOTION_MANAGE);
		AtomicInteger posts = new AtomicInteger();
		List<PromotionRequest> sent = new ArrayList<>();
		stub.on("POST", "/api/promotions", (r, p) -> {
			PromotionRequest request = body(r, PromotionRequest.class);
			sent.add(request);
			if (posts.incrementAndGet() == 1) {
				return problem(400, "VALIDATION_FAILED", "Dữ liệu không hợp lệ",
						Map.of("endedDate", "Ngày kết thúc không được trước hôm nay"));
			}
			PromotionDetailDto created = detail("KM0001", PromotionKind.PRODUCT, PromotionStatus.DRAFT, true,
					List.of(), List.of());
			data.put("KM0001", created);
			return json(created);
		});
		try (TestStage window = TestStage.show(PromotionsView::new)) {
			ui.robot().targetWindow(window.stage());
			PromotionsView view = window.content();
			Fx.waitUntil("tải xong", () -> !view.loadingProperty().get());
			ui.click("#action-khuyen-mai-san-pham");
			ui.waitFor("#promo-name");
			assertTrue(Fx.call(() -> ((javafx.scene.control.RadioButton) ui.find("#stores-all")).isSelected()),
					"có quyền ở mọi cửa hàng thì mặc định toàn chuỗi");

			// Lỗi trên máy hiện dưới từng ô, chưa gọi server
			ui.click("#form-ok");
			ui.waitFieldError("#promo-name", "Vui lòng nhập tên chương trình");
			assertEquals("Mức giảm phải là số lớn hơn 0", ui.fieldError("#promo-discount"));
			Fx.waitUntil("lỗi sản phẩm", () -> "Hãy thêm sản phẩm cho chương trình".equals(ui.text("#promo-product-error")));
			assertEquals(0, posts.get());

			ui.type("#promo-name", "Tuần lễ sách");
			ui.type("#promo-discount", "10");
			ui.enter("#promo-product-code", "SP01");
			Fx.waitUntil("thêm sản phẩm", () -> ui.<Object>table("#promo-products").getItems().size() == 1);
			ui.enter("#promo-product-code", "sp01");
			ui.waitFieldError("#promo-product-code", "Sản phẩm sp01 đã có trong danh sách");
			ui.enter("#promo-product-code", "SP99");
			ui.waitFieldError("#promo-product-code", "Không tìm thấy sản phẩm SP99");
			Fx.waitUntil("câu xem trước", () -> "Giảm 10% giá bán cho 1 sản phẩm trên toàn chuỗi"
					.equals(ui.text("#promo-preview")));

			// Lỗi server gắn đúng ô
			ui.click("#form-ok");
			ui.waitFieldError("#promo-end", "Ngày kết thúc không được trước hôm nay");
			Fx.waitUntil("banner lỗi", () -> ui.present("#form-error"));
			assertTrue(PromoUi.dialogOpen(), "hộp thoại vẫn mở khi server báo lỗi");

			ui.click("#form-ok");
			waitToast("Đã lưu nháp chương trình KM0001");
			Fx.waitUntil("đóng hộp thoại", () -> !PromoUi.dialogOpen());
			PromotionRequest request = sent.get(1);
			assertEquals("Tuần lễ sách", request.name());
			assertEquals(PromotionKind.PRODUCT, request.kind());
			assertEquals(DiscountType.PERCENT, request.discountType());
			assertEquals(10.0, request.discount());
			assertEquals(List.of("SP01"), request.productIds());
			assertEquals(List.of(), request.storeIds());
			assertEquals(TODAY, request.startedDate());
			assertEquals(TODAY.plusDays(7), request.endedDate());
			Fx.waitUntil("danh sách có chương trình mới", () -> view.table().getItems().size() == 1);
		}
	}

	@Test
	void createOrderPromotionPreviewAndStoreChoice() {
		AccessDto access = new AccessDto(false, StubServer.STORE, java.util.Set.of(),
				Map.of("CH01", java.util.Set.of(Permission.PROMOTION_MANAGE)));
		stub.install(access);
		stub.on("GET", "/api/stores", (r, p) -> json(List.of(HOME, OTHER)));
		List<PromotionRequest> sent = new ArrayList<>();
		stub.on("POST", "/api/promotions", (r, p) -> {
			sent.add(body(r, PromotionRequest.class));
			PromotionDetailDto created = detail("KM0003", PromotionKind.ORDER, PromotionStatus.DRAFT, false,
					List.of(HOME), List.of());
			data.put("KM0003", created);
			return json(created);
		});
		try (TestStage window = TestStage.show(PromotionsView::new)) {
			ui.robot().targetWindow(window.stage());
			ui.click("#action-khuyen-mai-hoa-don");
			ui.waitFor("#promo-min");
			assertTrue(Fx.call(() -> ui.find("#stores-all").isDisabled()), "không có quyền mọi cửa hàng");
			assertTrue(Fx.call(() -> ((javafx.scene.control.CheckBox) ui.find("#store-ch01")).isSelected()));
			assertTrue(Fx.call(() -> ui.find("#store-ch02").isDisabled()));
			ui.type("#promo-name", "Giáng sinh");
			ui.type("#promo-discount", "10");
			ui.type("#promo-max", "50.000");
			ui.type("#promo-min", "300.000");
			Fx.waitUntil("câu xem trước", () -> ("Giảm 10% tối đa " + com.omegabook.client.format.Formats.money(50000)
					+ " cho đơn từ " + com.omegabook.client.format.Formats.money(300000) + " tại Omega Quận 1")
					.equals(ui.text("#promo-preview")));
			ui.click("#form-ok");
			waitToast("Đã lưu nháp chương trình KM0003");
			assertEquals(List.of("CH01"), sent.get(0).storeIds());
			assertEquals(50000.0, sent.get(0).maxDiscount());
			assertEquals(300000.0, sent.get(0).minSubtotal());
		}
	}

	// ---------------------------------------------------------------- sửa, dừng, lịch sử

	@Test
	void runningPromotionEditsOnlyAllowedFieldsThenStops() {
		stub.install(Permission.PROMOTION_MANAGE);
		data.put("KM0002", detail("KM0002", PromotionKind.ORDER, PromotionStatus.RUNNING, false, List.of(HOME),
				List.of()));
		List<PromotionRequest> updates = new ArrayList<>();
		List<String> stops = new ArrayList<>();
		stub.on("PUT", "/api/promotions/KM0002", (r, p) -> {
			PromotionRequest request = body(r, PromotionRequest.class);
			updates.add(request);
			data.put("KM0002", with(data.get("KM0002"), PromotionStatus.RUNNING, request.name()));
			return json(data.get("KM0002"));
		});
		stub.on("POST", "/api/promotions/KM0002/stop", (r, p) -> {
			stops.add(r.text());
			data.put("KM0002", with(data.get("KM0002"), PromotionStatus.STOPPED, data.get("KM0002").promotion().name()));
			return json(data.get("KM0002"));
		});
		try (TestStage window = TestStage.show(PromotionsView::new)) {
			ui.robot().targetWindow(window.stage());
			PromotionsView view = window.content();
			open(view, "KM0002");
			assertEquals("Giảm 10% tối đa " + com.omegabook.client.format.Formats.money(50000) + " cho đơn từ "
					+ com.omegabook.client.format.Formats.money(300000) + " tại Omega Quận 1", ui.text("#promo-summary"));
			assertEquals(com.omegabook.client.format.Formats.label(PromotionStatus.RUNNING), ui.text("#promo-status"));
			Fx.waitUntil("lịch sử", () -> PromoUi.hasText((javafx.scene.Parent) ui.find("#promo-history"), "Kích hoạt")
					&& PromoUi.hasText((javafx.scene.Parent) ui.find("#promo-history"), "Tạo chương trình"));
			assertFalse(ui.present("#action-kich-hoat"), "đang chạy không có nút kích hoạt");
			assertFalse(ui.present("#action-xoa-nhap"));

			ui.click("#action-sua");
			ui.waitFor("#promo-name");
			assertTrue(Fx.call(() -> ui.find("#promo-discount").isDisabled()));
			assertTrue(Fx.call(() -> ui.find("#promo-start").isDisabled()));
			assertFalse(Fx.call(() -> ui.find("#promo-end").isDisabled()));
			ui.type("#promo-name", "Giáng sinh vui vẻ");
			ui.click("#form-ok");
			waitToast("Đã lưu chương trình KM0002");
			assertEquals("Giáng sinh vui vẻ", updates.get(0).name());
			assertEquals(10.0, updates.get(0).discount());
			assertEquals(List.of("CH01"), updates.get(0).storeIds());
			Fx.waitUntil("chi tiết cập nhật", () -> "Giáng sinh vui vẻ".equals(ui.text("#promo-hero-title")));

			ui.click("#action-dung");
			ui.dialogTextArea("Hết hàng");
			ui.dialogButton("Xác nhận");
			waitToast("Đã dừng chương trình KM0002");
			assertTrue(stops.get(0).contains("Hết hàng"));
			Fx.waitUntil("nhãn đã dừng", () -> com.omegabook.client.format.Formats.label(PromotionStatus.STOPPED)
					.equals(ui.text("#promo-status")));
			assertFalse(ui.present("#action-sua"), "chương trình đã dừng không sửa được");
		}
	}

	@Test
	void draftActivatesWithWarningsAndDeletes() {
		stub.install(Permission.PROMOTION_MANAGE);
		data.put("KM0004", detail("KM0004", PromotionKind.PRODUCT, PromotionStatus.DRAFT, true, List.of(),
				List.of(new PromotionWarningDto("BELOW_COST", "SP01", "Mắt biếc", "Giá khuyến mãi dưới giá vốn"))));
		data.put("KM0005", detail("KM0005", PromotionKind.PRODUCT, PromotionStatus.DRAFT, true, List.of(), List.of()));
		stub.on("POST", "/api/promotions/KM0004/activate", (r, p) -> {
			data.put("KM0004", with(data.get("KM0004"), PromotionStatus.SCHEDULED, "Tuần lễ sách"));
			return json(data.get("KM0004"));
		});
		stub.on("DELETE", "/api/promotions/KM0005", (r, p) -> {
			data.remove("KM0005");
			return PromoStub.noContent();
		});
		try (TestStage window = TestStage.show(PromotionsView::new)) {
			ui.robot().targetWindow(window.stage());
			PromotionsView view = window.content();
			open(view, "KM0004");
			Fx.waitUntil("cảnh báo", () -> ui.present("#promo-warnings"));
			assertTrue(Fx.call(() -> ui.<Object>table("#promo-detail-products").getItems().size()) == 1);
			ui.click("#action-kich-hoat");
			Fx.waitUntil("hỏi kích hoạt kèm cảnh báo", () -> ui.dialogText("Dưới giá vốn · SP01 Mắt biếc"));
			ui.dialogButton("Kích hoạt");
			waitToast("Đã kích hoạt chương trình KM0004");
			Fx.waitUntil("trạng thái sắp diễn ra", () -> com.omegabook.client.format.Formats
					.label(PromotionStatus.SCHEDULED).equals(ui.text("#promo-status")));

			// Sau hộp thoại, cú nhấp đầu tiên trên Monocle có thể chỉ kích hoạt cửa sổ: mở lại nếu chưa sang KM0005.
			for (int attempt = 0; attempt < 3 && !Fx.call(() -> ui.present("#action-xoa-nhap")); attempt++) {
				open(view, "KM0005");
				for (int i = 0; i < 50 && !Fx.call(() -> ui.present("#action-xoa-nhap")); i++) {
					Fx.sleep(40);
				}
			}
			Fx.waitUntil("đúng chương trình", () -> ui.present("#action-xoa-nhap"));
			ui.click("#action-xoa-nhap");
			ui.dialogButton("Xoá nháp");
			waitToast("Đã xoá chương trình nháp KM0005");
			Fx.waitUntil("danh sách bỏ dòng", () -> view.table().getItems().size() == 1);
			assertEquals(1, stub.requests("DELETE", "/api/promotions/KM0005").size());
		}
	}

	// ---------------------------------------------------------------- quyền

	@Test
	void permissionGating() {
		data.put("KM0006", detail("KM0006", PromotionKind.ORDER, PromotionStatus.RUNNING, true, List.of(), List.of()));
		data.put("KM0007", detail("KM0007", PromotionKind.ORDER, PromotionStatus.RUNNING, false, List.of(OTHER),
				List.of()));
		// Không có quyền quản lí: chỉ xem
		stub.install();
		try (TestStage window = TestStage.show(PromotionsView::new)) {
			ui.robot().targetWindow(window.stage());
			PromotionsView view = window.content();
			Fx.waitUntil("tải xong", () -> view.table().getItems().size() == 2);
			assertFalse(ui.present("#action-khuyen-mai-san-pham"));
			assertFalse(ui.present("#action-khuyen-mai-hoa-don"));
			open(view, "KM0006");
			assertFalse(ui.present("#action-sua"));
			assertFalse(ui.present("#action-dung"));
		}
		PromoUi.closeOwnedWindows();
		// Quản lí ở CH01: chương trình của CH02 thì nút bị khoá
		stub.install(Permission.PROMOTION_MANAGE);
		stub.on("GET", "/api/stores", (r, p) -> json(List.of(HOME, OTHER)));
		try (TestStage window = TestStage.show(PromotionsView::new)) {
			ui.robot().targetWindow(window.stage());
			PromotionsView view = window.content();
			open(view, "KM0007");
			ui.waitFor("#action-sua");
			Fx.waitUntil("nút sửa bị khoá", () -> ui.find("#action-sua").isDisabled());
			assertTrue(Fx.call(() -> ui.find("#action-dung").isDisabled()));
			open(view, "KM0006");
			Fx.waitUntil("toàn chuỗi cũng cần quyền mọi cửa hàng",
					() -> ui.text("#promo-summary") != null && ui.text("#promo-summary").endsWith("trên toàn chuỗi")
							&& ui.find("#action-sua").isDisabled());
		}
	}
}
