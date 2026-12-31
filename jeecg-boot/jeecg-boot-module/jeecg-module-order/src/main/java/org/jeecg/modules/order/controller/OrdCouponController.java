package org.jeecg.modules.order.controller;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.apache.shiro.authz.annotation.RequiresPermissions;
import org.jeecg.common.api.vo.Result;
import org.jeecg.common.aspect.annotation.AutoLog;
import org.jeecg.modules.order.entity.OrdCoupon;
import org.jeecg.modules.order.mapper.OrdCouponMapper;
import org.jeecg.modules.order.service.OrdCouponService;
import org.jeecg.modules.order.support.RateLimit;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@Tag(name = "实训优惠券")
@RestController
@RequestMapping("/order/coupon")
public class OrdCouponController {
    @Autowired private OrdCouponMapper couponMapper;
    @Autowired private OrdCouponService couponService;
    @Autowired private JdbcTemplate jdbcTemplate;

    @Operation(summary = "可领取优惠券列表")
    @GetMapping("/list")
    @RequiresPermissions("order:coupon:list")
    public Result<List<OrdCoupon>> list() {
        return Result.OK(couponMapper.selectList(new LambdaQueryWrapper<OrdCoupon>()
                .orderByAsc(OrdCoupon::getStatus).orderByAsc(OrdCoupon::getMinAmount)));
    }

    @Operation(summary = "我的优惠券")
    @GetMapping("/my")
    @RequiresPermissions("order:coupon:list")
    public Result<List<Map<String, Object>>> my(@RequestParam(required = false) String status) {
        String sql = "SELECT cu.id, cu.coupon_id, cu.status, cu.use_order_no, cu.use_time, " +
                "c.coupon_code, c.name, c.type, c.discount_amount, c.discount_rate, c.min_amount, c.max_discount, c.end_time " +
                "FROM ord_coupon_user cu JOIN ord_coupon c ON c.id = cu.coupon_id " +
                "WHERE cu.user_id = ? AND cu.del_flag = '0'";
        if (status != null && !status.isBlank()) sql += " AND cu.status = ?";
        sql += " ORDER BY cu.create_time DESC";
        return status == null || status.isBlank()
                ? Result.OK(jdbcTemplate.queryForList(sql, currentUser()))
                : Result.OK(jdbcTemplate.queryForList(sql, currentUser(), status));
    }

    @Operation(summary = "领取优惠券")
    @PostMapping("/claim/{couponId}")
    @RequiresPermissions("order:coupon:claim")
    @RateLimit(key = "coupon_claim", limit = 20, window = 60)
    @AutoLog(value = "优惠券-领取", operateType = 2)
    public Result<String> claim(@PathVariable String couponId) {
        couponService.claim(currentUser(), couponId);
        return Result.OK("领取成功");
    }

    @Operation(summary = "发布优惠券（运营）")
    @PostMapping("/add")
    @RequiresPermissions("order:coupon:add")
    @AutoLog(value = "优惠券-发布", operateType = 1)
    public Result<OrdCoupon> add(@RequestBody OrdCoupon req) {
        return Result.OK(couponService.publish(req, currentUser()));
    }

    @Operation(summary = "优惠券上下架（运营）")
    @PutMapping("/status/{couponId}")
    @RequiresPermissions("order:coupon:edit")
    @AutoLog(value = "优惠券-上下架", operateType = 3)
    public Result<String> changeStatus(@PathVariable String couponId,
                                       @RequestParam(required = false) Integer status,
                                       @RequestBody(required = false) Map<String, Object> body) {
        Integer target = status;
        if (target == null && body != null && body.get("status") != null) {
            target = Integer.valueOf(String.valueOf(body.get("status")));
        }
        couponService.changeStatus(couponId, target == null ? -1 : target, currentUser());
        return Result.OK("状态已更新");
    }
    private String currentUser() {
        try {
            Object principal = org.apache.shiro.SecurityUtils.getSubject().getPrincipal();
            if (principal instanceof org.jeecg.common.system.vo.LoginUser u) return u.getUsername();
        } catch (Exception ignored) {}
        return "anonymous";
    }
}
