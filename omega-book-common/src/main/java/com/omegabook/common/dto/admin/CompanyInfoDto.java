package com.omegabook.common.dto.admin;

/**
 * Thông tin doanh nghiệp in trên hoá đơn, phiếu đổi trả, phiếu quỹ, phiếu voucher. Tên, địa chỉ, số điện thoại của
 * từng cửa hàng in theo cửa hàng; trường trống thì không in dòng đó.
 *
 * @param name           tên doanh nghiệp (dòng đầu hoá đơn)
 * @param slogan         khẩu hiệu dưới tên
 * @param taxCode        mã số thuế
 * @param address        địa chỉ trụ sở (in khi cửa hàng không có địa chỉ, và trên phiếu voucher)
 * @param hotline        tổng đài góp ý, khiếu nại
 * @param receiptFooter  lời chào cuối hoá đơn
 */
public record CompanyInfoDto(String name, String slogan, String taxCode, String address, String hotline,
		String website, String receiptFooter) {

	/** Dùng khi chưa tải được từ server (giống nội dung in của các bản trước). */
	public static final CompanyInfoDto DEFAULT = new CompanyInfoDto("Omega Book",
			"Hãy xem sách như là một loại Vitamin", null, "12 Nguyễn Văn Bảo, Phường 4, Gò Vấp, Hồ Chí Minh",
			"1800 0000", null, "Cảm ơn quý khách. Hẹn gặp lại");

	/** Tên viết hoa để in đầu phiếu. */
	public String heading() {
		return name == null || name.isBlank() ? "" : name.strip().toUpperCase(java.util.Locale.forLanguageTag("vi"));
	}
}
