package com.omegabook.fx.ui;

import javafx.scene.control.Label;

/** Nhãn trạng thái dạng viên thuốc, ví dụ "Đã duyệt" (xanh lá), "Chờ duyệt" (cam). */
public final class StatusBadge extends Label {

	private Tone tone = Tone.NEUTRAL;

	public StatusBadge(String text, Tone tone) {
		super(text);
		getStyleClass().add("ob-badge");
		setTone(tone);
	}

	public Tone tone() {
		return tone;
	}

	public void setTone(Tone value) {
		getStyleClass().removeAll(Tone.allClasses());
		tone = value == null ? Tone.NEUTRAL : value;
		if (tone != Tone.NEUTRAL) {
			getStyleClass().add(tone.styleClass());
		}
	}

	public void set(String text, Tone value) {
		setText(text);
		setTone(value);
	}
}
