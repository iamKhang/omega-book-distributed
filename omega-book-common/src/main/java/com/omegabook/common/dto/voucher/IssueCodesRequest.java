package com.omegabook.common.dto.voucher;

import java.util.List;

import jakarta.validation.constraints.Size;

/**
 * Phát hành mã chưa phát hành của một đợt đang chạy. Chọn đúng MỘT cách:
 * <ul>
 * <li>{@code all = true}: mọi mã chưa phát hành của đợt;</li>
 * <li>{@code codeIds}: các mã được chọn;</li>
 * <li>{@code fromCode}, {@code toCode}: khoảng mã theo thứ tự tạo (thứ tự trong danh sách, file xuất, phiếu in);</li>
 * <li>{@code customerId}: hệ thống lấy một mã chưa phát hành, gắn cho khách (bắt buộc với đợt gắn khách).</li>
 * </ul>
 * Mã không ở trạng thái chưa phát hành trong lựa chọn bị bỏ qua (đếm trong {@code skipped}).
 *
 * @param note ghi chú phát hành (ví dụ "Tặng khách hội sách"), tối đa 200 kí tự
 */
public record IssueCodesRequest(boolean all, List<Long> codeIds, String fromCode, String toCode, String customerId,
		@Size(max = 200, message = "Ghi chú tối đa 200 kí tự") String note) {

	public IssueCodesRequest {
		codeIds = codeIds == null ? List.of() : List.copyOf(codeIds);
	}

	public static IssueCodesRequest allCodes(String note) {
		return new IssueCodesRequest(true, null, null, null, null, note);
	}

	public static IssueCodesRequest codes(List<Long> codeIds, String note) {
		return new IssueCodesRequest(false, codeIds, null, null, null, note);
	}

	public static IssueCodesRequest range(String fromCode, String toCode, String note) {
		return new IssueCodesRequest(false, null, fromCode, toCode, null, note);
	}

	public static IssueCodesRequest customer(String customerId, String note) {
		return new IssueCodesRequest(false, null, null, null, customerId, note);
	}
}
