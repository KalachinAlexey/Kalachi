import { ApiError } from "./api";
import { client, login } from "./client";
import { staff } from "./staff";
import { errorText, escape, root } from "./dom";
import "@fontsource/roboto/latin-400.css";
import "@fontsource/roboto/cyrillic-400.css";
import "@fontsource/roboto/latin-600.css";
import "@fontsource/roboto/cyrillic-600.css";
import "@fontsource/roboto/latin-700.css";
import "@fontsource/roboto/cyrillic-700.css";
import "./styles.css";

const page = location.pathname;
const isStaff = page.startsWith("/barista");

async function start() {
  if (page === "/barista/login") return login(true);
  if (page === "/login") return login();
  root.innerHTML = '<main class="loading" role="status">Загрузка…</main>';
  try {
    if (isStaff) await staff(page);
    else await client(page);
  } catch (error) {
    if (error instanceof ApiError && (error.status === 401 || error.status === 403)) {
      if (page === "/") return login();
      location.replace(isStaff ? "/barista/login" : "/login");
      return;
    }
    const target = root.querySelector("#workspace") ?? root;
    target.innerHTML = `<section class="load-error surface"><h1>Не удалось загрузить страницу</h1>
      <p>${escape(errorText(error))}</p><button class="primary" id="retry">Повторить</button></section>`;
    target.querySelector("#retry")?.addEventListener("click", () => location.reload());
  }
}

void start();
