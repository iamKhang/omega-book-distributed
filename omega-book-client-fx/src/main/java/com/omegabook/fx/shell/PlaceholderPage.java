package com.omegabook.fx.shell;

import com.omegabook.client.menu.Feature;
import com.omegabook.fx.ui.Card;
import com.omegabook.fx.ui.Icons;
import com.omegabook.fx.ui.StatusBadge;
import com.omegabook.fx.ui.Tone;
import com.omegabook.fx.ui.Ui;

import javafx.geometry.Pos;
import javafx.scene.control.Label;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

/** Trang của chức năng chưa chuyển sang JavaFX: nói rõ đang làm ở giai đoạn nào và dùng tạm bản cũ. */
public final class PlaceholderPage extends StackPane {

	public PlaceholderPage(Feature feature) {
		setId("placeholder-" + feature.name());
		StackPane icon = new StackPane(Icons.of(Icons.feature(feature)));
		icon.getStyleClass().add("ob-empty-icon");
		Label title = Ui.label(feature.fullTitle(), "title");
		Label text = Ui.label("Màn hình này đang được chuyển sang giao diện mới. Trong lúc chờ, vui lòng dùng bản cũ "
				+ "(Omega Book Swing) để làm việc: dữ liệu là một, hai bản dùng chung máy chủ.", "ob-empty-text");
		text.setWrapText(true);
		text.setMaxWidth(460);
		StatusBadge stage = new StatusBadge("Giai đoạn " + stage(feature), Tone.ACCENT);
		Label badgeCaption = Ui.label("Đang chuyển sang giao diện mới — dùng bản cũ", "text-muted");
		VBox box = new VBox(Ui.SPACE_3, icon, title, Ui.row(Ui.SPACE_2, stage, badgeCaption), text);
		box.setAlignment(Pos.CENTER);
		Card card = new Card();
		card.body(box);
		card.setMaxWidth(560);
		card.setMaxHeight(USE_PREF_SIZE);
		card.getStyleClass().add("ob-placeholder");
		getChildren().add(card);
		setAlignment(Pos.CENTER);
		getStyleClass().add("ob-page");
	}

	/** Giai đoạn chuyển của chức năng (docs/ke-hoach-chuyen-javafx.md mục 6). */
	public static String stage(Feature feature) {
		return switch (feature) {
		case SALES -> "FX1";
		case PRODUCTS, CUSTOMERS, SUPPLIERS, BRANDS -> "FX2";
		case BILLS, RETURN_CREATE, RETURNS, REFUNDS -> "FX3";
		case PURCHASE_ORDERS, GOODS_RECEIPTS, SUPPLIER_RETURNS, PAYABLES, STOCK_LEVELS, STOCK_CARD, TRANSFERS,
				STOCKTAKES, WRITE_OFFS -> "FX4";
		case PROMOTIONS, VOUCHERS -> "FX5";
		case EMPLOYEES, ROLES, LOGIN_SESSIONS, CASH_SESSIONS, DAY_CLOSE, LEGACY_CASH, REGISTERS -> "FX6";
		case SALES_REPORT, PRODUCT_REPORT, PROMOTION_REPORT, VOUCHER_REPORT, CUSTOMER_REPORT, EMPLOYEE_REPORT -> "FX7";
		case STORES, SYSTEM_SETTINGS, COMPANY_INFO, CLIENT_RELEASES -> "Quản trị hệ thống";
		case PAYMENT_TRANSACTIONS -> "Thanh toán PayOS / MoMo";
		};
	}
}
