package com.omegabook.fx.testing;

import java.util.function.Supplier;

import com.omegabook.fx.theme.Theme;
import com.omegabook.fx.ui.Overlays;

import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.stage.Stage;

/** Một cửa sổ thử chứa một node, có lớp phủ (ngăn kéo, toast) và theme như ứng dụng thật. */
public final class TestStage implements AutoCloseable {

	private final Stage stage;
	private final Node content;

	private TestStage(Stage stage, Node content) {
		this.stage = stage;
		this.content = content;
	}

	public static <N extends Node> TestStage show(Supplier<N> content) {
		return Fx.call(() -> {
			Theme.install();
			Node node = content.get();
			Stage stage = new Stage();
			Scene scene = new Scene(Overlays.wrap(node), 1280, 860);
			Theme.apply(scene);
			stage.setScene(scene);
			stage.show();
			return new TestStage(stage, node);
		});
	}

	@SuppressWarnings("unchecked")
	public <N extends Node> N content() {
		return (N) content;
	}

	public Stage stage() {
		return stage;
	}

	@Override
	public void close() {
		Fx.run(stage::close);
	}
}
