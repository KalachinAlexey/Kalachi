export interface OrderReference {
  id: string;
  createdAt: string;
}

function fractionalSeconds(instant: string): string {
  return (instant.match(/\.(\d+)Z$/)?.[1] ?? "").padEnd(9, "0");
}

export function orderNumbers(references: OrderReference[]): Map<string, number> {
  const sorted = [...references].sort((a, b) => {
    const milliseconds = Date.parse(a.createdAt) - Date.parse(b.createdAt);
    if (milliseconds) return milliseconds;

    const fraction = fractionalSeconds(a.createdAt).localeCompare(fractionalSeconds(b.createdAt));
    return fraction || a.id.localeCompare(b.id);
  });
  return new Map(sorted.map(({ id }, position) => [id, position + 1]));
}
