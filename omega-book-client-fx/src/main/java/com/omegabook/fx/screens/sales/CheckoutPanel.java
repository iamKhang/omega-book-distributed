package com.omegabook.fx.screens.sales;

import java.util.List;

import com.omegabook.client.format.Formats;
import com.omegabook.common.dto.payment.PaymentProviderDto;

import com.omegabook.common.enums.PaymentMethod;
import com.omegabook.fx.screens.sales.cash.CashDialogs;
import com.omegabook.fx.ui.Drawer;
import com.omegabook.fx.ui.Icons;
import com.omegabook.fx.ui.Ui;

import atlantafx.base.theme.Styles;
import javafx.animation.PauseTransition;
import javafx.util.Duration;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;

/**
 * Bảng thanh toán trượt từ bên phải: số tiền phải trả, chọn tiền mặt/ATM. Tiền mặt: thu ngân chọn số tờ của từng
 * mệnh giá VND khách đưa (bấm vào tờ tiền hoặc Alt+1..9, Alt+0 để thêm một tờ; nút − hoặc Alt+Shift+số để bớt;
 * Alt+Backspace xoá hết), tổng tiền khách đưa, tiền thối và cách thối tính ngay. Enter hoặc "Xác nhận thanh toán" để
 * gửi; Esc để quay lại.
 * <p>
 * Chuyển khoản PayOS (Alt+P) và ví MoMo (Alt+M) chỉ hiện khi server đã cấu hình cổng: Enter tạo mã QR, bảng chờ tới
 * khi cổng báo đã nhận tiền ({@link GatewayPane}). Trong lúc mã đang chờ không đổi được hình thức thanh toán; quay
 * lại (Esc) thì huỷ mã.
 * <p>
 * Bảng nhớ đúng phiên bản báo giá đang hiện ({@link #quoteVersion()}); báo giá đổi khi bảng đang mở thì số tiền được
 * cập nhật, tiền khách đưa bị xoá để thu ngân nhập lại (không thu theo số cũ).
 */
final class CheckoutPanel {

	interface Confirm {
		void confirm(CheckoutPanel panel, PaymentMethod method, Double given);
	}

	/** Thao tác với mã thanh toán qua cổng (do {@link GatewayCheckout} xử lí). */
	interface GatewayActions extends GatewayPane.Actions {
		/** Bảng thanh toán đóng (Esc, Quay lại, thanh toán xong). */
		void closed();
	}

	private final Confirm onConfirm;
	private final Label due = Ui.label("", "ob-pay-due");
	private final VBox lines = new VBox();
	private final ToggleGroup methods = new ToggleGroup();
	private final ToggleButton cash = new ToggleButton("Tiền mặt", Icons.of(SalesIcons.CASH, 18));
	private final ToggleButton atm = new ToggleButton("Thẻ / ATM", Icons.of(SalesIcons.CARD, 18));
	private final ToggleButton payos = new ToggleButton("Chuyển khoản QR", Icons.of(SalesIcons.QR, 18));
	private final ToggleButton momo = new ToggleButton("Ví MoMo", Icons.of(SalesIcons.WALLET, 18));
	private GatewayPane gateway;
	private GatewayActions gatewayActions;
	private final GridPane notes = new GridPane();
	private final int[] counts = new int[CashNotes.VALUES.size()];
	private final Label[] countLabels = new Label[CashNotes.VALUES.size()];
	private final Button[] minusButtons = new Button[CashNotes.VALUES.size()];
	private final Label givenTotal = Ui.label("0 ₫", "ob-given-total");
	private final Button clearNotes = new Button("Xoá hết");
	private final Label changeNotes = Ui.label("", "ob-change-notes");
	private final Label change = Ui.label("0 ₫", "ob-change");
	private final Label changeLabel = Ui.label("Tiền thối lại", "ob-change-label");
	private final Label problem = Ui.label("", "ob-pay-problem");
	private final VBox cashBox;
	private final Button confirm = new Button("Xác nhận thanh toán");
	private final Button back = new Button("Quay lại");
	private final VBox body;
	private final javafx.scene.layout.Pane methodBox;
	private Drawer drawer;
	private double totalDue;
	private long quoteVersion;
	private boolean busy;
	private boolean submitting;

	CheckoutPanel(Confirm onConfirm) {
		this.onConfirm = onConfirm;
		due.setId("checkout-due");
		lines.getStyleClass().add("ob-pay-lines");
		cash.setId("pay-cash");
		atm.setId("pay-atm");
		payos.setId("pay-payos");
		momo.setId("pay-momo");
		cash.setToggleGroup(methods);
		atm.setToggleGroup(methods);
		payos.setToggleGroup(methods);
		momo.setToggleGroup(methods);
		Ui.show(false, payos, momo);
		cash.setSelected(true);
		// Luôn có một phương thức được chọn
		methods.selectedToggleProperty().addListener((obs, old, now) -> {
			if (now == null) {
				old.setSelected(true);
			} else {
				renderMethod();
			}
		});
		javafx.scene.layout.FlowPane method = new javafx.scene.layout.FlowPane(8, 8, cash, atm, payos, momo);
		method.getStyleClass().add("ob-pay-method");

		notes.getStyleClass().add("ob-notes");
		notes.setId("cash-notes");
		for (int i = 0; i < CashNotes.VALUES.size(); i++) {
			notes.add(noteTile(i), i % 2, i / 2);
		}
		for (int c = 0; c < 2; c++) {
			javafx.scene.layout.ColumnConstraints column = new javafx.scene.layout.ColumnConstraints();
			column.setPercentWidth(50);
			column.setHgrow(Priority.ALWAYS);
			notes.getColumnConstraints().add(column);
		}
		givenTotal.setId("cash-given");
		clearNotes.setId("cash-clear");
		clearNotes.getStyleClass().addAll(Styles.FLAT, Styles.SMALL);
		clearNotes.setFocusTraversable(false);
		clearNotes.setOnAction(e -> clearCounts());
		change.setId("checkout-change");
		changeNotes.setId("checkout-change-notes");
		changeNotes.setWrapText(true);
		problem.setId("checkout-problem");
		problem.setWrapText(true);
		VBox changeBox = new VBox(2, changeLabel, change, changeNotes);
		changeBox.getStyleClass().add("ob-change-box");
		javafx.scene.layout.Region spacer = new javafx.scene.layout.Region();
		HBox.setHgrow(spacer, Priority.ALWAYS);
		HBox givenRow = new HBox(8, new VBox(2, Ui.label("Khách đưa", "ob-pay-due-label"), givenTotal), spacer,
				clearNotes);
		givenRow.setAlignment(Pos.CENTER_LEFT);
		cashBox = new VBox(10, Ui.label("Chọn số tờ khách đưa (bấm vào tờ tiền hoặc Alt+số để thêm, − để bớt)",
				"ob-pay-due-label"), notes, givenRow, changeBox);
		cashBox.getStyleClass().add("ob-pay-cash");

		body = new VBox(Ui.label("Khách phải trả", "ob-pay-due-label"), due, lines, method, cashBox, problem);
		this.methodBox = method;
		body.getStyleClass().add("ob-pay");
		body.setId("checkout-panel");
		body.getStylesheets().add(CashDialogs.STYLESHEET);

		confirm.setId("checkout-confirm");
		confirm.getStyleClass().addAll(Styles.ACCENT, "ob-pay-confirm");
		confirm.setDefaultButton(false);
		confirm.setOnAction(e -> submit());
		back.setId("checkout-back");
		back.setOnAction(e -> close());
	}

	/** Gắn phần thanh toán qua cổng (một lần, khi màn hình dựng). */
	void attachGateway(GatewayActions actions) {
		gatewayActions = actions;
		gateway = new GatewayPane(actions);
		Ui.show(false, gateway.node());
		body.getChildren().add(body.getChildren().indexOf(cashBox) + 1, gateway.node());
	}

	GatewayPane gateway() {
		return gateway;
	}

	/** Cổng server đã cấu hình: chỉ hiện nút của cổng đang bật. */
	void setProviders(List<PaymentProviderDto> providers) {
		boolean hasPayos = gateway != null && providers.stream()
				.anyMatch(p -> p.method() == PaymentMethod.PAYOS && p.enabled());
		boolean hasMomo = gateway != null && providers.stream()
				.anyMatch(p -> p.method() == PaymentMethod.MOMO && p.enabled());
		Ui.show(hasPayos, payos);
		Ui.show(hasMomo, momo);
		if ((!hasPayos && payos.isSelected()) || (!hasMomo && momo.isSelected())) {
			cash.setSelected(true);
		}
	}

	boolean offers(PaymentMethod method) {
		return switch (method) {
		case CASH, ATM -> true;
		case PAYOS -> payos.isVisible();
		case MOMO -> momo.isVisible();
		};
	}

	/** Chọn hình thức (bị bỏ qua khi đang có mã chờ thanh toán, hoặc cổng chưa bật). */
	void select(PaymentMethod method) {
		if (gatewayLocked() || !offers(method)) {
			return;
		}
		switch (method) {
		case CASH -> cash.setSelected(true);
		case ATM -> atm.setSelected(true);
		case PAYOS -> payos.setSelected(true);
		case MOMO -> momo.setSelected(true);
		}
	}

	/** Đang có mã chờ khách trả: khoá đổi hình thức, khoá nút xác nhận. */
	boolean gatewayLocked() {
		return gateway != null && gateway.pending();
	}

	/** Trạng thái mã thay đổi: khoá / mở chọn hình thức và nút xác nhận. */
	void gatewayChanged() {
		boolean locked = gatewayLocked();
		methodBox.setDisable(locked);
		confirm.setText(confirmText());
		confirm.setDisable(busy || submitting || locked);
	}

	private String confirmText() {
		if (!method().viaGateway()) {
			return "Xác nhận thanh toán";
		}
		if (gatewayLocked()) {
			return "Đang chờ khách thanh toán…";
		}
		return gateway != null && gateway.attempt() != null ? "Tạo lại mã QR" : "Tạo mã QR";
	}

	/** Mở bảng cho báo giá đang hiện. */
	void open(double totalDue, long version, List<String> summary) {
		cash.setSelected(true);
		if (gateway != null) {
			gateway.idle(PaymentMethod.PAYOS);
		}
		clearCounts();
		problem.setText("");
		Ui.show(false, problem);
		submitting = false;
		update(totalDue, version, summary, false);
		drawer = Drawer.open("Thanh toán", body, 460, back, confirm);
		gatewayChanged();
		focusConfirm(20);
	}

	/**
	 * Đưa con trỏ vào nút xác nhận khi ngăn kéo đã hiện (lớp phủ hiện sau một nhịp vẽ), để phím bấm đi vào bảng
	 * thanh toán chứ không vào màn hình phía sau.
	 */
	private void focusConfirm(int attempts) {
		if (!isOpen()) {
			return;
		}
		confirm.requestFocus();
		if (!confirm.isFocused() && attempts > 0) {
			PauseTransition retry = new PauseTransition(Duration.millis(25));
			retry.setOnFinished(e -> focusConfirm(attempts - 1));
			retry.play();
		}
	}

	/** Ô của một mệnh giá: bấm để thêm một tờ, nút − để bớt, số tờ hiện ở góc. */
	private HBox noteTile(int index) {
		int value = CashNotes.VALUES.get(index);
		Label name = Ui.label(Formats.number(value), "ob-note-value");
		Label key = Ui.label(CashNotes.shortcut(index), "ob-kbd");
		Button add = new Button(null, new VBox(2, name, key));
		add.getStyleClass().add("ob-note-add");
		add.setId("note-" + value);
		add.setFocusTraversable(false);
		add.setMaxWidth(Double.MAX_VALUE);
		add.setAccessibleText("Thêm một tờ " + Formats.money(value));
		add.setOnAction(e -> addNote(index, 1));
		HBox.setHgrow(add, Priority.ALWAYS);
		Label count = Ui.label("", "ob-note-count");
		count.setId("note-count-" + value);
		Button minus = new Button("−");
		minus.getStyleClass().addAll(Styles.FLAT, "ob-note-minus");
		minus.setId("note-minus-" + value);
		minus.setFocusTraversable(false);
		minus.setAccessibleText("Bớt một tờ " + Formats.money(value));
		minus.setOnAction(e -> addNote(index, -1));
		countLabels[index] = count;
		minusButtons[index] = minus;
		HBox tile = new HBox(4, add, count, minus);
		tile.setAlignment(Pos.CENTER_LEFT);
		tile.getStyleClass().add("ob-note");
		return tile;
	}

	private void addNote(int index, int delta) {
		counts[index] = Math.max(0, Math.min(9999, counts[index] + delta));
		renderCounts();
	}

	private void clearCounts() {
		java.util.Arrays.fill(counts, 0);
		renderCounts();
	}

	private void renderCounts() {
		for (int i = 0; i < counts.length; i++) {
			if (countLabels[i] == null) {
				continue;
			}
			countLabels[i].setText(counts[i] == 0 ? "" : "× " + counts[i]);
			countLabels[i].getParent().pseudoClassStateChanged(PICKED, counts[i] > 0);
			minusButtons[i].setDisable(counts[i] == 0);
		}
		givenTotal.setText(SalesText.money(CashNotes.total(counts)));
		clearNotes.setDisable(givenValue() == null);
		renderChange();
	}

	private static final javafx.css.PseudoClass PICKED = javafx.css.PseudoClass.getPseudoClass("picked");

	/** Tiền khách đưa theo số tờ đã chọn; {@code null} khi chưa chọn tờ nào. */
	Double givenValue() {
		double total = CashNotes.total(counts);
		return total > 0 ? total : null;
	}

	/** Đặt số tờ của một mệnh giá (cho test). */
	void setNotes(int denomination, int quantity) {
		int index = CashNotes.VALUES.indexOf(denomination);
		if (index >= 0) {
			counts[index] = Math.max(0, quantity);
			renderCounts();
		}
	}

	/**
	 * Báo giá đổi khi bảng đang mở: cập nhật số tiền. Số tiền phải trả khác trước thì xoá tiền khách đưa và báo để
	 * thu ngân kiểm tra lại.
	 */
	void update(double newTotal, long version, List<String> summary, boolean notifyChange) {
		boolean changed = Math.abs(newTotal - totalDue) > 0.5;
		totalDue = newTotal;
		quoteVersion = version;
		due.setText(SalesText.money(newTotal));
		lines.getChildren().clear();
		for (String text : summary) {
			Label line = Ui.label(text, "text-muted");
			line.setWrapText(true);
			lines.getChildren().add(line);
		}
		if (changed && notifyChange) {
			clearCounts();
			showProblem("Số tiền phải trả vừa thay đổi, kiểm tra lại với khách trước khi thanh toán");
		}
		renderMethod();
	}

	private void renderMethod() {
		boolean isCash = method() == PaymentMethod.CASH;
		Ui.show(isCash, cashBox);
		if (gateway != null) {
			Ui.show(method().viaGateway(), gateway.node());
			if (method().viaGateway() && !gateway.pending()) {
				gateway.idle(method());
			}
		}
		confirm.setText(confirmText());
		renderChange();
	}

	private void renderChange() {
		if (method() != PaymentMethod.CASH) {
			return;
		}
		Double value = givenValue();
		double amount = value == null ? 0 : SalesText.change(value, totalDue);
		change.setText(value == null ? "—" : SalesText.money(Math.abs(amount)));
		changeLabel.setText(amount < 0 ? "Khách còn thiếu" : "Tiền thối lại");
		String breakdown = amount > 0 ? CashNotes.changeBreakdown(amount) : "";
		changeNotes.setText(breakdown.isEmpty() ? "" : "Thối: " + breakdown);
		Ui.show(!breakdown.isEmpty(), changeNotes);
		change.getStyleClass().remove("short");
		if (amount < 0) {
			change.getStyleClass().add("short");
		}
		if (value != null && problem.isVisible()) {
			Ui.show(false, problem);
		}
	}

	PaymentMethod method() {
		if (atm.isSelected()) {
			return PaymentMethod.ATM;
		}
		if (payos.isSelected()) {
			return PaymentMethod.PAYOS;
		}
		return momo.isSelected() ? PaymentMethod.MOMO : PaymentMethod.CASH;
	}

	/**
	 * Phím khi bảng đang mở (màn hình chuyển mọi phím bấm tới đây, dù con trỏ ở đâu): Alt+1..9, Alt+0 thêm một tờ
	 * (Alt+Shift bớt một tờ), Alt+Backspace xoá hết, Alt+T, Alt+A, Alt+P (PayOS), Alt+M (MoMo), Enter; khi đang có mã
	 * thanh toán qua cổng: Alt+R tạo lại mã, Alt+X huỷ mã, Alt+N xác nhận tay đã nhận tiền.
	 */
	void handleKey(KeyEvent event) {
		if (event.getEventType() != KeyEvent.KEY_PRESSED || event.isConsumed()) {
			return;
		}
		KeyCode code = event.getCode();
		if (event.isAltDown() && code.isDigitKey()) {
			int index = CashNotes.indexOfDigit(digit(code));
			if (index >= 0 && method() == PaymentMethod.CASH) {
				addNote(index, event.isShiftDown() ? -1 : 1);
			}
			event.consume();
		} else if (event.isAltDown() && code == KeyCode.BACK_SPACE) {
			clearCounts();
			event.consume();
		} else if (event.isAltDown() && code == KeyCode.T) {
			select(PaymentMethod.CASH);
			event.consume();
		} else if (event.isAltDown() && code == KeyCode.A) {
			select(PaymentMethod.ATM);
			confirm.requestFocus();
			event.consume();
		} else if (event.isAltDown() && code == KeyCode.P) {
			select(PaymentMethod.PAYOS);
			event.consume();
		} else if (event.isAltDown() && code == KeyCode.M) {
			select(PaymentMethod.MOMO);
			event.consume();
		} else if (event.isAltDown() && gateway != null && method().viaGateway()
				&& (code == KeyCode.R || code == KeyCode.X || code == KeyCode.N)) {
			if (code == KeyCode.R && gateway.attempt() != null) {
				gatewayActions.regenerate();
			} else if (code == KeyCode.X && gateway.pending()) {
				gatewayActions.cancel();
			} else if (code == KeyCode.N && gateway.attempt() != null) {
				gatewayActions.manualConfirm();
			}
			event.consume();
		} else if (code == KeyCode.ENTER && !event.isAltDown() && !(event.getTarget() == back)) {
			submit();
			event.consume();
		}
	}

	private static int digit(KeyCode code) {
		String name = code.getChar();
		return name.isEmpty() ? -1 : name.charAt(0) - '0';
	}

	private void submit() {
		if (busy || submitting || gatewayLocked()) {
			return;
		}
		Double value = method() == PaymentMethod.CASH ? givenValue() : null;
		if (method() == PaymentMethod.CASH) {
			String error = SalesText.cashProblem(value, totalDue);
			if (error != null) {
				showProblem(error);
				return;
			}
		}
		Ui.show(false, problem);
		submitting = true;
		confirm.setDisable(true);
		if (method().viaGateway() && gateway != null) {
			gateway.creating();
		}
		onConfirm.confirm(this, method(), value);
	}

	/** Gửi xong mà không thành công (hoặc bị chặn trước khi gửi): cho bấm lại. */
	void submitFinished() {
		submitting = false;
		if (gateway != null && method().viaGateway() && gateway.attempt() == null) {
			gateway.idle(method());
		}
		gatewayChanged();
	}

	void setBusy(boolean value) {
		busy = value;
		confirm.setDisable(value || submitting || gatewayLocked());
	}

	void showProblem(String text) {
		problem.setText(text);
		Ui.show(true, problem);
	}

	javafx.scene.Node node() {
		return body;
	}

	long quoteVersion() {
		return quoteVersion;
	}

	double totalDue() {
		return totalDue;
	}

	boolean isOpen() {
		return drawer != null && drawer.isOpen();
	}

	void close() {
		if (drawer != null) {
			drawer.close();
		}
	}

	void setOnClosed(Runnable action) {
		if (drawer != null) {
			drawer.setOnClosed(() -> {
				if (gatewayActions != null) {
					gatewayActions.closed();
				}
				if (action != null) {
					action.run();
				}
			});
		}
	}
}
