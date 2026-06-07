package com.omegabook.server.access;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

import com.omegabook.common.enums.Permission;

/**
 * Endpoint cần ít nhất một trong các quyền (ở nơi dùng được: toàn chuỗi, một cửa hàng bất kỳ, hoặc cửa hàng gốc tuỳ
 * phạm vi của quyền). Với chứng từ, service kiểm thêm quyền tại đúng cửa hàng của chứng từ.
 */
@Target({ ElementType.METHOD, ElementType.TYPE })
@Retention(RetentionPolicy.RUNTIME)
public @interface RequiresPermission {
	Permission[] value();
}
