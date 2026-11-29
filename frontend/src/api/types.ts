export interface User {
  id: string;
  username: string;
  email: string;
  createdAt: string;
}

export interface AuthResponse {
  accessToken: string;
  tokenType: string;
  expiresInSeconds: number;
  user: User;
}

export interface Asset {
  id: string;
  ticker: string;
  name: string;
  initialPrice: number;
  currentPrice: number;
  priceChangePercent: number;
  tradedVolume: number;
  bestBid: number | null;
  bestAsk: number | null;
}

export interface BookLevel {
  price: number;
  quantity: number;
  orderCount: number;
}

export interface OrderBook {
  assetId: string;
  ticker: string;
  buys: BookLevel[];
  sells: BookLevel[];
  generatedAt: string;
}

export type OrderSide = 'BUY' | 'SELL';
export type OrderStatus = 'OPEN' | 'PARTIALLY_FILLED' | 'FILLED' | 'CANCELLED';

export interface Order {
  id: string;
  assetId: string;
  ticker: string;
  side: OrderSide;
  price: number;
  quantity: number;
  remainingQuantity: number;
  filledQuantity: number;
  status: OrderStatus;
  createdAt: string;
  cancelledAt: string | null;
}

export interface CreateOrderRequest {
  assetId: string;
  side: OrderSide;
  price: number;
  quantity: number;
}

export interface Trade {
  id: string;
  assetId: string;
  price: number;
  quantity: number;
  executedAt: string;
}

export interface MyTrade extends Trade {
  orderId: string;
  side: OrderSide;
  grossAmount: number;
}

export interface Position {
  assetId: string;
  ticker: string | null;
  quantity: number;
  reservedQuantity: number;
  availableQuantity: number;
  averagePrice: number;
  currentPrice: number | null;
  marketValue: number | null;
  unrealizedPnl: number | null;
}

export interface Portfolio {
  userId: string;
  balance: number;
  reservedBalance: number;
  availableBalance: number;
  positionsValue: number;
  equity: number;
  positions: Position[];
}

export interface ApiErrorBody {
  timestamp?: string;
  status: number;
  error?: string;
  message?: string;
  path?: string;
  fields?: Record<string, string>;
}
