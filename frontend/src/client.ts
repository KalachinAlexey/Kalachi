import { api, count, date, type MemberCard, type MenuItem } from "./api";
import { brandMark } from "./brand";
import { click, errorText, escape, formValue, icon, report, root, submit } from "./dom";

type Operation = { date: string; points: number; reason: string };
const reasons: Record<string, string> = {
  ORDER: "Начисление за заказ",
  REDEMPTION: "Оплата калачиками",
  CANCELLATION_REFUND: "Возврат при отмене",
  NEW_FRIEND: "Первый заказ друга",
  FRIEND_ORDER: "Бонус за заказ друга",
};

const clientHeader = (action = "") => `<header class="client-header">
  <div class="brand">${brandMark("client")}<div><strong>Калачи</strong><small>Кофейня</small></div></div>${action}
</header>`;

function render(content: string) {
  root.innerHTML = `<main class="client-wrap">${content}</main>`;
}

export function login(staff = false) {
  const title = staff ? "Вход в рабочее место" : "Вход по телефону";
  render(`${clientHeader()}<section class="surface login-card"><h1>${title}</h1>${staff
    ? `<form id="staff-login"><label>Логин<input name="login" autocomplete="username" required></label>
       <label>Пароль<input name="password" type="password" autocomplete="current-password" required></label>
       <p class="notice error" data-error hidden></p><button class="primary">Войти</button></form>`
    : `<form id="phone-login"><label>Номер телефона<input name="phone" type="tel" placeholder="+7 900 000-00-00"
       autocomplete="tel" required></label><p class="notice error" data-error hidden></p>
       <button class="primary">Получить код</button></form><div id="verify-slot"></div>`}
    <a class="text-link login-switch" href="${staff ? "/login" : "/barista/login"}">${staff ? "Вход для гостей" : "Вход в рабочее место"}</a></section>`);

  submit(root, "#staff-login", async form => {
    await api("/auth/staff", "POST", { login: formValue(form, "login"), password: formValue(form, "password") });
    location.assign("/barista");
  });
  submit(root, "#phone-login", async form => {
    const phone = formValue(form, "phone");
    const { code, registrationRequired } = await api<{ code: string; registrationRequired: boolean }>("/auth/code", "POST", { phone });
    const slot = root.querySelector("#verify-slot")!;
    slot.innerHTML = `<p class="notice demo-code">Тестовый код <strong>${escape(code)}</strong></p>
      <form id="verify"><label>Код из шести цифр
        <input name="code" inputmode="numeric" autocomplete="one-time-code" pattern="[0-9]{6}" maxlength="6" required></label>
        ${registrationRequired ? '<label>Имя или псевдоним<input name="name" autocomplete="given-name" required></label>' : ""}
        <p class="notice error" data-error hidden></p><button class="primary">Подтвердить</button></form>`;
    slot.querySelector("input")?.focus();
    submit(slot, "#verify", async verify => {
      await api("/auth/verify", "POST", {
        phone, code: formValue(verify, "code"), name: registrationRequired ? formValue(verify, "name") : undefined,
      });
      location.assign("/card");
    });
  });
}

export async function client(page: string) {
  const card = await api<MemberCard>("/customer/card");
  if (page === "/history") return history(card);
  if (page === "/favorite") return favorite(card);

  const tier = card.tier.toLowerCase();
  const percentIcon = icon("cup", 15);
  const historyButton = `<a class="pill secondary" href="/history">${icon("history")}История</a>`;
  render(`${clientHeader(historyButton)}
    <section class="balance ${tier}">
      <img class="beans" src="/assets/beans-${tier}.svg" width="173" height="127" alt="">
      <div class="balance-body"><span>Ваши калачики</span><strong>${count(card.balance)}</strong>
      <span class="balance-rate">1 калачик = 1 ₽</span><span class="tier-chip">${percentIcon}${card.percent}% калачиками</span></div>
    </section>
    <section class="surface loyalty-card"><h1>Карта лояльности</h1>
      <p>Назовите бариста номер, по которому вы вошли</p>
    </section>
    <a class="favorite-link" href="/favorite"><span class="favorite-icon">${icon("cup")}</span>
      <div><small>Любимый кофе</small><strong>${escape(card.favorite ?? "Выбрать напиток")}</strong>
      <span>−10% на любой размер</span></div><span class="arrow-circle">${icon("arrow")}</span></a>
    ${new URLSearchParams(location.search).has("saved") ? '<p class="toast" role="status">Любимый кофе сохранён</p>' : ""}
    <section class="surface rewards"><h2>Бесплатный кофе</h2>
      <progress max="5" value="${Math.min(card.rewardProgress, 5)}">${Math.min(card.rewardProgress, 5)} из 5</progress>
      <p>${card.rewardAvailable ? "Бесплатный кофе доступен. Назовите номер телефона бариста." : `${card.rewardProgress} из 5 напитков среднего размера или больше`}</p></section>
    <button class="text-link logout" id="logout">Выйти</button>`);
  logout("/login");
}

async function history(card: MemberCard) {
  render(`${clientHeader('<a class="pill secondary" href="/card">← К карте</a>')}
    <h1 class="client-title">История калачиков</h1>
    <div class="history-balance"><span>Текущий баланс</span><strong>${count(card.balance)}</strong></div>
    <h2 class="section-title">Операции</h2><div id="operations"></div>
    <p class="notice error" data-error hidden></p><button class="secondary" id="history-more" hidden>Показать ещё</button>`);
  let page = 0;
  const button = root.querySelector<HTMLButtonElement>("#history-more")!;
  async function load() {
    button.disabled = true;
    try {
      const operations = await api<Operation[]>(`/customer/history?page=${page}`);
      const list = root.querySelector("#operations")!;
      if (page === 0 && !operations.length) list.innerHTML = "<p class='empty'>Операций пока нет</p>";
      list.insertAdjacentHTML("beforeend", operations.map(op => `<div class="operation">
        <span class="operation-mark">${op.points > 0 ? "+" : "−"}</span>
        <div><strong>${escape(reasons[op.reason] ?? "Операция")}</strong><small>${date(op.date)}</small></div>
        <b class="${op.points > 0 ? "positive" : ""}">${op.points > 0 ? "+" : "−"}${count(Math.abs(op.points))}</b></div>`).join(""));
      page++;
      button.hidden = operations.length < 30;
    } catch (error) {
      report(root, errorText(error));
      button.hidden = false;
    } finally {
      button.disabled = false;
    }
  }
  button.addEventListener("click", load);
  await load();
}

async function favorite(card: MemberCard) {
  const drinks = await api<MenuItem[]>("/customer/menu");
  render(`${clientHeader('<a class="pill secondary" href="/card">← К карте</a>')}
    <h1 class="client-title">Любимый кофе</h1><div class="discount-banner"><strong>−10%</strong>
      <div><b>На любимый напиток</b><small>Скидка на любой размер</small></div></div>
    <form id="favorite-form"><h2 class="section-title">Выберите напиток</h2>
    ${drinks.map(drink => `<label class="drink-choice">${icon("cup")}<span><strong>${escape(drink.name)}</strong>
      <small>${escape(drink.description)}</small></span><input type="radio" name="favorite" value="${escape(drink.id)}"
      ${drink.id === card.favoriteId ? "checked" : ""} required></label>`).join("") || '<p class="empty">В меню пока нет напитков</p>'}
    <p class="notice error" data-error hidden></p>
    ${drinks.length ? '<button class="primary wide">Сохранить выбор</button>' : ""}</form>`);
  submit(root, "#favorite-form", async form => {
    await api("/customer/favorite", "PUT", { id: formValue(form, "favorite") });
    location.assign("/card?saved=1");
  });
}

export function logout(destination: string, clearState?: () => void) {
  click(root, "#logout", async button => {
    try {
      await api("/auth/logout", "POST");
      clearState?.();
      location.assign(destination);
    } catch (error) {
      button.textContent = errorText(error);
    }
  });
}
