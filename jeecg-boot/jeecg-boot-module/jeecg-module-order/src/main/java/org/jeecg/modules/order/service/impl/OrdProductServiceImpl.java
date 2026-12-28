package org.jeecg.modules.order.service.impl;

import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.jeecg.common.exception.JeecgBootException;
import org.jeecg.modules.order.entity.OrdProduct;
import org.jeecg.modules.order.mapper.OrdProductMapper;
import org.jeecg.modules.order.service.IOrdProductService;
import org.jeecg.modules.order.support.StockLogRecorder;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

@Service
@RequiredArgsConstructor
public class OrdProductServiceImpl extends ServiceImpl<OrdProductMapper, OrdProduct> implements IOrdProductService {

    public static final String CACHE_PREFIX = "ord:product:detail:";
    public static final String STOCK_PREFIX = "ord:product:stock:";
    private static final String LOCK_PREFIX = "ord:product:lock:";
    private static final String NULL_VALUE = "__NULL__";
    private static final String CACHE_HIT_KEY = "ord:cache:hit";
    private static final String CACHE_MISS_KEY = "ord:cache:miss";

    private static final String LUA_PREDEDUCT =
            "local stock = tonumber(redis.call('GET', KEYS[1])) " +
            "if not stock then return -2 end " +
            "local qty = tonumber(ARGV[1]) " +
            "if stock < qty then return -1 end " +
            "return redis.call('DECRBY', KEYS[1], qty)";

    private final StringRedisTemplate redisTemplate;
    private final StockLogRecorder stockLogRecorder;
    private final ObjectMapper objectMapper;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean deductStock(String productId, Integer quantity) {
        return deductStockWithLog(productId, quantity, "ORDER_DEDUCT", null);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean deductStockWithLog(String productId, Integer quantity, String bizType, String bizNo) {
        OrdProduct before = requireOnSale(productId);
        LambdaUpdateWrapper<OrdProduct> wrapper = new LambdaUpdateWrapper<OrdProduct>()
                .eq(OrdProduct::getId, productId)
                .eq(OrdProduct::getStatus, 1)
                .ge(OrdProduct::getStock, quantity)
                .setSql("stock = stock - " + quantity)
                .setSql("version = version + 1");
        if (baseMapper.update(null, wrapper) <= 0) {
            throw new JeecgBootException("\u5e93\u5b58\u4e0d\u8db3\uff0c\u4e0b\u5355\u5931\u8d25", 409);
        }
        OrdProduct after = getById(productId);
        stockLogRecorder.record(productId, -quantity, before.getStock(), after.getStock(), bizType, bizNo);
        evictCache(productId);
        redisTemplate.opsForValue().set(STOCK_PREFIX + productId, String.valueOf(after.getStock()), Duration.ofMinutes(10));
        return true;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean rollbackStockWithLog(String productId, Integer quantity, String bizType, String bizNo) {
        OrdProduct before = getById(productId);
        if (before == null) {
            throw new JeecgBootException("\u5546\u54c1\u4e0d\u5b58\u5728", 404);
        }
        LambdaUpdateWrapper<OrdProduct> wrapper = new LambdaUpdateWrapper<OrdProduct>()
                .eq(OrdProduct::getId, productId)
                .setSql("stock = stock + " + quantity)
                .setSql("version = version + 1");
        baseMapper.update(null, wrapper);
        OrdProduct after = getById(productId);
        stockLogRecorder.record(productId, quantity, before.getStock(), after.getStock(), bizType, bizNo);
        evictCache(productId);
        redisTemplate.opsForValue().set(STOCK_PREFIX + productId, String.valueOf(after.getStock()), Duration.ofMinutes(10));
        return true;
    }

    @Override
    public OrdProduct getDetailCached(String id) {
        String key = CACHE_PREFIX + id;
        String cached = redisTemplate.opsForValue().get(key);
        if (NULL_VALUE.equals(cached)) {
            redisTemplate.opsForValue().increment(CACHE_HIT_KEY);
            return null;
        }
        if (cached != null) {
            redisTemplate.opsForValue().increment(CACHE_HIT_KEY);
            return deserialize(cached);
        }
        redisTemplate.opsForValue().increment(CACHE_MISS_KEY);
        String lockKey = LOCK_PREFIX + id;
        Boolean locked = redisTemplate.opsForValue().setIfAbsent(lockKey, "1", Duration.ofSeconds(3));
        try {
            if (Boolean.TRUE.equals(locked)) {
                cached = redisTemplate.opsForValue().get(key);
                if (cached != null) {
                    redisTemplate.opsForValue().increment(CACHE_HIT_KEY);
                    return NULL_VALUE.equals(cached) ? null : deserialize(cached);
                }
                OrdProduct product = getById(id);
                int ttl = 300 + ThreadLocalRandom.current().nextInt(60);
                redisTemplate.opsForValue().set(key, product == null ? NULL_VALUE : serialize(product),
                        Duration.ofSeconds(product == null ? 30 : ttl));
                return product;
            }
            Thread.sleep(50);
            return getDetailCached(id);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return getById(id);
        } finally {
            if (Boolean.TRUE.equals(locked)) redisTemplate.delete(lockKey);
        }
    }

    @Override
    public void evictCache(String id) {
        redisTemplate.delete(CACHE_PREFIX + id);
        redisTemplate.delete(STOCK_PREFIX + id);
    }

    @Override
    public Long tryPreDeductRedis(String productId, Integer quantity) {
        String stockKey = STOCK_PREFIX + productId;
        if (!Boolean.TRUE.equals(redisTemplate.hasKey(stockKey))) {
            OrdProduct product = requireOnSale(productId);
            redisTemplate.opsForValue().setIfAbsent(stockKey, String.valueOf(product.getStock()), Duration.ofMinutes(10));
        }
        DefaultRedisScript<Long> script = new DefaultRedisScript<>();
        script.setScriptText(LUA_PREDEDUCT);
        script.setResultType(Long.class);
        Long remaining = redisTemplate.execute(script, Collections.singletonList(stockKey), String.valueOf(quantity));
        if (remaining == null || remaining == -2L) {
            throw new JeecgBootException("\u5546\u54c1\u4e0d\u5b58\u5728\u6216\u5df2\u4e0b\u67b6", 404);
        }
        if (remaining == -1L) {
            throw new JeecgBootException("\u5e93\u5b58\u4e0d\u8db3\uff0c\u62a2\u8d2d\u5931\u8d25", 409);
        }
        return remaining;
    }

    @Override
    public void compensateRedisStock(String productId, Integer quantity) {
        redisTemplate.opsForValue().increment(STOCK_PREFIX + productId, quantity);
    }

    @Override
    public Map<String, Object> getCacheStats() {
        String hit = redisTemplate.opsForValue().get(CACHE_HIT_KEY);
        String miss = redisTemplate.opsForValue().get(CACHE_MISS_KEY);
        long h = hit == null ? 0L : Long.parseLong(hit);
        long m = miss == null ? 0L : Long.parseLong(miss);
        double rate = h + m == 0 ? 0D : Math.round(h * 10000D / (h + m)) / 100D;
        Map<String, Object> stats = new LinkedHashMap<>();
        stats.put("hitCount", h);
        stats.put("missCount", m);
        stats.put("hitRate", rate);
        return stats;
    }

    private OrdProduct requireOnSale(String productId) {
        OrdProduct product = getById(productId);
        if (product == null || !Integer.valueOf(1).equals(product.getStatus())) {
            throw new JeecgBootException("\u5546\u54c1\u4e0d\u5b58\u5728\u6216\u5df2\u4e0b\u67b6", 404);
        }
        return product;
    }

    private String serialize(OrdProduct product) {
        try {
            return objectMapper.writeValueAsString(product);
        } catch (Exception e) {
            throw new IllegalStateException("serialize product failed", e);
        }
    }

    private OrdProduct deserialize(String json) {
        try {
            return objectMapper.readValue(json, OrdProduct.class);
        } catch (Exception e) {
            throw new IllegalStateException("deserialize product failed", e);
        }
    }
}
