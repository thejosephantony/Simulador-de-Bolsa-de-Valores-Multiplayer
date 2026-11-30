import type { Asset } from '../api/types';
import { formatMoney, formatPercent, formatQuantity, trendClass } from '../utils/format';

interface Props {
  assets: Asset[];
  selectedId: string | null;
  loading?: boolean;
  error?: string | null;
  onSelect: (asset: Asset) => void;
}

export function AssetList({ assets, selectedId, loading = false, error = null, onSelect }: Props) {
  if (loading && assets.length === 0) {
    return <p className="muted empty">Carregando ativos…</p>;
  }

  if (error && assets.length === 0) {
    return <div className="alert error">{error}</div>;
  }

  if (assets.length === 0) {
    return <p className="muted empty">Nenhum ativo disponível.</p>;
  }

  return (
    <>
      {error && <div className="alert error">{error}</div>}
      <ul className="asset-list">
        {assets.map((asset) => {
          const trend = trendClass(asset.priceChangePercent);
          return (
            <li key={asset.id}>
              <button
                type="button"
                className={asset.id === selectedId ? 'asset-item selected' : 'asset-item'}
                onClick={() => onSelect(asset)}
              >
                <div className="asset-row">
                  <span className="asset-main">
                    <strong>{asset.ticker}</strong>
                    <small className="muted">{asset.name}</small>
                  </span>
                  <span className="asset-price">
                    <span className="num">{formatMoney(asset.currentPrice)}</span>
                    <small className={`num ${trend}`}>{formatPercent(asset.priceChangePercent)}</small>
                  </span>
                </div>
                <div className="asset-meta muted num">
                  <span>Vol. {formatQuantity(asset.tradedVolume)}</span>
                  <span>
                    C {asset.bestBid !== null ? formatMoney(asset.bestBid) : '—'} · V{' '}
                    {asset.bestAsk !== null ? formatMoney(asset.bestAsk) : '—'}
                  </span>
                </div>
              </button>
            </li>
          );
        })}
      </ul>
    </>
  );
}
