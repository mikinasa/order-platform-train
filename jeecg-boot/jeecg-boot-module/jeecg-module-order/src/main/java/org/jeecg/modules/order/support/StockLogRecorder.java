package org.jeecg.modules.order.support;

import lombok.RequiredArgsConstructor;
import org.jeecg.modules.order.entity.OrdStockLog;
import org.jeecg.modules.order.mapper.OrdStockLogMapper;
import org.springframework.stereotype.Component;
import java.util.Date;

@Component
@RequiredArgsConstructor
public class StockLogRecorder {
    private final OrdStockLogMapper stockLogMapper;

    public void record(String productId, int changeAmount, int beforeStock, int afterStock,
                       String bizType, String bizNo) {
        OrdStockLog log = new OrdStockLog();
        log.setProductId(productId);
        log.setChangeAmount(changeAmount);
        log.setBeforeStock(beforeStock);
        log.setAfterStock(afterStock);
        log.setBizType(bizType);
        log.setBizNo(bizNo);
        log.setCreateTime(new Date());
        stockLogMapper.insert(log);
    }
}
