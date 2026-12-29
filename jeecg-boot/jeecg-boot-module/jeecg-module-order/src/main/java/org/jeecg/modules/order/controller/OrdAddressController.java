package org.jeecg.modules.order.controller;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.apache.shiro.authz.annotation.RequiresPermissions;
import org.jeecg.common.api.vo.Result;
import org.jeecg.common.aspect.annotation.AutoLog;
import org.jeecg.modules.order.entity.OrdAddress;
import org.jeecg.modules.order.mapper.OrdAddressMapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import java.util.Date;
import java.util.UUID;

@Tag(name = "实训收货地址")
@RestController
@RequestMapping("/order/address")
public class OrdAddressController {
    @Autowired private OrdAddressMapper addressMapper;

    @Operation(summary = "地址列表")
    @GetMapping("/list")
    @RequiresPermissions("order:address:list")
    public Result<Page<OrdAddress>> list(@RequestParam(defaultValue = "1") Integer pageNo,
                                         @RequestParam(defaultValue = "10") Integer pageSize) {
        return Result.OK(addressMapper.selectPage(new Page<>(pageNo, pageSize),
                new LambdaQueryWrapper<OrdAddress>().eq(OrdAddress::getUserId, currentUser())
                        .orderByDesc(OrdAddress::getIsDefault, OrdAddress::getCreateTime)));
    }

    @Operation(summary = "新增地址")
    @PostMapping("/add")
    @RequiresPermissions("order:address:add")
    @AutoLog(value = "地址-新增", operateType = 2)
    public Result<String> add(@RequestBody OrdAddress address) {
        address.setId(UUID.randomUUID().toString().replace("-", ""));
        address.setUserId(currentUser()).setCreateBy(currentUser()).setCreateTime(new Date());
        if (Integer.valueOf(1).equals(address.getIsDefault())) {
            addressMapper.update(null, new LambdaUpdateWrapper<OrdAddress>()
                    .eq(OrdAddress::getUserId, currentUser()).set(OrdAddress::getIsDefault, 0));
        }
        addressMapper.insert(address);
        return Result.OK("添加成功");
    }

    @Operation(summary = "编辑地址")
    @PutMapping("/edit")
    @RequiresPermissions("order:address:edit")
    @AutoLog(value = "地址-编辑", operateType = 3)
    public Result<String> edit(@RequestBody OrdAddress address) {
        address.setUpdateBy(currentUser()).setUpdateTime(new Date());
        addressMapper.updateById(address);
        return Result.OK("修改成功");
    }

    @Operation(summary = "删除地址")
    @DeleteMapping("/delete/{id}")
    @RequiresPermissions("order:address:delete")
    @AutoLog(value = "地址-删除", operateType = 4)
    public Result<String> delete(@PathVariable String id) {
        addressMapper.deleteById(id);
        return Result.OK("删除成功");
    }

    private String currentUser() {
        try {
            Object principal = org.apache.shiro.SecurityUtils.getSubject().getPrincipal();
            if (principal instanceof org.jeecg.common.system.vo.LoginUser u) return u.getUsername();
        } catch (Exception ignored) {}
        return "anonymous";
    }
}
