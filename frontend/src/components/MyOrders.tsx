import { useState } from 'react';
import { marketApi } from '../api/endpoints';
import { ApiError } from '../api/http';
import type { Order } from '../api/types';
import { formatDateTime, formatMoney, formatQuantity } from '../utils/format';

interface Props {
  orders: Order[];
  loading?: boolean;
  error?: string | null;
  onChanged: () => void;
}

const STATUS_LABEL: Record<Order['status'], string> = {
  OPEN: 'Aberta',
  PARTIALLY_FILLED: 'Parcial',
  FILLED: 'Executada',
  CANCELLED: 'Cancelada',
};

function isCancellable(status: Order['status']): boolean {
  return status === 'OPEN' || status === 'PARTIALLY_FILLED';
}

export function MyOrders({ orders, loading = false, error = null, onChanged }: Props) {
  const [cancelling, setCancelling] = useState<string | null>(null);
  const [feedback, setFeedback] = useState<{ kind: 'success' | 'error'; text: string } | null>(null);

  async function cancel(order: Order) {
    setCancelling(order.id);
    setFeedback(null);
    try {
      const cancelled = await marketApi.cancelOrder(order.id);
      setFeedback({
        kind: 'success',
        text: `Ordem de ${cancelled.ticker} cancelada (${formatQuantity(cancelled.remainingQuantity)} ações liberadas).`,
      });
      onChanged();
    } catch (err) {
      setFeedback({
        kind: 'error',
        text: err instanceof ApiError ? err.message : 'Falha ao cancelar ordem.',
      });
    } finally {
      setCancelling(null);
    }
  }

  if (loading && orders.length === 0) {
    return <p className="muted empty">Carregando ordens…</p>;
  }

  if (error && orders.length === 0) {
    return <div className="alert error">{error}</div>;
  }

  if (orders.length === 0) {
    return <p className="muted empty">Você ainda não enviou ordens.</p>;
  }

  const sorted = [...orders].sort((a, b) => b.createdAt.localeCompare(a.createdAt));

  return (
    <>
      {error && <div className="alert error">{error}</div>}
      {feedback && <div className={`alert ${feedback.kind}`}>{feedback.text}</div>}
      <div className="table-wrap scroll-table">
        <table className="table">
          <thead>
            <tr>
              <th>Data/Horário</th>
              <th>Ativo</th>
              <th>Tipo</th>
              <th className="right">Preço</th>
              <th className="right">Qtd.</th>
              <th className="right">Exec.</th>
              <th className="right">Rest.</th>
              <th>Status</th>
              <th />
            </tr>
          </thead>
          <tbody>
            {sorted.map((order) => (
              <tr key={order.id}>
                <td className="num muted">{formatDateTime(order.createdAt)}</td>
                <td><strong>{order.ticker}</strong></td>
                <td className={order.side === 'BUY' ? 'up' : 'down'}>
                  {order.side === 'BUY' ? 'Compra' : 'Venda'}
                </td>
                <td className="num right">{formatMoney(order.price)}</td>
                <td className="num right">{formatQuantity(order.quantity)}</td>
                <td className="num right">{formatQuantity(order.filledQuantity)}</td>
                <td className="num right">{formatQuantity(order.remainingQuantity)}</td>
                <td>
                  <span className={`badge ${order.status.toLowerCase()}`}>{STATUS_LABEL[order.status]}</span>
                </td>
                <td className="right">
                  {isCancellable(order.status) && (
                    <button
                      type="button"
                      className="btn ghost small"
                      disabled={cancelling === order.id}
                      onClick={() => cancel(order)}
                    >
                      {cancelling === order.id ? '…' : 'Cancelar'}
                    </button>
                  )}
                </td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>
    </>
  );
}
