import { api, money, sizes, tiers, type MenuItem, type Size, type Tier, type Variant } from "./api";
import { click, dialog, errorText, escape, formValue, report, submit } from "./dom";

export async function adminMenu(workspace: HTMLElement) {
  function missingSizes(item: MenuItem): Size[] {
    const allowed: Size[] = item.type === "ADDON" ? ["ADDON"] : ["SMALL", "MEDIUM", "LARGE"];
    return allowed.filter(size => !item.variants.some(variant => variant.size === size));
  }

  async function refresh() {
    const menu = await api<MenuItem[]>("/staff/admin/menu");
    const items = new Map(menu.map(item => [item.id, item]));
    const onSale = (item: MenuItem) => item.available && item.variants.some(variant => variant.available);
    workspace.innerHTML = `<header class="workspace-title"><h1>Меню</h1><p>Администратор / Каталог</p></header>
      <section class="surface admin-table"><div class="section-heading"><h2>Каталог</h2>
      <button class="primary" id="add-menu">Новая позиция</button></div><p class="notice error" data-error hidden></p>
      <div class="table-scroll"><table><thead><tr><th>Название</th><th>Тип</th><th>Варианты</th><th>Доступность</th><th>Действия</th></tr></thead>
      <tbody>${menu.map(item => `<tr><td><strong>${escape(item.name)}</strong><small>${escape(item.description)}</small></td>
      <td>${item.type === "DRINK" ? "Напиток" : "Добавка"}</td>
      <td><div class="admin-variants">${item.variants.map(variant => `
        <button class="secondary compact" data-variant="${variant.id}" data-item="${item.id}">
          ${sizes[variant.size]} · ${money(variant.price)}${variant.available ? "" : " · снят"}
        </button>`).join("") || "<small>Вариантов пока нет</small>"}</div></td>
      <td><span class="chip ${onSale(item) ? "issued" : ""}">${onSale(item) ? "Доступна"
        : item.available ? "Нет вариантов в продаже" : "Снята с продажи"}</span></td>
      <td><div class="actions"><button class="secondary compact" data-edit="${item.id}">Изменить позицию</button>
        ${missingSizes(item).length ? `<button class="secondary compact" data-add-variant="${item.id}">Добавить вариант</button>` : ""}
      </div></td></tr>`).join("") || '<tr><td colspan="5" class="empty">Позиций пока нет</td></tr>'}
      </tbody></table></div></section>`;
    click(workspace, "#add-menu", () => editItem());
    click(workspace, "[data-edit]", button => editItem(items.get(button.dataset.edit ?? "")));
    click(workspace, "[data-add-variant]", button => {
      const item = items.get(button.dataset.addVariant ?? "");
      if (item) editVariant(item);
    });
    click(workspace, "[data-variant]", button => {
      const item = items.get(button.dataset.item ?? "");
      const variant = item?.variants.find(entry => entry.id === button.dataset.variant);
      if (item && variant) editVariant(item, variant);
    });
  }

  function editItem(item?: MenuItem) {
    const modal = dialog(item ? "Редактировать позицию" : "Новая позиция", `<form id="menu-form">
      <label>Название<input name="name" value="${escape(item?.name)}" required></label>
      <label>Описание<textarea name="description" rows="2">${escape(item?.description)}</textarea></label>
      ${item ? "" : `<label>Тип<select name="type">
        <option value="DRINK">Напиток</option><option value="ADDON">Добавка</option></select></label>`}
      <label class="check"><input type="checkbox" name="available" ${item?.available === false ? "" : "checked"}>Позиция доступна</label>
      <p class="notice error" data-error hidden></p><button class="primary">Сохранить позицию</button></form>`);
    submit(modal, "#menu-form", async form => {
      await api(item ? `/staff/admin/menu/${item.id}` : "/staff/admin/menu", item ? "PUT" : "POST", {
        name: formValue(form, "name"), description: formValue(form, "description"),
        type: item?.type ?? formValue(form, "type"), available: new FormData(form).has("available"),
      });
      modal.close();
      await refresh().catch(error => report(workspace, errorText(error)));
    });
  }

  function editVariant(item: MenuItem, variant?: Variant) {
    const modal = dialog(variant ? "Редактировать вариант" : "Новый вариант", `<form id="variant-form">
      <p>${escape(item.name)}${variant ? ` · ${sizes[variant.size]}` : ""}</p>
      ${variant ? "" : `<label>Размер<select name="size" required>
        ${missingSizes(item).map(size => `<option value="${size}">${sizes[size]}</option>`).join("")}</select></label>`}
      <label>Цена, ₽<input name="price" inputmode="decimal" pattern="-?[0-9]+([.,][0-9]{1,2})?" required
        value="${variant ? variant.price / 100 : ""}"></label>
      <label class="check"><input type="checkbox" name="available" ${variant?.available === false ? "" : "checked"}>В продаже</label>
      <p class="notice error" data-error hidden></p><button class="primary">Сохранить вариант</button></form>`);
    submit(modal, "#variant-form", async form => {
      const size = variant?.size ?? formValue(form, "size");
      const price = formValue(form, "price");
      const [rubles = "0", fraction = ""] = price.replace(/^-/, "").replace(",", ".").split(".");
      const cents = BigInt(rubles) * 100n + BigInt(fraction.padEnd(2, "0"));
      await api(`/staff/admin/menu/${item.id}/variants/${size}`, "PUT", {
        price: (price.startsWith("-") ? -cents : cents).toString(),
        available: new FormData(form).has("available"),
      });
      modal.close();
      await refresh().catch(error => report(workspace, errorText(error)));
    });
  }

  await refresh();
}

type Customer = { id: string; name: string; phone: string; active: boolean; tier: Tier };

export async function adminCustomers(workspace: HTMLElement) {
  workspace.innerHTML = `<header class="workspace-title"><h1>Пользователи</h1><p>Администратор / Клиенты</p></header>
    <section class="surface admin-table"><div class="section-heading"><h2>Список пользователей</h2>
      <form id="search-customers" class="search-form"><input type="search" name="search" aria-label="Имя или номер телефона"
      placeholder="Имя или телефон"><button class="secondary">Найти</button></form></div>
      <p class="notice error" data-error hidden role="alert"></p>
      <div class="table-scroll"><table><thead><tr><th>Имя</th><th>Телефон</th><th>Уровень</th><th>Доступ</th><th>Действия</th></tr></thead>
      <tbody id="customers"></tbody></table></div></section>`;
  let search = "";
  async function load() {
    const customers = await api<Customer[]>(`/staff/admin/customers?search=${encodeURIComponent(search)}`);
    const table = workspace.querySelector("#customers")!;
    table.innerHTML = customers.map(customer => `<tr><td><strong>${escape(customer.name)}</strong></td>
      <td>${escape(customer.phone)}</td><td>${tiers[customer.tier]}</td>
      <td><span class="chip ${customer.active ? "issued" : ""}">${customer.active ? "Активен" : "Заблокирован"}</span></td>
      <td><button class="secondary compact" data-user="${customer.id}">${customer.active ? "Заблокировать" : "Разблокировать"}</button></td></tr>`).join("")
      || '<tr><td colspan="5" class="empty">Пользователи не найдены</td></tr>';
    click(table, "[data-user]", button => {
      const customer = customers.find(person => person.id === button.dataset.user);
      if (!customer) return;
      const action = customer.active ? "Заблокировать" : "Разблокировать";
      const modal = dialog(`${action} доступ?`, `<form id="confirm-user">
        <p>${escape(customer.name)} · ${escape(customer.phone)}</p><p class="notice error" data-error hidden></p>
        <button class="${customer.active ? "danger" : "primary"}">${action}</button></form>`);
      submit(modal, "#confirm-user", async () => {
        await api(`/staff/admin/customers/${customer.id}`, "PUT", { active: !customer.active });
        modal.close();
        await load().catch(error => report(workspace, errorText(error)));
      });
    });
  }
  submit(workspace, "#search-customers", async form => {
    search = formValue(form, "search");
    report(workspace, "");
    try { await load(); } catch (error) { report(workspace, errorText(error)); }
  });
  await load();
}
