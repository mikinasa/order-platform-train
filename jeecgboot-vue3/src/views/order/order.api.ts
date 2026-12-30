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
  orderList = '/order/order/list',
  orderQueryById = '/order/order/queryById',
  orderCreate = '/order/order/create',
}

export interface OrdProduct {
  id?: string; skuCode?: string; name?: string; category?: string;
  price?: number; stock?: number; status?: number; version?: number; createTime?: string;
}

export interface OrdOrder {
  id?: string; orderNo?: string; userId?: string; totalAmount?: number;
  status?: string; payTime?: string; createTime?: string;
}

export interface CreateOrderParams { productId: string; quantity: number; requestId: string; }

export const getProductList = (params?: Recordable) => orderGet({ url: Api.productList, params });
export const queryProductById = (id: string) => orderGet({ url: `${Api.productQueryById}/${id}` });
export const addProduct = (params: OrdProduct) => orderPost({ url: Api.productAdd, params });
export const editProduct = (params: OrdProduct) => orderPut({ url: Api.productEdit, params });
export const deleteProduct = (id: string) => orderDelete({ url: `${Api.productDelete}/${id}` });

export const getOrderList = (params?: Recordable) => orderGet({ url: Api.orderList, params });
export const queryOrderById = (id: string) => orderGet({ url: `${Api.orderQueryById}/${id}` });
export const createOrder = (params: CreateOrderParams) => orderPost({ url: Api.orderCreate, params });

// TODO Day3~5: flashOrder / payOrder / cancelOrder / queryOrderItems / retryDlq
