package com.omegabook.common.enums;

import java.text.Normalizer;
import java.util.Locale;

/**
 * Vai trò của nhân viên.
 * <p>
 * CSDL cũ lưu vai trò dưới dạng chuỗi tiếng Việt tự do ("Cửa Hàng Trưởng",
 * "Nhân Viên Bán Hàng"; từ giai đoạn 3 có thêm "Kế Toán"). Enum này chuẩn hóa giá trị đó để server phân quyền.
 */
public enum EmployeeRole {
	STORE_MANAGER("Cửa Hàng Trưởng"),
	SALES_STAFF("Nhân Viên Bán Hàng"),
	/** Kế toán: chỉ xem hóa đơn/đơn đổi trả và xử lí hoàn tiền chuyển khoản, không bán hàng. */
	ACCOUNTANT("Kế Toán");

	private final String displayName;

	EmployeeRole(String displayName) {
		this.displayName = displayName;
	}

	/** Nhân viên bán hàng và cửa hàng trưởng: được bán hàng, tạo và duyệt đơn đổi trả. */
	public boolean canSell() {
		return this == STORE_MANAGER || this == SALES_STAFF;
	}

	/** Tên hiển thị, đồng thời là giá trị được lưu trong cột Employee.role. */
	public String displayName() {
		return displayName;
	}

	/**
	 * Chuyển chuỗi vai trò trong CSDL cũ sang enum. So khớp không phân biệt
	 * hoa/thường và dấu. Giá trị lạ được coi là {@link #SALES_STAFF} (quyền thấp
	 * nhất) để không vô tình cấp quyền quản lý.
	 */
	public static EmployeeRole fromLegacy(String value) {
		if (value == null) {
			return SALES_STAFF;
		}
		String normalized = normalize(value);
		for (EmployeeRole role : values()) {
			if (normalize(role.displayName).equals(normalized) || role.name().equalsIgnoreCase(value.trim())) {
				return role;
			}
		}
		return SALES_STAFF;
	}

	private static String normalize(String value) {
		String noAccent = Normalizer.normalize(value.trim(), Normalizer.Form.NFD).replaceAll("\\p{M}", "")
				.replace('đ', 'd').replace('Đ', 'D');
		return noAccent.replaceAll("\\s+", " ").toLowerCase(Locale.ROOT);
	}
}
