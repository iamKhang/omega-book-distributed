package com.omegabook.server.vouchers;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Optional;

import org.springframework.stereotype.Component;

import com.omegabook.common.enums.VoucherAction;
import com.omegabook.common.enums.VoucherRejectReason;
import com.omegabook.server.domain.Bill;
import com.omegabook.server.domain.Employee;
import com.omegabook.server.domain.Store;
import com.omegabook.server.domain.VoucherBatch;
import com.omegabook.server.domain.VoucherCode;
import com.omegabook.server.domain.VoucherEvent;
import com.omegabook.server.domain.VoucherRedemption;
import com.omegabook.server.repository.VoucherBatchRepository;
import com.omegabook.server.repository.VoucherCodeRepository;
import com.omegabook.server.repository.VoucherEventRepository;
import com.omegabook.server.repository.VoucherRedemptionRepository;

import jakarta.persistence.EntityManager;

/**
 * Ghi lần dùng mã khi thanh toán và khôi phục mã khi khách trả toàn bộ hoá đơn (docs/nghiep-vu-voucher.md mục 3.4,
 * 3.6). Chạy trong transaction của người gọi (thanh toán, duyệt đổi trả); nhật ký {@link VoucherAction#USED},
 * {@link VoucherAction#RESTORED} ghi ở đây để mọi nơi ghi giống nhau.
 */
@Component
public class VoucherUsage {

	private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy");

	/** Kết quả khôi phục mã. */
	public enum Restore {
		/** Mã trở lại "Đã phát hành", lần dùng bị huỷ. */
		RESTORED,
		/** Hoá đơn không dùng mã, hoặc lần dùng đã được huỷ trước đó. */
		NO_VOUCHER,
		/** Mã đã quá hạn dùng: không khôi phục. */
		EXPIRED,
		/** Đợt đã dừng: không khôi phục. */
		BATCH_STOPPED
	}

	private final VoucherCodeRepository codeRepository;
	private final VoucherBatchRepository batchRepository;
	private final VoucherRedemptionRepository redemptionRepository;
	private final VoucherEventRepository eventRepository;
	private final VoucherValidator validator;
	private final EntityManager entityManager;

	VoucherUsage(VoucherCodeRepository codeRepository, VoucherBatchRepository batchRepository,
			VoucherRedemptionRepository redemptionRepository, VoucherEventRepository eventRepository,
			VoucherValidator validator, EntityManager entityManager) {
		this.codeRepository = codeRepository;
		this.batchRepository = batchRepository;
		this.redemptionRepository = redemptionRepository;
		this.eventRepository = eventRepository;
		this.validator = validator;
		this.entityManager = entityManager;
	}

	/**
	 * Đánh dấu mã đã dùng cho hoá đơn vừa lập: {@code UPDATE ... WHERE status = 'ISSUED'} phải đổi đúng một dòng, ghi
	 * {@link VoucherRedemption}, {@code Bill.voucherCodeID}, {@code Bill.voucherDiscount} và nhật ký "Dùng mã". Phần
	 * tiền của từng dòng ({@code OrderDetail.voucherDiscount}) do người gọi ghi.
	 * <p>
	 * Gọi trong transaction thanh toán, sau {@link VoucherValidator#check} với {@code forUpdate = true} (dòng mã đã
	 * bị khoá) và sau khi hoá đơn đã được {@code persist}.
	 *
	 * @param check    kết quả xét mã dùng được
	 * @param discount tiền voucher giảm cho hoá đơn (đồng chẵn)
	 * @throws com.omegabook.server.common.ApiException {@code VOUCHER_NOT_APPLICABLE} lí do {@code USED} khi mã không
	 *                                                  còn ở trạng thái đã phát hành
	 */
	public VoucherRedemption redeem(VoucherCheck check, Bill bill, Employee employee, double discount,
			LocalDateTime now) {
		check.orThrow();
		VoucherCode code = check.code();
		if (codeRepository.markUsed(code.getId()) != 1) {
			entityManager.refresh(code);
			throw check.reject(VoucherRejectReason.USED, validator.usedDetail(code)).toException();
		}
		entityManager.refresh(code);
		Store store = bill.getStore();
		VoucherRedemption redemption = redemptionRepository
				.save(new VoucherRedemption(code, bill, store, employee, discount, now));
		bill.applyVoucher(code, discount);
		eventRepository.save(new VoucherEvent(code.getBatch().getBatchId(), code.getId(), VoucherAction.USED,
				employee, store == null ? null : store.getStoreId(), bill.getOrderId(),
				"Giảm " + VoucherTerms.money(discount) + " trên hoá đơn " + bill.getOrderId(), now));
		return redemption;
	}

	/**
	 * Khôi phục mã của hoá đơn khi khách trả toàn bộ hoá đơn (mọi dòng đã trả để hoàn tiền, đơn đã duyệt): mã còn
	 * hạn dùng ({@code validTo >= today}) và đợt chưa dừng thì trở lại "Đã phát hành", lần dùng bị huỷ (ghi đơn đổi
	 * trả), ghi nhật ký "Khôi phục mã". Người gọi tự xét điều kiện "trả toàn bộ hoá đơn".
	 * <p>
	 * Khoá dòng mã ({@code FOR NO KEY UPDATE}) rồi dòng đợt ({@code FOR SHARE}), cùng thứ tự với thanh toán.
	 *
	 * @param returnOrderId đơn đổi trả (đã lưu) làm khôi phục mã
	 * @param storeId       cửa hàng duyệt đơn đổi trả, ghi vào nhật ký; có thể {@code null}
	 */
	public Restore restore(Bill bill, String returnOrderId, Employee employee, String storeId, LocalDate today,
			LocalDateTime now) {
		VoucherCode linked = bill.getVoucherCode();
		if (linked == null) {
			return Restore.NO_VOUCHER;
		}
		VoucherCode code = codeRepository.findByIdForUpdate(linked.getId()).orElseThrow();
		entityManager.refresh(code);
		VoucherBatch batch = batchRepository.findForShare(code.getBatch().getBatchId()).orElseThrow();
		entityManager.refresh(batch);
		Optional<VoucherRedemption> active = redemptionRepository.findByOrderId(bill.getOrderId())
				.filter(VoucherRedemption::isActive);
		if (active.isEmpty() || code.getState() != VoucherCode.State.USED) {
			return Restore.NO_VOUCHER;
		}
		if (code.getValidTo() != null && code.getValidTo().isBefore(today)) {
			return Restore.EXPIRED;
		}
		if (batch.getState() == VoucherBatch.State.STOPPED) {
			return Restore.BATCH_STOPPED;
		}
		if (codeRepository.markRestored(code.getId()) != 1) {
			return Restore.NO_VOUCHER;
		}
		entityManager.refresh(code);
		active.get().reverse(returnOrderId, now);
		eventRepository.save(new VoucherEvent(batch.getBatchId(), code.getId(), VoucherAction.RESTORED, employee,
				storeId, bill.getOrderId(),
				"Khách trả toàn bộ hoá đơn " + bill.getOrderId() + " (đơn đổi trả " + returnOrderId
						+ "); mã dùng lại được tới hết ngày "
						+ (code.getValidTo() == null ? "" : DATE.format(code.getValidTo())),
				now));
		return Restore.RESTORED;
	}
}
