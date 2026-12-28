package org.jeecg.modules.order.service;

import com.baomidou.mybatisplus.extension.service.IService;
import org.jeecg.modules.order.entity.OrdProduct;

public interface IOrdProductService extends IService<OrdProduct> {

    /** MySQL 条件更新扣库存，返回是否成功 */
    boolean deductStock(String productId, Integer quantity);

    // TODO Day2: getDetailCached / evictCache / tryPreDeductRedis / compensateRedisStock
    // TODO Day3: deductStockWithLog / rollbackStockWithLog（写 ord_stock_log）
}
