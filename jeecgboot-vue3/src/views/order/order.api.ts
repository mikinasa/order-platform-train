import { defHttp } from '/@/utils/http/axios';
import type { AxiosRequestConfig } from 'axios';
import type { RequestOptions } from '/#/axios';

// 业务页面会自行弹出更具体的成功提示，关闭 axios 全局成功弹窗，避免重复提示（错误提示仍保留）
const opt: RequestOptions = { successMessageMode: 'none' };
const orderGet = <T = any>(config: AxiosRequestConfig) => defHttp.get<T>(config, opt);
const orderPost = <T = any>(config: AxiosRequestConfig) => defHttp.post<T>(config, opt);
const orderPut = <T = any>(config: AxiosRequestConfig) => defHttp.put<T>(config, opt);
const orderDelete = <T = any>(config: AxiosRequestConfig) => defHttp.delete<T>(config, opt);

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
  couponAdd = '/order/coupon/add',
  couponStatus = '/order/coupon/status',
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
export const getProductList = (params?: Recordable) => orderGet({ url: Api.productList, params });
export const queryProductById = (id: string) => orderGet({ url: `${Api.productQueryById}/${id}` });
export const addProduct = (params: OrdProduct) => orderPost({ url: Api.productAdd, params });
export const editProduct = (params: OrdProduct) => orderPut({ url: Api.productEdit, params });
export const deleteProduct = (id: string) => orderDelete({ url: `${Api.productDelete}/${id}` });
export const getProductCacheStats = () => orderGet({ url: Api.productCacheStats });
export const uploadProductImage = (productId: string, file: File) =>
  defHttp.uploadFile<string>({ url: Api.productUploadImage }, { file, filename: file.name, data: { productId } });

export const getOrderList = (params?: Recordable) => orderGet({ url: Api.orderList, params });
export const queryOrderById = (id: string) => orderGet({ url: `${Api.orderQueryById}/${id}` });
export const createOrder = (params: CreateOrderParams) => orderPost({ url: Api.orderCreate, params });
export const flashOrder = (params: CreateOrderParams) => orderPost({ url: Api.orderFlash, params });
export const payOrder = (orderNo: string) => orderPost({ url: `${Api.orderPay}/${orderNo}` });
export const shipOrder = (orderNo: string) => orderPost({ url: `${Api.orderShip}/${orderNo}` });
export const completeOrder = (orderNo: string) => orderPost({ url: `${Api.orderComplete}/${orderNo}` });
export const cancelOrder = (orderNo: string) => orderPost({ url: `${Api.orderCancel}/${orderNo}` });
export const queryOrderItems = (orderNo: string) => orderGet({ url: `${Api.orderItems}/${orderNo}` });
export const queryOrderTraces = (orderNo: string) => orderGet({ url: `${Api.orderTraces}/${orderNo}` });
export const retryDlq = (max = 10) => orderPost({ url: Api.orderDlqRetry, params: { max } });
export const exportOrdersCsv = (params?: Recordable) => defHttp.get({ url: Api.orderExport, params, responseType: 'blob' } as any, { isTransformResponse: false });

export const getStockLogList = (params?: Recordable) => orderGet({ url: Api.stockLogList, params });
export const getReconcileList = (params?: Recordable) => orderGet({ url: Api.reconcileList, params });
export const getMessageList = (params?: Recordable) => orderGet({ url: Api.messageList, params });
export const retryMessage = (messageId: string) => orderPost({ url: `${Api.messageRetry}/${messageId}` });

export const createOrderBatch = (params: Recordable) => orderPost({ url: Api.orderCreateBatch, params });

export const getAddressList = (params?: Recordable) => orderGet({ url: Api.addressList, params });
export const addAddress = (params: Recordable) => orderPost({ url: Api.addressAdd, params });
export const editAddress = (params: Recordable) => orderPut({ url: Api.addressEdit, params });
export const deleteAddress = (id: string) => orderDelete({ url: `${Api.addressDelete}/${id}` });

export const getCartList = (params?: Recordable) => orderGet({ url: Api.cartList, params });
export const addCart = (productId: string, quantity: number) =>
  orderPost({ url: Api.cartAdd, params: { productId, quantity } });
export const editCart = (params: Recordable) => orderPut({ url: Api.cartEdit, params });
export const deleteCart = (id: string) => orderDelete({ url: `${Api.cartDelete}/${id}` });
export const clearCart = () => orderDelete({ url: Api.cartClear });

export const getCouponList = () => orderGet({ url: Api.couponList });
export const getMyCoupons = (status?: string) => orderGet({ url: Api.couponMy, params: { status } });
export const claimCoupon = (couponId: string) => orderPost({ url: `${Api.couponClaim}/${couponId}` });
export const publishCoupon = (params: Recordable) => orderPost({ url: Api.couponAdd, params });
export const changeCouponStatus = (couponId: string, status: number) => orderPut({ url: `${Api.couponStatus}/${couponId}`, params: { status } });

export const getRefundList = (params?: Recordable) => orderGet({ url: Api.refundList, params });
export const applyRefund = (params: Recordable) => orderPost({ url: Api.refundApply, params });
export const auditRefund = (params: Recordable) => orderPost({ url: Api.refundAudit, params });

export const getAuditList = (params?: Recordable) => orderGet({ url: Api.auditList, params });

export const getRefundProcessDefinition = () => orderGet({ url: '/order/refund/process/definition' });
export const startRefundProcess = (refundNo: string) => orderPost({ url: '/order/refund/process/start', params: { refundNo } });
export const getRefundTasks = (assignee?: string) => orderGet({ url: '/order/refund/tasks', params: { assignee } });
export const completeRefundTask = (params: Recordable) => orderPost({ url: '/order/refund/tasks/complete', params });
export const getRefundProcessStatus = (refundNo: string) => orderGet({ url: '/order/refund/process/status', params: { refundNo } });
