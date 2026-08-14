package com.omegabook.client.swing;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.event.KeyEvent;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import javax.swing.JButton;
import javax.swing.JPanel;
import javax.swing.JTextField;

import org.junit.jupiter.api.Test;

class SalesKeyDispatcherTest {

	private final JPanel owner = new JPanel();
	private final JTextField search = new JTextField();
	private final JTextField phone = new JTextField();
	private final JTextField voucher = new JTextField();
	private final List<String> barcodes = new ArrayList<>();
	private final AtomicInteger f7 = new AtomicInteger();
	private final SalesKeyDispatcher dispatcher = new SalesKeyDispatcher(owner, search,
			Map.of(KeyEvent.VK_F7, f7::incrementAndGet), barcodes::add);

	private final JButton button = new JButton("Thanh toán");

	private static KeyEvent typed(java.awt.Component source, char c) {
		return new KeyEvent(source, KeyEvent.KEY_TYPED, 0, 0, KeyEvent.VK_UNDEFINED, c);
	}

	private static KeyEvent pressed(java.awt.Component source, int keyCode) {
		return new KeyEvent(source, KeyEvent.KEY_PRESSED, 0, 0, keyCode, KeyEvent.CHAR_UNDEFINED);
	}

	private boolean type(java.awt.Component field, String text) {
		boolean consumedAny = false;
		for (char c : text.toCharArray()) {
			consumedAny |= dispatcher.handle(typed(field, c), field);
		}
		return consumedAny;
	}

	@Test
	void scannedProductCodeOutsideSearchFieldIsCaught() {
		assertTrue(type(phone, "SP123"));
		assertTrue(dispatcher.handle(pressed(phone, KeyEvent.VK_ENTER), phone));

		assertEquals(List.of("SP123"), barcodes);
	}

	@Test
	void passThroughFieldKeepsEveryCharacterAndEnter() {
		SalesKeyDispatcher.passThrough(voucher);

		assertFalse(type(voucher, "SP123SALE50"));
		assertFalse(dispatcher.handle(pressed(voucher, KeyEvent.VK_ENTER), voucher));

		assertEquals(List.of(), barcodes);
		assertTrue(SalesKeyDispatcher.isPassThrough(voucher));
		assertFalse(SalesKeyDispatcher.isPassThrough(phone));
	}

	@Test
	void hotkeysStillWorkInPassThroughField() {
		SalesKeyDispatcher.passThrough(voucher);

		assertTrue(dispatcher.handle(pressed(voucher, KeyEvent.VK_F7), voucher));

		assertEquals(1, f7.get());
	}

	@Test
	void scannedIsbnOrBarcodeIsCaughtWhenFocusIsNotOnAnInput() {
		assertTrue(type(button, "9786041234567"));
		assertTrue(dispatcher.handle(pressed(button, KeyEvent.VK_ENTER), button));
		assertTrue(type(button, "080442957X"));
		assertTrue(dispatcher.handle(pressed(button, KeyEvent.VK_ENTER), button));

		assertEquals(List.of("9786041234567", "080442957X"), barcodes);
	}

	@Test
	void digitsTypedInAFieldStayInTheField() {
		// Số điện thoại 10 số (dài bằng ISBN-10) gõ vào ô số điện thoại: ô nhận đủ, Enter không thêm sản phẩm
		assertFalse(type(phone, "0901234567"));
		assertFalse(dispatcher.handle(pressed(phone, KeyEvent.VK_ENTER), phone));

		assertEquals(List.of(), barcodes);
	}

	@Test
	void shortOrMixedDigitRunsAreNotProductCodes() {
		assertTrue(type(button, "1234"));
		assertFalse(dispatcher.handle(pressed(button, KeyEvent.VK_ENTER), button));
		// Mã SP vẫn bắt như cũ sau một lần gõ số dở dang
		type(button, "12");
		assertTrue(type(button, "SP11020001"));
		assertTrue(dispatcher.handle(pressed(button, KeyEvent.VK_ENTER), button));

		assertEquals(List.of("SP11020001"), barcodes);
	}

	@Test
	void goodsCodeShapes() {
		assertTrue(SalesKeyDispatcher.isGoodsCode("12345670"));
		assertTrue(SalesKeyDispatcher.isGoodsCode("12345678901234"));
		assertTrue(SalesKeyDispatcher.isGoodsCode("080442957X"));
		assertFalse(SalesKeyDispatcher.isGoodsCode("1234567"));
		assertFalse(SalesKeyDispatcher.isGoodsCode("123456789012345"));
		assertFalse(SalesKeyDispatcher.isGoodsCode("12345X"));
	}
}
