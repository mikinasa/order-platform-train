package org.jeecg.modules.order.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jeecg.common.exception.JeecgBootException;
import org.jeecg.modules.order.constant.OrderStatus;
import org.jeecg.modules.order.entity.OrdOrder;
import org.jeecg.modules.order.entity.OrdOrderItem;
import org.jeecg.modules.order.entity.OrdProduct;
import org.jeecg.modules.order.mapper.OrdOrderItemMapper;
import org.jeecg.modules.order.mapper.OrdOrderMapper;
import org.jeecg.modules.order.mq.OrderCreatedEvent;
import org.jeecg.modules.order.mq.OrderEventPublisher;
import org.jeecg.modules.order.service.IOrdOrderService;
import org.jeecg.modules.order.service.IOrdProductService;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.Date;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

@Slf4j
@Service
@RequiredArgsConstructor
public class OrdOrderServiceImpl extends ServiceImpl<OrdOrderMapper, OrdOrder> implements IOrdOrderService {

    private static final String IDEM_PREFIX = "idem:order:";

    private final OrdOrderItemMapper orderItemMapper;
    private final IOrdProductService ordProductService;
    private final OrderEventPublisher orderEventPublisher;
    private final StringRedisTemplate stringRedisTemplate;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public String createOrder(String userId, String productId, Integer quantity, String requestId) {
        if (requestId == null || requestId.isBlank()) {
            throw new JeecgBootException("requestId 不能为空", 400);
        }
        String idemKey = IDEM_PREFIX + requestId;
        if (!Boolean.TRUE.equals(stringRedisTemplate.opsForValue()
                .setIfAbsent(idemKey, "1", Duration.ofSeconds(30)))) {
            throw new JeecgBootException("重复请求，请勿重复提交", 409);
        }
        try {
            OrdProduct product = ordProductService.getById(productId);
            if (product == null || !Integer.valueOf(1).equals(product.getStatus())) {
                throw new JeecgBootException("商品不存在或已下架", 404);
            }
            if (quantity == null || quantity <= 0) {
                throw new JeecgBootException("数量必须大于 0", 400);
            }
            String orderNo = "ORD" + System.currentTimeMillis()
                    + String.format("%04d", ThreadLocalRandom.current().nextInt(10000));
            OrdOrder order = new OrdOrder();
            order.setOrderNo(orderNo).setUserId(userId)
                    .setTotalAmount(product.getPrice().multiply(BigDecimal.valueOf(quantity)))
                    .setStatus(OrderStatus.CREATED).setCreateTime(new Date());
            baseMapper.insert(order);

            OrdOrderItem item = new OrdOrderItem();
            item.setOrderNo(orderNo).setProductId(product.getId()).setProductName(product.getName())
                    .setPrice(product.getPrice()).setQuantity(quantity).setCreateTime(new Date());
            orderItemMapper.insert(item);

            ordProductService.deductStock(productId, quantity);
            OrderCreatedEvent event = new OrderCreatedEvent(
                    UUID.randomUUID().toString(), orderNo, userId, productId, quantity);
            publishAfterCommit(event);
            return orderNo;
        } catch (RuntimeException e) {
            stringRedisTemplate.delete(idemKey);
            throw e;
        }
    }

    private void publishAfterCommit(OrderCreatedEvent event) {
        // TODO Day6: 事务内写本地消息表 ord_message_log(PENDING)，改为可靠消息 + 补偿重投
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    orderEventPublisher.publishOrderCreated(event);
                }
            });
        } else {
            orderEventPublisher.publishOrderCreated(event);
        }
    }

    @Override
    public OrdOrderItem getOrderItem(String orderNo) {
        return orderItemMapper.selectOne(new LambdaQueryWrapper<OrdOrderItem>()
                .eq(OrdOrderItem::getOrderNo, orderNo).last("LIMIT 1"));
    }

    // TODO Day3: 状态机校验、支付、取消回滚库存并写 ord_stock_log
    // TODO Day2: flashOrder 抢购下单，Redis + Lua 原子预扣 + 失败补偿
}
