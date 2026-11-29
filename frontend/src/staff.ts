import { orderNumbers, type OrderReference } from "./orderNumbers";
import {
  api, ApiError, count, money, sizes, tiers, time, volumes,
  type Basket, type Guest, type Line, type MenuItem, type Order, type Quote,
  type RewardSelection, type Variant, type Workplace,
} from "./api";
import { brandMark } from "./brand";
import { logout } from "./client";
import { click, dialog, errorText, escape, formValue, icon, readStorage, report, root, submit, writeStorage } from "./dom";
import { adminCustomers, adminMenu } from "./admin";

export async function staff(page: string) {
  const workplace = await api<Workplace>("/staff/workplace");
  const nav = (url: string, text: string) =>
    `<a href="${url}" class="${page === url ? "selected" : ""}" ${page === url ? 'aria-current="page"' : ""}>${text}</a>`;
  root.innerHTML = `<div class="business">
    <aside class="sidebar"><div class="brand">${brandMark()}<div><strong>Калачи</strong><small>Рабочее место</small></div></div>
      <nav><span>Касса</span>${nav("/barista", "Новый заказ")}
        <span>Бариста</span>${nav("/barista/queue", "Очередь заказов")}
        ${workplace.role === "ADMIN" ? `<span>Администратор</span>${nav("/barista/menu", "Меню")}${nav("/barista/customers", "Пользователи")}` : ""}
      </nav>
      <div class="staff-meta"><strong>${escape(workplace.address)}</strong><small>${escape(workplace.login)}</small>
        <button class="text-link" id="logout">Выйти</button></div>
    </aside><main id="workspace" class="workspace"></main></div>`;
  logout("/barista/login", () => writeStorage(sessionStorage, cashierKey(workplace), undefined));
  const workspace = root.querySelector<HTMLElement>("#workspace")!;
  if (page === "/barista/queue") return queue(workspace, workplace);
  if (page === "/barista/menu" && workplace.role === "ADMIN") return adminMenu(workspace);
  if (page === "/barista/customers" && workplace.role === "ADMIN") return adminCustomers(workspace);
  if (page !== "/barista") {
    workspace.innerHTML = '<h1>Доступ ограничен</h1><a class="text-link" href="/barista">Вернуться к кассе</a>';
    return;
  }
  await new Cashier(workspace, workplace).start();
}

function guestNameKey(storeId: string, orderId: string): string {
  return `kalachi:guest:${storeId}:${orderId}`;
}

function orderGuestName(order: Order): string {
  return order.customerName ?? readStorage<string>(localStorage, guestNameKey(order.storeId, order.id)) ?? "Гость";
}

function cashierKey(workplace: Workplace): string {
  return `kalachi:pilot-cart:${workplace.storeId}:${workplace.login}`;
}

type CartLine = Line & { menuItemId?: string; name: string; size: Variant["size"] };
type Snapshot = {
  draftId: string; lines: CartLine[]; guestName: string; points: number; pending?: boolean;
  guest?: Guest; reward?: RewardSelection;
};

class Cashier {
  private readonly key: string;
  private readonly storeId: string;
  private snapshot: Snapshot;
  private menu: MenuItem[] = [];
  private tab: "DRINK" | "ADDON" = "DRINK";
  private quote?: Quote;
  private confirmed?: Order;
  private confirmedNumber?: number;
  private message = "";
  private busy = false;
  private unavailable = false;
  private menuWarning = false;

  constructor(private readonly workspace: HTMLElement, workplace: Workplace) {
    this.storeId = workplace.storeId;
    this.key = cashierKey(workplace);
    this.snapshot = readStorage<Snapshot>(sessionStorage, this.key) ?? Cashier.newSnapshot();
    if (!this.snapshot.guest) this.clearGuest();
  }

  private static newSnapshot(): Snapshot {
    return { draftId: crypto.randomUUID(), lines: [], guestName: "", points: 0 };
  }

  async start() {
    this.render();
    if (this.snapshot.pending) {
      this.message = "Заказ не подтверждён. Проверьте, появился ли он в очереди.";
      this.render();
      return;
    }
    await this.load();
  }

  private async load() {
    this.unavailable = false;
    await this.run(async () => {
      this.menu = await api<MenuItem[]>("/staff/menu");
      if (this.snapshot.lines.length || this.snapshot.guest) await this.recalculate();
    });
  }

  private clearGuest() {
    delete this.snapshot.guest;
    delete this.snapshot.reward;
    this.snapshot.points = 0;
  }

  private save() {
    writeStorage(sessionStorage, this.key, this.snapshot);
  }

  private basket(): Basket {
    return {
      lines: this.snapshot.lines.map(({ variantId, quantity, unitPrice }) => ({ variantId, quantity, unitPrice })),
      points: this.snapshot.points, customerId: this.snapshot.guest?.id,
      favoriteId: this.snapshot.guest?.favoriteId, rewardVariantId: this.snapshot.reward?.variantId,
    };
  }

  private async recalculate() {
    this.quote = undefined;
    this.save();
    try {
      const quote = await api<Quote>("/staff/orders/quote", "POST", this.basket());
      this.snapshot.points = quote.points;
      this.quote = quote;
      this.menuWarning = false;
    } catch (error) {
      this.menuWarning = error instanceof ApiError && error.status === 409;
      throw error;
    }
  }

  private async run(action: () => Promise<void>) {
    if (this.busy) return;
    this.busy = true;
    this.message = "";
    this.render();
    try {
      await action();
    } catch (error) {
      this.message = errorText(error);
      this.unavailable = error instanceof ApiError && (error.status === 0 || error.status >= 500);
    } finally {
      this.busy = false;
      this.save();
      this.render();
    }
  }

  private render() {
    const frozen = this.busy || !!this.snapshot.pending;
    const guest = this.snapshot.guest;
    const selected = this.menu.filter(item => item.type === this.tab);
    const controls = frozen ? "disabled" : "";
    const quote = this.quote;
    const rows = this.snapshot.lines.map(line => `
      <div class="cart-line"><div><strong>${escape(line.name)}</strong>
      <small>${sizes[line.size]}${volumes[line.size] ? ` · ${volumes[line.size]}` : ""}
      ${line.menuItemId && line.menuItemId === guest?.favoriteId ? " · Любимый напиток" : ""}</small></div>
      <b>${money(line.unitPrice * line.quantity)}</b>
      <div class="stepper"><button type="button" class="secondary" aria-label="Уменьшить количество" data-quantity="${line.variantId}" data-delta="-1" ${controls}>−</button>
      <span>${line.quantity}</span><button type="button" class="secondary" aria-label="Увеличить количество" data-quantity="${line.variantId}" data-delta="1" ${controls}>+</button></div></div>`).join("");
    const reward = this.snapshot.reward;

    this.workspace.innerHTML = `<header class="workspace-title"><h1>Новый заказ</h1><p>Касса / Оформление заказа</p></header>
      ${this.confirmed ? `<div class="confirmation" role="status"><strong>Заказ${this.confirmedNumber === undefined ? "" : ` №${this.confirmedNumber}`} принят</strong>
      <span>${money(this.confirmed.total)} · ${escape(orderGuestName(this.confirmed))}</span><a href="/barista/queue">Открыть очередь →</a></div>` : ""}
      <p class="notice error" role="alert" ${this.message ? "" : "hidden"}>${escape(this.message)}</p>
      <div class="checkout-layout"><div class="checkout-main">
        <section class="surface guest"><h2>Карта гостя</h2>
        ${guest ? `<div class="guest-row"><div><strong>${escape(guest.name)} · ${escape(guest.phone)}</strong>
          <p>Доступно ${count(guest.balance)} калачиков</p></div>
          <span class="chip">${tiers[guest.tier]}</span><button class="secondary" id="detach" ${controls}>Сменить</button></div>`
        : `<p>Найдите карту гостя или оформите заказ по имени</p><div class="actions">
          <button class="secondary" id="phone" ${controls}>По номеру телефона</button>
          <button class="quiet" id="guest-name" ${controls}>${this.snapshot.guestName ? escape(this.snapshot.guestName) : "Без карты"}</button></div>`}
        </section>
        <section class="surface catalog"><div class="section-heading"><h2>Меню</h2>
        ${this.menuWarning || this.unavailable ? `<button class="secondary" id="reload-menu" ${controls}>Обновить меню</button>` : ""}</div>
        <div class="tabs" aria-label="Категория меню">
        <button class="${this.tab === "DRINK" ? "tab selected" : "tab"}" data-tab="DRINK" ${controls}>Кофе</button>
        <button class="${this.tab === "ADDON" ? "tab selected" : "tab"}" data-tab="ADDON" ${controls}>Добавки</button></div>
        <div class="catalog-grid">${selected.map(item => `<article class="menu-card"><h3>${escape(item.name)}</h3>
          <p>${escape(item.description)}</p><div><strong>${item.variants.length > 1 ? "от " : ""}${money(Math.min(...item.variants.map(v => v.price)))}</strong>
          <button class="secondary compact" data-menu="${item.id}" ${controls}>Выбрать</button></div></article>`).join("") ||
          `<p class="empty">${this.busy ? "Загрузка…" : "В этой категории пока нет позиций"}</p>`}</div>
        ${guest?.rewardAvailable && !this.snapshot.reward
          ? `<div class="reward-callout"><div><strong>Бесплатный кофе доступен</strong><small>Куплено 5 подходящих напитков</small></div>
             <button class="secondary" id="reward" ${controls}>Добавить случайный кофе</button></div>`
          : reward ? `<div class="reward-callout"><div><strong>${escape(reward.name)} добавлен в заказ</strong><small>Бесплатный напиток</small></div>
             <button class="quiet" id="remove-reward" ${controls}>Убрать</button></div>` : ""}
        </section></div>
        <section class="surface order-summary"><h2>Заказ</h2>
        <div class="order-rows">${rows || '<p class="empty">Добавьте позиции из меню</p>'}
        ${reward ? `<div class="cart-line"><strong>${escape(reward.name)} · ${sizes.SMALL.toLowerCase()}</strong><b>0 ₽</b></div>` : ""}
        ${quote?.discount ? `<div class="summary-line"><span>Любимый кофе −10%</span><b>−${money(quote.discount)}</b></div>` : ""}</div>
        ${guest ? `<section class="points"><h3>Оплата калачиками</h3>
          <p>Доступно ${count(guest.balance)} · 1 калачик = 1 ₽</p>
          <form id="points-form"><label>Списать<input name="points" type="number" min="0" max="${quote?.maxPoints ?? 0}"
            step="1" required value="${this.snapshot.points}" ${controls}></label>
            <button class="secondary compact" ${controls || (!quote ? "disabled" : "")}>Применить</button>
            <p class="notice error" data-error hidden></p></form>
            <button class="text-link" id="all-points" ${controls || (!quote?.maxPoints ? "disabled" : "")}>Списать всё</button>
          <p>Начисление после выдачи · ${count(quote?.expectedPoints ?? 0)} калачиков</p></section>` : ""}
        <div class="order-footer"><div class="summary-line total"><span>К оплате</span><strong>${quote
          ? money(quote.total) : "—"}</strong></div>
          <button class="primary wide" id="checkout" ${this.busy || (!this.snapshot.pending && !quote?.items.length) ? "disabled" : ""}>
          ${this.snapshot.pending ? "Проверить заказ" : "Оформить заказ"}</button></div></section></div>`;
    this.bind();
  }

  private bind() {
    click(this.workspace, "[data-tab]", button => {
      this.tab = button.dataset.tab === "ADDON" ? "ADDON" : "DRINK";
      this.render();
    });
    click(this.workspace, "[data-menu]", button => this.variantDialog(this.menu.find(item => item.id === button.dataset.menu)));
    click(this.workspace, "[data-quantity]", button => {
      void this.run(async () => {
        const line = this.snapshot.lines.find(item => item.variantId === button.dataset.quantity);
        if (!line) return;
        line.quantity = Math.min(99, line.quantity + Number(button.dataset.delta));
        if (line.quantity < 1) this.snapshot.lines = this.snapshot.lines.filter(item => item !== line);
        await this.recalculate();
      });
    });
    click(this.workspace, "#phone", () => this.lookup());
    click(this.workspace, "#guest-name", () => this.nameDialog());
    click(this.workspace, "#detach", () => {
      void this.run(async () => {
        this.clearGuest();
        await this.recalculate();
      });
    });
    click(this.workspace, "#reward", () => {
      void this.run(async () => {
        this.snapshot.reward = await api<RewardSelection>("/staff/rewards", "POST",
          { customerId: this.snapshot.guest?.id });
        await this.recalculate();
      });
    });
    click(this.workspace, "#remove-reward", () => {
      void this.run(async () => {
        delete this.snapshot.reward;
        await this.recalculate();
      });
    });
    click(this.workspace, "#reload-menu", () => {
      void this.run(async () => {
        this.menu = await api<MenuItem[]>("/staff/menu");
        const variants = new Map(this.menu.flatMap(item =>
          item.variants.map(variant => [variant.id, { item, variant }] as const)));
        this.snapshot.lines = this.snapshot.lines.flatMap(line => {
          const match = variants.get(line.variantId);
          return match ? [{ ...line, menuItemId: match.item.id, name: match.item.name, unitPrice: match.variant.price }] : [];
        });
        this.unavailable = false;
        await this.recalculate();
        this.message = "Меню обновлено. Проверьте состав и сумму заказа.";
      });
    });
    submit(this.workspace, "#points-form", async form => {
      await this.run(async () => {
        this.snapshot.points = Number(formValue(form, "points"));
        await this.recalculate();
      });
    });
    click(this.workspace, "#all-points", () => {
      void this.run(async () => {
        this.snapshot.points = this.quote?.maxPoints ?? 0;
        await this.recalculate();
      });
    });
    click(this.workspace, "#checkout", () => { void this.checkout(); });
  }

  private variantDialog(item?: MenuItem) {
    if (!item) return;
    const modal = dialog(item.name, `<form id="choose-variant"><p>${escape(item.description)}</p>
      <div class="choice-group">${item.variants.map((variant, index) => `<label class="drink-choice">
      <span><strong>${sizes[variant.size]}</strong><small>${volumes[variant.size]}</small></span><b>${money(variant.price)}</b>
      <input type="radio" name="variant" value="${variant.id}" ${index === 0 ? "checked" : ""} required></label>`).join("")}</div>
      <label>Количество<input type="number" name="quantity" value="1" min="1" max="99" required></label>
      <p class="notice error" data-error hidden></p><button class="primary">Добавить в заказ</button></form>`);
    submit(modal, "#choose-variant", async form => {
      const variant = item.variants.find(v => v.id === formValue(form, "variant"));
      if (!variant) return;
      const qty = Number(formValue(form, "quantity"));
      modal.close();
      await this.run(async () => {
        const line = this.snapshot.lines.find(existing => existing.variantId === variant.id);
        if (line) {
          line.quantity = Math.min(99, line.quantity + qty);
          line.menuItemId = item.id;
        } else {
          this.snapshot.lines.push({
            variantId: variant.id, menuItemId: item.id, quantity: qty, unitPrice: variant.price, name: item.name, size: variant.size,
          });
        }
        await this.recalculate();
      });
    });
  }

  private nameDialog() {
    const modal = dialog("Заказ без карты", `<form id="guest-form">
      <label>Имя гостя<input name="name" value="${escape(this.snapshot.guestName)}" placeholder="Гость"></label>
      <p class="notice error" data-error hidden></p><button class="primary">Сохранить</button></form>`);
    submit(modal, "#guest-form", async form => {
      this.snapshot.guestName = formValue(form, "name");
      this.save();
      modal.close();
      this.render();
    });
  }

  private lookup() {
    const modal = dialog("Найти карту гостя", `<form id="lookup"><label>Номер телефона
      <input name="value" type="tel" placeholder="+7 900 000-00-00" autocomplete="tel" required></label>
      <p class="notice error" data-error hidden></p><button class="primary">Найти карту</button></form>`);
    submit(modal, "#lookup", async form => {
      const guest = await api<Guest>("/staff/guests/phone", "POST", { value: formValue(form, "value") });
      if (!modal.open) return;
      modal.close();
      await this.run(async () => {
        this.clearGuest();
        this.snapshot.guest = guest;
        await this.recalculate();
      });
    });
  }

  private async checkout() {
    await this.run(async () => {
      const id = this.snapshot.draftId;
      if (this.snapshot.pending) {
        try {
          await this.confirm(await api<Order>(`/staff/orders/${id}`));
        } catch (error) {
          if (!(error instanceof ApiError) || error.status !== 404) throw error;
          await this.reopenDraft();
          this.message = "Заказ пока не найден. Проверьте корзину перед оформлением.";
        }
        return;
      }
      if (!this.quote) return;
      const checkout = { basket: this.basket(), expectedTotal: this.quote.total };
      const guestName = this.snapshot.guest ? undefined : this.snapshot.guestName.trim() || undefined;
      writeStorage(localStorage, guestNameKey(this.storeId, id), guestName);
      this.snapshot.pending = true;
      this.save();
      let order: Order;
      try {
        order = await api<Order>(`/staff/orders/${id}/checkout`, "POST", checkout);
      } catch (error) {
        if (error instanceof ApiError && (error.status === 404 || error.status === 409)) {
          try {
            order = await api<Order>(`/staff/orders/${id}`);
          } catch (lookupError) {
            if (!(lookupError instanceof ApiError) || lookupError.status !== 404) throw lookupError;
            await this.reopenDraft().catch(() => undefined);
            throw error;
          }
        } else {
          if (error instanceof ApiError && [400, 401, 403].includes(error.status)) delete this.snapshot.pending;
          throw error;
        }
      }
      await this.confirm(order);
    });
  }

  private async reopenDraft() {
    delete this.snapshot.pending;
    await this.recalculate();
  }

  private async confirm(order: Order) {
    this.confirmed = order;
    this.confirmedNumber = undefined;
    this.snapshot = Cashier.newSnapshot();
    this.quote = undefined;
    this.save();
    const index = await api<OrderReference[]>("/staff/orders/index");
    this.confirmedNumber = orderNumbers(index).get(order.id);
  }
}

type Terminal = Exclude<Order["status"], "CREATED">;

async function queue(workspace: HTMLElement, workplace: Workplace) {
  const scope = `kalachi:queue:${workplace.storeId}:`;
  const prepareKey = (id: string) => `${scope}preparing:${id}`;
  const inProgress = new Set<string>();
  let orders: Order[] = [];
  let numbers = new Map<string, number>();
  let error = "";
  let waiting = true;
  let updating = false;
  let connectionLost = false;

  function card(order: Order) {
    const preparing = readStorage<boolean>(localStorage, prepareKey(order.id)) === true;
    const number = numbers.get(order.id);
    const disabled = inProgress.has(order.id) ? "disabled" : "";
    const status = order.status === "ISSUED" ? "Выдан" : order.status === "CANCELLED" ? "Отменён"
      : preparing ? "Готовится" : "Принят";
    return `<article class="queue-card"><header><h3>${number === undefined ? "" : `№${number} · `}${escape(orderGuestName(order))}</h3>
      <time>${time(order.createdAt)}</time></header><ul>${order.items.map(line =>
      `<li>${line.quantity} × ${escape(line.name)}${line.size === "ADDON" ? "" : ` · ${sizes[line.size].toLowerCase()}`}${line.reward ? " · бесплатно" : ""}</li>`).join("")}</ul>
      <span class="chip ${order.status === "ISSUED" ? "issued" : ""}">${status}</span>
      ${order.status === "CREATED" ? `<div class="actions">${preparing
        ? `<button data-close="${order.id}" data-status="ISSUED" class="primary" ${disabled}>Выдать</button>`
        : `<button data-prepare="${order.id}" class="primary" ${disabled}>Начать готовить</button>`}
        <button data-close="${order.id}" data-status="CANCELLED" class="quiet" ${disabled}>Отменить</button></div>` : ""}
    </article>`;
  }

  function render() {
    const open = orders.filter(order => order.status === "CREATED");
    const columns = [
      ["Новые", open.filter(o => !readStorage<boolean>(localStorage, prepareKey(o.id)))],
      ["Готовятся", open.filter(o => !!readStorage<boolean>(localStorage, prepareKey(o.id)))],
      ["Выданы", orders.filter(o => o.status === "ISSUED")],
    ] as const;
    const cancelled = orders.filter(o => o.status === "CANCELLED");
    workspace.innerHTML = `<header class="workspace-title"><h1>Очередь заказов</h1><p>Бариста / Заказы кофейни</p></header>
      <p class="notice error" role="alert" ${error ? "" : "hidden"}>${escape(error)}</p>
      <div class="queue">${columns.map(([label, list]) => `<section class="queue-column">
        <div class="section-heading"><h2>${label}</h2><span class="chip">${list.length}</span></div>
        ${list.length ? list.map(card).join("") : `<p class="empty">${waiting ? "Загрузка…" : "Заказов пока нет"}</p>`}</section>`).join("")}</div>
      ${cancelled.length ? `<details class="cancelled-orders"><summary>Отменённые заказы · ${cancelled.length}</summary>
        <div class="cancelled-list">${cancelled.map(card).join("")}</div></details>` : ""}`;
    click(workspace, "[data-prepare]", button => {
      writeStorage(localStorage, prepareKey(button.dataset.prepare!), true);
      render();
    });
    click(workspace, "[data-close]", button => {
      const id = button.dataset.close!;
      const status = button.dataset.status as Terminal;
      if (status === "CANCELLED") {
        const modal = dialog("Отменить заказ?", `<div class="actions"><button class="danger" id="confirm-cancel">Отменить заказ</button>
          <button class="secondary" data-dismiss>Оставить заказ</button></div>`);
        click(modal, "#confirm-cancel", () => { modal.close(); void close(id, status); });
      } else void close(id, status);
    });
  }

  async function refresh() {
    if (updating || inProgress.size) return;
    updating = true;
    try {
      const result = await api<Order[]>("/staff/orders");
      const nextNumbers = orderNumbers(await api<OrderReference[]>("/staff/orders/index"));
      const numberingChanged = result.some(order => numbers.get(order.id) !== nextNumbers.get(order.id));
      numbers = nextNumbers;
      for (const order of result) {
        if (order.status !== "CREATED") {
          writeStorage(localStorage, prepareKey(order.id));
        }
      }
      if (connectionLost) error = "";
      if (waiting || connectionLost || numberingChanged || JSON.stringify(orders) !== JSON.stringify(result)) {
        orders = result;
        waiting = false;
        connectionLost = false;
        render();
      }
    } catch (failure) {
      waiting = false;
      connectionLost = true;
      error = errorText(failure);
      render();
    } finally {
      updating = false;
    }
  }

  async function close(id: string, status: Terminal) {
    if (inProgress.has(id)) return;
    inProgress.add(id);
    error = "";
    render();
    try {
      const result = await api<Order>(`/staff/orders/${id}/close`, "POST", { status });
      orders = orders.map(order => order.id === id ? result : order);
      writeStorage(localStorage, prepareKey(id));
    } catch (failure) {
      if (failure instanceof ApiError && [400, 404, 409].includes(failure.status)) {
        error = failure.message;
      } else {
        error = `Действие не подтверждено. ${errorText(failure)}`;
      }
    } finally {
      inProgress.delete(id);
      render();
      await refresh();
    }
  }

  render();
  await refresh();
  window.setInterval(() => { if (!document.hidden && !document.querySelector("dialog[open]")) void refresh(); }, 4000);
  window.addEventListener("online", () => { error = ""; render(); void refresh(); });
  window.addEventListener("storage", event => { if (event.key?.startsWith(scope)) render(); });
}
