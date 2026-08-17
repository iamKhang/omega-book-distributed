package com.omegabook.fx.ui;

import com.omegabook.fx.theme.Theme;

import javafx.animation.Animation;
import javafx.animation.FadeTransition;
import javafx.animation.ParallelTransition;
import javafx.animation.TranslateTransition;
import javafx.scene.Node;
import javafx.util.Duration;

/**
 * Chuyển động ngắn (150–200 ms) khi mở ngăn kéo, toast, đổi trang. Tắt được trên trang "Giao diện" (nhớ trong
 * Preferences) hoặc bằng {@code -Domega.motion=false}.
 */
public final class Motion {

	public static final Duration FAST = Duration.millis(150);
	public static final Duration NORMAL = Duration.millis(200);
	private static final String KEY = "motion";

	private Motion() {
	}

	public static boolean enabled() {
		if ("false".equalsIgnoreCase(System.getProperty("omega.motion"))) {
			return false;
		}
		return Theme.preferences().getBoolean(KEY, true);
	}

	public static void setEnabled(boolean enabled) {
		Theme.preferences().putBoolean(KEY, enabled);
	}

	/** Hiện dần và trượt nhẹ từ dưới lên (đổi trang, toast). Không có hiệu ứng nếu đã tắt. */
	public static void enter(Node node, double fromY) {
		if (!enabled()) {
			node.setOpacity(1);
			node.setTranslateY(0);
			return;
		}
		FadeTransition fade = new FadeTransition(NORMAL, node);
		fade.setFromValue(0);
		fade.setToValue(1);
		TranslateTransition slide = new TranslateTransition(NORMAL, node);
		slide.setFromY(fromY);
		slide.setToY(0);
		new ParallelTransition(fade, slide).play();
	}

	/** Mờ dần rồi chạy {@code then}. */
	public static void exit(Node node, Runnable then) {
		if (!enabled()) {
			then.run();
			return;
		}
		FadeTransition fade = new FadeTransition(FAST, node);
		fade.setToValue(0);
		fade.setOnFinished(e -> then.run());
		fade.play();
	}

	/** Dừng một hiệu ứng lặp khi node rời khỏi màn hình (tránh giữ timeline chạy mãi). */
	public static void stopWhenDetached(Node node, Animation animation) {
		node.sceneProperty().addListener((obs, old, scene) -> {
			if (scene == null) {
				animation.stop();
			} else if (enabled()) {
				animation.play();
			}
		});
	}
}
