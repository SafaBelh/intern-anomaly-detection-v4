import { html, nothing } from "lit";
import { AnomalyWidgetBase } from "../core/AnomalyWidgetBase.js";
import { normalizeAlert, normalizePage } from "../shared/adapters.js";
import { formatCurrency, labelForStatus } from "../shared/formatters.js";

// Sample rows shown in the studio preview (preview=true) so theme/layout changes are visible
// without a live ERP JWT. Never used against a real tenant — the live widget fetches /alerts.
const PREVIEW_ALERTS = [
  { label: "Facture INV-2048 · Nord IT Services", type: "Montant", date: "2024-06-14", status: "PENDING", amount: 18240, score: 88 },
  { label: "Facture INV-2039 · Est Tech Solutions", type: "Montant", date: "2024-06-12", status: "PENDING", amount: 9450, score: 73 },
  { label: "Facture INV-2027 · Sud-Ouest Logistique", type: "Rythme", date: "2024-06-09", status: "CONFIRMED", amount: 3100, score: 61 },
];

export class AlertsWidget extends AnomalyWidgetBase {
  static properties = {
    ...AnomalyWidgetBase.properties,
    statusFilter: { type: String, attribute: "status-filter" },
    refreshKey: { type: Number, attribute: "refresh-key" },
    page: { state: true },
    loadingMore: { state: true },
  };

  constructor() {
    super("AnomalyIQ alerts");
    this.statusFilter = "PENDING";
    this.refreshKey = 0;
    this.page = null;
    this.pageNum = 0;
    this.loadingMore = false;
  }

  updated(changed) {
    if (changed.has("statusFilter") || changed.has("refreshKey")) this.load();
  }

  async loadData() {
    if (this.preview) return;
    if (!this.token) {
      this.error = "Missing ERP-signed widget JWT.";
      return;
    }
    this.loading = true;
    this.error = "";
    this.pageNum = 0;
    const params = new URLSearchParams({ page: "0", size: "25" });
    if (this.statusFilter) params.set("status", this.statusFilter);
    try {
      this.page = normalizePage(await this.apiFetch(`/alerts?${params}`), normalizeAlert);
    } catch (error) {
      this.error = error instanceof Error ? error.message : "Unable to load alerts.";
    } finally {
      this.loading = false;
    }
  }

  async loadMore() {
    const total = this.page?.total ?? 0;
    const current = this.page?.items?.length ?? 0;
    if (this.loadingMore || current >= total) return;
    this.loadingMore = true;
    try {
      const next = this.pageNum + 1;
      const params = new URLSearchParams({ page: String(next), size: "25" });
      if (this.statusFilter) params.set("status", this.statusFilter);
      const np = normalizePage(await this.apiFetch(`/alerts?${params}`), normalizeAlert);
      this.pageNum = next;
      this.page = { ...np, items: [...(this.page?.items ?? []), ...np.items], total: np.total ?? total };
    } catch {
      /* keep current */
    } finally {
      this.loadingMore = false;
    }
  }

  render() {
    const items = this.preview ? PREVIEW_ALERTS : (this.page?.items ?? []);
    const emptyState = items.length === 0 ? html`<div class="message">No alerts.</div>` : nothing;
    const alertRows = items.map((alert) => html`
      <div class="row">
        <span class="row-dot ${Number(alert.score) >= 80 ? "critical" : "warning"}"></span>
        <div class="main">
          <div class="title">${alert.label}</div>
          <div class="meta">${alert.type} · ${alert.date || "-"} · ${labelForStatus(alert.status)}</div>
        </div>
        <div class="metric">${formatCurrency(alert.amount)} · ${Math.round(Number(alert.score) || 0)}</div>
      </div>
    `);
    const listTotal = this.preview ? items.length : (this.page?.total ?? items.length);
    const loadMore = !this.preview && items.length && items.length < listTotal
      ? html`<button class="load-more" type="button" ?disabled=${this.loadingMore} @click=${() => this.loadMore()}
          style="width:100%;margin-top:8px;padding:9px;border-radius:10px;border:1px solid var(--widget-border);background:var(--widget-bg);color:var(--widget-soft);font:inherit;font-size:11.5px;font-weight:700;cursor:pointer;">
          ${this.loadingMore ? "Chargement…" : `Charger plus (${listTotal - items.length} restantes)`}</button>`
      : nothing;
    return this.renderShell(html`
      ${emptyState}
      ${alertRows}
      ${loadMore}
    `);
  }
}
