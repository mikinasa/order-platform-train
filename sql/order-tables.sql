-- ==========================================================
-- 实训业务表（ord_ 前缀，与 JeecgBoot 系统表同库 orderplatform）
-- 沿用 JeecgBoot 规范：String 主键、create_by/create_time/update_by/update_time、del_flag
-- ==========================================================
USE `orderplatform`;

CREATE TABLE IF NOT EXISTS `ord_product` (
  `id` varchar(36) NOT NULL,
  `sku_code` varchar(64) NOT NULL COMMENT 'SKU编码',
  `name` varchar(128) NOT NULL COMMENT '商品名称',
  `category` varchar(64) DEFAULT NULL COMMENT '类目',
  `price` decimal(10,2) NOT NULL COMMENT '单价',
  `stock` int NOT NULL DEFAULT '0' COMMENT '可售库存',
  `warning_stock` int NOT NULL DEFAULT '10' COMMENT '低库存预警阈值',
  `image_url` varchar(512) DEFAULT NULL COMMENT '商品图片URL（MinIO）',
  `status` tinyint NOT NULL DEFAULT '1' COMMENT '1上架 0下架',
  `version` int NOT NULL DEFAULT '0' COMMENT '乐观锁版本号',
  `create_by` varchar(32) DEFAULT NULL,
  `create_time` datetime DEFAULT NULL,
  `update_by` varchar(32) DEFAULT NULL,
  `update_time` datetime DEFAULT NULL,
  `del_flag` char(1) DEFAULT '0',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_sku_code` (`sku_code`),
  KEY `idx_status` (`status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='实训商品SKU';

CREATE TABLE IF NOT EXISTS `ord_order` (
  `id` varchar(36) NOT NULL,
  `order_no` varchar(64) NOT NULL COMMENT '订单号',
  `user_id` varchar(36) NOT NULL COMMENT '用户ID',
  `total_amount` decimal(10,2) NOT NULL COMMENT '订单金额',
  `receiver` varchar(64) DEFAULT NULL COMMENT '收货人快照',
  `phone` varchar(32) DEFAULT NULL COMMENT '收货手机号快照',
  `address` varchar(255) DEFAULT NULL COMMENT '收货地址快照',
  `goods_amount` decimal(10,2) DEFAULT NULL COMMENT '商品金额合计',
  `discount_amount` decimal(10,2) NOT NULL DEFAULT '0.00' COMMENT '优惠金额',
  `coupon_id` varchar(36) DEFAULT NULL COMMENT '使用优惠券ID',
  `coupon_code` varchar(64) DEFAULT NULL COMMENT '优惠券编码快照',
  `request_id` varchar(64) DEFAULT NULL COMMENT '下单幂等请求号',
  `status` varchar(32) NOT NULL COMMENT 'CREATED/PAID/SHIPPED/COMPLETED/CANCELLED/TIMEOUT',
  `pay_time` datetime DEFAULT NULL,
  `create_by` varchar(32) DEFAULT NULL,
  `create_time` datetime DEFAULT NULL,
  `update_by` varchar(32) DEFAULT NULL,
  `update_time` datetime DEFAULT NULL,
  `del_flag` char(1) DEFAULT '0',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_order_no` (`order_no`),
  UNIQUE KEY `uk_request_id` (`request_id`),
  KEY `idx_create_status` (`create_time`, `status`),
  KEY `idx_user_status` (`user_id`, `status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='实训订单主表';

CREATE TABLE IF NOT EXISTS `ord_order_item` (
  `id` varchar(36) NOT NULL,
  `order_no` varchar(64) NOT NULL,
  `product_id` varchar(36) NOT NULL,
  `product_name` varchar(128) NOT NULL,
  `price` decimal(10,2) NOT NULL,
  `quantity` int NOT NULL,
  `create_by` varchar(32) DEFAULT NULL,
  `create_time` datetime DEFAULT NULL,
  `update_by` varchar(32) DEFAULT NULL,
  `update_time` datetime DEFAULT NULL,
  PRIMARY KEY (`id`),
  KEY `idx_order_no` (`order_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='实训订单明细';

CREATE TABLE IF NOT EXISTS `ord_stock_log` (
  `id` varchar(36) NOT NULL,
  `product_id` varchar(36) NOT NULL,
  `change_amount` int NOT NULL COMMENT '变动数量（正入库负出库）',
  `before_stock` int NOT NULL,
  `after_stock` int NOT NULL,
  `biz_type` varchar(32) NOT NULL COMMENT 'ORDER_DEDUCT/ORDER_ROLLBACK/ORDER_TIMEOUT',
  `biz_no` varchar(64) DEFAULT NULL,
  `create_by` varchar(32) DEFAULT NULL,
  `create_time` datetime DEFAULT NULL,
  `update_by` varchar(32) DEFAULT NULL,
  `update_time` datetime DEFAULT NULL,
  PRIMARY KEY (`id`),
  KEY `idx_product_id` (`product_id`),
  KEY `idx_biz_no` (`biz_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='实训库存流水';

CREATE TABLE IF NOT EXISTS `ord_reconcile_record` (
  `id` varchar(36) NOT NULL,
  `biz_date` date NOT NULL COMMENT '对账日期',
  `order_count` int NOT NULL DEFAULT '0',
  `total_amount` decimal(12,2) NOT NULL DEFAULT '0.00' COMMENT '订单金额合计',
  `order_amount` decimal(12,2) NOT NULL DEFAULT '0.00' COMMENT '有效订单明细金额合计',
  `stock_amount` decimal(12,2) NOT NULL DEFAULT '0.00' COMMENT '有效扣减库存流水金额合计',
  `diff_amount` decimal(12,2) NOT NULL DEFAULT '0.00' COMMENT '差额（订单金额-库存流水金额）',
  `status` varchar(32) NOT NULL DEFAULT 'SUCCESS' COMMENT 'SUCCESS/DIFF',
  `create_by` varchar(32) DEFAULT NULL,
  `create_time` datetime DEFAULT NULL,
  `update_by` varchar(32) DEFAULT NULL,
  `update_time` datetime DEFAULT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_biz_date` (`biz_date`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='实训日终对账记录（保证任务幂等）';

CREATE TABLE IF NOT EXISTS `ord_message_log` (
  `id` varchar(36) NOT NULL,
  `message_id` varchar(64) NOT NULL COMMENT '消息唯一ID（消费端幂等键）',
  `topic` varchar(64) DEFAULT NULL,
  `status` varchar(32) DEFAULT NULL,
  `payload` text COMMENT '本地消息体JSON，供补偿重投',
  `retry_count` int DEFAULT '0' COMMENT '重投次数',
  `create_by` varchar(32) DEFAULT NULL,
  `create_time` datetime DEFAULT NULL,
  `update_by` varchar(32) DEFAULT NULL,
  `update_time` datetime DEFAULT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_message_id` (`message_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='实训消息幂等记录';

CREATE TABLE IF NOT EXISTS `ord_order_status_log` (
  `id` varchar(36) NOT NULL,
  `order_no` varchar(64) NOT NULL,
  `from_status` varchar(32) DEFAULT NULL,
  `to_status` varchar(32) NOT NULL,
  `operator` varchar(64) DEFAULT NULL,
  `reason` varchar(255) DEFAULT NULL,
  `trace_id` varchar(64) DEFAULT NULL,
  `create_by` varchar(32) DEFAULT NULL,
  `create_time` datetime DEFAULT NULL,
  `update_by` varchar(32) DEFAULT NULL,
  `update_time` datetime DEFAULT NULL,
  PRIMARY KEY (`id`),
  KEY `idx_order_no` (`order_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='实训订单状态流转轨迹';


CREATE TABLE IF NOT EXISTS `ord_address` (
  `id` varchar(36) NOT NULL,
  `user_id` varchar(36) NOT NULL COMMENT '用户ID',
  `receiver` varchar(64) NOT NULL COMMENT '收货人',
  `phone` varchar(32) NOT NULL COMMENT '手机号',
  `province` varchar(64) DEFAULT NULL,
  `city` varchar(64) DEFAULT NULL,
  `district` varchar(64) DEFAULT NULL,
  `detail` varchar(255) NOT NULL COMMENT '详细地址',
  `is_default` tinyint NOT NULL DEFAULT '0',
  `create_by` varchar(32) DEFAULT NULL,
  `create_time` datetime DEFAULT NULL,
  `update_by` varchar(32) DEFAULT NULL,
  `update_time` datetime DEFAULT NULL,
  `del_flag` char(1) DEFAULT '0',
  PRIMARY KEY (`id`),
  KEY `idx_user_id` (`user_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='实训收货地址';

CREATE TABLE IF NOT EXISTS `ord_cart` (
  `id` varchar(36) NOT NULL,
  `user_id` varchar(36) NOT NULL COMMENT '用户ID',
  `product_id` varchar(36) NOT NULL COMMENT '商品ID',
  `quantity` int NOT NULL DEFAULT '1',
  `selected` tinyint NOT NULL DEFAULT '1',
  `create_by` varchar(32) DEFAULT NULL,
  `create_time` datetime DEFAULT NULL,
  `update_by` varchar(32) DEFAULT NULL,
  `update_time` datetime DEFAULT NULL,
  `del_flag` char(1) DEFAULT '0',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_user_product` (`user_id`, `product_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='实训购物车';

CREATE TABLE IF NOT EXISTS `ord_coupon` (
  `id` varchar(36) NOT NULL,
  `coupon_code` varchar(64) NOT NULL COMMENT '券编码',
  `name` varchar(128) NOT NULL COMMENT '券名称',
  `type` varchar(16) NOT NULL COMMENT 'FIXED固定额/PERCENT折扣率',
  `discount_amount` decimal(10,2) DEFAULT NULL COMMENT '固定优惠金额',
  `discount_rate` decimal(5,3) DEFAULT NULL COMMENT '折扣率如0.90',
  `min_amount` decimal(10,2) NOT NULL DEFAULT '0.00' COMMENT '使用门槛',
  `max_discount` decimal(10,2) DEFAULT NULL COMMENT '折扣封顶金额',
  `total_count` int NOT NULL DEFAULT '0',
  `used_count` int NOT NULL DEFAULT '0',
  `start_time` datetime DEFAULT NULL,
  `end_time` datetime DEFAULT NULL,
  `status` tinyint NOT NULL DEFAULT '1',
  `create_by` varchar(32) DEFAULT NULL,
  `create_time` datetime DEFAULT NULL,
  `update_by` varchar(32) DEFAULT NULL,
  `update_time` datetime DEFAULT NULL,
  `del_flag` char(1) DEFAULT '0',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_coupon_code` (`coupon_code`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='实训优惠券模板';

CREATE TABLE IF NOT EXISTS `ord_coupon_user` (
  `id` varchar(36) NOT NULL,
  `coupon_id` varchar(36) NOT NULL,
  `user_id` varchar(36) NOT NULL,
  `status` varchar(16) NOT NULL DEFAULT 'UNUSED' COMMENT 'UNUSED/USED',
  `use_order_no` varchar(64) DEFAULT NULL,
  `use_time` datetime DEFAULT NULL,
  `create_by` varchar(32) DEFAULT NULL,
  `create_time` datetime DEFAULT NULL,
  `update_by` varchar(32) DEFAULT NULL,
  `update_time` datetime DEFAULT NULL,
  `del_flag` char(1) DEFAULT '0',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_coupon_user` (`coupon_id`, `user_id`),
  KEY `idx_user_status` (`user_id`, `status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='实训用户优惠券';

CREATE TABLE IF NOT EXISTS `ord_refund` (
  `id` varchar(36) NOT NULL,
  `refund_no` varchar(64) NOT NULL COMMENT '退款单号',
  `order_no` varchar(64) NOT NULL,
  `product_id` varchar(36) DEFAULT NULL,
  `quantity` int NOT NULL DEFAULT '0',
  `amount` decimal(10,2) NOT NULL COMMENT '退款金额',
  `reason` varchar(255) DEFAULT NULL,
  `status` varchar(16) NOT NULL DEFAULT 'APPLYING' COMMENT 'APPLYING/APPROVED/REJECTED',
  `audit_by` varchar(64) DEFAULT NULL,
  `audit_time` datetime DEFAULT NULL,
  `process_instance_id` varchar(64) DEFAULT NULL COMMENT 'Flowable流程实例ID',
  `create_by` varchar(32) DEFAULT NULL,
  `create_time` datetime DEFAULT NULL,
  `update_by` varchar(32) DEFAULT NULL,
  `update_time` datetime DEFAULT NULL,
  `del_flag` char(1) DEFAULT '0',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_refund_no` (`refund_no`),
  KEY `idx_order_no` (`order_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='实训售后退款单';

CREATE TABLE IF NOT EXISTS `ord_audit_log` (
  `id` varchar(36) NOT NULL,
  `biz_type` varchar(64) NOT NULL COMMENT '业务动作',
  `biz_no` varchar(64) DEFAULT NULL COMMENT '业务单号',
  `operator` varchar(64) DEFAULT NULL,
  `detail` varchar(512) DEFAULT NULL COMMENT '脱敏后的业务详情',
  `trace_id` varchar(64) DEFAULT NULL,
  `create_by` varchar(32) DEFAULT NULL,
  `create_time` datetime DEFAULT NULL,
  `update_by` varchar(32) DEFAULT NULL,
  `update_time` datetime DEFAULT NULL,
  PRIMARY KEY (`id`),
  KEY `idx_biz_no` (`biz_no`),
  KEY `idx_create_time` (`create_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='实训业务审计日志';

-- 初始商品数据
INSERT IGNORE INTO `ord_product` (`id`, `sku_code`, `name`, `category`, `price`, `stock`, `status`, `version`, `create_by`, `create_time`, `del_flag`) VALUES
('100001', 'SKU-10001', '无线蓝牙耳机', '数码', 199.00, 100, 1, 0, 'admin', NOW(), '0'),
('100002', 'SKU-10002', '机械键盘 87键', '数码', 299.00, 50, 1, 0, 'admin', NOW(), '0'),
('100003', 'SKU-10003', '保温杯 500ml', '日用', 89.00, 200, 1, 0, 'admin', NOW(), '0'),
('100004', 'SKU-10004', '限量联名礼盒', '营销', 99.00, 1000, 1, 0, 'admin', NOW(), '0'),
('100005', 'SKU-10005', '入门级有线鼠标', '数码', 59.00, 5, 1, 0, 'admin', NOW(), '0');

-- 初始地址与优惠券（便于开箱演练方案A）
INSERT IGNORE INTO `ord_address` (`id`, `user_id`, `receiver`, `phone`, `province`, `city`, `district`, `detail`, `is_default`, `create_by`, `create_time`, `del_flag`) VALUES
('addr-default-admin', 'admin', '张三', '13800138000', '山东省', '济南市', '历下区', '实训路 1 号', 1, 'admin', NOW(), '0');

INSERT IGNORE INTO `ord_coupon` (`id`, `coupon_code`, `name`, `type`, `discount_amount`, `discount_rate`, `min_amount`, `max_discount`, `total_count`, `used_count`, `start_time`, `end_time`, `status`, `create_by`, `create_time`, `del_flag`) VALUES
('coupon-100-20', 'C100-20', '满100减20', 'FIXED', 20.00, NULL, 100.00, NULL, 100, 0, '2026-01-01 00:00:00', '2027-12-31 23:59:59', 1, 'admin', NOW(), '0'),
('coupon-90-pct', 'C90-09', '满90享9折封顶50', 'PERCENT', NULL, 0.900, 90.00, 50.00, 100, 0, '2026-01-01 00:00:00', '2027-12-31 23:59:59', 1, 'admin', NOW(), '0');

INSERT IGNORE INTO `ord_coupon_user` (`id`, `coupon_id`, `user_id`, `status`, `create_by`, `create_time`, `del_flag`) VALUES
('cu-admin-100-20', 'coupon-100-20', 'admin', 'UNUSED', 'admin', NOW(), '0'),
('cu-admin-90-pct', 'coupon-90-pct', 'admin', 'UNUSED', 'admin', NOW(), '0');
