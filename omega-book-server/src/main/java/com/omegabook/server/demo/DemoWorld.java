package com.omegabook.server.demo;

import java.text.Normalizer;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Supplier;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.omegabook.common.enums.BookCategory;
import com.omegabook.common.enums.StationeryType;
import com.omegabook.server.auth.CurrentEmployee;
import com.omegabook.server.common.ApiException;
import com.omegabook.server.config.AdjustableClock;

/**
 * Trạng thái của lần sinh dữ liệu mẫu: các cửa hàng, nhân viên, sản phẩm, tồn kho mà bộ sinh tự theo dõi (để chọn
 * việc hợp lệ trước khi gọi dịch vụ thật), đồng hồ giả lập và bộ đếm.
 */
final class DemoWorld {

	private static final Logger LOGGER = LoggerFactory.getLogger(DemoWorld.class);

	/** Hạt giống cố định: cùng ngày chạy thì cùng dữ liệu (trừ các mã ngẫu nhiên do dịch vụ tự sinh). */
	static final long SEED = 20_260_627L;

	static final class Staff {
		String id;
		String name;
		String storeId;
		/** MANAGER, DEPUTY, CASHIER, SENIOR_CASHIER, WAREHOUSE, ACCOUNTANT, MARKETING, DIRECTOR, PURCHASER. */
		String kind;
		String title;
		boolean male;
		boolean active = true;
		LocalDate hired;
		/** Phiên đăng nhập hiện tại (của ngày đang giả lập). */
		String shiftId = "DEMO";
		Long deviceId;

		CurrentEmployee current() {
			return new CurrentEmployee(id, shiftId);
		}
	}

	static final class Item {
		int index;
		String id;
		String name;
		boolean book;
		BookCategory category;
		StationeryType type;
		String maker;
		String author;
		int price;
		double weight;
		/** Nhà cung cấp theo từng cửa hàng (chỉ số cửa hàng → mã nhà cung cấp). */
		String[] supplierIds;
		LocalDate availableFrom;
	}

	static final class SupplierState {
		String id;
		DemoCatalog.SupplierSeed seed;
		/** Các khoản phải trả chưa lên lịch thanh toán: [ngày trả dự kiến (epoch day), số tiền]. */
		final List<double[]> dues = new ArrayList<>();
		double balance;
	}

	static final class Member {
		String id;
		String name;
		int homeStore;
		double weight;
		int spent;
	}

	static final class Session {
		String id;
		String registerId;
		Staff cashier;
		LocalDateTime openedAt;
		LocalDateTime plannedClose;
		double drawer;
		double opening;
		LocalDateTime blockedUntil;
		boolean closed;
		boolean dropPending;
		final List<String> pettyIds = new ArrayList<>();
	}

	static final class StoreState {
		int index;
		String id;
		String name;
		String city;
		double volume;
		final List<String> registers = new ArrayList<>();
		Staff manager;
		Staff deputy;
		final List<Staff> cashiers = new ArrayList<>();
		final List<Staff> warehouse = new ArrayList<>();
		int[] stock;
		int[] damaged;
		int[] target;
		int[] onOrder;
		/** Ca đang mở theo quầy. */
		final Map<String, Session> open = new LinkedHashMap<>();
		/** Tiền để lại cho ca sau của từng quầy. */
		final Map<String, Double> floats = new HashMap<>();
		/** Máy quầy web đang dùng của từng quầy. */
		final Map<String, Long> devices = new HashMap<>();
		double dayAtm;
		/** Nhân viên có mặt trong ngày đang giả lập. */
		final List<Staff> onDuty = new ArrayList<>();
		Staff dutyManager;
		Staff dutyWarehouse;
		boolean stocktakeOpen;
	}

	final Random random = new Random(SEED);
	final DemoCatalog catalog = new DemoCatalog();
	final AdjustableClock clock;
	final double scale;
	final LocalDate firstDay;
	final LocalDate lastDay;
	final LocalDateTime realNow;

	Staff admin;
	final List<StoreState> stores = new ArrayList<>();
	final List<Staff> staff = new ArrayList<>();
	final List<Staff> accountants = new ArrayList<>();
	Staff marketing;
	Staff director;
	final List<Item> items = new ArrayList<>();
	final Map<String, Item> itemsById = new HashMap<>();
	final List<SupplierState> suppliers = new ArrayList<>();
	final Map<String, SupplierState> suppliersById = new HashMap<>();
	final List<Member> members = new ArrayList<>();
	final Set<String> usedPhones = new HashSet<>();
	final Set<String> usedNames = new HashSet<>();
	String defaultCustomerId;

	/** Việc đã lên lịch: trong ngày đang giả lập (xếp theo giờ) và các ngày sau. */
	record Task(LocalDateTime time, long order, Runnable run) {
	}

	final java.util.PriorityQueue<Task> today = new java.util.PriorityQueue<>(
			java.util.Comparator.comparing(Task::time).thenComparingLong(Task::order));
	final Map<LocalDate, List<Task>> future = new HashMap<>();
	LocalDate currentDay;
	private long taskOrder;

	final Map<String, Integer> counts = new TreeMap<>();
	final Map<String, Integer> skipped = new TreeMap<>();
	private LocalDateTime last;

	DemoWorld(AdjustableClock clock, double scale, int days, LocalDateTime realNow) {
		this.clock = clock;
		this.scale = scale;
		this.realNow = realNow;
		this.lastDay = realNow.toLocalDate();
		this.firstDay = lastDay.minusDays(days);
	}

	// ------------------------------------------------------------------ đồng hồ giả lập

	/** Đặt giờ giả lập; không bao giờ lùi so với việc trước (mã chứng từ và giờ ghi luôn cùng thứ tự). */
	LocalDateTime at(LocalDateTime time) {
		LocalDateTime effective = last != null && !time.isAfter(last) ? last.plusSeconds(1) : time;
		if (effective.isAfter(realNow)) {
			effective = realNow;
		}
		last = effective;
		clock.setForCurrentThread(effective);
		return effective;
	}

	LocalDateTime now() {
		return last;
	}

	/** Lên lịch một việc; việc sau thời điểm chạy thật (tương lai) thì không bao giờ xảy ra. */
	void later(LocalDateTime time, Runnable run) {
		LocalDate day = time.toLocalDate();
		if (day.isAfter(lastDay) || time.isAfter(realNow)) {
			return;
		}
		Task task = new Task(time, taskOrder++, run);
		if (currentDay == null || !day.isAfter(currentDay)) {
			today.add(task);
		} else {
			future.computeIfAbsent(day, key -> new ArrayList<>()).add(task);
		}
	}

	/** Chạy hết việc của ngày đang giả lập theo thứ tự thời gian (việc có thể sinh thêm việc). */
	void runDay(LocalDate day) {
		currentDay = day;
		List<Task> planned = future.remove(day);
		if (planned != null) {
			today.addAll(planned);
		}
		while (!today.isEmpty()) {
			Task task = today.poll();
			at(task.time());
			task.run().run();
		}
	}

	LocalDateTime time(LocalDate day, int hour, int minute) {
		return day.atTime(hour, minute, random.nextInt(60));
	}

	// ------------------------------------------------------------------ gọi dịch vụ

	/** Gọi một dịch vụ nghiệp vụ; bị từ chối theo quy tắc nghiệp vụ thì bỏ qua việc đó và ghi nhận. */
	<T> T call(String what, Supplier<T> action) {
		try {
			T result = action.get();
			counts.merge(what, 1, Integer::sum);
			return result;
		} catch (ApiException e) {
			int times = skipped.merge(what + " [" + e.getCode() + "]", 1, Integer::sum);
			if (times <= 3) {
				LOGGER.info("Dữ liệu mẫu: bỏ qua {} lúc {} ({}: {})", what, last, e.getCode(), e.getMessage());
			}
			return null;
		}
	}

	void count(String what) {
		counts.merge(what, 1, Integer::sum);
	}

	int scaled(int fullScale) {
		return Math.max(1, (int) Math.round(fullScale * scale));
	}

	// ------------------------------------------------------------------ ngẫu nhiên

	int between(int min, int max) {
		return min + random.nextInt(max - min + 1);
	}

	boolean chance(double probability) {
		return random.nextDouble() < probability;
	}

	<T> T pick(List<T> list) {
		return list.get(random.nextInt(list.size()));
	}

	@SafeVarargs
	final <T> T pick(T... values) {
		return values[random.nextInt(values.length)];
	}

	/** Họ tên ghép ngẫu nhiên (không phải người thật), không trùng trong dữ liệu mẫu. */
	String personName(boolean male) {
		for (int i = 0; i < 50; i++) {
			String name = pick(catalog.surnames) + " " + pick(male ? catalog.maleNames : catalog.femaleNames);
			if (usedNames.add(name)) {
				return name;
			}
		}
		return pick(catalog.surnames) + " " + pick(male ? catalog.maleNames : catalog.femaleNames);
	}

	/**
	 * Số di động 10 chữ số chưa dùng trong dữ liệu mẫu. Đầu số lấy trong các dải chưa cấp cho thuê bao (030, 031, 071
	 * đến 075, 080) để không trùng số của người thật.
	 */
	String mobile() {
		String[] prefixes = { "030", "031", "071", "072", "073", "074", "075", "080" };
		while (true) {
			String phone = pick(prefixes) + String.format("%07d", random.nextInt(10_000_000));
			if (usedPhones.add(phone)) {
				return phone;
			}
		}
	}

	String address(String city) {
		DemoCatalog.Place place = pick(catalog.placesIn(city));
		String number = chance(0.25) ? between(1, 400) + "/" + between(1, 60) : String.valueOf(between(1, 600));
		return number + " " + pick(place.streets()) + ", " + pick(place.wards()) + ", " + place.district() + ", "
				+ cityName(city);
	}

	static String cityName(String city) {
		return switch (city) {
		case "HN" -> "Hà Nội";
		case "DN" -> "Đà Nẵng";
		default -> "TP. Hồ Chí Minh";
		};
	}

	LocalDate birthDate(int minAge, int maxAge) {
		return lastDay.minusYears(between(minAge, maxAge)).minusDays(between(0, 364));
	}

	/** Bỏ dấu tiếng Việt, viết hoa (tên in trên sao kê ngân hàng). */
	static String ascii(String text) {
		String normalized = Normalizer.normalize(text.replace('đ', 'd').replace('Đ', 'D'), Normalizer.Form.NFD);
		return normalized.replaceAll("\\p{M}", "").toUpperCase(java.util.Locale.ROOT);
	}

	StoreState store(String storeId) {
		return stores.stream().filter(store -> store.id.equals(storeId)).findFirst().orElseThrow();
	}
}
