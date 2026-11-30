import { css, html, nothing, svg } from "lit";
import { AnomalyWidgetBase } from "../core/AnomalyWidgetBase.js";
import { normalizeAnomaly, normalizePage } from "../shared/adapters.js";
import { formatCurrency } from "../shared/formatters.js";

const FEEDBACK_MESSAGES = {
  CONFIRMED: "Anomalie confirmée. Le seuil IA sera renforcé pour ce groupe.",
  REJECTED: "Marquée comme faux positif. Le seuil IA sera ajusté pour ce groupe.",
};

// Studio-preview sample (preview=true) so theme/layout render without a live ERP JWT.
// The live widget fetches /anomalies + /anomalies/{id}/distribution|feedback.
const PREVIEW_ANOMALIES = [
  { id: "p1", label: "centre=CC-NORD · article=IT-SERVICES", type: "AMOUNT", date: "2024-06-14", amount: 18240, score: 100, severity: "ALERTE", status: "PENDING", recordType: "INVOICE", referenceMu: 8200, maxAcceptable: 9020, explanation: "Le montant dépasse d'environ 22 % la moyenne apprise pour cette série." },
  { id: "p2", label: "centre=CC-EST · article=IT-SERVICES", type: "AMOUNT", date: "2024-06-12", amount: 9450, score: 88, severity: "ALERTE", status: "PENDING", recordType: "INVOICE", referenceMu: 7600, maxAcceptable: 8360, explanation: "Écart modéré au-dessus de la bande de tolérance." },
  { id: "p3", label: "centre=CC-SUD · article=LOGISTIQUE", type: "RHYTHM_EXTRA", date: "2024-06-09", amount: 3100, score: 61, severity: "OK", status: "CONFIRMED", recordType: "INVOICE", referenceMu: 3000, maxAcceptable: 3300, explanation: "Cadence de facturation inhabituelle sur la série." },
];
const PREVIEW_DISTRIBUTION = {
  median: 1643, low: 380, high: 3200,
  points: [3200, 1650, 1420, 2200, 1200, 800, 1100, 2600, 1900, 3600, 2400, 1360, 1120, 1700, 2100, 3300, 5200, 1600, 2000, 1170, 900, 700, 1620, 1230, 18240, 1500, 1900, 700, 500, 9200]
    .map((amount) => ({ amount, isAnomaly: amount > 5000 })),
};

function formatScore(score) {
  const value = Number(score) || 0;
  return Math.round(value > 1 ? value : value * 100);
}

function friendlyType(type) {
  const labels = { AMOUNT: "Montant", MISSING: "Manquant", RHYTHM_EXTRA: "Rythme inattendu" };
  return labels[type] ?? type ?? "Anomalie";
}

function formatDate(value) {
  if (!value) return "-";
  const date = new Date(value);
  return Number.isNaN(date.getTime()) ? String(value) : date.toLocaleDateString("fr-FR");
}

export class AnomaliesWidget extends AnomalyWidgetBase {
  static styles = [AnomalyWidgetBase.styles, css`
    :host {
      container-type: inline-size;
      min-width: 0;
      /* Design palette — the accent (red) follows the connector theme; the rest are neutral. */
      --w-card: var(--widget-bg, #ffffff);
      --w-border: var(--widget-border, #EAEBF3);
      --w-text: var(--anomaly-text-primary, #1C1F35);
      --w-text2: var(--widget-soft, #8B8FA6);
      --w-muted: var(--widget-muted, #B7BACD);
      --w-red: var(--widget-primary, #EF5468);
      --w-red-bg: color-mix(in srgb, var(--w-red) 12%, transparent);
      --w-red-bg-strong: color-mix(in srgb, var(--w-red) 20%, transparent);
      --w-green: var(--anomaly-success, #17A673);
      --w-green-bg: color-mix(in srgb, var(--w-green) 12%, transparent);
      --w-orange: var(--anomaly-accent, #F5A623);
      --w-blue: #4C6EF5;
      --w-panel-bg: color-mix(in srgb, var(--w-border) 34%, var(--w-card));
      --w-rlg: var(--widget-radius, 18px);
      --w-rmd: calc(var(--widget-radius, 18px) * 0.66);
      --w-rsm: 8px;
    }

    /* The anomalies widget is a full dashboard (list + detail), so it overrides the base
       620px cap and fills the width its host gives it. */
    .card { max-width: 100%; }
    .body { padding: 14px; }

    .app {
      display: grid;
      grid-template-columns: minmax(300px, 0.9fr) minmax(0, 1.35fr);
      gap: 16px;
      align-items: start;
      min-width: 0;
    }

    /* ---------- LIST ---------- */
    .list-panel {
      background: var(--w-card);
      border: 1px solid var(--w-border);
      border-radius: var(--w-rlg);
      display: flex;
      flex-direction: column;
      overflow: hidden;
      min-width: 0;
    }
    .list-header {
      display: flex; align-items: center; justify-content: space-between;
      padding: 16px 16px 12px;
    }
    .list-header-title {
      display: flex; align-items: center; gap: 8px;
      font-size: 12.5px; font-weight: 800; letter-spacing: .04em; color: var(--w-text);
    }
    .list-header-title .warn { color: var(--w-red); font-size: 14px; }
    .count-badge {
      background: var(--w-red-bg); color: var(--w-red);
      font-weight: 800; font-size: 11.5px; padding: 2px 8px; border-radius: 999px;
    }
    .csv-btn {
      display: inline-flex; align-items: center; gap: 6px;
      font: inherit; font-size: 11.5px; font-weight: 700; color: var(--w-text2);
      background: var(--w-panel-bg); border: 1px solid var(--w-border);
      border-radius: var(--w-rsm); padding: 6px 10px; cursor: pointer;
    }
    .csv-btn:hover:not(:disabled) { color: var(--w-text); border-color: var(--w-muted); }
    .csv-btn:disabled { opacity: .5; cursor: default; }

    .list-scroll {
      max-height: 560px; overflow-y: auto;
      padding: 0 10px 10px; display: flex; flex-direction: column; gap: 8px;
    }
    .list-scroll::-webkit-scrollbar { width: 6px; }
    .list-scroll::-webkit-scrollbar-thumb { background: var(--w-border); border-radius: 10px; }

    .anomaly-card {
      display: flex; align-items: center; gap: 12px;
      padding: 11px 12px; border-radius: var(--w-rmd);
      border: 1px solid transparent; background: var(--w-card);
      cursor: pointer; text-align: left; font: inherit; color: inherit; width: 100%;
      transition: background .12s ease, border-color .12s ease;
    }
    .anomaly-card:hover { background: var(--w-panel-bg); }
    .anomaly-card.active { border-color: var(--w-red); background: var(--w-red-bg); }

    .anomaly-icon {
      flex: 0 0 auto; width: 30px; height: 30px; border-radius: 9px;
      display: flex; align-items: center; justify-content: center;
      background: var(--w-red-bg-strong); color: var(--w-red); font-size: 13px;
    }
    .anomaly-main { flex: 1 1 auto; min-width: 0; }
    .anomaly-title {
      font-size: 12.5px; font-weight: 700; color: var(--w-text);
      white-space: nowrap; overflow: hidden; text-overflow: ellipsis; margin-bottom: 6px;
    }
    .anomaly-meta { display: flex; align-items: center; gap: 6px; flex-wrap: wrap; }
    .tag { font-size: 9px; font-weight: 800; letter-spacing: .03em; padding: 2px 6px; border-radius: 5px; text-transform: uppercase; }
    .tag-facture { background: var(--w-red-bg-strong); color: var(--w-red); }
    .tag-montant { background: var(--w-panel-bg); color: var(--w-text2); }
    .anomaly-amount { font-size: 11.5px; font-weight: 700; color: var(--w-text); }
    .anomaly-date { font-size: 11px; color: var(--w-muted); }

    .anomaly-score { flex: 0 0 auto; text-align: center; background: var(--w-red-bg-strong); border-radius: 10px; padding: 5px 9px; }
    .anomaly-score .val { font-size: 12.5px; font-weight: 900; color: var(--w-red); line-height: 1.1; }
    .anomaly-score .lbl { font-size: 7.5px; font-weight: 800; letter-spacing: .05em; color: var(--w-red); opacity: .75; }
    .chevron { color: var(--w-muted); font-size: 16px; flex: 0 0 auto; }

    /* ---------- DETAIL ---------- */
    .detail-panel { display: flex; flex-direction: column; gap: 14px; min-width: 0; }
    .d-card { background: var(--w-card); border: 1px solid var(--w-border); border-radius: var(--w-rlg); }
    .group-card { padding: 20px; }
    .group-header {
      display: flex; align-items: flex-start; justify-content: space-between; gap: 14px;
      padding-bottom: 14px; border-bottom: 1px solid var(--w-border); margin-bottom: 14px;
    }
    .eyebrow { font-size: 10px; font-weight: 800; letter-spacing: .07em; color: var(--w-text2); text-transform: uppercase; }
    .group-title {
      font-size: 15px; font-weight: 800; margin: 4px 0 0; color: var(--w-text);
      overflow: hidden; text-overflow: ellipsis; white-space: nowrap;
    }
    .close-btn {
      width: 28px; height: 28px; border-radius: 8px; border: 1px solid var(--w-border);
      background: var(--w-card); color: var(--w-text2); font: inherit; font-size: 13px; cursor: pointer; flex: 0 0 auto;
    }
    .close-btn:hover { background: var(--w-panel-bg); color: var(--w-text); }

    .group-grid { display: grid; grid-template-columns: repeat(3, minmax(0, 1fr)); gap: 16px 14px; }
    .stat-label { font-size: 9.5px; font-weight: 800; letter-spacing: .05em; color: var(--w-text2); text-transform: uppercase; margin-bottom: 5px; }
    .stat-value { font-size: 14px; font-weight: 800; color: var(--w-text); overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
    .stat-value.mono { font-family: ui-monospace, SFMono-Regular, Menlo, Consolas, monospace; font-size: 11px; }
    .stat-value.red { color: var(--w-red); }
    .stat-value.blue { color: var(--w-blue); }

    .chart-card { padding: 20px; min-width: 0; }
    .chart-title {
      display: flex; align-items: center; gap: 7px; font-size: 11px; font-weight: 800;
      color: var(--w-text2); letter-spacing: .03em; text-transform: uppercase; margin-bottom: 12px;
    }
    .chart-title .ic { color: var(--w-blue); font-size: 13px; }
    .chart-wrap { width: 100%; overflow-x: auto; }
    .chart-wrap svg { display: block; }
    .legend { display: flex; gap: 16px; margin-top: 10px; flex-wrap: wrap; }
    .legend-item { display: flex; align-items: center; gap: 6px; font-size: 10.5px; color: var(--w-text2); }
    .legend-swatch { width: 14px; height: 0; border-top: 2px dashed; }

    .decision-card { padding: 18px 20px; }
    .decision-top { display: flex; align-items: center; justify-content: space-between; gap: 12px; margin-bottom: 14px; flex-wrap: wrap; }
    .decision-title { font-size: 12px; font-weight: 800; color: var(--w-text); }
    .decision-sub { font-size: 11px; color: var(--w-text2); margin-top: 2px; }
    .decision-buttons { display: grid; grid-template-columns: 1fr 1fr; gap: 12px; }
    .decision-btn {
      display: flex; align-items: center; gap: 12px; padding: 13px 14px; border-radius: var(--w-rmd);
      border: 1.5px solid transparent; cursor: pointer; text-align: left; font: inherit;
      transition: transform .08s ease, box-shadow .12s ease;
    }
    .decision-btn:active:not(:disabled) { transform: scale(.98); }
    .decision-btn:disabled { opacity: .55; cursor: default; }
    .decision-btn.confirm { background: var(--w-red-bg); border-color: color-mix(in srgb, var(--w-red) 40%, transparent); }
    .decision-btn.reject { background: var(--w-green-bg); border-color: color-mix(in srgb, var(--w-green) 40%, transparent); }
    .decision-btn.confirm.selected { border-color: var(--w-red); border-width: 2px; }
    .decision-btn.reject.selected { border-color: var(--w-green); border-width: 2px; }
    .decision-btn .ico { width: 30px; height: 30px; border-radius: 9px; display: flex; align-items: center; justify-content: center; font-size: 14px; flex: 0 0 auto; background: var(--w-card); }
    .decision-btn.confirm .ico { color: var(--w-red); }
    .decision-btn.reject .ico { color: var(--w-green); }
    .decision-btn .label { font-size: 13px; font-weight: 800; }
    .decision-btn.confirm .label { color: var(--w-red); }
    .decision-btn.reject .label { color: var(--w-green); }
    .decision-btn .sub { font-size: 11px; color: var(--w-text2); margin-top: 1px; }

    .status-banner { margin-top: 12px; font-size: 12px; font-weight: 700; padding: 9px 12px; border-radius: var(--w-rsm); }
    .status-banner.confirm { background: var(--w-red-bg); color: var(--w-red); }
    .status-banner.reject { background: var(--w-green-bg); color: var(--w-green); }
    .status-banner.error { background: var(--w-red-bg); color: var(--w-red); }

    .empty-state { padding: 44px 24px; text-align: center; color: var(--w-text2); font-size: 12.5px; }

    .load-more {
      margin: 4px 2px 2px; padding: 9px; border-radius: var(--w-rmd);
      border: 1px solid var(--w-border); background: var(--w-panel-bg);
      color: var(--w-text2); font: inherit; font-size: 11.5px; font-weight: 700; cursor: pointer;
    }
    .load-more:hover:not(:disabled) { color: var(--w-text); border-color: var(--w-muted); }
    .load-more:disabled { opacity: .6; cursor: default; }

    @container (max-width: 780px) {
      .app { grid-template-columns: 1fr; }
      .group-grid { grid-template-columns: 1fr 1fr; }
      .decision-buttons { grid-template-columns: 1fr; }
    }
    @media (max-width: 760px) {
      .app { grid-template-columns: 1fr; }
      .group-grid { grid-template-columns: 1fr 1fr; }
      .decision-buttons { grid-template-columns: 1fr; }
    }
  `];

  static properties = {
    ...AnomalyWidgetBase.properties,
    refreshKey: { type: Number, attribute: "refresh-key" },
    aggregate: { state: true },
    page: { state: true },
    selectedId: { state: true },
    distribution: { state: true },
    distributionLoading: { state: true },
    feedbackState: { state: true },
    loadingMore: { state: true },
  };

  constructor() {
    super("AnomalyIQ anomalies");
    this.refreshKey = 0;
    this.aggregate = null;
    this.page = null;
    this.selectedId = "";
    this.distribution = null;
    this.distributionLoading = false;
    this.feedbackState = { id: "", status: "", message: "", decision: "" };
    this.pageNum = 0;
    this.loadingMore = false;
  }

  updated(changed) {
    if (changed.has("refreshKey")) this.load();
  }

  async loadData() {
    if (this.preview) return;
    if (!this.token) {
      this.error = "Missing ERP-signed widget JWT.";
      return;
    }
    this.loading = true;
    this.error = "";
    try {
      this.pageNum = 0;
      const page = await this.apiFetch("/anomalies?page=0&size=50");
      const normalizedPage = normalizePage(page, normalizeAnomaly);
      const items = normalizedPage.items;
      const nextSelectedId = items.some((item) => item.id === this.selectedId) ? this.selectedId : items[0]?.id ?? "";
      this.page = normalizedPage;
      this.aggregate = null;
      this.selectedId = nextSelectedId;
      this.feedbackState = { id: "", status: "", message: "", decision: "" };
      this.loadAggregate();
      if (nextSelectedId) this.loadDistribution(nextSelectedId);
      else this.distribution = null;
    } catch (error) {
      this.error = error instanceof Error ? error.message : "Unable to load anomalies.";
    } finally {
      this.loading = false;
    }
  }

  async loadAggregate() {
    try {
      this.aggregate = await this.apiFetch("/anomalies/aggregate");
    } catch {
      this.aggregate = null;
    }
  }

  async loadMore() {
    const total = this.page?.total ?? 0;
    const current = this.page?.items?.length ?? 0;
    if (this.loadingMore || current >= total) return;
    this.loadingMore = true;
    try {
      const next = this.pageNum + 1;
      const np = normalizePage(await this.apiFetch(`/anomalies?page=${next}&size=50`), normalizeAnomaly);
      this.pageNum = next;
      this.page = { ...np, items: [...(this.page?.items ?? []), ...np.items], total: np.total ?? total };
    } catch {
      /* keep what we already have */
    } finally {
      this.loadingMore = false;
    }
  }

  selectedAnomaly() {
    const items = this.page?.items ?? [];
    return items.find((item) => item.id === this.selectedId) ?? items[0] ?? null;
  }

  async selectAnomaly(anomaly) {
    if (this.preview) { this.selectedId = anomaly?.id ?? this.selectedId; return; }
    if (!anomaly?.id || anomaly.id === this.selectedId) return;
    this.selectedId = anomaly.id;
    this.feedbackState = { id: "", status: "", message: "", decision: "" };
    await this.loadDistribution(anomaly.id);
  }

  deselect() {
    if (this.preview) return;
    this.selectedId = "";
    this.distribution = null;
  }

  async loadDistribution(anomalyId) {
    if (!anomalyId) return;
    this.distributionLoading = true;
    try {
      this.distribution = await this.apiFetch(`/anomalies/${anomalyId}/distribution`);
    } catch {
      this.distribution = null;
    } finally {
      this.distributionLoading = false;
    }
  }

  async sendFeedback(decision) {
    const selected = this.selectedAnomaly();
    if (!selected?.id || this.feedbackState.status === "loading") return;
    this.feedbackState = { id: selected.id, status: "loading", message: "Enregistrement…", decision };
    try {
      await this.apiFetch(`/anomalies/${selected.id}/feedback`, {
        method: "POST",
        body: JSON.stringify({ decision, comment: "Widget decision" }),
      });
      this.feedbackState = { id: selected.id, status: "success", message: FEEDBACK_MESSAGES[decision] ?? "Décision enregistrée.", decision };
      this.page = {
        ...this.page,
        items: (this.page?.items ?? []).map((item) => (item.id === selected.id ? { ...item, status: "TREATED" } : item)),
      };
    } catch (error) {
      this.feedbackState = { id: selected.id, status: "error", message: error instanceof Error ? error.message : "Échec de l'enregistrement.", decision };
    }
  }

  exportCsv(items) {
    const header = ["id", "libelle", "type", "montant", "date", "score", "statut"];
    const cell = (v) => `"${String(v ?? "").replace(/"/g, '""')}"`;
    const lines = [header, ...items.map((a) => [a.id, a.label, friendlyType(a.type), a.amount, a.date, formatScore(a.score), a.status])];
    const csv = lines.map((row) => row.map(cell).join(";")).join("\n");
    const url = URL.createObjectURL(new Blob([csv], { type: "text/csv;charset=utf-8;" }));
    const link = document.createElement("a");
    link.href = url;
    link.download = "anomalies.csv";
    link.click();
    URL.revokeObjectURL(url);
  }

  renderRows(items, activeId) {
    return items.map((anomaly) => html`
      <button class="anomaly-card ${anomaly.id === activeId ? "active" : ""}" type="button" @click=${() => this.selectAnomaly(anomaly)}>
        <span class="anomaly-icon">&#9888;</span>
        <span class="anomaly-main">
          <span class="anomaly-title">${anomaly.label}</span>
          <span class="anomaly-meta">
            <span class="tag tag-facture">${anomaly.recordType || "FACTURE"}</span>
            <span class="tag tag-montant">${friendlyType(anomaly.type)}</span>
            <span class="anomaly-amount">${formatCurrency(anomaly.amount)}</span>
            <span class="anomaly-date">${formatDate(anomaly.date)}</span>
          </span>
        </span>
        <span class="anomaly-score"><span class="val">${formatScore(anomaly.score)}%</span><span class="lbl">SCORE</span></span>
        <span class="chevron">&#8250;</span>
      </button>
    `);
  }

  renderChart(distribution, selected) {
    if (this.distributionLoading) return html`<div class="empty-state">Chargement de la distribution…</div>`;
    const raw = distribution?.points ?? [];
    const points = raw.map((point) => Number(point?.amount ?? point) || 0).slice(-44);
    if (!points.length) return html`<div class="empty-state">Pas d'historique de distribution pour cette anomalie.</div>`;

    const W = 860, H = 240, pad = { top: 16, right: 16, bottom: 24, left: 54 };
    const plotW = W - pad.left - pad.right;
    const plotH = H - pad.top - pad.bottom;
    const median = Number(distribution?.median) || 0;
    const threshold = Number(distribution?.low) || 0;
    const detected = Number(selected?.amount) || 0;
    const rawMax = Math.max(...points, median, detected, 1);
    const step = Math.pow(10, Math.floor(Math.log10(rawMax))) / 2 || 1;
    const yMax = Math.ceil(rawMax / step) * step;
    const yTicks = [0, 0.25, 0.5, 0.75, 1].map((f) => yMax * f);
    const n = points.length;
    const xFor = (i) => pad.left + (n === 1 ? plotW / 2 : (i / (n - 1)) * plotW);
    const yFor = (v) => pad.top + plotH - (Math.min(v, yMax) / yMax) * plotH;
    const labelStep = Math.ceil(n / 22);

    return html`
      <div class="chart-wrap">
        <svg viewBox="0 0 ${W} ${H}" width="100%" height="${H}" xmlns="http://www.w3.org/2000/svg">
          ${yTicks.map((t) => svg`
            <line x1=${pad.left} x2=${W - pad.right} y1=${yFor(t)} y2=${yFor(t)} stroke="var(--w-border)" stroke-width="1"></line>
            <text x=${pad.left - 8} y=${yFor(t) + 4} font-size="10" fill="var(--w-muted)" text-anchor="end">${Math.round(t).toLocaleString("fr-FR")}</text>
          `)}
          ${median > 0 ? svg`<line x1=${pad.left} x2=${W - pad.right} y1=${yFor(median)} y2=${yFor(median)} stroke="var(--w-orange)" stroke-width="1.5" stroke-dasharray="4 4"></line>` : nothing}
          ${threshold > 0 ? svg`<line x1=${pad.left} x2=${W - pad.right} y1=${yFor(threshold)} y2=${yFor(threshold)} stroke="var(--w-red)" stroke-width="1.5" stroke-dasharray="4 4"></line>` : nothing}
          ${points.map((v, i) => {
            const x = xFor(i), y = yFor(v);
            const isSpike = v >= detected && detected > 0;
            return svg`<path d="M ${x} ${y - 5} L ${x + 5} ${y} L ${x} ${y + 5} L ${x - 5} ${y} Z" fill=${isSpike ? "var(--w-red)" : "var(--w-orange)"} opacity=${isSpike ? "1" : "0.85"}></path>`;
          })}
          ${points.map((_, i) => (i % labelStep === 0 ? svg`<text x=${xFor(i)} y=${H - 7} font-size="9" fill="var(--w-muted)" text-anchor="middle">${i + 1}</text>` : nothing))}
        </svg>
      </div>
      <div class="legend">
        <span class="legend-item"><span class="legend-swatch" style="border-color:var(--w-orange)"></span> Médiane de référence</span>
        <span class="legend-item"><span class="legend-swatch" style="border-color:var(--w-red)"></span> Seuil habituel</span>
      </div>
    `;
  }

  renderDetail(selected, distribution, disabled) {
    const feedback = this.feedbackState.id === selected.id ? this.feedbackState : { status: "", message: "", decision: "" };
    const busy = feedback.status === "loading";
    const ecart = Number(selected.maxAcceptable) && Number(selected.referenceMu)
      ? Number(selected.maxAcceptable) - Number(selected.referenceMu)
      : null;
    const bannerClass = feedback.status === "success"
      ? (feedback.decision === "REJECTED" ? "reject" : "confirm")
      : feedback.status === "error" ? "error" : "";
    return html`
      <section class="detail-panel">
        <div class="d-card group-card">
          <div class="group-header">
            <div>
              <div class="eyebrow">GROUPE</div>
              <h2 class="group-title">${selected.label}</h2>
            </div>
            <button class="close-btn" title="Fermer" ?disabled=${disabled} @click=${() => this.deselect()}>&#10005;</button>
          </div>
          <div class="group-grid">
            <div><div class="stat-label">Identifiant</div><div class="stat-value mono" title=${selected.id}>${selected.id}</div></div>
            <div><div class="stat-label">Montant détecté</div><div class="stat-value">${formatCurrency(selected.amount)}</div></div>
            <div><div class="stat-label">Score</div><div class="stat-value red">${formatScore(selected.score)}%</div></div>
            <div><div class="stat-label">Médiane référence</div><div class="stat-value">${formatCurrency(distribution?.median ?? selected.referenceMu)}</div></div>
            <div><div class="stat-label">Écart habituel</div><div class="stat-value">${ecart == null ? "-" : formatCurrency(ecart)}</div></div>
            <div><div class="stat-label">Date</div><div class="stat-value blue">${formatDate(selected.date)}</div></div>
          </div>
        </div>

        <div class="d-card chart-card">
          <div class="chart-title"><span class="ic">&#8599;</span> Répartition des montants — zone habituelle</div>
          ${this.renderChart(distribution, selected)}
        </div>

        <div class="d-card decision-card">
          <div class="decision-top">
            <div>
              <div class="decision-title">DÉCISION</div>
              <div class="decision-sub">${selected.explanation || "Validez le signal pour améliorer le seuil IA."}</div>
            </div>
          </div>
          <div class="decision-buttons">
            <button class="decision-btn confirm ${feedback.decision === "CONFIRMED" && feedback.status === "success" ? "selected" : ""}" ?disabled=${busy || disabled} @click=${() => this.sendFeedback("CONFIRMED")}>
              <span class="ico">&#10003;</span>
              <span><div class="label">Confirmer</div><div class="sub">Anomalie réelle</div></span>
            </button>
            <button class="decision-btn reject ${feedback.decision === "REJECTED" && feedback.status === "success" ? "selected" : ""}" ?disabled=${busy || disabled} @click=${() => this.sendFeedback("REJECTED")}>
              <span class="ico">&#128737;</span>
              <span><div class="label">Faux positif</div><div class="sub">Seuil à ajuster</div></span>
            </button>
          </div>
          ${feedback.message ? html`<div class="status-banner ${bannerClass}">${feedback.message}</div>` : nothing}
        </div>
      </section>
    `;
  }

  render() {
    const preview = this.preview;
    const items = preview ? PREVIEW_ANOMALIES : (this.page?.items ?? []);
    const selected = preview ? PREVIEW_ANOMALIES[0] : this.selectedAnomaly();
    const distribution = preview ? PREVIEW_DISTRIBUTION : this.distribution;
    const count = preview ? items.length : (this.aggregate?.count ?? this.page?.total ?? items.length);
    const listTotal = preview ? items.length : (this.page?.total ?? items.length);
    const activeId = selected?.id ?? "";

    return this.renderShell(html`
      <div class="app">
        <section class="list-panel">
          <div class="list-header">
            <div class="list-header-title"><span class="warn">&#9888;</span><span>ANOMALIES</span><span class="count-badge">${count}</span></div>
            <button class="csv-btn" ?disabled=${preview || !items.length} @click=${() => this.exportCsv(items)}>&#8681; CSV</button>
          </div>
          <div class="list-scroll">
            ${items.length ? this.renderRows(items, activeId) : html`<div class="empty-state">Aucune anomalie.</div>`}
            ${!preview && items.length && items.length < listTotal
              ? html`<button class="load-more" ?disabled=${this.loadingMore} @click=${() => this.loadMore()}>${this.loadingMore ? "Chargement…" : `Charger plus (${listTotal - items.length} restantes)`}</button>`
              : nothing}
          </div>
        </section>
        ${selected
          ? this.renderDetail(selected, distribution, preview)
          : html`<section class="detail-panel"><div class="d-card"><div class="empty-state">Sélectionnez une anomalie dans la liste pour afficher son détail.</div></div></section>`}
      </div>
    `);
  }
}
