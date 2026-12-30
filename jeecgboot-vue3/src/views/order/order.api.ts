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
