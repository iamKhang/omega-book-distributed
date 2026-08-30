package com.omegabook.client.print;

import java.util.ArrayList;
import java.util.List;

import com.omegabook.client.session.ClientContext;
import com.omegabook.common.dto.admin.CompanyInfoDto;

/**
 * Thông tin doanh nghiệp in trên hoá đơn, phiếu (màn hình Quản trị hệ thống › Thông tin doanh nghiệp). Ô nào để
 * trống thì không in dòng đó; tên để trống thì dùng tên mặc định để đầu phiếu không bao giờ trống.
 */
public record Letterhead(CompanyInfoDto company) {

	public Letterhead {
		company = company == null ? CompanyInfoDto.DEFAULT : company;
	}

	/** Thông tin của phiên đăng nhập hiện tại (có thể gọi server lần đầu: không gọi trên luồng giao diện). */
	public static Letterhead current() {
		return new Letterhead(ClientContext.company());
	}

	/** Tên doanh nghiệp, ví dụ "Omega Book". */
	public String name() {
		return blank(company.name()) ? CompanyInfoDto.DEFAULT.name() : company.name().strip();
	}

	/** Tên viết hoa in đầu phiếu, ví dụ "OMEGA BOOK". */
	public String heading() {
		return new CompanyInfoDto(name(), null, null, null, null, null, null).heading();
	}

	/** Khẩu hiệu trong ngoặc kép, {@code null} nếu không có. */
	public String slogan() {
		return blank(company.slogan()) ? null : "\"" + company.slogan().strip() + "\"";
	}

	/** Dòng mã số thuế và website, {@code null} nếu cả hai trống. */
	public String legalLine() {
		List<String> parts = new ArrayList<>();
		if (!blank(company.taxCode())) {
			parts.add("MST: " + company.taxCode().strip());
		}
		if (!blank(company.website())) {
			parts.add(company.website().strip());
		}
		return parts.isEmpty() ? null : String.join("  ·  ", parts);
	}

	/** Địa chỉ trụ sở, {@code null} nếu trống. */
	public String address() {
		return blank(company.address()) ? null : company.address().strip();
	}

	/** "Tổng đài góp ý/khiếu nại: ...", {@code null} nếu không có hotline. */
	public String hotlineLine() {
		return blank(company.hotline()) ? null : "Tổng đài góp ý/khiếu nại: " + company.hotline().strip();
	}

	/** Lời chào cuối hoá đơn, {@code null} nếu trống. */
	public String footer() {
		return blank(company.receiptFooter()) ? null : company.receiptFooter().strip();
	}

	static boolean blank(String value) {
		return value == null || value.isBlank();
	}
}
