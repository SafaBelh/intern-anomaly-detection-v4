const DEFAULT_ANOMALY_WIDGET_THEME = {
  primaryColor: "#D94F3D",
  primaryDark: "#C84332",
  accentColor: "#2F7D69",
  background: "#F7F8F9",
  surface: "#FFFFFF",
  surfaceHover: "#F7F8F9",
  textPrimary: "#16181B",
  textSecondary: "#5B6169",
  textMuted: "#8B9096",
  borderColor: "#DDE1E4",
  borderRadius: "14px",
  danger: "#D94F3D",
  success: "#16a34a",
  warning: "#d97706",
  info: "#0284c7",
  fontFamily: "'DM Sans', system-ui, sans-serif",
  fontFamilyMono: "'SF Mono', 'Cascadia Code', Consolas, monospace"
};
function buildAnomalyWidgetStyle(config = {}, defaults = DEFAULT_ANOMALY_WIDGET_THEME) {
  const value = (key) => String(config[key] ?? defaults[key] ?? DEFAULT_ANOMALY_WIDGET_THEME[key]);
  const primaryColor = String(config.primaryColor ?? defaults.primaryColor ?? DEFAULT_ANOMALY_WIDGET_THEME.primaryColor);
  return {
    "--anomaly-primary-color": primaryColor,
    "--anomaly-primary-dark": String(config.primaryDark ?? defaults.primaryDark ?? primaryColor),
    "--anomaly-accent-color": value("accentColor"),
    "--anomaly-accent": value("accentColor"),
    "--anomaly-background": value("background"),
    "--anomaly-surface": value("surface"),
    "--anomaly-surface-hover": value("surfaceHover"),
    "--anomaly-text-primary": value("textPrimary"),
    "--anomaly-text-secondary": value("textSecondary"),
    "--anomaly-text-muted": value("textMuted"),
    "--anomaly-border-color": value("borderColor"),
    "--anomaly-border-radius": value("borderRadius"),
    "--anomaly-danger": value("danger"),
    "--anomaly-success": value("success"),
    "--anomaly-warning": value("warning"),
    "--anomaly-info": value("info"),
    "--anomaly-font-family": value("fontFamily"),
    "--anomaly-font-mono": value("fontFamilyMono")
  };
}
export {
  buildAnomalyWidgetStyle
};
