import { API_URLS, request } from './http';
import type {
  Asset,
  AuthResponse,
  CreateOrderRequest,
  MyTrade,
  Order,
  OrderBook,
  Portfolio,
  Trade,
  User,
} from './types';

export const IDEMPOTENCY_KEY_PATTERN = /^[A-Za-z0-9._:-]{1,128}$/;

export interface CreateOrderOptions {
  idempotencyKey?: string;
}

/**
 * Gera uma chave de idempotência compatível com o contrato do Market Service
 * (`[A-Za-z0-9._:-]{1,128}`). Deve ser criada uma vez por intenção e reutilizada em retries.
 */
export function createIdempotencyKey(): string {
  if (typeof globalThis.crypto?.randomUUID === 'function') {
    return globalThis.crypto.randomUUID();
  }
  const suffix = Math.random().toString(36).slice(2, 12);
  return `ord-${Date.now()}-${suffix}`;
}

function buildLimitQuery(limit?: number): string {
  if (limit === undefined || !Number.isFinite(limit)) return '';
  const normalized = Math.max(1, Math.min(100, Math.trunc(limit)));
  return `?limit=${normalized}`;
}

export const authApi = {
  login: (identifier: string, password: string) =>
    request<AuthResponse>(API_URLS.auth, '/api/v1/auth/login', {
      method: 'POST',
      body: { identifier, password },
      auth: false,
    }),

  register: (username: string, email: string, password: string) =>
    request<AuthResponse>(API_URLS.auth, '/api/v1/auth/register', {
      method: 'POST',
      body: { username, email, password },
      auth: false,
    }),

  me: () => request<User>(API_URLS.auth, '/api/v1/users/me'),
};

export const marketApi = {
  listAssets: () => request<Asset[]>(API_URLS.market, '/api/v1/assets'),

  orderBook: (assetId: string) =>
    request<OrderBook>(API_URLS.market, `/api/v1/assets/${assetId}/order-book`),

  listAssetTrades: (assetId: string, limit?: number) =>
    request<Trade[]>(API_URLS.market, `/api/v1/assets/${assetId}/trades${buildLimitQuery(limit)}`),

  listMyOrders: () => request<Order[]>(API_URLS.market, '/api/v1/orders'),

  getOrder: (orderId: string) =>
    request<Order>(API_URLS.market, `/api/v1/orders/${orderId}`),

  createOrder: (order: CreateOrderRequest, options?: CreateOrderOptions) => {
    const headers: Record<string, string> = {};
    if (options?.idempotencyKey !== undefined) {
      if (!IDEMPOTENCY_KEY_PATTERN.test(options.idempotencyKey)) {
        throw new Error('Idempotency-Key inválida: use de 1 a 128 caracteres em [A-Za-z0-9._:-].');
      }
      headers['Idempotency-Key'] = options.idempotencyKey;
    }
    return request<Order>(API_URLS.market, '/api/v1/orders', {
      method: 'POST',
      body: order,
      headers,
    });
  },

  cancelOrder: (orderId: string) =>
    request<Order>(API_URLS.market, `/api/v1/orders/${orderId}`, { method: 'DELETE' }),

  listMyTrades: (limit?: number) =>
    request<MyTrade[]>(API_URLS.market, `/api/v1/trades/me${buildLimitQuery(limit)}`),
};

export const portfolioApi = {
  me: () => request<Portfolio>(API_URLS.portfolio, '/api/v1/portfolio/me'),
};

export const realtimeApi = {
  presence: () => request<{ connectedInvestors: number }>(API_URLS.realtime, '/api/v1/realtime/presence'),
};
