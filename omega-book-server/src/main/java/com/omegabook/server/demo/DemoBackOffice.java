package com.omegabook.server.demo;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.omegabook.common.dto.cash.NoteRequest;
import com.omegabook.common.dto.inventory.CountLine;
import com.omegabook.common.dto.inventory.CountRequest;
import com.omegabook.common.dto.inventory.ReceiveLineRequest;
import com.omegabook.common.dto.inventory.ReceiveTransferRequest;
import com.omegabook.common.dto.inventory.StockLineRequest;
import com.omegabook.common.dto.inventory.StocktakeDto;
import com.omegabook.common.dto.inventory.StocktakeRequest;
import com.omegabook.common.dto.inventory.TransferDto;
import com.omegabook.common.dto.inventory.TransferRequest;
import com.omegabook.common.dto.inventory.WriteOffDto;
import com.omegabook.common.dto.inventory.WriteOffRequest;
import com.omegabook.common.dto.payables.SupplierPaymentRequest;
import com.omegabook.common.dto.purchasing.GoodsReceiptDto;
import com.omegabook.common.dto.purchasing.GoodsReceiptRequest;
import com.omegabook.common.dto.purchasing.PurchaseOrderDto;
import com.omegabook.common.dto.purchasing.PurchaseOrderLineRequest;
import com.omegabook.common.dto.purchasing.PurchaseOrderRequest;
import com.omegabook.common.dto.purchasing.ReceiptLineRequest;
import com.omegabook.common.dto.purchasing.SupplierReturnDto;
import com.omegabook.common.dto.purchasing.SupplierReturnRequest;
import com.omegabook.common.dto.returns.ApproveReturnRequest;
import com.omegabook.common.dto.returns.BankAccount;
import com.omegabook.common.dto.returns.CompleteRefundRequest;
import com.omegabook.common.dto.returns.ReturnOrderDto;
import com.omegabook.common.dto.returns.ReturnLineRequest;
import com.omegabook.common.dto.returns.ReturnRequest;
import com.omegabook.common.dto.returns.ReturnableBillDto;
import com.omegabook.common.dto.returns.ReturnableLineDto;
import com.omegabook.common.dto.sales.CartItem;
import com.omegabook.common.enums.BookCategory;
import com.omegabook.common.enums.PaymentMethod;
import com.omegabook.common.enums.ReturnType;
import com.omegabook.common.enums.StationeryType;
import com.omegabook.common.enums.StockBucket;
import com.omegabook.common.enums.SupplierPaymentMethod;
import com.omegabook.server.demo.DemoWorld.Item;
import com.omegabook.server.demo.DemoWorld.Session;
import com.omegabook.server.demo.DemoWorld.Staff;
import com.omegabook.server.demo.DemoWorld.StoreState;
import com.omegabook.server.demo.DemoWorld.SupplierState;

/**
 * Việc hậu cần của dữ liệu mẫu: đặt hàng, nhập kho, trả nhà cung cấp, trả nợ, chuyển kho, kiểm kê, xuất huỷ, đổi trả
 * và hoàn tiền. Mọi chứng từ do dịch vụ nghiệp vụ thật lập; lớp này chỉ quyết định ai làm gì, lúc nào, và giữ một bản
 * tồn kho riêng để chỉ chọn việc hợp lệ.
 */
final class DemoBackOffice {

	private static final DateTimeFormatter COMPACT = DateTimeFormatter.ofPattern("yyMMdd");

	private static final String[] BANKS = { "Vietcombank", "Techcombank", "MB Bank", "ACB", "BIDV", "VietinBank",
			"TPBank", "VPBank", "Sacombank", "Agribank" };

	private static final String[] RETURN_REASONS = { "Khách mua nhầm tựa sách, xin trả lại",
			"Sách bị lỗi in, thiếu trang", "Bìa sách bị rách, móp góc khi về nhà mới phát hiện",
			"Mua trùng sách đã có ở nhà", "Người được tặng đã có cuốn này", "Bút không ra mực",
			"Sản phẩm không đúng mô tả, khách đổi ý", "Mua nhầm phiên bản, cần bản khác", "Máy tính bị lỗi phím bấm",
			"Tập vở bị ố vàng bên trong", "Khách đổi sang tựa khác cùng tác giả", "Sách bị bung gáy" };

	private static final String[] SUPPLIER_RETURN_REASONS = { "Sách lỗi in, trang trắng", "Hàng móp méo khi vận chuyển",
			"Giao sai tựa so với đơn đặt hàng", "Hàng tồn lâu, trả theo thoả thuận đại lý", "Bìa bị ố, không bán được",
			"Hàng lỗi do khách trả lại, đổi với nhà cung cấp", "Sai phiên bản tái bản so với đơn" };

	private static final String[] WRITE_OFF_REASONS = { "Sách ướt do mưa tạt vào kệ gần cửa", "Hàng trưng bày cũ, rách bìa",
			"Hàng lỗi khách trả, không trả được nhà cung cấp", "Chuột cắn hỏng trong kho", "Bút mẫu dùng thử đã hết mực",
			"Hư hỏng khi sắp xếp, vận chuyển nội bộ", "Hàng hết hạn sử dụng (keo, mực)", "Mất mát đã lập biên bản" };

	private static final String[] COUNT_REASONS = { "Thất thoát chưa rõ nguyên nhân", "Hàng trưng bày hư hỏng chưa ghi nhận",
			"Bán nhầm mã sản phẩm cùng loại", "Tìm thấy hàng để nhầm kệ", "Nhập kho thiếu so với phiếu",
			"Hàng tặng kèm chưa ghi xuất" };

	/** Đơn đặt hàng đang chờ giao. */
	private static final class Order {
		String id;
		StoreState store;
		SupplierState supplier;
		final Map<Item, Integer> remaining = new LinkedHashMap<>();
	}

	private final DemoServices svc;
	private final DemoWorld world;
	private int invoice = 18_240;
	private int paymentNumber = 5_310;
	private double totalWeight;

	DemoBackOffice(DemoServices svc, DemoWorld world) {
		this.svc = svc;
		this.world = world;
	}

	// ------------------------------------------------------------------ mùa vụ, định mức tồn

	/** Hệ số bán theo mùa của một sản phẩm (tựu trường, hè, cuối năm). */
	static double season(Item item, LocalDate day) {
		int md = day.getMonthValue() * 100 + day.getDayOfMonth();
		boolean backToSchool = md >= 805 && md <= 920;
		boolean summer = md >= 601 && md <= 731;
		boolean yearEnd = md >= 1201 && md <= 1231;
		if (item.book) {
			if (item.category == BookCategory.TEXTBOOK_REFERENCE) {
				return backToSchool ? 4.0 : summer ? 0.6 : 1.0;
			}
			if (item.category == BookCategory.LANGUAGE_LEARNING) {
				return backToSchool ? 1.6 : 1.0;
			}
			if (item.category == BookCategory.CHILDRENS_BOOK) {
				return summer ? 1.6 : yearEnd ? 1.4 : 1.0;
			}
			if (item.category == BookCategory.LITERATURE) {
				return summer ? 1.2 : 1.0;
			}
			return yearEnd ? 1.15 : 1.0;
		}
		if (item.type == StationeryType.SCHOOL_SUPPLIES || item.type == StationeryType.PAPER_PRODUCTS
				|| item.type == StationeryType.PEN) {
			return backToSchool ? 3.0 : 1.0;
		}
		return backToSchool ? 1.5 : 1.0;
	}

	/** Chuẩn bị mảng tồn kho theo dõi và định mức tồn cho mọi cửa hàng. */
	void prepare(int capacity) {
		totalWeight = world.items.stream().mapToDouble(item -> item.weight).sum();
		for (StoreState store : world.stores) {
			store.stock = new int[capacity];
			store.damaged = new int[capacity];
			store.target = new int[capacity];
			store.onOrder = new int[capacity];
			for (Item item : world.items) {
				target(store, item);
			}
		}
	}

	void target(StoreState store, Item item) {
		if (store.index == 2 && item.index % 6 == 5) {
			return; // Cửa hàng nhỏ không bán một phần danh mục.
		}
		int minimum = item.price < 30_000 ? 20 : item.price < 150_000 ? 8 : item.price < 400_000 ? 5 : 3;
		double dailyUnits = store.volume * world.scale * 7.0;
		store.target[item.index] = Math.max(minimum, (int) Math.ceil(dailyUnits * item.weight / totalWeight * 45));
	}

	// ------------------------------------------------------------------ nhập hàng đầu kỳ

	/** Trước ngày bán đầu tiên: mỗi cửa hàng đặt và nhận đủ hàng theo định mức. */
	void openingStock() {
		for (StoreState store : world.stores) {
			LocalDate day = DemoSetup.weekday(world.firstDay.minusDays(12 - store.index));
			int number = 0;
			for (SupplierState supplier : world.suppliers) {
				Map<Item, Integer> lines = new LinkedHashMap<>();
				for (Item item : world.items) {
					if (store.target[item.index] > 0 && supplier.id.equals(item.supplierIds[store.index])) {
						lines.put(item, store.target[item.index]);
					}
				}
				if (!lines.isEmpty()) {
					order(store, supplier, lines, day.atTime(9, 0).plusMinutes(6L * number++), true);
				}
			}
		}
		world.runDay(world.firstDay.minusDays(1));
	}

	// ------------------------------------------------------------------ đặt hàng bổ sung

	/**
	 * Đặt hàng bổ sung hằng tuần: mỗi nhà cung cấp tới lượt ba tuần một lần; mặt hàng dưới 70% định mức (hoặc sắp hết)
	 * thì đặt cho đủ định mức.
	 */
	void restock(StoreState store, LocalDate day) {
		Map<SupplierState, Map<Item, Integer>> bySupplier = new LinkedHashMap<>();
		LocalDate ahead = day.plusDays(14);
		long week = day.toEpochDay() / 7;
		for (Item item : world.items) {
			int target = store.target[item.index];
			if (target == 0) {
				continue;
			}
			double factor = Math.max(1.0, season(item, ahead));
			int have = store.stock[item.index] + store.onOrder[item.index];
			SupplierState supplier = world.suppliersById.get(item.supplierIds[store.index]);
			boolean turn = (week + world.suppliers.indexOf(supplier)) % 3 == 0;
			boolean urgent = have <= Math.max(1, Math.round(target * 0.12 * factor));
			if (turn && have <= Math.round(target * 0.7 * factor) || urgent) {
				int quantity = (int) Math.round(target * factor) - have;
				if (quantity > 0) {
					bySupplier.computeIfAbsent(supplier, key -> new LinkedHashMap<>()).put(item, quantity);
				}
			}
		}
		int number = 0;
		for (Map.Entry<SupplierState, Map<Item, Integer>> entry : bySupplier.entrySet()) {
			order(store, entry.getKey(), entry.getValue(), day.atTime(9, 20).plusMinutes(9L * number++), false);
		}
	}

	private void order(StoreState store, SupplierState supplier, Map<Item, Integer> lines, LocalDateTime time,
			boolean opening) {
		world.later(time, () -> {
			Staff actor = !opening && !store.warehouse.isEmpty() && world.chance(0.4) ? store.warehouse.get(0)
					: manager(store);
			List<PurchaseOrderLineRequest> requests = lines.entrySet().stream()
					.map(line -> new PurchaseOrderLineRequest(line.getKey().id, line.getValue(), null,
							line.getKey().book ? null : supplier.seed.discount()))
					.toList();
			String note = opening ? "Nhập hàng đầu kỳ theo định mức tồn" : world.pick("Bổ sung hàng dưới định mức",
					"Đặt hàng định kỳ", "Bổ sung hàng bán chạy", "Đặt bổ sung theo đề xuất của cửa hàng");
			PurchaseOrderDto created = world.call("Đơn đặt hàng",
					() -> svc.purchaseOrders.create(actor.current(), new PurchaseOrderRequest(supplier.id, note, requests)));
			if (created == null || !opening && world.chance(0.04)) {
				return; // Vài đơn còn để nháp, chưa gửi nhà cung cấp.
			}
			Order order = new Order();
			order.id = created.purchaseOrderId();
			order.store = store;
			order.supplier = supplier;
			order.remaining.putAll(lines);
			world.later(world.now().plusMinutes(world.between(3, 15)), () -> {
				if (world.call("Gửi đơn đặt hàng", () -> svc.purchaseOrders.place(actor.current(), order.id)) == null) {
					return;
				}
				lines.forEach((item, quantity) -> store.onOrder[item.index] += quantity);
				LocalDate today = world.now().toLocalDate();
				if (!opening && world.chance(0.04)) {
					world.later(today.plusDays(1).atTime(9, world.between(5, 50)), () -> cancel(order));
					return;
				}
				LocalDate delivery = today.plusDays(opening ? world.between(2, 3) : world.between(2, 6));
				if (delivery.getDayOfWeek() == DayOfWeek.SUNDAY) {
					delivery = delivery.plusDays(1);
				}
				LocalDate deliveryDay = delivery;
				world.later(deliveryDay.atTime(opening ? 9 : world.between(8, 11), world.between(0, 59), world.between(0, 59)),
						() -> receive(order, opening ? 0 : world.random.nextDouble()));
			});
		});
	}

	private void cancel(Order order) {
		Staff actor = manager(order.store);
		String reason = world.pick("Nhà cung cấp báo hết hàng", "Đặt trùng với đơn trước", "Đổi sang nhà cung cấp khác giá tốt hơn");
		if (world.call("Huỷ đơn đặt hàng", () -> svc.purchaseOrders.cancel(actor.current(), order.id, reason)) != null) {
			order.remaining.forEach((item, quantity) -> order.store.onOrder[item.index] -= quantity);
			order.remaining.clear();
		}
	}

	/**
	 * Nhận hàng của một đơn.
	 *
	 * @param roll dưới 0,82: nhận đủ; tới 0,94: giao thiếu (nhận tiếp sau hoặc đóng đơn); còn lại: từ chối vài sản phẩm
	 *             lỗi
	 */
	private void receive(Order order, double roll) {
		StoreState store = order.store;
		Staff actor = warehouse(store);
		List<ReceiptLineRequest> lines = new ArrayList<>();
		Map<Item, Integer> accepted = new LinkedHashMap<>();
		boolean rejectedOne = false;
		for (Map.Entry<Item, Integer> line : order.remaining.entrySet()) {
			int quantity = line.getValue();
			int accept = quantity;
			int reject = 0;
			String note = null;
			if (roll >= 0.82 && roll < 0.94 && quantity > 2 && world.chance(0.5)) {
				accept = Math.max(1, quantity * world.between(40, 80) / 100);
			} else if (roll >= 0.94 && !rejectedOne && quantity > 2) {
				reject = world.between(1, Math.min(3, quantity - 1));
				accept = quantity - reject;
				note = world.pick("Bìa rách, móp góc", "Sách ướt, ố vàng", "Hàng vỡ hộp, trầy xước", "Sai phiên bản so với đơn");
				rejectedOne = true;
			}
			lines.add(new ReceiptLineRequest(line.getKey().id, accept, reject, note));
			accepted.put(line.getKey(), accept);
		}
		String document = "HĐ " + String.format("%07d", ++invoice);
		GoodsReceiptDto receipt = world.call("Phiếu nhập kho", () -> svc.goodsReceipts.receive(actor.current(),
				new GoodsReceiptRequest(order.id, document, null, lines)));
		if (receipt == null) {
			return;
		}
		accepted.forEach((item, quantity) -> {
			store.stock[item.index] += quantity;
			store.onOrder[item.index] -= quantity;
			order.remaining.merge(item, -quantity, Integer::sum);
		});
		order.remaining.values().removeIf(quantity -> quantity <= 0);
		payable(order.supplier, receipt.total(), world.now().toLocalDate());
		if (!order.remaining.isEmpty()) {
			LocalDate later = world.now().toLocalDate().plusDays(world.between(3, 8));
			if (world.chance(0.55)) {
				world.later(later.atTime(world.between(8, 11), world.between(0, 59)), () -> receive(order, 0));
			} else {
				world.later(later.atTime(world.between(14, 16), world.between(0, 59)), () -> {
					Staff closer = manager(store);
					String reason = world.pick("Nhà cung cấp không giao bù phần thiếu", "Nhà cung cấp hết hàng, đóng đơn",
							"Phần còn lại sẽ đặt ở đơn mới");
					if (world.call("Đóng đơn đặt hàng",
							() -> svc.purchaseOrders.close(closer.current(), order.id, reason)) != null) {
						order.remaining.forEach((item, quantity) -> store.onOrder[item.index] -= quantity);
						order.remaining.clear();
					}
				});
			}
		}
	}

	// ------------------------------------------------------------------ công nợ nhà cung cấp

	private void payable(SupplierState supplier, double amount, LocalDate received) {
		supplier.balance += amount;
		LocalDate due = received.plusDays(supplier.seed.termDays());
		// Đa số trả quanh hạn; một phần trả trễ (thành nợ quá hạn ở thời điểm xem).
		int offset = world.chance(0.8) ? world.between(-5, 2) : world.between(6, 28);
		supplier.dues.add(new double[] { due.plusDays(offset).toEpochDay(), amount });
	}

	/** Ngày làm việc: kế toán trả các khoản đến ngày trả theo kế hoạch. */
	void payments(LocalDate day) {
		if (world.accountants.isEmpty()) {
			return;
		}
		int slot = 0;
		for (SupplierState supplier : world.suppliers) {
			double planned = 0;
			for (double[] due : supplier.dues) {
				if (due[0] <= day.toEpochDay()) {
					planned += due[1];
				}
			}
			if (planned <= 0) {
				continue;
			}
			supplier.dues.removeIf(due -> due[0] <= day.toEpochDay());
			double amount = Math.min(planned, supplier.balance);
			if (amount < 10_000) {
				continue;
			}
			if (world.chance(0.15) && amount > 4_000_000) {
				// Trả trước một phần, phần còn lại tuần sau.
				double part = Math.round(amount * world.between(50, 70) / 100 / 100_000) * 100_000;
				supplier.dues.add(new double[] { day.plusDays(7).toEpochDay(), amount - part });
				amount = part;
			}
			double pay = Math.round(amount);
			LocalDateTime time = day.atTime(14, 5).plusMinutes(11L * slot++).plusSeconds(world.between(0, 59));
			world.later(time, () -> {
				Staff accountant = world.pick(world.accountants);
				boolean cash = pay < 3_000_000 && world.chance(0.25);
				String reference = cash ? "PC-KT " + String.format("%04d", ++paymentNumber)
						: "UNC " + COMPACT.format(day) + String.format("%04d", ++paymentNumber % 10_000);
				String note = cash ? "Trả tiền mặt cho nhân viên giao hàng" : "Chuyển khoản thanh toán công nợ";
				double actual = Math.min(pay, supplier.balance);
				if (actual < 1_000) {
					return;
				}
				if (world.call("Trả nợ nhà cung cấp", () -> svc.payables.pay(accountant.current(), supplier.id,
						new SupplierPaymentRequest(actual, cash ? SupplierPaymentMethod.CASH
								: SupplierPaymentMethod.BANK_TRANSFER, reference, note))) != null) {
					supplier.balance -= actual;
				}
			});
		}
	}

	// ------------------------------------------------------------------ trả hàng nhà cung cấp, xuất huỷ

	void supplierReturn(StoreState store) {
		Staff actor = warehouse(store);
		// Ưu tiên hàng lỗi đang nằm ở kho hàng lỗi; không có thì trả hàng bán chậm, lỗi in.
		Item first = pickItem(store, true);
		boolean damaged = first != null;
		if (first == null) {
			first = pickItem(store, false);
		}
		if (first == null) {
			return;
		}
		String supplierId = first.supplierIds[store.index];
		List<StockLineRequest> lines = new ArrayList<>();
		Map<Item, Integer> taken = new LinkedHashMap<>();
		StockBucket bucket = damaged ? StockBucket.DAMAGED : StockBucket.SELLABLE;
		int wanted = world.between(1, 3);
		List<Item> candidates = new ArrayList<>(world.items);
		candidates.remove(first);
		candidates.add(0, first);
		for (Item item : candidates) {
			if (taken.size() >= wanted) {
				break;
			}
			int available = damaged ? store.damaged[item.index] : store.stock[item.index] - 3;
			if (available <= 0 || !supplierId.equals(item.supplierIds[store.index])
					|| item != first && !world.chance(0.15)) {
				continue;
			}
			int quantity = Math.min(available, world.between(1, 3));
			lines.add(new StockLineRequest(item.id, quantity, bucket));
			taken.put(item, quantity);
		}
		// Chỉ trả hàng khi còn nợ nhà cung cấp nhiều hơn giá trị hàng trả (trừ vào công nợ, không thành nợ âm).
		double value = taken.entrySet().stream().mapToDouble(line -> (double) line.getKey().price * line.getValue()).sum();
		if (lines.isEmpty() || world.suppliersById.get(supplierId).balance < value) {
			return;
		}
		String reason = world.pick(SUPPLIER_RETURN_REASONS);
		SupplierReturnDto created = world.call("Phiếu trả nhà cung cấp", () -> svc.supplierReturns.create(actor.current(),
				new SupplierReturnRequest(supplierId, reason, lines)));
		if (created != null) {
			taken.forEach((item, quantity) -> take(store, item, quantity, damaged));
			world.suppliersById.get(supplierId).balance -= created.total();
		}
	}

	void writeOff(StoreState store) {
		Staff actor = warehouse(store);
		List<StockLineRequest> lines = new ArrayList<>();
		List<Runnable> applied = new ArrayList<>();
		int wanted = world.between(1, 3);
		for (int i = 0; i < wanted; i++) {
			boolean damaged = world.chance(0.6);
			Item item = pickItem(store, damaged);
			if (item == null) {
				damaged = !damaged;
				item = pickItem(store, damaged);
			}
			Item chosen = item;
			boolean fromDamaged = damaged;
			StockBucket bucket = damaged ? StockBucket.DAMAGED : StockBucket.SELLABLE;
			if (chosen == null || lines.stream()
					.anyMatch(line -> line.productId().equals(chosen.id) && line.bucket() == bucket)) {
				continue;
			}
			int available = damaged ? store.damaged[chosen.index] : store.stock[chosen.index] - 3;
			int quantity = Math.min(available, world.between(1, 2));
			lines.add(new StockLineRequest(chosen.id, quantity, bucket));
			applied.add(() -> take(store, chosen, quantity, fromDamaged));
		}
		if (lines.isEmpty()) {
			return;
		}
		String reason = world.pick(WRITE_OFF_REASONS);
		WriteOffDto created = world.call("Phiếu xuất huỷ",
				() -> svc.writeOffs.create(actor.current(), new WriteOffRequest(reason, lines)));
		if (created != null) {
			applied.forEach(Runnable::run);
		}
	}

	private static void take(StoreState store, Item item, int quantity, boolean damaged) {
		if (damaged) {
			store.damaged[item.index] -= quantity;
		} else {
			store.stock[item.index] -= quantity;
		}
	}

	/** Một sản phẩm có hàng lỗi (hoặc còn dư hàng bán được) tại cửa hàng. */
	private Item pickItem(StoreState store, boolean damaged) {
		List<Item> candidates = world.items.stream()
				.filter(item -> damaged ? store.damaged[item.index] > 0 : store.stock[item.index] >= 5).toList();
		return candidates.isEmpty() ? null : world.pick(candidates);
	}

	// ------------------------------------------------------------------ chuyển kho

	void transfer(StoreState from, StoreState to, LocalDate day) {
		Staff actor = world.chance(0.6) ? warehouse(from) : manager(from);
		List<StockLineRequest> lines = new ArrayList<>();
		Map<Item, Integer> sent = new LinkedHashMap<>();
		int wanted = world.between(2, 7);
		List<Item> shuffled = new ArrayList<>(world.items);
		java.util.Collections.shuffle(shuffled, world.random);
		// Chuyển hàng nơi dư sang nơi thiếu so với định mức.
		shuffled.sort(Comparator.comparingInt(item -> to.stock[item.index] - to.target[item.index]));
		for (Item item : shuffled) {
			if (sent.size() >= wanted) {
				break;
			}
			if (to.target[item.index] == 0 || from.stock[item.index] < 6) {
				continue;
			}
			int quantity = Math.min(world.between(2, 6), from.stock[item.index] - 3);
			lines.add(new StockLineRequest(item.id, quantity, StockBucket.SELLABLE));
			sent.put(item, quantity);
		}
		if (lines.isEmpty()) {
			return;
		}
		String note = world.pick("Điều hàng cho cửa hàng thiếu", "Chuyển hàng bán chậm sang cửa hàng bán tốt hơn",
				"Hỗ trợ hàng cho đợt khuyến mãi", "Cân đối tồn kho giữa các cửa hàng");
		TransferDto created = world.call("Phiếu chuyển kho",
				() -> svc.transfers.create(actor.current(), new TransferRequest(to.id, note, lines)));
		if (created == null) {
			return;
		}
		sent.forEach((item, quantity) -> from.stock[item.index] -= quantity);
		String transferId = created.transferId();
		if (world.chance(0.07)) {
			world.later(day.plusDays(1).atTime(8, world.between(10, 50)), () -> {
				Staff canceller = manager(from);
				String reason = world.pick("Xe giao hàng hỏng, hoãn chuyến", "Cửa hàng nhận báo đã đủ hàng", "Lập nhầm cửa hàng nhận");
				if (world.call("Huỷ phiếu chuyển kho",
						() -> svc.transfers.cancel(canceller.current(), transferId, reason)) != null) {
					sent.forEach((item, quantity) -> from.stock[item.index] += quantity);
				}
			});
			return;
		}
		int transit = !from.city.equals(to.city) ? world.between(2, 4) : world.between(1, 2);
		world.later(day.plusDays(transit).atTime(world.between(9, 11), world.between(0, 59)), () -> {
			Staff receiver = warehouse(to);
			List<ReceiveLineRequest> received = new ArrayList<>();
			Map<Item, Integer> arrived = new LinkedHashMap<>(sent);
			if (world.chance(0.14)) {
				Item shortItem = world.pick(new ArrayList<>(sent.keySet()));
				int got = sent.get(shortItem) - 1;
				arrived.put(shortItem, got);
				received.add(new ReceiveLineRequest(shortItem.id, got, world.pick("Thiếu 1 so với phiếu, đã báo cửa hàng gửi",
						"Một cuốn bị rách khi vận chuyển, không nhận", "Đếm thiếu 1, chờ đối chiếu")));
			}
			String receiveNote = received.isEmpty() ? "Nhận đủ hàng" : "Nhận thiếu, đã ghi chú từng dòng";
			if (world.call("Nhận hàng chuyển kho", () -> svc.transfers.receive(receiver.current(), transferId,
					new ReceiveTransferRequest(receiveNote, received))) != null) {
				arrived.forEach((item, quantity) -> to.stock[item.index] += quantity);
			}
		});
	}

	// ------------------------------------------------------------------ kiểm kê

	/**
	 * Kiểm kê một nhóm hàng trước giờ mở cửa: cửa hàng trưởng mở phiếu, thủ kho đếm, cửa hàng trưởng cân bằng.
	 *
	 * @param outcome 0 cân bằng, 1 huỷ phiếu, 2 để phiếu đang kiểm (chưa cân bằng)
	 */
	void stocktake(StoreState store, LocalDate day, int outcome) {
		if (store.stocktakeOpen) {
			return;
		}
		Staff opener = manager(store);
		// Một kệ hàng: cùng thể loại sách hoặc cùng loại văn phòng phẩm.
		Item sample = world.pick(world.items);
		List<Item> shelf = world.items.stream().filter(item -> store.target[item.index] > 0 && item.book == sample.book
				&& (item.book ? item.category == sample.category : item.type == sample.type)).limit(world.between(12, 30))
				.toList();
		if (shelf.isEmpty()) {
			return;
		}
		String shelfName = sample.book ? sample.category.displayName() : sample.type.displayName();
		StocktakeDto opened = world.call("Phiếu kiểm kê", () -> svc.stocktakes.open(opener.current(), new StocktakeRequest(
				null, shelf.stream().map(item -> item.id).toList(), "Kiểm kê định kỳ kệ " + shelfName)));
		if (opened == null) {
			return;
		}
		store.stocktakeOpen = true;
		String stocktakeId = opened.stocktakeId();
		world.later(world.now().plusMinutes(world.between(12, 25)), () -> {
			Staff counter = warehouse(store);
			List<CountLine> counts = new ArrayList<>();
			Map<Item, Integer> differences = new LinkedHashMap<>();
			for (Item item : shelf) {
				if (outcome == 1 && world.chance(0.5)) {
					continue; // Phiếu sẽ huỷ: mới đếm dở.
				}
				int system = store.stock[item.index];
				int counted = system;
				String reason = null;
				if (world.chance(0.14)) {
					counted = world.chance(0.72) ? Math.max(0, system - world.between(1, 3)) : system + world.between(1, 2);
					if (counted != system) {
						reason = world.pick(COUNT_REASONS);
						differences.put(item, counted - system);
					}
				}
				counts.add(new CountLine(item.id, counted, reason));
			}
			if (counts.isEmpty() || world.call("Đếm kiểm kê",
					() -> svc.stocktakes.count(counter.current(), stocktakeId, new CountRequest(counts))) == null) {
				return;
			}
			if (outcome == 2) {
				return;
			}
			world.later(world.now().plusMinutes(world.between(8, 18)), () -> {
				Staff closer = manager(store);
				if (outcome == 1) {
					if (world.call("Huỷ phiếu kiểm kê",
							() -> svc.stocktakes.cancel(closer.current(), stocktakeId)) != null) {
						store.stocktakeOpen = false;
					}
					return;
				}
				if (world.call("Cân bằng kiểm kê", () -> svc.stocktakes.balance(closer.current(), stocktakeId)) != null) {
					store.stocktakeOpen = false;
					differences.forEach((item, difference) -> store.stock[item.index] += Math.max(difference,
							-store.stock[item.index]));
				}
			});
		});
	}

	// ------------------------------------------------------------------ đổi trả, hoàn tiền

	/** Khách quay lại đổi trả một hoá đơn. */
	void customerReturn(StoreState store, String orderId, String customerName, LocalDate day) {
		List<Staff> cashiers = store.open.values().stream().map(session -> session.cashier).toList();
		if (cashiers.isEmpty()) {
			return;
		}
		Staff cashier = world.pick(cashiers);
		ReturnableBillDto bill = world.call("Xem hoá đơn đổi trả", () -> svc.returns.returnable(orderId));
		if (bill == null || !bill.returnable()) {
			return;
		}
		List<ReturnableLineDto> candidates = bill.lines().stream()
				.filter(line -> line.remainingQuantity() > 0 && !line.defectExchangeOnly()).toList();
		if (candidates.isEmpty()) {
			return;
		}
		ReturnableLineDto line = world.pick(candidates);
		int quantity = line.remainingQuantity() > 1 && world.chance(0.3) ? world.between(1, line.remainingQuantity()) : 1;
		int restock = world.chance(0.62) ? quantity : world.chance(0.5) ? 0 : quantity / 2;
		boolean exchange = world.chance(0.38);
		List<CartItem> exchangeItems = new ArrayList<>();
		Item replacement = null;
		if (exchange) {
			List<Item> similar = world.items.stream()
					.filter(item -> !item.id.equals(line.productId()) && store.stock[item.index] >= 2
							&& item.price >= line.unitPrice() * 0.6 && item.price <= line.unitPrice() * 1.7)
					.toList();
			if (similar.isEmpty()) {
				exchange = false;
			} else {
				replacement = world.pick(similar);
				exchangeItems.add(new CartItem(replacement.id, 1));
			}
		}
		BankAccount bank = new BankAccount(world.pick(BANKS),
				String.valueOf(1_000_000_000L + (long) (world.random.nextDouble() * 8_999_999_999L)),
				DemoWorld.ascii(customerName));
		ReturnType type = exchange ? ReturnType.EXCHANGE : ReturnType.REFUND;
		ReturnOrderDto created = world.call("Đơn đổi trả", () -> svc.returns.create(cashier.current(), new ReturnRequest(
				orderId, type, world.pick(RETURN_REASONS),
				List.of(new ReturnLineRequest(line.productId(), quantity, restock)), exchangeItems, bank)));
		if (created == null) {
			return;
		}
		Item returned = world.itemsById.get(line.productId());
		Item given = replacement;
		boolean recent = !day.isBefore(world.lastDay.minusDays(3));
		double roll = world.random.nextDouble();
		if (roll < (recent ? 0.35 : 0.04)) {
			return; // Còn chờ duyệt.
		}
		LocalDateTime decision = world.now().plusMinutes(world.between(6, 70));
		if (decision.toLocalTime().isAfter(java.time.LocalTime.of(21, 10))) {
			decision = day.plusDays(1).atTime(9, world.between(5, 55));
		}
		world.later(decision, () -> {
			Staff approver = manager(store);
			if (roll > 0.91) {
				world.call("Từ chối đổi trả", () -> svc.returns.reject(approver.current(), created.returnOrderId()));
				return;
			}
			Session session = store.open.values().stream().filter(open -> !open.closed).findFirst().orElse(null);
			PaymentMethod method = null;
			if (created.amountDue() > 0) {
				if (session == null) {
					world.call("Từ chối đổi trả", () -> svc.returns.reject(approver.current(), created.returnOrderId()));
					return;
				}
				method = world.chance(0.7) ? PaymentMethod.CASH : PaymentMethod.ATM;
			}
			PaymentMethod paid = method;
			String registerId = session == null ? null : session.registerId;
			ReturnOrderDto approved = world.call("Duyệt đổi trả", () -> svc.returns.approve(approver.current(),
					created.returnOrderId(), new ApproveReturnRequest(paid, registerId)));
			if (approved == null) {
				return;
			}
			store.stock[returned.index] += restock;
			store.damaged[returned.index] += quantity - restock;
			if (given != null) {
				store.stock[given.index] -= 1;
			}
			if (paid == PaymentMethod.CASH) {
				session.drawer += approved.amountDue();
			} else if (paid == PaymentMethod.ATM) {
				store.dayAtm += approved.amountDue();
			}
			if (approved.refund() > 0 && !world.accountants.isEmpty() && world.chance(0.88)) {
				LocalDate refundDay = DemoSetup.weekday(world.now().toLocalDate().plusDays(world.between(1, 5)));
				world.later(refundDay.atTime(world.between(10, 16), world.between(0, 59), world.between(0, 59)), () -> {
					Staff accountant = world.pick(world.accountants);
					String reference = "FT" + COMPACT.format(world.now()) + world.between(100_000, 999_999);
					world.call("Hoàn tiền đổi trả", () -> svc.refunds.complete(accountant.current(),
							created.returnOrderId(), new CompleteRefundRequest(reference)));
				});
			}
		});
	}

	// ------------------------------------------------------------------ ai làm

	/** Quản lý đang có mặt (ngoài giờ mô phỏng theo ca thì là cửa hàng trưởng). */
	Staff manager(StoreState store) {
		return store.dutyManager != null ? store.dutyManager : store.manager;
	}

	Staff warehouse(StoreState store) {
		if (store.dutyWarehouse != null) {
			return store.dutyWarehouse;
		}
		return store.warehouse.isEmpty() ? store.manager : store.warehouse.get(0);
	}

	NoteRequest note(String text) {
		return new NoteRequest(text);
	}
}
