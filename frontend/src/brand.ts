import './brand.css';

const logoPieces = ['01', '02', '03', '04', '05', '06'];

export function brandMark(variant: 'business' | 'client' = 'business'): string {
  const client = variant === 'client';
  const piecePrefix = client ? 'logo-client' : 'logo';
  const pieces = logoPieces
    .map(piece => `<img src="/assets/${piecePrefix}-${piece}.svg" alt="" />`)
    .join('');
  const clientClass = client ? ' brand-mark--client' : '';

  return `<span class="brand-mark${clientClass}" aria-hidden="true"><span class="brand-mark__logo">${pieces}</span></span>`;
}
