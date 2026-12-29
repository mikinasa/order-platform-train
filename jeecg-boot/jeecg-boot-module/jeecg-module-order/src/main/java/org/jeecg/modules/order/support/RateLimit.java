package org.jeecg.modules.order.support;

import java.lang.annotation.*;

/** Redis 原子接口限流注解（按用户维度） */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface RateLimit {
    String key();
    int limit() default 60;
    int window() default 60;
}
