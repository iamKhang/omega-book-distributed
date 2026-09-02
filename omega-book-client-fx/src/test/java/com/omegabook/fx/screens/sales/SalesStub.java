package com.omegabook.fx.screens.sales;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;

import com.omegabook.client.config.ClientConfig;
import com.omegabook.client.session.ClientContext;
import com.omegabook.client.session.RegisterPreference;
import com.omegabook.common.dto.cash.CashCountLine;
import com.omegabook.common.dto.cash.CashSessionDto;
import com.omegabook.common.dto.cash.CashSettingsDto;
import com.omegabook.common.dto.cash.CloseCashSessionRequest;
import com.omegabook.common.dto.cash.OpenCashSessionRequest;
import com.omegabook.common.dto.cash.RegisterDto;
import com.omegabook.common.dto.catalog.CustomerDto;
import com.omegabook.common.dto.catalog.ProductDto;
import com.omegabook.common.dto.common.PageResponse;
import com.omegabook.common.dto.sales.BillDto;
import com.omegabook.common.dto.sales.BillLineDto;
import com.omegabook.common.dto.sales.CartItem;
import com.omegabook.common.dto.sales.CheckoutRequest;
import com.omegabook.common.dto.sales.DraftDto;
import com.omegabook.common.dto.sales.DraftLineDto;
import com.omegabook.common.dto.sales.DraftRequest;
import com.omegabook.common.dto.sales.DraftSummaryDto;
import com.omegabook.common.dto.catalog.PromotionDto;
import com.omegabook.common.dto.sales.PromotionOption;
import com.omegabook.common.dto.sales.QuoteLine;
import com.omegabook.common.dto.sales.QuoteRequest;
import com.omegabook.common.dto.sales.QuoteResponse;
import com.omegabook.common.dto.sales.VoucherApplied;
import com.omegabook.common.enums.CashSessionStatus;
import com.omegabook.common.enums.CustomerRank;
import com.omegabook.common.enums.DiscountType;
import com.omegabook.common.dto.payment.PaymentAttemptDto;
import com.omegabook.common.dto.payment.PaymentProviderDto;
import com.omegabook.common.enums.PaymentAttemptStatus;
import com.omegabook.common.enums.PaymentIssue;
import com.omegabook.common.enums.PaymentMethod;
import com.omegabook.common.enums.PaymentProvider;
import com.omegabook.common.enums.Permission;
import com.omegabook.common.enums.ProductKind;
import com.omegabook.common.enums.PromotionKind;
import com.omegabook.fx.testing.StubServer;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import tools.jackson.databind.json.JsonMapper;

/**
 * Máy chủ giả cho màn hình Bán hàng: sản phẩm, khách, báo giá (khuyến mãi 10% từ 100.000 ₫, voucher), thanh toán,
 * đơn tạm, quầy và ca thu ngân. Tính tiền đơn giản nhưng theo đúng dạng dữ liệu của server thật.
 */
final class SalesStub implements AutoCloseable {

	static final String REGISTER = "Q01";
	static final String VOUCHER_OK = "TET2026";
	static final String VOUCHER_EXPIRED = "HETHAN99";
	static final String VOUCHER_REASON = "Mã voucher đã hết hạn";
	static final String PHONE = "0912345678";
	private static final JsonMapper JSON = JsonMapper.builder().build();

	static final ProductDto BOOK = product("SP001", "Dế Mèn phiêu lưu ký", ProductKind.BOOK, 50_000, 10,
			"8935244812345");
	static final ProductDto PEN = product("SP002", "Bút bi Thiên Long", ProductKind.STATIONERY, 5_000, 3,
			"8934567000011");
	static final ProductDto ALCHEMIST = product("SP003", "Nhà giả kim", ProductKind.BOOK, 80_000, 20, "8935000000033");
	static final List<ProductDto> PRODUCTS = List.of(BOOK, PEN, ALCHEMIST);
	static final CustomerDto MEMBER = new CustomerDto("KH0001", "Trần Thị Bình", PHONE, 1200, CustomerRank.SILVER,
			false, null, null, null);
	static final CustomerDto WALK_IN = new CustomerDto("KH0000", "Khách lẻ", null, 0, CustomerRank.NOTHING, true, null,
			null, null);
	static final PromotionDto PROMOTION = new PromotionDto("KM001", "Giảm 10% hoá đơn từ 100k", PromotionKind.ORDER,
			DiscountType.PERCENT, 10, null, 100_000, false, null, false, true, LocalDate.now(), LocalDate.now());

	private final HttpServer server;
	private final List<String> requests = new CopyOnWriteArrayList<>();
	private final Map<String, DraftDto> drafts = new LinkedHashMap<>();
	private final AtomicInteger orders = new AtomicInteger();
	private volatile String openSessionId;
	/** Thanh toán bị từ chối vì voucher (mã vừa được dùng ở quầy khác). */
	volatile boolean rejectVoucherAtCheckout;
	/** Báo giá chậm lại (ms) để thử thứ tự hàng đợi và báo giá cũ. */
	volatile long quoteDelayMillis;
	/** Server đã cấu hình PayOS, MoMo. */
	volatile boolean gateways;
	/** Cổng báo lỗi khi tạo mã. */
	volatile boolean gatewayDown;
	private final Map<String, Attempt> attempts = new LinkedHashMap<>();
	private final AtomicInteger attemptIds = new AtomicInteger();

	/** Một mã thanh toán của máy giả. */
	static final class Attempt {
		final String id;
		final CheckoutRequest request;
		final double amount;
		volatile PaymentAttemptStatus status = PaymentAttemptStatus.PENDING;
		volatile long secondsLeft = 600;
		volatile BillDto bill;
		volatile PaymentIssue issue;

		Attempt(String id, CheckoutRequest request, double amount) {
			this.id = id;
			this.request = request;
			this.amount = amount;
		}
	}

	SalesStub() throws IOException {
		server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
		server.createContext("/", this::handle);
		server.setExecutor(java.util.concurrent.Executors.newFixedThreadPool(4));
		server.start();
	}

	/** Trỏ client vào máy giả và đăng nhập sẵn (quyền bán hàng, thêm khách). Máy chưa chọn quầy. */
	SalesStub login(Permission... permissions) {
		ClientContext.endSession();
		ClientContext.init(new ClientConfig(URI.create("http://127.0.0.1:" + server.getAddress().getPort())));
		ClientContext.startSession(StubServer.session(StubServer.access(permissions)));
		RegisterPreference.set(StubServer.STORE, null);
		return this;
	}

	SalesStub withOpenSession() {
		openSessionId = "CS0001";
		return this;
	}

	List<String> requests() {
		return requests;
	}

	long count(String methodAndPath) {
		return requests.stream().filter(request -> request.startsWith(methodAndPath)).count();
	}

	String last(String methodAndPath) {
		String found = null;
		for (String request : requests) {
			if (request.startsWith(methodAndPath)) {
				found = request;
			}
		}
		return found;
	}

	boolean sessionOpen() {
		return openSessionId != null;
	}

	synchronized Map<String, DraftDto> drafts() {
		return Map.copyOf(drafts);
	}

	static ProductDto product(String id, String name, ProductKind kind, double price, int stock, String barcode) {
		return new ProductDto(id, name, kind, price, 0, stock, stock, price / 2, false, List.of(), null, null,
				kind == ProductKind.BOOK ? barcode : null, kind == ProductKind.BOOK ? null : barcode);
	}

	private static ProductDto find(String id) {
		return PRODUCTS.stream().filter(product -> product.productId().equalsIgnoreCase(id)).findFirst().orElse(null);
	}

	// ---------------------------------------------------------------- xử lí yêu cầu

	private void handle(HttpExchange exchange) throws IOException {
		String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
		String method = exchange.getRequestMethod();
		String path = exchange.getRequestURI().getPath();
		String query = exchange.getRequestURI().getRawQuery();
		Map<String, String> params = params(query);
		requests.add(method + " " + exchange.getRequestURI() + " " + body);
		try {
			route(exchange, method, path, params, body);
		} catch (RuntimeException e) {
			problem(exchange, 500, "INTERNAL_ERROR", e.toString(), null);
		}
	}

	private void route(HttpExchange exchange, String method, String path, Map<String, String> params, String body)
			throws IOException {
		if (path.equals("/api/products") && method.equals("GET")) {
			String name = params.get("name");
			String id = params.get("id");
			String kind = params.get("kind");
			List<ProductDto> found = PRODUCTS.stream()
					.filter(product -> name == null || product.name().toLowerCase().contains(name.toLowerCase()))
					.filter(product -> id == null || product.productId().startsWith(id))
					.filter(product -> kind == null || product.kind().name().equals(kind)).toList();
			json(exchange, new PageResponse<>(found, 0, found.size(), found.size(), 1));
		} else if (path.equals("/api/products/lookup")) {
			String code = params.getOrDefault("code", "");
			ProductDto product = PRODUCTS.stream()
					.filter(item -> code.equals(item.isbn()) || code.equals(item.barcode())).findFirst().orElse(null);
			if (product == null) {
				problem(exchange, 404, "PRODUCT_NOT_FOUND", "Không tìm thấy sản phẩm", null);
			} else {
				json(exchange, product);
			}
		} else if (path.startsWith("/api/products/")) {
			problem(exchange, 404, "PRODUCT_IMAGE_NOT_FOUND", "Không có ảnh", null);
		} else if (path.equals("/api/customers/default")) {
			json(exchange, WALK_IN);
		} else if (path.equals("/api/customers") && method.equals("GET")) {
			if (PHONE.equals(params.get("phone"))) {
				json(exchange, MEMBER);
			} else {
				problem(exchange, 404, "CUSTOMER_NOT_FOUND", "Không tìm thấy khách hàng", null);
			}
		} else if (path.equals("/api/sales/quote")) {
			sleep(quoteDelayMillis);
			QuoteRequest request = JSON.readValue(body, QuoteRequest.class);
			quote(exchange, request.customerId(), request.items(), request.promotionId(), request.voucherCode());
		} else if (path.equals("/api/sales/checkout")) {
			checkout(exchange, JSON.readValue(body, CheckoutRequest.class));
		} else if (path.equals("/api/payment-providers")) {
			if (!gateways) {
				problem(exchange, 404, "NOT_FOUND", "Server cũ", null);
				return;
			}
			json(exchange, List.of(
					new PaymentProviderDto(PaymentProvider.PAYOS, PaymentMethod.PAYOS, "PayOS", true, false, false, 600),
					new PaymentProviderDto(PaymentProvider.MOMO, PaymentMethod.MOMO, "MoMo", true, true, true, 600)));
		} else if (path.startsWith("/api/payment-attempts")) {
			attempt(exchange, method, path, body);
		} else if (path.equals("/api/sales/drafts/mine") && method.equals("DELETE")) {
			int deleted;
			synchronized (this) {
				deleted = drafts.size();
				drafts.clear();
			}
			json(exchange, Map.of("deleted", deleted));
		} else if (path.equals("/api/sales/drafts")) {
			if (method.equals("GET")) {
				json(exchange, draftSummaries());
			} else {
				DraftDto draft = saveDraft(null, JSON.readValue(body, DraftRequest.class));
				json(exchange, draft);
			}
		} else if (path.startsWith("/api/sales/drafts/")) {
			String id = path.substring("/api/sales/drafts/".length());
			DraftDto existing;
			synchronized (this) {
				existing = drafts.get(id);
			}
			if (existing == null) {
				problem(exchange, 404, "DRAFT_NOT_FOUND", "Không tìm thấy đơn tạm " + id, null);
			} else if (method.equals("GET")) {
				json(exchange, existing);
			} else if (method.equals("PUT")) {
				json(exchange, saveDraft(id, JSON.readValue(body, DraftRequest.class)));
			} else {
				synchronized (this) {
					drafts.remove(id);
				}
				write(exchange, 204, "");
			}
		} else if (path.equals("/api/registers")) {
			json(exchange, List.of(register()));
		} else if (path.startsWith("/api/cash-settings/")) {
			json(exchange, new CashSettingsDto(StubServer.STORE, "Omega Quận 1", 500_000, 10_000));
		} else if (path.equals("/api/cash-sessions") && method.equals("POST")) {
			OpenCashSessionRequest request = JSON.readValue(body, OpenCashSessionRequest.class);
			openSessionId = "CS0002";
			json(exchange, session(openSessionId, total(request.counts()), null, null, null, null));
		} else if (path.endsWith("/close")) {
			CloseCashSessionRequest request = JSON.readValue(body, CloseCashSessionRequest.class);
			double counted = total(request.counts());
			double expected = 1_000_000;
			String id = openSessionId;
			openSessionId = null;
			json(exchange, session(id, 500_000, counted, expected, request.keptFloat(), null));
		} else if (path.endsWith("/explanation")) {
			json(exchange, session("CS0001", 500_000, 995_000.0, 1_000_000.0, 500_000.0, "Thối nhầm"));
		} else {
			problem(exchange, 404, "NOT_FOUND", "Không có " + path, null);
		}
	}

	private RegisterDto register() {
		String session = openSessionId;
		return new RegisterDto(REGISTER, StubServer.STORE, "Omega Quận 1", "Quầy 1", true, session,
				session == null ? null : "NV0001", session == null ? null : "Nguyễn Văn An",
				session == null ? null : LocalDateTime.now().minusHours(2));
	}

	private static CashSessionDto session(String id, double opening, Double counted, Double expected, Double kept,
			String explanation) {
		Double variance = counted == null || expected == null ? null : counted - expected;
		return new CashSessionDto(id, StubServer.STORE, "Omega Quận 1", REGISTER, "Quầy 1",
				counted == null ? CashSessionStatus.OPEN : CashSessionStatus.CLOSED, LocalDate.now(), true,
				LocalDateTime.now(), "NV0001", "Nguyễn Văn An", opening, null, null,
				counted == null ? null : LocalDateTime.now(), counted == null ? null : "NV0001", null, null, null, false,
				expected, counted, variance, kept, counted == null || kept == null ? null : counted - kept, null,
				explanation, variance != null && Math.abs(variance) > 10_000, null, null, null, null, List.of(),
				List.of(), List.of());
	}

	private static double total(List<CashCountLine> lines) {
		return lines.stream().mapToDouble(line -> (double) line.denomination() * line.quantity()).sum();
	}

	record Priced(QuoteResponse response, String errorCode, String detail, String productId,
			Integer available) {
	}

	/** Tính tiền như server (rút gọn). */
	static Priced price(String customerId, List<CartItem> items, String promotionId, String voucherCode) {
		CustomerDto customer = customerId.equals(WALK_IN.customerId()) ? WALK_IN : MEMBER;
		List<QuoteLine> lines = new ArrayList<>();
		double subTotal = 0;
		for (CartItem item : items) {
			ProductDto product = find(item.productId());
			if (product == null) {
				return new Priced(null, "PRODUCT_NOT_FOUND", "Không tìm thấy sản phẩm", item.productId(), null);
			}
			if (item.quantity() > product.storeInventory()) {
				return new Priced(null, "INSUFFICIENT_STOCK", "Không đủ hàng", product.productId(),
						product.storeInventory());
			}
			double unitDiscount = product == ALCHEMIST ? 10_000 : 0;
			double gross = product.price() * item.quantity();
			double discount = unitDiscount * item.quantity();
			lines.add(new QuoteLine(product.productId(), product.name(), item.quantity(), product.price(), 0,
					unitDiscount, gross, discount, gross - discount, product.storeInventory(), null, null, true, 0));
			subTotal += gross - discount;
		}
		List<PromotionOption> available = new ArrayList<>();
		if (!customer.defaultCustomer() && subTotal >= PROMOTION.minSubtotal()) {
			available.add(new PromotionOption(PROMOTION, Math.round(subTotal * 0.1)));
		}
		if (promotionId != null && available.stream().noneMatch(o -> o.promotion().promotionId().equals(promotionId))) {
			return new Priced(null, "PROMOTION_NOT_APPLICABLE", "Khuyến mãi không áp dụng được", null, null);
		}
		PromotionOption applied = available.isEmpty() ? null : available.get(0);
		double orderDiscount = applied == null ? 0 : applied.discountAmount();
		VoucherApplied voucher = null;
		if (voucherCode != null) {
			String code = voucherCode.strip().toUpperCase();
			if (code.equals(VOUCHER_OK)) {
				voucher = new VoucherApplied(VOUCHER_OK, "DV01", "Tết 2026", 20_000, true, "Giảm 20.000 ₫");
			} else if (code.equals(VOUCHER_EXPIRED)) {
				return new Priced(null, "VOUCHER_NOT_APPLICABLE", VOUCHER_REASON, null, null);
			} else {
				return new Priced(null, "VOUCHER_NOT_APPLICABLE", "Mã voucher không tồn tại", null, null);
			}
		}
		double voucherDiscount = voucher == null ? 0 : voucher.discountAmount();
		double totalDue = Math.max(0, subTotal - orderDiscount - voucherDiscount);
		return new Priced(new QuoteResponse(customer, lines, subTotal, applied, orderDiscount, totalDue, available,
				List.of(), voucher, null), null, null, null, null);
	}

	private void quote(HttpExchange exchange, String customerId, List<CartItem> items, String promotionId,
			String voucherCode) throws IOException {
		Priced priced = price(customerId, items, promotionId, voucherCode);
		if (priced.response() == null) {
			fail(exchange, priced);
		} else {
			json(exchange, priced.response());
		}
	}

	private void fail(HttpExchange exchange, Priced priced) throws IOException {
		int status = switch (priced.errorCode()) {
		case "PRODUCT_NOT_FOUND" -> 404;
		case "INSUFFICIENT_STOCK" -> 409;
		default -> 422;
		};
		problem(exchange, status, priced.errorCode(), priced.detail(),
				priced.productId() == null ? null
						: ",\"productId\":\"" + priced.productId() + "\""
								+ (priced.available() == null ? "" : ",\"available\":" + priced.available()));
	}

	private void checkout(HttpExchange exchange, CheckoutRequest request) throws IOException {
		if (request.registerId() == null) {
			problem(exchange, 422, "REGISTER_REQUIRED", "Chưa chọn quầy", null);
			return;
		}
		if (openSessionId == null) {
			problem(exchange, 409, "CASH_SESSION_REQUIRED", "Quầy chưa mở ca", null);
			return;
		}
		if (rejectVoucherAtCheckout && request.voucherCode() != null) {
			problem(exchange, 422, "VOUCHER_NOT_APPLICABLE", "Mã voucher vừa được dùng ở quầy khác", null);
			return;
		}
		Priced priced = price(request.customerId(), request.items(), request.promotionId(), request.voucherCode());
		if (priced.response() == null) {
			fail(exchange, priced);
			return;
		}
		if (request.draftId() != null) {
			synchronized (this) {
				drafts.remove(request.draftId());
			}
		}
		QuoteResponse quote = priced.response();
		String id = "HD" + String.format("%04d", orders.incrementAndGet());
		List<BillLineDto> lines = quote.lines().stream()
				.map(line -> new BillLineDto(line.productId(), line.productName(), line.quantity(), line.unitPrice(),
						line.vat(), line.discountAmount(), line.lineTotal(), null, true))
				.toList();
		double given = request.moneyGiven() == null ? quote.totalDue() : request.moneyGiven();
		json(exchange, new BillDto(id, LocalDateTime.now(), "NV0001", "Nguyễn Văn An", "Omega Quận 1",
				"1 Lê Lợi, Quận 1", quote.customer(), lines, quote.subTotal(), quote.appliedPromotion(),
				quote.orderDiscount(), quote.totalDue(), request.paymentMethod(), given, given - quote.totalDue(),
				(int) (quote.totalDue() / 1000), request.voucherCode(), quote.voucherDiscount()));
	}

	// ---------------------------------------------------------------- thanh toán qua cổng

	synchronized Attempt attempt(String id) {
		return attempts.get(id);
	}

	synchronized Attempt lastAttempt() {
		Attempt last = null;
		for (Attempt attempt : attempts.values()) {
			last = attempt;
		}
		return last;
	}

	/** Khách trả xong: server tạo hoá đơn (như khi webhook tới). */
	void pay(Attempt attempt) {
		attempt.bill = bill(attempt.request, priced(attempt.request).response());
		attempt.status = PaymentAttemptStatus.PAID;
	}

	private Priced priced(CheckoutRequest request) {
		return price(request.customerId(), request.items(), request.promotionId(), request.voucherCode());
	}

	private void attempt(HttpExchange exchange, String method, String path, String body) throws IOException {
		if (path.equals("/api/payment-attempts") && method.equals("POST")) {
			CheckoutRequest request = JSON.readValue(body, CheckoutRequest.class);
			if (openSessionId == null) {
				problem(exchange, 409, "CASH_SESSION_REQUIRED", "Quầy chưa mở ca", null);
				return;
			}
			if (gatewayDown) {
				problem(exchange, 502, "PAYMENT_GATEWAY_ERROR", "Cổng thanh toán không trả lời kịp", null);
				return;
			}
			Priced priced = priced(request);
			if (priced.response() == null) {
				fail(exchange, priced);
				return;
			}
			Attempt attempt;
			synchronized (this) {
				for (Attempt old : attempts.values()) {
					if (old.status == PaymentAttemptStatus.PENDING) {
						old.status = PaymentAttemptStatus.CANCELLED;
					}
				}
				attempt = new Attempt("TT" + String.format("%04d", attemptIds.incrementAndGet()), request,
						priced.response().totalDue());
				attempts.put(attempt.id, attempt);
			}
			write(exchange, 201, JSON.writeValueAsString(dto(attempt)));
			return;
		}
		String rest = path.substring("/api/payment-attempts/".length());
		String id = rest.contains("/") ? rest.substring(0, rest.indexOf('/')) : rest;
		Attempt attempt = attempt(id);
		if (attempt == null) {
			problem(exchange, 404, "PAYMENT_ATTEMPT_NOT_FOUND", "Không có mã " + id, null);
		} else if (rest.endsWith("/cancel")) {
			if (attempt.status == PaymentAttemptStatus.PENDING) {
				attempt.status = PaymentAttemptStatus.CANCELLED;
			} else if (attempt.status != PaymentAttemptStatus.PAID) {
				problem(exchange, 409, "PAYMENT_NOT_PENDING", "Mã không còn chờ", null);
				return;
			}
			json(exchange, dto(attempt));
		} else if (rest.endsWith("/manual-confirm")) {
			if (!body.contains("\"employeeId\":\"NV0002\"")) {
				problem(exchange, 403, "FORBIDDEN", "Cần quản lí xác nhận", null);
				return;
			}
			pay(attempt);
			attempt.issue = PaymentIssue.MANUAL_CONFIRMED;
			json(exchange, dto(attempt));
		} else {
			json(exchange, dto(attempt));
		}
	}

	private static PaymentAttemptDto dto(Attempt attempt) {
		boolean pending = attempt.status == PaymentAttemptStatus.PENDING;
		PaymentProvider provider = attempt.request.paymentMethod().provider();
		return new PaymentAttemptDto(attempt.id, provider, attempt.status, attempt.amount, "OB " + attempt.id,
				pending ? "00020101021238570010A00000072701270006970422011311336666888802"
						+ "08QRIBFTTA53037045405" + (long) attempt.amount + "5802VN62150811OB " + attempt.id + "6304ABCD"
						: null,
				"https://pay.example.test/" + attempt.id, null, LocalDateTime.now(),
				LocalDateTime.now().plusSeconds(attempt.secondsLeft), pending ? attempt.secondsLeft : 0,
				attempt.bill == null ? null : LocalDateTime.now(), attempt.bill == null ? null : attempt.bill.orderId(),
				attempt.bill, attempt.issue, null, provider == PaymentProvider.MOMO);
	}

	private BillDto bill(CheckoutRequest request, QuoteResponse quote) {
		if (request.draftId() != null) {
			synchronized (this) {
				drafts.remove(request.draftId());
			}
		}
		String id = "HD" + String.format("%04d", orders.incrementAndGet());
		List<BillLineDto> lines = quote.lines().stream()
				.map(line -> new BillLineDto(line.productId(), line.productName(), line.quantity(), line.unitPrice(),
						line.vat(), line.discountAmount(), line.lineTotal(), null, true))
				.toList();
		double given = request.moneyGiven() == null ? quote.totalDue() : request.moneyGiven();
		return new BillDto(id, LocalDateTime.now(), "NV0001", "Nguyễn Văn An", "Omega Quận 1", "1 Lê Lợi, Quận 1",
				quote.customer(), lines, quote.subTotal(), quote.appliedPromotion(), quote.orderDiscount(),
				quote.totalDue(), request.paymentMethod(), given, given - quote.totalDue(),
				(int) (quote.totalDue() / 1000), request.voucherCode(), quote.voucherDiscount());
	}

	private synchronized DraftDto saveDraft(String id, DraftRequest request) {
		String draftId = id != null ? id : "HDT" + String.format("%03d", drafts.size() + 1 + orders.get() * 10);
		CustomerDto customer = request.customerId().equals(WALK_IN.customerId()) ? WALK_IN : MEMBER;
		List<DraftLineDto> lines = request.items().stream()
				.map(item -> new DraftLineDto(item.productId(), find(item.productId()).name(), item.quantity()))
				.toList();
		DraftDto draft = new DraftDto(draftId, LocalDateTime.now(), customer, "NV0001", "Nguyễn Văn An", lines,
				request.voucherCode());
		drafts.put(draftId, draft);
		return draft;
	}

	private synchronized List<DraftSummaryDto> draftSummaries() {
		return drafts.values().stream()
				.map(draft -> new DraftSummaryDto(draft.orderId(), draft.createdAt(), draft.customer().customerId(),
						draft.customer().name(), draft.employeeId(), draft.employeeName(),
						draft.lines().stream().mapToInt(DraftLineDto::quantity).sum()))
				.toList();
	}

	// ---------------------------------------------------------------- tiện ích

	private static Map<String, String> params(String query) {
		Map<String, String> result = new LinkedHashMap<>();
		if (query == null) {
			return result;
		}
		for (String pair : query.split("&")) {
			int eq = pair.indexOf('=');
			if (eq > 0) {
				result.put(URLDecoder.decode(pair.substring(0, eq), StandardCharsets.UTF_8),
						URLDecoder.decode(pair.substring(eq + 1), StandardCharsets.UTF_8));
			}
		}
		return result;
	}

	private static void sleep(long millis) {
		if (millis <= 0) {
			return;
		}
		try {
			Thread.sleep(millis);
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
		}
	}

	private static void json(HttpExchange exchange, Object value) throws IOException {
		write(exchange, 200, JSON.writeValueAsString(value));
	}

	private static void problem(HttpExchange exchange, int status, String code, String detail, String extra)
			throws IOException {
		write(exchange, status, "{\"title\":\"Lỗi\",\"status\":" + status + ",\"detail\":\"" + detail
				+ "\",\"code\":\"" + code + "\"" + (extra == null ? "" : extra) + "}");
	}

	private static void write(HttpExchange exchange, int status, String body) throws IOException {
		byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
		exchange.getResponseHeaders().add("Content-Type",
				status >= 400 ? "application/problem+json" : "application/json");
		exchange.sendResponseHeaders(status, bytes.length == 0 ? -1 : bytes.length);
		try (OutputStream out = exchange.getResponseBody()) {
			out.write(bytes);
		}
	}

	@Override
	public void close() {
		server.stop(0);
	}
}
