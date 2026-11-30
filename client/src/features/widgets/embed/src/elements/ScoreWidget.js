import { html, nothing } from "lit";
import { AnomalyWidgetBase } from "../core/AnomalyWidgetBase.js";
import { normalizeScoreResult } from "../shared/adapters.js";
import { formatCurrency, severityColor } from "../shared/formatters.js";

const today = () => new Date().toISOString().slice(0, 10);
const inputValue = (event) => event.target.value;
const inputType = (field) => (field.type === "number" ? "number" : field.type === "date" ? "date" : "text");

// Studio-preview sample (preview=true): a config-shaped schema + filled form + scored result so
// theme changes are visible without a live ERP JWT. The live widget fetches its real field schema
// from /score-check/schema and posts the document to /score-check.
const PREVIEW_SCHEMA = [
  { name: "amount", label: "Montant", type: "number", required: true, dimension: false },
  { name: "date", label: "Date", type: "date", required: true, dimension: false },
  { name: "cost_center", label: "Centre de coût", type: "text", required: true, dimension: true },
];
const PREVIEW_FORM = { amount: "10000", date: today(), cost_center: "CC-NORD" };
const PREVIEW_SCORE = {
  score: 82, severity: "ALERTE", anomalyType: "Montant inhabituel",
  referenceMu: 8200, maxAcceptable: 9020,
  explanation: "Le montant dépasse d'environ 22 % la moyenne apprise pour cette série.",
};

// Live invoice-score widget. The FIELDS are driven by the tenant's invoice-pipeline config: the
// widget fetches /score-check/schema (amount, date, optional status, + one input per grouping
// dimension) so the ERP fills exactly what this tenant needs. On submit it posts a document to
// /score-check; the backend resolves the series from the dimension values and scores it through the
// same path as the in-app manual check. Invoice-only — orders are not exposed as widgets.
export class ScoreWidget extends AnomalyWidgetBase {
  static properties = {
    ...AnomalyWidgetBase.properties,
    schema: { state: true },
    form: { state: true },
    result: { state: true },
  };

  constructor() {
    super("AnomalyIQ score checker");
    this.schema = null;
    this.form = {};
    this.result = null;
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
      const fields = await this.apiFetch("/score-check/schema");
      const schema = Array.isArray(fields) ? fields : (fields?.fields ?? []);
      const form = {};
      schema.forEach((field) => { form[field.name] = field.type === "date" ? today() : ""; });
      this.schema = schema;
      this.form = form;
    } catch (error) {
      this.error = error instanceof Error ? error.message : "Unable to load the score form.";
    } finally {
      this.loading = false;
    }
  }

  setField(name, value) {
    this.form = { ...this.form, [name]: value };
  }

  // Split the flat form into the DocumentDTO the backend expects: amount/date/status are roles,
  // every dimension field goes into extraFields (the backend builds the group key from them).
  buildDocument() {
    const schema = this.schema ?? [];
    const body = { amount: 0, date: today(), sourceStatus: "", extraFields: {} };
    for (const field of schema) {
      const value = this.form[field.name];
      if (field.name === "amount") body.amount = value ? Number(value) : 0;
      else if (field.name === "date") body.date = value || today();
      else if (field.name === "status") body.sourceStatus = value || "";
      else if (field.dimension) body.extraFields[field.name] = value == null ? "" : String(value);
    }
    return body;
  }

  async runScore() {
    await this.resolveToken();
    if (!this.token) {
      this.error = "Missing ERP-signed widget JWT.";
      return;
    }
    this.loading = true;
    this.error = "";
    this.result = null;
    try {
      this.result = normalizeScoreResult(await this.apiFetch("/score-check", {
        method: "POST",
        body: JSON.stringify(this.buildDocument()),
      }));
    } catch (error) {
      this.error = error instanceof Error ? error.message : "Unable to run score check.";
    } finally {
      this.loading = false;
    }
  }

  renderFields(schema, form) {
    if (!schema.length) return html`<div class="message">Aucun champ configuré pour ce pipeline.</div>`;
    return schema.map((field) => html`
      <input
        aria-label=${field.label}
        type=${inputType(field)}
        .value=${form[field.name] ?? ""}
        placeholder=${field.label}
        ?disabled=${this.preview}
        @input=${(event) => this.setField(field.name, inputValue(event))}
      />
    `);
  }

  render() {
    const schema = this.preview ? PREVIEW_SCHEMA : (this.schema ?? []);
    const form = this.preview ? PREVIEW_FORM : this.form;
    const result = this.preview ? PREVIEW_SCORE : this.result;
    const explanation = result?.explanation ? html`<p class="meta">${result.explanation}</p>` : nothing;
    const resultContent = result ? html`
      <div class="result">
        <div class="gauge" style="background:${severityColor(result.severity)}">${Math.round(Number(result.score) || 0)}</div>
        <div class="main">
          <div class="title">${result.severity ?? "NORMAL"}</div>
          <div class="meta">${result.anomalyType ?? "No anomaly type"}</div>
          <div class="meta">Reference ${formatCurrency(result.referenceMu)} · Max ${formatCurrency(result.maxAcceptable)}</div>
        </div>
      </div>
      ${explanation}
    ` : nothing;
    return this.renderShell(html`
      <div class="grid">${this.renderFields(schema, form)}</div>
      <button class="primary-action" type="button" ?disabled=${this.loading || this.preview} @click=${() => this.runScore()}>${this.loading ? "Checking..." : "Run score"}</button>
      ${resultContent}
    `);
  }
}
