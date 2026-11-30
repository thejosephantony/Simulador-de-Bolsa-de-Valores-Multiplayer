import type { Asset, BookLevel, OrderBook } from '../api/types';
import { formatMoney, formatPercent, formatQuantity, trendClass } from '../utils/format';

interface Props {
  asset: Asset | null;
  book: OrderBook | null;
  loading: boolean;
  error?: string | null;
  onPickPrice: (price: number) => void;
}

const DEPTH = 8;

function Side({
  title,
  levels,
  className,
  onPickPrice,
}: {
  title: string;
  levels: BookLevel[];
  className: string;
  onPickPrice: (price: number) => void;
}) {
  const visible = levels.slice(0, DEPTH);
  const maxQty = Math.max(1, ...visible.map((l) => l.quantity));

  return (
    <div className={`book-side ${className}`}>
      <h3>{title}</h3>
      <table className="table compact">
        <thead>
          <tr>
            <th>Preço</th>
            <th className="right" title="Quantidade restante das ordens ativas">
              Qtd. rest.
            </th>
            <th className="right">Ordens</th>
          </tr>
        </thead>
        <tbody>
          {visible.length === 0 ? (
            <tr>
              <td colSpan={3} className="muted empty">Sem ofertas</td>
            </tr>
          ) : (
            visible.map((level) => (
              <tr
                key={level.price}
                className="book-row"
                onClick={() => onPickPrice(level.price)}
                title="Usar este preço na ordem"
                style={{ ['--depth' as string]: `${(level.quantity / maxQty) * 100}%` }}
              >
                <td className="num price">{formatMoney(level.price)}</td>
                <td className="num right">{formatQuantity(level.quantity)}</td>
                <td className="num right muted">{level.orderCount}</td>
              </tr>
            ))
          )}
        </tbody>
      </table>
    </div>
  );
}

export function OrderBookPanel({ asset, book, loading, error = null, onPickPrice }: Props) {
  if (!asset && !book) {
    return <p className="muted empty">{loading ? 'Carregando livro…' : 'Selecione um ativo.'}</p>;
  }

  return (
    <div className="book-wrap">
      {asset && (
        <dl className="market-strip">
          <div>
            <dt>Preço atual</dt>
            <dd className="num">{formatMoney(asset.currentPrice)}</dd>
          </div>
          <div>
            <dt>Variação</dt>
            <dd className={`num ${trendClass(asset.priceChangePercent)}`}>
              {formatPercent(asset.priceChangePercent)}
            </dd>
          </div>
          <div>
            <dt>Vol. negociado</dt>
            <dd className="num">{formatQuantity(asset.tradedVolume)}</dd>
          </div>
          <div>
            <dt>Melhor compra</dt>
            <dd className="num">
              {asset.bestBid !== null ? (
                <button
                  type="button"
                  className="price-link up"
                  onClick={() => onPickPrice(asset.bestBid!)}
                  title="Usar melhor compra na ordem"
                >
                  {formatMoney(asset.bestBid)}
                </button>
              ) : (
                <span className="muted">—</span>
              )}
            </dd>
          </div>
          <div>
            <dt>Melhor venda</dt>
            <dd className="num">
              {asset.bestAsk !== null ? (
                <button
                  type="button"
                  className="price-link down"
                  onClick={() => onPickPrice(asset.bestAsk!)}
                  title="Usar melhor venda na ordem"
                >
                  {formatMoney(asset.bestAsk)}
                </button>
              ) : (
                <span className="muted">—</span>
              )}
            </dd>
          </div>
        </dl>
      )}

      {error && <div className="alert error">{error}</div>}

      {!book ? (
        <p className="muted empty">{loading ? 'Carregando livro…' : 'Livro indisponível.'}</p>
      ) : (
        <div className="book">
          <Side title="Compra" levels={book.buys} className="buy" onPickPrice={onPickPrice} />
          <Side title="Venda" levels={book.sells} className="sell" onPickPrice={onPickPrice} />
        </div>
      )}
    </div>
  );
}
