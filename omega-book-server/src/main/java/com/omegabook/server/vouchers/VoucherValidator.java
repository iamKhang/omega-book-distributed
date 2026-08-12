package com.omegabook.server.vouchers;

import java.time.Clock;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Optional;

import org.springframework.stereotype.Service;

import com.omegabook.common.dto.sales.VoucherApplied;
import com.omegabook.common.enums.CustomerRank;
import com.omegabook.common.enums.VoucherRejectReason;
import com.omegabook.common.voucher.VoucherCodes;
import com.omegabook.server.domain.Customer;
import com.omegabook.server.domain.Store;
import com.omegabook.server.domain.VoucherBatch;
import com.omegabook.server.domain.VoucherCode;
import com.omegabook.server.domain.VoucherRedemption;
import com.omegabook.server.repository.VoucherBatchRepository;
import com.omegabook.server.repository.VoucherCodeRepository;
import com.omegabook.server.repository.VoucherRedemptionRepository;

import jakarta.persistence.EntityManager;

/**
 * Xét mã voucher thu ngân nhập khi báo giá, thanh toán (docs/nghiep-vu-voucher.md mục 3.4). Phải được gọi bên trong
 * một transaction (báo giá: chỉ đọc; thanh toán: {@code forUpdate = true}).
 * <p>
 * Thứ tự xét (lí do đầu tiên gặp được trả về): sai định dạng, không có mã, chưa phát hành, đã huỷ, đã dùng (ghi hoá
 * đơn, cửa hàng, thời điểm), chưa tới ngày, hết hạn, đợt đã dừng, đợt chưa kích hoạt, không áp dụng ở cửa hàng này,
 * mã của khách khác (kể cả khách lẻ dùng mã gắn tên), chỉ thành viên, chưa đủ hạng. Điều kiện của giỏ hàng (đơn tối
 * thiểu, có hàng được giảm) xét sau bằng {@link #price}.
 */
@Service
public class VoucherValidator {

	private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy");
	private static final DateTimeFormatter DATE_TIME = DateTimeFormatter.ofPattern("HH:mm dd/MM/yyyy");

	private final VoucherCodeRepository codeRepository;
	private final VoucherBatchRepository batchRepository;
	private final VoucherRedemptionRepository redemptionRepository;
	private final VoucherGuard guard;
	private final EntityManager entityManager;
	private final Clock clock;

	VoucherValidator(VoucherCodeRepository codeRepository, VoucherBatchRepository batchRepository,
			VoucherRedemptionRepository redemptionRepository, VoucherGuard guard, EntityManager entityManager,
			Clock clock) {
		this.codeRepository = codeRepository;
		this.batchRepository = batchRepository;
		this.redemptionRepository = redemptionRepository;
		this.guard = guard;
		this.entityManager = entityManager;
		this.clock = clock;
	}

	/**
	 * Xét mã cho hoá đơn của nhân viên: nhân viên đang bị khoá ô voucher thì ném {@code VOUCHER_ENTRY_LOCKED}; mã không
	 * có, chưa phát hành, đã huỷ, sai định dạng thì ghi một lần nhập sai (transaction riêng, giữ chỗ trước khi xét để
	 * các yêu cầu cùng lúc của một nhân viên không vượt giới hạn, xem {@link VoucherGuard#reserve}). Không ném lỗi khi mã
	 * không dùng được: người gọi quyết định ({@link VoucherCheck#orThrow()}).
	 *
	 * @param storeId         cửa hàng bán
	 * @param customer        khách của hoá đơn
	 * @param defaultCustomer khách là khách lẻ (khách mặc định)
	 * @param forUpdate       {@code true} khi thanh toán: khoá dòng mã ({@code FOR NO KEY UPDATE}) rồi dòng đợt
	 *                        ({@code FOR SHARE}) và đọc lại cả hai trước khi xét, để kiểm tra lại dưới khoá. Thứ tự
	 *                        khoá của thanh toán: ca thu ngân, mã voucher, đợt, hoá đơn, tồn kho, điểm khách
	 */
	public VoucherCheck check(String employeeId, String storeId, String input, Customer customer,
			boolean defaultCustomer, boolean forUpdate) {
		long reservation = guard.reserve(employeeId, storeId, input);
		VoucherCheck result;
		try {
			result = resolve(input, storeId, customer, defaultCustomer, LocalDate.now(clock), forUpdate);
		} catch (RuntimeException | Error e) {
			try {
				guard.settle(reservation, null);
			} catch (RuntimeException suppressed) {
				e.addSuppressed(suppressed);
			}
			throw e;
		}
		guard.settle(reservation, result.applicable() ? null : result.reason());
		return result;
	}

	/** Xét mã (không kiểm tra khoá, không ghi lần nhập sai). Xem {@link #check}. */
	public VoucherCheck resolve(String input, String storeId, Customer customer, boolean defaultCustomer,
			LocalDate today, boolean forUpdate) {
		String normalized = VoucherCodes.normalize(input == null ? "" : input);
		if (!VoucherCodes.isPossibleCode(normalized)) {
			return VoucherCheck.rejected(input, normalized, null, VoucherRejectReason.INVALID_FORMAT,
					normalized.isEmpty() ? "Chưa nhập mã voucher"
							: "Mã voucher \"" + abbreviate(input) + "\" không đúng định dạng: mã chỉ gồm chữ và số, dài "
									+ VoucherCodes.MIN_IMPORTED_LENGTH + " đến " + VoucherCodes.MAX_IMPORTED_LENGTH
									+ " kí tự");
		}
		Optional<VoucherCode> found = forUpdate ? codeRepository.findByCodeForUpdate(normalized)
				: codeRepository.findByCode(normalized);
		if (found.isEmpty()) {
			String hint = VoucherCodes.looksGenerated(normalized) && !VoucherCodes.isWellFormed(normalized)
					? "; mã có thể bị gõ sai, hãy kiểm tra lại từng kí tự"
					: "";
			return VoucherCheck.rejected(input, normalized, null, VoucherRejectReason.NOT_FOUND,
					"Không có mã voucher " + VoucherCodes.format(normalized) + hint);
		}
		VoucherCode code = found.get();
		VoucherBatch batch;
		if (forUpdate) {
			// Đã khoá: đọc lại trạng thái mới nhất (mã, đợt có thể đã được nạp trước đó trong cùng transaction, rồi bị
			// giao dịch khác dùng mã hoặc dừng đợt).
			entityManager.refresh(code);
			batch = batchRepository.findForShare(code.getBatch().getBatchId()).orElseThrow();
			entityManager.refresh(batch);
		} else {
			batch = code.getBatch();
		}
		String display = code.formatted();
		switch (code.getState()) {
		case NEW:
			return VoucherCheck.rejected(input, normalized, code, VoucherRejectReason.NOT_ISSUED,
					"Mã voucher " + display + " chưa được phát hành");
		case CANCELLED:
			return VoucherCheck.rejected(input, normalized, code, VoucherRejectReason.CANCELLED,
					"Mã voucher " + display + " đã bị huỷ"
							+ (code.getCancelledAt() == null ? "" : " ngày " + DATE.format(code.getCancelledAt())));
		case USED:
			return VoucherCheck.rejected(input, normalized, code, VoucherRejectReason.USED, usedDetail(code));
		case ISSUED:
			break;
		}
		if (code.getValidFrom() != null && today.isBefore(code.getValidFrom())) {
			return VoucherCheck.rejected(input, normalized, code, VoucherRejectReason.NOT_STARTED,
					"Mã voucher " + display + " dùng được từ ngày " + DATE.format(code.getValidFrom()));
		}
		if (code.getValidTo() != null && today.isAfter(code.getValidTo())) {
			return VoucherCheck.rejected(input, normalized, code, VoucherRejectReason.EXPIRED,
					"Mã voucher " + display + " đã hết hạn ngày " + DATE.format(code.getValidTo()));
		}
		if (batch.getState() == VoucherBatch.State.STOPPED) {
			return VoucherCheck.rejected(input, normalized, code, VoucherRejectReason.BATCH_STOPPED,
					"Đợt phát hành \"" + batch.getName() + "\" của mã " + display + " đã dừng"
							+ (batch.getStoppedAt() == null ? "" : " ngày " + DATE.format(batch.getStoppedAt())));
		}
		if (batch.getState() != VoucherBatch.State.ACTIVE) {
			return VoucherCheck.rejected(input, normalized, code, VoucherRejectReason.BATCH_NOT_ACTIVE,
					"Đợt phát hành \"" + batch.getName() + "\" của mã " + display + " chưa kích hoạt");
		}
		if (!batch.appliesAt(storeId)) {
			return VoucherCheck.rejected(input, normalized, code, VoucherRejectReason.OTHER_STORE,
					"Mã voucher " + display + " không áp dụng ở cửa hàng này; chỉ dùng được tại "
							+ String.join(", ", batch.getStores().stream().map(Store::getName).toList()));
		}
		Customer owner = code.getCustomer();
		if (owner != null && (defaultCustomer || customer == null
				|| !owner.getCustomerId().equals(customer.getCustomerId()))) {
			String who = phoneTail(owner);
			return VoucherCheck.rejected(input, normalized, code, VoucherRejectReason.CUSTOMER_MISMATCH,
					defaultCustomer || customer == null
							? "Mã voucher " + display + " gắn với một thành viên" + who
									+ "; khách lẻ không dùng được, hãy chọn đúng khách hàng"
							: "Mã voucher " + display + " dành cho khách hàng khác" + who);
		}
		if (batch.isMembersOnly()) {
			if (defaultCustomer || customer == null) {
				return VoucherCheck.rejected(input, normalized, code, VoucherRejectReason.MEMBERS_ONLY,
						"Mã voucher " + display + " chỉ dành cho thành viên; hãy chọn khách hàng thành viên");
			}
			CustomerRank rank = customer.getRank();
			CustomerRank required = batch.getMinimumRank();
			if (rank == null || !rank.satisfies(required)) {
				return VoucherCheck.rejected(input, normalized, code, VoucherRejectReason.RANK,
						"Mã voucher " + display + " dành cho thành viên"
								+ (required == null ? "" : " từ hạng " + required.displayName())
								+ "; khách hàng đang ở hạng " + (rank == null ? "chưa xếp hạng" : rank.displayName()));
			}
		}
		return VoucherCheck.accepted(input, code);
	}

	/**
	 * Tiền giảm của mã dùng được trên giỏ hàng ({@link VoucherCalculator#evaluate}). Giỏ chưa đạt đơn tối thiểu hoặc
	 * không có hàng được giảm thì ném {@code VOUCHER_NOT_APPLICABLE} (lí do {@code MIN_SUBTOTAL} kèm số tiền còn
	 * thiếu, hoặc {@code NOTHING_ELIGIBLE}).
	 *
	 * @param orderPromotion khuyến mãi hoá đơn đã chọn (chỉ dùng khi đợt cho dùng chung), {@code null} nếu không có
	 */
	public VoucherCalculator.Evaluation price(VoucherCheck check, List<VoucherCalculator.Line> lines,
			VoucherCalculator.OrderPromotion orderPromotion) {
		VoucherCalculator.Evaluation evaluation = evaluate(check, lines, orderPromotion);
		if (!evaluation.applicable()) {
			throw cartRejection(check, evaluation).toException();
		}
		return evaluation;
	}

	/** Như {@link #price} nhưng không ném lỗi. */
	public VoucherCalculator.Evaluation evaluate(VoucherCheck check, List<VoucherCalculator.Line> lines,
			VoucherCalculator.OrderPromotion orderPromotion) {
		check.orThrow();
		return VoucherCalculator.evaluate(VoucherCalculator.Terms.of(check.batch()), lines, orderPromotion);
	}

	/** Kết quả không dùng được vì giỏ hàng, kèm thông báo (đơn tối thiểu: số tiền còn thiếu). */
	public static VoucherCheck cartRejection(VoucherCheck check, VoucherCalculator.Evaluation evaluation) {
		VoucherBatch batch = check.batch();
		String display = check.displayCode();
		if (evaluation.reason() == VoucherRejectReason.MIN_SUBTOTAL) {
			return check.reject(VoucherRejectReason.MIN_SUBTOTAL,
					"Mã voucher " + display + " áp dụng cho đơn từ " + VoucherTerms.money(batch.getMinSubtotal())
							+ (batch.isExcludeDiscountedItems() ? " (không tính hàng đang giảm giá)" : "")
							+ "; đơn còn thiếu " + VoucherTerms.money(Math.ceil(evaluation.shortfall())));
		}
		return check.reject(VoucherRejectReason.NOTHING_ELIGIBLE, batch.isExcludeDiscountedItems()
				? "Mã voucher " + display + " không áp dụng cho hàng đang giảm giá; đơn không có hàng nào được giảm"
				: "Mã voucher " + display + " không giảm được cho đơn này");
	}

	/** Voucher áp dụng cho báo giá, hoá đơn. */
	public static VoucherApplied applied(VoucherCheck check, VoucherCalculator.Evaluation evaluation) {
		VoucherCode code = check.code();
		VoucherBatch batch = code.getBatch();
		return new VoucherApplied(code.formatted(), batch.getBatchId(), batch.getName(), evaluation.discount(),
				batch.isCombineWithOrderPromotion(), VoucherTerms.of(batch).summary(code.getValidTo()));
	}

	/** Thông báo "đã dùng": hoá đơn, cửa hàng, thời điểm của lần dùng còn hiệu lực. */
	String usedDetail(VoucherCode code) {
		String display = code.formatted();
		Optional<VoucherRedemption> redemption = redemptionRepository.findActive(code.getId());
		if (redemption.isEmpty()) {
			return "Mã voucher " + display + " đã được dùng";
		}
		VoucherRedemption used = redemption.get();
		Store store = used.getStore();
		return "Mã voucher " + display + " đã được dùng ở hoá đơn " + used.getBill().getOrderId()
				+ (store == null ? "" : ", cửa hàng " + store.getName()) + ", lúc " + DATE_TIME.format(used.getUsedAt());
	}

	/** Ba số cuối điện thoại của khách được gán (không lộ tên khách). */
	private static String phoneTail(Customer owner) {
		String phone = owner.getPhoneNumber();
		if (phone == null || phone.strip().length() < 3) {
			return "";
		}
		String digits = phone.strip();
		return " (số điện thoại đuôi " + digits.substring(digits.length() - 3) + ")";
	}

	private static String abbreviate(String input) {
		String text = input == null ? "" : input.strip();
		return text.length() <= 30 ? text : text.substring(0, 27) + "...";
	}
}
