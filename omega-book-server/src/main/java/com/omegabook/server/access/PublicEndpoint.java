package com.omegabook.server.access;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** Không cần đăng nhập (đăng nhập, đổi mật khẩu từ màn hình đăng nhập). Phải mở thêm trong SecurityConfig. */
@Target({ ElementType.METHOD, ElementType.TYPE })
@Retention(RetentionPolicy.RUNTIME)
public @interface PublicEndpoint {
}
