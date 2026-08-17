package com.omegabook.fx.ui;

import javafx.animation.Animation;
import javafx.animation.FadeTransition;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

/**
 * Khung xương khi đang tải: khối xám nhạt nhấp nháy chậm ở đúng chỗ nội dung sẽ hiện. Hiệu ứng tự dừng khi khung
 * rời khỏi màn hình.
 */
public final class Skeleton {

	private Skeleton() {
	}

	public static Region line(double width, double height) {
		Region region = new Region();
		region.getStyleClass().add("ob-skeleton");
		region.setPrefSize(width, height);
		region.setMinSize(Region.USE_PREF_SIZE, height);
		region.setMaxSize(width, height);
		pulse(region);
		return region;
	}

	public static Region circle(double diameter) {
		Region region = line(diameter, diameter);
		region.getStyleClass().add("circle");
		return region;
	}

	/** Vài dòng có độ dài khác nhau (đoạn văn, danh sách). */
	public static VBox lines(int count, double width) {
		VBox box = new VBox(Ui.SPACE_2);
		for (int i = 0; i < count; i++) {
			box.getChildren().add(line(width * (i % 3 == 2 ? 0.6 : i % 3 == 1 ? 0.85 : 1), 14));
		}
		return box;
	}

	private static void pulse(Region region) {
		FadeTransition fade = new FadeTransition(javafx.util.Duration.millis(900), region);
		fade.setFromValue(1);
		fade.setToValue(0.45);
		fade.setAutoReverse(true);
		fade.setCycleCount(Animation.INDEFINITE);
		Motion.stopWhenDetached(region, fade);
	}
}
