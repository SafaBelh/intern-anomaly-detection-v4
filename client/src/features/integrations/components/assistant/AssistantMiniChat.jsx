import { useEffect, useRef, useState } from "react";
import { createPortal } from "react-dom";
import { Bot, CheckCircle2, Download, FileText, Loader2, Upload, Wand2, X } from "lucide-react";
import { connectorTemplateString } from "@/features/integrations/utils/connectorImportTemplate";
import {
  processConnectorImport,
  summarizeConfig,
} from "@/features/integrations/utils/connectorImport";
import { INTEGRATION_COLORS } from "@/features/integrations/utils/theme";
import { ValidationReport } from "./IntegrationAssistantValidationReport";
import { cx } from "./integrationAssistantCss";
import styles from "./IntegrationAssistant.module.css";

export function AssistantMiniChat({ onClose, onAutofill, knownPlatformTenantIds }) {
  const [messages, setMessages] = useState([]);
  const [stage, setStage] = useState("intro");
  const endRef = useRef(null);
  const fileRef = useRef(null);
  const mounted = useRef(true);
  const nextMessageId = useRef(0);
  const sleep = (ms) => new Promise((resolve) => setTimeout(resolve, ms));

  const say = (role, text, extra = {}) => {
    if (mounted.current) setMessages((previous) => [...previous, { id: nextMessageId.current++, role, text, ...extra }]);
  };

  useEffect(() => {
    mounted.current = true;
    return () => {
      mounted.current = false;
    };
  }, []);

  useEffect(() => {
    endRef.current?.scrollIntoView({ behavior: "smooth" });
  }, [messages, stage]);

  useEffect(() => {
    let cancelled = false;
    (async () => {
      await sleep(150);
      if (cancelled || !mounted.current) return;
      say(
        "bot",
        "Bonjour, je suis l'assistant ERP d'AnomalyIQ. Je vous aide à configurer un nouveau connecteur, étape par étape.",
      );
      await sleep(700);
      if (cancelled || !mounted.current) return;
      say(
        "bot",
        "Téléchargez le modèle, remplissez-le avec les détails de votre ERP, puis importez-le — ou importez directement votre JSON si vous l'avez déjà.",
        { actions: "choice" },
      );
      setStage("await-choice");
    })();
    return () => {
      cancelled = true;
    };
  }, []);

  const downloadTemplate = async () => {
    const blob = new Blob([connectorTemplateString()], { type: "application/json" });
    const url = URL.createObjectURL(blob);
    const anchor = document.createElement("a");
    anchor.href = url;
    anchor.download = "erp-connector-template.json";
    document.body.appendChild(anchor);
    anchor.click();
    anchor.remove();
    URL.revokeObjectURL(url);
    say("user", "Modèle téléchargé", { icon: Download });
    setStage("await-import");
    await sleep(400);
    say(
      "bot",
      "J'attends votre fichier rempli. Importez-le quand il est prêt — je le vérifie automatiquement.",
      { actions: "import" },
    );
  };

  const onPickFile = async (event) => {
    const file = event.target.files?.[0];
    if (event.target) event.target.value = "";
    if (!file) return;
    let text = "";
    try {
      text = await file.text();
    } catch {
      say("bot", "Impossible de lire le fichier.", { error: true, actions: "import" });
      return;
    }
    say("user", file.name, { icon: FileText });
    await handleImport(text);
  };

  const handleImport = async (text) => {
    setStage("working");
    await sleep(350);
    say("bot", "Fichier reçu.", { icon: CheckCircle2, iconColor: INTEGRATION_COLORS.success });
    await sleep(550);
    say(
      "bot",
      "Je vérifie votre configuration : champs requis, identifiants SQL, mappings, budget…",
    );
    await sleep(650);
    const res = processConnectorImport(text, { knownPlatformTenantIds });

    if (!res.ok && res.stage === "parse") {
      say("bot", res.parseError, { error: true });
      say("bot", "Le fichier n'est pas un JSON valide. Corrigez-le puis réimportez-le.", {
        actions: "import",
      });
      setStage("await-import");
      return;
    }
    say("bot", "", { report: res.validation });
    if (!res.ok) {
      say(
        "bot",
        "Il manque des informations ou certaines sont invalides (voir ci-dessus). Corrigez le fichier, puis réimportez-le.",
        { actions: "import" },
      );
      setStage("await-import");
      return;
    }

    const sum = summarizeConfig(res.config);
    const pw = sum.hasPassword ? "" : " · mot de passe vide (à compléter dans le formulaire)";
    say(
      "bot",
      `Configuration valide et complète — « ${sum.name} » · ${sum.connectionType.toUpperCase()} · ${sum.tables} table(s) · ${sum.pipelines.length} pipeline(s)${pw}.`,
      { icon: CheckCircle2, iconColor: INTEGRATION_COLORS.success },
    );
    await sleep(1300);
    if (!mounted.current) return;
    say("bot", "Je crée le connecteur et j'ouvre le formulaire pré-rempli pour vérification…", {
      icon: Wand2,
      iconColor: INTEGRATION_COLORS.red,
    });
    await sleep(1100);
    if (!mounted.current) return;
    onAutofill(res.normalized);
    onClose();
  };

  const renderActions = (kind) => {
    if (kind === "choice")
      return (
        <div className={styles.miniChoiceActions}>
          <button onClick={downloadTemplate} className={cx("btn btn-primary", styles.miniChoiceButton)}>
            <Download size={14} /> Télécharger le modèle
          </button>
          <button
            onClick={() => fileRef.current?.click()}
            className={cx("btn btn-ghost", styles.miniChoiceButton, styles.miniGhostButton)}
          >
            <Upload size={14} /> J'ai déjà le JSON — importer
          </button>
        </div>
      );
    if (kind === "download")
      return (
        <button onClick={downloadTemplate} className={cx("btn btn-primary", styles.miniFullAction)}>
          <Download size={14} /> Télécharger le modèle
        </button>
      );
    if (kind === "import")
      return (
        <button onClick={() => fileRef.current?.click()} className={cx("btn btn-primary", styles.miniFullAction)}>
          <Upload size={14} /> Importer le fichier JSON
        </button>
      );
    return null;
  };

  return createPortal(
    <div className={styles.miniChat}>
      <div className={styles.miniHeader}>
        <div className={styles.miniHeaderIcon}>
          <Bot size={18} color="#fff" />
        </div>
        <div className={styles.miniHeaderText}>
          <div className={styles.miniTitle}>Assistant ERP</div>
          <div className={styles.miniSubtitle}>
            <span className={styles.miniStatusDot} /> Configuration guidée · 100% local
          </div>
        </div>
        <button onClick={onClose} title="Fermer" className={styles.miniClose}>
          <X size={15} />
        </button>
      </div>

      <div className={cx("scroll", styles.miniMessages)}>
        {messages.map((message, index) => {
          const isBot = message.role !== "user";
          const Icon = message.icon;
          return (
            <div
              key={message.id}
              className={cx(
                styles.miniMessageRow,
                isBot ? styles.miniMessageBotRow : styles.miniMessageUserRow,
              )}
            >
              {isBot && (
                <div className={styles.miniAvatar}>
                  <Bot size={13} color={INTEGRATION_COLORS.red} />
                </div>
              )}
              <div
                className={cx(
                  styles.miniBubble,
                  isBot ? styles.miniBubbleBot : styles.miniBubbleUser,
                  isBot && message.error && styles.miniBubbleError,
                  message.report && styles.miniBubbleReport,
                )}
              >
                {message.report ? (
                  <ValidationReport result={message.report} />
                ) : (
                  <span className={styles.miniTextRow}>
                    {Icon && (
                      <Icon
                        size={14}
                        color={message.iconColor || (isBot ? INTEGRATION_COLORS.g500 : "#fff")}
                        className={styles.miniInlineIcon}
                      />
                    )}
                    <span>{message.text}</span>
                  </span>
                )}
                {index === messages.length - 1 && message.actions && renderActions(message.actions)}
              </div>
            </div>
          );
        })}
        {stage === "working" && (
          <div className={styles.miniWorkingRow}>
            <div className={styles.miniAvatar}>
              <Bot size={13} color={INTEGRATION_COLORS.red} />
            </div>
            <div className={styles.miniWorkingBubble}>
              <Loader2 size={13} className="spin" /> Un instant…
            </div>
          </div>
        )}
        <div ref={endRef} />
      </div>
      <input
        ref={fileRef}
        type="file"
        accept=".json,.jsonc,application/json"
        className={styles.hiddenFileInput}
        onChange={onPickFile}
      />
    </div>,
    document.body,
  );
}
