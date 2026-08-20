package com.omegabook.fx.screens.catalog;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import com.omegabook.common.error.ApiError;
import com.omegabook.client.api.ApiException;
import com.omegabook.common.dto.common.PageResponse;
import com.omegabook.fx.testing.Fx;
import com.omegabook.fx.view.Form;

import javafx.scene.control.TextField;
import javafx.scene.image.Image;

/** Các hàm dùng chung của nhóm Danh mục: đọc số, chia trang trên máy, kiểm tra ảnh, lỗi theo ô. */
class CatalogHelpersTest {

	@BeforeAll
	static void toolkit() {
		Fx.start();
	}

	@Test
	void readsNumbersLikeTheSwingScreens() {
		assertEquals(10.5, Inputs.decimal("10,5"));
		assertEquals(10.5, Inputs.decimal(" 10.5 "));
		assertEquals(30.0, Inputs.decimal("30%"));
		assertNull(Inputs.decimal("abc"));
		assertNull(Inputs.decimal("  "));
		assertNull(Inputs.decimal("NaN"));
		assertEquals(2020, Inputs.integer(" 2020 "));
		assertNull(Inputs.integer("20.5"));
		assertEquals("131400", Inputs.plain(131400.0));
		assertEquals("10.5", Inputs.plain(10.50));
		assertEquals("0901234567", Inputs.phone(" 0901 234 567 "));
		assertNull(Inputs.textOrNull("   "));
		assertEquals("a b", Inputs.textOrNull("  a b "));
	}

	@Test
	void pagesLocalListsAndClampsToTheLastPage() {
		List<Integer> all = java.util.stream.IntStream.rangeClosed(1, 120).boxed().toList();
		PageResponse<Integer> second = LocalPage.of(all, 1, 50);
		assertEquals(51, second.content().get(0));
		assertEquals(120, second.totalElements());
		assertEquals(3, second.totalPages());
		PageResponse<Integer> beyond = LocalPage.of(all, 9, 50);
		assertEquals(2, beyond.page());
		assertEquals(20, beyond.content().size());
		assertEquals(0, LocalPage.of(List.of(), 0, 50).content().size());
	}

	@Test
	void checksImagesBeforeUpload() {
		byte[] png = CatalogData.png(300, 200);
		assertNull(ImageCheck.problem(png));
		assertEquals(new ImageCheck.Size(300, 200), ImageCheck.size(png));
		assertEquals("file rỗng", ImageCheck.problem(new byte[0]));
		assertEquals("không phải ảnh JPEG, PNG hoặc GIF", ImageCheck.problem("xin chào".getBytes()));
		assertEquals("lớn hơn 5 MB", ImageCheck.problem(new byte[ImageCheck.MAX_BYTES + 1]));
		Image small = ImageCheck.decode(png, 64);
		assertNotNull(small);
		assertEquals(64, small.getWidth(), 0.5);
		assertTrue(small.getHeight() <= 64);
		assertNull(ImageCheck.decode("không phải ảnh".getBytes(), 64));
	}

	@Test
	void cachesDecodedImagesWithALimit() {
		ImageCache cache = new ImageCache(2);
		ImageCache.Decoded decoded = ImageCache.decode(CatalogData.png(100, 100), 32, 64);
		cache.put("a", decoded);
		cache.put("b", decoded);
		cache.get("a");
		cache.put("c", decoded);
		assertNotNull(cache.get("a"), "mục vừa dùng được giữ");
		assertNull(cache.get("b"), "mục lâu nhất bị bỏ");
		assertEquals(64, decoded.preview().getWidth(), 0.5);
	}

	@Test
	void mapsServerErrorsToFields() {
		Form form = Fx.call(() -> new Form(1));
		TextField isbn = new TextField();
		TextField phone = new TextField();
		ServerErrors errors = new ServerErrors().field("isbn", form, isbn).field("phoneNumber", form, phone)
				.code(com.omegabook.common.error.ApiErrorCode.PHONE_NUMBER_IN_USE, "phoneNumber");
		ApiException validation = new ApiException(400, new ApiError("Lỗi", 400, "Dữ liệu không hợp lệ",
				"VALIDATION_FAILED", Map.of("isbn", "ISBN đã dùng", "khac", "bỏ qua"), null, null),
				"Dữ liệu không hợp lệ", null);
		assertEquals(Map.of("isbn", "ISBN đã dùng"), errors.messages(validation));
		ApiException duplicate = new ApiException(409, new ApiError("Lỗi", 409, "Số điện thoại đã dùng",
				"PHONE_NUMBER_IN_USE", null, null, null), "Số điện thoại đã dùng", null);
		assertEquals(Map.of("phoneNumber", "Số điện thoại đã dùng"), errors.messages(duplicate));
		assertTrue(errors.messages(new RuntimeException("mất mạng")).isEmpty());
		assertFalse(Fx.call(() -> errors.apply(new RuntimeException("x"))));
	}
}
