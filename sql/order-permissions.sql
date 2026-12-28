-- ==========================================================
-- 实训业务菜单与按钮权限（接入 JeecgBoot RBAC，管理员开箱可见）
-- 前端页面由学生用 JeecgBoot 代码生成器生成，或按 docs/TASK-CARDS.md 手写
-- ==========================================================
USE `orderplatform`;

INSERT IGNORE INTO `sys_permission`
(`id`, `parent_id`, `name`, `url`, `component`, `is_route`, `menu_type`, `perms`, `perms_type`, `sort_no`, `icon`, `is_leaf`, `hidden`, `description`, `create_by`, `create_time`, `del_flag`, `rule_flag`, `status`)
VALUES
('order_root', NULL, '实训业务', '/order', NULL, 1, 0, NULL, '0', 100.00, 'ant-design:appstore-outlined', 0, 0, '订单履约与抢购实训', 'admin', NOW(), 0, 0, '1'),
('order_product_menu', 'order_root', '商品管理', '/order/OrdProductList', 'order/OrdProductList', 1, 1, 'order:product:list', '0', 1.00, 'ant-design:shopping-outlined', 1, 0, '商品列表与维护', 'admin', NOW(), 0, 0, '1'),
('order_order_menu', 'order_root', '订单管理', '/order/OrdOrderList', 'order/OrdOrderList', 1, 1, 'order:order:list', '0', 2.00, 'ant-design:file-text-outlined', 1, 0, '订单列表与下单', 'admin', NOW(), 0, 0, '1'),
('order_product_add', 'order_product_menu', '商品新增', NULL, NULL, 0, 2, 'order:product:add', '0', NULL, NULL, 1, 0, NULL, 'admin', NOW(), 0, 0, '1'),
('order_product_edit', 'order_product_menu', '商品编辑', NULL, NULL, 0, 2, 'order:product:edit', '0', NULL, NULL, 1, 0, NULL, 'admin', NOW(), 0, 0, '1'),
('order_product_delete', 'order_product_menu', '商品删除', NULL, NULL, 0, 2, 'order:product:delete', '0', NULL, NULL, 1, 0, NULL, 'admin', NOW(), 0, 0, '1'),
('order_product_detail', 'order_product_menu', '商品详情', NULL, NULL, 0, 2, 'order:product:detail', '0', NULL, NULL, 1, 0, NULL, 'admin', NOW(), 0, 0, '1'),
('order_order_create', 'order_order_menu', '创建订单', NULL, NULL, 0, 2, 'order:order:create', '0', NULL, NULL, 1, 0, NULL, 'admin', NOW(), 0, 0, '1'),
('order_order_detail', 'order_order_menu', '订单详情', NULL, NULL, 0, 2, 'order:order:detail', '0', NULL, NULL, 1, 0, NULL, 'admin', NOW(), 0, 0, '1'),
('order_order_pay', 'order_order_menu', '模拟支付', NULL, NULL, 0, 2, 'order:order:pay', '0', 3.00, NULL, 1, 0, NULL, 'admin', NOW(), 0, 0, '1'),
('order_order_cancel', 'order_order_menu', '取消订单', NULL, NULL, 0, 2, 'order:order:cancel', '0', 4.00, NULL, 1, 0, NULL, 'admin', NOW(), 0, 0, '1'),
('order_order_flash', 'order_order_menu', '抢购下单', NULL, NULL, 0, 2, 'order:order:flash', '0', 5.00, NULL, 1, 0, NULL, 'admin', NOW(), 0, 0, '1'),
('order_order_dlq_retry', 'order_order_menu', '死信重投', NULL, NULL, 0, 2, 'order:order:dlqRetry', '0', 6.00, NULL, 1, 0, NULL, 'admin', NOW(), 0, 0, '1');

-- 授权给 JeecgBoot 管理员角色（admin 账号默认拥有全部权限，此处便于其他角色分配）
INSERT IGNORE INTO `sys_role_permission` (`id`, `role_id`, `permission_id`, `operate_date`)
SELECT CONCAT('srp_order_', p.id), 'f6817f48af4fb3af11b9e8bf182f618b', p.id, NOW()
FROM `sys_permission` p
WHERE p.id LIKE 'order_%';
