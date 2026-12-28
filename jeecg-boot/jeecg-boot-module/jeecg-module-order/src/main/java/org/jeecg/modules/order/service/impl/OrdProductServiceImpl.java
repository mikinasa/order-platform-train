package org.jeecg.modules.order.service.impl;

import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import lombok.RequiredArgsConstructor;
import org.jeecg.common.exception.JeecgBootException;
import org.jeecg.modules.order.entity.OrdProduct;
import org.jeecg.modules.order.mapper.OrdProductMapper;
import org.jeecg.modules.order.service.IOrdProductService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class OrdProductServiceImpl extends ServiceImpl<OrdProductMapper, OrdProduct> implements IOrdProductService {

    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean deductStock(String productId, Integer quantity) {
        LambdaUpdateWrapper<OrdProduct> wrapper = new LambdaUpdateWrapper<OrdProduct>()
                .eq(OrdProduct::getId, productId)
                .eq(OrdProduct::getStatus, 1)
                .ge(OrdProduct::getStock, quantity)
                .setSql("stock = stock - " + quantity)
                .setSql("version = version + 1");
        if (baseMapper.update(null, wrapper) <= 0) {
            throw new JeecgBootException("库存不足，下单失败", 409);
        }
        return true;
    }

    // TODO Day2: 接入 Redis 缓存（TTL 抖动、空值防穿透、互斥锁防击穿）与 Lua 原子预扣库存
    // TODO Day4: 扣减/回滚库存时写 ord_stock_log，并在写操作后清理缓存
}
