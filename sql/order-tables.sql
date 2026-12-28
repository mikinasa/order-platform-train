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
  `status` varchar(32) NOT NULL COMMENT 'CREATED/PAID/SHIPPED/COMPLETED/CANCELLED/TIMEOUT',
  `pay_time` datetime DEFAULT NULL,
  `create_by` varchar(32) DEFAULT NULL,
  `create_time` datetime DEFAULT NULL,
  `update_by` varchar(32) DEFAULT NULL,
  `update_time` datetime DEFAULT NULL,
  `del_flag` char(1) DEFAULT '0',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_order_no` (`order_no`),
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

-- 初始商品数据
INSERT IGNORE INTO `ord_product` (`id`, `sku_code`, `name`, `category`, `price`, `stock`, `status`, `version`, `create_by`, `create_time`, `del_flag`) VALUES
('100001', 'SKU-10001', '无线蓝牙耳机', '数码', 199.00, 100, 1, 0, 'admin', NOW(), '0'),
('100002', 'SKU-10002', '机械键盘 87键', '数码', 299.00, 50, 1, 0, 'admin', NOW(), '0'),
('100003', 'SKU-10003', '保温杯 500ml', '日用', 89.00, 200, 1, 0, 'admin', NOW(), '0'),
('100004', 'SKU-10004', '限量联名礼盒', '营销', 99.00, 1000, 1, 0, 'admin', NOW(), '0'),
('100005', 'SKU-10005', '入门级有线鼠标', '数码', 59.00, 5, 1, 0, 'admin', NOW(), '0');
