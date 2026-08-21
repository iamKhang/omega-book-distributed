package com.omegabook.fx.screens.orders.returns;

import java.util.Optional;

import com.omegabook.common.dto.returns.ReturnOrderDto;
import com.omegabook.common.enums.PaymentMethod;
import com.omegabook.fx.screens.orders.OrderParts;
import com.omegabook.fx.screens.orders.OrderText;
import com.omegabook.fx.screens.orders.OrdersStyles;
import com.omegabook.fx.ui.Dialogs;
import com.omegabook.fx.ui.Ui;

import atlantafx.base.theme.Styles;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;

/**
 * Hộp thoại xác nhận đơn đổi trả: nói rõ việc sẽ xảy ra (nhập lại kho, xuất hàng đổi, thu thêm, chuyển kế toán hoàn
 * tiền) và hỏi khách trả phần chênh lệch bằng tiền mặt hay ATM khi đổi sang hàng đắt hơn (thay hai hộp thoại
 * {@code JOptionPane} của bản Swing).
 */
final class ApproveDialog {

	/** Lựa chọn của người xác nhận; {@code method} {@code null} khi đơn không có tiền khách trả thêm. */
	record Approval(PaymentMethod method) {
	}

	private ApproveDialog() {
	}

	static Optional<Approval> show(Node owner, ReturnOrderDto order) {
		Dialog<Approval> dialog = new Dialog<>();
		dialog.setTitle("Xác nhận đơn đổi trả");
		dialog.setHeaderText("Xác nhận đơn " + order.returnOrderId() + "?");
		ButtonType yes = new ButtonType("Xác nhận đơn", ButtonBar.ButtonData.OK_DONE);
		ButtonType no = new ButtonType("Quay lại", ButtonBar.ButtonData.CANCEL_CLOSE);
		dialog.getDialogPane().getButtonTypes().addAll(no, yes);
		Button yesButton = (Button) dialog.getDialogPane().lookupButton(yes);
		yesButton.getStyleClass().add(Styles.ACCENT);
		yesButton.setId("approve-ok");

		VBox effects = new VBox(Ui.SPACE_1);
		effects.setId("approve-effects");
		VBox content = new VBox(Ui.SPACE_3, OrderParts.money("approve-amount", OrderText.headline(order)));
		ToggleGroup methods = new ToggleGroup();
		if (order.amountDue() > 0) {
			ToggleButton cash = new ToggleButton(PaymentMethod.CASH.displayName());
			cash.setId("approve-cash");
			cash.setUserData(PaymentMethod.CASH);
			ToggleButton atm = new ToggleButton(PaymentMethod.ATM.displayName());
			atm.setId("approve-atm");
			atm.setUserData(PaymentMethod.ATM);
			cash.setToggleGroup(methods);
			atm.setToggleGroup(methods);
			cash.getStyleClass().add(Styles.LEFT_PILL);
			atm.getStyleClass().add(Styles.RIGHT_PILL);
			cash.setSelected(true);
			// Luôn có một lựa chọn: bấm lại nút đang chọn không bỏ chọn
			methods.selectedToggleProperty().addListener((obs, old, now) -> {
				if (now == null && old != null) {
					old.setSelected(true);
				}
				render(effects, order, method(methods));
			});
			HBox segment = new HBox(cash, atm);
			segment.getStyleClass().add("orders-segment");
			content.getChildren().add(new VBox(Ui.SPACE_1,
					Ui.label("Khách đổi sang hàng đắt hơn. Khách trả phần chênh lệch bằng:", "text-strong"), segment));
		}
		render(effects, order, method(methods));
		content.getChildren().addAll(Ui.label("Khi xác nhận:", "text-muted"), effects);
		content.setPrefWidth(460);
		dialog.getDialogPane().setContent(content);
		OrdersStyles.apply(dialog.getDialogPane());
		dialog.setResultConverter(button -> button == yes ? new Approval(method(methods)) : null);
		return Dialogs.prepare(dialog, owner).showAndWait();
	}

	private static PaymentMethod method(ToggleGroup group) {
		return group.getSelectedToggle() == null ? null : (PaymentMethod) group.getSelectedToggle().getUserData();
	}

	private static void render(VBox box, ReturnOrderDto order, PaymentMethod method) {
		box.getChildren().clear();
		for (String effect : OrderText.approvalEffects(order, method)) {
			Label label = new Label("•  " + effect);
			label.setWrapText(true);
			box.getChildren().add(label);
		}
	}
}
