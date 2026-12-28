package org.jeecg.modules.order.service;

import com.baomidou.mybatisplus.extension.service.IService;
import org.jeecg.modules.order.entity.OrdProduct;

import java.util.Map;

public interface IOrdProductService extends IService<OrdProduct> {
    boolean deductStock(String productId, Integer quantity);
    boolean deductStockWithLog(String productId, Integer quantity, String bizType, String bizNo);
    boolean rollbackStockWithLog(String productId, Integer quantity, String bizType, String bizNo);
    OrdProduct getDetailCached(String id);
    void evictCache(String id);
    Long tryPreDeductRedis(String productId, Integer quantity);
    void compensateRedisStock(String productId, Integer quantity);
    Map<String, Object> getCacheStats();
}