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
		@DefaultValue ClientUpdates clientUpdates, @DefaultValue Payments payments, @DefaultValue Devices devices,
		@DefaultValue PettyCash pettyCash, @DefaultValue InitialAdmin initialAdmin,
		@DefaultValue DemoData demoData) {

	/**
	 * Dữ liệu mẫu để trình diễn (xem docs/du-lieu-mau.md). Chỉ sinh trên CSDL chưa có hoá đơn nào, một lần duy nhất.
	 *
	 * @param enabled {@code true}: lúc khởi động, sinh dữ liệu mẫu nếu CSDL chưa từng sinh và chưa có hoá đơn
	 * @param scale   tỉ lệ khối lượng so với bản đầy đủ (1.0); test dùng số nhỏ hơn cho nhanh
	 * @param days    số ngày kinh doanh giả lập, tính lùi từ hôm nay
	 */
	public record DemoData(@DefaultValue("false") boolean enabled, @DefaultValue("1.0") double scale,
			@DefaultValue("183") int days) {
	}

	/**
	 * Khởi tạo lần đầu (CSDL chưa có nhân viên nào): cửa hàng ST001, tài khoản Quản trị hệ thống, khách lẻ, "Quầy 1".
	 * Có nhân viên rồi thì không còn tác dụng. Giá trị trống được coi như chưa đặt (lấy mặc định).
	 *
	 * @param enabled      {@code false}: không bao giờ khởi tạo (ví dụ sắp chuyển dữ liệu từ hệ thống cũ)
	 * @param employeeId   tên đăng nhập (mã nhân viên) của tài khoản Quản trị; lưu ở dạng chữ hoa như mọi mã, lúc đăng
	 *                     nhập không phân biệt hoa thường
	 * @param password     mật khẩu ban đầu của tài khoản đó (không qua chính sách mật khẩu; đổi sau khi đăng nhập)
	 * @param storeName    tên cửa hàng đầu tiên
	 * @param storeAddress địa chỉ cửa hàng đầu tiên
	 */
	public record InitialAdmin(@DefaultValue("true") boolean enabled, @DefaultValue("admin") String employeeId,
			@DefaultValue("admin") String password, @DefaultValue("Omega Book") String storeName,
			@DefaultValue("") String storeAddress) {

		/** Không in mật khẩu (record tự sinh toString có mọi trường). */
		@Override
		public String toString() {
			return "InitialAdmin[enabled=" + enabled + ", employeeId=" + employeeId + ", storeName=" + storeName
					+ ", storeAddress=" + storeAddress + "]";
		}
	}

	/**
	 * Phiếu thu, phiếu chi quỹ tiền mặt (V17).
	 *
	 * @param approvalLimit giá trị mặc định của Cài đặt hệ thống "Hạn mức phiếu chi không cần duyệt" (đồng)
	 */
	public record PettyCash(@DefaultValue("500000") int approvalLimit) {
	}

	/**
	 * Máy quầy web.
	 *
	 * @param cookieSecure cookie mã máy chỉ gửi qua https (tắt khi chạy thử bằng http trên máy khác localhost)
	 * @param cookieMaxAge thời hạn cookie trên trình duyệt
	 */
	public record Devices(@DefaultValue("true") boolean cookieSecure, @DefaultValue("3650d") Duration cookieMaxAge) {
	}

	/**
	 * @param bootstrapAdmin mã nhân viên được gán Quản trị hệ thống khi chưa có ai giữ vai trò này (lần đầu chạy
	 *                       sau V5). Có Quản trị rồi thì không còn tác dụng.
	 */
	public record Security(@DefaultValue Jwt jwt, String bootstrapAdmin, @DefaultValue Web web) {
	}

	/**
	 * Đăng nhập bản web bằng cookie.
	 *
	 * @param cookieSecure cookie phiên đăng nhập, cookie chống CSRF chỉ gửi qua https (tắt khi chạy thử bằng http trên
	 *                     máy khác localhost). Cookie mã máy quầy ({@link Devices#cookieSecure()}) mặc định theo cùng
	 *                     giá trị.
	 */
	public record Web(@DefaultValue("true") boolean cookieSecure) {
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
	 * Nơi lưu file của server.
	 *
	 * @param dir          thư mục gốc lưu file trên máy chủ (ảnh sản phẩm: {@code {dir}/products/{productId}/...}).
	 *                     Đường dẫn tương đối tính từ thư mục chạy server. Với {@code type=local}, sao lưu phải gồm cả
	 *                     thư mục này; với {@code type=s3} thư mục chỉ còn giữ file tạm (ảnh của lần nhập Excel đang
	 *                     chờ, gói phát hành đang kiểm tra).
	 * @param type         {@code local} (mặc định, trống cũng là local) hoặc {@code s3}: nơi lưu ảnh sản phẩm và file
	 *                     của bản phát hành máy quầy
	 * @param migrateLocal {@code true} với {@code type=s3}: lúc khởi động chép mọi file mà CSDL đang trỏ tới từ
	 *                     {@code dir} lên S3 nếu trên S3 chưa có (chạy lại bao nhiêu lần cũng được)
	 * @param s3           cấu hình S3 / MinIO, chỉ dùng khi {@code type=s3}
	 */
	public record Storage(@DefaultValue("./omega-data") Path dir, String type, Boolean migrateLocal,
			@DefaultValue S3 s3) {

		public boolean migrateLocalOrDefault() {
			return Boolean.TRUE.equals(migrateLocal);
		}
	}

	/**
	 * S3 / MinIO. Khoá truy cập chỉ đọc từ biến môi trường; không ghi vào CSDL, nhật ký, phản hồi API. Giá trị trống
	 * được coi như chưa đặt (lấy mặc định).
	 *
	 * @param endpoint       địa chỉ server gọi S3 (https://s3.example.vn; có thể là địa chỉ nội bộ như
	 *                       http://minio:9000)
	 * @param region         vùng (MinIO không dùng nhưng chữ ký cần một giá trị), mặc định {@code us-east-1}
	 * @param bucket         tên bucket, mặc định {@code omega-book}; server tự tạo nếu chưa có
	 * @param pathStyle      địa chỉ dạng {@code endpoint/bucket/khoá} (MinIO), mặc định {@code true}; {@code false}:
	 *                       {@code bucket.endpoint/khoá}
	 * @param publicUrl      địa chỉ S3 mà trình duyệt thấy, dùng cho địa chỉ ảnh có chữ ký; trống thì là
	 *                       {@code endpoint}
	 * @param presignExpiry  thời hạn của địa chỉ ảnh có chữ ký
	 * @param redirectMaxAge trình duyệt nhớ lời chuyển hướng tới địa chỉ có chữ ký trong bao lâu (phải ngắn hơn
	 *                       {@code presignExpiry})
	 */
	public record S3(String endpoint, String region, String bucket, String accessKey, String secretKey,
			Boolean pathStyle, String publicUrl, @DefaultValue("15m") Duration presignExpiry,
			@DefaultValue("10m") Duration redirectMaxAge) {

		public String regionOrDefault() {
			return notBlank(region) ? region.strip() : "us-east-1";
		}

		public String bucketOrDefault() {
			return notBlank(bucket) ? bucket.strip() : "omega-book";
		}

		public boolean pathStyleOrDefault() {
			return !Boolean.FALSE.equals(pathStyle);
		}

		/** Không in khoá truy cập (record tự sinh toString có mọi trường). */
		@Override
		public String toString() {
			return "S3[endpoint=" + endpoint + ", region=" + regionOrDefault() + ", bucket=" + bucketOrDefault()
					+ ", pathStyle=" + pathStyleOrDefault() + ", publicUrl=" + publicUrl + ", configured="
					+ (notBlank(endpoint) && notBlank(accessKey) && notBlank(secretKey)) + "]";
		}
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

	/**
	 * Thanh toán qua cổng (V15). Mọi khoá chỉ đọc từ biến môi trường; không ghi vào CSDL, nhật ký, phản hồi API. Cổng
	 * nào thiếu thông tin thì tắt (máy quầy không hiện nút).
	 *
	 * @param publicBaseUrl     địa chỉ công khai của server (https://...) để cổng gọi về (webhook/IPN) và đưa khách về
	 *                          sau khi trả trên trang của cổng; trống thì không đăng kí gọi về, server tự hỏi cổng
	 * @param expiry            thời hạn của mã QR
	 * @param pollInterval      khoảng tối thiểu giữa hai lần server hỏi cổng cho cùng một mã khi máy quầy đang chờ
	 * @param reconcileInterval chu kì tác vụ nền hỏi cổng các mã còn chờ, mã đã huỷ gần đây, khoản hoàn chưa rõ
	 * @param lateWindow        sau khi mã bị huỷ / hết hạn, server còn hỏi cổng trong khoảng này để bắt tiền tới muộn
	 * @param closeGrace        mã đã quá hạn chưa tới khoảng này thì vẫn chặn kết ca (tiền có thể đang về)
	 * @param connectTimeout    thời gian chờ kết nối tới cổng
	 * @param requestTimeout    thời gian chờ cổng trả lời
	 * @param reconcileEnabled  bật tác vụ nền (test tắt để tự gọi)
	 */
	public record Payments(String publicBaseUrl, @DefaultValue("10m") Duration expiry,
			@DefaultValue("3s") Duration pollInterval, @DefaultValue("60s") Duration reconcileInterval,
			@DefaultValue("24h") Duration lateWindow, @DefaultValue("2m") Duration closeGrace,
			@DefaultValue("5s") Duration connectTimeout, @DefaultValue("15s") Duration requestTimeout,
			@DefaultValue("true") boolean reconcileEnabled, @DefaultValue PayOs payos, @DefaultValue Momo momo) {
	}

	/**
	 * payOS (https://payos.vn). payOS không có môi trường thử: tiền chuyển là tiền thật (thử bằng số tiền nhỏ).
	 *
	 * @param baseUrl địa chỉ API (mặc định của payOS; test trỏ về máy chủ giả)
	 */
	public record PayOs(String clientId, String apiKey, String checksumKey,
			@DefaultValue("https://api-merchant.payos.vn") String baseUrl) {

		public boolean configured() {
			return notBlank(clientId) && notBlank(apiKey) && notBlank(checksumKey);
		}

		@Override
		public String toString() {
			return "PayOs[baseUrl=" + baseUrl + ", configured=" + configured() + "]";
		}
	}

	/**
	 * Ví MoMo, cổng thanh toán API v2.
	 *
	 * @param endpoint    địa chỉ API: {@code https://test-payment.momo.vn} (môi trường thử) hoặc
	 *                    {@code https://payment.momo.vn} (thật)
	 * @param requestType {@code captureWallet} (khách quét QR bằng ứng dụng MoMo)
	 */
	public record Momo(@DefaultValue("https://test-payment.momo.vn") String endpoint, String partnerCode,
			String accessKey, String secretKey, @DefaultValue("captureWallet") String requestType,
			@DefaultValue("Omega Book") String partnerName) {

		public boolean configured() {
			return notBlank(endpoint) && notBlank(partnerCode) && notBlank(accessKey) && notBlank(secretKey);
		}

		/** Môi trường thử của MoMo (tiền không thật). */
		public boolean sandbox() {
			return endpoint != null && endpoint.contains("test-payment.momo.vn");
		}

		@Override
		public String toString() {
			return "Momo[endpoint=" + endpoint + ", partnerCode=" + partnerCode + ", configured=" + configured() + "]";
		}
	}

	private static boolean notBlank(String value) {
		return value != null && !value.isBlank();
	}
}
