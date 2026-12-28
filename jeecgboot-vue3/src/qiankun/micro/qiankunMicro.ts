/*
 * 微前端已在教学版中移除，保留兼容入口。
 */
import type { App } from 'vue';
import type { MainAppProps } from '#/main';

export async function useQiankunMicroApp(_render: (props?: MainAppProps) => Promise<App>) {
  return null as unknown as App;
}

export async function autoUseQiankunMicro(_fn: Fn) {
  return null;
}
