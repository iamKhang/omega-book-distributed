package com.omegabook.server.admin;

import java.text.NumberFormat;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import org.springframework.data.domain.Sort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.omegabook.common.dto.admin.StoreAdminDto;
import com.omegabook.common.dto.admin.StoreAuditDto;
import com.omegabook.common.dto.admin.StoreBlockerDto;
import com.omegabook.common.dto.admin.StoreDeactivationDto;
import com.omegabook.common.dto.admin.StoreRequest;
import com.omegabook.common.dto.admin.StoreStatusRequest;
import com.omegabook.common.enums.StoreAuditAction;
import com.omegabook.common.enums.StoreBlocker;
import com.omegabook.common.error.ApiErrorCode;
import com.omegabook.server.access.AccessService;
import com.omegabook.server.auth.CurrentEmployee;
import com.omegabook.server.common.ApiException;
import com.omegabook.server.common.FieldErrors;
import com.omegabook.server.common.Texts;
import com.omegabook.server.common.TransactionRetry;
import com.omegabook.server.domain.Employee;
import com.omegabook.server.domain.Register;
import com.omegabook.server.domain.Store;
import com.omegabook.server.domain.StoreAudit;
import com.omegabook.server.repository.EmployeeRepository;
import com.omegabook.server.repository.StoreAuditRepository;
import com.omegabook.server.repository.StoreRepository;

import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;

/**
 * Quản trị cửa hàng: thêm (kèm mọi thứ cửa hàng cần để bán: "Quầy 1", cài đặt quỹ mặc định, dòng tồn kho), sửa,
 * ngừng hoạt động khi không còn việc dở, cho hoạt động lại. Mọi thay đổi ghi nhật ký cửa hàng. Quyền
 * {@code STORE_MANAGE} kiểm ở controller (quyền toàn chuỗi).
 */
@Service
public class StoreAdminService {

	static final String ID_PREFIX = "ST";
	private static final Pattern GENERATED_ID = Pattern.compile("^" + ID_PREFIX + "(\\d+)$");
	private static final int MAX_REFERENCES = 20;
	private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy");
	private static final Locale VIETNAMESE = Locale.forLanguageTag("vi-VN");

	private final StoreRepository storeRepository;
	private final StoreAuditRepository auditRepository;
	private final EmployeeRepository employeeRepository;
	private final AccessService accessService;
	private final TransactionRetry transactionRetry;
	private final EntityManager entityManager;
	private final JdbcTemplate jdbc;
	private final Clock clock;

	public StoreAdminService(StoreRepository storeRepository, StoreAuditRepository auditRepository,
			EmployeeRepository employeeRepository, AccessService accessService, TransactionRetry transactionRetry,
			EntityManager entityManager, JdbcTemplate jdbc, Clock clock) {
		this.storeRepository = storeRepository;
		this.auditRepository = auditRepository;
		this.employeeRepository = employeeRepository;
		this.accessService = accessService;
		this.transactionRetry = transactionRetry;
		this.entityManager = entityManager;
		this.jdbc = jdbc;
		this.clock = clock;
	}

	// ---------------------------------------------------------------- xem

	@Transactional(readOnly = true)
	public List<StoreAdminDto> list() {
		Map<String, int[]> registers = new HashMap<>();
		jdbc.query("SELECT storeID, count(*), count(*) FILTER (WHERE active) FROM Register GROUP BY storeID",
				rs -> {
					registers.put(rs.getString(1), new int[] { rs.getInt(2), rs.getInt(3) });
				});
		Map<String, Integer> sessions = counts(
				"SELECT storeID, count(*) FROM CashSession WHERE status = 'OPEN' GROUP BY storeID");
		Map<String, Integer> employees = counts(
				"SELECT storeID, count(*) FROM Employee WHERE status AND storeID IS NOT NULL GROUP BY storeID");
		return storeRepository.findAll(Sort.by("storeId")).stream()
				.map(store -> toDto(store, registers.getOrDefault(store.getStoreId(), new int[2]),
						sessions.getOrDefault(store.getStoreId(), 0), employees.getOrDefault(store.getStoreId(), 0)))
				.toList();
	}

	@Transactional(readOnly = true)
	public StoreAdminDto get(String storeId) {
		return toDto(find(storeId));
	}

	@Transactional(readOnly = true)
	public List<StoreAuditDto> history(String storeId) {
		Store store = find(storeId);
		List<StoreAudit> rows = auditRepository.findByStoreIdOrderByCreatedAtDescIdDesc(store.getStoreId());
		Map<String, String> names = new HashMap<>();
		employeeRepository.findAllById(rows.stream().map(StoreAudit::getActorId).filter(Objects::nonNull)
				.collect(Collectors.toSet())).forEach(e -> names.put(e.getEmployeeId(), e.getName()));
		return rows.stream().map(a -> new StoreAuditDto(a.getId(), a.getCreatedAt(), a.getActorId(),
				names.get(a.getActorId()), a.getAction(), a.getDetail())).toList();
	}

	/** Xem trước khi ngừng hoạt động: việc còn dở và ảnh hưởng tới nhân viên, quầy. */
	@Transactional(readOnly = true)
	public StoreDeactivationDto deactivation(String storeId) {
		return preview(find(storeId));
	}

	// ---------------------------------------------------------------- thêm, sửa

	/**
	 * Thêm cửa hàng (đang hoạt động) trong một transaction: cửa hàng, quầy "Quầy 1" ({@code <mã>-Q1}), cài đặt quỹ
	 * mặc định (như V7), dòng tồn kho bằng 0 cho mọi sản phẩm. Hai người cùng thêm (mã tự sinh trùng nhau): một bên
	 * trùng khoá chính và được chạy lại với mã kế tiếp.
	 */
	public StoreAdminDto create(CurrentEmployee current, StoreRequest request) {
		return transactionRetry.execute(() -> {
			String typed = request.storeId() == null || request.storeId().isBlank() ? null
					: Texts.normalizeId(request.storeId());
			String name = request.name().strip();
			String address = request.address().strip();
			String phone = blankToNull(request.phoneNumber());
			serializeStoreChanges();
			requireUniqueName(name, null);
			String storeId;
			if (typed != null) {
				if (storeRepository.existsById(typed)) {
					throw FieldErrors.invalid("storeId", "Mã cửa hàng " + typed + " đã được dùng");
				}
				storeId = typed;
			} else {
				storeId = nextId();
			}
			LocalDateTime now = LocalDateTime.now(clock);
			Store store = new Store(storeId, name, address, phone, now);
			entityManager.persist(store);
			Register register = new Register(storeId + "-Q1", store, "Quầy 1");
			entityManager.persist(register);
			entityManager.flush();
			int stockRows = jdbc.update("INSERT INTO StockLevel (storeID, productID) SELECT ?, productID FROM Product "
					+ "ON CONFLICT (storeID, productID) DO NOTHING", storeId);
			audit(current, store, StoreAuditAction.CREATED, "Thêm cửa hàng " + name + " (" + storeId + "), địa chỉ "
					+ address + (phone == null ? "" : ", điện thoại " + phone) + ". Tạo sẵn " + register.getName() + " ("
					+ register.getRegisterId() + "), tiền lẻ đầu ca " + money(store.getOpeningFloat())
					+ ", ngưỡng chênh lệch " + money(store.getVarianceTolerance()) + ", " + stockRows
					+ " dòng tồn kho bằng 0", now);
			accessService.invalidate();
			return toDto(store);
		});
	}

	public StoreAdminDto update(CurrentEmployee current, String storeId, StoreRequest request) {
		return transactionRetry.execute(() -> {
			serializeStoreChanges();
			Store store = lock(storeId);
			String name = request.name().strip();
			String address = request.address().strip();
			String phone = blankToNull(request.phoneNumber());
			requireUniqueName(name, store.getStoreId());
			List<String> changes = new ArrayList<>();
			change(changes, "Tên", store.getName(), name);
			change(changes, "Địa chỉ", store.getAddress(), address);
			change(changes, "Điện thoại", store.getPhoneNumber(), phone);
			if (!changes.isEmpty()) {
				LocalDateTime now = LocalDateTime.now(clock);
				store.updateInfo(name, address, phone, now);
				entityManager.flush();
				audit(current, store, StoreAuditAction.UPDATED, String.join("; ", changes), now);
			}
			return toDto(store);
		});
	}

	// ---------------------------------------------------------------- trạng thái

	/**
	 * Ngừng hoạt động hoặc cho hoạt động lại. Ngừng hoạt động khoá ghi dòng cửa hàng rồi mới kiểm tra việc dở: mở ca,
	 * lập phiếu chuyển, đơn đặt hàng, kiểm kê, đổi trả khoá cùng dòng (chia sẻ) nên không chen vào giữa được.
	 */
	public StoreAdminDto setStatus(CurrentEmployee current, String storeId, StoreStatusRequest request) {
		return transactionRetry.execute(() -> {
			Store store = lock(storeId);
			String reason = blankToNull(request.reason());
			if (store.isActive() == request.active()) {
				return toDto(store);
			}
			LocalDateTime now = LocalDateTime.now(clock);
			if (request.active()) {
				store.setActive(true, now);
				entityManager.flush();
				audit(current, store, StoreAuditAction.REACTIVATED,
						"Cho hoạt động lại" + (reason == null ? "" : ". Lí do: " + reason), now);
			} else {
				Employee actor = employeeRepository.findWithStore(current.employeeId()).orElse(null);
				if (actor != null && store.getStoreId().equals(actor.getStoreId()) && !accessService.worksOutsideHome(actor)) {
					throw new ApiException(ApiErrorCode.SELF_ACCESS_CHANGE,
							"Đây là cửa hàng gốc của bạn và bạn không có phân công nào ở nơi khác: ngừng hoạt động thì bạn"
									+ " không đăng nhập được nữa. Hãy nhờ người khác, hoặc đổi cửa hàng gốc trước",
							Map.of("storeId", store.getStoreId()));
				}
				StoreDeactivationDto preview = preview(store);
				if (!preview.allowed()) {
					throw blocked(store, preview);
				}
				store.setActive(false, now);
				entityManager.flush();
				audit(current, store, StoreAuditAction.DEACTIVATED, "Ngừng hoạt động" + (reason == null ? "" : ". Lí do: "
						+ reason) + ". " + preview.activeEmployees() + " nhân viên có cửa hàng gốc này ("
						+ preview.employeesLosingLogin() + " người không còn đăng nhập được), " + preview.activeRegisters()
						+ " quầy đang dùng", now);
			}
			accessService.invalidate();
			return toDto(store);
		});
	}

	private static ApiException blocked(Store store, StoreDeactivationDto preview) {
		String list = preview.blockers().stream()
				.map(b -> b.count() + " " + b.kind().displayName().toLowerCase(VIETNAMESE)
						+ (b.references().isEmpty() ? "" : " (" + String.join(", ", b.references()) + ")"))
				.collect(Collectors.joining("; "));
		return new ApiException(ApiErrorCode.STORE_DEACTIVATION_BLOCKED,
				"Cửa hàng " + store.getName() + " còn việc chưa xong: " + list,
				Map.of("storeId", store.getStoreId(), "blockers",
						preview.blockers().stream().map(b -> b.kind().name()).toList()));
	}

	StoreDeactivationDto preview(Store store) {
		String id = store.getStoreId();
		List<StoreBlockerDto> blockers = new ArrayList<>();
		add(blockers, StoreBlocker.OPEN_CASH_SESSION, jdbc.queryForList(
				"SELECT sessionID FROM CashSession WHERE storeID = ? AND status = 'OPEN' ORDER BY sessionID", String.class,
				id));
		add(blockers, StoreBlocker.UNCLOSED_DAY, jdbc.queryForList("""
				SELECT DISTINCT s.businessDate FROM CashSession s
				WHERE s.storeID = ? AND s.status = 'CLOSED'
				  AND NOT EXISTS (SELECT 1 FROM DayClose d WHERE d.storeID = s.storeID AND d.businessDate = s.businessDate)
				ORDER BY s.businessDate""", LocalDate.class, id).stream().map(DATE::format).toList());
		add(blockers, StoreBlocker.TRANSFER_IN_TRANSIT, jdbc.queryForList(
				"SELECT transferID FROM StockTransfer WHERE status = 0 AND (fromStoreID = ? OR toStoreID = ?) "
						+ "ORDER BY transferID",
				String.class, id, id));
		// 0 Đã đặt, 3 Nháp, 4 Đang nhận (PurchaseOrderStatus)
		add(blockers, StoreBlocker.PURCHASE_ORDER_OPEN, jdbc.queryForList(
				"SELECT purchaseOrderID FROM PurchaseOrder WHERE storeID = ? AND status IN (0, 3, 4) "
						+ "ORDER BY purchaseOrderID",
				String.class, id));
		add(blockers, StoreBlocker.STOCKTAKE_OPEN, jdbc.queryForList(
				"SELECT stocktakeID FROM Stocktake WHERE storeID = ? AND status = 0 ORDER BY stocktakeID", String.class,
				id));
		add(blockers, StoreBlocker.RETURN_PENDING, jdbc.queryForList(
				"SELECT returnOrderID FROM ReturnOrder WHERE storeID = ? AND status = 0 ORDER BY returnOrderID",
				String.class, id));
		List<Employee> employees = employeeRepository.findAll().stream()
				.filter(e -> e.isActive() && id.equals(e.getStoreId())).toList();
		long losing = employees.stream().filter(e -> !accessService.worksOutsideHome(e)).count();
		Integer registers = jdbc.queryForObject("SELECT count(*) FROM Register WHERE storeID = ? AND active",
				Integer.class, id);
		return new StoreDeactivationDto(id, store.getName(), blockers, employees.size(), losing,
				registers == null ? 0 : registers);
	}

	private static void add(List<StoreBlockerDto> blockers, StoreBlocker kind, List<String> references) {
		if (!references.isEmpty()) {
			blockers.add(new StoreBlockerDto(kind, references.size(),
					List.copyOf(references.subList(0, Math.min(MAX_REFERENCES, references.size())))));
		}
	}

	// ---------------------------------------------------------------- tiện ích

	/** Mã kế tiếp: ST + số lớn nhất đang có + 1, tối thiểu 3 chữ số (ST001, ST002...). */
	String nextId() {
		int max = 0;
		for (String id : jdbc.queryForList("SELECT storeID FROM Store WHERE storeID LIKE 'ST%'", String.class)) {
			Matcher matcher = GENERATED_ID.matcher(id);
			if (matcher.matches() && matcher.group(1).length() <= 9) {
				max = Math.max(max, Integer.parseInt(matcher.group(1)));
			}
		}
		return ID_PREFIX + String.format("%03d", max + 1);
	}

	/**
	 * Thêm và sửa cửa hàng lần lượt từng người (khoá tư vấn tới hết transaction): tên không có ràng buộc duy nhất
	 * trong CSDL nên hai người cùng đặt một tên mới phải chờ nhau thì lần kiểm tra tên mới đúng; mã tự sinh cũng
	 * không còn trùng (vẫn chạy lại nếu ai đó thêm thẳng vào CSDL).
	 */
	private void serializeStoreChanges() {
		jdbc.queryForObject("SELECT count(*) FROM pg_advisory_xact_lock(hashtextextended('omega-store-admin', 0))",
				Integer.class);
	}

	private void requireUniqueName(String name, String exceptStoreId) {
		String key = name.toLowerCase(VIETNAMESE);
		for (Store other : storeRepository.findAll()) {
			if (!other.getStoreId().equals(exceptStoreId) && other.getName() != null
					&& other.getName().strip().toLowerCase(VIETNAMESE).equals(key)) {
				throw FieldErrors.invalid("name", "Tên này đã dùng cho cửa hàng " + other.getStoreId());
			}
		}
	}

	private Store find(String storeId) {
		String id = Texts.normalizeId(storeId == null ? "" : storeId);
		return storeRepository.findById(id).orElseThrow(() -> notFound(id));
	}

	private Store lock(String storeId) {
		String id = Texts.normalizeId(storeId == null ? "" : storeId);
		Store store = storeRepository.findForUpdate(id).orElseThrow(() -> notFound(id));
		entityManager.refresh(store, LockModeType.PESSIMISTIC_WRITE);
		return store;
	}

	private static ApiException notFound(String id) {
		return new ApiException(ApiErrorCode.STORE_NOT_FOUND, "Không tìm thấy cửa hàng " + id, Map.of("storeId", id));
	}

	private void audit(CurrentEmployee current, Store store, StoreAuditAction action, String detail,
			LocalDateTime now) {
		entityManager.persist(new StoreAudit(store.getStoreId(), now, current.employeeId(), action, detail));
		entityManager.flush();
	}

	private static void change(List<String> changes, String label, String before, String after) {
		if (!Objects.equals(blankToNull(before), after)) {
			changes.add(label + ": " + (before == null || before.isBlank() ? "(trống)" : before) + " → "
					+ (after == null ? "(trống)" : after));
		}
	}

	private Map<String, Integer> counts(String sql) {
		Map<String, Integer> result = new LinkedHashMap<>();
		jdbc.query(sql, rs -> {
			result.put(rs.getString(1), rs.getInt(2));
		});
		return result;
	}

	private StoreAdminDto toDto(Store store) {
		String id = store.getStoreId();
		Integer registers = jdbc.queryForObject("SELECT count(*) FROM Register WHERE storeID = ?", Integer.class, id);
		Integer active = jdbc.queryForObject("SELECT count(*) FROM Register WHERE storeID = ? AND active",
				Integer.class, id);
		Integer sessions = jdbc.queryForObject(
				"SELECT count(*) FROM CashSession WHERE storeID = ? AND status = 'OPEN'", Integer.class, id);
		Integer employees = jdbc.queryForObject("SELECT count(*) FROM Employee WHERE status AND storeID = ?",
				Integer.class, id);
		return toDto(store, new int[] { registers, active }, sessions, employees);
	}

	private static StoreAdminDto toDto(Store store, int[] registers, int openSessions, long employees) {
		return new StoreAdminDto(store.getStoreId(), store.getName(), store.getAddress(), store.getPhoneNumber(),
				store.isActive(), registers[0], registers[1], openSessions, employees, store.getCreatedAt(),
				store.getUpdatedAt(), store.getDeactivatedAt());
	}

	private static String blankToNull(String value) {
		return value == null || value.isBlank() ? null : value.strip();
	}

	private static String money(double amount) {
		return NumberFormat.getIntegerInstance(VIETNAMESE).format(Math.round(amount)) + "đ";
	}
}
