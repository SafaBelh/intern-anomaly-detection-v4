import { html, LitElement, nothing } from "lit";
import { apiFetch } from "../shared/apiFetch.js";
import { resolveRuntimeToken } from "../runtime/runtimeConfig.js";
import { widgetStyles } from "./widgetStyles.js";

export class AnomalyWidgetBase extends LitElement {
  static properties = {
    token: { type: String },
    tokenProvider: { attribute: "token-provider" },
    endpoint: { type: String },
    preview: { type: Boolean, reflect: true },
    companyName: { type: String, attribute: "company-name" },
    loading: { state: true },
    error: { state: true },
  };

  static styles = widgetStyles;

  constructor(title) {
    super();
    this.title = title;
    this.token = "";
    this.tokenProvider = "";
    this.endpoint = "";
    this.preview = false;
    this.companyName = "AnomalyIQ";
    this.loading = false;
    this.error = "";
  }

  connectedCallback() {
    super.connectedCallback();
    this.handleRuntimeConfig = () => this.load();
    globalThis.addEventListener("anomaly-widgets-configured", this.handleRuntimeConfig);
    this.load();
  }

  disconnectedCallback() {
    globalThis.removeEventListener("anomaly-widgets-configured", this.handleRuntimeConfig);
    super.disconnectedCallback();
  }

  async resolveToken() {
    this.token = await resolveRuntimeToken(this);
    return this.token;
  }

  apiFetch(path, options) {
    return apiFetch(this, path, options);
  }

  async load() {
    if (this.preview) return;
    await this.resolveToken();
    await this.loadData();
  }

  renderShell(content) {
    const errorMessage = this.error ? html`<div class="message error">${this.error}</div>` : nothing;
    const loadingMessage = this.loading ? html`<div class="message">Loading...</div>` : nothing;
    const bodyContent = !this.error && !this.loading ? content : nothing;
    return html`
      <article class="card">
        <div class="badge-strip"><span class="live-dot"></span> Widget ERP sécurisé</div>
        <header>
          <div class="title-block">
            <span class="logo-mark">AI</span>
            <div>
              <h3>${this.title}</h3>
              <p>${this.companyName}</p>
            </div>
          </div>
          <slot name="header-action"></slot>
        </header>
        <div class="body">
          ${errorMessage}
          ${loadingMessage}
          ${bodyContent}
        </div>
      </article>
    `;
  }

  renderPreview(message = "Preview only. Real ERP data loads with an ERP-signed JWT.") {
    const previewContent = typeof message === "string" ? html`<div class="message">${message}</div>` : message;
    return this.renderShell(previewContent);
  }
}
