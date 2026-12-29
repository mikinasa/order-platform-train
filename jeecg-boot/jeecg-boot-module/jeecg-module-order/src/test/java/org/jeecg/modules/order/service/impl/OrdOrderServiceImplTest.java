package org.jeecg.modules.order.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.baomidou.mybatisplus.extension.repository.CrudRepository;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.jeecg.common.exception.JeecgBootException;
import org.jeecg.modules.order.constant.OrderStatus;
import org.jeecg.modules.order.entity.OrdOrder;
import org.jeecg.modules.order.entity.OrdOrderItem;
import org.jeecg.modules.order.entity.OrdOrderStatusLog;
import org.jeecg.modules.order.entity.OrdProduct;
import org.jeecg.modules.order.mapper.OrdMessageLogMapper;
import org.jeecg.modules.order.mapper.OrdOrderItemMapper;
import org.jeecg.modules.order.mapper.OrdOrderMapper;
import org.jeecg.modules.order.mapper.OrdOrderStatusLogMapper;
import org.jeecg.modules.order.mq.OrderEventPublisher;
import org.jeecg.modules.order.service.IOrdProductService;
import org.jeecg.modules.order.service.OrdCouponService;
import org.jeecg.modules.order.support.OrderAuditService;
import org.jeecg.modules.order.mapper.OrdAddressMapper;
import org.jeecg.modules.order.mapper.OrdCartMapper;
import org.jeecg.modules.order.mapper.OrdRefundMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.lang.reflect.Field;
import java.math.BigDecimal;
import java.time.Duration;
import java.util.Date;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class OrdOrderServiceImplTest {

    @Mock private OrdOrderMapper orderMapper;
    @Mock private OrdOrderItemMapper orderItemMapper;
    @Mock private IOrdProductService productService;
    @Mock private OrderEventPublisher publisher;
    @Mock private StringRedisTemplate redisTemplate;
    @Mock private ValueOperations<String, String> valueOperations;
    @Mock private OrdMessageLogMapper messageLogMapper;
    @Mock private OrdOrderStatusLogMapper statusLogMapper;
    @Mock private ObjectMapper objectMapper;
    @Mock private OrdCouponService couponService;
    @Mock private OrderAuditService auditService;
    @Mock private OrdAddressMapper addressMapper;
    @Mock private OrdCartMapper cartMapper;
    @Mock private OrdRefundMapper refundMapper;

    @InjectMocks private OrdOrderServiceImpl service;

    @BeforeEach
    void setUp() throws Exception {
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""), OrdOrder.class);
        Field field = CrudRepository.class.getDeclaredField("baseMapper");
        field.setAccessible(true);
        field.set(service, orderMapper);
    }

    @Test
    void duplicateRequestIdRejected() {
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        when(valueOperations.setIfAbsent(eq("idem:order:req-1"), eq("1"), any(Duration.class))).thenReturn(false);

        JeecgBootException ex = assertThrows(JeecgBootException.class,
                () -> service.createOrder("user1", "p1", 1, "req-1"));
        assertEquals(409, ex.getErrCode());
        verifyNoInteractions(productService, publisher, orderMapper);
    }

    @Test
    void flashCompensatesRedisWhenMysqlDeductFails() throws Exception {
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        when(valueOperations.setIfAbsent(anyString(), eq("1"), any(Duration.class))).thenReturn(true);
        when(productService.tryPreDeductRedis("p1", 2)).thenReturn(8L);
        OrdProduct product = new OrdProduct();
        product.setId("p1");
        product.setName("test");
        product.setPrice(new BigDecimal("10.00"));
        product.setStatus(1);
        when(productService.getById("p1")).thenReturn(product);
        when(orderMapper.insert(any(OrdOrder.class))).thenReturn(1);
        when(orderItemMapper.insert(any(OrdOrderItem.class))).thenReturn(1);
                when(productService.deductStockWithLog(eq("p1"), eq(2), eq("ORDER_DEDUCT"), anyString()))
                .thenThrow(new JeecgBootException("stock insufficient", 409));

        assertThrows(JeecgBootException.class,
                () -> service.flashOrder("user1", "p1", 2, "req-2"));
        verify(productService).compensateRedisStock("p1", 2);
        verify(redisTemplate).delete("idem:order:req-2");
        verifyNoInteractions(publisher);
    }

    @Test
    @SuppressWarnings("unchecked")
    void cancelRollsBackStockAndWritesLog() {
        OrdOrder order = new OrdOrder();
        order.setOrderNo("ORD-1");
        order.setStatus(OrderStatus.CREATED);
        when(orderMapper.selectOne(any(LambdaQueryWrapper.class), eq(true))).thenReturn(order);
        when(orderMapper.update(isNull(), any(LambdaUpdateWrapper.class))).thenReturn(1);
        OrdOrderItem item = new OrdOrderItem();
        item.setOrderNo("ORD-1");
        item.setProductId("p1");
        item.setQuantity(3);
        when(orderItemMapper.selectByOrderNo("ORD-1")).thenReturn(List.of(item));

        service.cancel("ORD-1", "ORDER_TIMEOUT");
        verify(productService).rollbackStockWithLog("p1", 3, "ORDER_TIMEOUT", "ORD-1");
    }

    @Test
    @SuppressWarnings("unchecked")
    void illegalTransitionRejected() {
        OrdOrder order = new OrdOrder();
        order.setOrderNo("ORD-2");
        order.setStatus(OrderStatus.COMPLETED);
        order.setCreateTime(new Date());
        when(orderMapper.selectOne(any(LambdaQueryWrapper.class), eq(true))).thenReturn(order);

        JeecgBootException ex = assertThrows(JeecgBootException.class, () -> service.transitionStatus("ORD-2", OrderStatus.PAID, OrderStatus.COMPLETED));
        assertEquals(409, ex.getErrCode());
        verify(orderMapper, never()).update(any(), any(LambdaUpdateWrapper.class));
    }

    @Test
    @SuppressWarnings("unchecked")
    void shipWritesStatusLog() {
        OrdOrder order = new OrdOrder();
        order.setOrderNo("ORD-3");
        order.setStatus(OrderStatus.PAID);
        when(orderMapper.selectOne(any(LambdaQueryWrapper.class), eq(true))).thenReturn(order);
        when(orderMapper.update(isNull(), any(LambdaUpdateWrapper.class))).thenReturn(1);

        service.ship("ORD-3");
        verify(statusLogMapper).insert(argThat((OrdOrderStatusLog log) ->
                OrderStatus.PAID.equals(log.getFromStatus()) && OrderStatus.SHIPPED.equals(log.getToStatus())));
    }

    @Test
    @SuppressWarnings("unchecked")
    void completeFromCreatedRejected() {
        OrdOrder order = new OrdOrder();
        order.setOrderNo("ORD-4");
        order.setStatus(OrderStatus.CREATED);
        when(orderMapper.selectOne(any(LambdaQueryWrapper.class), eq(true))).thenReturn(order);

        JeecgBootException ex = assertThrows(JeecgBootException.class, () -> service.complete("ORD-4"));
        assertEquals(409, ex.getErrCode());
        verifyNoInteractions(statusLogMapper);
    }
}
