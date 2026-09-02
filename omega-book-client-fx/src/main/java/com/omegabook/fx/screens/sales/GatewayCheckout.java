package com.omegabook.fx.screens.sales;

import java.util.Optional;

import com.omegabook.client.api.ApiException;
import com.omegabook.client.session.ClientContext;
import com.omegabook.common.dto.cash.Confirmation;
import com.omegabook.common.dto.payment.ManualConfirmRequest;
import com.omegabook.common.dto.payment.PaymentAttemptDto;
import com.omegabook.common.dto.sales.BillDto;
import com.omegabook.common.dto.sales.CheckoutRequest;
import com.omegabook.common.enums.PaymentAttemptStatus;
import com.omegabook.common.enums.Permission;
import com.omegabook.common.error.ApiErrorCode;
import com.omegabook.fx.concurrent.Tasks;
import com.omegabook.fx.ui.Toasts;
import com.omegabook.fx.ui.Ui;
import com.omegabook.fx.view.Form;
import com.omegabook.fx.view.FormDialog;

import javafx.animation.Animation;
import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TextField;
import javafx.scene.layout.VBox;
import javafx.util.Duration;

/**
 * Thanh toán qua cổng PayOS / MoMo ở máy quầy: tạo mã, hỏi server trạng thái mỗi {@link #POLL_PROPERTY} mili giây
 * (server tự hỏi cổng nếu webhook chưa tới), đếm ngược, huỷ mã, tạo lại mã, xác nhận tay. Hoá đơn do server tạo khi
 * cổng xác nhận đã nhận đủ tiền; máy quầy chỉ in hoá đơn server trả về, không tự kết thúc đơn.
 */
final class GatewayCheckout implements CheckoutPanel.GatewayActions {

	/** Chu kì hỏi trạng thái (mili giây), mặc định 2 giây; test đặt ngắn hơn. */
	static final String POLL_PROPERTY = "omega.payment.poll-millis";

	interface Listener {
		/** Đã nhận tiền và server đã tạo hoá đơn. */
		void paid(BillDto bill, boolean fromDraft);

		/** Không tạo được mã (lỗi chung: hết hàng, chưa mở ca...). */
		void failed(Throwable error);
	}

	private final CheckoutPanel panel;
	private final Listener listener;
	private final Timeline poll;
	private final Timeline tick = new Timeline(new KeyFrame(Duration.seconds(1), e -> tick()));
	private CheckoutRequest request;
	private boolean polling;
	private boolean working;

	GatewayCheckout(CheckoutPanel panel, Listener listener) {
		this.panel = panel;
		this.listener = listener;
		long millis = Long.getLong(POLL_PROPERTY, 2000);
		poll = new Timeline(new KeyFrame(Duration.millis(Math.max(100, millis)), e -> poll()));
		poll.setCycleCount(Animation.INDEFINITE);
		tick.setCycleCount(Animation.INDEFINITE);
		panel.attachGateway(this);
	}

	private GatewayPane pane() {
		return panel.gateway();
	}

	private PaymentAttemptDto attempt() {
		return pane().attempt();
	}

	/** Đang có mã chờ khách trả (chặn huỷ đơn, cập nhật ứng dụng...). */
	boolean active() {
		return pane().pending() || working;
	}

	/** Gửi yêu cầu tạo mã (đã kiểm tra báo giá ở hàng đợi của màn hình). Chạy trên luồng nền. */
	PaymentAttemptDto create(CheckoutRequest value) {
		return ClientContext.api().startPayment(value);
	}

	/** Mã đã tạo (luồng JavaFX). */
	void started(CheckoutRequest value, PaymentAttemptDto created) {
		request = value;
		panel.submitFinished();
		show(created);
	}

	/** Tạo mã thất bại (luồng JavaFX). */
	void startFailed(Throwable error) {
		panel.submitFinished();
		if (error instanceof ApiException api && (api.is(ApiErrorCode.PAYMENT_GATEWAY_ERROR)
				|| api.is(ApiErrorCode.PAYMENT_PROVIDER_DISABLED) || api.is(ApiErrorCode.PAYMENT_PENDING)
				|| api.is(ApiErrorCode.PAYMENT_METHOD_NOT_SUPPORTED))) {
			panel.showProblem("Không tạo được mã thanh toán: " + api.getMessage());
			return;
		}
		listener.failed(error);
	}

	private void show(PaymentAttemptDto value) {
		if (attempt() != null && !attempt().attemptId().equals(value.attemptId())
				&& attempt().status() == PaymentAttemptStatus.PAID) {
			return; // kết quả cũ tới muộn
		}
		pane().show(value);
		panel.gatewayChanged();
		if (value.status() == PaymentAttemptStatus.PENDING) {
			if (poll.getStatus() != Animation.Status.RUNNING) {
				poll.play();
				tick.play();
			}
			return;
		}
		stop();
		if (value.status() == PaymentAttemptStatus.PAID) {
			if (value.bill() != null) {
				listener.paid(value.bill(), request != null && request.draftId() != null);
			} else {
				panel.showProblem(GatewayPane.paidWithoutBill(value));
			}
		}
	}

	private void stop() {
		poll.stop();
		tick.stop();
	}

	private void tick() {
		pane().tick();
	}

	private void poll() {
		PaymentAttemptDto current = attempt();
		if (current == null || polling || working || !pane().pending()) {
			return;
		}
		polling = true;
		String id = current.attemptId();
		Tasks.call(() -> ClientContext.api().payment(id)).onSuccess(result -> {
			polling = false;
			if (attempt() != null && attempt().attemptId().equals(id) && pane().pending()) {
				show(result);
			}
		}).onError(error -> {
			polling = false;
			pane().offline();
		}).start();
	}

	@Override
	public void cancel() {
		cancel(false);
	}

	private void cancel(boolean closing) {
		PaymentAttemptDto current = attempt();
		if (current == null || !pane().pending() || working) {
			return;
		}
		working = true;
		stop();
		Tasks.call(() -> ClientContext.api().cancelPayment(current.attemptId(), "Thu ngân huỷ mã")).onSuccess(result -> {
			working = false;
			if (closing && result.status() == PaymentAttemptStatus.PAID) {
				// Khách trả đúng lúc thu ngân đóng bảng: vẫn hoàn tất đơn
				Toasts.info("Khách đã trả trước khi huỷ mã " + current.attemptId());
			}
			show(result);
		}).onError(error -> {
			working = false;
			if (closing) {
				Toasts.error("Chưa huỷ được mã " + current.attemptId() + ", mã sẽ tự hết hạn: ", error);
			} else {
				Toasts.error("Không huỷ được mã: ", error);
				show(current);
			}
		}).start();
	}

	@Override
	public void regenerate() {
		PaymentAttemptDto current = attempt();
		if (current == null || request == null || working) {
			return;
		}
		if (pane().pending()) {
			// Huỷ mã cũ trước: khách đã trả mã cũ thì hoàn tất đơn, không tạo mã mới
			working = true;
			stop();
			Tasks.call(() -> ClientContext.api().cancelPayment(current.attemptId(), "Tạo lại mã")).onSuccess(result -> {
				working = false;
				if (result.status() == PaymentAttemptStatus.PAID) {
					show(result);
				} else {
					pane().show(result);
					createAgain();
				}
			}).onError(error -> {
				working = false;
				Toasts.error("Không huỷ được mã cũ: ", error);
				show(current);
			}).start();
		} else {
			createAgain();
		}
	}

	private void createAgain() {
		CheckoutRequest again = request;
		working = true;
		pane().creating();
		Tasks.call(() -> create(again)).onSuccess(created -> {
			working = false;
			show(created);
		}).onError(error -> {
			working = false;
			startFailed(error);
			if (attempt() != null) {
				pane().show(attempt());
			}
		}).start();
	}

	@Override
	public void manualConfirm() {
		PaymentAttemptDto current = attempt();
		if (current == null || working || current.status() == PaymentAttemptStatus.PAID) {
			return;
		}
		boolean needsApprover = !ClientContext.canAt(Permission.PAYMENT_MANUAL_CONFIRM, ClientContext.homeStoreId());
		Form form = new Form(2);
		TextField note = form.add("Bằng chứng đã nhận tiền", new TextField()).required().control();
		note.setId("manual-note");
		note.setPromptText("Ví dụ: đã thấy tiền vào tài khoản cửa hàng lúc 10:42");
		TextField reference = form.add("Mã giao dịch (nếu có)", new TextField()).control();
		reference.setId("manual-reference");
		TextField approverId = new TextField();
		PasswordField approverPassword = new PasswordField();
		if (needsApprover) {
			approverId = form.add("Mã quản lí xác nhận", approverId).required().control();
			approverId.setId("manual-approver-id");
			approverPassword = form.add("Mật khẩu quản lí", approverPassword).required().control();
			approverPassword.setId("manual-approver-password");
		}
		TextField approverIdField = approverId;
		PasswordField approverPasswordField = approverPassword;
		VBox content = new VBox(Ui.SPACE_3, Ui.label("Chỉ dùng khi chắc chắn tiền " + SalesText.money(current.amount())
				+ " đã vào tài khoản của cửa hàng (xem trên ứng dụng ngân hàng / MoMo của cửa hàng) mà cổng chưa báo. "
				+ "Đơn được tạo ngay, giao dịch được đánh dấu để đối soát; ghi nhật kí người xác nhận.", "text-muted"),
				form);
		((javafx.scene.control.Label) content.getChildren().get(0)).setWrapText(true);
		content.setMaxWidth(520);
		working = true;
		stop();
		Optional<PaymentAttemptDto> result = FormDialog.create(panel.node(), "Xác nhận đã nhận tiền " + current.attemptId(),
				content, "Xác nhận đã nhận tiền", () -> {
					if (!form.validate()) {
						return null;
					}
					Confirmation approver = needsApprover
							? new Confirmation(approverIdField.getText().trim(), approverPasswordField.getText())
							: null;
					ManualConfirmRequest body = new ManualConfirmRequest(note.getText().trim(),
							reference.getText().isBlank() ? null : reference.getText().trim(), approver);
					return () -> ClientContext.api().confirmPaymentManually(current.attemptId(), body);
				}).dialog().showAndWait();
		working = false;
		if (result.isPresent()) {
			show(result.get());
		} else if (pane().pending()) {
			poll.play();
			tick.play();
			poll();
		}
	}

	@Override
	public void closed() {
		if (pane().pending()) {
			cancel(true);
		} else {
			stop();
		}
	}
}
