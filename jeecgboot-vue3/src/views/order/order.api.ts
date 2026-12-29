import { defHttp } from '/@/utils/http/axios';

enum Api {
  productList = '/order/product/list',
  productQueryById = '/order/product/queryById',
  productAdd = '/order/product/add',
  productEdit = '/order/product/edit',
  productDelete = '/order/product/delete',
  productCacheStats = '/order/product/cache/stats',
  productUploadImage = '/order/product/uploadImage',
  orderList = '/order/order/list',
  orderQueryById = '/order/order/queryById',
  orderCreate = '/order/order/create',
  orderCreateBatch = '/order/order/createBatch',
  orderFlash = '/order/order/flash',
  orderPay = '/order/order/pay',
  orderShip = '/order/order/ship',
  orderComplete = '/order/order/complete',
  orderCancel = '/order/order/cancel',
  orderItems = '/order/order/items',
  orderTraces = '/order/order/traces',
  orderExport = '/order/order/export',
  orderDlqRetry = '/order/order/dlq/retry',
  stockLogList = '/order/stock/log/list',
  reconcileList = '/order/reconcile/list',
  messageList = '/order/message/list',
  messageRetry = '/order/message/retry',
  addressList = '/order/address/list',
  addressAdd = '/order/address/add',
  addressEdit = '/order/address/edit',
  addressDelete = '/order/address/delete',
  cartList = '/order/cart/list',
  cartAdd = '/order/cart/add',
  cartEdit = '/order/cart/edit',
  cartDelete = '/order/cart/delete',
  cartClear = '/order/cart/clear',
  couponList = '/order/coupon/list',
  couponMy = '/order/coupon/my',
  couponClaim = '/order/coupon/claim',
  refundList = '/order/refund/list',
  refundApply = '/order/refund/apply',
  refundAudit = '/order/refund/audit',
  auditList = '/order/audit/list',
}

export interface OrdProduct {
  id?: string;
  skuCode?: string;
  name?: string;
  category?: string;
  price?: number;
  stock?: number;
  warningStock?: number;
  imageUrl?: string;
  status?: number;
  version?: number;
  createTime?: string;
}

export interface OrdOrder {
  id?: string;
  orderNo?: string;
  userId?: string;
  totalAmount?: number;
  goodsAmount?: number;
  discountAmount?: number;
  receiver?: string;
  phone?: string;
  address?: string;
  couponCode?: string;
  status?: string;
  payTime?: string;
  createTime?: string;
}

export interface OrdOrderItem {
  orderNo?: string;
  productId?: string;
  productName?: string;
  price?: number;
  quantity?: number;
}

export interface OrdOrderStatusLog {
  orderNo?: string;
  fromStatus?: string;
  toStatus?: string;
  operator?: string;
  reason?: string;
  traceId?: string;
  createTime?: string;
}

export interface CreateOrderParams {
  productId: string;
  quantity: number;
  requestId: string;
}
export const getProductList = (params?: Recordable) => defHttp.get({ url: Api.productList, params });
export const queryProductById = (id: string) => defHttp.get({ url: `${Api.productQueryById}/${id}` });
export const addProduct = (params: OrdProduct) => defHttp.post({ url: Api.productAdd, params });
export const editProduct = (params: OrdProduct) => defHttp.put({ url: Api.productEdit, params });
export const deleteProduct = (id: string) => defHttp.delete({ url: `${Api.productDelete}/${id}` });
export const getProductCacheStats = () => defHttp.get({ url: Api.productCacheStats });
export const uploadProductImage = (productId: string, file: File) =>
  defHttp.uploadFile<string>({ url: Api.productUploadImage }, { file, filename: file.name, data: { productId } });

export const getOrderList = (params?: Recordable) => defHttp.get({ url: Api.orderList, params });
export const queryOrderById = (id: string) => defHttp.get({ url: `${Api.orderQueryById}/${id}` });
export const createOrder = (params: CreateOrderParams) => defHttp.post({ url: Api.orderCreate, params });
export const flashOrder = (params: CreateOrderParams) => defHttp.post({ url: Api.orderFlash, params });
export const payOrder = (orderNo: string) => defHttp.post({ url: `${Api.orderPay}/${orderNo}` });
export const shipOrder = (orderNo: string) => defHttp.post({ url: `${Api.orderShip}/${orderNo}` });
export const completeOrder = (orderNo: string) => defHttp.post({ url: `${Api.orderComplete}/${orderNo}` });
export const cancelOrder = (orderNo: string) => defHttp.post({ url: `${Api.orderCancel}/${orderNo}` });
export const queryOrderItems = (orderNo: string) => defHttp.get({ url: `${Api.orderItems}/${orderNo}` });
export const queryOrderTraces = (orderNo: string) => defHttp.get({ url: `${Api.orderTraces}/${orderNo}` });
export const retryDlq = (max = 10) => defHttp.post({ url: Api.orderDlqRetry, params: { max } });
export const exportOrdersCsv = (params?: Recordable) => defHttp.get({ url: Api.orderExport, params, responseType: 'blob' } as any, { isTransformResponse: false });

export const getStockLogList = (params?: Recordable) => defHttp.get({ url: Api.stockLogList, params });
export const getReconcileList = (params?: Recordable) => defHttp.get({ url: Api.reconcileList, params });
export const getMessageList = (params?: Recordable) => defHttp.get({ url: Api.messageList, params });
export const retryMessage = (messageId: string) => defHttp.post({ url: `${Api.messageRetry}/${messageId}` });

export const createOrderBatch = (params: Recordable) => defHttp.post({ url: Api.orderCreateBatch, params });

export const getAddressList = (params?: Recordable) => defHttp.get({ url: Api.addressList, params });
export const addAddress = (params: Recordable) => defHttp.post({ url: Api.addressAdd, params });
export const editAddress = (params: Recordable) => defHttp.put({ url: Api.addressEdit, params });
export const deleteAddress = (id: string) => defHttp.delete({ url: `${Api.addressDelete}/${id}` });

export const getCartList = (params?: Recordable) => defHttp.get({ url: Api.cartList, params });
export const addCart = (productId: string, quantity: number) =>
  defHttp.post({ url: Api.cartAdd, params: { productId, quantity } });
export const editCart = (params: Recordable) => defHttp.put({ url: Api.cartEdit, params });
export const deleteCart = (id: string) => defHttp.delete({ url: `${Api.cartDelete}/${id}` });
export const clearCart = () => defHttp.delete({ url: Api.cartClear });

export const getCouponList = () => defHttp.get({ url: Api.couponList });
export const getMyCoupons = (status?: string) => defHttp.get({ url: Api.couponMy, params: { status } });
export const claimCoupon = (couponId: string) => defHttp.post({ url: `${Api.couponClaim}/${couponId}` });

export const getRefundList = (params?: Recordable) => defHttp.get({ url: Api.refundList, params });
export const applyRefund = (params: Recordable) => defHttp.post({ url: Api.refundApply, params });
export const auditRefund = (params: Recordable) => defHttp.post({ url: Api.refundAudit, params });

export const getAuditList = (params?: Recordable) => defHttp.get({ url: Api.auditList, params });

export const getRefundProcessDefinition = () => defHttp.get({ url: '/order/refund/process/definition' });
export const startRefundProcess = (refundNo: string) => defHttp.post({ url: '/order/refund/process/start', params: { refundNo } });
export const getRefundTasks = (assignee?: string) => defHttp.get({ url: '/order/refund/tasks', params: { assignee } });
export const completeRefundTask = (params: Recordable) => defHttp.post({ url: '/order/refund/tasks/complete', params });
export const getRefundProcessStatus = (refundNo: string) => defHttp.get({ url: '/order/refund/process/status', params: { refundNo } });
