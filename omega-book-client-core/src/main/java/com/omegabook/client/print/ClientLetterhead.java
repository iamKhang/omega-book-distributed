package com.omegabook.client.print;

import com.omegabook.client.session.ClientContext;
import com.omegabook.documents.Letterhead;

/** Đầu phiếu của phiên đăng nhập hiện tại (thông tin doanh nghiệp đọc từ máy chủ). */
final class ClientLetterhead {

	private ClientLetterhead() {
	}

	/** Có thể gọi server lần đầu: không gọi trên luồng giao diện. */
	static Letterhead current() {
		return new Letterhead(ClientContext.company());
	}
}
