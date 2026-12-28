import { defHttp } from '/@/utils/http/axios';

enum Api {
  productList = '/order/product/list',
  productQueryById = '/order/product/queryById',
  productAdd = '/order/product/add',
  productEdit = '/order/product/edit',
  productDelete = '/order/product/delete',
  orderList = '/order/order/list',
  orderQueryById = '/order/order/queryById',
  orderCreate = '/order/order/create',
  orderFlash = '/order/order/flash',
  orderPay = '/order/order/pay',
  orderCancel = '/order/order/cancel',
  orderItems = '/order/order/items',
  orderDlqRetry = '/order/order/dlq/retry',
}

export interface OrdProduct {
  id?: string;
  skuCode?: string;
  name?: string;
  category?: string;
  price?: number;
  stock?: number;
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

export const getOrderList = (params?: Recordable) => defHttp.get({ url: Api.orderList, params });
export const queryOrderById = (id: string) => defHttp.get({ url: `${Api.orderQueryById}/${id}` });
export const createOrder = (params: CreateOrderParams) => defHttp.post({ url: Api.orderCreate, params });

export const flashOrder = (params: CreateOrderParams) => defHttp.post({ url: Api.orderFlash, params });
export const payOrder = (orderNo: string) => defHttp.post({ url: `${Api.orderPay}/${orderNo}` });
export const cancelOrder = (orderNo: string) => defHttp.post({ url: `${Api.orderCancel}/${orderNo}` });
export const queryOrderItems = (orderNo: string) => defHttp.get({ url: `${Api.orderItems}/${orderNo}` });
export const retryDlq = (max = 10) => defHttp.post({ url: Api.orderDlqRetry, params: { max } });
