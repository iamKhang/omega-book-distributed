package com.omegabook.common.dto.export;

/**
 * Cách ghi một cột (hoặc một ô) khi xuất Excel. Số được ghi thành ô số (cộng được trong Excel); tiền giữ nguyên giá
 * trị, chỉ hiển thị tới đồng; phần trăm là số đã nhân 100 (12,5 nghĩa là 12,5%); ngày gửi dạng {@code yyyy-MM-dd},
 * ngày giờ dạng {@code yyyy-MM-ddTHH:mm[:ss]}.
 */
public enum ExportFormat {
	TEXT, INTEGER, MONEY, PERCENT, DECIMAL, DATE, DATE_TIME
}
