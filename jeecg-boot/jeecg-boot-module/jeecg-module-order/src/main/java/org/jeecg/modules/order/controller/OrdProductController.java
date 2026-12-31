package org.jeecg.modules.order.controller;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import org.apache.shiro.authz.annotation.RequiresPermissions;
import org.jeecg.common.api.vo.Result;
import org.jeecg.common.exception.JeecgBootException;
import org.jeecg.common.aspect.annotation.AutoLog;
import org.jeecg.common.system.base.controller.JeecgController;
import org.jeecg.modules.order.entity.OrdProduct;
import org.jeecg.modules.order.minio.MinioService;
import org.jeecg.modules.order.service.IOrdProductService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

@Tag(name = "实训商品管理")
@RestController
@RequestMapping("/order/product")
public class OrdProductController extends JeecgController<OrdProduct, IOrdProductService> {

    @Autowired
    private IOrdProductService ordProductService;

    @Autowired
    private MinioService minioService;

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
    public Result<OrdProduct> add(@RequestBody OrdProduct product) {
        product.setStatus(1);
        product.setVersion(0);
        if (product.getId() == null || product.getId().isBlank()) {
            product.setId(java.util.UUID.randomUUID().toString().replace("-", ""));
        }
        ordProductService.save(product);
        return Result.OK(product);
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

    @Operation(summary = "上传商品图片到 MinIO")
    @PostMapping("/uploadImage")
    @RequiresPermissions("order:product:uploadImage")
    @AutoLog(value = "商品-上传图片", operateType = 3)
    public Result<String> uploadImage(@RequestParam("productId") String productId,
                                      @RequestParam("file") MultipartFile file) {
        OrdProduct product = ordProductService.getById(productId);
        if (product == null) {
            throw new JeecgBootException("商品不存在", 404);
        }
        String oldUrl = product.getImageUrl();
        String url = minioService.uploadProductImage(productId, file);
        OrdProduct update = new OrdProduct();
        update.setId(productId);
        update.setImageUrl(url);
        ordProductService.updateById(update);
        ordProductService.evictCache(productId);
        if (oldUrl != null && !oldUrl.isBlank()) {
            minioService.removeByUrl(oldUrl);
        }
        return Result.OK(url);
    }

    @Operation(summary = "删除商品")
    @DeleteMapping("/delete/{id}")
    @RequiresPermissions("order:product:delete")
    @AutoLog(value = "商品-删除", operateType = 4)
    public Result<String> delete(@PathVariable String id) {
        OrdProduct product = ordProductService.getById(id);
        if (product != null) {
            minioService.removeByUrl(product.getImageUrl());
        }
        ordProductService.removeById(id);
        ordProductService.evictCache(id);
        return Result.OK("删除成功");
    }
}
