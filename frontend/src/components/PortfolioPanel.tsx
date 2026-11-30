import type { Asset, Portfolio, Position } from '../api/types';
import { formatMoney, formatQuantity, formatSignedMoney, trendClass } from '../utils/format';

interface Props {
  portfolio: Portfolio | null;
  assets: Asset[];
  loading?: boolean;
  error?: string | null;
}

function computePositionsPnl(positions: Position[]): number | null {
  if (positions.length === 0) return 0;
  let hasQuote = false;
  let total = 0;
  for (const position of positions) {
    if (position.unrealizedPnl !== null) {
      hasQuote = true;
      total += position.unrealizedPnl;
    }
  }
  return hasQuote ? total : null;
}

export function PortfolioPanel({ portfolio, assets, loading = false, error = null }: Props) {
  if (loading && !portfolio) {
    return <p className="muted empty">Carregando carteira…</p>;
  }

  if (!portfolio) {
    return error ? <div className="alert error">{error}</div> : <p className="muted empty">Carteira indisponível.</p>;
  }

  const tickers = new Map(assets.map((a) => [a.id, a.ticker]));
  const totalPnl = computePositionsPnl(portfolio.positions);

  return (
    <div className="portfolio">
      {error && <div className="alert error">{error}</div>}

      <dl className="balances">
        <div>
          <dt title="Saldo em conta + valor de mercado das posições (sem somar reservas duas vezes)">
            Patrimônio total
          </dt>
          <dd className="num big">{formatMoney(portfolio.equity)}</dd>
        </div>
        <div>
          <dt>Saldo disponível</dt>
          <dd className="num">{formatMoney(portfolio.availableBalance)}</dd>
        </div>
        <div>
          <dt>Saldo reservado</dt>
          <dd className="num">{formatMoney(portfolio.reservedBalance)}</dd>
        </div>
        <div>
          <dt>Saldo em conta</dt>
          <dd className="num">{formatMoney(portfolio.balance)}</dd>
        </div>
        <div>
          <dt>Em ativos</dt>
          <dd className="num">{formatMoney(portfolio.positionsValue)}</dd>
        </div>
        <div>
          <dt>Lucro / Prejuízo (posições)</dt>
          <dd className={`num ${totalPnl !== null ? trendClass(totalPnl) : 'muted'}`}>
            {totalPnl !== null ? formatSignedMoney(totalPnl) : '—'}
          </dd>
        </div>
      </dl>

      <h3>Posições</h3>
      {portfolio.positions.length === 0 ? (
        <p className="muted empty">Nenhum ativo em carteira.</p>
      ) : (
        <div className="table-wrap">
          <table className="table compact">
            <thead>
              <tr>
                <th>Ativo</th>
                <th className="right">Total</th>
                <th className="right">Disp.</th>
                <th className="right">Res.</th>
                <th className="right">P. Médio</th>
                <th className="right">Atual</th>
                <th className="right">L/P</th>
              </tr>
            </thead>
            <tbody>
              {portfolio.positions.map((position) => (
                <tr key={position.assetId}>
                  <td><strong>{position.ticker ?? tickers.get(position.assetId) ?? '—'}</strong></td>
                  <td className="num right">{formatQuantity(position.quantity)}</td>
                  <td className="num right">{formatQuantity(position.availableQuantity)}</td>
                  <td className="num right muted">{formatQuantity(position.reservedQuantity)}</td>
                  <td className="num right">{formatMoney(position.averagePrice)}</td>
                  <td className="num right">
                    {position.currentPrice !== null ? formatMoney(position.currentPrice) : '—'}
                  </td>
                  <td
                    className={`num right ${
                      position.unrealizedPnl !== null ? trendClass(position.unrealizedPnl) : 'muted'
                    }`}
                  >
                    {position.unrealizedPnl !== null ? formatSignedMoney(position.unrealizedPnl) : '—'}
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
    </div>
  );
}
