package com.omegabook.server.common;

import static org.assertj.core.api.Assertions.assertThat;

import java.text.Normalizer;

import org.junit.jupiter.api.Test;

class TextsTest {

	@Test
	void normalizeIdTrimsAndUppercases() {
		assertThat(Texts.normalizeId("  nv020032023001 ")).isEqualTo("NV020032023001");
		assertThat(Texts.normalizeId("Sp11020001")).isEqualTo("SP11020001");
		assertThat(Texts.normalizeId(null)).isNull();
	}

	@Test
	void nfcComposesVietnameseMarks() {
		String composed = "Nguyễn Thị Ánh";
		String decomposed = Normalizer.normalize(composed, Normalizer.Form.NFD);
		assertThat(decomposed).isNotEqualTo(composed);
		assertThat(Texts.nfc(decomposed)).isEqualTo(composed);
		assertThat(Texts.nfc(composed)).isSameAs(composed);
		assertThat(Texts.nfc(null)).isNull();
	}

	@Test
	void foldRemovesVietnameseMarksAndCase() {
		assertThat(Texts.fold("Sách Đặng ĐẶNG Nguyễn Thị Ánh Tuyết")).isEqualTo("sach dang dang nguyen thi anh tuyet");
		assertThat(Texts.fold(Normalizer.normalize("Đường Phố Hà Nội", Normalizer.Form.NFD)))
				.isEqualTo("duong pho ha noi");
		assertThat(Texts.fold(null)).isNull();
	}
}
