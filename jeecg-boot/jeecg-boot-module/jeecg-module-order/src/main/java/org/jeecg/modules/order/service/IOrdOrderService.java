package org.jeecg.modules.order.service;

import com.baomidou.mybatisplus.extension.service.IService;
import org.jeecg.modules.order.entity.OrdOrder;
import org.jeecg.modules.order.entity.OrdOrderItem;

public interface IOrdOrderService extends IService<OrdOrder> {
    String createOrder(String userId, String productId, Integer quantity, String requestId);
    String flashOrder(String userId, String productId, Integer quantity, String requestId);
    void transitionStatus(String orderNo, String targetStatus, String expectedCurrent);
    void pay(String orderNo);
    void cancel(String orderNo, String bizType);
    OrdOrderItem getOrderItem(String orderNo);
}
