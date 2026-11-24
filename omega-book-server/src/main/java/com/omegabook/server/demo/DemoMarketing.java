package com.omegabook.server.demo;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;

import com.omegabook.common.dto.promotion.PromotionDetailDto;
import com.omegabook.common.dto.promotion.PromotionRequest;
import com.omegabook.common.dto.voucher.CancelCodesRequest;
import com.omegabook.common.dto.voucher.IssueCodesRequest;
import com.omegabook.common.dto.voucher.VoucherBatchDetailDto;
import com.omegabook.common.dto.voucher.VoucherBatchRequest;
import com.omegabook.common.enums.BookCategory;
import com.omegabook.common.enums.CustomerRank;
import com.omegabook.common.enums.DiscountType;
import com.omegabook.common.enums.PromotionKind;
import com.omegabook.common.enums.StationeryType;
import com.omegabook.server.demo.DemoWorld.Item;
import com.omegabook.server.demo.DemoWorld.Member;
import com.omegabook.server.demo.DemoWorld.Staff;
import com.omegabook.server.demo.DemoWorld.StoreState;
import com.omegabook.server.domain.VoucherCode;

/**
 * Khuyến mãi và voucher của dữ liệu mẫu: phòng Marketing (và đôi khi cửa hàng trưởng) lập chương trình theo lịch
 * trong năm; mã voucher được phát hành rồi khách dùng dần khi mua hàng.
 */
final class DemoMarketing {

	static final int PROMOTIONS = 56;
	static final int VOUCHER_BATCHES = 54;

	/** Một mã voucher đã phát hành, chưa dùng. */
	static final class Code {
		String code;
		String batchId;
		String storeId;
		String customerId;
		boolean membersOnly;
		double minSubtotal;
		LocalDate from;
		LocalDate to;
	}

	private final DemoServices svc;
	private final DemoWorld world;
	private final List<Code> codes = new ArrayList<>();
	private final Set<String> prefixes = new HashSet<>();
	private final Set<String> names = new HashSet<>();

	DemoMarketing(DemoServices svc, DemoWorld world) {
		this.svc = svc;
		this.world = world;
	}

	/** Lên lịch mọi chương trình khuyến mãi và đợt voucher, rải đều trên kỳ dữ liệu. */
	void plan() {
		long span = java.time.temporal.ChronoUnit.DAYS.between(world.firstDay, world.lastDay);
		for (int i = 0; i < PROMOTIONS; i++) {
			int number = i;
			// Lập trước ngày bắt đầu vài ngày; các chương trình cuối là "sắp diễn ra".
			LocalDate created = world.firstDay.minusDays(4).plusDays(Math.round((span + 4) * (double) i / (PROMOTIONS - 1)));
			world.later(created.atTime(10, 5 + i % 40, i % 50), () -> promotion(number));
		}
		for (int i = 0; i < VOUCHER_BATCHES; i++) {
			int number = i;
			LocalDate created = world.firstDay.minusDays(3)
					.plusDays(Math.round((span + 3) * (double) i / (VOUCHER_BATCHES - 1)));
			world.later(created.atTime(15, 5 + i % 40, i % 50), () -> voucherBatch(number));
		}
	}

	// ------------------------------------------------------------------ khuyến mãi

	private static String theme(LocalDate start) {
		return switch (start.getMonthValue()) {
		case 1 -> "Chào năm mới";
		case 2 -> "Xuân đọc sách";
		case 3 -> "Mừng 8/3";
		case 4 -> "Ngày Sách Việt Nam 21/4";
		case 5 -> "Chào hè";
		case 6 -> "Tết thiếu nhi 1/6";
		case 7 -> "Hè rực rỡ";
		case 8 -> "Tựu trường";
		case 9 -> "Khai giảng năm học mới";
		case 10 -> "Mừng 20/10";
		case 11 -> "Tri ân thầy cô 20/11";
		default -> "Giáng sinh an lành";
		};
	}

	private String unique(String name) {
		String result = name;
		for (int i = 2; !names.add(result); i++) {
			result = name + " (đợt " + i + ")";
		}
		return result;
	}

	private void promotion(int number) {
		LocalDate today = world.now().toLocalDate();
		boolean upcoming = number >= PROMOTIONS - 3;
		LocalDate start = today.plusDays(upcoming ? world.between(4, 9) : world.between(1, 4));
		LocalDate end = start.plusDays(world.between(5, 20));
		// Phần lớn do Marketing lập cho toàn chuỗi; một phần cửa hàng trưởng tự chạy ở cửa hàng mình.
		StoreState local = number % 5 == 3 ? world.stores.get(number % world.stores.size()) : null;
		Staff actor = local != null && local.manager != null ? local.manager
				: world.marketing != null ? world.marketing : world.admin;
		List<String> storeIds = local == null ? List.of() : List.of(local.id);
		String scope = local == null ? "" : " - " + local.name;
		String theme = theme(start);
		PromotionRequest request;
		switch (number % 8) {
		case 0, 4 -> {
			BookCategory category = BookCategory.values()[(number / 4) % BookCategory.values().length];
			int percent = world.pick(10, 15, 20, 25);
			List<String> products = products(item -> item.book && item.category == category, 25);
			request = new PromotionRequest(unique(theme + ": " + category.displayName() + " giảm " + percent + "%" + scope),
					"Giảm " + percent + "% các tựa " + category.displayName().toLowerCase() + " chọn lọc.",
					PromotionKind.PRODUCT, DiscountType.PERCENT, percent, null, 0, false, null, false, true, start, end,
					storeIds, products);
		}
		case 1 -> {
			// Tuần lễ tác giả: các tựa của tác giả có nhiều sách nhất chưa chạy chương trình.
			String author = author(number);
			int percent = world.pick(15, 20, 30);
			request = new PromotionRequest(unique("Tuần lễ tác giả " + author + " - giảm " + percent + "%" + scope),
					"Giảm " + percent + "% mọi tựa của " + author + " đang bán tại nhà sách.", PromotionKind.PRODUCT,
					DiscountType.PERCENT, percent, null, 0, false, null, false, true, start, end, storeIds,
					products(item -> author.equals(item.author), 30));
		}
		case 2 -> {
			int percent = world.pick(5, 8, 10);
			int minimum = world.pick(300_000, 500_000, 800_000);
			double cap = world.pick(50_000, 80_000, 100_000);
			request = new PromotionRequest(
					unique(theme + ": hoá đơn từ " + minimum / 1000 + "K giảm " + percent + "%" + scope),
					"Giảm " + percent + "% trên tổng hoá đơn, tối đa " + (int) cap / 1000 + "K.", PromotionKind.ORDER,
					DiscountType.PERCENT, percent, cap, minimum, false, null, number % 16 == 2, true, start, end,
					storeIds, List.of());
		}
		case 3 -> {
			String brand = brand(number);
			int percent = world.pick(10, 15, 20);
			request = new PromotionRequest(unique(theme + ": " + brand + " giảm " + percent + "%" + scope),
					"Giảm " + percent + "% sản phẩm " + brand + ".", PromotionKind.PRODUCT, DiscountType.PERCENT,
					percent, null, 0, false, null, false, true, start, end, storeIds,
					products(item -> !item.book && brand.equals(item.maker), 30));
		}
		case 5 -> {
			CustomerRank rank = world.pick(CustomerRank.SILVER, CustomerRank.GOLD);
			int amount = rank == CustomerRank.GOLD ? 50_000 : 30_000;
			int minimum = rank == CustomerRank.GOLD ? 400_000 : 300_000;
			request = new PromotionRequest(
					unique(theme + ": thành viên " + rank.displayName() + " giảm " + amount / 1000 + "K" + scope),
					"Ưu đãi riêng cho khách hàng thành viên hạng " + rank.displayName() + " trở lên, hoá đơn từ "
							+ minimum / 1000 + "K.",
					PromotionKind.ORDER, DiscountType.PRICE, amount, null, minimum, true, rank, false, true, start, end,
					storeIds, List.of());
		}
		case 6 -> {
			int price = world.pick(5_000, 10_000, 20_000);
			int low = price == 5_000 ? 5_500 : price == 10_000 ? 11_000 : 22_000;
			int high = price == 5_000 ? 9_000 : price == 10_000 ? 16_000 : 32_000;
			request = new PromotionRequest(unique(theme + ": văn phòng phẩm đồng giá " + price / 1000 + "K" + scope),
					"Đồng giá " + price / 1000 + "K các món văn phòng phẩm chọn lọc.", PromotionKind.PRODUCT,
					DiscountType.FIXED_PRICE, price, null, 0, false, null, false, false, start, end, storeIds,
					products(item -> !item.book && item.price >= low && item.price <= high, 20));
		}
		default -> {
			StationeryType type = StationeryType.values()[(number / 8) % StationeryType.values().length];
			int amount = world.pick(3_000, 5_000, 10_000);
			request = new PromotionRequest(
					unique(theme + ": " + type.displayName() + " giảm " + amount / 1000 + "K mỗi món" + scope),
					"Giảm thẳng " + amount / 1000 + "K cho mỗi sản phẩm " + type.displayName().toLowerCase() + " từ 30K.",
					PromotionKind.PRODUCT, DiscountType.PRICE, amount, null, 0, false, null, false, true, start, end,
					storeIds, products(item -> !item.book && item.type == type && item.price >= 30_000, 25));
		}
		}
		if (request.kind() == PromotionKind.PRODUCT && request.productIds().isEmpty()) {
			return;
		}
		PromotionDetailDto created = world.call("Chương trình khuyến mãi",
				() -> svc.promotions.create(actor.current(), request));
		if (created == null || number % 14 == 9) {
			return; // Vài chương trình còn là bản nháp.
		}
		String id = created.promotion().promotionId();
		world.later(world.now().plusMinutes(world.between(10, 90)),
				() -> world.call("Kích hoạt khuyến mãi", () -> svc.promotions.activate(actor.current(), id)));
		if (number % 9 == 4) {
			// Dừng sớm giữa chừng.
			LocalDate stopDay = start.plusDays(world.between(1, 3));
			String reason = world.pick("Hết hàng khuyến mãi sớm hơn dự kiến", "Nhà cung cấp ngừng hỗ trợ chiết khấu",
					"Trùng với chương trình toàn chuỗi, dừng để tránh giảm chồng");
			world.later(stopDay.atTime(11, world.between(0, 50)),
					() -> world.call("Dừng khuyến mãi", () -> svc.promotions.stop(actor.current(), id, reason)));
		}
	}

	private List<String> products(Predicate<Item> filter, int limit) {
		return world.items.stream().filter(filter).limit(limit).map(item -> item.id).toList();
	}

	private String author(int number) {
		List<String> authors = world.items.stream().filter(item -> item.book && item.author != null)
				.collect(java.util.stream.Collectors.groupingBy(item -> item.author, java.util.LinkedHashMap::new,
						java.util.stream.Collectors.counting()))
				.entrySet().stream().filter(entry -> entry.getValue() >= 3).map(java.util.Map.Entry::getKey).toList();
		return authors.isEmpty() ? world.items.get(0).author : authors.get((number / 8) % authors.size());
	}

	private String brand(int number) {
		List<String> brands = world.items.stream().filter(item -> !item.book)
				.collect(java.util.stream.Collectors.groupingBy(item -> item.maker, java.util.LinkedHashMap::new,
						java.util.stream.Collectors.counting()))
				.entrySet().stream().filter(entry -> entry.getValue() >= 3).map(java.util.Map.Entry::getKey).toList();
		return brands.get((number / 8) % brands.size());
	}

	// ------------------------------------------------------------------ voucher

	private static final String[] PREFIX_WORDS = { "SACH", "DOC", "HE", "TET", "QUA", "TANG", "VIP", "HSSV", "TRUONG",
			"BAN", "MUNG", "THU", "DONG", "XUAN", "KM", "GIAM", "UUDAY", "TRAN", "CAMON", "SN" };

	private String prefix(int number) {
		// Bảng chữ của mã voucher không có I, L, O, 0, 1.
		for (int i = 0;; i++) {
			String word = PREFIX_WORDS[(number + i) % PREFIX_WORDS.length].replaceAll("[ILO01]", "");
			String candidate = word.substring(0, Math.min(4, word.length())) + (2 + (number + i) % 8)
					+ (i == 0 ? "" : String.valueOf(2 + i % 8));
			candidate = candidate.substring(0, Math.min(6, candidate.length()));
			if (!candidate.matches("^SP\\d.*") && prefixes.add(candidate)) {
				return candidate;
			}
		}
	}

	private void voucherBatch(int number) {
		LocalDate today = world.now().toLocalDate();
		boolean upcoming = number >= VOUCHER_BATCHES - 2;
		StoreState local = number % 6 == 4 ? world.stores.get(number % world.stores.size()) : null;
		Staff actor = local != null && local.manager != null ? local.manager
				: world.marketing != null ? world.marketing : world.admin;
		List<String> storeIds = local == null ? List.of() : List.of(local.id);
		LocalDate start = upcoming ? today.plusDays(world.between(5, 10)) : number % 3 == 0 ? today : null;
		boolean byDays = number % 4 == 1;
		LocalDate end = byDays ? null : (start == null ? today : start).plusDays(world.between(14, 45));
		Integer validDays = byDays ? world.pick(14, 30, 45) : null;
		boolean customerBound = number % 9 == 5;
		boolean membersOnly = customerBound || number % 7 == 3;
		boolean percent = number % 2 == 0;
		double discount = percent ? world.pick(5, 10, 15) : world.pick(20_000, 30_000, 50_000);
		Double cap = percent ? Double.valueOf(world.pick(30_000, 50_000, 80_000)) : null;
		double minimum = percent ? world.pick(150_000, 200_000, 300_000) : discount * world.pick(5, 6, 8);
		String scope = local == null ? "" : " - " + local.name;
		String what = percent ? "giảm " + (int) discount + "%" : "giảm " + (int) discount / 1000 + "K";
		String purpose = customerBound ? "Quà sinh nhật khách thân thiết"
				: world.pick("Phiếu quà tặng hội sách", "Voucher tặng kèm hoá đơn lớn", "Voucher phát tại trường học",
						"Voucher đối tác doanh nghiệp", "Voucher tri ân khách hàng", "Voucher fanpage");
		String name = unique(purpose + " " + theme(start == null ? today : start).toLowerCase() + ": " + what + scope);
		VoucherBatchRequest request = new VoucherBatchRequest(name,
				"Áp dụng cho hoá đơn từ " + (int) minimum / 1000 + "K. Mỗi mã dùng một lần.", prefix(number),
				percent ? DiscountType.PERCENT : DiscountType.PRICE, discount, cap, minimum, membersOnly, null,
				number % 5 != 0, false, customerBound, start, end, validDays, storeIds);
		VoucherBatchDetailDto created = world.call("Đợt voucher",
				() -> svc.voucherBatches.create(actor.current(), request));
		if (created == null) {
			return;
		}
		String batchId = created.batch().batchId();
		int quantity = customerBound ? world.between(8, 14) : world.between(15, 40);
		if (world.call("Sinh mã voucher", () -> svc.voucherCodes.generate(actor.current(), batchId, quantity)) == null
				|| number % 18 == 11) {
			return; // Vài đợt còn nháp (đã sinh mã, chưa kích hoạt).
		}
		world.later(world.now().plusMinutes(world.between(8, 40)), () -> {
			if (world.call("Kích hoạt đợt voucher", () -> svc.voucherBatches.activate(actor.current(), batchId)) == null) {
				return;
			}
			world.later(world.now().plusMinutes(world.between(5, 30)),
					() -> issue(actor, batchId, local, customerBound, membersOnly, minimum, number));
		});
	}

	private void issue(Staff actor, String batchId, StoreState local, boolean customerBound, boolean membersOnly,
			double minimum, int number) {
		if (customerBound) {
			List<Member> loyal = world.members.stream().sorted((a, b) -> Integer.compare(b.spent, a.spent)).limit(40)
					.toList();
			int count = Math.min(loyal.size(), world.between(5, 8));
			for (int i = 0; i < count; i++) {
				Member member = loyal.get((number + i * 3) % loyal.size());
				world.call("Phát hành voucher cho khách", () -> svc.voucherCodes.issue(actor.current(), batchId,
						IssueCodesRequest.customer(member.id, "Tặng khách thân thiết")));
			}
		} else if (number % 4 == 2) {
			// Phát hành một phần, phần còn lại để trong kho mã.
			List<Long> some = svc.voucherCodeRepository.findAllOfBatch(batchId).stream().limit(10)
					.map(VoucherCode::getId).toList();
			world.call("Phát hành voucher", () -> svc.voucherCodes.issue(actor.current(), batchId,
					IssueCodesRequest.codes(some, "Phát đợt 1 tại quầy")));
		} else {
			world.call("Phát hành voucher", () -> svc.voucherCodes.issue(actor.current(), batchId,
					IssueCodesRequest.allCodes(world.pick("In phiếu phát tại quầy", "Gửi đối tác", "Phát tại sự kiện"))));
		}
		svc.entityManager.clear();
		List<VoucherCode> issued = svc.voucherCodeRepository.findAllOfBatch(batchId).stream()
				.filter(code -> code.getState() == VoucherCode.State.ISSUED).toList();
		List<Long> cancelled = new ArrayList<>();
		if (number % 5 == 1 && issued.size() > 4) {
			// Vài mã bị huỷ (phiếu in hỏng, thất lạc).
			issued.stream().skip(issued.size() - world.between(2, 4)).forEach(code -> cancelled.add(code.getId()));
			world.later(world.now().plusDays(world.between(1, 4)).withHour(16),
					() -> world.call("Huỷ mã voucher", () -> svc.voucherCodes.cancel(actor.current(), batchId,
							new CancelCodesRequest(cancelled, null, null,
									world.pick("Phiếu in lỗi, thu hồi", "Thất lạc phiếu, huỷ mã", "Đối tác trả lại phiếu thừa")))));
		}
		for (VoucherCode issuedCode : issued) {
			if (cancelled.contains(issuedCode.getId())) {
				continue;
			}
			Code code = new Code();
			code.code = issuedCode.getCode();
			code.batchId = batchId;
			code.storeId = local == null ? null : local.id;
			code.customerId = issuedCode.getCustomer() == null ? null : issuedCode.getCustomer().getCustomerId();
			code.membersOnly = membersOnly;
			code.minSubtotal = minimum;
			code.from = issuedCode.getValidFrom();
			code.to = issuedCode.getValidTo();
			codes.add(code);
		}
		if (number % 13 == 7) {
			world.later(world.now().plusDays(world.between(3, 8)).withHour(17), () -> {
				String reason = world.pick("Phát hiện phiếu bị sao chép, dừng cả đợt", "Kết thúc hợp tác với đối tác sớm");
				if (world.call("Dừng đợt voucher",
						() -> svc.voucherBatches.stop(actor.current(), batchId, reason)) != null) {
					codes.removeIf(code -> code.batchId.equals(batchId));
				}
			});
		}
	}

	/** Một mã voucher khách có thể dùng cho hoá đơn này (hoặc {@code null}). */
	Code codeFor(StoreState store, Member member, double subtotal, LocalDate day) {
		for (Code code : codes) {
			if (code.from != null && day.isBefore(code.from) || code.to != null && day.isAfter(code.to)) {
				continue;
			}
			if (code.storeId != null && !code.storeId.equals(store.id) || subtotal < code.minSubtotal * 1.3) {
				continue;
			}
			if (code.customerId != null ? member == null || !code.customerId.equals(member.id)
					: code.membersOnly && member == null) {
				continue;
			}
			return code;
		}
		return null;
	}

	void used(Code code) {
		codes.remove(code);
	}

	/** Dọn mã đã hết hạn khỏi danh sách theo dõi. */
	void expire(LocalDate day) {
		codes.removeIf(code -> code.to != null && day.isAfter(code.to));
	}

	LocalDateTime now() {
		return world.now();
	}
}
