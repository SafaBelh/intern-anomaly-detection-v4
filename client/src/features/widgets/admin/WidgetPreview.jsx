import React, { useEffect, useLayoutEffect, useRef, useState } from 'react';
import { buildAnomalyWidgetStyle } from '../embed/theme/widgetThemeStyle';

// The preview consumes the SAME bundle the backend serves to external ERPs
// (/api/widgets/embed/widgets.esm.js) — what you preview is what clients embed.
// Custom elements upgrade in place once the module registers them.
let widgetsBundlePromise;
function ensureWidgetsBundle() {
  if (typeof customElements === 'undefined') return Promise.resolve(false);
  // Cache-bust per page load: the bundle is served (and proxied) as a static module, which the
  // browser caches hard — without this, a rebuilt backend bundle wouldn't refresh in the studio
  // preview until the browser cache was manually cleared.
  const base = globalThis.__ANOMALYIQ_WIDGETS_URL__ || '/api/widgets/embed/widgets.esm.js';
  const url = base + (base.includes('?') ? '&' : '?') + 'ts=' + Date.now();
  widgetsBundlePromise ??= import(/* @vite-ignore */ url)
    .then((m) => { m.registerAnomalyWidgets?.(); return true; })
    .catch(() => false);
  return widgetsBundlePromise;
}

function PreviewStateShell({ widget, title, message, detail }) {
  const radius = widget.config.borderRadius || '14px';
  const primary = widget.config.primaryColor || '#D94F3D';
  const accent = widget.config.accentColor || '#2B6E63';
  return (
    <div style={buildAnomalyWidgetStyle(widget.config)}>
      <article style={{ border: '1px solid #DDE1E4', borderRadius: radius, background: '#fff', overflow: 'hidden', fontFamily: 'var(--anomaly-font-family)', boxShadow: '0 8px 24px rgba(22,24,27,.08), 0 2px 6px rgba(22,24,27,.04)' }}>
        <div style={{ display: 'flex', alignItems: 'center', gap: 8, padding: '8px 14px', color: primary, background: `${primary}14`, borderBottom: `1px dashed ${primary}55`, fontSize: 11, fontWeight: 800 }}>
          <span style={{ width: 7, height: 7, borderRadius: 999, background: accent }} /> Widget ERP sécurisé
        </div>
        <header style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', gap: 12, padding: 14, borderBottom: '1px solid #DDE1E4' }}>
          <div style={{ display: 'flex', alignItems: 'center', gap: 10, minWidth: 0 }}>
            <span style={{ display: 'flex', alignItems: 'center', justifyContent: 'center', width: 24, height: 24, borderRadius: 7, background: primary, color: '#fff', fontSize: 10, fontWeight: 900 }}>AI</span>
            <div>
              <h3 style={{ margin: 0, fontSize: 13.5, color: '#16181B', fontWeight: 900 }}>{widget.name || 'Widget ERP'}</h3>
              <p style={{ margin: '2px 0 0', fontSize: 11, color: '#8B9096', fontWeight: 700 }}>{widget.config.companyName || 'Aperçu ERP'}</p>
            </div>
          </div>
          <span style={{ alignSelf: 'flex-start', borderRadius: 999, padding: '3px 8px', color: primary, background: `${primary}14`, fontSize: 10, fontWeight: 900 }}>APERÇU</span>
        </header>
        <div style={{ padding: 14, background: '#F7F8F9' }}>
          <div style={{ border: `1px dashed ${primary}55`, borderRadius: `calc(${radius} * .72)`, padding: 14, color: '#5B6169', background: '#fff', fontSize: 12, lineHeight: 1.45 }}>
            <strong style={{ display: 'block', color: '#16181B', marginBottom: 4 }}>{title}</strong>
            {message}
            {detail && <div style={{ marginTop: 6, color: '#8B9096', fontSize: 11 }}>{detail}</div>}
          </div>
        </div>
      </article>
    </div>
  );
}

function PreviewWebComponent({ tagName, config }) {
  const ref = useRef(null);
  const statusFilter = String(config.statusFilter ?? 'PENDING');

  useLayoutEffect(() => {
    const element = ref.current;
    if (!element) return;

    element.preview = true;
    element.setAttribute('preview', '');
    element.companyName = config.companyName ?? 'Aperçu ERP';
    element.setAttribute('company-name', config.companyName ?? 'Aperçu ERP');
    element.statusFilter = statusFilter;
    element.setAttribute('status-filter', statusFilter);

    const refreshKey = String(Date.now());
    element.refreshKey = Number(refreshKey);
    element.setAttribute('refresh-key', refreshKey);

    element.load?.();
  }, [config.companyName, statusFilter]);

  return React.createElement(tagName, {
    key: `${tagName}:${statusFilter}`,
    ref,
    preview: '',
    'company-name': config.companyName ?? 'Aperçu ERP',
    'status-filter': statusFilter,
    'refresh-key': '1',
  });
}

function WidgetWebComponentPreview({ widget }) {
  const tagName = String(widget.config.webComponent ?? 'anomaly-alerts-workspace');
  return React.createElement('div', { style: buildAnomalyWidgetStyle(widget.config) }, <PreviewWebComponent tagName={tagName} config={widget.config} />);
}

export function WidgetPreview({ widget, scope = 'host' }) {
  const [bundleReady, setBundleReady] = useState(false);
  useEffect(() => {
    let live = true;
    ensureWidgetsBundle().then((ready) => { if (live) setBundleReady(ready); });
    return () => { live = false; };
  }, []);
  if (scope !== 'saas-configurator') return null;
  // The preview always renders themed SAMPLE data (the widgets fall back to built-in samples in
  // preview mode), so theme/layout changes are visible before the connector has a public key.
  // The real embedded widget still requires the ERP public key — surfaced by the studio's banner.
  if (!bundleReady) {
    return <PreviewStateShell widget={widget} title="Aperçu en attente" message="Chargement du bundle widget embarqué…" />;
  }
  if (widget.config.webComponent) return <WidgetWebComponentPreview widget={widget} />;
  switch (widget.type) {
    case 'anomaly-alerts':
    case 'anomaly-anomalies':
    case 'anomaly-score':
      return <WidgetWebComponentPreview widget={widget} />;
    default:
      return null;
  }
}
