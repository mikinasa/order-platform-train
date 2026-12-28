package org.jeecg.modules.order.controller;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import org.apache.shiro.authz.annotation.RequiresPermissions;
import org.jeecg.common.api.vo.Result;
import org.jeecg.common.aspect.annotation.AutoLog;
import org.jeecg.common.system.base.controller.JeecgController;
import org.jeecg.modules.order.entity.OrdProduct;
import org.jeecg.modules.order.service.IOrdProductService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

@Tag(name = "实训商品管理")
@RestController
@RequestMapping("/order/product")
public class OrdProductController extends JeecgController<OrdProduct, IOrdProductService> {

    @Autowired
    private IOrdProductService ordProductService;

    @Operation(summary = "商品分页列表")
    @GetMapping("/list")
    @RequiresPermissions("order:product:list")
    public Result<Page<OrdProduct>> list(OrdProduct product,
                                         @RequestParam(name = "pageNo", defaultValue = "1") Integer pageNo,
                                         @RequestParam(name = "pageSize", defaultValue = "10") Integer pageSize,
                                         HttpServletRequest req) {
        LambdaQueryWrapper<OrdProduct> qw = new LambdaQueryWrapper<OrdProduct>()
                .like(product.getName() != null && !product.getName().isBlank(), OrdProduct::getName, product.getName())
                .eq(product.getStatus() != null, OrdProduct::getStatus, product.getStatus())
                .orderByDesc(OrdProduct::getCreateTime);
        return Result.OK(ordProductService.page(new Page<>(pageNo, pageSize), qw));
    }

    @Operation(summary = "商品详情（Redis 缓存）")
    @GetMapping("/queryById/{id}")
    @RequiresPermissions("order:product:detail")
    public Result<OrdProduct> queryById(@PathVariable String id) {
        return Result.OK(ordProductService.getDetailCached(id));
    }

    @Operation(summary = "商品详情缓存命中率统计")
    @GetMapping("/cache/stats")
    @RequiresPermissions("order:product:cacheStats")
    public Result<?> cacheStats() {
        return Result.OK(ordProductService.getCacheStats());
    }

    @Operation(summary = "新增商品")
    @PostMapping("/add")
    @RequiresPermissions("order:product:add")
    @AutoLog(value = "商品-新增", operateType = 2)
    public Result<String> add(@RequestBody OrdProduct product) {
        product.setStatus(1);
        product.setVersion(0);
        ordProductService.save(product);
        return Result.OK("添加成功");
    }

    @Operation(summary = "编辑商品")
    @PutMapping("/edit")
    @RequiresPermissions("order:product:edit")
    @AutoLog(value = "商品-编辑", operateType = 3)
    public Result<String> edit(@RequestBody OrdProduct product) {
        ordProductService.updateById(product);
        ordProductService.evictCache(product.getId());
        return Result.OK("修改成功");
    }

    @Operation(summary = "删除商品")
    @DeleteMapping("/delete/{id}")
    @RequiresPermissions("order:product:delete")
    @AutoLog(value = "商品-删除", operateType = 4)
    public Result<String> delete(@PathVariable String id) {
        ordProductService.removeById(id);
        ordProductService.evictCache(id);
        return Result.OK("删除成功");
    }
}
