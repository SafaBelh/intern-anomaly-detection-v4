import { css } from "lit";

export const widgetStyles = css`
  :host {
    color: var(--anomaly-text-primary, #16181b);
    display: block;
    font-family: var(--anomaly-font-family, "DM Sans", system-ui, sans-serif);
    min-width: 0;
    --widget-border: var(--anomaly-border-color, #dde1e4);
    --widget-bg: var(--anomaly-surface, #fff);
    --widget-canvas: var(--anomaly-background, #f7f8f9);
    --widget-muted: var(--anomaly-text-muted, #8b9096);
    --widget-soft: var(--anomaly-text-secondary, #5b6169);
    --widget-radius: var(--anomaly-border-radius, 14px);
    --widget-accent: var(--anomaly-accent-color, #2b6e63);
    --widget-primary: var(--anomaly-primary-color, #d94f3d);
  }

  * { box-sizing: border-box; }

  .card {
    background: var(--widget-bg);
    border: 1px solid var(--widget-border);
    border-radius: var(--widget-radius);
    box-shadow: 0 8px 24px rgba(22, 24, 27, 0.08), 0 2px 6px rgba(22, 24, 27, 0.04);
    color: var(--anomaly-text-primary, #16181b);
    max-width: min(100%, 620px);
    overflow: hidden;
    width: 100%;
  }

  .badge-strip {
    align-items: center;
    background: color-mix(in srgb, var(--widget-primary) 10%, transparent);
    border-bottom: 1px dashed color-mix(in srgb, var(--widget-primary) 35%, transparent);
    color: var(--widget-primary);
    display: flex;
    font-size: 11px;
    font-weight: 800;
    gap: 8px;
    padding: 8px 14px;
  }

  .live-dot {
    background: #2f9e5b;
    border-radius: 50%;
    box-shadow: 0 0 0 0 rgba(47, 158, 91, 0.45);
    height: 7px;
    width: 7px;
  }

  header {
    align-items: center;
    background: var(--widget-bg);
    border-bottom: 1px solid var(--widget-border);
    color: inherit;
    display: flex;
    gap: 12px;
    justify-content: space-between;
    padding: 14px;
  }

  .title-block {
    align-items: center;
    display: flex;
    gap: 10px;
    min-width: 0;
  }

  .logo-mark {
    align-items: center;
    background: var(--widget-primary);
    border-radius: 7px;
    color: #fff;
    display: flex;
    flex: 0 0 24px;
    font-size: 10px;
    font-weight: 900;
    height: 24px;
    justify-content: center;
    letter-spacing: -0.04em;
    width: 24px;
  }

  h3, p { margin: 0; }
  h3 { font-size: 13.5px; font-weight: 900; letter-spacing: -0.01em; }
  header p { color: var(--widget-muted); font-size: 11px; font-weight: 700; margin-top: 2px; }

  .body {
    background: var(--widget-bg);
    display: grid;
    gap: 10px;
    padding: 14px;
  }

  .muted,
  .message,
  .meta {
    color: var(--widget-muted);
    font-size: 12px;
  }

  .message {
    background: var(--widget-canvas);
    border: 1px dashed color-mix(in srgb, var(--widget-primary) 35%, transparent);
    border-radius: calc(var(--widget-radius) * 0.72);
    color: var(--widget-soft);
    line-height: 1.45;
    padding: 16px;
    text-align: center;
  }

  .error {
    background: color-mix(in srgb, var(--anomaly-danger, #dc2626) 8%, #fff);
    border-color: color-mix(in srgb, var(--anomaly-danger, #dc2626) 35%, transparent);
    color: var(--anomaly-danger, #dc2626);
  }

  .preview-summary {
    color: var(--widget-soft);
    font-size: 12px;
    font-weight: 700;
    line-height: 1.45;
  }

  .row {
    align-items: center;
    background: color-mix(in srgb, var(--anomaly-text-primary, #16181b) 3.5%, transparent);
    border: 1px solid transparent;
    border-radius: calc(var(--widget-radius) * 0.58);
    display: flex;
    gap: 10px;
    justify-content: space-between;
    min-width: 0;
    padding: 10px;
  }

  .row:hover {
    border-color: var(--widget-border);
    background: var(--widget-canvas);
  }

  .row-dot {
    background: var(--widget-accent);
    border-radius: 50%;
    flex: 0 0 8px;
    height: 8px;
    width: 8px;
  }

  .row-dot.critical { background: var(--widget-primary); }
  .row-dot.warning { background: var(--anomaly-warning, #d97706); }
  .row-dot.info { background: var(--widget-accent); }

  .main { flex: 1; min-width: 0; }
  .title { font-size: 12.8px; font-weight: 850; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
  .metric { color: var(--widget-primary); flex-shrink: 0; font-family: var(--anomaly-font-mono, monospace); font-size: 12px; font-weight: 900; white-space: nowrap; }

  .kpis {
    display: grid;
    gap: 8px;
    grid-template-columns: repeat(3, minmax(0, 1fr));
  }

  .kpi {
    background: var(--widget-canvas);
    border: 1px solid var(--widget-border);
    border-radius: calc(var(--widget-radius) * 0.72);
    padding: 10px;
  }

  .kpi strong {
    color: var(--anomaly-text-primary, #16181b);
    display: block;
    font-size: 19px;
    font-weight: 950;
    line-height: 1;
  }

  .kpi span {
    color: var(--widget-muted);
    display: block;
    font-size: 10px;
    font-weight: 850;
    letter-spacing: 0.06em;
    margin-top: 5px;
    text-transform: uppercase;
  }

  input,
  select {
    background: var(--widget-bg);
    border: 1px solid var(--widget-border);
    border-radius: calc(var(--widget-radius) * 0.58);
    color: inherit;
    font: inherit;
    outline: none;
    padding: 9px 10px;
    width: 100%;
  }

  input:focus,
  select:focus {
    border-color: var(--widget-primary);
    box-shadow: 0 0 0 3px color-mix(in srgb, var(--widget-primary) 16%, transparent);
  }

  button {
    align-items: center;
    background: var(--widget-bg);
    border: 1px solid var(--widget-border);
    border-radius: calc(var(--widget-radius) * 0.64);
    color: var(--widget-soft);
    cursor: pointer;
    display: inline-flex;
    font: inherit;
    font-size: 12px;
    font-weight: 850;
    justify-content: center;
    padding: 9px 12px;
    transition: background 0.15s ease, border-color 0.15s ease, color 0.15s ease, transform 0.1s ease;
  }

  button:hover:not(:disabled) {
    border-color: var(--anomaly-text-primary, #16181b);
    color: var(--anomaly-text-primary, #16181b);
  }

  button:disabled {
    cursor: not-allowed;
    opacity: 0.6;
  }

  .primary-action {
    background: var(--widget-primary);
    border-color: var(--widget-primary);
    box-shadow: 0 4px 10px color-mix(in srgb, var(--widget-primary) 26%, transparent);
    color: #fff;
  }

  .primary-action:hover:not(:disabled) {
    color: #fff;
    transform: translateY(-1px);
  }

  .segmented {
    background: var(--widget-canvas);
    border: 1px solid var(--widget-border);
    border-radius: calc(var(--widget-radius) * 0.66);
    display: flex;
    gap: 3px;
    padding: 3px;
  }

  .segmented button {
    background: transparent;
    border: none;
    flex: 1;
  }

  .segmented button.active {
    background: var(--widget-bg);
    box-shadow: 0 1px 2px rgba(22, 24, 27, 0.05);
    color: var(--anomaly-text-primary, #16181b);
  }

  .grid { display: grid; gap: 10px; grid-template-columns: repeat(2, minmax(0, 1fr)); }
  .full { grid-column: 1 / -1; }

  .result {
    align-items: center;
    background: var(--widget-canvas);
    border: 1px solid var(--widget-border);
    border-radius: calc(var(--widget-radius) * 0.78);
    display: flex;
    gap: 12px;
    padding: 12px;
  }

  .gauge {
    align-items: center;
    border-radius: 999px;
    color: #fff;
    display: flex;
    flex: 0 0 74px;
    font-size: 22px;
    font-weight: 950;
    height: 74px;
    justify-content: center;
  }

  .mini-bars {
    align-items: end;
    display: flex;
    gap: 6px;
    height: 58px;
    padding: 0 2px;
  }

  .mini-bars span {
    background: color-mix(in srgb, var(--anomaly-text-primary, #16181b) 12%, transparent);
    border-radius: 4px 4px 0 0;
    flex: 1;
  }

  .mini-bars span:nth-child(4),
  .mini-bars span:nth-child(7) {
    background: var(--widget-accent);
  }

  @media (max-width: 560px) {
    header { align-items: flex-start; }
    .kpis,
    .grid { grid-template-columns: 1fr; }
    .row { align-items: flex-start; flex-direction: column; }
    .metric { white-space: normal; }
  }
`;
