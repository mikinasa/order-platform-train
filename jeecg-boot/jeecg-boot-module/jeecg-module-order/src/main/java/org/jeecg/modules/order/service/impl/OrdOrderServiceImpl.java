package org.jeecg.modules.order.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jeecg.common.exception.JeecgBootException;
import org.jeecg.modules.order.constant.OrderStatus;
import org.jeecg.modules.order.entity.OrdOrder;
import org.jeecg.modules.order.entity.OrdOrderItem;
import org.jeecg.modules.order.entity.OrdMessageLog;
import org.jeecg.modules.order.entity.OrdOrderStatusLog;
import org.jeecg.modules.order.entity.OrdProduct;
import org.jeecg.modules.order.mapper.OrdOrderItemMapper;
import org.jeecg.modules.order.mapper.OrdMessageLogMapper;
import org.jeecg.modules.order.mapper.OrdOrderMapper;
import org.jeecg.modules.order.mq.OrderCreatedEvent;
import org.jeecg.modules.order.mq.OrderEventPublisher;
import org.jeecg.modules.order.mq.OrderRabbitConfig;
import org.jeecg.modules.order.service.IOrdOrderService;
import org.jeecg.modules.order.service.IOrdProductService;
import org.slf4j.MDC;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.Date;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

@Slf4j
@Service
@RequiredArgsConstructor
public class OrdOrderServiceImpl extends ServiceImpl<OrdOrderMapper, OrdOrder> implements IOrdOrderService {

    private static final String IDEM_PREFIX = "idem:order:";
    private static final String ERR_ORDER_MISSING = "\u8ba2\u5355\u4e0d\u5b58\u5728";
    private static final String ERR_PRODUCT_MISSING = "\u5546\u54c1\u4e0d\u5b58\u5728\u6216\u5df2\u4e0b\u67b6";
    private static final String ERR_DUP = "\u91cd\u590d\u8bf7\u6c42\uff0c\u8bf7\u52ff\u91cd\u590d\u63d0\u4ea4";

    private final OrdOrderItemMapper orderItemMapper;
    private final IOrdProductService ordProductService;
    private final OrderEventPublisher orderEventPublisher;
    private final StringRedisTemplate stringRedisTemplate;
    private final OrdMessageLogMapper messageLogMapper;
    private final org.jeecg.modules.order.mapper.OrdOrderStatusLogMapper statusLogMapper;
    private final ObjectMapper objectMapper;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public String createOrder(String userId, String productId, Integer quantity, String requestId) {
        return createOrderInternal(userId, productId, quantity, requestId, false);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public String flashOrder(String userId, String productId, Integer quantity, String requestId) {
        return createOrderInternal(userId, productId, quantity, requestId, true);
    }

    private String createOrderInternal(String userId, String productId, Integer quantity,
                                       String requestId, boolean flash) {
        if (requestId == null || requestId.isBlank()) {
            throw new JeecgBootException("requestId required", 400);
        }
        String idemKey = IDEM_PREFIX + requestId;
        if (!Boolean.TRUE.equals(stringRedisTemplate.opsForValue()
                .setIfAbsent(idemKey, "1", Duration.ofSeconds(30)))) {
            throw new JeecgBootException(ERR_DUP, 409);
        }
        boolean preDeducted = false;
        try {
            if (flash) {
                ordProductService.tryPreDeductRedis(productId, quantity);
                preDeducted = true;
            }
            OrdProduct product = ordProductService.getById(productId);
            if (product == null || !Integer.valueOf(1).equals(product.getStatus())) {
                throw new JeecgBootException(ERR_PRODUCT_MISSING, 404);
            }
            if (quantity == null || quantity <= 0) {
                throw new JeecgBootException("quantity must be positive", 400);
            }
            String orderNo = "ORD" + System.currentTimeMillis()
                    + String.format("%04d", ThreadLocalRandom.current().nextInt(10000));
            BigDecimal totalAmount = product.getPrice().multiply(BigDecimal.valueOf(quantity));

            OrdOrder order = new OrdOrder();
            order.setOrderNo(orderNo).setUserId(userId).setTotalAmount(totalAmount)
                    .setStatus(OrderStatus.CREATED).setCreateTime(new Date());
            baseMapper.insert(order);

            OrdOrderItem item = new OrdOrderItem();
            item.setOrderNo(orderNo).setProductId(product.getId()).setProductName(product.getName())
                    .setPrice(product.getPrice()).setQuantity(quantity).setCreateTime(new Date());
            orderItemMapper.insert(item);

            ordProductService.deductStockWithLog(productId, quantity, "ORDER_DEDUCT", orderNo);
            OrderCreatedEvent event = new OrderCreatedEvent(
                    UUID.randomUUID().toString(), orderNo, userId, productId, quantity);
            OrdMessageLog outbox = new OrdMessageLog();
            outbox.setId(UUID.randomUUID().toString().replace("-", ""));
            outbox.setMessageId(event.messageId());
            outbox.setTopic(OrderRabbitConfig.ORDER_CREATED_QUEUE);
            outbox.setStatus("PENDING");
            try {
                outbox.setPayload(objectMapper.writeValueAsString(event));
            } catch (Exception e) {
                throw new IllegalStateException("serialize order event failed", e);
            }
            messageLogMapper.insert(outbox);
            publishAfterCommit(event);
            log.info("[traceId={}] order created: orderNo={}, userId={}, amount={}, flash={}",
                    MDC.get("traceId"), orderNo, userId, totalAmount, flash);
            return orderNo;
        } catch (RuntimeException e) {
            stringRedisTemplate.delete(idemKey);
            if (preDeducted) ordProductService.compensateRedisStock(productId, quantity);
            throw e;
        }
    }

    private void publishAfterCommit(OrderCreatedEvent event) {
        Runnable publish = () -> {
            try {
                orderEventPublisher.publishOrderCreated(event);
            } catch (RuntimeException e) {
                log.error("[MQ] publish failed, outbox retains PENDING: messageId={}", event.messageId(), e);
            }
        };
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    publish.run();
                }
            });
        } else {
            publish.run();
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void transitionStatus(String orderNo, String targetStatus, String expectedCurrent) {
        OrdOrder order = getOne(new LambdaQueryWrapper<OrdOrder>().eq(OrdOrder::getOrderNo, orderNo));
        if (order == null) throw new JeecgBootException(ERR_ORDER_MISSING, 404);
        String current = expectedCurrent != null ? expectedCurrent : order.getStatus();
        if (!OrderStatus.canTransition(current, targetStatus)) {
            throw new JeecgBootException("illegal transition: " + current + " -> " + targetStatus, 409);
        }
        LambdaUpdateWrapper<OrdOrder> wrapper = new LambdaUpdateWrapper<OrdOrder>()
                .eq(OrdOrder::getOrderNo, orderNo).eq(OrdOrder::getStatus, current)
                .set(OrdOrder::getStatus, targetStatus).set(OrdOrder::getUpdateTime, new Date());
        if (OrderStatus.PAID.equals(targetStatus)) wrapper.set(OrdOrder::getPayTime, new Date());
        if (baseMapper.update(null, wrapper) <= 0) {
            throw new JeecgBootException("order status changed, please retry", 409);
        }
        OrdOrderStatusLog statusLog = new OrdOrderStatusLog();
        statusLog.setId(UUID.randomUUID().toString().replace("-", ""));
        statusLog.setOrderNo(orderNo);
        statusLog.setFromStatus(current);
        statusLog.setToStatus(targetStatus);
        statusLog.setOperator(currentOperator());
        statusLog.setReason(targetStatus);
        statusLog.setTraceId(MDC.get("traceId"));
        statusLog.setCreateTime(new Date());
        statusLogMapper.insert(statusLog);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void ship(String orderNo) {
        transitionStatus(orderNo, OrderStatus.SHIPPED, OrderStatus.PAID);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void complete(String orderNo) {
        transitionStatus(orderNo, OrderStatus.COMPLETED, OrderStatus.SHIPPED);
    }

    @Override
    public List<OrdOrderStatusLog> listStatusLogs(String orderNo) {
        return statusLogMapper.selectList(new LambdaQueryWrapper<OrdOrderStatusLog>()
                .eq(OrdOrderStatusLog::getOrderNo, orderNo)
                .orderByAsc(OrdOrderStatusLog::getCreateTime));
    }

    private String currentOperator() {
        try {
            Object principal = org.apache.shiro.SecurityUtils.getSubject().getPrincipal();
            if (principal instanceof org.jeecg.common.system.vo.LoginUser user) return user.getUsername();
        } catch (Exception ignored) {
            // 单元测试或定时任务无 Shiro 上下文
        }
        return "system";
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void pay(String orderNo) {
        transitionStatus(orderNo, OrderStatus.PAID, OrderStatus.CREATED);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void cancel(String orderNo, String bizType) {
        OrdOrder order = getOne(new LambdaQueryWrapper<OrdOrder>().eq(OrdOrder::getOrderNo, orderNo));
        if (order == null || OrderStatus.isTerminal(order.getStatus())) return;
        String before = order.getStatus();
        transitionStatus(orderNo, OrderStatus.CANCELLED, before);
        if (OrderStatus.CREATED.equals(before)) {
            OrdOrderItem item = getOrderItem(orderNo);
            if (item != null) {
                ordProductService.rollbackStockWithLog(item.getProductId(), item.getQuantity(),
                        bizType == null ? "ORDER_ROLLBACK" : bizType, orderNo);
            }
        }
    }

    @Override
    public OrdOrderItem getOrderItem(String orderNo) {
        return orderItemMapper.selectOne(new LambdaQueryWrapper<OrdOrderItem>()
                .eq(OrdOrderItem::getOrderNo, orderNo).last("LIMIT 1"));
    }
}
