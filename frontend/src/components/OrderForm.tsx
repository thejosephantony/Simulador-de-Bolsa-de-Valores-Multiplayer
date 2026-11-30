import { useEffect, useRef, useState, type FormEvent } from 'react';
import { createIdempotencyKey, marketApi } from '../api/endpoints';
import { ApiError } from '../api/http';
import type { Asset, Order, OrderSide } from '../api/types';
import { formatMoney, formatQuantity } from '../utils/format';

interface Props {
  asset: Asset | null;
  pickedPrice: { value: number; nonce: number } | null;
  onCreated: (order: Order) => void;
}

function buildConfirmationMessage(order: Order): string {
  const sideLabel = order.side === 'BUY' ? 'compra' : 'venda';
  if (order.status === 'FILLED') {
    return `Ordem de ${sideLabel} totalmente executada: ${formatQuantity(order.filledQuantity)} ${order.ticker} a ${formatMoney(order.price)}.`;
  }
  if (order.status === 'PARTIALLY_FILLED') {
    return `Ordem de ${sideLabel} parcialmente executada: ${formatQuantity(order.filledQuantity)} de ${formatQuantity(order.quantity)} ${order.ticker} (${formatQuantity(order.remainingQuantity)} restantes no livro).`;
  }
  return `Ordem de ${sideLabel} aberta no livro: ${formatQuantity(order.quantity)} ${order.ticker} a ${formatMoney(order.price)}.`;
}

function buildErrorMessage(err: unknown): string {
  if (!(err instanceof ApiError)) {
    return 'Falha inesperada ao enviar ordem.';
  }
  if (err.status === 0 || err.status === 503) {
    return `${err.message} Você pode tentar reenviar com segurança.`;
  }
  if (err.status === 422 || err.status === 409 || err.status === 400) {
    return `Ordem rejeitada: ${err.message}`;
  }
  return err.message;
}

export function OrderForm({ asset, pickedPrice, onCreated }: Props) {
  const [side, setSide] = useState<OrderSide>('BUY');
  const [price, setPrice] = useState('');
  const [quantity, setQuantity] = useState('100');
  const [submitting, setSubmitting] = useState(false);
  const [feedback, setFeedback] = useState<{ kind: 'success' | 'error'; text: string } | null>(null);
  const [fieldErrors, setFieldErrors] = useState<Record<string, string>>({});
  const intentRef = useRef<{ signature: string; key: string } | null>(null);

  // Ao trocar de ativo, sugere o preço atual dele.
  useEffect(() => {
    if (asset) setPrice(asset.currentPrice.toFixed(2));
    setFeedback(null);
    setFieldErrors({});
    intentRef.current = null;
  }, [asset?.id]);

  // Clique em um nível do livro preenche o preço.
  useEffect(() => {
    if (pickedPrice) setPrice(pickedPrice.value.toFixed(2));
  }, [pickedPrice]);

  const priceNumber = Number(price.replace(',', '.'));
  const quantityNumber = Number(quantity);
  const valid = asset !== null && priceNumber > 0 && Number.isInteger(quantityNumber) && quantityNumber > 0;
  const total = valid ? priceNumber * quantityNumber : 0;

  async function handleSubmit(event: FormEvent) {
    event.preventDefault();
    if (!asset || !valid) return;

    const signature = `${asset.id}|${side}|${priceNumber}|${quantityNumber}`;
    if (!intentRef.current || intentRef.current.signature !== signature) {
      intentRef.current = { signature, key: createIdempotencyKey() };
    }
    const idempotencyKey = intentRef.current.key;

    setSubmitting(true);
    setFeedback(null);
    setFieldErrors({});
    try {
      const order = await marketApi.createOrder(
        {
          assetId: asset.id,
          side,
          price: priceNumber,
          quantity: quantityNumber,
        },
        { idempotencyKey },
      );
      intentRef.current = null;
      setFeedback({
        kind: 'success',
        text: buildConfirmationMessage(order),
      });
      onCreated(order);
    } catch (err) {
      if (err instanceof ApiError) {
        setFieldErrors(err.fields);
        // Mantém a mesma chave apenas para falhas transitórias/incertas de rede ou conflito transacional (503).
        if (err.status !== 0 && err.status !== 503) {
          intentRef.current = null;
        }
      } else {
        intentRef.current = null;
      }
      setFeedback({ kind: 'error', text: buildErrorMessage(err) });
    } finally {
      setSubmitting(false);
    }
  }

  if (!asset) {
    return <p className="muted empty">Selecione um ativo para negociar.</p>;
  }

  return (
    <form className="form order-form" onSubmit={handleSubmit}>
      <div className="side-toggle" role="radiogroup" aria-label="Tipo de ordem">
        <button
          type="button"
          role="radio"
          aria-checked={side === 'BUY'}
          className={side === 'BUY' ? 'side-btn buy active' : 'side-btn buy'}
          onClick={() => setSide('BUY')}
        >
          Comprar
        </button>
        <button
          type="button"
          role="radio"
          aria-checked={side === 'SELL'}
          className={side === 'SELL' ? 'side-btn sell active' : 'side-btn sell'}
          onClick={() => setSide('SELL')}
        >
          Vender
        </button>
      </div>

      <div className="form-row">
        <label className="field">
          <span>Preço (R$)</span>
          <input
            inputMode="decimal"
            value={price}
            onChange={(e) => setPrice(e.target.value)}
            className="num"
            required
          />
          {fieldErrors.price && <small className="field-error">{fieldErrors.price}</small>}
        </label>
        <label className="field">
          <span>Quantidade</span>
          <input
            type="number"
            min={1}
            step={1}
            value={quantity}
            onChange={(e) => setQuantity(e.target.value)}
            className="num"
            required
          />
          {fieldErrors.quantity && <small className="field-error">{fieldErrors.quantity}</small>}
        </label>
      </div>

      <div className="order-total">
        <div className="line">
          <span className="muted">Ativo selecionado</span>
          <strong className="num">{asset.ticker}</strong>
        </div>

        <div className="line">
          <span className="muted">Total estimado</span>
          <strong className="num">{formatMoney(total)}</strong>
        </div>
      </div>

      {feedback && <div className={`alert ${feedback.kind}`}>{feedback.text}</div>}

      <button type="submit" className={`btn ${side === 'BUY' ? 'buy' : 'sell'}`} disabled={!valid || submitting}>
        {submitting ? 'Enviando…' : `${side === 'BUY' ? 'Enviar ordem de compra' : 'Enviar ordem de venda'}`}
      </button>
    </form>
  );
}
