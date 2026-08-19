package com.omegabook.fx.screens.sales;

import java.util.List;
import java.util.Optional;

import com.omegabook.common.dto.sales.PromotionOption;
import com.omegabook.fx.screens.sales.cash.CashDialogs;
import com.omegabook.fx.ui.Dialogs;
import com.omegabook.fx.ui.EmptyState;
import com.omegabook.fx.ui.Icons;
import com.omegabook.fx.ui.Ui;

import atlantafx.base.theme.Styles;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;

/**
 * Chọn khuyến mãi hoá đơn (F5): danh sách khuyến mãi đơn đang đủ điều kiện kèm số tiền giảm, khuyến mãi đang áp dụng
 * được chọn sẵn. "Tự chọn tốt nhất" để server chọn. Kết quả: mã khuyến mãi, hoặc {@link #BEST}.
 */
final class PromotionPicker {

	/** Kết quả "để server tự chọn khuyến mãi tốt nhất". */
	static final String BEST = "";

	private PromotionPicker() {
	}

	static Optional<String> show(Node owner, List<PromotionOption> options, String appliedId) {
		Dialog<String> dialog = new Dialog<>();
		dialog.setTitle("Khuyến mãi hoá đơn");
		dialog.setHeaderText("Chọn khuyến mãi cho hoá đơn");
		dialog.getDialogPane().setId("promotion-dialog");
		dialog.getDialogPane().getStylesheets().add(CashDialogs.STYLESHEET);
		ButtonType choose = new ButtonType("Áp dụng", ButtonBar.ButtonData.OK_DONE);
		ButtonType best = new ButtonType("Tự chọn tốt nhất", ButtonBar.ButtonData.OTHER);
		dialog.getDialogPane().getButtonTypes().addAll(best, ButtonType.CANCEL, choose);

		ListView<PromotionOption> list = new ListView<>();
		list.setId("promotion-list");
		list.getItems().setAll(options);
		list.setPrefSize(520, Math.min(360, 72 + options.size() * 64.0));
		list.setCellFactory(view -> new ListCell<>() {
			@Override
			protected void updateItem(PromotionOption item, boolean empty) {
				super.updateItem(item, empty);
				if (empty || item == null) {
					setGraphic(null);
					setText(null);
					return;
				}
				Label name = Ui.label(item.promotion().name(), "text-strong");
				Label detail = Ui.label(item.promotion().promotionId() + " · " + SalesText.describe(item.promotion()),
						"text-muted", "text-xs");
				Label amount = Ui.label("−" + SalesText.money(item.discountAmount()), "ob-promo-amount");
				HBox row = new HBox(Ui.SPACE_3, Icons.of(SalesIcons.PROMOTION, 18), new VBox(2, name, detail),
						Ui.spacer(), amount);
				row.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
				setText(null);
				setGraphic(row);
			}
		});
		for (PromotionOption option : options) {
			if (option.promotion().promotionId().equals(appliedId)) {
				list.getSelectionModel().select(option);
			}
		}
		if (list.getSelectionModel().isEmpty() && !options.isEmpty()) {
			list.getSelectionModel().selectFirst();
		}
		Node content = options.isEmpty()
				? new EmptyState(SalesIcons.PROMOTION, "Chưa có khuyến mãi hoá đơn phù hợp",
						"Đơn hàng chưa đủ điều kiện của khuyến mãi hoá đơn nào.")
				: list;
		dialog.getDialogPane().setContent(content);
		Button chooseButton = (Button) dialog.getDialogPane().lookupButton(choose);
		chooseButton.getStyleClass().add(Styles.ACCENT);
		chooseButton.setId("promotion-apply");
		chooseButton.setDisable(options.isEmpty());
		((Button) dialog.getDialogPane().lookupButton(best)).setId("promotion-best");
		list.setOnMouseClicked(e -> {
			if (e.getClickCount() == 2 && list.getSelectionModel().getSelectedItem() != null) {
				chooseButton.fire();
			}
		});
		dialog.setResultConverter(button -> {
			if (button == best) {
				return BEST;
			}
			if (button == choose) {
				PromotionOption selected = list.getSelectionModel().getSelectedItem();
				return selected == null ? null : selected.promotion().promotionId();
			}
			return null;
		});
		dialog.setOnShown(e -> list.requestFocus());
		return Dialogs.prepare(dialog, owner).showAndWait();
	}
}
