import { request } from '../api/http';
import { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import { marketApi, portfolioApi } from '../api/endpoints';
import type { Asset } from '../api/types';
import { useAuth } from '../auth/AuthContext';
import { AssetList } from '../components/AssetList';
import { AssetTradesPanel } from '../components/AssetTradesPanel';
import { MyOrders } from '../components/MyOrders';
import { MyTradesPanel } from '../components/MyTradesPanel';
import { OrderBookPanel } from '../components/OrderBookPanel';
import { OrderForm } from '../components/OrderForm';
import { PortfolioPanel } from '../components/PortfolioPanel';
import { POLLING_INTERVAL_MS, usePolling } from '../hooks/usePolling';
import { REALTIME_URL, useRealtime } from '../hooks/useRealtime';
import { formatMoney, formatTime } from '../utils/format';

const fetchPresence = () =>
  request<{ onlineInvestors: number }>(
    REALTIME_URL.replace(/\/ws\/?$/, ''),
    '/api/v1/presence',
  );

export function HomeBrokerPage() {
  const { user, token, logout } = useAuth();
  const [selectedId, setSelectedId] = useState<string | null>(null);
  const [pickedPrice, setPickedPrice] = useState<{ value: number; nonce: number } | null>(null);

  const invalidate = useRef<() => void>(() => {});

  const realtimeStatus = useRealtime(
    token,
    selectedId,
    () => invalidate.current(),
  );

  const presence = usePolling(fetchPresence, 5000);

  const interval =
    realtimeStatus === 'connected'
      ? 30000
      : POLLING_INTERVAL_MS;

  const assets = usePolling(
    marketApi.listAssets,
    interval,
  );
  const portfolio = usePolling(portfolioApi.me, interval);
  const orders = usePolling(marketApi.listMyOrders, interval);
  const myTrades = usePolling(marketApi.listMyTrades, interval);

  const bookFetcher = useMemo(
    () => (selectedId ? () => marketApi.orderBook(selectedId) : null),
    [selectedId],
  );
  const book = usePolling(bookFetcher, interval);

  const assetTradesFetcher = useMemo(
    () => (selectedId ? () => marketApi.listAssetTrades(selectedId) : null),
    [selectedId],
  );
  const assetTrades = usePolling(assetTradesFetcher, interval);

  const assetList = assets.data ?? [];
  const selected = assetList.find((a) => a.id === selectedId) ?? null;

  // Seleciona o primeiro ativo assim que a lista chega.
  useEffect(() => {
    if (!selectedId && assetList.length > 0) setSelectedId(assetList[0].id);
  }, [selectedId, assetList]);

  const handleSelect = useCallback((asset: Asset) => setSelectedId(asset.id), []);

  const refreshAfterOrder = useCallback(() => {
    void assets.refresh();
    void orders.refresh();
    void book.refresh();
    void portfolio.refresh();
    void assetTrades.refresh();
    void myTrades.refresh();
  }, [
    assets.refresh,
    orders.refresh,
    book.refresh,
    portfolio.refresh,
    assetTrades.refresh,
    myTrades.refresh,
  ]);

  invalidate.current = refreshAfterOrder;

  const connectionError =
    assets.error ??
    orders.error ??
    portfolio.error ??
    book.error ??
    assetTrades.error ??
    myTrades.error;
  const lastUpdated =
    book.lastUpdated ?? orders.lastUpdated ?? myTrades.lastUpdated ?? assets.lastUpdated;

  return (
    <div className="app">
      <header className="topbar">
        <div className="brand">
          <span className="brand-mark">▲</span>
          <span>Home Broker</span>
        </div>
        <div className={connectionError ? 'status offline' : 'status online'} title={connectionError ?? undefined}>
          <span className="dot" />
          {connectionError
            ? 'Sem conexão com o servidor'
            : `${realtimeStatus === 'connected' ? 'Tempo real' : 'Reconectando (polling)'} - ${lastUpdated ? formatTime(lastUpdated) : '...'}`}
        </div>
        <div className="user">
          <span className="muted">
            Online: {presence.error ? '-' : presence.data?.onlineInvestors ?? '-'}
          </span>
          {portfolio.data && (
            <span className="num muted">
              Disp. {formatMoney(portfolio.data.availableBalance)} · Patrim. {formatMoney(portfolio.data.equity)}
            </span>
          )}
          <strong>{user?.username}</strong>
          <button type="button" className="btn ghost small" onClick={logout}>
            Sair
          </button>
        </div>
      </header>

      <main className="layout">
        <section className="panel assets-panel">
          <h2>Ativos</h2>
          <AssetList
            assets={assetList}
            selectedId={selectedId}
            loading={assets.loading}
            error={assets.error}
            onSelect={handleSelect}
          />
        </section>

        <section className="panel book-panel">
          <h2>
            Livro de ofertas {selected && <span className="muted">· {selected.ticker}</span>}
          </h2>
          <OrderBookPanel
            asset={selected}
            book={book.data}
            loading={book.loading}
            error={book.error}
            onPickPrice={(value) => setPickedPrice({ value, nonce: Date.now() })}
          />
        </section>

        <section className="panel asset-trades-panel">
          <h2>
            Negociações do ativo {selected && <span className="muted">· {selected.ticker}</span>}
          </h2>
          <AssetTradesPanel
            trades={assetTrades.data ?? []}
            loading={assetTrades.loading}
            error={assetTrades.error}
            hasSelectedAsset={selectedId !== null}
          />
        </section>

        <section className="panel order-panel">
          <h2>Nova ordem</h2>
          <OrderForm asset={selected} pickedPrice={pickedPrice} onCreated={refreshAfterOrder} />
        </section>

        <section className="panel portfolio-panel">
          <h2>Carteira</h2>
          <PortfolioPanel
            portfolio={portfolio.data}
            assets={assetList}
            loading={portfolio.loading}
            error={portfolio.error}
          />
        </section>

        <section className="panel orders-panel">
          <h2>Minhas ordens</h2>
          <MyOrders
            orders={orders.data ?? []}
            loading={orders.loading}
            error={orders.error}
            onChanged={refreshAfterOrder}
          />
        </section>

        <section className="panel my-trades-panel">
          <h2>Minhas negociações</h2>
          <MyTradesPanel
            trades={myTrades.data ?? []}
            assets={assetList}
            loading={myTrades.loading}
            error={myTrades.error}
          />
        </section>
      </main>
    </div>
  );
}
