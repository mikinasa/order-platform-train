/**
 * 多租户已在教学版中移除；保留最小 API 兼容头部部门/租户选择器。
 */
export async function getUserTenants(): Promise<{ list: any[] }> {
  return { list: [] };
}

export async function getLoginTenantName(): Promise<string> {
  return '';
}
