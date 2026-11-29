export const root = document.querySelector<HTMLDivElement>("#app")!;

export function escape(value: unknown): string {
  const chars: Record<string, string> = { "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;" };
  return String(value ?? "").replace(/[&<>"']/g, char => chars[char] ?? char);
}

export function icon(name: "cup" | "history" | "arrow", size = name === "cup" ? 26 : 18) {
  return `<img class="icon" src="/assets/${name}.svg" alt="" width="${size}" height="${size}">`;
}

export function report(target: ParentNode, text: string) {
  const output = target.querySelector<HTMLElement>("[data-error]");
  if (output) {
    output.textContent = text;
    output.hidden = !text;
  }
}

export function errorText(error: unknown): string {
  return error instanceof Error ? error.message : "Произошла ошибка";
}

export function formValue(form: HTMLFormElement, name: string): string {
  return String(new FormData(form).get(name) ?? "");
}

export function submit(target: ParentNode, selector: string, run: (form: HTMLFormElement) => Promise<void>) {
  const form = target.querySelector<HTMLFormElement>(selector);
  form?.addEventListener("submit", async event => {
    event.preventDefault();
    if (form.dataset.pending) return;
    form.dataset.pending = "1";
    const primary = form.querySelector<HTMLButtonElement>('button[type="submit"], button:not([type])');
    if (primary) primary.disabled = true;
    report(form, "");
    try {
      await run(form);
    } catch (error) {
      report(form, errorText(error));
    } finally {
      delete form.dataset.pending;
      if (primary) primary.disabled = false;
    }
  });
}

export function click(target: ParentNode, selector: string, run: (button: HTMLElement) => void) {
  target.querySelectorAll<HTMLElement>(selector).forEach(button => button.addEventListener("click", () => run(button)));
}

export function dialog(title: string, content: string, onClose?: () => void): HTMLDialogElement {
  const element = document.createElement("dialog");
  element.className = "dialog";
  element.innerHTML = `<div class="dialog-heading"><h2>${escape(title)}</h2><button type="button" class="quiet icon-button" aria-label="Закрыть" data-dismiss>×</button></div>${content}`;
  document.body.append(element);
  click(element, "[data-dismiss]", () => element.close());
  element.addEventListener("close", () => {
    onClose?.();
    element.remove();
  }, { once: true });
  element.showModal();
  return element;
}

export function readStorage<T>(storage: Storage, key: string): T | undefined {
  try {
    const value = storage.getItem(key);
    return value === null ? undefined : JSON.parse(value) as T;
  } catch {
    return undefined;
  }
}

export function writeStorage(storage: Storage, key: string, value?: unknown) {
  try {
    if (value === undefined) storage.removeItem(key);
    else storage.setItem(key, JSON.stringify(value));
  } catch {
    // The interface continues working during the current page session.
  }
}
