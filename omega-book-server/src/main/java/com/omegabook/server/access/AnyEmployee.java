package com.omegabook.server.access;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** Mọi nhân viên đã đăng nhập đều dùng được (dữ liệu tra cứu như danh mục, danh sách cửa hàng). */
@Target({ ElementType.METHOD, ElementType.TYPE })
@Retention(RetentionPolicy.RUNTIME)
public @interface AnyEmployee {
}
