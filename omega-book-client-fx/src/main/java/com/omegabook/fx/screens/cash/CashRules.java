package com.omegabook.fx.screens.cash;

import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;

import com.omegabook.client.format.Formats;
import com.omegabook.common.dto.cash.CashCountLine;
import com.omegabook.common.dto.cash.CashSessionDto;
import com.omegabook.common.dto.cash.CashSessionSummaryDto;
import com.omegabook.common.dto.cash.DayClosePreviewDto;
import com.omegabook.common.enums.CashSessionStatus;
import com.omegabook.common.enums.Permission;
import com.omegabook.fx.screens.staff.StaffParts;
import com.omegabook.fx.ui.Tone;

/**
 * Quy tắc thuần (không JavaFX) của các màn hình quỹ tiền mặt, giữ đúng {@code CashSession_GUI}/{@code DayClose_GUI}:
 * nhãn xử lí chênh lệch, ai được giải trình, xác nhận, kết ca, và kiểm tra trước khi kết toán ngày. Server luôn kiểm
 * tra lại.
 */
public final class CashRules {

	private CashRules() {
	}

	// ---------------------------------------------------------------- ca thu ngân

	/** Cột "Xử lí chênh lệch": rỗng nếu ca đang mở hoặc không lệch. */
	public static String handling(CashSessionSummaryDto item) {
		if (item.status() == CashSessionStatus.OPEN || !StaffParts.hasVariance(item.variance())) {
			return "";
		}
		if (!item.explained()) {
			return "Chưa giải trình";
		}
		if (item.needsReview() && !item.reviewed()) {
			return "Chờ quản lý xác nhận";
		}
		return item.needsReview() ? "Quản lý đã xác nhận" : "Đã giải trình";
	}

	public static Tone handlingTone(String handling) {
		return switch (handling) {
		case "Chưa giải trình" -> Tone.DANGER;
		case "Chờ quản lý xác nhận" -> Tone.WARNING;
		case "Quản lý đã xác nhận", "Đã giải trình" -> Tone.SUCCESS;
		default -> Tone.NEUTRAL;
		};
	}

	/** Ca cần chú ý (tô dòng): lệch mà chưa giải trình hoặc đang chờ quản lý. */
	public static boolean attention(CashSessionSummaryDto item) {
		String handling = handling(item);
		return "Chưa giải trình".equals(handling) || "Chờ quản lý xác nhận".equals(handling);
	}

	public static boolean hasVariance(CashSessionDto session) {
		return session.status() == CashSessionStatus.CLOSED && StaffParts.hasVariance(session.variance());
	}

	/** Người mở, người kết hoặc người đồng kiểm của ca. */
	public static boolean participant(CashSessionDto session, String me) {
		return me != null && (me.equals(session.openedById()) || me.equals(session.closedById())
				|| me.equals(session.witnessId()));
	}

	/** Ghi/sửa lí do chênh lệch: ca đã kết có lệch, người có "Quản lý quỹ" tại cửa hàng hoặc người trong ca. */
	public static boolean canExplain(CashSessionDto session, boolean manage, String me) {
		return session != null && hasVariance(session) && (manage || participant(session, me));
	}

	/** Đang chờ quản lý xác nhận (đã kết, lệch vượt ngưỡng, chưa ai xác nhận). */
	public static boolean pendingReview(CashSessionDto session) {
		return session != null && session.status() == CashSessionStatus.CLOSED && session.needsReview()
				&& session.reviewedByName() == null;
	}

	/** Xác nhận chênh lệch: đang chờ, có "Quản lý quỹ", đã có lí do, không phải người mở ca. */
	public static boolean canReview(CashSessionDto session, boolean manage, String me) {
		return pendingReview(session) && manage && session.explanation() != null
				&& (me == null || !me.equals(session.openedById()));
	}

	/** Vì sao chưa xác nhận được ({@code null}: được hoặc không liên quan). */
	public static String reviewHint(CashSessionDto session, boolean manage, String me) {
		if (!pendingReview(session)) {
			return "Ca không chờ quản lý xác nhận";
		}
		if (session.explanation() == null) {
			return "Cần ghi lí do chênh lệch trước khi quản lý xác nhận";
		}
		if (!manage) {
			return "Cần quyền \"" + Permission.CASH_MANAGE.displayName() + "\" tại cửa hàng của ca";
		}
		if (me != null && me.equals(session.openedById())) {
			return "Người mở ca không tự xác nhận chênh lệch của mình";
		}
		return null;
	}

	/** Kết ca (của mình) hoặc kết ca hộ (cần "Quản lý quỹ"). */
	public static boolean canClose(CashSessionDto session, boolean manage, String me) {
		return session != null && session.status() == CashSessionStatus.OPEN
				&& (manage || (me != null && me.equals(session.openedById())));
	}

	public static boolean closesOwn(CashSessionDto session, String me) {
		return session != null && me != null && me.equals(session.openedById());
	}

	/** "500.000×2, 200.000×1". */
	public static String counts(List<CashCountLine> lines) {
		if (lines == null || lines.isEmpty()) {
			return "";
		}
		return lines.stream().filter(line -> line.quantity() > 0)
				.map(line -> String.format(Locale.of("vi", "VN"), "%,d×%d", line.denomination(), line.quantity()))
				.collect(Collectors.joining(", "));
	}

	/** Tiền đầu ca, kèm "(ca trước để lại X)" nếu khác số ca trước để lại. */
	public static String opening(CashSessionDto session) {
		String text = Formats.money(session.openingCounted());
		if (session.openingExpected() != null
				&& Math.abs(session.openingCounted() - session.openingExpected()) >= StaffParts.EPSILON) {
			text += " (ca trước để lại " + Formats.money(session.openingExpected()) + ")";
		}
		return text;
	}

	// ---------------------------------------------------------------- kết toán ngày

	/** Câu báo dưới bảng số liệu ngày ({@code null}: chưa có số liệu). */
	public static String previewMessage(DayClosePreviewDto preview) {
		if (preview == null) {
			return null;
		}
		if (preview.dayCloseId() != null) {
			return "Ngày này đã kết toán: phiếu " + preview.dayCloseId();
		}
		if (!preview.blockers().isEmpty()) {
			return "Chưa chốt được:\n- " + String.join("\n- ", preview.blockers());
		}
		return "Ngày này đã đủ điều kiện kết toán";
	}

	public static Tone previewTone(DayClosePreviewDto preview) {
		if (preview == null) {
			return Tone.NEUTRAL;
		}
		if (preview.dayCloseId() != null) {
			return Tone.INFO;
		}
		return preview.blockers().isEmpty() ? Tone.SUCCESS : Tone.DANGER;
	}

	/** Lệch máy POS so với hệ thống: "Khớp so với hệ thống", "Thiếu 10.000đ so với hệ thống". */
	public static String atmDifference(Double atmSettlement, DayClosePreviewDto preview) {
		if (atmSettlement == null || preview == null || preview.totals() == null) {
			return "";
		}
		return StaffParts.varianceText(atmSettlement - preview.totals().atmIn()) + " so với hệ thống";
	}

	/**
	 * Kiểm tra trước khi chốt (trên luồng JavaFX): {@code null} nếu được, hoặc lời báo.
	 *
	 * @param storeId, date cửa hàng, ngày đang chọn (số liệu phải khớp, không phải của lựa chọn cũ)
	 */
	public static String closeError(DayClosePreviewDto preview, String storeId, LocalDate date) {
		if (preview == null || storeId == null || date == null || !preview.storeId().equals(storeId)
				|| !preview.businessDate().equals(date)) {
			return "Vui lòng chờ tải xong số liệu ngày";
		}
		if (preview.dayCloseId() != null) {
			return "Ngày này đã kết toán: phiếu " + preview.dayCloseId();
		}
		if (!preview.blockers().isEmpty()) {
			return "Chưa chốt được ngày này:\n- " + String.join("\n- ", preview.blockers());
		}
		return null;
	}

	/** Lỗi ô tiền máy POS ({@code null}: hợp lệ). */
	public static String atmError(Double atmSettlement) {
		return atmSettlement == null || atmSettlement < 0
				? "Vui lòng nhập tổng tiền theo phiếu chốt máy POS (0 nếu không có)"
				: null;
	}
}
