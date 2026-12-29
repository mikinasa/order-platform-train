package org.jeecg.modules.order.support;

import lombok.RequiredArgsConstructor;
import org.apache.shiro.SecurityUtils;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.reflect.MethodSignature;
import org.jeecg.common.exception.JeecgBootException;
import org.jeecg.common.system.vo.LoginUser;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;

import java.util.Collections;

@Aspect
@Component
@RequiredArgsConstructor
public class RateLimitAspect {

    private static final String PREFIX = "ord:ratelimit:";
    private static final String LUA =
            "local c = tonumber(redis.call('INCR', KEYS[1])) " +
            "if c == 1 then redis.call('EXPIRE', KEYS[1], tonumber(ARGV[1])) end " +
            "return c";

    private final StringRedisTemplate redisTemplate;
    private final OrderAuditService auditService;

    @Around("@annotation(org.jeecg.modules.order.support.RateLimit)")
    public Object around(ProceedingJoinPoint pjp) throws Throwable {
        MethodSignature sig = (MethodSignature) pjp.getSignature();
        RateLimit cfg = sig.getMethod().getAnnotation(RateLimit.class);
        if (cfg == null) return pjp.proceed();
        String user = currentUser();
        String key = PREFIX + cfg.key() + ":" + user;
        DefaultRedisScript<Long> script = new DefaultRedisScript<>();
        script.setScriptText(LUA);
        script.setResultType(Long.class);
        Long count = redisTemplate.execute(script, Collections.singletonList(key),
                String.valueOf(cfg.window()));
        if (count != null && count > cfg.limit()) {
            auditService.record("RATE_LIMIT_REJECT", cfg.key(), user,
                    "limit=" + cfg.limit() + ", window=" + cfg.window() + "s, count=" + count);
            throw new JeecgBootException("请求过于频繁，请稍后再试", 429);
        }
        return pjp.proceed();
    }

    private String currentUser() {
        try {
            Object principal = SecurityUtils.getSubject().getPrincipal();
            if (principal instanceof LoginUser u) return u.getUsername();
        } catch (Exception ignored) {
            // 无 Shiro 上下文
        }
        return "anonymous";
    }
}
