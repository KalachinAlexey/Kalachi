export type Tier = "BRONZE" | "SILVER" | "GOLD";
export type Size = "SMALL" | "MEDIUM" | "LARGE" | "ADDON";
export type OrderStatus = "CREATED" | "ISSUED" | "CANCELLED";
export interface Identity { id: string | null; storeId: string | null; role: "CUSTOMER" | "BARISTA" | "ADMIN" }
export interface Variant { id: string; size: Size; price: number; available: boolean }
export interface MenuItem {
  id: string; name: string; description: string; type: "DRINK" | "ADDON"; available: boolean; variants: Variant[];
}
export interface MemberCard {
  name: string; balance: number; tier: Tier; percent: number; favoriteId: string | null;
  favorite: string | null; rewardProgress: number; rewardAvailable: boolean;
}
export interface Guest {
  id: string; name: string; phone: string; balance: number; tier: Tier; favoriteId: string | null; rewardAvailable: boolean;
}
export interface RewardSelection { variantId: string; name: string }
export interface Line { variantId: string; quantity: number; unitPrice: number }
export interface Basket {
  lines: Line[]; points: number; customerId?: string; favoriteId?: string | null; rewardVariantId?: string;
}
export interface PurchaseItem extends Line { name: string; size: Size; reward: boolean }
export interface Quote {
  items: PurchaseItem[]; subtotal: number; discount: number; points: number; total: number;
  expectedPoints: number; maxPoints: number;
}
export interface Order {
  id: string; storeId: string; customerId: string | null; customerName: string | null; status: OrderStatus;
  createdAt: string; closedAt: string | null; items: PurchaseItem[]; total: number;
}
export interface Workplace { storeId: string; address: string; login: string; role: "BARISTA" | "ADMIN" }

type Csrf = { headerName: string; token: string };
let csrf: Promise<Csrf> | undefined;

export class ApiError extends Error {
  constructor(readonly status: number, message: string) {
    super(message);
  }
}

export async function api<T>(path: string, method = "GET", body?: unknown): Promise<T> {
  try {
    const headers: Record<string, string> = { Accept: "application/json" };
    if (method !== "GET") {
      csrf ??= fetch("/api/auth/csrf", { credentials: "same-origin", cache: "no-store" }).then(async response => {
        if (!response.ok) throw new ApiError(response.status, "Не удалось подготовить запрос");
        return response.json() as Promise<Csrf>;
      }).catch(error => {
        csrf = undefined;
        throw error;
      });
      const token = await csrf;
      headers[token.headerName] = token.token;
    }
    if (body !== undefined) headers["Content-Type"] = "application/json";
    const response = await fetch(`/api${path}`, {
      method, headers, credentials: "same-origin", cache: "no-store",
      body: body === undefined ? undefined : JSON.stringify(body),
      signal: AbortSignal.timeout(12_000),
    });
    if (!response.ok) {
      const content = await response.json().catch(() => null);
      if (response.status === 403) csrf = undefined;
      const fallback = response.status === 401 ? "Войдите в аккаунт"
        : response.status === 403 ? "Доступ запрещён. Проверьте аккаунт"
        : response.status >= 500 ? "Основная система временно недоступна. Повторите запрос"
        : "Не удалось выполнить действие";
      throw new ApiError(response.status, content?.detail || fallback);
    }
    if (path === "/auth/logout") csrf = undefined;
    return response.status === 204 ? undefined as T : await response.json() as T;
  } catch (error) {
    if (error instanceof ApiError) throw error;
    throw new ApiError(0, "Нет связи с основной системой или истекло время ожидания");
  }
}

export const tiers: Record<Tier, string> = { BRONZE: "Бронза", SILVER: "Серебро", GOLD: "Золото" };
export const sizes: Record<Size, string> = { SMALL: "Малый", MEDIUM: "Средний", LARGE: "Большой", ADDON: "Добавка" };
export const volumes: Record<Size, string> = { SMALL: "200 мл", MEDIUM: "300 мл", LARGE: "400 мл", ADDON: "" };
export const money = (cents: number) => new Intl.NumberFormat("ru-RU", {
  style: "currency", currency: "RUB", minimumFractionDigits: cents % 100 === 0 ? 0 : 2,
}).format(cents / 100);
export const count = (value: number) => new Intl.NumberFormat("ru-RU").format(value);
export const date = (value: string) => new Intl.DateTimeFormat("ru-RU", { day: "numeric", month: "long" }).format(new Date(value));
export const time = (value: string) => new Date(value).toLocaleTimeString("ru-RU", { hour: "2-digit", minute: "2-digit" });
