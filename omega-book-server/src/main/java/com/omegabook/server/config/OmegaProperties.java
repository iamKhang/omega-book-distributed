package com.omegabook.server.config;

import java.nio.file.Path;
import java.time.Duration;
import java.time.ZoneId;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.util.unit.DataSize;

/** Cấu hình nghiệp vụ, đọc từ nhóm {@code omega.*} trong application.yml. */
@ConfigurationProperties("omega")
public record OmegaProperties(@DefaultValue("Asia/Ho_Chi_Minh") ZoneId timeZone, @DefaultValue Security security,
		@DefaultValue Sales sales, @DefaultValue Returns returns, @DefaultValue Storage storage,
		@DefaultValue Catalog catalog, @DefaultValue Vouchers vouchers, @DefaultValue ProductImport productImport,
		@DefaultValue ClientUpdates clientUpdates) {

	/**
	 * @param bootstrapAdmin mã nhân viên được gán Quản trị hệ thống khi chưa có ai giữ vai trò này (lần đầu chạy
	 *                       sau V5). Có Quản trị rồi thì không còn tác dụng.
	 */
	public record Security(@DefaultValue Jwt jwt, String bootstrapAdmin) {
	}

	/**
	 * @param secret khóa HMAC ký token (>= 32 byte). Bỏ trống thì sinh ngẫu nhiên lúc khởi động.
	 */
	public record Jwt(String secret, @DefaultValue("omega-book-server") String issuer,
			@DefaultValue("12h") Duration ttl) {
	}

	public record Sales(@DefaultValue("KH000000000") String defaultCustomerId,
			@DefaultValue("5") int maxDraftsPerEmployee, @DefaultValue DraftCleanup draftCleanup) {
	}

	/**
	 * @param windowDays số ngày (tính từ ngày mua) khách còn được đổi trả
	 * @param refundDays số ngày kế toán phải chuyển khoản hoàn tiền, tính từ lúc đơn được xác nhận
	 */
	public record Returns(@DefaultValue("7") int windowDays, @DefaultValue("7") int refundDays) {
	}

	/**
	 * @param dir thư mục gốc lưu file trên máy chủ (ảnh sản phẩm: {@code {dir}/products/{productId}/...}). Đường
	 *            dẫn tương đối tính từ thư mục chạy server. Sao lưu phải gồm cả thư mục này.
	 */
	public record Storage(@DefaultValue("./omega-data") Path dir) {
	}

	/**
	 * @param maxImagesPerProduct số ảnh tối đa của một sản phẩm
	 * @param maxImageBytes       dung lượng tối đa của một ảnh
	 */
	public record Catalog(@DefaultValue("10") int maxImagesPerProduct, @DefaultValue("5MB") DataSize maxImageBytes) {
	}

	/**
	 * Chống dò mã voucher: nhân viên nhập sai (mã không có, chưa phát hành, đã huỷ, sai định dạng) đủ
	 * {@code maxFailedAttempts} lần trong {@code failedAttemptWindow} thì bị khoá ô voucher cho tới khi quản lí mở khoá
	 * hoặc các lần sai cũ ra khỏi khoảng thời gian đếm.
	 */
	public record Vouchers(@DefaultValue("5") int maxFailedAttempts,
			@DefaultValue("10m") Duration failedAttemptWindow) {
	}

	/**
	 * Nhập sản phẩm từ Excel (giai đoạn 9).
	 *
	 * @param maxRows       số dòng dữ liệu tối đa của một file (cộng cả sheet sách và văn phòng phẩm)
	 * @param maxFileSize   dung lượng file tối đa; giới hạn multipart ({@code spring.servlet.multipart.*}) phải
	 *                      lớn hơn hoặc bằng
	 * @param ttl           lần tải lên chưa ghi quá thời gian này thì hết hạn, ảnh tạm bị xoá
	 * @param keepFiles     file gốc và ảnh tạm của lần nhập đã ghi được giữ thêm thời gian này (để tải file lỗi)
	 * @param maxImageEdge  ảnh có cạnh dài hơn số pixel này được thu nhỏ về đúng số này, lưu JPEG
	 * @param jpegQuality   chất lượng JPEG khi thu nhỏ (0..1)
	 * @param cleanupEnabled bật tác vụ dọn theo lịch (test tắt để tự gọi)
	 * @param cleanupCron   lịch dọn lần nhập hết hạn
	 */
	public record ProductImport(@DefaultValue("1000") int maxRows, @DefaultValue("50MB") DataSize maxFileSize,
			@DefaultValue("24h") Duration ttl, @DefaultValue("24h") Duration keepFiles,
			@DefaultValue("1600") int maxImageEdge, @DefaultValue("0.85") float jpegQuality,
			@DefaultValue("true") boolean cleanupEnabled, @DefaultValue("0 0 * * * *") String cleanupCron) {
	}

	/**
	 * Máy chủ phát bản cập nhật máy quầy (V14).
	 *
	 * @param publicKey       khoá công khai phát hành (Base64 một dòng, hoặc đường dẫn tới file
	 *                        {@code release-public-key.txt}); có thì gói tải lên phải có chữ ký đúng, trống thì máy chủ
	 *                        không kiểm tra chữ ký (máy quầy vẫn luôn kiểm tra bằng khoá ghim trong bộ cài)
	 * @param allowDevClients bản build từ mã nguồn (phiên bản {@code dev}) được đăng nhập khi nền tảng có phiên bản tối
	 *                        thiểu; chưa đặt phiên bản tối thiểu thì mọi bản đều đăng nhập được
	 * @param maxBundleSize   dung lượng tối đa của gói tải lên; giới hạn multipart ({@code spring.servlet.multipart.*})
	 *                        phải lớn hơn hoặc bằng
	 */
	public record ClientUpdates(String publicKey, @DefaultValue("false") boolean allowDevClients,
			@DefaultValue("300MB") DataSize maxBundleSize) {
	}

	public record DraftCleanup(@DefaultValue("true") boolean enabled, @DefaultValue("24h") Duration maxAge,
			@DefaultValue("0 0 * * * *") String cron) {
	}
}
