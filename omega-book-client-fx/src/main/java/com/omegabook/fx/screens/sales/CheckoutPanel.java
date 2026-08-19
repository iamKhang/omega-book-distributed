package com.omegabook.fx.screens.sales;

import java.util.ArrayList;
import java.util.List;

import com.omegabook.common.enums.PaymentMethod;
import com.omegabook.fx.screens.sales.cash.CashDialogs;
import com.omegabook.fx.ui.Drawer;
import com.omegabook.fx.ui.Icons;
import com.omegabook.fx.ui.MoneyField;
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
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;

/**
 * Bảng thanh toán trượt từ bên phải: số tiền phải trả, chọn tiền mặt/ATM, ô tiền khách đưa với các mệnh giá gợi ý
 * (Alt+1..9), nút ×1000 (Alt+0), tiền thối tính ngay. Enter hoặc "Xác nhận thanh toán" để gửi; Esc để quay lại.
 * <p>
 * Bảng nhớ đúng phiên bản báo giá đang hiện ({@link #quoteVersion()}); báo giá đổi khi bảng đang mở thì số tiền được
 * cập nhật, tiền khách đưa bị xoá để thu ngân nhập lại (không thu theo số cũ).
 */
final class CheckoutPanel {

	interface Confirm {
		void confirm(CheckoutPanel panel, PaymentMethod method, Double given);
	}

	private final Confirm onConfirm;
	private final Label due = Ui.label("", "ob-pay-due");
	private final VBox lines = new VBox();
	private final ToggleGroup methods = new ToggleGroup();
	private final ToggleButton cash = new ToggleButton("Tiền mặt", Icons.of(SalesIcons.CASH, 18));
	private final ToggleButton atm = new ToggleButton("Thẻ / ATM", Icons.of(SalesIcons.CARD, 18));
	private final MoneyField given = new MoneyField();
	private final FlowPane denominations = new FlowPane();
	private final Button times1000 = new Button("×1000");
	private final Label change = Ui.label("0 ₫", "ob-change");
	private final Label changeLabel = Ui.label("Tiền thối lại", "ob-change-label");
	private final Label problem = Ui.label("", "ob-pay-problem");
	private final VBox cashBox;
	private final Button confirm = new Button("Xác nhận thanh toán");
	private final Button back = new Button("Quay lại");
	private final List<Double> suggestions = new ArrayList<>();
	private final VBox body;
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
		cash.setToggleGroup(methods);
		atm.setToggleGroup(methods);
		cash.setSelected(true);
		// Luôn có một phương thức được chọn
		methods.selectedToggleProperty().addListener((obs, old, now) -> {
			if (now == null) {
				old.setSelected(true);
			} else {
				renderMethod();
			}
		});
		HBox method = new HBox(8, cash, atm);
		method.getStyleClass().add("ob-pay-method");

		given.setId("cash-given");
		given.setPromptText("Tiền khách đưa");
		given.getStyleClass().add(Styles.LARGE);
		given.valueProperty().addListener((obs, old, value) -> renderChange());
		denominations.getStyleClass().add("ob-denoms");
		denominations.setId("cash-suggestions");
		times1000.setId("cash-x1000");
		times1000.setFocusTraversable(false);
		times1000.setOnAction(e -> {
			Double value = CashSuggestions.times1000(given.getValue());
			if (value != null) {
				given.setValue(value);
			}
			given.requestFocus();
			given.end();
		});
		change.setId("checkout-change");
		problem.setId("checkout-problem");
		problem.setWrapText(true);
		VBox changeBox = new VBox(2, changeLabel, change);
		changeBox.getStyleClass().add("ob-change-box");
		HBox givenRow = new HBox(8, given, times1000);
		givenRow.setAlignment(Pos.CENTER_LEFT);
		HBox.setHgrow(given, javafx.scene.layout.Priority.ALWAYS);
		cashBox = new VBox(10, Ui.label("Khách đưa (Alt+1..9 chọn nhanh, Alt+0 nhân 1000)", "ob-pay-due-label"),
				givenRow, denominations, changeBox);
		cashBox.getStyleClass().add("ob-pay-cash");

		body = new VBox(Ui.label("Khách phải trả", "ob-pay-due-label"), due, lines, method, cashBox, problem);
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

	/** Mở bảng cho báo giá đang hiện. */
	void open(double totalDue, long version, List<String> summary) {
		cash.setSelected(true);
		given.setValue(null);
		problem.setText("");
		Ui.show(false, problem);
		submitting = false;
		update(totalDue, version, summary, false);
		drawer = Drawer.open("Thanh toán", body, 460, back, confirm);
		focusGiven(20);
	}

	/** Đưa con trỏ vào ô tiền khách đưa khi ngăn kéo đã hiện (lớp phủ hiện sau một nhịp vẽ). */
	private void focusGiven(int attempts) {
		if (!isOpen()) {
			return;
		}
		given.requestFocus();
		if (!given.isFocused() && attempts > 0) {
			PauseTransition retry = new PauseTransition(Duration.millis(25));
			retry.setOnFinished(e -> focusGiven(attempts - 1));
			retry.play();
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
			given.setValue(null);
			showProblem("Số tiền phải trả vừa thay đổi, kiểm tra lại với khách trước khi thanh toán");
		}
		renderSuggestions();
		renderMethod();
	}

	private void renderSuggestions() {
		suggestions.clear();
		suggestions.addAll(CashSuggestions.forAmount(totalDue));
		denominations.getChildren().clear();
		for (int i = 0; i < suggestions.size(); i++) {
			double amount = suggestions.get(i);
			Label key = Ui.label("Alt+" + (i + 1), "ob-kbd");
			Button button = new Button(CashSuggestions.label(amount), key);
			button.setContentDisplay(javafx.scene.control.ContentDisplay.RIGHT);
			button.getStyleClass().add("ob-denom");
			button.setId("denom-" + (i + 1));
			button.setFocusTraversable(false);
			button.setOnAction(e -> pick(amount));
			denominations.getChildren().add(button);
		}
	}

	private void pick(double amount) {
		given.setValue(amount);
		given.requestFocus();
		given.end();
	}

	private void renderMethod() {
		boolean isCash = method() == PaymentMethod.CASH;
		Ui.show(isCash, cashBox);
		renderChange();
	}

	private void renderChange() {
		if (method() != PaymentMethod.CASH) {
			return;
		}
		Double value = given.getValue();
		double amount = value == null ? 0 : SalesText.change(value, totalDue);
		change.setText(value == null ? "—" : SalesText.money(amount));
		changeLabel.setText(amount < 0 ? "Khách còn thiếu" : "Tiền thối lại");
		change.getStyleClass().remove("short");
		if (amount < 0) {
			change.getStyleClass().add("short");
		}
		if (value != null && problem.isVisible()) {
			Ui.show(false, problem);
		}
	}

	PaymentMethod method() {
		return atm.isSelected() ? PaymentMethod.ATM : PaymentMethod.CASH;
	}

	/**
	 * Phím khi bảng đang mở (màn hình chuyển mọi phím bấm tới đây, dù con trỏ ở đâu): Alt+1..9, Alt+0, Alt+T, Alt+A,
	 * Enter.
	 */
	void handleKey(KeyEvent event) {
		if (event.getEventType() != KeyEvent.KEY_PRESSED || event.isConsumed()) {
			return;
		}
		KeyCode code = event.getCode();
		if (event.isAltDown() && code.isDigitKey()) {
			int index = digit(code);
			if (index == 0) {
				times1000.fire();
			} else if (index - 1 < suggestions.size() && method() == PaymentMethod.CASH) {
				pick(suggestions.get(index - 1));
			}
			event.consume();
		} else if (event.isAltDown() && code == KeyCode.T) {
			cash.setSelected(true);
			given.requestFocus();
			event.consume();
		} else if (event.isAltDown() && code == KeyCode.A) {
			atm.setSelected(true);
			confirm.requestFocus();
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
		if (busy || submitting) {
			return;
		}
		Double value = method() == PaymentMethod.CASH ? given.getValue() : null;
		if (method() == PaymentMethod.CASH) {
			String error = SalesText.cashProblem(value, totalDue);
			if (error != null) {
				showProblem(error);
				given.requestFocus();
				return;
			}
		}
		submitting = true;
		confirm.setDisable(true);
		onConfirm.confirm(this, method(), value);
	}

	/** Gửi xong mà không thành công (hoặc bị chặn trước khi gửi): cho bấm lại. */
	void submitFinished() {
		submitting = false;
		confirm.setDisable(busy);
	}

	void setBusy(boolean value) {
		busy = value;
		confirm.setDisable(value || submitting);
	}

	void showProblem(String text) {
		problem.setText(text);
		Ui.show(true, problem);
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
			drawer.setOnClosed(action);
		}
	}

	MoneyField given() {
		return given;
	}
}
