import type { Asset, MyTrade } from '../api/types';
import { formatDateTime, formatMoney, formatQuantity } from '../utils/format';

interface Props {
  trades: MyTrade[];
  assets: Asset[];
  loading?: boolean;
  error?: string | null;
}

export function MyTradesPanel({ trades, assets, loading = false, error = null }: Props) {
  if (loading && trades.length === 0) {
    return <p className="muted empty">Carregando negociações…</p>;
  }

  if (error && trades.length === 0) {
    return <div className="alert error">{error}</div>;
  }

  if (trades.length === 0) {
    return <p className="muted empty">Você ainda não possui negociações executadas.</p>;
  }

  const tickers = new Map(assets.map((a) => [a.id, a.ticker]));

  return (
    <>
      {error && <div className="alert error">{error}</div>}
      <div className="table-wrap scroll-table">
        <table className="table">
          <thead>
            <tr>
              <th>Data/Horário</th>
              <th>Ativo</th>
              <th>Tipo</th>
              <th className="right">Preço</th>
              <th className="right">Qtd.</th>
              <th className="right">Total</th>
            </tr>
          </thead>
          <tbody>
            {trades.map((trade) => (
              <tr key={trade.id}>
                <td className="num muted">{formatDateTime(trade.executedAt)}</td>
                <td><strong>{tickers.get(trade.assetId) ?? '—'}</strong></td>
                <td className={trade.side === 'BUY' ? 'up' : 'down'}>
                  {trade.side === 'BUY' ? 'Compra' : 'Venda'}
                </td>
                <td className="num right">{formatMoney(trade.price)}</td>
                <td className="num right">{formatQuantity(trade.quantity)}</td>
                <td className="num right">{formatMoney(trade.grossAmount)}</td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>
    </>
  );
}
