package org.jeecg.modules.order.controller;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.apache.shiro.authz.annotation.RequiresPermissions;
import org.jeecg.common.api.vo.Result;
import org.jeecg.common.aspect.annotation.AutoLog;
import org.jeecg.common.exception.JeecgBootException;
import org.jeecg.modules.order.entity.OrdCart;
import org.jeecg.modules.order.entity.OrdProduct;
import org.jeecg.modules.order.mapper.OrdCartMapper;
import org.jeecg.modules.order.mapper.OrdProductMapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import java.util.Date;
import java.util.UUID;

@Tag(name = "实训购物车")
@RestController
@RequestMapping("/order/cart")
public class OrdCartController {
    @Autowired private OrdCartMapper cartMapper;
    @Autowired private OrdProductMapper productMapper;

    @Operation(summary = "购物车列表")
    @GetMapping("/list")
    @RequiresPermissions("order:cart:list")
    public Result<Page<OrdCart>> list(@RequestParam(defaultValue = "1") Integer pageNo,
                                      @RequestParam(defaultValue = "10") Integer pageSize) {
        return Result.OK(cartMapper.selectPage(new Page<>(pageNo, pageSize),
                new LambdaQueryWrapper<OrdCart>().eq(OrdCart::getUserId, currentUser())
                        .orderByDesc(OrdCart::getCreateTime)));
    }

    @Operation(summary = "加入购物车（同商品自动累加）")
    @PostMapping("/add")
    @RequiresPermissions("order:cart:add")
    @AutoLog(value = "购物车-加入", operateType = 2)
    public Result<String> add(@RequestParam String productId, @RequestParam(defaultValue = "1") Integer quantity) {
        OrdProduct product = productMapper.selectById(productId);
        if (product == null || !Integer.valueOf(1).equals(product.getStatus()))
            throw new JeecgBootException("商品不存在或已下架", 404);
        if (quantity == null || quantity <= 0) throw new JeecgBootException("数量必须大于0", 400);
        OrdCart exists = cartMapper.selectOne(new LambdaQueryWrapper<OrdCart>()
                .eq(OrdCart::getUserId, currentUser()).eq(OrdCart::getProductId, productId).last("LIMIT 1"));
        if (exists != null) {
            exists.setQuantity(exists.getQuantity() + quantity).setUpdateTime(new Date());
            cartMapper.updateById(exists);
        } else {
            OrdCart cart = new OrdCart();
            cart.setId(UUID.randomUUID().toString().replace("-", ""));
            cart.setUserId(currentUser()).setProductId(productId).setQuantity(quantity).setSelected(1)
                    .setCreateBy(currentUser()).setCreateTime(new Date());
            cartMapper.insert(cart);
        }
        return Result.OK("已加入购物车");
    }

    @Operation(summary = "修改数量/勾选状态")
    @PutMapping("/edit")
    @RequiresPermissions("order:cart:edit")
    @AutoLog(value = "购物车-编辑", operateType = 3)
    public Result<String> edit(@RequestBody OrdCart cart) {
        cart.setUpdateBy(currentUser()).setUpdateTime(new Date());
        cartMapper.updateById(cart);
        return Result.OK("修改成功");
    }

    @Operation(summary = "移除购物车商品")
    @DeleteMapping("/delete/{id}")
    @RequiresPermissions("order:cart:delete")
    @AutoLog(value = "购物车-删除", operateType = 4)
    public Result<String> delete(@PathVariable String id) {
        cartMapper.deletePhysicalById(id, currentUser());
        return Result.OK("已移除");
    }

    @Operation(summary = "清空购物车")
    @DeleteMapping("/clear")
    @RequiresPermissions("order:cart:delete")
    @AutoLog(value = "购物车-清空", operateType = 4)
    public Result<String> clear() {
        cartMapper.deletePhysicalByUser(currentUser());
        return Result.OK("已清空");
    }

    private String currentUser() {
        try {
            Object principal = org.apache.shiro.SecurityUtils.getSubject().getPrincipal();
            if (principal instanceof org.jeecg.common.system.vo.LoginUser u) return u.getUsername();
        } catch (Exception ignored) {}
        return "anonymous";
    }
}
