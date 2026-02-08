package com.omegabook.client.swing;

import java.awt.Component;
import java.awt.KeyEventDispatcher;
import java.awt.KeyboardFocusManager;
import java.awt.Window;
import java.awt.event.KeyEvent;
import java.util.Map;
import java.util.function.Consumer;

import javax.swing.SwingUtilities;

/**
 * Bắt phím tắt và mã vạch ở màn hình Bán hàng (thay cho jnativehook).
 * <p>
 * Chỉ hoạt động khi màn hình đang hiển thị và cửa sổ chính đang được chọn, nên không
 * còn bắt phím của ứng dụng khác hay của màn hình khác như bản cũ. Máy quét mã vạch
 * hoạt động như bàn phím: gõ {@code SP} + các chữ số rồi Enter.
 */
public final class SalesKeyDispatcher implements KeyEventDispatcher {

	private final Component owner;
	private final Component searchField;
	private final Map<Integer, Runnable> hotkeys;
	private final Consumer<String> onBarcode;
	private final StringBuilder buffer = new StringBuilder();
	private boolean installed;

	/**
	 * @param owner       màn hình Bán hàng
	 * @param searchField ô nhập mã sản phẩm: khi đang ở ô này, Enter do chính ô xử lí
	 * @param hotkeys     mã phím ({@link KeyEvent#VK_F1}...) và hành động tương ứng
	 * @param onBarcode   được gọi với mã sản phẩm quét được
	 */
	public SalesKeyDispatcher(Component owner, Component searchField, Map<Integer, Runnable> hotkeys,
			Consumer<String> onBarcode) {
		this.owner = owner;
		this.searchField = searchField;
		this.hotkeys = Map.copyOf(hotkeys);
		this.onBarcode = onBarcode;
	}

	public void install() {
		if (!installed) {
			KeyboardFocusManager.getCurrentKeyboardFocusManager().addKeyEventDispatcher(this);
			installed = true;
		}
	}

	public void uninstall() {
		if (installed) {
			KeyboardFocusManager.getCurrentKeyboardFocusManager().removeKeyEventDispatcher(this);
			installed = false;
			buffer.setLength(0);
		}
	}

	public void resetBuffer() {
		buffer.setLength(0);
	}

	@Override
	public boolean dispatchKeyEvent(KeyEvent e) {
		if (!isActive()) {
			return false;
		}
		Component focusOwner = KeyboardFocusManager.getCurrentKeyboardFocusManager().getFocusOwner();
		boolean inSearchField = focusOwner == searchField;

		if (e.getID() == KeyEvent.KEY_PRESSED) {
			Runnable action = e.getModifiersEx() == 0 ? hotkeys.get(e.getKeyCode()) : null;
			if (action != null) {
				buffer.setLength(0);
				action.run();
				return true;
			}
			if (e.getKeyCode() == KeyEvent.VK_ENTER) {
				String code = buffer.toString();
				buffer.setLength(0);
				if (!inSearchField && code.length() > 2) {
					onBarcode.accept(code);
					return true;
				}
			}
			return false;
		}

		if (e.getID() == KeyEvent.KEY_TYPED) {
			char c = Character.toUpperCase(e.getKeyChar());
			if (c == 'S') {
				buffer.setLength(0);
				buffer.append('S');
			} else if (c == 'P' && "S".contentEquals(buffer)) {
				buffer.append('P');
			} else if (c >= '0' && c <= '9' && buffer.length() >= 2) {
				buffer.append(c);
			} else {
				buffer.setLength(0);
				return false;
			}
			// Đang quét mã ngoài ô tìm kiếm: không để ký tự lọt vào ô SĐT, tiền khách đưa hay bảng
			return !inSearchField;
		}
		return false;
	}

	private boolean isActive() {
		if (!owner.isShowing()) {
			return false;
		}
		Window active = KeyboardFocusManager.getCurrentKeyboardFocusManager().getActiveWindow();
		return active != null && active == SwingUtilities.getWindowAncestor(owner);
	}
}
