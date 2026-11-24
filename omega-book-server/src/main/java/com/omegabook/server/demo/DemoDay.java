package com.omegabook.server.demo;

import java.time.DayOfWeek;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.data.domain.Limit;

import com.omegabook.common.dto.cash.CashCountLine;
import com.omegabook.common.dto.cash.CashDropRequest;
import com.omegabook.common.dto.cash.CashSessionDto;
import com.omegabook.common.dto.cash.CashTotalsDto;
import com.omegabook.common.dto.cash.CloseCashSessionRequest;
import com.omegabook.common.dto.cash.Confirmation;
import com.omegabook.common.dto.cash.DayClosePreviewDto;
import com.omegabook.common.dto.cash.DayCloseRequest;
import com.omegabook.common.dto.cash.Denominations;
import com.omegabook.common.dto.cash.NoteRequest;
import com.omegabook.common.dto.cash.OpenCashSessionRequest;
import com.omegabook.common.dto.pettycash.PettyCashDto;
import com.omegabook.common.dto.pettycash.PettyCashRequest;
import com.omegabook.common.dto.pettycash.VoidPettyCashRequest;
import com.omegabook.common.dto.sales.BillDto;
import com.omegabook.common.dto.sales.CartItem;
import com.omegabook.common.dto.sales.CheckoutRequest;
import com.omegabook.common.enums.PaymentAttemptStatus;
import com.omegabook.common.enums.PaymentMethod;
import com.omegabook.common.enums.PaymentProvider;
import com.omegabook.common.enums.PettyCashCategory;
import com.omegabook.common.enums.PettyCashKind;
import com.omegabook.common.enums.SessionEndReason;
import com.omegabook.common.release.ReleaseProtocol;
import com.omegabook.server.common.DocumentIds;
import com.omegabook.server.common.SequentialIds;
import com.omegabook.server.demo.DemoWorld.Item;
import com.omegabook.server.demo.DemoWorld.Member;
import com.omegabook.server.demo.DemoWorld.Session;
import com.omegabook.server.demo.DemoWorld.Staff;
import com.omegabook.server.demo.DemoWorld.StoreState;
import com.omegabook.server.domain.CashSession;
import com.omegabook.server.domain.Employee;
import com.omegabook.server.domain.PaymentAttempt;
import com.omegabook.server.domain.Shift;
import com.omegabook.server.domain.Store;
import com.omegabook.server.devices.WebDevice;

/**
 * Một ngày kinh doanh của dữ liệu mẫu: nhân viên đăng nhập, mở ca, bán hàng (tiền mặt, thẻ, mã QR), nộp tiền giữa
 * ca, phiếu thu chi, kết ca có người đồng kiểm, chốt sổ cuối ngày; xen kẽ là việc hậu cần của {@link DemoBackOffice}.
 * Mọi việc được xếp vào hàng đợi theo giờ rồi chạy đúng thứ tự thời gian trên cả chuỗi.
 */
final class DemoDay {

	private static final DateTimeFormatter ID_DATE = DateTimeFormatter.ofPattern("ddMMyyyy");
	private static final double[] HOURS_WEEKDAY = { 3, 5, 6, 8, 6, 4, 4, 6, 8, 11, 13, 13, 10, 3 };
	private static final double[] HOURS_WEEKEND = { 4, 8, 11, 12, 8, 6, 8, 10, 11, 11, 12, 12, 9, 3 };
	private static final double[] LINES = { 0.34, 0.61, 0.78, 0.88, 0.94, 0.97, 0.99, 1.0 };
	private static final LocalDate[] TET = { LocalDate.of(2025, 1, 29), LocalDate.of(2026, 2, 17),
			LocalDate.of(2027, 2, 6), LocalDate.of(2028, 1, 26) };
	private static final String[] ADDRESSES = { "10.20.1.", "10.20.2.", "10.20.3." };

	private final DemoServices svc;
	private final DemoWorld world;
	private final DemoSetup setup;
	private final DemoBackOffice backOffice;
	private final DemoMarketing marketing;
	private final String secret;
	private final Duration expiry;
	private int dayIndex;

	DemoDay(DemoServices svc, DemoWorld world, DemoSetup setup, DemoBackOffice backOffice, DemoMarketing marketing,
			String secret) {
		this.svc = svc;
		this.world = world;
		this.setup = setup;
		this.backOffice = backOffice;
		this.marketing = marketing;
		this.secret = secret;
		this.expiry = svc.properties.payments().expiry();
	}

	// ------------------------------------------------------------------ kế hoạch một ngày

	void run(LocalDate day) {
		dayIndex++;
		world.currentDay = day;
		marketing.expire(day);
		boolean weekday = day.getDayOfWeek() != DayOfWeek.SATURDAY && day.getDayOfWeek() != DayOfWeek.SUNDAY;
		world.later(day.atTime(7, 20), () -> {
			for (Item item : setup.release(day)) {
				world.stores.forEach(store -> backOffice.target(store, item));
			}
		});
		if (weekday) {
			office(day);
			world.later(day.atTime(13, 55), () -> backOffice.payments(day));
		}
		for (StoreState store : world.stores) {
			plan(store, day, weekday);
		}
		if (world.chance(0.45) && world.stores.size() > 1) {
			StoreState from = world.pick(world.stores);
			StoreState to = world.stores.get((from.index + world.between(1, world.stores.size() - 1)) % world.stores.size());
			world.later(world.time(day, world.between(13, 16), world.between(0, 59)), () -> backOffice.transfer(from, to, day));
		}
		world.runDay(day);
	}

	private void plan(StoreState store, LocalDate day, boolean weekday) {
		store.open.clear();
		store.onDuty.clear();
		// Cửa hàng trưởng và cửa hàng phó nghỉ lệch ngày nhau; ngày nào cũng có một quản lý.
		DayOfWeek managerOff = DayOfWeek.of(2 + store.index);
		DayOfWeek deputyOff = DayOfWeek.of(5 + store.index > 7 ? 1 : 5 + store.index);
		boolean managerIn = store.manager != null && day.getDayOfWeek() != managerOff;
		boolean deputyIn = store.deputy != null && (day.getDayOfWeek() != deputyOff || !managerIn);
		store.dutyManager = managerIn ? store.manager : store.deputy;
		Staff second = managerIn && deputyIn ? store.deputy : null;
		store.dutyWarehouse = store.warehouse.isEmpty() ? null
				: store.warehouse.get(dayIndex % store.warehouse.size());
		login(store.dutyManager, store, day.atTime(7, world.between(20, 35)), day.atTime(21, world.between(55, 59)), null);
		if (second != null) {
			login(second, store, day.atTime(world.chance(0.5) ? 7 : 13, world.between(36, 50)),
					day.atTime(world.chance(0.5) ? 17 : 21, world.between(30, 50)), null);
		}
		if (store.dutyWarehouse != null) {
			login(store.dutyWarehouse, store, day.atTime(6, world.between(40, 58)), day.atTime(17, world.between(0, 40)),
					null);
		}

		// Quầy 1 chạy hai ca (sáng, chiều); các quầy khác một ca dài. Hôm nay (ngày chạy tạo dữ liệu) Quầy 1 của cửa
		// hàng đầu tiên để trống cho người xem tự mở ca bán thử.
		boolean today = day.equals(world.lastDay);
		int cashier = 0;
		for (int i = 0; i < store.registers.size(); i++) {
			String registerId = store.registers.get(i);
			if (today && store.index == 0 && i == 0) {
				continue;
			}
			if (i == 0) {
				session(store, registerId, cashierAt(store, cashier++), day.atTime(7, 45 + world.between(0, 8)),
						day.atTime(14, world.between(15, 24)), day);
				session(store, registerId, cashierAt(store, cashier++), day.atTime(14, world.between(32, 40)),
						day.atTime(21, world.between(33, 38)), day);
			} else {
				session(store, registerId, cashierAt(store, cashier++), day.atTime(7 + i, world.between(50, 59)),
						day.atTime(22 - i, world.between(26, 32)).minusHours(1), day);
			}
		}

		bills(store, day);
		if (day.getDayOfWeek() == DayOfWeek.of(1 + store.index)) {
			world.later(day.atTime(9, 10 + store.index), () -> backOffice.restock(store, day));
		}
		if (world.chance(0.17)) {
			world.later(world.time(day, world.between(14, 16), world.between(0, 59)), () -> backOffice.supplierReturn(store));
		}
		if (world.chance(0.16)) {
			world.later(world.time(day, world.between(10, 16), world.between(0, 59)), () -> backOffice.writeOff(store));
		}
		boolean lastDays = !day.isBefore(world.lastDay.minusDays(1));
		if (world.chance(0.15) || lastDays && store.index == 1 && day.equals(world.lastDay.minusDays(1))) {
			int outcome = lastDays && store.index == 1 ? 2 : world.chance(0.08) ? 1 : 0;
			world.later(day.atTime(7, world.between(0, 8)), () -> backOffice.stocktake(store, day, outcome));
		}
		int slips = world.chance(0.34) ? 1 : world.chance(0.08) ? 2 : 0;
		for (int i = 0; i < slips; i++) {
			world.later(world.time(day, world.between(9, 19), world.between(0, 59)), () -> pettyCash(store));
		}
		if (!today) {
			// Hôm nay chưa chốt sổ: người xem còn mở ca, bán thử được.
			world.later(day.atTime(21, 48 + store.index), () -> dayClose(store, day));
		}
	}

	private Staff cashierAt(StoreState store, int slot) {
		return store.cashiers.get((dayIndex * 3 + slot) % store.cashiers.size());
	}

	// ------------------------------------------------------------------ phiên đăng nhập

	/** Văn phòng (kế toán, marketing, giám đốc) đăng nhập giờ hành chính. */
	private void office(LocalDate day) {
		StoreState head = world.stores.get(0);
		List<Staff> office = new ArrayList<>(world.accountants);
		world.staff.stream().filter(staff -> staff.active && staff.kind.equals("MARKETING")).forEach(office::add);
		if (world.director != null && world.chance(0.6)) {
			office.add(world.director);
		}
		for (Staff staff : office) {
			if (world.chance(0.9)) {
				login(staff, head, day.atTime(8, world.between(5, 40)), day.atTime(17, world.between(25, 59)), null);
			}
		}
	}

	/**
	 * Một phiên đăng nhập. Phiên đăng nhập do việc đăng nhập thật tạo ra (cần mật khẩu, token), nên ở đây ghi thẳng dòng
	 * {@link Shift} đúng như {@code AuthService} ghi.
	 */
	private void login(Staff staff, StoreState store, LocalDateTime from, LocalDateTime to, Long deviceId) {
		if (staff == null) {
			return;
		}
		world.later(from.withSecond(world.between(0, 59)), () -> {
			LocalDateTime now = world.now();
			String prefix = "PH" + (now.getHour() < 14 ? "01" : "02") + ID_DATE.format(now);
			boolean web = deviceId != null || world.chance(0.8);
			String shiftId = svc.transaction.execute(status -> {
				List<String> last = svc.shifts.findIdsWithPrefix(prefix, Limit.of(1));
				String id = SequentialIds.next(prefix, last.isEmpty() ? null : last.get(0));
				Shift shift = Shift.open(id, staff.id, svc.entityManager.getReference(Store.class, store.id),
						ADDRESSES[store.index] + (10 + Math.floorMod(staff.id.hashCode(), 200)), now);
				shift.recordClient(web ? ReleaseProtocol.APP_WEB : ReleaseProtocol.APP_FX, web ? null : "2.4.1",
						web ? null : "windows-x64");
				shift.recordDevice(deviceId);
				svc.entityManager.persist(shift);
				return id;
			});
			staff.shiftId = shiftId;
			world.count("Phiên đăng nhập");
			// Phần lớn đăng xuất khi về; vài người quên, phiên tự hết hạn.
			boolean forgot = world.chance(0.06);
			world.later(forgot ? now.plusHours(12) : to.withSecond(world.between(0, 59)), () -> svc.transaction
					.executeWithoutResult(status -> svc.entityManager.find(Shift.class, shiftId).close(world.now(),
							forgot ? SessionEndReason.EXPIRED : SessionEndReason.LOGOUT)));
		});
	}

	// ------------------------------------------------------------------ ca thu ngân

	private void session(StoreState store, String registerId, Staff cashier, LocalDateTime open, LocalDateTime close,
			LocalDate day) {
		login(cashier, store, open.minusMinutes(world.between(4, 12)), close.plusMinutes(world.between(6, 15)),
				store.devices.get(registerId));
		world.later(open.withSecond(world.between(0, 59)), () -> {
			double opening = store.floats.getOrDefault(registerId, DemoSetup.OPENING_FLOAT);
			CashSessionDto opened = world.call("Mở ca", () -> svc.sessions.open(cashier.current(),
					new OpenCashSessionRequest(registerId, counts(opening, true), null)));
			if (opened == null) {
				return;
			}
			Session session = new Session();
			session.id = opened.sessionId();
			session.registerId = registerId;
			session.cashier = cashier;
			session.openedAt = world.now();
			session.plannedClose = close;
			session.opening = opening;
			session.drawer = opening;
			store.open.put(registerId, session);
			store.onDuty.add(cashier);
			world.later(close, () -> close(store, session));
		});
	}

	private void close(StoreState store, Session session) {
		if (session.blockedUntil != null && session.blockedUntil.isAfter(world.now())) {
			// Còn mã QR đang chờ khách trả: chờ xong mới kết ca.
			world.later(session.blockedUntil.plusSeconds(20), () -> close(store, session));
			return;
		}
		Staff cashier = session.cashier;
		CashTotalsDto totals = svc.cashTotals.of(session.id);
		double expected = session.opening + totals.drawerChange();
		// Đếm két: tiền lẻ dưới 500 đ không có tờ để trả nên luôn lệch vài trăm đồng; thỉnh thoảng lệch thật.
		double counted = Math.round(expected / 500) * 500.0;
		String closingNote = null;
		if (world.chance(0.07)) {
			int[] variances = { -1_000, -2_000, -2_000, -5_000, -5_000, -10_000, -20_000, -50_000, 1_000, 2_000, 5_000,
					10_000, 50_000, -100_000 };
			counted = Math.max(0, counted + variances[world.random.nextInt(variances.length)]);
		}
		double finalCounted = counted;
		double kept = Math.min(DemoSetup.OPENING_FLOAT, Math.floor(counted / 100_000) * 100_000);
		// Người đồng kiểm: quản lý ca hoặc một thu ngân khác đang làm.
		List<Staff> others = store.onDuty.stream().filter(staff -> staff != cashier).distinct().toList();
		Staff witness = others.isEmpty() || world.chance(0.55) ? store.dutyManager : world.pick(others);
		CashSessionDto closed = world.call("Kết ca", () -> svc.sessions.close(cashier.current(), session.id,
				new CloseCashSessionRequest(closeCounts(finalCounted, kept), kept, closingNote,
						new Confirmation(witness.id, secret))));
		if (closed == null) {
			return;
		}
		session.closed = true;
		store.open.remove(session.registerId, session);
		store.onDuty.remove(cashier);
		store.floats.put(session.registerId, kept);
		double variance = closed.variance() == null ? 0 : closed.variance();
		if (Math.abs(variance) < 0.5) {
			return;
		}
		String explanation = Math.abs(variance) < 500 ? "Làm tròn tiền lẻ khi thối tiền cho khách"
				: variance < 0 ? world.pick("Thối nhầm tiền cho khách lúc đông", "Thiếu tiền chưa rõ nguyên nhân, đã đếm lại hai lần",
						"Khách đưa thiếu tờ, phát hiện khi đếm két", "Nhầm tờ 20.000 với 500.000 khi thối tiền")
						: world.pick("Khách không lấy tiền thối", "Thừa tiền chưa rõ nguyên nhân, đã đếm lại",
								"Khách đưa dư, không kịp trả lại");
		world.later(world.now().plusMinutes(1), () -> {
			world.call("Giải trình chênh lệch", () -> svc.sessions.explain(cashier.current(), session.id,
					new NoteRequest(explanation)));
			if (closed.needsReview() && closed.reviewedAt() == null) {
				Staff reviewer = store.dutyManager != cashier ? store.dutyManager : store.manager;
				world.later(world.now().plusMinutes(world.between(2, 6)), () -> world.call("Duyệt chênh lệch",
						() -> svc.sessions.review(reviewer.current(), session.id, new NoteRequest(world.pick(
								"Đã xem camera, nhắc nhở thu ngân đếm kỹ khi thối tiền", "Chấp nhận giải trình, theo dõi thêm",
								"Đã lập biên bản, trừ vào quỹ rủi ro của cửa hàng")))));
			}
		});
	}

	/** Chia một số tiền (bội của 500 đ) thành các tờ tiền. */
	static List<CashCountLine> counts(double amount, boolean smallNotes) {
		long left = Math.round(amount);
		Map<Integer, Integer> result = new LinkedHashMap<>();
		if (smallNotes) {
			// Tiền lẻ để thối: ít tờ lớn.
			int[][] caps = { { 500, 20 }, { 1_000, 40 }, { 2_000, 25 }, { 5_000, 20 }, { 10_000, 20 }, { 20_000, 20 },
					{ 50_000, 10 }, { 100_000, 8 } };
			for (int[] cap : caps) {
				long quantity = Math.min(cap[1], left / cap[0]);
				// Giữ phần còn lại chia hết cho tờ lớn hơn kế tiếp.
				while (quantity > 0 && (left - quantity * cap[0]) % nextUp(cap[0]) != 0) {
					quantity--;
				}
				if (quantity > 0) {
					result.put(cap[0], (int) quantity);
					left -= quantity * cap[0];
				}
			}
		}
		for (int denomination : Denominations.VALUES) {
			long quantity = left / denomination;
			if (quantity > 0) {
				result.merge(denomination, (int) quantity, Integer::sum);
				left -= quantity * denomination;
			}
		}
		return Denominations.VALUES.stream().filter(result::containsKey)
				.map(denomination -> new CashCountLine(denomination, result.get(denomination))).toList();
	}

	private static int nextUp(int denomination) {
		return switch (denomination) {
		case 500 -> 1_000;
		case 1_000 -> 1_000;
		case 2_000 -> 1_000;
		case 5_000 -> 10_000;
		case 10_000 -> 10_000;
		case 20_000 -> 10_000;
		case 50_000 -> 100_000;
		default -> 100_000;
		};
	}

	/** Tiền đếm cuối ca: phần để lại là tiền lẻ, phần nộp là tờ lớn. */
	private static List<CashCountLine> closeCounts(double counted, double kept) {
		Map<Integer, Integer> result = new LinkedHashMap<>();
		counts(kept, true).forEach(line -> result.merge(line.denomination(), line.quantity(), Integer::sum));
		counts(counted - kept, false).forEach(line -> result.merge(line.denomination(), line.quantity(), Integer::sum));
		return Denominations.VALUES.stream().filter(result::containsKey)
				.map(denomination -> new CashCountLine(denomination, result.get(denomination))).toList();
	}

	private void drop(StoreState store, Session session) {
		session.dropPending = false;
		if (session.closed) {
			return;
		}
		double amount = Math.floor((session.drawer - session.opening - 300_000) / 100_000) * 100_000;
		if (amount < 500_000) {
			return;
		}
		Staff approver = store.dutyManager;
		if (world.call("Nộp tiền giữa ca", () -> svc.sessions.drop(session.cashier.current(), session.id,
				new CashDropRequest(counts(amount, false), world.pick("Nộp bớt tiền bán hàng về két cửa hàng",
						"Két quầy nhiều tiền, nộp giữa ca", null), new Confirmation(approver.id, secret)))) != null) {
			session.drawer -= amount;
		}
	}

	// ------------------------------------------------------------------ phiếu thu chi

	private void pettyCash(StoreState store) {
		List<Session> sessions = store.open.values().stream().filter(session -> !session.closed).toList();
		if (sessions.isEmpty()) {
			return;
		}
		Session session = sessions.get(0);
		Staff cashier = session.cashier;
		double roll = world.random.nextDouble();
		PettyCashCategory category;
		long amount;
		String reason;
		String counterparty;
		String reference = null;
		if (roll < 0.24) {
			category = PettyCashCategory.OFFICE_SUPPLIES;
			amount = 1_000L * world.between(35, 420);
			reason = world.pick("Mua giấy in hoá đơn, băng keo dán thùng", "Mua túi nilon, giấy gói quà", "Mua mực máy in",
					"Mua bao bìa bọc sách cho khách", "Mua nước lau kính, giẻ lau kệ sách");
			counterparty = world.pick("Tạp hoá Minh Tâm", "Văn phòng phẩm Hồng Phát", "Cửa hàng Phương Nam");
			reference = "HĐ bán lẻ " + world.between(1000, 9999);
		} else if (roll < 0.42) {
			category = PettyCashCategory.UTILITIES;
			amount = 1_000L * world.pick(120, 180, 240, 365, 540, 780, 960, 1_250);
			reason = world.pick("Tiền nước uống đóng bình tháng này", "Tiền internet cửa hàng", "Tiền rác và vệ sinh",
					"Tiền điện kỳ này (phần trả tiền mặt)", "Phí gửi xe nhân viên tháng này");
			counterparty = world.pick("Đại lý nước Lavie khu vực", "Nhân viên thu cước", "Ban quản lý toà nhà");
			reference = "BL " + world.between(10_000, 99_999);
		} else if (roll < 0.62) {
			category = PettyCashCategory.SHIPPING;
			amount = 1_000L * world.between(25, 260);
			reason = world.pick("Phí giao sách cho khách đặt qua điện thoại", "Cước xe ôm giao đơn gấp",
					"Phí chuyển phát nhanh chứng từ", "Cước xe tải chở hàng chuyển kho");
			counterparty = world.pick("Tài xế giao hàng", "Bưu tá", "Nhà xe Thành Bưởi");
		} else if (roll < 0.72) {
			category = PettyCashCategory.ADVANCE;
			amount = 100_000L * world.between(3, 15);
			Staff who = world.pick(store.warehouse.isEmpty() ? store.cashiers : store.warehouse);
			reason = world.pick("Tạm ứng mua vật tư sửa kệ sách", "Tạm ứng đi nhận hàng ở kho nhà cung cấp",
					"Tạm ứng mua quà sinh nhật khách hàng thân thiết");
			counterparty = who.name;
		} else if (roll < 0.80) {
			category = PettyCashCategory.OTHER_OUT;
			amount = 1_000L * world.between(50, 700);
			reason = world.pick("Sửa khoá cửa kho", "Tiền hoa trưng bày quầy thu ngân", "Sửa máy in hoá đơn", "Mua bánh nước họp cửa hàng");
			counterparty = world.pick("Thợ sửa khoá", "Tiệm hoa Ngọc Lan", "Thợ sửa máy");
		} else if (roll < 0.87) {
			category = PettyCashCategory.ADVANCE_RETURN;
			amount = 1_000L * world.between(40, 600);
			Staff who = world.pick(store.warehouse.isEmpty() ? store.cashiers : store.warehouse);
			reason = "Hoàn tiền tạm ứng còn thừa";
			counterparty = who.name;
		} else if (roll < 0.95) {
			category = PettyCashCategory.FLOAT_TOP_UP;
			amount = 100_000L * world.pick(5, 10, 10, 20);
			reason = "Đổi tiền lẻ ở ngân hàng bổ sung vào két để thối tiền";
			counterparty = store.dutyManager.name;
		} else {
			category = PettyCashCategory.OTHER_IN;
			amount = 1_000L * world.between(40, 350);
			reason = world.pick("Bán giấy vụn, thùng carton cũ", "Thu tiền khách làm hỏng sản phẩm trưng bày",
					"Thu tiền gói quà theo yêu cầu");
			counterparty = world.pick("Cô thu mua ve chai", "Khách lẻ");
		}
		boolean out = category.kind() == PettyCashKind.CASH_OUT;
		if (out && amount > session.drawer - 200_000) {
			return;
		}
		long limit = svc.settings.pettyCashApprovalLimit();
		// Vượt hạn mức: quản lý ca nhập mật khẩu duyệt ngay tại quầy.
		Confirmation approver = amount > limit ? new Confirmation(store.dutyManager.id, secret) : null;
		PettyCashRequest request = new PettyCashRequest(category.kind(), category, amount, reason, counterparty, reference,
				session.registerId, approver);
		PettyCashDto created = world.call(out ? "Phiếu chi" : "Phiếu thu",
				() -> svc.pettyCash.create(cashier.current(), request, WebDevice.NOT_WEB));
		if (created == null) {
			return;
		}
		session.drawer += out ? -amount : amount;
		if (world.chance(0.06)) {
			world.later(world.now().plusMinutes(world.between(3, 25)), () -> {
				if (session.closed || !out && amount > session.drawer - 200_000) {
					return;
				}
				String why = world.pick("Lập nhầm số tiền, lập lại phiếu khác", "Lập trùng phiếu", "Nhầm khoản mục",
						"Người nhận chưa lấy tiền, huỷ phiếu");
				if (world.call("Huỷ phiếu thu chi", () -> svc.pettyCash.voidSlip(store.dutyManager.current(),
						created.pettyCashId(), new VoidPettyCashRequest(why))) != null) {
					session.drawer += out ? amount : -amount;
				}
			});
		}
	}

	// ------------------------------------------------------------------ chốt sổ cuối ngày

	private void dayClose(StoreState store, LocalDate day) {
		if (store.open.values().stream().anyMatch(session -> !session.closed)) {
			// Còn ca chưa kết (đang chờ mã QR): chốt sổ sau.
			if (world.now().toLocalTime().isBefore(LocalTime.of(23, 30))) {
				world.later(world.now().plusMinutes(4), () -> dayClose(store, day));
			}
			return;
		}
		Staff manager = store.dutyManager;
		DayClosePreviewDto preview = svc.dayCloses.preview(manager.current(), store.id, day);
		if (!preview.blockers().isEmpty()) {
			world.skipped.merge("Chốt sổ ngày [" + preview.blockers().get(0) + "]", 1, Integer::sum);
			return;
		}
		String note = Math.abs(preview.varianceTotal()) >= 500 ? "Có ca lệch quỹ, đã giải trình" : null;
		world.call("Chốt sổ ngày", () -> svc.dayCloses.create(manager.current(),
				new DayCloseRequest(store.id, day, preview.totals().atmIn(), note)));
	}

	// ------------------------------------------------------------------ bán hàng

	private static double tet(LocalDate day) {
		for (LocalDate tet : TET) {
			long distance = java.time.temporal.ChronoUnit.DAYS.between(tet, day);
			if (distance >= -2 && distance <= 5) {
				return 0.3;
			}
			if (distance >= -12 && distance < -2) {
				return 1.25;
			}
		}
		return 1.0;
	}

	private void bills(StoreState store, LocalDate day) {
		boolean weekend = day.getDayOfWeek() == DayOfWeek.SATURDAY || day.getDayOfWeek() == DayOfWeek.SUNDAY;
		double dow = switch (day.getDayOfWeek()) {
		case MONDAY, TUESDAY -> 0.85;
		case WEDNESDAY -> 0.9;
		case THURSDAY -> 0.95;
		case FRIDAY -> 1.1;
		case SATURDAY -> 1.45;
		default -> 1.5;
		};
		int md = day.getMonthValue() * 100 + day.getDayOfMonth();
		double season = md >= 805 && md <= 920 ? 1.55 : md >= 1210 ? 1.2 : md >= 601 && md <= 731 ? 1.08 : 1.0;
		long span = Math.max(1, java.time.temporal.ChronoUnit.DAYS.between(world.firstDay, world.lastDay));
		double growth = 0.85 + 0.27 * java.time.temporal.ChronoUnit.DAYS.between(world.firstDay, day) / span;
		double mean = store.volume * 1.75 * dow * season * tet(day) * growth * world.scale
				* (0.82 + 0.36 * world.random.nextDouble());
		int count = (int) Math.round(mean);
		double[] hours = weekend ? HOURS_WEEKEND : HOURS_WEEKDAY;
		double total = 0;
		for (double weight : hours) {
			total += weight;
		}
		for (int i = 0; i < count; i++) {
			double roll = world.random.nextDouble() * total;
			int hour = 0;
			while (roll > hours[hour]) {
				roll -= hours[hour++];
			}
			int minute = hour == hours.length - 1 ? world.between(0, 22) : world.between(0, 59);
			LocalDateTime time = day.atTime(8 + hour, minute, world.between(0, 59));
			world.later(time, () -> bill(store, day, 0));
		}
	}

	private void bill(StoreState store, LocalDate day, int attempt) {
		LocalDateTime now = world.now();
		List<Session> sessions = store.open.values().stream().filter(session -> !session.closed
				&& (session.blockedUntil == null || !session.blockedUntil.isAfter(now))
				&& session.plannedClose.isAfter(now.plusMinutes(3))).toList();
		if (sessions.isEmpty()) {
			// Quầy đang bận (đổi ca, chờ mã QR): khách chờ một chút.
			if (attempt < 4) {
				world.later(now.plusMinutes(world.between(3, 8)), () -> bill(store, day, attempt + 1));
			}
			return;
		}
		// Quầy 1 đông nhất.
		Session session = sessions.get(world.chance(0.5) ? 0 : world.random.nextInt(sessions.size()));
		Member member = customer(store);
		List<CartItem> cart = cart(store, day);
		if (cart.isEmpty()) {
			return;
		}
		double subtotal = cart.stream().mapToDouble(line -> world.itemsById.get(line.productId()).price * line.quantity())
				.sum();
		DemoMarketing.Code voucher = world.chance(0.07) ? marketing.codeFor(store, member, subtotal, day) : null;
		double roll = world.random.nextDouble();
		PaymentMethod method = roll < 0.52 ? PaymentMethod.CASH
				: roll < 0.68 ? PaymentMethod.ATM : roll < 0.9 ? PaymentMethod.PAYOS : PaymentMethod.MOMO;
		if (subtotal > 1_500_000 && method == PaymentMethod.CASH && world.chance(0.6)) {
			method = PaymentMethod.PAYOS; // Hoá đơn lớn ít khi trả tiền mặt.
		}
		if (method.viaGateway()) {
			gateway(store, session, member, cart, voucher, method, day);
		} else {
			checkout(store, session, member, cart, voucher, method, day);
		}
	}

	private Member customer(StoreState store) {
		if (world.chance(0.55) || world.members.isEmpty()) {
			return null; // Khách lẻ.
		}
		if (world.chance(0.014)) {
			Member created = setup.member(store.index);
			if (created != null) {
				return created;
			}
		}
		// Khách thành viên: chủ yếu mua ở cửa hàng gần nhà, người thân thiết mua nhiều hơn hẳn.
		boolean local = world.chance(0.92);
		double total = 0;
		for (Member member : world.members) {
			if (!local || member.homeStore == store.index) {
				total += member.weight;
			}
		}
		double roll = world.random.nextDouble() * total;
		for (Member member : world.members) {
			if (!local || member.homeStore == store.index) {
				roll -= member.weight;
				if (roll <= 0) {
					return member;
				}
			}
		}
		return world.members.get(world.random.nextInt(world.members.size()));
	}

	private List<CartItem> cart(StoreState store, LocalDate day) {
		double roll = world.random.nextDouble();
		int lines = 1;
		while (roll > LINES[lines - 1]) {
			lines++;
		}
		int md = day.getMonthValue() * 100 + day.getDayOfMonth();
		if (md >= 805 && md <= 920 && lines < 8 && world.chance(0.45)) {
			lines += world.between(1, Math.min(2, 8 - lines)); // Mùa tựu trường mua nhiều món.
		}
		double total = 0;
		double[] weights = new double[world.items.size()];
		for (Item item : world.items) {
			if (store.stock[item.index] > 0) {
				weights[item.index] = item.weight * DemoBackOffice.season(item, day);
				total += weights[item.index];
			}
		}
		Map<Item, Integer> chosen = new LinkedHashMap<>();
		for (int i = 0; i < lines && total > 0; i++) {
			double pick = world.random.nextDouble() * total;
			Item item = null;
			for (Item candidate : world.items) {
				pick -= weights[candidate.index];
				if (weights[candidate.index] > 0 && pick <= 0) {
					item = candidate;
					break;
				}
			}
			if (item == null || chosen.containsKey(item)) {
				continue;
			}
			int wanted = item.price < 15_000 ? world.between(1, 6) : item.price < 40_000 && !item.book
					? world.between(1, 3) : world.chance(0.08) ? 2 : 1;
			chosen.put(item, Math.min(wanted, store.stock[item.index]));
		}
		return chosen.entrySet().stream().map(line -> new CartItem(line.getKey().id, line.getValue())).toList();
	}

	/** Tiền khách đưa: đủ tiền, thường là tờ chẵn. */
	private double moneyGiven(double upperBound) {
		long amount = (long) Math.ceil(upperBound / 1_000) * 1_000;
		if (world.chance(0.3)) {
			return amount;
		}
		long[] notes = { 50_000, 100_000, 200_000, 500_000 };
		for (long note : notes) {
			if (amount <= note) {
				return note;
			}
		}
		long step = world.chance(0.5) ? 100_000 : 50_000;
		return Math.ceil((double) amount / step) * step;
	}

	private void checkout(StoreState store, Session session, Member member, List<CartItem> cart,
			DemoMarketing.Code voucher, PaymentMethod method, LocalDate day) {
		String customerId = member == null ? world.defaultCustomerId : member.id;
		double subtotal = cart.stream().mapToDouble(line -> world.itemsById.get(line.productId()).price * line.quantity())
				.sum();
		Double given = method == PaymentMethod.CASH ? moneyGiven(subtotal) : null;
		Staff cashier = session.cashier;
		BillDto bill = null;
		if (voucher != null) {
			bill = world.call("Hoá đơn dùng voucher", () -> svc.sales.checkout(cashier.current(), new CheckoutRequest(
					customerId, cart, null, method, given, null, session.registerId, voucher.code)));
			if (bill != null) {
				marketing.used(voucher);
			}
		}
		if (bill == null) {
			bill = world.call("Hoá đơn", () -> svc.sales.checkout(cashier.current(),
					new CheckoutRequest(customerId, cart, null, method, given, null, session.registerId, null)));
		}
		if (bill == null) {
			return;
		}
		cart.forEach(line -> store.stock[world.itemsById.get(line.productId()).index] -= line.quantity());
		sold(store, session, member, bill.orderId(), bill.totalDue(), method, day);
	}

	private void sold(StoreState store, Session session, Member member, String orderId, double totalDue,
			PaymentMethod method, LocalDate day) {
		if (method == PaymentMethod.CASH) {
			session.drawer += totalDue;
			if (!session.dropPending && session.drawer - session.opening > 1_400_000
					&& session.plannedClose.isAfter(world.now().plusMinutes(25))) {
				session.dropPending = true;
				world.later(world.now().plusMinutes(world.between(4, 15)), () -> drop(store, session));
			}
		}
		if (member != null) {
			member.spent += (int) totalDue;
		}
		if (world.chance(0.02)) {
			String name = member != null ? member.name : world.personName(world.chance(0.45));
			LocalDate back = day.plusDays(world.between(1, 6));
			world.later(world.time(back, world.between(9, 19), world.between(0, 59)),
					() -> backOffice.customerReturn(store, orderId, name, back));
		}
	}

	// ------------------------------------------------------------------ thanh toán qua cổng (mã QR)

	/**
	 * Thanh toán PayOS / MoMo. Không gọi cổng thật: ghi lần thanh toán đang chờ đúng như {@code PaymentAttemptService}
	 * ghi sau khi cổng trả mã QR, rồi báo "tiền đã về" cho {@code PaymentFinalizer} thật (như webhook của cổng) để nó
	 * tạo hoá đơn.
	 */
	private void gateway(StoreState store, Session session, Member member, List<CartItem> cart,
			DemoMarketing.Code voucher, PaymentMethod method, LocalDate day) {
		Staff cashier = session.cashier;
		PaymentProvider provider = method.provider();
		String customerId = member == null ? world.defaultCustomerId : member.id;
		LocalDateTime now = world.now();
		CheckoutRequest snapshot = new CheckoutRequest(customerId, cart, null, method, null, null, session.registerId,
				voucher == null ? null : voucher.code);
		String[] created = world.call("Mã QR thanh toán", () -> svc.transaction.execute(status -> {
			Store storeEntity = svc.entityManager.find(Store.class, store.id);
			CashSession cashSession = svc.entityManager.find(CashSession.class, session.id);
			double amount = svc.sales.gatewayAmount(cashier.current(), storeEntity, snapshot);
			if (Math.round(amount) <= 0) {
				return null;
			}
			String attemptId = svc.documentIds.next(DocumentIds.Type.PAYMENT_ATTEMPT, now);
			long orderCode = now.atZone(ZoneId.of("UTC")).toInstant().toEpochMilli() * 1000 + world.random.nextInt(1000);
			String providerOrderId = provider == PaymentProvider.PAYOS ? Long.toString(orderCode) : "OB" + orderCode;
			PaymentAttempt attempt = PaymentAttempt.pending(attemptId, provider, orderCode, providerOrderId, amount,
					"OB " + attemptId, true, cashSession, svc.entityManager.find(Employee.class, cashier.id), null,
					svc.json.writeValueAsString(snapshot), now, now.plus(expiry));
			String reference = Long.toHexString(world.random.nextLong());
			attempt.linkCreated(reference, "00020101021238570010A000000727012700069704220113VQRQ" + orderCode,
					provider == PaymentProvider.PAYOS ? "https://pay.payos.vn/web/" + reference
							: "https://test-payment.momo.vn/v2/gateway/pay?t=" + reference,
					provider == PaymentProvider.MOMO ? "momo://app?action=payWithApp&orderId=" + providerOrderId : null);
			svc.entityManager.persist(attempt);
			return new String[] { attemptId, Long.toString(Math.round(amount)), providerOrderId };
		}));
		if (created == null) {
			if (voucher != null) {
				// Mã voucher không dùng được cho đơn này: thanh toán lại không có mã.
				gateway(store, session, member, cart, null, method, day);
			}
			return;
		}
		String attemptId = created[0];
		long amount = Long.parseLong(created[1]);
		String okCode = provider == PaymentProvider.PAYOS ? "00" : "0";
		svc.paymentAudit.record(attemptId, null, provider, "CREATE", "OK", 200, okCode, "Đã tạo mã thanh toán", cashier.id,
				null, "{\"orderCode\":\"" + created[2] + "\",\"amount\":" + amount + "}");
		// Hàng trong giỏ coi như đã giữ cho khách.
		cart.forEach(line -> store.stock[world.itemsById.get(line.productId()).index] -= line.quantity());
		double roll = world.random.nextDouble();
		if (roll < 0.035) {
			// Khách đổi ý, không quét mã: thu ngân huỷ mã rồi thu tiền mặt.
			LocalDateTime cancelAt = now.plusSeconds(world.between(40, 150));
			session.blockedUntil = cancelAt.plusSeconds(1);
			world.later(cancelAt, () -> {
				svc.transaction.executeWithoutResult(status -> svc.entityManager.find(PaymentAttempt.class, attemptId)
						.close(PaymentAttemptStatus.CANCELLED, world.now(), "Thu ngân huỷ"));
				svc.paymentAudit.record(attemptId, null, provider, "CANCEL_LOCAL", "CANCELLED", null, null, "Thu ngân huỷ",
						cashier.id, null, null);
				world.count("Mã QR bị huỷ");
				cart.forEach(line -> store.stock[world.itemsById.get(line.productId()).index] += line.quantity());
				if (!session.closed && world.chance(0.7)) {
					checkout(store, session, member, cart, null, PaymentMethod.CASH, day);
				}
			});
			return;
		}
		if (roll < 0.043) {
			// Khách bỏ đi, mã tự hết hạn; quầy chuyển sang bán cho khách khác sau khi huỷ chờ.
			LocalDateTime expireAt = now.plus(expiry).plusSeconds(5);
			session.blockedUntil = expireAt.plusSeconds(1);
			world.later(expireAt, () -> {
				svc.paymentFinalizer.expireIfDue(attemptId);
				world.count("Mã QR hết hạn");
				cart.forEach(line -> store.stock[world.itemsById.get(line.productId()).index] += line.quantity());
			});
			return;
		}
		LocalDateTime paidAt = now.plusSeconds(world.between(20, 95));
		session.blockedUntil = paidAt.plusSeconds(1);
		world.later(paidAt, () -> {
			String transactionId = provider == PaymentProvider.PAYOS ? "FT" + world.between(10_000_000, 99_999_999)
					: String.valueOf(4_000_000_000L + world.random.nextInt(900_000_000));
			String payer = member != null ? DemoWorld.ascii(member.name) : null;
			svc.paymentAudit.record(attemptId, null, provider, "WEBHOOK", "SUCCESS", null, okCode,
					provider == PaymentProvider.PAYOS ? "success" : "Thành công.", null, "203.0.113." + world.between(10, 60),
					"{\"orderCode\":\"" + created[2] + "\",\"amount\":" + amount + ",\"code\":\"" + okCode + "\"}");
			svc.paymentFinalizer.paymentReceived(attemptId, amount, false, transactionId, payer, "WEBHOOK");
			List<String> orderIds = svc.jdbc.queryForList(
					"SELECT orderID FROM PaymentAttempt WHERE attemptID = ? AND orderID IS NOT NULL", String.class,
					attemptId);
			if (orderIds.isEmpty()) {
				world.skipped.merge("Hoá đơn qua cổng [không tạo được hoá đơn]", 1, Integer::sum);
				cart.forEach(line -> store.stock[world.itemsById.get(line.productId()).index] += line.quantity());
				return;
			}
			world.count(voucher != null ? "Hoá đơn dùng voucher" : "Hoá đơn");
			if (voucher != null) {
				marketing.used(voucher);
			}
			sold(store, session, member, orderIds.get(0), amount, method, day);
		});
	}
}
