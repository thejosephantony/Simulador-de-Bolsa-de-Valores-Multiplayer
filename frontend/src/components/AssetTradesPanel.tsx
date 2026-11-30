import type { Trade } from '../api/types';
import { formatDateTime, formatMoney, formatQuantity } from '../utils/format';

interface Props {
  trades: Trade[];
  loading?: boolean;
  error?: string | null;
  hasSelectedAsset: boolean;
}

export function AssetTradesPanel({ trades, loading = false, error = null, hasSelectedAsset }: Props) {
  if (!hasSelectedAsset) {
    return <p className="muted empty">Selecione um ativo para ver as negociações.</p>;
  }

  if (loading && trades.length === 0) {
    return <p className="muted empty">Carregando negociações…</p>;
  }

  if (error && trades.length === 0) {
    return <div className="alert error">{error}</div>;
  }

  if (trades.length === 0) {
    return <p className="muted empty">Nenhuma negociação registrada para este ativo.</p>;
  }

  return (
    <>
      {error && <div className="alert error">{error}</div>}
      <div className="table-wrap scroll-table">
        <table className="table compact">
          <thead>
            <tr>
              <th>Data/Horário</th>
              <th className="right">Preço</th>
              <th className="right">Qtd.</th>
              <th className="right">Total</th>
            </tr>
          </thead>
          <tbody>
            {trades.map((trade) => (
              <tr key={trade.id}>
                <td className="num muted">{formatDateTime(trade.executedAt)}</td>
                <td className="num right">{formatMoney(trade.price)}</td>
                <td className="num right">{formatQuantity(trade.quantity)}</td>
                <td className="num right">{formatMoney(trade.price * trade.quantity)}</td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>
    </>
  );
}
