package org.jeecg.modules.order.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jeecg.common.exception.JeecgBootException;
import org.jeecg.modules.order.constant.OrderStatus;
import org.jeecg.modules.order.entity.*;
import org.jeecg.modules.order.mapper.*;
import org.jeecg.modules.order.mq.OrderCreatedEvent;
import org.jeecg.modules.order.mq.OrderEventPublisher;
import org.jeecg.modules.order.mq.OrderRabbitConfig;
import org.jeecg.modules.order.service.IOrdOrderService;
import org.jeecg.modules.order.service.IOrdProductService;
import org.jeecg.modules.order.service.OrdCouponService;
import org.jeecg.modules.order.support.OrderAuditService;
import org.slf4j.MDC;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.ThreadLocalRandom;

@Slf4j
@Service
@RequiredArgsConstructor
public class OrdOrderServiceImpl extends ServiceImpl<OrdOrderMapper, OrdOrder> implements IOrdOrderService {

    private static final String IDEM_PREFIX = "idem:order:";
    private static final String ERR_ORDER_MISSING = "订单不存在";
    private static final String ERR_PRODUCT_MISSING = "商品不存在或已下架";
    private static final String ERR_DUP = "重复请求，请勿重复提交";

    private final OrdOrderItemMapper orderItemMapper;
    private final IOrdProductService ordProductService;
    private final OrderEventPublisher orderEventPublisher;
    private final StringRedisTemplate stringRedisTemplate;
    private final OrdMessageLogMapper messageLogMapper;
    private final OrdOrderStatusLogMapper statusLogMapper;
    private final OrdAddressMapper addressMapper;
    private final OrdCartMapper cartMapper;
    private final OrdRefundMapper refundMapper;
    private final OrdCouponService ordCouponService;
    private final OrderAuditService auditService;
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
            String orderNo = genOrderNo();
            BigDecimal totalAmount = product.getPrice().multiply(BigDecimal.valueOf(quantity));

            OrdOrder order = new OrdOrder();
            order.setOrderNo(orderNo).setUserId(userId).setTotalAmount(totalAmount)
                    .setGoodsAmount(totalAmount).setDiscountAmount(BigDecimal.ZERO.setScale(2))
                    .setRequestId(requestId)
                    .setStatus(OrderStatus.CREATED).setCreateTime(new Date());
            baseMapper.insert(order);

            OrdOrderItem item = new OrdOrderItem();
            item.setOrderNo(orderNo).setProductId(product.getId()).setProductName(product.getName())
                    .setPrice(product.getPrice()).setQuantity(quantity).setCreateTime(new Date());
            orderItemMapper.insert(item);

            ordProductService.deductStockWithLog(productId, quantity, "ORDER_DEDUCT", orderNo);
            OrderCreatedEvent event = new OrderCreatedEvent(
                    UUID.randomUUID().toString(), orderNo, userId, productId, quantity);
            insertOutbox(event);
            publishAfterCommit(event);
            auditService.record("ORDER_CREATE", orderNo, userId,
                    "productId=" + productId + ", quantity=" + quantity + ", amount=" + totalAmount);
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

    /** 购物车/多明细批量下单：地址快照 + 优惠券核销 + 多SKU事务扣减 */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public String createBatch(String userId, String addressId, String couponId, String requestId,
                              List<BatchItem> items) {
        if (requestId == null || requestId.isBlank()) throw new JeecgBootException("requestId required", 400);
        if (items == null || items.isEmpty()) throw new JeecgBootException("订单明细不能为空", 400);
        Map<String, Integer> merged = new LinkedHashMap<>();
        for (BatchItem item : items) {
            if (item == null || item.productId() == null || item.productId().isBlank())
                throw new JeecgBootException("商品ID不能为空", 400);
            if (item.quantity() == null || item.quantity() <= 0)
                throw new JeecgBootException("quantity must be positive", 400);
            merged.merge(item.productId(), item.quantity(), Integer::sum);
        }
        String idemKey = IDEM_PREFIX + requestId;
        if (!Boolean.TRUE.equals(stringRedisTemplate.opsForValue()
                .setIfAbsent(idemKey, "1", Duration.ofSeconds(30)))) {
            throw new JeecgBootException(ERR_DUP, 409);
        }
        try {
            OrdAddress address = resolveAddress(userId, addressId);
            BigDecimal goodsAmount = BigDecimal.ZERO.setScale(2);
            Map<String, OrdProduct> products = new LinkedHashMap<>();
            for (Map.Entry<String, Integer> e : merged.entrySet()) {
                OrdProduct product = ordProductService.getById(e.getKey());
                if (product == null || !Integer.valueOf(1).equals(product.getStatus()))
                    throw new JeecgBootException(ERR_PRODUCT_MISSING, 404);
                products.put(e.getKey(), product);
                goodsAmount = goodsAmount.add(product.getPrice().multiply(BigDecimal.valueOf(e.getValue())));
            }
            String orderNo = genOrderNo();
            String templateCouponId = ordCouponService.resolveTemplateId(userId, couponId);
            BigDecimal discount = ordCouponService.apply(userId, templateCouponId, goodsAmount, orderNo);
            BigDecimal payAmount = goodsAmount.subtract(discount).setScale(2);
            OrdCoupon coupon = templateCouponId == null ? null : ordCouponService.couponById(templateCouponId);

            OrdOrder order = new OrdOrder();
            order.setOrderNo(orderNo).setUserId(userId).setRequestId(requestId)
                    .setGoodsAmount(goodsAmount).setDiscountAmount(discount).setTotalAmount(payAmount)
                    .setCouponId(coupon == null ? null : coupon.getId())
                    .setCouponCode(coupon == null ? null : coupon.getCouponCode())
                    .setStatus(OrderStatus.CREATED).setCreateTime(new Date());
            if (address != null) {
                order.setReceiver(address.getReceiver()).setPhone(address.getPhone())
                        .setAddress(address.getProvince() + " " + address.getCity() + " "
                                + address.getDistrict() + " " + address.getDetail());
            }
            baseMapper.insert(order);

            int totalQty = 0;
            for (Map.Entry<String, Integer> e : merged.entrySet()) {
                OrdProduct product = products.get(e.getKey());
                OrdOrderItem item = new OrdOrderItem();
                item.setOrderNo(orderNo).setProductId(product.getId()).setProductName(product.getName())
                        .setPrice(product.getPrice()).setQuantity(e.getValue()).setCreateTime(new Date());
                orderItemMapper.insert(item);
                ordProductService.deductStockWithLog(product.getId(), e.getValue(), "ORDER_DEDUCT", orderNo);
                totalQty += e.getValue();
                cartMapper.deletePhysicalByUserAndProduct(userId, product.getId());
            }
            OrderCreatedEvent event = new OrderCreatedEvent(UUID.randomUUID().toString(), orderNo,
                    userId, merged.keySet().iterator().next(), totalQty);
            insertOutbox(event);
            publishAfterCommit(event);
            auditService.record("ORDER_BATCH_CREATE", orderNo, userId,
                    "skuCount=" + merged.size() + ", qty=" + totalQty + ", goods=" + goodsAmount
                            + ", discount=" + discount + ", pay=" + payAmount
                            + ", receiver=" + (address == null ? "-" : address.getReceiver())
                            + ", phone=" + (address == null ? "-" : OrderAuditService.maskPhone(address.getPhone())));
            return orderNo;
        } catch (RuntimeException e) {
            stringRedisTemplate.delete(idemKey);
            throw e;
        }
    }

    private OrdAddress resolveAddress(String userId, String addressId) {
        OrdAddress address;
        if (addressId != null && !addressId.isBlank()) {
            address = addressMapper.selectOne(new LambdaQueryWrapper<OrdAddress>()
                    .eq(OrdAddress::getId, addressId).eq(OrdAddress::getUserId, userId).last("LIMIT 1"));
            if (address == null) throw new JeecgBootException("收货地址不存在", 404);
        } else {
            address = addressMapper.selectOne(new LambdaQueryWrapper<OrdAddress>()
                    .eq(OrdAddress::getUserId, userId).orderByDesc(OrdAddress::getIsDefault)
                    .last("LIMIT 1"));
        }
        return address;
    }

    private String genOrderNo() {
        return "ORD" + System.currentTimeMillis()
                + String.format("%04d", ThreadLocalRandom.current().nextInt(10000));
    }

    private void insertOutbox(OrderCreatedEvent event) {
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
        auditService.record("ORDER_SHIP", orderNo, currentOperator(), "status=SHIPPED");
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void complete(String orderNo) {
        transitionStatus(orderNo, OrderStatus.COMPLETED, OrderStatus.SHIPPED);
        auditService.record("ORDER_COMPLETE", orderNo, currentOperator(), "status=COMPLETED");
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void pay(String orderNo) {
        transitionStatus(orderNo, OrderStatus.PAID, OrderStatus.CREATED);
        auditService.record("ORDER_PAY", orderNo, currentOperator(), "status=PAID");
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void cancel(String orderNo, String bizType) {
        OrdOrder order = getOne(new LambdaQueryWrapper<OrdOrder>().eq(OrdOrder::getOrderNo, orderNo));
        if (order == null || OrderStatus.isTerminal(order.getStatus())) return;
        String before = order.getStatus();
        transitionStatus(orderNo, OrderStatus.CANCELLED, before);
        if (OrderStatus.CREATED.equals(before)) {
            for (OrdOrderItem item : listOrderItems(orderNo)) {
                ordProductService.rollbackStockWithLog(item.getProductId(), item.getQuantity(),
                        bizType == null ? "ORDER_ROLLBACK" : bizType, orderNo);
            }
            ordCouponService.releaseByOrderNo(orderNo);
        }
        auditService.record("ORDER_CANCEL", orderNo, currentOperator(), "from=" + before);
    }

    /** 申请退款：支持整单或部分商品，订单进入 REFUNDING 并记录轨迹 */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public String applyRefund(String orderNo, String productId, Integer quantity, String reason) {
        OrdOrder order = getOne(new LambdaQueryWrapper<OrdOrder>().eq(OrdOrder::getOrderNo, orderNo));
        if (order == null) throw new JeecgBootException(ERR_ORDER_MISSING, 404);
        if (!OrderStatus.canRefund(order.getStatus()))
            throw new JeecgBootException("当前订单状态不允许申请退款", 409);
        Long applying = refundMapper.selectCount(new LambdaQueryWrapper<OrdRefund>()
                .eq(OrdRefund::getOrderNo, orderNo).in(OrdRefund::getStatus, "APPLYING", "APPROVED"));
        if (applying > 0) throw new JeecgBootException("该订单已存在退款申请", 409);
        List<OrdOrderItem> items = listOrderItems(orderNo);
        BigDecimal amount;
        int refundQty;
        if (productId == null || productId.isBlank()) {
            amount = order.getTotalAmount();
            refundQty = items.stream().mapToInt(OrdOrderItem::getQuantity).sum();
        } else {
            OrdOrderItem target = items.stream().filter(i -> productId.equals(i.getProductId()))
                    .findFirst().orElseThrow(() -> new JeecgBootException("订单中无此商品", 404));
            int qty = quantity == null ? target.getQuantity() : quantity;
            if (qty <= 0 || qty > target.getQuantity()) throw new JeecgBootException("退款数量不合法", 400);
            refundQty = qty;
            amount = target.getPrice().multiply(BigDecimal.valueOf(qty)).setScale(2);
        }
        OrdRefund refund = new OrdRefund();
        String refundNo = "RF" + System.currentTimeMillis()
                + String.format("%04d", ThreadLocalRandom.current().nextInt(10000));
        refund.setId(UUID.randomUUID().toString().replace("-", ""));
        refund.setRefundNo(refundNo).setOrderNo(orderNo).setProductId(productId)
                .setQuantity(refundQty).setAmount(amount).setReason(reason).setStatus("APPLYING")
                .setCreateBy(currentOperator()).setCreateTime(new Date());
        refundMapper.insert(refund);
        transitionStatus(orderNo, OrderStatus.REFUNDING, order.getStatus());
        auditService.record("REFUND_APPLY", refundNo, currentOperator(),
                "orderNo=" + orderNo + ", amount=" + amount + ", reason=" + reason);
        return refundNo;
    }

    /** 审核退款：通过则回滚库存/优惠券并置 REFUNDED，驳回则恢复订单原状态 */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void auditRefund(String refundNo, boolean approve, String reason) {
        OrdRefund refund = refundMapper.selectOne(new LambdaQueryWrapper<OrdRefund>()
                .eq(OrdRefund::getRefundNo, refundNo).last("LIMIT 1"));
        if (refund == null) throw new JeecgBootException("退款单不存在", 404);
        if (!"APPLYING".equals(refund.getStatus())) throw new JeecgBootException("退款单已处理", 409);
        OrdOrder order = getOne(new LambdaQueryWrapper<OrdOrder>().eq(OrdOrder::getOrderNo, refund.getOrderNo()));
        if (order == null || !OrderStatus.REFUNDING.equals(order.getStatus()))
            throw new JeecgBootException("订单状态非退款中", 409);
        refund.setStatus(approve ? "APPROVED" : "REJECTED")
                .setAuditBy(currentOperator()).setAuditTime(new Date()).setUpdateTime(new Date());
        refundMapper.updateById(refund);
        if (approve) {
            List<OrdOrderItem> items = listOrderItems(refund.getOrderNo());
            for (OrdOrderItem item : items) {
                if (refund.getProductId() != null && !refund.getProductId().isBlank()
                        && !refund.getProductId().equals(item.getProductId())) continue;
                int qty = refund.getQuantity() > 0 ? refund.getQuantity() : item.getQuantity();
                ordProductService.rollbackStockWithLog(item.getProductId(), qty,
                        "ORDER_REFUND", refund.getRefundNo());
            }
            transitionStatus(refund.getOrderNo(), OrderStatus.REFUNDED, OrderStatus.REFUNDING);
            if (refund.getProductId() == null || refund.getProductId().isBlank()) {
                ordCouponService.releaseByOrderNo(refund.getOrderNo());
            }
            auditService.record("REFUND_APPROVE", refundNo, currentOperator(),
                    "amount=" + refund.getAmount() + ", reason=" + reason);
        } else {
            String previous = previousStatusBeforeRefunding(refund.getOrderNo());
            transitionStatus(refund.getOrderNo(), previous, OrderStatus.REFUNDING);
            auditService.record("REFUND_REJECT", refundNo, currentOperator(),
                    "restore=" + previous + ", reason=" + reason);
        }
    }

    private String previousStatusBeforeRefunding(String orderNo) {
        List<OrdOrderStatusLog> logs = statusLogMapper.selectList(new LambdaQueryWrapper<OrdOrderStatusLog>()
                .eq(OrdOrderStatusLog::getOrderNo, orderNo).orderByDesc(OrdOrderStatusLog::getCreateTime));
        return logs.stream().filter(l -> OrderStatus.REFUNDING.equals(l.getToStatus()))
                .map(OrdOrderStatusLog::getFromStatus).findFirst().orElse(OrderStatus.PAID);
    }

    @Override
    public List<OrdOrderItem> listOrderItems(String orderNo) {
        return orderItemMapper.selectByOrderNo(orderNo);
    }

    @Override
    public OrdOrderItem getOrderItem(String orderNo) {
        List<OrdOrderItem> rows = listOrderItems(orderNo);
        return rows.isEmpty() ? null : rows.get(0);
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
}
