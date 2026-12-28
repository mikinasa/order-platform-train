package org.jeecg.modules.order.service;

import com.baomidou.mybatisplus.extension.service.IService;
import org.jeecg.modules.order.entity.OrdOrder;
import org.jeecg.modules.order.entity.OrdOrderItem;

public interface IOrdOrderService extends IService<OrdOrder> {

    /** 创建订单：requestId 幂等 + 条件扣库存 + 发布订单创建事件 */
    String createOrder(String userId, String productId, Integer quantity, String requestId);

    OrdOrderItem getOrderItem(String orderNo);

    // TODO Day3: transitionStatus / pay / cancel（状态机校验 + 库存回滚 + 流水）
    // TODO Day2: flashOrder（Redis + Lua 原子预扣）
}
