-- ==========================================================
-- 实训业务菜单与按钮权限（接入 JeecgBoot RBAC，管理员开箱可见）
-- 前端页面由学生用 JeecgBoot 代码生成器生成，或按 docs/TASK-CARDS.md 手写
-- ==========================================================
USE `orderplatform`;

INSERT IGNORE INTO `sys_permission`
(`id`, `parent_id`, `name`, `url`, `component`, `is_route`, `menu_type`, `perms`, `perms_type`, `sort_no`, `icon`, `is_leaf`, `hidden`, `description`, `create_by`, `create_time`, `del_flag`, `rule_flag`, `status`)
VALUES
('biz_product_root', NULL, '商品与营销', '/product', 'layouts/RouteView', 1, 0, NULL, '0', 10.00, 'ant-design:shopping-outlined', 0, 0, '商品主数据、图片与营销优惠券', 'admin', NOW(), 0, 0, '1'),
('biz_trade_root', NULL, '订单与交易', '/trade', 'layouts/RouteView', 1, 0, NULL, '0', 20.00, 'ant-design:shopping-cart-outlined', 0, 0, '订单、地址、购物车与售后退款', 'admin', NOW(), 0, 0, '1'),
('biz_stock_root', NULL, '库存管理', '/stock', 'layouts/RouteView', 1, 0, NULL, '0', 30.00, 'ant-design:database-outlined', 0, 0, '库存扣减、回滚流水与预警核对', 'admin', NOW(), 0, 0, '1'),
('biz_ops_root', NULL, '运维中心', '/ops', 'layouts/RouteView', 1, 0, NULL, '0', 40.00, 'ant-design:tool-outlined', 0, 0, '对账、消息运维与业务审计', 'admin', NOW(), 0, 0, '1'),

('order_product_menu', 'biz_product_root', '商品管理', '/order/OrdProductList', 'order/OrdProductList', 1, 1, 'order:product:list', '0', 1.00, 'ant-design:shopping-outlined', 1, 0, '商品列表与维护', 'admin', NOW(), 0, 0, '1'),
('order_order_menu', 'biz_trade_root', '订单管理', '/order/OrdOrderList', 'order/OrdOrderList', 1, 1, 'order:order:list', '0', 1.00, 'ant-design:file-text-outlined', 1, 0, '订单列表与下单', 'admin', NOW(), 0, 0, '1'),
('order_product_add', 'order_product_menu', '商品新增', NULL, NULL, 0, 2, 'order:product:add', '0', NULL, NULL, 1, 0, NULL, 'admin', NOW(), 0, 0, '1'),
('order_product_edit', 'order_product_menu', '商品编辑', NULL, NULL, 0, 2, 'order:product:edit', '0', NULL, NULL, 1, 0, NULL, 'admin', NOW(), 0, 0, '1'),
('order_product_delete', 'order_product_menu', '商品删除', NULL, NULL, 0, 2, 'order:product:delete', '0', NULL, NULL, 1, 0, NULL, 'admin', NOW(), 0, 0, '1'),
('order_product_detail', 'order_product_menu', '商品详情', NULL, NULL, 0, 2, 'order:product:detail', '0', NULL, NULL, 1, 0, NULL, 'admin', NOW(), 0, 0, '1'),
('order_order_create', 'order_order_menu', '创建订单', NULL, NULL, 0, 2, 'order:order:create', '0', NULL, NULL, 1, 0, NULL, 'admin', NOW(), 0, 0, '1'),
('order_order_detail', 'order_order_menu', '订单详情', NULL, NULL, 0, 2, 'order:order:detail', '0', NULL, NULL, 1, 0, NULL, 'admin', NOW(), 0, 0, '1'),
('order_order_pay', 'order_order_menu', '模拟支付', NULL, NULL, 0, 2, 'order:order:pay', '0', 3.00, NULL, 1, 0, NULL, 'admin', NOW(), 0, 0, '1'),
('order_order_cancel', 'order_order_menu', '取消订单', NULL, NULL, 0, 2, 'order:order:cancel', '0', 4.00, NULL, 1, 0, NULL, 'admin', NOW(), 0, 0, '1'),
('order_order_flash', 'order_order_menu', '抢购下单', NULL, NULL, 0, 2, 'order:order:flash', '0', 5.00, NULL, 1, 0, NULL, 'admin', NOW(), 0, 0, '1'),
('order_order_dlq_retry', 'order_order_menu', '死信重投', NULL, NULL, 0, 2, 'order:order:dlqRetry', '0', 6.00, NULL, 1, 0, NULL, 'admin', NOW(), 0, 0, '1'),('order_order_ship', 'order_order_menu', '订单发货', NULL, NULL, 0, 2, 'order:order:ship', '0', 7.00, NULL, 1, 0, NULL, 'admin', NOW(), 0, 0, '1'),
('order_order_complete', 'order_order_menu', '订单完成', NULL, NULL, 0, 2, 'order:order:complete', '0', 8.00, NULL, 1, 0, NULL, 'admin', NOW(), 0, 0, '1'),
('order_order_export', 'order_order_menu', '导出订单CSV', NULL, NULL, 0, 2, 'order:order:export', '0', 9.00, NULL, 1, 0, NULL, 'admin', NOW(), 0, 0, '1'),
('order_order_traces', 'order_order_menu', '状态轨迹', NULL, NULL, 0, 2, 'order:order:traces', '0', 10.00, NULL, 1, 0, NULL, 'admin', NOW(), 0, 0, '1'),
('order_product_uploadImage', 'order_product_menu', '上传商品图片', NULL, NULL, 0, 2, 'order:product:uploadImage', '0', 12.00, NULL, 1, 0, NULL, 'admin', NOW(), 0, 0, '1'),
('order_stock_menu', 'biz_stock_root', '库存流水', '/order/OrdStockLogList', 'order/OrdStockLogList', 1, 1, 'order:stock:list', '0', 1.00, 'ant-design:database-outlined', 1, 0, '库存扣减与回滚流水', 'admin', NOW(), 0, 0, '1'),
('order_reconcile_menu', 'biz_ops_root', '对账记录', '/order/OrdReconcileList', 'order/OrdReconcileList', 1, 1, 'order:reconcile:list', '0', 1.00, 'ant-design:reconciliation-outlined', 1, 0, '订单与库存流水金额对账', 'admin', NOW(), 0, 0, '1'),
('order_message_menu', 'biz_ops_root', '消息运维', '/order/OrdMessageList', 'order/OrdMessageList', 1, 1, 'order:message:list', '0', 2.00, 'ant-design:message-outlined', 1, 0, '本地消息表与死信重投', 'admin', NOW(), 0, 0, '1'),
('order_message_retry', 'order_message_menu', '单条消息重投', NULL, NULL, 0, 2, 'order:message:retry', '0', 12.00, NULL, 1, 0, NULL, 'admin', NOW(), 0, 0, '1'),
('order_address_menu', 'biz_trade_root', '收货地址', '/order/OrdAddressList', 'order/OrdAddressList', 1, 1, 'order:address:list', '0', 2.00, 'ant-design:environment-outlined', 1, 0, '收货地址维护', 'admin', NOW(), 0, 0, '1'),
('order_address_add', 'order_address_menu', '地址新增', NULL, NULL, 0, 2, 'order:address:add', '0', NULL, NULL, 1, 0, NULL, 'admin', NOW(), 0, 0, '1'),
('order_address_edit', 'order_address_menu', '地址编辑', NULL, NULL, 0, 2, 'order:address:edit', '0', NULL, NULL, 1, 0, NULL, 'admin', NOW(), 0, 0, '1'),
('order_address_delete', 'order_address_menu', '地址删除', NULL, NULL, 0, 2, 'order:address:delete', '0', NULL, NULL, 1, 0, NULL, 'admin', NOW(), 0, 0, '1'),
('order_cart_menu', 'biz_trade_root', '购物车', '/order/OrdCartList', 'order/OrdCartList', 1, 1, 'order:cart:list', '0', 3.00, 'ant-design:shopping-cart-outlined', 1, 0, '购物车与批量结算', 'admin', NOW(), 0, 0, '1'),
('order_cart_add', 'order_cart_menu', '加入购物车', NULL, NULL, 0, 2, 'order:cart:add', '0', NULL, NULL, 1, 0, NULL, 'admin', NOW(), 0, 0, '1'),
('order_cart_edit', 'order_cart_menu', '修改购物车数量', NULL, NULL, 0, 2, 'order:cart:edit', '0', NULL, NULL, 1, 0, NULL, 'admin', NOW(), 0, 0, '1'),
('order_cart_delete', 'order_cart_menu', '清理购物车', NULL, NULL, 0, 2, 'order:cart:delete', '0', NULL, NULL, 1, 0, NULL, 'admin', NOW(), 0, 0, '1'),
('order_coupon_menu', 'biz_product_root', '优惠券', '/order/OrdCouponList', 'order/OrdCouponList', 1, 1, 'order:coupon:list', '0', 2.00, 'ant-design:gift-outlined', 1, 0, '优惠券领取与使用', 'admin', NOW(), 0, 0, '1'),
('order_coupon_claim', 'order_coupon_menu', '领取优惠券', NULL, NULL, 0, 2, 'order:coupon:claim', '0', NULL, NULL, 1, 0, NULL, 'admin', NOW(), 0, 0, '1'),
('order_refund_menu', 'biz_trade_root', '售后退款', '/order/OrdRefundList', 'order/OrdRefundList', 1, 1, 'order:refund:list', '0', 4.00, 'ant-design:rollback-outlined', 1, 0, '退款申请与审核', 'admin', NOW(), 0, 0, '1'),
('order_refund_apply', 'order_refund_menu', '申请退款', NULL, NULL, 0, 2, 'order:refund:apply', '0', NULL, NULL, 1, 0, NULL, 'admin', NOW(), 0, 0, '1'),
('order_refund_audit', 'order_refund_menu', '审核退款', NULL, NULL, 0, 2, 'order:refund:audit', '0', NULL, NULL, 1, 0, NULL, 'admin', NOW(), 0, 0, '1'),
('order_audit_menu', 'biz_ops_root', '业务审计', '/order/OrdAuditList', 'order/OrdAuditList', 1, 1, 'order:audit:list', '0', 3.00, 'ant-design:audit-outlined', 1, 0, '业务操作审计与脱敏', 'admin', NOW(), 0, 0, '1'),
('order_order_createBatch', 'order_order_menu', '多明细批量下单', NULL, NULL, 0, 2, 'order:order:createBatch', '0', 13.00, NULL, 1, 0, NULL, 'admin', NOW(), 0, 0, '1'),
('order_refund_task_list', 'order_refund_menu', '待办审批任务', NULL, NULL, 0, 2, 'order:refund:task:list', '0', 14.00, NULL, 1, 0, NULL, 'admin', NOW(), 0, 0, '1'),
('order_refund_task_complete', 'order_refund_menu', '审批退款任务', NULL, NULL, 0, 2, 'order:refund:task:complete', '0', 15.00, NULL, 1, 0, NULL, 'admin', NOW(), 0, 0, '1');


-- 角色授权统一由 sql/init.sql 末尾「教学业务角色重排」段落维护（4 业务角色 + 系统管理员）
