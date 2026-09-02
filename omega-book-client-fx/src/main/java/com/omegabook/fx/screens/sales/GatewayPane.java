package com.omegabook.fx.screens.sales;

import com.omegabook.client.format.Formats;
import com.omegabook.client.print.QrMatrix;
import com.omegabook.common.dto.payment.PaymentAttemptDto;
import com.omegabook.common.enums.PaymentAttemptStatus;
import com.omegabook.common.enums.PaymentMethod;
import com.omegabook.fx.ui.Ui;

import atlantafx.base.theme.Styles;
import javafx.geometry.Pos;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;

/**
 * Phần chuyển khoản PayOS / ví MoMo của bảng thanh toán: mã QR (máy quầy tự vẽ từ chuỗi server trả về), đếm ngược
 * tới lúc mã hết hạn, trạng thái chờ, nút huỷ mã, tạo lại mã, xác nhận tay đã nhận tiền.
 */
final class GatewayPane {

	interface Actions {
		void regenerate();

		void cancel();

		void manualConfirm();
	}

	private static final double QR_SIZE = 232;

	private final VBox root;
	private final Label title = Ui.label("", "ob-gateway-title");
	private final Canvas qr = new Canvas(QR_SIZE, QR_SIZE);
	private final StackPane qrBox = new StackPane(qr);
	private final Label status = Ui.label("", "ob-gateway-status");
	private final Label countdown = Ui.label("", "ob-gateway-countdown");
	private final Label detail = Ui.label("", "ob-gateway-detail");
	private final Label sandbox = Ui.label("", "ob-gateway-sandbox");
	private final Button regenerate = new Button("Tạo lại mã (Alt+R)");
	private final Button cancel = new Button("Huỷ mã (Alt+X)");
	private final Button manual = new Button("Đã nhận tiền? Xác nhận tay (Alt+N)");
	private PaymentAttemptDto attempt;
	/** Mốc (đồng hồ máy, nano giây) mã hết hạn, tính từ số giây còn lại server báo. */
	private long deadlineNanos;

	GatewayPane(Actions actions) {
		title.setId("gateway-title");
		title.setWrapText(true);
		qr.setId("gateway-qr");
		qrBox.getStyleClass().add("ob-gateway-qr");
		qrBox.setMaxSize(StackPane.USE_PREF_SIZE, StackPane.USE_PREF_SIZE);
		status.setId("gateway-status");
		status.setWrapText(true);
		countdown.setId("gateway-countdown");
		detail.setId("gateway-detail");
		detail.setWrapText(true);
		sandbox.setId("gateway-sandbox");
		sandbox.setWrapText(true);
		regenerate.setId("gateway-regenerate");
		cancel.setId("gateway-cancel");
		manual.setId("gateway-manual");
		for (Button button : new Button[] { regenerate, cancel, manual }) {
			button.getStyleClass().add(Styles.SMALL);
			button.setFocusTraversable(false);
		}
		regenerate.setOnAction(e -> actions.regenerate());
		cancel.setOnAction(e -> actions.cancel());
		manual.setOnAction(e -> actions.manualConfirm());
		FlowPane buttons = new FlowPane(8, 8, regenerate, cancel, manual);
		root = new VBox(10, title, qrBox, countdown, status, detail, sandbox, buttons);
		root.setAlignment(Pos.TOP_CENTER);
		root.getStyleClass().add("ob-gateway");
		root.setId("gateway-pane");
		idle(PaymentMethod.PAYOS);
	}

	VBox node() {
		return root;
	}

	PaymentAttemptDto attempt() {
		return attempt;
	}

	/** Mã đang chờ khách trả (chưa hết hạn trên server). */
	boolean pending() {
		return attempt != null && attempt.status() == PaymentAttemptStatus.PENDING;
	}

	/** Chưa có mã cho phương thức này: hướng dẫn tạo mã. */
	void idle(PaymentMethod method) {
		attempt = null;
		title.setText(method == PaymentMethod.MOMO ? "Khách quét mã bằng ứng dụng MoMo"
				: "Khách quét mã VietQR bằng ứng dụng ngân hàng bất kì");
		clearQr();
		Ui.show(false, qrBox, countdown, detail, sandbox, regenerate, cancel, manual);
		status.setText("Bấm Enter hoặc \"Tạo mã QR\" để tạo mã cho đúng số tiền của đơn");
		status.getStyleClass().removeAll("waiting", "done", "stopped");
	}

	/** Đang gửi yêu cầu tạo mã. */
	void creating() {
		status.setText("Đang tạo mã thanh toán…");
		Ui.show(false, regenerate, cancel, manual);
	}

	void show(PaymentAttemptDto value) {
		boolean newCode = attempt == null || !attempt.attemptId().equals(value.attemptId());
		attempt = value;
		deadlineNanos = System.nanoTime() + value.secondsLeft() * 1_000_000_000L;
		boolean isPending = value.status() == PaymentAttemptStatus.PENDING;
		status.getStyleClass().removeAll("waiting", "done", "stopped");
		if (isPending && value.qrCode() != null && (newCode || !qrBox.isVisible())) {
			drawQr(value.qrCode());
		}
		if (!isPending) {
			clearQr();
		}
		Ui.show(isPending && value.qrCode() != null, qrBox);
		Ui.show(isPending, countdown, cancel);
		Ui.show(value.status() != PaymentAttemptStatus.PAID, regenerate);
		Ui.show(isPending || value.status() == PaymentAttemptStatus.EXPIRED, manual);
		detail.setText("Số tiền " + Formats.money(value.amount()) + " · nội dung " + value.description() + " · mã "
				+ value.attemptId());
		Ui.show(true, detail);
		sandbox.setText("Cổng " + value.provider().displayName()
				+ " đang ở môi trường thử: dùng ứng dụng thử của cổng, không trừ tiền thật");
		Ui.show(value.sandbox(), sandbox);
		switch (value.status()) {
		case PENDING -> {
			status.setText("Đang chờ khách thanh toán…");
			status.getStyleClass().add("waiting");
		}
		case PAID -> {
			status.setText(value.bill() != null ? "Đã nhận tiền, đang in hoá đơn" : paidWithoutBill(value));
			status.getStyleClass().add(value.bill() != null ? "done" : "stopped");
		}
		case EXPIRED -> {
			status.setText("Mã đã hết hạn, khách chưa trả. Bấm \"Tạo lại mã\" (Alt+R) nếu khách vẫn muốn trả qua "
					+ value.provider().displayName() + ", hoặc chọn hình thức khác");
			status.getStyleClass().add("stopped");
		}
		case CANCELLED -> {
			status.setText("Đã huỷ mã. Có thể tạo lại mã hoặc chọn hình thức khác");
			status.getStyleClass().add("stopped");
		}
		case FAILED -> {
			status.setText("Cổng " + value.provider().displayName() + " báo lỗi, chưa thu tiền. Tạo lại mã hoặc chọn"
					+ " hình thức khác");
			status.getStyleClass().add("stopped");
		}
		}
		tick();
	}

	static String paidWithoutBill(PaymentAttemptDto value) {
		return "Đã nhận tiền nhưng chưa tạo được hoá đơn"
				+ (value.issueDetail() == null ? "" : ": " + value.issueDetail())
				+ ". Không thu thêm tiền của khách; báo quản lí xử lí ở màn hình Đối soát thanh toán (mã "
				+ value.attemptId() + ")";
	}

	/** Lỗi mạng khi hỏi trạng thái: mã vẫn có thể đang chờ, cứ thử lại. */
	void offline() {
		if (pending()) {
			status.setText("Mất kết nối tới máy chủ, đang thử lại… Không thu tiền khác của khách khi chưa rõ kết quả");
		}
	}

	/** Đếm ngược (gọi mỗi giây). */
	void tick() {
		if (!pending()) {
			return;
		}
		long left = Math.max(0, (deadlineNanos - System.nanoTime()) / 1_000_000_000L);
		countdown.setText(left == 0 ? "Mã sắp hết hạn, đang kiểm tra lần cuối…"
				: "Mã hết hạn sau " + String.format("%02d:%02d", left / 60, left % 60));
	}

	String statusText() {
		return status.getText();
	}

	String countdownText() {
		return countdown.getText();
	}

	/** Mã QR đang hiện (cho test). */
	boolean qrShown() {
		return qrBox.isVisible();
	}

	/**
	 * Vẽ mã QR: ô đen trên nền trắng, có viền trắng 4 ô, theo mọi giao diện sáng / tối (camera điện thoại cần đúng
	 * tương phản này, như mã in trên giấy), nên không lấy màu theo theme.
	 */
	private void drawQr(String text) {
		GraphicsContext g = qr.getGraphicsContext2D();
		g.setFill(Color.WHITE);
		g.fillRect(0, 0, QR_SIZE, QR_SIZE);
		QrMatrix matrix;
		try {
			matrix = QrMatrix.encode(text);
		} catch (IllegalArgumentException e) {
			status.setText("Không vẽ được mã QR: mở trang thanh toán của cổng trên điện thoại khách");
			return;
		}
		int cells = matrix.size() + 2 * QrMatrix.QUIET_ZONE;
		double cell = Math.floor(QR_SIZE / cells);
		double offset = (QR_SIZE - cell * cells) / 2 + cell * QrMatrix.QUIET_ZONE;
		g.setFill(Color.BLACK);
		for (int y = 0; y < matrix.size(); y++) {
			for (int x = 0; x < matrix.size(); x++) {
				if (matrix.isDark(x, y)) {
					g.fillRect(offset + x * cell, offset + y * cell, cell, cell);
				}
			}
		}
	}

	private void clearQr() {
		qr.getGraphicsContext2D().clearRect(0, 0, QR_SIZE, QR_SIZE);
	}
}
