package org.jeecg.modules.order.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import lombok.RequiredArgsConstructor;
import org.jeecg.common.exception.JeecgBootException;
import org.jeecg.modules.order.entity.OrdCoupon;
import org.jeecg.modules.order.entity.OrdCouponUser;
import org.jeecg.modules.order.entity.OrdOrder;
import org.jeecg.modules.order.mapper.OrdCouponMapper;
import org.jeecg.modules.order.mapper.OrdCouponUserMapper;
import org.jeecg.modules.order.mapper.OrdOrderMapper;
import org.jeecg.modules.order.support.OrderAuditService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Date;
import java.util.UUID;

/** 优惠券领取、金额计算、事务内核销与回退 */
@Service
@RequiredArgsConstructor
public class OrdCouponService {

    private final OrdCouponMapper couponMapper;
    private final OrdCouponUserMapper couponUserMapper;
    private final OrdOrderMapper orderMapper;
    private final OrderAuditService auditService;

    public OrdCoupon couponById(String couponId) {
        return couponMapper.selectById(couponId);
    }

    /** 同时兼容优惠券模板ID(ord_coupon.id)与用户券记录ID(ord_coupon_user.id) */
    public String resolveTemplateId(String userId, String couponRef) {
        if (couponRef == null || couponRef.isBlank()) return null;
        if (couponMapper.selectById(couponRef) != null) return couponRef;
        OrdCouponUser cu = couponUserMapper.selectOne(new LambdaQueryWrapper<OrdCouponUser>()
                .eq(OrdCouponUser::getId, couponRef).eq(OrdCouponUser::getUserId, userId).last("LIMIT 1"));
        return cu == null ? couponRef : cu.getCouponId();
    }

    public static BigDecimal calcDiscount(OrdCoupon coupon, BigDecimal goodsAmount) {
        if (coupon == null || goodsAmount == null) return BigDecimal.ZERO.setScale(2);
        if (goodsAmount.compareTo(coupon.getMinAmount()) < 0) return BigDecimal.ZERO.setScale(2);
        BigDecimal discount;
        if ("FIXED".equals(coupon.getType())) {
            discount = coupon.getDiscountAmount() == null ? BigDecimal.ZERO : coupon.getDiscountAmount();
        } else if ("PERCENT".equals(coupon.getType())) {
            BigDecimal rate = coupon.getDiscountRate() == null ? BigDecimal.ONE : coupon.getDiscountRate();
            discount = goodsAmount.multiply(BigDecimal.ONE.subtract(rate)).setScale(2, RoundingMode.HALF_UP);
            if (coupon.getMaxDiscount() != null && discount.compareTo(coupon.getMaxDiscount()) > 0) {
                discount = coupon.getMaxDiscount();
            }
        } else {
            discount = BigDecimal.ZERO;
        }
        if (discount.compareTo(goodsAmount) > 0) discount = goodsAmount;
        return discount.setScale(2, RoundingMode.HALF_UP);
    }

    @Transactional(rollbackFor = Exception.class)
    public void claim(String userId, String couponId) {
        OrdCoupon coupon = couponMapper.selectById(couponId);
        if (coupon == null || !Integer.valueOf(1).equals(coupon.getStatus()))
            throw new JeecgBootException("优惠券不存在或已停用", 404);
        Date now = new Date();
        if (coupon.getStartTime() != null && now.before(coupon.getStartTime()))
            throw new JeecgBootException("优惠券尚未生效", 400);
        if (coupon.getEndTime() != null && now.after(coupon.getEndTime()))
            throw new JeecgBootException("优惠券已过期", 400);
        if (coupon.getUsedCount() >= coupon.getTotalCount())
            throw new JeecgBootException("优惠券已领完", 409);
        Long exists = couponUserMapper.selectCount(new LambdaQueryWrapper<OrdCouponUser>()
                .eq(OrdCouponUser::getCouponId, couponId).eq(OrdCouponUser::getUserId, userId));
        if (exists > 0) throw new JeecgBootException("已领取该优惠券", 409);
        OrdCouponUser cu = new OrdCouponUser();
        cu.setId(UUID.randomUUID().toString().replace("-", ""));
        cu.setCouponId(couponId).setUserId(userId).setStatus("UNUSED")
                .setCreateBy(userId).setCreateTime(now);
        couponUserMapper.insert(cu);
        couponMapper.update(null, new LambdaUpdateWrapper<OrdCoupon>()
                .eq(OrdCoupon::getId, couponId).setSql("used_count = used_count + 1"));
        auditService.record("COUPON_CLAIM", coupon.getCouponCode(), userId, "couponId=" + couponId);
    }

    /** 下单事务内核销优惠券，返回优惠金额 */
    public BigDecimal apply(String userId, String couponId, BigDecimal goodsAmount, String orderNo) {
        if (couponId == null || couponId.isBlank()) return BigDecimal.ZERO.setScale(2);
        OrdCoupon coupon = couponMapper.selectById(couponId);
        if (coupon == null || !Integer.valueOf(1).equals(coupon.getStatus()))
            throw new JeecgBootException("优惠券不可用", 400);
        Date now = new Date();
        if ((coupon.getStartTime() != null && now.before(coupon.getStartTime()))
                || (coupon.getEndTime() != null && now.after(coupon.getEndTime())))
            throw new JeecgBootException("优惠券不在有效期内", 400);
        OrdCouponUser cu = couponUserMapper.selectOne(new LambdaQueryWrapper<OrdCouponUser>()
                .eq(OrdCouponUser::getCouponId, couponId).eq(OrdCouponUser::getUserId, userId)
                .eq(OrdCouponUser::getStatus, "UNUSED").last("LIMIT 1"));
        if (cu == null) throw new JeecgBootException("用户无可用优惠券", 400);
        BigDecimal discount = calcDiscount(coupon, goodsAmount);
        if (discount.compareTo(BigDecimal.ZERO) <= 0)
            throw new JeecgBootException("订单金额未达到优惠券使用门槛", 400);
        int updated = couponUserMapper.update(null, new LambdaUpdateWrapper<OrdCouponUser>()
                .eq(OrdCouponUser::getId, cu.getId()).eq(OrdCouponUser::getStatus, "UNUSED")
                .set(OrdCouponUser::getStatus, "USED")
                .set(OrdCouponUser::getUseOrderNo, orderNo)
                .set(OrdCouponUser::getUseTime, now));
        if (updated <= 0) throw new JeecgBootException("优惠券已被使用", 409);
        auditService.record("COUPON_APPLY", orderNo, userId,
                "coupon=" + coupon.getCouponCode() + ", discount=" + discount);
        return discount;
    }

    /** 订单取消/超时/退款时恢复优惠券，保证一致性 */
    @Transactional(rollbackFor = Exception.class)
    public void releaseByOrderNo(String orderNo) {
        OrdOrder order = orderMapper.selectOne(new LambdaQueryWrapper<OrdOrder>()
                .eq(OrdOrder::getOrderNo, orderNo).last("LIMIT 1"));
        if (order == null || order.getCouponId() == null) return;
        int updated = couponUserMapper.update(null, new LambdaUpdateWrapper<OrdCouponUser>()
                .eq(OrdCouponUser::getUseOrderNo, orderNo).eq(OrdCouponUser::getStatus, "USED")
                .set(OrdCouponUser::getStatus, "UNUSED")
                .set(OrdCouponUser::getUseOrderNo, null)
                .set(OrdCouponUser::getUseTime, null));
        if (updated > 0) {
            couponMapper.update(null, new LambdaUpdateWrapper<OrdCoupon>()
                    .eq(OrdCoupon::getId, order.getCouponId())
                    .apply("used_count > 0").setSql("used_count = used_count - 1"));
            auditService.record("COUPON_RELEASE", orderNo, "system",
                    "couponId=" + order.getCouponId());
        }
    }

    /** 运营发布优惠券模板 */
    @Transactional(rollbackFor = Exception.class)
    public OrdCoupon publish(OrdCoupon req, String operator) {
        if (req == null || req.getCouponCode() == null || req.getCouponCode().isBlank())
            throw new JeecgBootException("券编码不能为空", 400);
        if (req.getName() == null || req.getName().isBlank())
            throw new JeecgBootException("券名称不能为空", 400);
        if (!"FIXED".equals(req.getType()) && !"PERCENT".equals(req.getType()))
            throw new JeecgBootException("券类型仅支持 FIXED/PERCENT", 400);
        Long exists = couponMapper.selectCount(new LambdaQueryWrapper<OrdCoupon>()
                .eq(OrdCoupon::getCouponCode, req.getCouponCode()));
        if (exists > 0) throw new JeecgBootException("券编码已存在", 409);
        if (req.getTotalCount() == null || req.getTotalCount() < 1)
            throw new JeecgBootException("发放总量必须大于 0", 400);
        if (req.getMinAmount() == null) req.setMinAmount(BigDecimal.ZERO);
        if ("FIXED".equals(req.getType())) {
            if (req.getDiscountAmount() == null || req.getDiscountAmount().compareTo(BigDecimal.ZERO) <= 0)
                throw new JeecgBootException("固定优惠金额必须大于 0", 400);
        } else {
            if (req.getDiscountRate() == null || req.getDiscountRate().compareTo(BigDecimal.ZERO) <= 0
                    || req.getDiscountRate().compareTo(BigDecimal.ONE) > 0)
                throw new JeecgBootException("折扣率须在 (0,1] 之间", 400);
        }
        if (req.getStartTime() != null && req.getEndTime() != null && req.getStartTime().after(req.getEndTime()))
            throw new JeecgBootException("生效时间不能晚于失效时间", 400);
        req.setId(UUID.randomUUID().toString().replace("-", ""));
        req.setUsedCount(0);
        req.setStatus(req.getStatus() == null ? 1 : req.getStatus());
        req.setCreateBy(operator);
        req.setCreateTime(new Date());
        couponMapper.insert(req);
        auditService.record("COUPON_PUBLISH", req.getCouponCode(), operator,
                "type=" + req.getType() + ", total=" + req.getTotalCount());
        return req;
    }

    /** 运营启用/停用优惠券 */
    @Transactional(rollbackFor = Exception.class)
    public void changeStatus(String couponId, int status, String operator) {
        if (status != 0 && status != 1) throw new JeecgBootException("状态仅支持 0/1", 400);
        OrdCoupon coupon = couponMapper.selectById(couponId);
        if (coupon == null) throw new JeecgBootException("优惠券不存在", 404);
        couponMapper.update(null, new LambdaUpdateWrapper<OrdCoupon>()
                .eq(OrdCoupon::getId, couponId).set(OrdCoupon::getStatus, status));
        auditService.record("COUPON_STATUS", coupon.getCouponCode(), operator, "status=" + status);
    }}
